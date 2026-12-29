package app.prompttake.ui

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 全局动效参数表：统一管控时长、弹簧阻尼与按压缩放比例，
 * 保持 HyperOS / Miuix 风格的克制弹性与顺滑体感。
 */
object PromptMotion {
    // 页面与分镜转场时长（280-380ms）
    const val PAGE_ENTER_MS = 320
    const val PAGE_EXIT_MS = 240
    const val TELEPROMPTER_ENTER_MS = 340
    const val TELEPROMPTER_EXIT_MS = 280
    const val SHOT_ENTER_MS = 280
    const val SHOT_EXIT_MS = 200

    // 微交互与弹窗时长（150-250ms）
    const val MICRO_MS = 180
    const val STATE_MORPH_MS = 220
    const val DIALOG_ENTER_MS = 220
    const val DIALOG_EXIT_MS = 170
    const val BANNER_ENTER_MS = 240
    const val BANNER_EXIT_MS = 190
    const val WAVEFORM_EXIT_MS = 240

    // 列表入场交错参数（每项 38ms，上限封顶避免长列表拖沓）
    const val STAGGER_STEP_MS = 38
    const val STAGGER_MAX_ITEMS = 6
    const val STAGGER_ENTER_MS = 260

    // 呼吸循环周期
    const val RECORD_DOT_PULSE_MS = 680
    const val RECORD_HALO_PULSE_MS = 1350
    const val BRAND_BREATHE_MS = 3200
    const val EMPTY_BREATHE_MS = 2600

    // 缩放与高亮比例
    const val PRESS_SCALE_CARD = 0.974f
    const val PRESS_SCALE_BUTTON = 0.968f
    const val PRESS_HIGHLIGHT_ALPHA = 0.08f
    const val DIALOG_INITIAL_SCALE = 0.92f
    const val PAGE_BACKGROUND_SCALE = 0.97f

    // 弹簧规格（dampingRatio 0.82-0.88，克制回弹）
    val SpringPress: FiniteAnimationSpec<Float> = spring(
        dampingRatio = 0.82f,
        stiffness = 520f
    )
    val SpringGentle: FiniteAnimationSpec<Float> = spring(
        dampingRatio = 0.86f,
        stiffness = 360f
    )
    val SpringSnappy: FiniteAnimationSpec<Float> = spring(
        dampingRatio = 0.84f,
        stiffness = 460f
    )
    val SpringWaveform: FiniteAnimationSpec<Float> = spring(
        dampingRatio = 0.82f,
        stiffness = 320f
    )
    val SpringDp: FiniteAnimationSpec<Dp> = spring(
        dampingRatio = 0.85f,
        stiffness = 420f
    )
    val SpringColor: FiniteAnimationSpec<Color> = spring(
        dampingRatio = 0.88f,
        stiffness = 400f
    )
    val SpringIntOffset: FiniteAnimationSpec<IntOffset> = spring(
        dampingRatio = 0.86f,
        stiffness = 380f
    )
    val SpringIntSize: FiniteAnimationSpec<IntSize> = spring(
        dampingRatio = 0.86f,
        stiffness = 400f
    )
}

/**
 * 顶层页面路由枚举，用于方向感知的页面转场动画。
 */
enum class AppRoute(val depth: Int) {
    HOME(0),
    CREATE_PROJECT(1),
    PROJECT(1),
    TELEPROMPTER(2)
}

/**
 * 主页面间的方向感知转场规则：
 * - 初始页 ↔ 项目页：水平滑入 + 淡入，返回反向。
 * - 项目页 ↔ 提词页：进入提词页柔和上浮淡入，退出提词页柔和下沉淡出。
 */
fun AnimatedContentTransitionScope<AppRoute>.appRouteTransitionSpec(): ContentTransform {
    val enteringTeleprompter = targetState == AppRoute.TELEPROMPTER &&
        initialState != AppRoute.TELEPROMPTER
    val exitingTeleprompter = initialState == AppRoute.TELEPROMPTER &&
        targetState != AppRoute.TELEPROMPTER

    if (enteringTeleprompter) {
        return ContentTransform(
            targetContentEnter = slideInVertically(
                animationSpec = tween(PromptMotion.TELEPROMPTER_ENTER_MS, easing = FastOutSlowInEasing),
                initialOffsetY = { it / 6 }
            ) + fadeIn(tween(PromptMotion.TELEPROMPTER_ENTER_MS - 60)),
            initialContentExit = scaleOut(
                targetScale = PromptMotion.PAGE_BACKGROUND_SCALE,
                animationSpec = tween(PromptMotion.TELEPROMPTER_ENTER_MS, easing = FastOutSlowInEasing)
            ) + fadeOut(tween(PromptMotion.PAGE_EXIT_MS)),
            targetContentZIndex = 1f
        )
    }

    if (exitingTeleprompter) {
        return ContentTransform(
            targetContentEnter = scaleIn(
                initialScale = PromptMotion.PAGE_BACKGROUND_SCALE,
                animationSpec = tween(PromptMotion.TELEPROMPTER_EXIT_MS, easing = FastOutSlowInEasing)
            ) + fadeIn(tween(PromptMotion.TELEPROMPTER_EXIT_MS)),
            initialContentExit = slideOutVertically(
                animationSpec = tween(PromptMotion.TELEPROMPTER_EXIT_MS, easing = FastOutSlowInEasing),
                targetOffsetY = { it / 6 }
            ) + fadeOut(tween(PromptMotion.TELEPROMPTER_EXIT_MS - 40)),
            targetContentZIndex = -1f
        )
    }

    val forward = targetState.depth >= initialState.depth
    return ContentTransform(
        targetContentEnter = slideInHorizontally(
            animationSpec = tween(PromptMotion.PAGE_ENTER_MS, easing = FastOutSlowInEasing),
            initialOffsetX = { width -> if (forward) width / 5 else -width / 5 }
        ) + fadeIn(tween(PromptMotion.PAGE_ENTER_MS - 60)),
        initialContentExit = slideOutHorizontally(
            animationSpec = tween(PromptMotion.PAGE_EXIT_MS, easing = FastOutSlowInEasing),
            targetOffsetX = { width -> if (forward) -width / 8 else width / 8 }
        ) + fadeOut(tween(PromptMotion.PAGE_EXIT_MS)),
        targetContentZIndex = if (forward) 1f else 0f
    )
}

