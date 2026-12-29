package app.prompttake.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.prompttake.BannerMessage
import app.prompttake.BannerTone
import app.prompttake.RecordingInfo
import app.prompttake.ScriptParser
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator as MiuixInfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator as MiuixLinearProgressIndicator
import top.yukonga.miuix.kmp.basic.ProgressIndicatorDefaults
import top.yukonga.miuix.kmp.basic.Surface as MiuixSurface
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

/**
 * 顶部非遮挡悬浮横幅：纯 Miuix 容器与进度指示器，弹簧滑入+轻微缩放，消失上滑淡出。
 */
@Composable
fun TopBannerOverlay(
    message: BannerMessage?,
    modifier: Modifier = Modifier
) {
    var retainedMessage by remember { mutableStateOf(message) }
    if (message != null) {
        retainedMessage = message
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        AnimatedVisibility(
            visible = message != null,
            enter = slideInVertically(
                initialOffsetY = { -it - 24 },
                animationSpec = PromptMotion.SpringIntOffset
            ) + scaleIn(
                initialScale = 0.94f,
                animationSpec = PromptMotion.SpringGentle
            ) + fadeIn(tween(PromptMotion.BANNER_ENTER_MS)),
            exit = slideOutVertically(
                targetOffsetY = { -it - 24 },
                animationSpec = tween(PromptMotion.BANNER_EXIT_MS, easing = FastOutSlowInEasing)
            ) + scaleOut(
                targetScale = 0.96f,
                animationSpec = tween(PromptMotion.BANNER_EXIT_MS)
            ) + fadeOut(tween(PromptMotion.BANNER_EXIT_MS))
        ) {
            val current = retainedMessage ?: return@AnimatedVisibility
            val containerColor by animateColorAsState(
                targetValue = when (current.tone) {
                    BannerTone.SUCCESS -> Color(0xFF14532D)
                    BannerTone.ERROR -> Color(0xFF7F1D1D)
                    BannerTone.LOADING -> Color(0xFF1E3A5F)
                    BannerTone.INFO -> Color(0xFF1F2937)
                },
                animationSpec = PromptMotion.SpringColor,
                label = "banner_bg"
            )
            val dotColor by animateColorAsState(
                targetValue = when (current.tone) {
                    BannerTone.SUCCESS -> Color(0xFF4ADE80)
                    BannerTone.ERROR -> Color(0xFFFCA5A5)
                    BannerTone.LOADING -> Color(0xFF60A5FA)
                    BannerTone.INFO -> Color(0xFF93C5FD)
                },
                animationSpec = PromptMotion.SpringColor,
                label = "banner_dot"
            )

            MiuixSurface(
                color = containerColor.copy(alpha = 0.96f),
                shape = RoundedCornerShape(16.dp),
                shadowElevation = 6.dp
            ) {
                Column(modifier = Modifier.clip(RoundedCornerShape(16.dp))) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (current.tone == BannerTone.LOADING) {
                            MiuixInfiniteProgressIndicator(
                                color = dotColor,
                                size = 16.dp,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                        }
                        MiuixText(
                            text = current.text,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (current.tone == BannerTone.LOADING) {
                        MiuixLinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            progress = null,
                            height = 2.5.dp,
                            colors = ProgressIndicatorDefaults.progressIndicatorColors(
                                foregroundColor = dotColor,
                                backgroundColor = Color.White.copy(alpha = 0.14f)
                            )
                        )
                    }
                }
            }
        }
    }
}

private data class PillState(val playing: Boolean, val durationMs: Long?)

/**
 * 分镜录制状态胶囊：未录 / 已录 / 播放中切换时带缩放+淡入过渡与颜色渐变。
 */
