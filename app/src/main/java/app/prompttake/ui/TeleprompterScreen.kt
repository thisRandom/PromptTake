package app.prompttake.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.prompttake.RecordingInfo
import app.prompttake.ScriptParser
import app.prompttake.ScriptSegment
import app.prompttake.TeleprompterSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button as MiuixButton
import top.yukonga.miuix.kmp.basic.ButtonDefaults as MiuixButtonDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider as MiuixHorizontalDivider
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator as MiuixLinearProgressIndicator
import top.yukonga.miuix.kmp.basic.ProgressIndicatorDefaults
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold
import top.yukonga.miuix.kmp.basic.Slider as MiuixSlider
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Surface as MiuixSurface
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

private data class RetainedShot(
    val segment: ScriptSegment,
    val index: Int,
    val scrollState: ScrollState
)

/**
 * 暗色高对比提词与录音页 — 纯 Miuix（HyperOS）实现，与全站组件语言完全统一：
 * - SmallTopAppBar 同色无割裂感，配极简返回/编辑图标按钮；
 * - 圆角顶部暗色底部控制台（单次 navigationBarsPadding 适配底部小白条）；
 * - 统一圆角与高度的 Miuix Button 工具行、Miuix 粗条 Slider 参数抽屉、
 *   等高 48dp 回听/重录/录音主行，以及 58dp 切镜大触控区。
 */