/**
 * 提词页内上一镜 / 下一镜的方向感知横向滑动 + 淡入转场。
 */
fun shotSlideTransitionSpec(forward: Boolean): ContentTransform {
    return ContentTransform(
        targetContentEnter = slideInHorizontally(
            animationSpec = tween(PromptMotion.SHOT_ENTER_MS, easing = FastOutSlowInEasing),
            initialOffsetX = { width -> if (forward) width / 4 else -width / 4 }
        ) + fadeIn(tween(PromptMotion.SHOT_ENTER_MS - 40)),
        initialContentExit = slideOutHorizontally(
            animationSpec = tween(PromptMotion.SHOT_EXIT_MS, easing = FastOutSlowInEasing),
            targetOffsetX = { width -> if (forward) -width / 5 else width / 5 }
        ) + fadeOut(tween(PromptMotion.SHOT_EXIT_MS))
    )
}

/**
 * 基于 [InteractionSource] 的 Miuix 风格按压缩放与轻高亮反馈，
 * 仅作用于绘制层（graphicsLayer），不引发布局重排也不缩小触控热区。
 */
fun Modifier.pressScaleAndHighlight(
    interactionSource: InteractionSource,
    enabled: Boolean = true,
    pressedScale: Float = PromptMotion.PRESS_SCALE_CARD,
    highlightColor: Color = Color.White,
    highlightShape: Shape = RectangleShape
): Modifier = composed {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) pressedScale else 1f,
        animationSpec = PromptMotion.SpringPress,
        label = "press_scale"
    )
    val highlightAlpha by animateFloatAsState(
        targetValue = if (isPressed && enabled) PromptMotion.PRESS_HIGHLIGHT_ALPHA else 0f,
        animationSpec = tween(PromptMotion.MICRO_MS),
        label = "press_highlight"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .drawWithContent {
            drawContent()
            if (highlightAlpha > 0.001f) {
                drawOutline(
                    outline = highlightShape.createOutline(size, layoutDirection, this),
                    color = highlightColor.copy(alpha = highlightAlpha)
                )
            }
        }
}

/**
 * 非侵入式按压回弹修饰器：通过 Initial 阶段观察指针状态而不消费事件，
 * 适用于不暴露 InteractionSource 参数的 Miuix 按钮组件。
 */
fun Modifier.pressBounce(
    enabled: Boolean = true,
    pressedScale: Float = PromptMotion.PRESS_SCALE_BUTTON
): Modifier = composed {
    var isPressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) pressedScale else 1f,
        animationSpec = PromptMotion.SpringPress,
        label = "press_bounce"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .pointerInput(enabled) {
            if (!enabled) {
                isPressed = false
                return@pointerInput
            }
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    isPressed = event.changes.any { change ->
                        change.pressed &&
                            change.position.x in 0f..size.width.toFloat() &&
                            change.position.y in 0f..size.height.toFloat()
                    }
                }
            }
        }
}

/**
 * 列表卡片 / 区块交错入场容器：按序淡入并轻幅上浮，
 * 通过 [seenIds] 记录已完成入场的项，避免列表回滚时反复重播。
 */
@Composable
fun StaggeredEntrance(
    index: Int,
    itemKey: String,
    seenIds: MutableSet<String>,
    modifier: Modifier = Modifier,
    travelDp: Dp = 16.dp,
    content: @Composable () -> Unit
) {
    val alreadySeen = remember(itemKey) { seenIds.contains(itemKey) }
    val alpha = remember(itemKey) { Animatable(if (alreadySeen) 1f else 0f) }
    val offsetY = remember(itemKey) { Animatable(if (alreadySeen) 0f else 1f) }
    val travelPx = with(LocalDensity.current) { travelDp.toPx() }

    LaunchedEffect(itemKey) {
        if (!alreadySeen) {
            val cappedIndex = index.coerceIn(0, PromptMotion.STAGGER_MAX_ITEMS)
            val delayMs = (cappedIndex * PromptMotion.STAGGER_STEP_MS).toLong()
            if (delayMs > 0L) {
                delay(delayMs)
            }
            seenIds.add(itemKey)
            launch {
                alpha.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(PromptMotion.STAGGER_ENTER_MS, easing = FastOutSlowInEasing)
                )
            }
            launch {
                offsetY.animateTo(
                    targetValue = 0f,
                    animationSpec = PromptMotion.SpringGentle
                )
            }
        }
    }

    Box(
        modifier = modifier.graphicsLayer {
            this.alpha = alpha.value
            this.translationY = offsetY.value * travelPx
        }
    ) {
        content()
    }
}
