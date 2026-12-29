package app.prompttake.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.prompttake.ScriptParser
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.PI
import kotlin.math.sin

private const val DEFAULT_WAVEFORM_BAR_COUNT = 44

/**
 * 实时录音波形条：包含独立重组的呼吸红点、等宽计时器以及弹簧插值的渐变波形柱；
 * 停录时柱体平滑收束至基线并随外层容器淡出。
 */
@Composable
fun RecordingWaveformStrip(
    isRecording: Boolean,
    elapsedMs: Long,
    amplitudes: List<Float>,
    modifier: Modifier = Modifier
) {
    // 保留停录前最后一帧样本与计时，确保收束淡出期间画面连续无闪白
    var retainedSamples by remember {
        mutableStateOf(List(DEFAULT_WAVEFORM_BAR_COUNT) { 0.06f })
    }
    var retainedElapsedMs by remember { mutableLongStateOf(0L) }

    if (isRecording) {
        if (amplitudes.isNotEmpty()) {
            retainedSamples = amplitudes
        }
        retainedElapsedMs = elapsedMs
    }

    val colors = MiuixTheme.colorScheme
    val cardBg = RecordRed.copy(alpha = 0.10f).compositeOver(colors.surfaceContainer)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BreathingRecordDot(active = isRecording)
            MiuixText(
                text = if (isRecording) {
                    "录音中 ${ScriptParser.formatDuration(retainedElapsedMs)}"
                } else {
                    "保存中 ${ScriptParser.formatDuration(retainedElapsedMs)}"
                },
                color = Color(0xFFFCA5A5),
                style = TextStyle(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum"
                )
            )
        }

        SmoothWaveformCanvas(
            amplitudes = retainedSamples,
            isActive = isRecording,
            barCount = DEFAULT_WAVEFORM_BAR_COUNT,
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
        )
    }
}

/**
 * 独立作用域的呼吸红点，避免高频动画引起父级重组。
 */
@Composable
private fun BreathingRecordDot(active: Boolean) {
    val infiniteTransition = rememberInfiniteTransition(label = "record_dot_pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.28f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = PromptMotion.RECORD_DOT_PULSE_MS,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "record_dot_alpha"
    )
    Canvas(modifier = Modifier.size(10.dp)) {
        val alpha = if (active) pulseAlpha else 0.45f
        drawCircle(color = RecordRed.copy(alpha = alpha))
    }
}

/**
 * 弹簧插值波形画布：
 * - 每根柱高使用 animateFloatAsState(SpringWaveform)，且仅在 Canvas DrawScope 中读取状态值，
 *   将每帧刷新隔离在绘制阶段而不触发页面重组。
 * - 柱体圆角 + 录音红到暖橙水平渐变，最新一柱带暖色高亮光晕。
 * - 停录时所有目标高度回落至 0.05f，实现自然收束。
 */
