package app.prompttake

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import app.prompttake.ui.AppRoute
import app.prompttake.ui.CloseProjectDialog
import app.prompttake.ui.DeleteSegmentDialog
import app.prompttake.ui.EditSegmentDialog
import app.prompttake.ui.ExportZipDialog
import app.prompttake.ui.ProjectScreen
import app.prompttake.ui.PromptTakeTheme
import app.prompttake.ui.RenameProjectDialog
import app.prompttake.ui.StartScreen
import app.prompttake.ui.TeleprompterScreen
import app.prompttake.ui.TopBannerOverlay
import app.prompttake.ui.appRouteTransitionSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.sqrt

private const val WAVEFORM_BAR_COUNT = 44
private const val WAVEFORM_POLL_MS = 85L

class MainActivity : ComponentActivity() {
    private val audioRecorder = AudioRecorder()
    private val audioPlayer = AudioPlayer()
    private var onStopPlaybackUi: (() -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val appStore = AppStore(applicationContext)

        setContent {
            PromptTakeTheme {
                PromptTakeRoot(
                    appStore = appStore,
                    audioRecorder = audioRecorder,
                    audioPlayer = audioPlayer,
                    registerOnStopPlayback = { callback -> onStopPlaybackUi = callback },
                    onUpdateSystemBars = { useDarkContentIcons ->
                        val controller = WindowCompat.getInsetsController(window, window.decorView)
                        controller.isAppearanceLightStatusBars = useDarkContentIcons
                        controller.isAppearanceLightNavigationBars = useDarkContentIcons
                    }
                )
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (audioPlayer.isPlaying() || audioPlayer.playingSegmentName != null) {
            audioPlayer.stop()
            onStopPlaybackUi?.invoke()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        audioRecorder.cancel()
        audioPlayer.stop()
    }
}

private fun requiredAudioPermissions(): Array<String> {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        arrayOf(Manifest.permission.RECORD_AUDIO)
    } else {
        arrayOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.WRITE_EXTERNAL_STORAGE,
            Manifest.permission.READ_EXTERNAL_STORAGE
        )
    }
}

private fun requiredLegacyStoragePermissions(): Array<String> {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        emptyArray()
    } else {
        arrayOf(
            Manifest.permission.WRITE_EXTERNAL_STORAGE,
            Manifest.permission.READ_EXTERNAL_STORAGE
        )
    }
}