@Composable
fun TeleprompterScreen(
    segment: ScriptSegment,
    segmentIndex: Int,
    totalSegments: Int,
    prevSegmentName: String?,
    nextSegmentName: String?,
    recording: RecordingInfo?,
    settings: TeleprompterSettings,
    isRecording: Boolean,
    isSaving: Boolean,
    recordingElapsedMs: Long,
    waveformSamples: List<Float>,
    isPlayingThisSegment: Boolean,
    playbackPositionMs: Long,
    playbackDurationMs: Long,
    scrollResetToken: Int,
    isCurrentScreen: Boolean = true,
    onSettingsChange: (TeleprompterSettings) -> Unit,
    onBack: () -> Unit,
    onSelectRelativeSegment: (Int) -> Unit,
    onRequestEditSegment: () -> Unit,
    onStartRecord: () -> Unit,
    onStopAndSaveRecord: () -> Unit,
    onCancelRecord: () -> Unit,
    onReRecord: () -> Unit,
    onTogglePlay: () -> Unit
) {
    // 提词页面保持屏幕常亮，退出后恢复原状
    val view = LocalView.current
    DisposableEffect(view) {
        val previous = view.keepScreenOn
        view.keepScreenOn = true
        onDispose {
            view.keepScreenOn = previous
        }
    }

    BackHandler(enabled = isCurrentScreen, onBack = onBack)

    // 每镜独立持有 ScrollState，切镜退场时保留各自滚动位置不闪跳
    val activeScrollState = remember(segment.id) { ScrollState(0) }
    val scope = rememberCoroutineScope()
    var isAutoScrolling by remember(segment.id) { mutableStateOf(false) }
    var showSliders by remember { mutableStateOf(false) }

    val density = LocalDensity.current
    val speedPxPerSec = with(density) { settings.scrollSpeedDpPerSec.dp.toPx() }
    val latestSpeedPxPerSec by rememberUpdatedState(speedPxPerSec)

    // 平滑字号与数值显示过渡
    val animatedFontSizeSp by animateFloatAsState(
        targetValue = settings.fontSizeSp,
        animationSpec = PromptMotion.SpringGentle,
        label = "teleprompter_font_size"
    )
    val animatedSpeedReadout by animateFloatAsState(
        targetValue = settings.scrollSpeedDpPerSec,
        animationSpec = PromptMotion.SpringGentle,
        label = "teleprompter_speed_readout"
    )

    LaunchedEffect(scrollResetToken) {
        if (scrollResetToken > 0) {
            activeScrollState.scrollTo(0)
        }
    }

    LaunchedEffect(isRecording) {
        if (!isRecording) {
            isAutoScrolling = false
        }
    }

    // 兼容手动拖拽的平滑定速自动滚动
    LaunchedEffect(isAutoScrolling, activeScrollState) {
        if (!isAutoScrolling) return@LaunchedEffect
        var lastNanos = 0L
        var exactScroll = activeScrollState.value.toFloat()
        var lastApplied = activeScrollState.value

        while (isActive && isAutoScrolling) {
            val dt = withFrameNanos { frameNanos ->
                if (lastNanos == 0L) {
                    lastNanos = frameNanos
                    0f
                } else {
                    val delta = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.1f)
                    lastNanos = frameNanos
                    delta
                }
            }

            if (activeScrollState.isScrollInProgress) {
                exactScroll = activeScrollState.value.toFloat()
                lastApplied = activeScrollState.value
                continue
            }

            if (activeScrollState.value != lastApplied) {
                exactScroll = activeScrollState.value.toFloat()
                lastApplied = activeScrollState.value
            }

            val max = activeScrollState.maxValue.toFloat()
            if (max <= 0f) continue

            if (exactScroll >= max) {
                isAutoScrolling = false
                break
            }

            exactScroll = (exactScroll + latestSpeedPxPerSec * dt).coerceAtMost(max)
            val target = exactScroll.toInt()
            if (target != activeScrollState.value) {
                try {
                    activeScrollState.scrollTo(target)
                    lastApplied = activeScrollState.value
                } catch (e: CancellationException) {
                    if (!isActive) throw e
                    exactScroll = activeScrollState.value.toFloat()
                    lastApplied = activeScrollState.value
                }
            }
        }
    }

    // 缓存近期镜头以保持切镜动画连贯
    val shotCache = remember { mutableMapOf<String, RetainedShot>() }
    shotCache[segment.id] = RetainedShot(
        segment = segment,
        index = segmentIndex,
        scrollState = activeScrollState
    )
    if (shotCache.size > 6) {
        val staleKey = shotCache.keys.firstOrNull { it != segment.id }
        if (staleKey != null) {
            shotCache.remove(staleKey)
        }
    }

    TeleprompterDarkTheme {
        val colors = MiuixTheme.colorScheme
        val pageBg = colors.surface

        MiuixScaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = pageBg,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                SmallTopAppBar(
                    title = "${segment.name}.m4a",
                    subtitle = "${segmentIndex + 1} / $totalSegments",
                    color = pageBg,
                    defaultWindowInsetsPadding = true,
                    navigationIcon = {
                        MiuixIconButton(onClick = onBack) {
                            BackIcon(color = colors.onSurface)
                        }
                    },
                    actions = {
                        MiuixIconButton(
                            onClick = onRequestEditSegment,
                            enabled = !isRecording && !isSaving
                        ) {
                            EditIcon(
                                color = if (!isRecording && !isSaving) {
                                    colors.onSurface
                                } else {
                                    colors.onSurface.copy(alpha = 0.35f)
                                }
                            )
                        }
                    }
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
            ) {
                // 回听进度条（Miuix 圆角暗色条）
                AnimatedVisibility(
                    visible = !isRecording && isPlayingThisSegment,
                    enter = expandVertically(PromptMotion.SpringIntSize) + fadeIn(tween(PromptMotion.MICRO_MS)),
                    exit = shrinkVertically(tween(PromptMotion.MICRO_MS)) + fadeOut(tween(PromptMotion.MICRO_MS))
                ) {
                    val safeDuration = playbackDurationMs.coerceAtLeast(1L)
                    val targetFraction =
                        (playbackPositionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
                    val animatedProgress by animateFloatAsState(
                        targetValue = targetFraction,
                        animationSpec = tween(120),
                        label = "playback_progress"
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.surfaceContainer)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MiuixText(
                                text = "回听中",
                                color = colors.primary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                            MiuixText(
                                text = "${ScriptParser.formatDuration(playbackPositionMs)} / ${ScriptParser.formatDuration(playbackDurationMs)}",
                                color = colors.onSurfaceVariantSummary,
                                style = TextStyle(
                                    fontSize = 12.sp,
                                    fontFeatureSettings = "tnum"
                                )
                            )
                        }
                        MiuixLinearProgressIndicator(
                            progress = animatedProgress,
                            height = 4.dp,
                            colors = ProgressIndicatorDefaults.progressIndicatorColors(
                                foregroundColor = colors.primary,
                                backgroundColor = colors.secondaryVariant
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // 提词稿件阅读视窗（方向感知切镜 + 上下边缘渐隐遮罩）
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(pageBg)
                ) {
                    AnimatedContent(
                        targetState = segment.id,
                        contentKey = { it },
                        transitionSpec = {
                            val targetIdx = shotCache[targetState]?.index ?: segmentIndex
                            val initialIdx = shotCache[initialState]?.index ?: segmentIndex
                            shotSlideTransitionSpec(forward = targetIdx >= initialIdx)
                        },
                        modifier = Modifier.fillMaxSize(),
                        label = "teleprompter_script_shot"
                    ) { shotId ->
                        val cached = shotCache[shotId]
                        val displayText = if (shotId == segment.id) {
                            segment.text
                        } else {
                            cached?.segment?.text ?: segment.text
                        }
                        val displayScroll = if (shotId == segment.id) {
                            activeScrollState
                        } else {
                            cached?.scrollState ?: activeScrollState
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(displayScroll)
                                .padding(horizontal = 24.dp)
                                .padding(top = 64.dp, bottom = 240.dp)
                        ) {
                            MiuixText(
                                text = displayText,
                                color = colors.onSurface,
                                fontSize = animatedFontSizeSp.sp,
                                lineHeight = (animatedFontSizeSp * 1.48f).sp,
                                fontWeight = FontWeight.Normal
                            )
                        }
                    }

                    // 顶部渐隐遮罩
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .align(Alignment.TopCenter)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        pageBg,
                                        pageBg.copy(alpha = 0.78f),
                                        Color.Transparent
                                    )
                                )
                            )
                    )

                    // 底部渐隐遮罩
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(72.dp)
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        pageBg.copy(alpha = 0.84f),
                                        pageBg
                                    )
                                )
                            )
                    )

                    // 轻柔视线基准线
                    MiuixHorizontalDivider(
                        color = colors.primary.copy(alpha = 0.24f),
                        thickness = 1.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 80.dp)
                    )
                }

                // 实时录音波形条
                AnimatedVisibility(
                    visible = isRecording,
                    enter = expandVertically(PromptMotion.SpringIntSize) + fadeIn(tween(PromptMotion.MICRO_MS)),
                    exit = shrinkVertically(
                        animationSpec = tween(
                            durationMillis = PromptMotion.WAVEFORM_EXIT_MS,
                            easing = FastOutSlowInEasing
                        )
                    ) + fadeOut(tween(PromptMotion.WAVEFORM_EXIT_MS))
                ) {
                    RecordingWaveformStrip(
                        isRecording = isRecording,
                        elapsedMs = recordingElapsedMs,
                        amplitudes = waveformSamples
                    )
                }

                // 底部统一 Miuix 控制台：圆角顶边 + 单次 navigationBarsPadding
                MiuixSurface(
                    color = colors.surfaceContainer,
                    contentColor = colors.onSurfaceContainer,
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        // 上方工具栏与参数抽屉：录音开始后平滑收起，减少界面干扰
                        AnimatedVisibility(
                            visible = !isRecording,
                            enter = expandVertically(PromptMotion.SpringIntSize) + fadeIn(tween(PromptMotion.MICRO_MS)),
                            exit = shrinkVertically(PromptMotion.SpringIntSize) + fadeOut(tween(PromptMotion.MICRO_MS))
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                // 第一行：提词工具栏（统一 38dp 高、14dp 圆角）
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    val scrollBg = if (isAutoScrolling) {
                                        colors.primary.copy(alpha = 0.20f)
                                    } else {
                                        colors.secondaryVariant
                                    }
                                    val scrollFg = if (isAutoScrolling) colors.primary else colors.onSecondaryVariant
                                    MiuixButton(
                                        onClick = { isAutoScrolling = !isAutoScrolling },
                                        cornerRadius = 14.dp,
                                        minWidth = 0.dp,
                                        minHeight = 38.dp,
                                        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                        colors = MiuixButtonDefaults.buttonColors(
                                            color = scrollBg,
                                            contentColor = scrollFg
                                        ),
                                        modifier = Modifier
                                            .height(38.dp)
                                            .pressBounce()
                                    ) {
                                        AutoScrollIcon(isScrolling = isAutoScrolling, color = scrollFg)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        MiuixText(
                                            text = if (isAutoScrolling) "暂停滚动" else "自动滚动",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = scrollFg,
                                            maxLines = 1
                                        )
                                    }

                                    MiuixButton(
                                        onClick = {
                                            scope.launch { activeScrollState.animateScrollTo(0) }
                                        },
                                        cornerRadius = 14.dp,
                                        minWidth = 0.dp,
                                        minHeight = 38.dp,
                                        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                        colors = MiuixButtonDefaults.buttonColors(
                                            color = colors.secondaryVariant,
                                            contentColor = colors.onSecondaryVariant
                                        ),
                                        modifier = Modifier
                                            .height(38.dp)
                                            .pressBounce()
                                    ) {
                                        ToTopIcon(color = colors.onSecondaryVariant)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        MiuixText(
                                            text = "回顶",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = colors.onSecondaryVariant,
                                            maxLines = 1
                                        )
                                    }

                                    Spacer(modifier = Modifier.weight(1f))

                                    val tuneBg = if (showSliders) {
                                        colors.primary.copy(alpha = 0.20f)
                                    } else {
                                        colors.secondaryVariant
                                    }
                                    val tuneFg = if (showSliders) colors.primary else colors.onSecondaryVariant
                                    MiuixButton(
                                        onClick = { showSliders = !showSliders },
                                        cornerRadius = 14.dp,
                                        minWidth = 0.dp,
                                        minHeight = 38.dp,
                                        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                        colors = MiuixButtonDefaults.buttonColors(
                                            color = tuneBg,
                                            contentColor = tuneFg
                                        ),
                                        modifier = Modifier
                                            .height(38.dp)
                                            .pressBounce()
                                    ) {
                                        TuneIcon(color = tuneFg)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        MiuixText(
                                            text = "参数",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = tuneFg,
                                            maxLines = 1
                                        )
                                    }
                                }

                                // 参数调节抽屉：Miuix 原生粗条 Slider
                                AnimatedVisibility(
                                    visible = showSliders,
                                    enter = expandVertically(PromptMotion.SpringIntSize) + fadeIn(tween(PromptMotion.MICRO_MS)),
                                    exit = shrinkVertically(tween(PromptMotion.MICRO_MS)) + fadeOut(tween(140))
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 10.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(colors.surface.copy(alpha = 0.55f))
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            MiuixText(
                                                text = "速度 ${animatedSpeedReadout.roundToInt()}",
                                                style = TextStyle(
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    fontFeatureSettings = "tnum"
                                                ),
                                                color = colors.onSurfaceVariantSummary,
                                                modifier = Modifier.width(56.dp)
                                            )
                                            MiuixSlider(
                                                value = settings.scrollSpeedDpPerSec,
                                                onValueChange = {
                                                    onSettingsChange(settings.copy(scrollSpeedDpPerSec = it))
                                                },
                                                valueRange = 15f..150f,
                                                height = 28.dp,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            MiuixText(
                                                text = "字号 ${animatedFontSizeSp.roundToInt()}",
                                                style = TextStyle(
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    fontFeatureSettings = "tnum"
                                                ),
                                                color = colors.onSurfaceVariantSummary,
                                                modifier = Modifier.width(56.dp)
                                            )
                                            MiuixSlider(
                                                value = settings.fontSizeSp,
                                                onValueChange = {
                                                    onSettingsChange(settings.copy(fontSizeSp = it))
                                                },
                                                valueRange = 24f..64f,
                                                height = 28.dp,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))
                            }
                        }

                        // 第二行：核心录音 / 重录 / 回听行（统一 48dp 高度、16dp 圆角）
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AnimatedContent(
                                targetState = isRecording,
                                transitionSpec = {
                                    ContentTransform(
                                        targetContentEnter = fadeIn(tween(PromptMotion.MICRO_MS)),
                                        initialContentExit = fadeOut(tween(130))
                                    )
                                },
                                modifier = Modifier.weight(1f),
                                label = "secondary_record_actions"
                            ) { recordingActive ->
                                if (recordingActive) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        MiuixButton(
                                            onClick = {
                                                isAutoScrolling = false
                                                onCancelRecord()
                                            },
                                            enabled = !isSaving,
                                            cornerRadius = 16.dp,
                                            minWidth = 0.dp,
                                            minHeight = 48.dp,
                                            insideMargin = PaddingValues(horizontal = 12.dp),
                                            colors = MiuixButtonDefaults.buttonColors(
                                                color = colors.secondaryVariant,
                                                contentColor = colors.onSurfaceVariantSummary
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .pressBounce(enabled = !isSaving)
                                        ) {
                                            MiuixText(
                                                text = "放弃",
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = colors.onSurfaceVariantSummary,
                                                maxLines = 1
                                            )
                                        }

                                        MiuixButton(
                                            onClick = onReRecord,
                                            enabled = !isSaving,
                                            cornerRadius = 16.dp,
                                            minWidth = 0.dp,
                                            minHeight = 48.dp,
                                            insideMargin = PaddingValues(horizontal = 12.dp),
                                            colors = MiuixButtonDefaults.buttonColors(
                                                color = WarnAmber.copy(alpha = 0.16f),
                                                contentColor = WarnAmber
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .pressBounce(enabled = !isSaving)
                                        ) {
                                            MiuixText(
                                                text = "重录",
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = WarnAmber,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                } else {
                                    val canPlay = recording != null && !isSaving
                                    val playBg = if (isPlayingThisSegment) {
                                        colors.primary
                                    } else {
                                        colors.secondaryVariant
                                    }
                                    val playFg = if (isPlayingThisSegment) {
                                        colors.onPrimary
                                    } else {
                                        colors.onSecondaryVariant
                                    }
                                    MiuixButton(
                                        onClick = onTogglePlay,
                                        enabled = canPlay,
                                        cornerRadius = 16.dp,
                                        minWidth = 0.dp,
                                        minHeight = 48.dp,
                                        insideMargin = PaddingValues(horizontal = 14.dp),
                                        colors = MiuixButtonDefaults.buttonColors(
                                            color = playBg,
                                            contentColor = playFg
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .pressBounce(enabled = canPlay)
                                    ) {
                                        val effectiveFg = if (canPlay) {
                                            playFg
                                        } else {
                                            colors.disabledOnSecondaryVariant
                                        }
                                        if (isPlayingThisSegment) {
                                            StopGlyph(color = effectiveFg, sizeDp = 10f)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            MiuixText(
                                                text = "停止",
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = effectiveFg,
                                                maxLines = 1
                                            )
                                        } else {
                                            PlayGlyph(color = effectiveFg, sizeDp = 11f)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            val durText = recording?.let {
                                                " ${ScriptParser.formatDuration(it.durationMs)}"
                                            } ?: ""
                                            MiuixText(
                                                text = "回听$durText",
                                                style = TextStyle(
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    fontFeatureSettings = "tnum"
                                                ),
                                                color = effectiveFg,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }

                            val hasExisting = recording != null
                            MorphingRecordButton(
                                isRecording = isRecording,
                                isSaving = isSaving,
                                hasExistingRecording = hasExisting,
                                onClick = {
                                    if (isRecording) {
                                        isAutoScrolling = false
                                        onStopAndSaveRecord()
                                    } else if (hasExisting) {
                                        onReRecord()
                                    } else {
                                        onStartRecord()
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // 第三行：底部大触控切镜区（58dp 高、16dp 圆角），录音中平滑收起
                        AnimatedVisibility(
                            visible = !isRecording,
                            enter = expandVertically(PromptMotion.SpringIntSize) + fadeIn(tween(PromptMotion.MICRO_MS)),
                            exit = shrinkVertically(PromptMotion.SpringIntSize) + fadeOut(tween(PromptMotion.MICRO_MS))
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    val canGoPrev = !isSaving && segmentIndex > 0
                                    val canGoNext = !isSaving && segmentIndex < totalSegments - 1

                                    ShotNavButton(
                                        primaryLabel = "上一镜",
                                        secondaryLabel = prevSegmentName,
                                        enabled = canGoPrev,
                                        onClick = {
                                            isAutoScrolling = false
                                            onSelectRelativeSegment(-1)
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(58.dp)
                                    )

                                    ShotNavButton(
                                        primaryLabel = "下一镜",
                                        secondaryLabel = nextSegmentName,
                                        enabled = canGoNext,
                                        onClick = {
                                            isAutoScrolling = false
                                            onSelectRelativeSegment(1)
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(58.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 提词页底部切镜大按钮：统一 Miuix Button 外观与按压反馈。
 */
@Composable
private fun ShotNavButton(
    primaryLabel: String,
    secondaryLabel: String?,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MiuixTheme.colorScheme
    val fgColor = if (enabled) colors.onSecondaryVariant else colors.disabledOnSecondaryVariant
    MiuixButton(
        onClick = onClick,
        enabled = enabled,
        cornerRadius = 16.dp,
        minWidth = 0.dp,
        minHeight = 58.dp,
        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        colors = MiuixButtonDefaults.buttonColors(
            color = colors.secondaryVariant,
            contentColor = colors.onSecondaryVariant
        ),
        modifier = modifier.pressBounce(enabled = enabled)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            MiuixText(
                text = primaryLabel,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = fgColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (secondaryLabel != null) {
                MiuixText(
                    text = "$secondaryLabel.m4a",
                    fontSize = 11.sp,
                    color = fgColor.copy(alpha = 0.65f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