@Composable
fun StatusPill(
    recording: RecordingInfo?,
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = MiuixTheme.colorScheme
    val state = PillState(isPlaying, recording?.durationMs)
    val dotColor by animateColorAsState(
        targetValue = when {
            isPlaying -> colors.primary
            recording != null -> RecordedGreen
            else -> colors.onSurfaceVariantSummary.copy(alpha = 0.55f)
        },
        animationSpec = PromptMotion.SpringColor,
        label = "status_dot_color"
    )
    val pillBgColor by animateColorAsState(
        targetValue = when {
            isPlaying -> colors.primary.copy(alpha = 0.14f)
            recording != null -> RecordedGreen.copy(alpha = 0.12f)
            else -> colors.secondaryVariant
        },
        animationSpec = PromptMotion.SpringColor,
        label = "status_pill_bg"
    )

    AnimatedContent(
        targetState = state,
        transitionSpec = {
            ContentTransform(
                targetContentEnter = scaleIn(
                    initialScale = 0.86f,
                    animationSpec = PromptMotion.SpringSnappy
                ) + fadeIn(tween(PromptMotion.MICRO_MS)),
                initialContentExit = scaleOut(
                    targetScale = 0.90f,
                    animationSpec = tween(130)
                ) + fadeOut(tween(130))
            )
        },
        modifier = modifier,
        label = "status_pill_transition"
    ) { status ->
        val label = when {
            status.playing -> "播放中"
            status.durationMs != null -> "已录 ${ScriptParser.formatDuration(status.durationMs)}"
            else -> "未录"
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(pillBgColor)
                .padding(horizontal = 9.dp, vertical = 4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            MiuixText(
                text = label,
                style = TextStyle(
                    fontSize = 12.sp,
                    fontWeight = if (status.durationMs != null || status.playing) FontWeight.Medium else FontWeight.Normal,
                    fontFeatureSettings = "tnum"
                ),
                color = when {
                    status.playing -> colors.primary
                    status.durationMs != null -> colors.onSurfaceContainer
                    else -> colors.onSurfaceVariantSummary
                }
            )
        }
    }
}

/**
 * 项目完成度动画圆环：弹簧过渡弧长与百分比数字，全部录完时转为完成绿。
 */
@Composable
fun ProjectProgressRing(
    recordedCount: Int,
    totalCount: Int,
    modifier: Modifier = Modifier
) {
    val colors = MiuixTheme.colorScheme
    val targetFraction = if (totalCount <= 0) {
        0f
    } else {
        (recordedCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f)
    }
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = PromptMotion.SpringGentle,
        label = "ring_progress"
    )
    val animatedPercent by animateIntAsState(
        targetValue = (targetFraction * 100f).roundToInt(),
        animationSpec = tween(PromptMotion.STATE_MORPH_MS),
        label = "ring_percent"
    )
    val isComplete = totalCount > 0 && recordedCount >= totalCount
    val activeColor by animateColorAsState(
        targetValue = if (isComplete) RecordedGreen else colors.primary,
        animationSpec = PromptMotion.SpringColor,
        label = "ring_color"
    )
    val trackColor = colors.dividerLine.copy(alpha = 0.55f)

    Box(
        modifier = modifier.size(50.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 4.5.dp.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(
                width = (size.width - strokePx).coerceAtLeast(0f),
                height = (size.height - strokePx).coerceAtLeast(0f)
            )
            if (arcSize.width <= 0f || arcSize.height <= 0f) return@Canvas

            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            val sweep = (360f * animatedFraction).coerceIn(0f, 360f)
            if (sweep > 0.5f) {
                drawArc(
                    color = activeColor,
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }

        MiuixText(
            text = "$animatedPercent%",
            style = TextStyle(
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum"
            ),
            color = if (isComplete) RecordedGreen else colors.onSurfaceContainer
        )
    }
}

/**
 * 录音主按钮：与 Miuix Button 统一圆角（16dp ↔ 录制态 14dp）和高度（48dp），
 * 附带麦克风↔停止方块形变与独立重组的呼吸光晕。
 */
@Composable
fun MorphingRecordButton(
    isRecording: Boolean,
    isSaving: Boolean,
    hasExistingRecording: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MiuixTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val enabled = !isSaving

    val containerColor by animateColorAsState(
        targetValue = when {
            isSaving -> colors.primary.copy(alpha = 0.60f)
            isRecording -> colors.primary.copy(alpha = 0.90f)
            else -> colors.primary
        },
        animationSpec = PromptMotion.SpringColor,
        label = "record_btn_color"
    )
    val contentColor = colors.onPrimary
    val cornerRadius by animateDpAsState(
        targetValue = if (isRecording) 14.dp else 16.dp,
        animationSpec = PromptMotion.SpringDp,
        label = "record_btn_corner"
    )
    val labelText = when {
        isSaving -> "保存中..."
        isRecording -> "停止保存"
        hasExistingRecording -> "重录"
        else -> "开始录制"
    }

    Box(
        modifier = modifier.height(48.dp),
        contentAlignment = Alignment.Center
    ) {
        if (isRecording && !isSaving) {
            RecordingHaloLayer(
                cornerRadiusDp = cornerRadius.value,
                haloColor = colors.primary,
                modifier = Modifier.fillMaxSize()
            )
        }

        MiuixSurface(
            color = containerColor,
            contentColor = contentColor,
            shape = RoundedCornerShape(cornerRadius),
            shadowElevation = if (isRecording) 3.dp else 0.dp,
            modifier = Modifier
                .fillMaxSize()
                .pressScaleAndHighlight(
                    interactionSource = interactionSource,
                    enabled = enabled,
                    pressedScale = PromptMotion.PRESS_SCALE_BUTTON,
                    highlightColor = contentColor,
                    highlightShape = RoundedCornerShape(cornerRadius)
                )
                .clip(RoundedCornerShape(cornerRadius))
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    enabled = enabled,
                    onClick = onClick
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                MorphingMicStopGlyph(
                    isRecording = isRecording,
                    color = contentColor,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                AnimatedContent(
                    targetState = labelText,
                    transitionSpec = {
                        ContentTransform(
                            targetContentEnter = fadeIn(tween(PromptMotion.MICRO_MS)),
                            initialContentExit = fadeOut(tween(120))
                        )
                    },
                    label = "record_btn_label"
                ) { text ->
                    MiuixText(
                        text = text,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * 录音按钮外圈呼吸扩散光晕，独立持有 infiniteTransition 避免父级重组。
 */
@Composable
private fun RecordingHaloLayer(
    cornerRadiusDp: Float,
    haloColor: Color,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "record_halo_transition")
    val progress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = PromptMotion.RECORD_HALO_PULSE_MS,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "record_halo_progress"
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val expand = 6.dp.toPx() * progress
        val alpha = ((1f - progress) * 0.34f).coerceIn(0f, 0.34f)
        val strokeWidth = (2.2.dp.toPx() * (1f - 0.35f * progress)).coerceAtLeast(1f)
        val radiusPx = (cornerRadiusDp.dp.toPx() + expand * 0.5f).coerceAtLeast(0f)

        val rectLeft = (expand * 0.15f)
        val rectTop = (expand * 0.15f)
        val rectWidth = (w - rectLeft * 2f).coerceAtLeast(0f)
        val rectHeight = (h - rectTop * 2f).coerceAtLeast(0f)

        drawRoundRect(
            color = haloColor.copy(alpha = alpha),
            topLeft = Offset(rectLeft, rectTop),
            size = Size(rectWidth, rectHeight),
            cornerRadius = CornerRadius(radiusPx, radiusPx),
            style = Stroke(width = strokeWidth)
        )
    }
}

/**
 * 圆形麦克风 ↔ 圆角方形停止图标的连续弹簧形变画布。
 */
@Composable
private fun MorphingMicStopGlyph(
    isRecording: Boolean,
    color: Color,
    modifier: Modifier = Modifier
) {
    val morph by animateFloatAsState(
        targetValue = if (isRecording) 1f else 0f,
        animationSpec = PromptMotion.SpringSnappy,
        label = "mic_stop_morph"
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val cx = w / 2f
        val cy = h / 2f
        val t = morph.coerceIn(0f, 1f)

        val micW = w * 0.36f
        val micH = h * 0.52f
        val stopSide = minOf(w, h) * 0.58f

        val rectW = micW + (stopSide - micW) * t
        val rectH = micH + (stopSide - micH) * t
        val micCenterY = h * 0.36f
        val rectCenterY = micCenterY + (cy - micCenterY) * t

        val micCorner = micW / 2f
        val stopCorner = stopSide * 0.24f
        val corner = micCorner + (stopCorner - micCorner) * t

        drawRoundRect(
            color = color,
            topLeft = Offset(cx - rectW / 2f, rectCenterY - rectH / 2f),
            size = Size(rectW, rectH),
            cornerRadius = CornerRadius(corner, corner)
        )

        val micAccessoryAlpha = (1f - t * 1.45f).coerceIn(0f, 1f)
        if (micAccessoryAlpha > 0.01f) {
            val strokeW = (w * 0.10f).coerceIn(1.6f, 2.6f)
            val arcRadius = w * 0.32f
            val arcCenterY = h * 0.45f
            drawArc(
                color = color.copy(alpha = micAccessoryAlpha),
                startAngle = 12f,
                sweepAngle = 156f,
                useCenter = false,
                topLeft = Offset(cx - arcRadius, arcCenterY - arcRadius),
                size = Size(arcRadius * 2f, arcRadius * 2f),
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )
            val stemTop = arcCenterY + arcRadius
            val stemBottom = (h * 0.90f).coerceAtLeast(stemTop)
            drawLine(
                color = color.copy(alpha = micAccessoryAlpha),
                start = Offset(cx, stemTop),
                end = Offset(cx, stemBottom),
                strokeWidth = strokeW,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
internal fun StopGlyph(color: Color, sizeDp: Float) {
    Canvas(modifier = Modifier.size(sizeDp.dp)) {
        val corner = (size.minDimension * 0.22f).coerceAtLeast(1f)
        drawRoundRect(
            color = color,
            cornerRadius = CornerRadius(corner, corner)
        )
    }
}

@Composable
internal fun PlayGlyph(color: Color, sizeDp: Float) {
    Canvas(modifier = Modifier.size(sizeDp.dp)) {
        val path = Path().apply {
            moveTo(0f, 0f)
            lineTo(size.width, size.height / 2f)
            lineTo(0f, size.height)
            close()
        }
        drawPath(path = path, color = color)
    }
}

/** 极简返回箭头（2dp 圆头描边，匹配 HyperOS / Miuix 视觉规范）。 */
@Composable
internal fun BackIcon(color: Color, modifier: Modifier = Modifier.size(22.dp)) {
    Canvas(modifier = modifier) {
        val stroke = 2.dp.toPx()
        val path = Path().apply {
            moveTo(size.width * 0.64f, size.height * 0.20f)
            lineTo(size.width * 0.34f, size.height * 0.50f)
            lineTo(size.width * 0.64f, size.height * 0.80f)
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

/** 极简编辑铅笔图标（2dp 圆头描边）。 */
@Composable
internal fun EditIcon(color: Color, modifier: Modifier = Modifier.size(20.dp)) {
    Canvas(modifier = modifier) {
        val stroke = 1.9.dp.toPx()
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.22f, h * 0.78f)
            lineTo(w * 0.26f, h * 0.58f)
            lineTo(w * 0.66f, h * 0.18f)
            lineTo(w * 0.82f, h * 0.34f)
            lineTo(w * 0.42f, h * 0.74f)
            close()
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawLine(
            color = color,
            start = Offset(w * 0.56f, h * 0.28f),
            end = Offset(w * 0.72f, h * 0.44f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
    }
}

/** 极简竖向三点更多图标。 */
@Composable
internal fun MoreIcon(color: Color, modifier: Modifier = Modifier.size(22.dp)) {
    Canvas(modifier = modifier) {
        val r = 1.8.dp.toPx()
        val cx = size.width / 2f
        drawCircle(color = color, radius = r, center = Offset(cx, size.height * 0.24f))
        drawCircle(color = color, radius = r, center = Offset(cx, size.height * 0.50f))
        drawCircle(color = color, radius = r, center = Offset(cx, size.height * 0.76f))
    }
}

/** 自动滚动图标：播放/暂停状态极简描边。 */
@Composable
internal fun AutoScrollIcon(
    isScrolling: Boolean,
    color: Color,
    modifier: Modifier = Modifier.size(16.dp)
) {
    Canvas(modifier = modifier) {
        val stroke = 1.8.dp.toPx()
        val w = size.width
        val h = size.height
        if (isScrolling) {
            drawLine(
                color = color,
                start = Offset(w * 0.34f, h * 0.22f),
                end = Offset(w * 0.34f, h * 0.78f),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
            drawLine(
                color = color,
                start = Offset(w * 0.66f, h * 0.22f),
                end = Offset(w * 0.66f, h * 0.78f),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
        } else {
            val path = Path().apply {
                moveTo(w * 0.28f, h * 0.20f)
                lineTo(w * 0.80f, h * 0.50f)
                lineTo(w * 0.28f, h * 0.80f)
                close()
            }
            drawPath(
                path = path,
                color = color,
                style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}

/** 回到顶部图标。 */
@Composable
internal fun ToTopIcon(color: Color, modifier: Modifier = Modifier.size(16.dp)) {
    Canvas(modifier = modifier) {
        val stroke = 1.8.dp.toPx()
        val w = size.width
        val h = size.height
        drawLine(
            color = color,
            start = Offset(w * 0.22f, h * 0.20f),
            end = Offset(w * 0.78f, h * 0.20f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = color,
            start = Offset(w * 0.50f, h * 0.82f),
            end = Offset(w * 0.50f, h * 0.34f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        val path = Path().apply {
            moveTo(w * 0.28f, h * 0.52f)
            lineTo(w * 0.50f, h * 0.32f)
            lineTo(w * 0.72f, h * 0.52f)
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

/** 极简加号图标（2.2dp 圆头描边）。 */
@Composable
internal fun PlusIcon(color: Color, modifier: Modifier = Modifier.size(24.dp)) {
    Canvas(modifier = modifier) {
        val stroke = 2.2.dp.toPx()
        val w = size.width
        val h = size.height
        drawLine(
            color = color,
            start = Offset(w * 0.50f, h * 0.20f),
            end = Offset(w * 0.50f, h * 0.80f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = color,
            start = Offset(w * 0.20f, h * 0.50f),
            end = Offset(w * 0.80f, h * 0.50f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
    }
}

/** 参数调节滑杆图标。 */
@Composable
internal fun TuneIcon(color: Color, modifier: Modifier = Modifier.size(16.dp)) {
    Canvas(modifier = modifier) {
        val stroke = 1.7.dp.toPx()
        val w = size.width
        val h = size.height
        val y1 = h * 0.30f
        val y2 = h * 0.70f
        val r = 2.2.dp.toPx()
        drawLine(color, Offset(w * 0.14f, y1), Offset(w * 0.86f, y1), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.14f, y2), Offset(w * 0.86f, y2), stroke, StrokeCap.Round)
        drawCircle(color = color, radius = r, center = Offset(w * 0.36f, y1))
        drawCircle(color = color, radius = r, center = Offset(w * 0.64f, y2))
    }
}