@Composable
private fun PromptTakeRoot(
    appStore: AppStore,
    audioRecorder: AudioRecorder,
    audioPlayer: AudioPlayer,
    registerOnStopPlayback: ((() -> Unit)?) -> Unit,
    onUpdateSystemBars: (useDarkContentIcons: Boolean) -> Unit
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val systemDark = isSystemInDarkTheme()

    var hasActiveProject by remember { mutableStateOf(appStore.loadHasActiveProject()) }
    var projectName by remember { mutableStateOf(appStore.loadProjectName()) }
    var draftProjectName by remember { mutableStateOf("") }
    var rawScript by remember { mutableStateOf(appStore.loadRawScript()) }
    var segments by remember { mutableStateOf(appStore.loadSegments()) }
    var settings by remember { mutableStateOf(appStore.loadSettings()) }
    var recordings by remember { mutableStateOf<Map<String, RecordingInfo>>(emptyMap()) }

    var selectedSegmentId by remember { mutableStateOf<String?>(null) }

    // 弹窗状态
    var showSegmentDialog by remember { mutableStateOf(false) }
    var editingSegmentTarget by remember { mutableStateOf<ScriptSegment?>(null) }
    var deleteSegmentTarget by remember { mutableStateOf<ScriptSegment?>(null) }
    var showRenameProjectDialog by remember { mutableStateOf(false) }
    var showCloseProjectDialog by remember { mutableStateOf(false) }
    var showExportZipDialog by remember { mutableStateOf(false) }

    // 录音与波形状态
    var isRecording by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }
    var recordingElapsedMs by remember { mutableLongStateOf(0L) }
    var waveformSamples by remember { mutableStateOf<List<Float>>(emptyList()) }
    var scrollResetToken by remember { mutableIntStateOf(0) }

    // 回听状态
    var playingSegmentName by remember { mutableStateOf<String?>(null) }
    var playbackPositionMs by remember { mutableLongStateOf(0L) }
    var playbackDurationMs by remember { mutableLongStateOf(0L) }

    // 顶部非遮挡横幅状态
    var bannerMessage by remember { mutableStateOf<BannerMessage?>(null) }
    var bannerSeq by remember { mutableLongStateOf(0L) }

    // 运行时权限回调
    var pendingPermissionAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var pendingPermissionNeeded by remember { mutableStateOf<Array<String>>(emptyArray()) }
    var pendingPermissionDeniedMsg by remember { mutableStateOf("需要相关权限才能继续") }

    fun showBanner(text: String, tone: BannerTone = BannerTone.INFO) {
        bannerSeq += 1L
        bannerMessage = BannerMessage(id = bannerSeq, text = text, tone = tone)
    }

    LaunchedEffect(bannerMessage?.id) {
        val current = bannerMessage ?: return@LaunchedEffect
        if (current.tone == BannerTone.LOADING) return@LaunchedEffect
        val durationMs = if (current.tone == BannerTone.ERROR) 3400L else 2400L
        delay(durationMs)
        if (bannerMessage?.id == current.id) {
            bannerMessage = null
        }
    }

    fun stopPlayback() {
        audioPlayer.stop()
        playingSegmentName = null
        playbackPositionMs = 0L
        playbackDurationMs = 0L
    }

    fun refreshRecordings() {
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                AudioStorage.listRecordings(context)
            }
            recordings = loaded
        }
    }

    DisposableEffect(Unit) {
        registerOnStopPlayback {
            playingSegmentName = null
            playbackPositionMs = 0L
            playbackDurationMs = 0L
        }
        onDispose {
            registerOnStopPlayback(null)
        }
    }

    LaunchedEffect(Unit) {
        refreshRecordings()
    }

    // 实时录音计时与振幅采样（协程随 isRecording 切换自动取消，停录不立刻清空以便波形收束淡出）
    LaunchedEffect(isRecording) {
        if (!isRecording) {
            recordingElapsedMs = 0L
            return@LaunchedEffect
        }
        waveformSamples = List(WAVEFORM_BAR_COUNT) { 0.06f }
        while (isRecording) {
            recordingElapsedMs = audioRecorder.elapsedMs()
            val rawAmp = audioRecorder.maxAmplitude()
            val normalized = if (rawAmp <= 0) {
                0.06f
            } else {
                (sqrt(rawAmp.toFloat() / 32767f) * 1.15f).coerceIn(0.08f, 1f)
            }
            waveformSamples = waveformSamples.drop(1) + normalized
            delay(WAVEFORM_POLL_MS)
        }
    }

    // 实时回听进度轮询
    LaunchedEffect(playingSegmentName) {
        if (playingSegmentName == null) {
            playbackPositionMs = 0L
            playbackDurationMs = 0L
            return@LaunchedEffect
        }
        while (playingSegmentName != null) {
            playbackPositionMs = audioPlayer.currentPositionMs().toLong()
            val dur = audioPlayer.durationMs().toLong()
            if (dur > 0L) {
                playbackDurationMs = dur
            }
            delay(120L)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val needed = pendingPermissionNeeded
        val allGranted = needed.all { perm ->
            grants[perm] == true ||
                ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
        }
        val action = pendingPermissionAction
        val deniedMsg = pendingPermissionDeniedMsg
        pendingPermissionAction = null
        pendingPermissionNeeded = emptyArray()
        if (allGranted) {
            refreshRecordings()
            action?.invoke()
        } else {
            showBanner(deniedMsg, BannerTone.ERROR)
        }
    }

    fun runWithPermissions(
        permissions: Array<String>,
        deniedMessage: String,
        action: () -> Unit
    ) {
        val missing = permissions.filter { perm ->
            ContextCompat.checkSelfPermission(context, perm) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            action()
        } else {
            pendingPermissionNeeded = permissions
            pendingPermissionDeniedMsg = deniedMessage
            pendingPermissionAction = action
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    fun startRecordingNow(resetScroll: Boolean) {
        stopPlayback()
        if (resetScroll) {
            scrollResetToken++
        }
        val started = audioRecorder.start(context)
        started.onSuccess {
            recordingElapsedMs = 0L
            isRecording = true
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }.onFailure { err ->
            isRecording = false
            showBanner("启动录音失败：${err.message ?: "请检查麦克风权限"}", BannerTone.ERROR)
        }
    }

    fun stopAndSaveRecording(
        segment: ScriptSegment,
        onSavedAndSwitchTo: ScriptSegment? = null
    ) {
        if (!isRecording || isSaving) return
        val stopResult = audioRecorder.stop()
        isRecording = false

        stopResult.onFailure { err ->
            showBanner(err.message ?: "录音失败，未保存", BannerTone.ERROR)
        }.onSuccess { take ->
            isSaving = true
            scope.launch {
                val saveResult = withContext(Dispatchers.IO) {
                    try {
                        AudioStorage.saveRecording(
                            context = context,
                            segmentName = segment.name,
                            tempFile = take.tempFile,
                            fallbackDurationMs = take.elapsedMs
                        )
                    } finally {
                        take.tempFile.delete()
                    }
                }
                isSaving = false
                saveResult.onSuccess { info ->
                    recordings = recordings + (info.name to info)
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (onSavedAndSwitchTo != null) {
                        selectedSegmentId = onSavedAndSwitchTo.id
                        showBanner(
                            "已保存 ${info.fileName}，已切换至 ${onSavedAndSwitchTo.name}",
                            BannerTone.SUCCESS
                        )
                    } else {
                        showBanner(
                            "已保存 ${AudioStorage.RELATIVE_DIR}${info.fileName}",
                            BannerTone.SUCCESS
                        )
                    }
                }.onFailure { err ->
                    showBanner("保存失败：${err.message ?: "未知错误"}", BannerTone.ERROR)
                }
            }
        }
    }

    fun cancelRecording() {
        audioRecorder.cancel()
        isRecording = false
        recordingElapsedMs = 0L
        showBanner("已放弃本次录音")
    }

    fun reRecordNow() {
        if (isSaving) return
        if (isRecording) {
            audioRecorder.cancel()
            isRecording = false
            recordingElapsedMs = 0L
            startRecordingNow(resetScroll = true)
            showBanner("已重置，开始重录")
        } else {
            runWithPermissions(
                permissions = requiredAudioPermissions(),
                deniedMessage = "需要麦克风权限才能录音"
            ) {
                startRecordingNow(resetScroll = true)
            }
        }
    }

    fun togglePlayback(segment: ScriptSegment) {
        if (isRecording) return
        if (playingSegmentName == segment.name) {
            stopPlayback()
            return
        }
        val rec = recordings[segment.name]
        if (rec == null) {
            showBanner("该镜尚未录制")
            return
        }
        playbackPositionMs = 0L
        playbackDurationMs = rec.durationMs
        val result = audioPlayer.play(context, rec) {
            playingSegmentName = null
            playbackPositionMs = 0L
            playbackDurationMs = 0L
        }
        result.onSuccess {
            playingSegmentName = segment.name
        }.onFailure { err ->
            stopPlayback()
            showBanner("回听失败：${err.message ?: "无法读取音频文件"}", BannerTone.ERROR)
        }
    }

    fun performSaveSegment(
        target: ScriptSegment?,
        newName: String,
        newText: String
    ) {
        if (target == null) {
            val created = ScriptSegment(
                id = "seg_${System.currentTimeMillis()}",
                name = newName,
                text = newText
            )
            val updated = segments + created
            segments = updated
            appStore.saveSegments(updated)
            showSegmentDialog = false
            editingSegmentTarget = null
            refreshRecordings()
            showBanner("已新建分镜 $newName", BannerTone.SUCCESS)
            return
        }

        val nameChanged = target.name != newName
        if (!nameChanged) {
            val updated = segments.map { seg ->
                if (seg.id == target.id) seg.copy(text = newText) else seg
            }
            segments = updated
            appStore.saveSegments(updated)
            showSegmentDialog = false
            editingSegmentTarget = null
            showBanner("已保存分镜 $newName", BannerTone.SUCCESS)
            return
        }

        if (playingSegmentName == target.name) {
            stopPlayback()
        }
        val hadRecording = recordings.containsKey(target.name)
        scope.launch {
            val fileResult = if (hadRecording) {
                withContext(Dispatchers.IO) {
                    AudioStorage.renameRecording(context, target.name, newName)
                }
            } else {
                Result.success(Unit)
            }

            fileResult.onSuccess {
                val updated = segments.map { seg ->
                    if (seg.id == target.id) seg.copy(name = newName, text = newText) else seg
                }
                segments = updated
                appStore.saveSegments(updated)
                showSegmentDialog = false
                editingSegmentTarget = null
                if (hadRecording) {
                    refreshRecordings()
                    showBanner("已更新分镜并重命名为 $newName.m4a", BannerTone.SUCCESS)
                } else {
                    showBanner("已更新分镜 $newName", BannerTone.SUCCESS)
                }
            }.onFailure { err ->
                showBanner("改名失败：${err.message ?: "无法重命名文件"}", BannerTone.ERROR)
            }
        }
    }

    fun performDeleteSegment(target: ScriptSegment) {
        if (playingSegmentName == target.name) {
            stopPlayback()
        }
        val updated = segments.filterNot { it.id == target.id }
        segments = updated
        appStore.saveSegments(updated)
        if (selectedSegmentId == target.id) {
            selectedSegmentId = null
        }
        deleteSegmentTarget = null
        showBanner("已删除分镜 ${target.name}（录音文件已保留）")
    }

    fun performExportAndShare(zipBaseName: String) {
        if (isExporting || segments.isEmpty()) return
        runWithPermissions(
            permissions = requiredLegacyStoragePermissions(),
            deniedMessage = "需要存储权限才能导出压缩包"
        ) {
            stopPlayback()
            isExporting = true
            showBanner("正在打包 $zipBaseName.zip...", BannerTone.LOADING)
            scope.launch {
                val latestRecordings = withContext(Dispatchers.IO) {
                    AudioStorage.listRecordings(context)
                }
                recordings = latestRecordings

                val exportResult = withContext(Dispatchers.IO) {
                    ProjectExporter.exportProjectZip(
                        context = context,
                        projectName = projectName,
                        zipBaseName = zipBaseName,
                        segments = segments,
                        recordings = latestRecordings
                    )
                }
                isExporting = false

                exportResult.onSuccess { result ->
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    showBanner(
                        "已保存 ${result.displayPath}（含 ${result.includedAudioCount} 个音频）",
                        BannerTone.SUCCESS
                    )
                    val shareAttempt = ProjectExporter.launchShareIntent(context, result)
                    shareAttempt.onFailure {
                        showBanner(
                            "压缩包已保存至 ${result.displayPath}，但无法打开系统分享",
                            BannerTone.ERROR
                        )
                    }
                }.onFailure { err ->
                    showBanner("打包失败：${err.message ?: "未知错误"}", BannerTone.ERROR)
                }
            }
        }
    }

    val activeIndex = selectedSegmentId?.let { id -> segments.indexOfFirst { it.id == id } } ?: -1
    val activeSegment = if (activeIndex in segments.indices) segments[activeIndex] else null

    // 保留上一帧活跃分镜，使提词页退出转场期间画面连贯
    var lastRenderedSegment by remember { mutableStateOf<ScriptSegment?>(null) }
    var lastRenderedIndex by remember { mutableIntStateOf(0) }
    if (activeSegment != null) {
        lastRenderedSegment = activeSegment
        lastRenderedIndex = activeIndex
    }

    val currentRoute: AppRoute = when {
        activeSegment != null -> AppRoute.TELEPROMPTER
        !hasActiveProject -> AppRoute.START
        else -> AppRoute.PROJECT
    }

    // 状态栏与导航栏图标配色随系统主题和暗色提词页同步切换
    val useDarkBarIcons = currentRoute != AppRoute.TELEPROMPTER && !systemDark
    SideEffect {
        onUpdateSystemBars(useDarkBarIcons)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = currentRoute,
            contentKey = { it },
            transitionSpec = { appRouteTransitionSpec() },
            modifier = Modifier.fillMaxSize(),
            label = "app_root_route"
        ) { route ->
            when (route) {
                AppRoute.TELEPROMPTER -> {
                    val resolvedSegment = activeSegment ?: lastRenderedSegment
                    val resolvedIndex = if (activeSegment != null) {
                        activeIndex
                    } else {
                        lastRenderedIndex.coerceIn(0, (segments.size - 1).coerceAtLeast(0))
                    }

                    if (resolvedSegment != null) {
                        val prevName = if (resolvedIndex > 0 && resolvedIndex - 1 in segments.indices) {
                            segments[resolvedIndex - 1].name
                        } else {
                            null
                        }
                        val nextName = if (resolvedIndex + 1 in segments.indices) {
                            segments[resolvedIndex + 1].name
                        } else {
                            null
                        }
                        val isCurrent = currentRoute == AppRoute.TELEPROMPTER

                        TeleprompterScreen(
                            segment = resolvedSegment,
                            segmentIndex = resolvedIndex,
                            totalSegments = segments.size.coerceAtLeast(1),
                            prevSegmentName = prevName,
                            nextSegmentName = nextName,
                            recording = recordings[resolvedSegment.name],
                            settings = settings,
                            isRecording = isRecording,
                            isSaving = isSaving,
                            recordingElapsedMs = recordingElapsedMs,
                            waveformSamples = waveformSamples,
                            isPlayingThisSegment = playingSegmentName == resolvedSegment.name,
                            playbackPositionMs = playbackPositionMs,
                            playbackDurationMs = playbackDurationMs,
                            scrollResetToken = scrollResetToken,
                            isCurrentScreen = isCurrent,
                            onSettingsChange = { updated ->
                                settings = updated
                                appStore.saveSettings(updated)
                            },
                            onBack = {
                                if (!isCurrent) return@TeleprompterScreen
                                if (isRecording) {
                                    showBanner("正在录音中，请先停止保存或放弃")
                                } else if (!isSaving) {
                                    stopPlayback()
                                    selectedSegmentId = null
                                    refreshRecordings()
                                }
                            },
                            onSelectRelativeSegment = { delta ->
                                if (!isCurrent || isSaving) return@TeleprompterScreen
                                val nextIdx = resolvedIndex + delta
                                if (nextIdx !in segments.indices) return@TeleprompterScreen
                                val targetSeg = segments[nextIdx]
                                if (isRecording) {
                                    stopAndSaveRecording(
                                        segment = resolvedSegment,
                                        onSavedAndSwitchTo = targetSeg
                                    )
                                } else {
                                    stopPlayback()
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedSegmentId = targetSeg.id
                                }
                            },
                            onRequestEditSegment = {
                                if (isCurrent && !isRecording && !isSaving) {
                                    editingSegmentTarget = resolvedSegment
                                    showSegmentDialog = true
                                }
                            },
                            onStartRecord = {
                                if (isCurrent && !isSaving) {
                                    runWithPermissions(
                                        permissions = requiredAudioPermissions(),
                                        deniedMessage = "需要麦克风权限才能录音"
                                    ) {
                                        startRecordingNow(resetScroll = false)
                                    }
                                }
                            },
                            onStopAndSaveRecord = {
                                if (isCurrent) {
                                    stopAndSaveRecording(segment = resolvedSegment)
                                }
                            },
                            onCancelRecord = {
                                if (isCurrent) {
                                    cancelRecording()
                                }
                            },
                            onReRecord = {
                                if (isCurrent) {
                                    reRecordNow()
                                }
                            },
                            onTogglePlay = {
                                if (isCurrent) {
                                    togglePlayback(resolvedSegment)
                                }
                            }
                        )
                    }
                }

                AppRoute.START -> {
                    StartScreen(
                        draftProjectName = draftProjectName,
                        rawScript = rawScript,
                        onDraftProjectNameChange = { draftProjectName = it },
                        onRawScriptChange = { text ->
                            rawScript = text
                            appStore.saveRawScript(text)
                        },
                        onCreateProject = { nameInput, text ->
                            stopPlayback()
                            val parsed = ScriptParser.splitByBlankLines(text)
                            if (parsed.isEmpty()) {
                                showBanner("稿件为空，未生成分镜", BannerTone.ERROR)
                            } else {
                                val resolvedName = ScriptParser.sanitizeProjectName(nameInput)
                                    .ifEmpty { ScriptParser.defaultProjectName() }
                                projectName = resolvedName
                                rawScript = text
                                segments = parsed
                                hasActiveProject = true
                                appStore.saveProjectName(resolvedName)
                                appStore.saveRawScript(text)
                                appStore.saveSegments(parsed)
                                appStore.saveHasActiveProject(true)
                                refreshRecordings()
                                showBanner("已创建「$resolvedName」（共 ${parsed.size} 镜）", BannerTone.SUCCESS)
                            }
                        }
                    )
                }

                AppRoute.PROJECT -> {
                    ProjectScreen(
                        projectName = projectName,
                        segments = segments,
                        recordings = recordings,
                        playingSegmentName = playingSegmentName,
                        isExporting = isExporting,
                        onRequestRenameProject = { showRenameProjectDialog = true },
                        onRequestCloseProject = { showCloseProjectDialog = true },
                        onRequestExportZip = {
                            if (segments.isEmpty()) {
                                showBanner("当前没有分镜可打包", BannerTone.ERROR)
                            } else if (!isExporting) {
                                showExportZipDialog = true
                            }
                        },
                        onRequestAddSegment = {
                            editingSegmentTarget = null
                            showSegmentDialog = true
                        },
                        onOpenSegment = { seg ->
                            stopPlayback()
                            selectedSegmentId = seg.id
                        },
                        onRequestEditSegment = { seg ->
                            editingSegmentTarget = seg
                            showSegmentDialog = true
                        },
                        onRequestDeleteSegment = { seg ->
                            deleteSegmentTarget = seg
                        },
                        onTogglePlay = { seg ->
                            togglePlayback(seg)
                        },
                        onRefreshRecordings = {
                            refreshRecordings()
                            showBanner("已刷新录制状态")
                        }
                    )
                }
            }
        }

        // 全局统一顶部非遮挡横幅
        TopBannerOverlay(
            message = bannerMessage,
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }

    // 统一动效弹窗组（入场 0.92→1 弹簧缩放+淡入，出场反向）
    val editTarget = editingSegmentTarget
    EditSegmentDialog(
        visible = showSegmentDialog,
        editingSegment = editTarget,
        suggestedName = ScriptParser.nextAvailableSegmentName(segments),
        existingNames = segments.map { it.name }.toSet(),
        hasRecording = editTarget != null && recordings.containsKey(editTarget.name),
        onDismiss = {
            showSegmentDialog = false
            editingSegmentTarget = null
        },
        onConfirm = { newName, newText ->
            performSaveSegment(target = editTarget, newName = newName, newText = newText)
        }
    )

    val pendingDelete = deleteSegmentTarget
    DeleteSegmentDialog(
        segment = pendingDelete,
        hasRecording = pendingDelete != null && recordings.containsKey(pendingDelete.name),
        onDismiss = { deleteSegmentTarget = null },
        onConfirm = { target -> performDeleteSegment(target) }
    )

    RenameProjectDialog(
        visible = showRenameProjectDialog,
        currentName = projectName.ifBlank { ScriptParser.defaultProjectName() },
        onDismiss = { showRenameProjectDialog = false },
        onConfirm = { updatedName ->
            projectName = updatedName
            appStore.saveProjectName(updatedName)
            showRenameProjectDialog = false
            showBanner("项目名称已更新为「$updatedName」", BannerTone.SUCCESS)
        }
    )

    val recordedCount = segments.count { recordings.containsKey(it.name) }
    ExportZipDialog(
        visible = showExportZipDialog,
        projectName = projectName.ifBlank { ScriptParser.defaultProjectName() },
        totalSegments = segments.size,
        recordedCount = recordedCount,
        onDismiss = { showExportZipDialog = false },
        onConfirm = { zipBaseName ->
            showExportZipDialog = false
            performExportAndShare(zipBaseName)
        }
    )

    CloseProjectDialog(
        visible = showCloseProjectDialog,
        projectName = projectName,
        onDismiss = { showCloseProjectDialog = false },
        onConfirm = {
            stopPlayback()
            audioRecorder.cancel()
            isRecording = false
            recordingElapsedMs = 0L
            waveformSamples = emptyList()
            selectedSegmentId = null
            lastRenderedSegment = null
            hasActiveProject = false
            projectName = ""
            draftProjectName = ""
            rawScript = ""
            segments = emptyList()
            appStore.clearProject()
            showCloseProjectDialog = false
            showBanner("已关闭项目，已录音频保留在 ${AudioStorage.RELATIVE_DIR}")
        }
    )
}