@Composable
private fun SmoothWaveformCanvas(
    amplitudes: List<Float>,
    isActive: Boolean,
    barCount: Int,
    modifier: Modifier = Modifier
) {
    val animatedBars = List(barCount) { index ->
        val target = if (isActive) {
            amplitudes.getOrElse(index) { 0.06f }.coerceIn(0.05f, 1f)
        } else {
            0.05f
        }
        animateFloatAsState(
            targetValue = target,
            animationSpec = PromptMotion.SpringWaveform,
            label = "waveform_bar_$index"
        )
    }

    Canvas(modifier = modifier) {
        val totalWidth = size.width
        val totalHeight = size.height
        if (totalWidth <= 0f || totalHeight <= 0f || barCount <= 0) return@Canvas

        val centerY = totalHeight / 2f
        val slotWidth = totalWidth / barCount
        val barWidth = (slotWidth * 0.56f).coerceIn(2f, 7.5f)
        val corner = CornerRadius(barWidth / 2f, barWidth / 2f)

        // 柔和中心基线
        drawLine(
            color = Color(0xFFFCA5A5).copy(alpha = 0.16f),
            start = Offset(0f, centerY),
            end = Offset(totalWidth, centerY),
            strokeWidth = 1f
        )

        val gradientBrush = Brush.horizontalGradient(
            colors = listOf(
                RecordRed.copy(alpha = 0.52f),
                RecordRed.copy(alpha = 0.88f),
                RecordWarmOrange
            ),
            startX = 0f,
            endX = totalWidth
        )

        for (idx in 0 until barCount) {
            val amp = animatedBars[idx].value.coerceIn(0.05f, 1f)
            val barHeight = (totalHeight * 0.92f * amp).coerceIn(4f, totalHeight)
            val left = (idx * slotWidth + (slotWidth - barWidth) / 2f)
                .coerceIn(0f, (totalWidth - barWidth).coerceAtLeast(0f))
            val top = (centerY - barHeight / 2f)
                .coerceIn(0f, (totalHeight - barHeight).coerceAtLeast(0f))
            val isLatest = idx == barCount - 1

            if (isLatest && isActive) {
                // 最新一柱柔和外光晕 + 暖白高亮
                val glowWidth = (barWidth * 1.9f).coerceAtMost(slotWidth)
                val glowLeft = (idx * slotWidth + (slotWidth - glowWidth) / 2f)
                    .coerceIn(0f, (totalWidth - glowWidth).coerceAtLeast(0f))
                drawRoundRect(
                    color = RecordWarmOrange.copy(alpha = 0.30f),
                    topLeft = Offset(glowLeft, top),
                    size = Size(glowWidth, barHeight),
                    cornerRadius = CornerRadius(glowWidth / 2f, glowWidth / 2f)
                )
                drawRoundRect(
                    color = RecordHighlight,
                    topLeft = Offset(left, top),
                    size = Size(barWidth, barHeight),
                    cornerRadius = corner
                )
            } else {
                val recencyAlpha = 0.42f + 0.58f * ((idx + 1).toFloat() / barCount.toFloat())
                drawRoundRect(
                    brush = gradientBrush,
                    topLeft = Offset(left, top),
                    size = Size(barWidth, barHeight),
                    cornerRadius = corner,
                    alpha = recencyAlpha
                )
            }
        }
    }
}

/**
 * 初始页品牌视觉画布：纯 Canvas 绘制抽象麦克风与对称呼吸声波，
 * 零图片资源，独立持有无限动画以避免引起整页重组。
 */
