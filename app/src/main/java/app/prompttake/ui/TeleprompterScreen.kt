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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults as M3ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton as M3FilledTonalButton
import androidx.compose.material3.HorizontalDivider as M3HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton as M3OutlinedButton
import androidx.compose.material3.Scaffold as M3Scaffold
import androidx.compose.material3.Slider as M3Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface as M3Surface
import androidx.compose.material3.Text as M3Text
import androidx.compose.material3.TextButton as M3TextButton
import androidx.compose.material3.TopAppBar as M3TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import kotlin.math.roundToInt

private data class RetainedShot(
    val segment: ScriptSegment,
    val index: Int,
    val scrollState: ScrollState
)

/**
 * 暗色高对比提词与录音页：
 * - 切镜时稿件区与顶栏镜名/进度按方向横向滑动+淡入；
 * - 稿件区上下边缘渐隐遮罩、字号/速度平滑插值、防息屏与定速自动滚动；
 * - 录音主按钮支持麦克风↔停止方块形变与呼吸光晕，波形条停录平滑收束；
 * - 底部 64dp 上一镜/下一镜大触控区带按压弹簧反馈且不缩小热区。
 */
@OptIn(ExperimentalMaterial3Api::class)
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

    // 重录重置时滚回段首
    LaunchedEffect(scrollResetToken) {
        if (scrollResetToken > 0) {
            activeScrollState.scrollTo(0)
        }
    }

    // 停录后自动停止滚动
    LaunchedEffect(isRecording) {
        if (!isRecording) {
            isAutoScrolling = false
        }
    }

    // 兼容手动拖拽的平滑定速自动滚动（帧驱动，不触发整页重组）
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

    // 缓存近期镜头的文本、序号与滚动位置，切镜退场时不闪跳，编辑本镜时实时刷新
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

    MaterialTheme(colorScheme = TeleprompterDarkColorScheme) {
        M3Scaffold(
            containerColor = PromptBg,
            topBar = {
                M3TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = PromptSurface,
                        titleContentColor = PromptTextPrimary
                    ),
                    navigationIcon = {
                        M3TextButton(onClick = onBack) {
                            M3Text("← 返回", fontSize = 14.sp, color = AccentBlue)
                        }
                    },
                    title = {
                        AnimatedContent(
                            targetState = segment.id,
                            contentKey = { it },
                            transitionSpec = {
                                val targetIdx = shotCache[targetState]?.index ?: segmentIndex
                                val initialIdx = shotCache[initialState]?.index ?: segmentIndex
                                shotSlideTransitionSpec(forward = targetIdx >= initialIdx)
                            },
                            label = "teleprompter_header_shot"
                        ) { shotId ->
                            val displayed = shotCache[shotId]
                            val displayName = if (shotId == segment.id) {
                                segment.name
                            } else {
                                displayed?.segment?.name ?: segment.name
                            }
                            val displayIndex = if (shotId == segment.id) {
                                segmentIndex
                            } else {
                                displayed?.index ?: segmentIndex
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(enabled = !isRecording && !isSaving) {
                                        onRequestEditSegment()
                                    }
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                            ) {
                                M3Text(
                                    text = "$displayName.m4a",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                M3Text(
                                    text = "${displayIndex + 1}/$totalSegments",
                                    style = TextStyle(
                                        fontSize = 12.sp,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = PromptTextSecondary
                                )
                            }
                        }
                    },
                    actions = {
                        M3TextButton(
                            onClick = onRequestEditSegment,
                            enabled = !isRecording && !isSaving,
                            contentPadding = PaddingValues(horizontal = 10.dp)
                        ) {
                            M3Text("编辑本镜", fontSize = 13.sp)
                        }
                    }
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                // 回听进度条（平滑展开/收起）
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
                            .background(Color(0xFF12263A))
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            M3Text(
                                text = "回听 ${segment.name}.m4a",
                                color = Color(0xFFBAE6FD),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                            M3Text(
                                text = "${ScriptParser.formatDuration(playbackPositionMs)} / ${ScriptParser.formatDuration(playbackDurationMs)}",
                                color = Color(0xFFBAE6FD),
                                style = TextStyle(
                                    fontSize = 12.sp,
                                    fontFeatureSettings = "tnum"
                                )
                            )
                        }
                        LinearProgressIndicator(
                            progress = { animatedProgress },
                            modifier = Modifier.fillMaxWidth(),
                            color = Color(0xFF4DA6FF),
                            trackColor = Color(0xFF1E3A5F)
                        )
                    }
                }

                // 提词稿件阅读视窗（方向感知切镜动画 + 上下边缘渐隐遮罩）
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(PromptBg)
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
                                .padding(top = 68.dp, bottom = 260.dp)
                        ) {
                            M3Text(
                                text = displayText,
                                color = PromptTextPrimary,
                                fontSize = animatedFontSizeSp.sp,
                                lineHeight = (animatedFontSizeSp * 1.48f).sp,
                                fontWeight = FontWeight.Normal
                            )
                        }
                    }

                    // 顶部边缘渐隐遮罩
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .align(Alignment.TopCenter)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        PromptBg,
                                        PromptBg.copy(alpha = 0.78f),
                                        Color.Transparent
                                    )
                                )
                            )
                    )

                    // 底部边缘渐隐遮罩
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(74.dp)
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        PromptBg.copy(alpha = 0.84f),
                                        PromptBg
                                    )
                                )
                            )
                    )

                    // 轻柔视线基准参考线
                    M3HorizontalDivider(
                        color = Color(0xFF4DA6FF).copy(alpha = 0.24f),
                        thickness = 1.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 84.dp)
                    )
                }

                // 实时录音波形条（停录时波形平滑收束并淡出）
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

                // 底部录制控制区
                M3Surface(
                    color = PromptSurface,
                    tonalElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // 自动滚动与参数展开行
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val autoScrollInteraction = remember { MutableInteractionSource() }
                            M3FilledTonalButton(
                                onClick = { isAutoScrolling = !isAutoScrolling },
                                interactionSource = autoScrollInteraction,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.pressScaleAndHighlight(
                                    interactionSource = autoScrollInteraction,
                                    pressedScale = PromptMotion.PRESS_SCALE_BUTTON,
                                    highlightColor = Color.White,
                                    highlightShape = RoundedCornerShape(999.dp)
                                )
                            ) {
                                M3Text(
                                    text = if (isAutoScrolling) "暂停滚动" else "自动滚动",
                                    fontSize = 13.sp
                                )
                            }

                            val backTopInteraction = remember { MutableInteractionSource() }
                            M3OutlinedButton(
                                onClick = {
                                    scope.launch { activeScrollState.animateScrollTo(0) }
                                },
                                interactionSource = backTopInteraction,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.pressScaleAndHighlight(
                                    interactionSource = backTopInteraction,
                                    pressedScale = PromptMotion.PRESS_SCALE_BUTTON,
                                    highlightColor = Color.White,
                                    highlightShape = RoundedCornerShape(999.dp)
                                )
                            ) {
                                M3Text("回顶", fontSize = 13.sp)
                            }

                            Spacer(modifier = Modifier.weight(1f))

                            M3TextButton(
                                onClick = { showSliders = !showSliders },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                M3Text(
                                    text = if (showSliders) "收起参数" else "速度/字号",
                                    fontSize = 13.sp
                                )
                            }
                        }

                        // 速度与字号抽屉（平滑展开/收起 + 数值平滑过渡）
                        AnimatedVisibility(
                            visible = showSliders,
                            enter = expandVertically(PromptMotion.SpringIntSize) + fadeIn(tween(PromptMotion.MICRO_MS)),
                            exit = shrinkVertically(tween(PromptMotion.MICRO_MS)) + fadeOut(tween(140))
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    M3Text(
                                        text = "速度 ${animatedSpeedReadout.roundToInt()}",
                                        style = TextStyle(
                                            fontSize = 12.sp,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = PromptTextSecondary,
                                        modifier = Modifier.width(62.dp)
                                    )
                                    val speedSlider = remember {
                                        SliderState(settings.scrollSpeedDpPerSec, trackRange = 15f..150f)
                                    }
                                    speedSlider.value = settings.scrollSpeedDpPerSec
                                    M3Slider(
                                        state = speedSlider,
                                        onValueChange = {
                                            onSettingsChange(settings.copy(scrollSpeedDpPerSec = it))
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(30.dp)
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    M3Text(
                                        text = "字号 ${animatedFontSizeSp.roundToInt()}",
                                        style = TextStyle(
                                            fontSize = 12.sp,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = PromptTextSecondary,
                                        modifier = Modifier.width(62.dp)
                                    )
                                    val fontSlider = remember {
                                        SliderState(settings.fontSizeSp, trackRange = 24f..64f)
                                    }
                                    fontSlider.value = settings.fontSizeSp
                                    M3Slider(
                                        state = fontSlider,
                                        onValueChange = {
                                            onSettingsChange(settings.copy(fontSizeSp = it))
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(30.dp)
                                    )
                                }
                            }
                        }

                        M3HorizontalDivider(color = PromptSurfaceElevated)

                        // 核心录音/重录/回听控制行：右侧主录音按钮常驻以实现平滑形变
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
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        M3TextButton(
                                            onClick = {
                                                isAutoScrolling = false
                                                onCancelRecord()
                                            },
                                            enabled = !isSaving,
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            M3Text("放弃", color = PromptTextSecondary, fontSize = 13.sp)
                                        }

                                        val retakeInteraction = remember { MutableInteractionSource() }
                                        M3OutlinedButton(
                                            onClick = onReRecord,
                                            enabled = !isSaving,
                                            interactionSource = retakeInteraction,
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .pressScaleAndHighlight(
                                                    interactionSource = retakeInteraction,
                                                    enabled = !isSaving,
                                                    pressedScale = PromptMotion.PRESS_SCALE_BUTTON,
                                                    highlightColor = WarnAmber,
                                                    highlightShape = RoundedCornerShape(999.dp)
                                                )
                                        ) {
                                            M3Text(
                                                text = "录错重录",
                                                color = WarnAmber,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                } else {
                                    val playInteraction = remember { MutableInteractionSource() }
                                    val canPlay = recording != null && !isSaving
                                    M3FilledTonalButton(
                                        onClick = onTogglePlay,
                                        enabled = canPlay,
                                        interactionSource = playInteraction,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(44.dp)
                                            .pressScaleAndHighlight(
                                                interactionSource = playInteraction,
                                                enabled = canPlay,
                                                pressedScale = PromptMotion.PRESS_SCALE_BUTTON,
                                                highlightColor = Color.White,
                                                highlightShape = RoundedCornerShape(999.dp)
                                            )
                                    ) {
                                        if (isPlayingThisSegment) {
                                            StopGlyph(color = PromptTextPrimary, sizeDp = 10f)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            M3Text("停止回听", maxLines = 1)
                                        } else {
                                            PlayGlyph(color = PromptTextPrimary, sizeDp = 11f)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            val durText = recording?.let {
                                                " ${ScriptParser.formatDuration(it.durationMs)}"
                                            } ?: ""
                                            M3Text(
                                                text = "回听$durText",
                                                style = TextStyle(fontFeatureSettings = "tnum"),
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
                                modifier = Modifier.weight(1.22f)
                            )
                        }

                        // 底部大触控区（64dp 高度）：上一镜 / 下一镜，带按压缩放与轻高亮且保持完整触控热区
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val canGoPrev = !isSaving && segmentIndex > 0
                            val canGoNext = !isSaving && segmentIndex < totalSegments - 1

                            ShotNavButton(
                                primaryLabel = if (isRecording) "← 保存并上一镜" else "← 上一镜",
                                secondaryLabel = prevSegmentName,
                                enabled = canGoPrev,
                                onClick = {
                                    isAutoScrolling = false
                                    onSelectRelativeSegment(-1)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(64.dp)
                            )

                            ShotNavButton(
                                primaryLabel = if (isRecording) "保存并下一镜 →" else "下一镜 →",
                                secondaryLabel = nextSegmentName,
                                enabled = canGoNext,
                                onClick = {
                                    isAutoScrolling = false
                                    onSelectRelativeSegment(1)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(64.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 提词页底部大触控切镜按钮：外层固定 64dp 热区，内层绘制按压 0.968 弹簧缩放与轻高亮。
 */
@Composable
private fun ShotNavButton(
    primaryLabel: String,
    secondaryLabel: String?,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(modifier = modifier) {
        M3FilledTonalButton(
            onClick = onClick,
            enabled = enabled,
            interactionSource = interactionSource,
            shape = RoundedCornerShape(16.dp),
            colors = M3ButtonDefaults.filledTonalButtonColors(
                containerColor = PromptSurfaceElevated,
                contentColor = PromptTextPrimary,
                disabledContainerColor = PromptSurfaceElevated.copy(alpha = 0.4f),
                disabledContentColor = PromptTextSecondary.copy(alpha = 0.45f)
            ),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            modifier = Modifier
                .fillMaxSize()
                .pressScaleAndHighlight(
                    interactionSource = interactionSource,
                    enabled = enabled,
                    pressedScale = PromptMotion.PRESS_SCALE_BUTTON,
                    highlightColor = Color.White,
                    highlightShape = RoundedCornerShape(16.dp)
                )
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                M3Text(
                    text = primaryLabel,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
                if (secondaryLabel != null) {
                    M3Text(
                        text = secondaryLabel,
                        fontSize = 12.sp,
                        color = if (enabled) PromptTextSecondary else PromptTextSecondary.copy(alpha = 0.45f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