@Composable
fun BrandHeroVisual(
    accentColor: Color,
    secondaryColor: Color,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "brand_hero_breathe")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = PromptMotion.BRAND_BREATHE_MS,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "brand_phase"
    )
    val breathe by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = PromptMotion.BRAND_BREATHE_MS,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "brand_breathe"
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val cx = w / 2f
        val cy = h / 2f
        val minDim = minOf(w, h)

        // 柔和径向呼吸光晕
        val outerRadius = minDim * (0.42f + 0.06f * breathe)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    accentColor.copy(alpha = 0.18f + 0.06f * breathe),
                    accentColor.copy(alpha = 0.05f),
                    Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = outerRadius
            ),
            radius = outerRadius,
            center = Offset(cx, cy)
        )

        // 左右对称抽象声波柱
        val sideBarCount = 6
        val micSafeHalfWidth = minDim * 0.24f
        val availableSideWidth = (cx - micSafeHalfWidth - 12f).coerceAtLeast(0f)
        if (availableSideWidth > 16f) {
            val step = availableSideWidth / sideBarCount
            val barWidth = (step * 0.42f).coerceIn(3f, 6.5f)
            val corner = CornerRadius(barWidth / 2f, barWidth / 2f)
            for (i in 0 until sideBarCount) {
                val distRatio = (i + 1).toFloat() / sideBarCount.toFloat()
                val wave = 0.5f + 0.5f * sin(phase - i * 0.65f)
                val envelope = 1f - distRatio * 0.55f
                val barHeight = (minDim * (0.14f + 0.34f * wave * envelope))
                    .coerceIn(6f, h * 0.72f)
                val barAlpha = (0.22f + 0.46f * envelope * (0.7f + 0.3f * wave)).coerceIn(0.15f, 0.78f)
                val offset = micSafeHalfWidth + i * step + step * 0.3f

                val rightLeft = (cx + offset - barWidth / 2f)
                    .coerceIn(0f, (w - barWidth).coerceAtLeast(0f))
                val leftLeft = (cx - offset - barWidth / 2f)
                    .coerceIn(0f, (w - barWidth).coerceAtLeast(0f))
                val top = (cy - barHeight / 2f).coerceIn(0f, (h - barHeight).coerceAtLeast(0f))

                drawRoundRect(
                    color = accentColor.copy(alpha = barAlpha),
                    topLeft = Offset(rightLeft, top),
                    size = Size(barWidth, barHeight),
                    cornerRadius = corner
                )
                drawRoundRect(
                    color = accentColor.copy(alpha = barAlpha),
                    topLeft = Offset(leftLeft, top),
                    size = Size(barWidth, barHeight),
                    cornerRadius = corner
                )
            }
        }

        // 中心圆形徽章底座
        val badgeRadius = minDim * 0.25f
        drawCircle(
            color = accentColor.copy(alpha = 0.14f),
            radius = badgeRadius * (1.05f + 0.04f * breathe),
            center = Offset(cx, cy)
        )
        drawCircle(
            color = accentColor,
            radius = badgeRadius * 0.86f,
            center = Offset(cx, cy)
        )

        // 中心极简麦克风图标
        val capsuleW = badgeRadius * 0.52f
        val capsuleH = badgeRadius * 0.86f
        val capsuleTop = cy - capsuleH * 0.62f
        drawRoundRect(
            color = secondaryColor,
            topLeft = Offset(cx - capsuleW / 2f, capsuleTop),
            size = Size(capsuleW, capsuleH),
            cornerRadius = CornerRadius(capsuleW / 2f, capsuleW / 2f)
        )

        val arcRadius = capsuleW * 0.88f
        val arcCenterY = capsuleTop + capsuleH * 0.68f
        val strokeW = (minDim * 0.028f).coerceIn(2.2f, 4f)
        drawArc(
            color = secondaryColor,
            startAngle = 15f,
            sweepAngle = 150f,
            useCenter = false,
            topLeft = Offset(cx - arcRadius, arcCenterY - arcRadius),
            size = Size(arcRadius * 2f, arcRadius * 2f),
            style = Stroke(width = strokeW, cap = StrokeCap.Round)
        )
        val stemTop = arcCenterY + arcRadius
        val stemBottom = (stemTop + badgeRadius * 0.22f).coerceAtMost(cy + badgeRadius * 0.68f)
        drawLine(
            color = secondaryColor,
            start = Offset(cx, stemTop),
            end = Offset(cx, stemBottom),
            strokeWidth = strokeW,
            cap = StrokeCap.Round
        )
    }
}

/**
 * 空分镜状态的轻量呼吸声波图标（纯 Canvas 绘制）。
 */
@Composable
fun EmptyShotVisual(
    accentColor: Color,
    mutedColor: Color,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "empty_shot_breathe")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = PromptMotion.EMPTY_BREATHE_MS,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "empty_pulse"
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val cx = w / 2f
        val cy = h / 2f
        val radius = minOf(w, h) * 0.44f

        drawCircle(
            color = accentColor.copy(alpha = 0.08f + 0.06f * pulse),
            radius = radius * (0.94f + 0.06f * pulse),
            center = Offset(cx, cy)
        )

        val bars = floatArrayOf(0.32f, 0.62f, 0.88f, 0.56f, 0.34f)
        val barWidth = (w * 0.065f).coerceIn(3f, 6f)
        val gap = barWidth * 1.1f
        val totalBarsWidth = bars.size * barWidth + (bars.size - 1) * gap
        val startX = cx - totalBarsWidth / 2f
        val corner = CornerRadius(barWidth / 2f, barWidth / 2f)

        bars.forEachIndexed { idx, ratio ->
            val dynamicScale = 0.86f + 0.14f * sin((pulse * PI + idx * 0.7).toFloat())
            val bh = (h * 0.46f * ratio * dynamicScale).coerceIn(6f, h * 0.58f)
            val x = (startX + idx * (barWidth + gap)).coerceIn(0f, (w - barWidth).coerceAtLeast(0f))
            val y = (cy - bh / 2f).coerceIn(0f, (h - bh).coerceAtLeast(0f))
            val color = if (idx == 2) accentColor.copy(alpha = 0.85f) else mutedColor.copy(alpha = 0.55f)
            drawRoundRect(
                color = color,
                topLeft = Offset(x, y),
                size = Size(barWidth, bh),
                cornerRadius = corner
            )
        }
    }
}
