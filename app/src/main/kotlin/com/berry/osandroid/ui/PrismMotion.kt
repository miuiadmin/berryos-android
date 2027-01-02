package com.berry.osandroid.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Prism / prism_ui 统一动效常量表（严格对齐 prism_ui 物理弹簧与时序参数）。
 */
object PrismMotion {
    val pressSpring = spring<Float>(dampingRatio = 0.593f, stiffness = 311f)       // ElasticPress / Dock 膨胀回弹
    val trackSpring = spring<Float>(dampingRatio = 1.0f, stiffness = 2741f)        // 120ms 临界阻尼拖拽跟随
    val liftSpring = spring<Float>(dampingRatio = 1.0f, stiffness = 631f)          // Lens / Switch 抬升
    val travelSpring = spring<Float>(dampingRatio = 0.80f, stiffness = 360f)       // Dock / Segmented 滑块切换
    val followSpring = spring<Float>(dampingRatio = 0.90f, stiffness = 1024f)      // Dock / Segmented 拖拽跟随
    val jellySpring = spring<Float>(dampingRatio = 0.45f, stiffness = 140f)        // 速度果冻形变
    val switchThumbSpring = spring<Float>(dampingRatio = 0.72f, stiffness = 500f)  // Switch 滑块位移
    val dialogPopSpring = spring<Float>(dampingRatio = 0.78f, stiffness = 420f)    // Dialog 缩放入场

    const val LOOK_MORPH_MS = 200
    const val INK_FADE_IN_MS = 90
    const val INK_FADE_OUT_MS = 260
    const val NAV_RETURN_HOLD_MS = 180L
    const val NAV_RETURN_FADE_MS = 380
    const val TINT_RELEASE_MS = 240
    const val SPARKLE_MS = 617
    const val SCROLL_HOLD_DELAY_MS = 45L
    const val SWITCH_TOGGLE_MS = 280
    const val SWITCH_PRESS_MS = 150
    const val SWITCH_TAP_LIFT_MS = 180L

    // Berry Design 标准页面转场参数（推入/返回视差滑移 + 柔和淡入淡出）
    const val PAGE_SLIDE_MS = 320
    const val PAGE_FADE_IN_MS = 220
    const val PAGE_FADE_OUT_MS = 180
    const val TAB_SLIDE_MS = 220

    /**
     * Berry Design 标准层级页面推入/返回转场：
     * - 推入（forward=true）：新页自右侧 +1/3 宽柔滑推入并淡入（zIndex 置顶），旧页向左侧 -1/4 宽视差退让并淡出；
     * - 返回（forward=false）：顶页向右侧 +1/4 宽柔滑退场（zIndex 置顶），父页自左侧 -1/3 宽视差归位并淡入。
     */
    fun pageTransitionSpec(forward: Boolean): ContentTransform {
        val d = if (forward) 1 else -1
        val slideSpec = tween<IntOffset>(PAGE_SLIDE_MS, easing = FastOutSlowInEasing)
        val enter = slideInHorizontally(slideSpec) { (d * it) / 3 } +
            fadeIn(tween(PAGE_FADE_IN_MS, easing = FastOutSlowInEasing))
        val exit = slideOutHorizontally(slideSpec) { (-d * it) / 4 } +
            fadeOut(tween(PAGE_FADE_OUT_MS, easing = FastOutSlowInEasing))
        return ContentTransform(
            targetContentEnter = enter,
            initialContentExit = exit,
            targetContentZIndex = if (forward) 1f else 0f,
        )
    }

    /**
     * 同级页面/分段面板轻量切换转场（Dock Tab、Segmented 内容区）：
     * 极轻 ±6% 方向微移 + 柔和淡入淡出，与深层推入转场拉开层级区分。
     */
    fun siblingTransitionSpec(forward: Boolean): ContentTransform {
        val d = if (forward) 1 else -1
        val slideSpec = tween<IntOffset>(TAB_SLIDE_MS, easing = FastOutSlowInEasing)
        val enter = slideInHorizontally(slideSpec) { (d * it * 0.06f).toInt() } +
            fadeIn(tween(180, easing = FastOutSlowInEasing))
        val exit = slideOutHorizontally(slideSpec) { (-d * it * 0.04f).toInt() } +
            fadeOut(tween(140, easing = FastOutSlowInEasing))
        return enter togetherWith exit
    }

    const val LIFT_SNAP = 0.975f
    const val INK_ALPHA_LIGHT = 0.12f
    const val INK_ALPHA_DARK = 0.16f
    const val TINT_LIGHT_FADE = 0.25f   // Light mode 最低 alpha = 0.75
    const val TINT_DARK_LIFT = 0.20f    // Dark mode +20% 白色提亮
    const val DISABLED_ALPHA = 0.38f
    const val PRESS_GROWTH_MAX_RATIO = 0.22f
    const val PULL_LIMIT_RATIO = 7f / 32f
    const val PULL_STRETCH = 0.35f

    /** 对齐 prism_ui `growthOf(side, maxGrowth)`：小按钮弹性大、宽按钮克制微膨。 */
    fun elasticGrowth(longestSidePx: Float, maxGrowthPx: Float): Float {
        if (longestSidePx <= 0f) return 0f
        return min(PRESS_GROWTH_MAX_RATIO, maxGrowthPx / longestSidePx)
    }
}

enum class PrismHaptic { NONE, TAP, SELECTION, TOGGLE_ON, TOGGLE_OFF }

fun View.prismHaptic(kind: PrismHaptic) {
    val code = when (kind) {
        PrismHaptic.NONE -> return
        PrismHaptic.TAP -> if (Build.VERSION.SDK_INT >= 30) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.CONTEXT_CLICK
        }
        PrismHaptic.SELECTION -> if (Build.VERSION.SDK_INT >= 34) {
            HapticFeedbackConstants.SEGMENT_TICK
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }
        PrismHaptic.TOGGLE_ON -> if (Build.VERSION.SDK_INT >= 34) {
            HapticFeedbackConstants.TOGGLE_ON
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }
        PrismHaptic.TOGGLE_OFF -> if (Build.VERSION.SDK_INT >= 34) {
            HapticFeedbackConstants.TOGGLE_OFF
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }
    }
    performHapticFeedback(code)
}

/** 按压视觉范式：INK（卡片/列表微光+状态层）、TINT（亮淡暗提亮）、ELASTIC（弹性膨胀+橡皮筋）、NONE。 */
enum class PrismPressLook { INK, TINT, ELASTIC, NONE }

/** 嵌套按压仲裁：子控件（如行内 Switch / 图标按钮）声明占用按压，抑制父容器误高亮。 */
@Stable
class PrismPressClaim {
    var claimedByChild: Boolean = false
}

val LocalPrismPressClaim = compositionLocalOf<PrismPressClaim?> { null }

/** 是否位于可滚动列表内部（用于启用滚动按压延迟防误触）。 */
val LocalPrismInScrollable = compositionLocalOf { false }

/** 当前页面是否处于导航栈顶（用于 iOS 导航行按压驻留，返回原页面后再柔缓淡出）。 */
val LocalPrismScreenActive = compositionLocalOf { true }

/**
 * 跨路由导航行高亮驻留存储（提升至根路由，即使父页在 AnimatedContent 切出时被销毁，
 * 返回父页重建时仍能精准恢复该行高亮并在停留一拍后柔缓淡出，完整还原 iOS 列表进退手感）。
 */
@Stable
class PrismNavHighlightStore {
    var pendingKey by mutableStateOf<String?>(null)
    var leftAtMs: Long = 0L

    fun mark(key: String) {
        pendingKey = key
        leftAtMs = System.currentTimeMillis()
    }

    fun consumeIf(key: String): Boolean {
        if (pendingKey == key) {
            pendingKey = null
            return true
        }
        return false
    }
}

val LocalPrismNavHighlight = compositionLocalOf<PrismNavHighlightStore?> { null }
@Stable
class PrismPressState(
    private val scope: CoroutineScope,
    val look: PrismPressLook,
) {
    val progress = Animatable(0f)
    val sparkle = Animatable(0f)
    val pullX = Animatable(0f)
    val pullY = Animatable(0f)
    var touchOrigin by mutableStateOf(Offset.Unspecified)
    var sizePx by mutableStateOf(IntSize.Zero)
    var isPressed by mutableStateOf(false)
        private set
    var heldForNavigation by mutableStateOf(false)
        private set
    var sawScreenLeave by mutableStateOf(false)
        internal set

    private var pressJob: Job? = null
    private var sparkleJob: Job? = null
    private var navFallbackJob: Job? = null
    private var releasing = false

    fun onPressDown(origin: Offset, delayInScrollable: Boolean = false) {
        if (look == PrismPressLook.NONE) return
        navFallbackJob?.cancel()
        heldForNavigation = false
        sawScreenLeave = false
        touchOrigin = origin
        releasing = false
        isPressed = true
        pressJob?.cancel()
        pressJob = scope.launch {
            when (look) {
                PrismPressLook.ELASTIC -> {
                    progress.animateTo(1f, PrismMotion.pressSpring)
                }
                PrismPressLook.TINT -> {
                    if (delayInScrollable) delay(PrismMotion.SCROLL_HOLD_DELAY_MS)
                    progress.snapTo(1f)
                }
                PrismPressLook.INK -> {
                    if (delayInScrollable) delay(PrismMotion.SCROLL_HOLD_DELAY_MS)
                    sparkleJob?.cancel()
                    sparkleJob = scope.launch {
                        sparkle.snapTo(0f)
                        sparkle.animateTo(1f, tween(PrismMotion.SPARKLE_MS, easing = LinearEasing))
                    }
                    progress.animateTo(1f, tween(PrismMotion.INK_FADE_IN_MS, easing = FastOutSlowInEasing))
                }
                PrismPressLook.NONE -> Unit
            }
        }
    }

    fun onDragPull(delta: Offset, maxPullPx: Float? = null) {
        if (look != PrismPressLook.ELASTIC || sizePx.width <= 0 || sizePx.height <= 0) return
        val limit = maxPullPx ?: (min(sizePx.width, sizePx.height) * PrismMotion.PULL_LIMIT_RATIO)
        scope.launch {
            launch { pullX.animateTo(prismRubberBand(delta.x, limit), PrismMotion.trackSpring) }
            launch { pullY.animateTo(prismRubberBand(delta.y, limit), PrismMotion.trackSpring) }
        }
    }

    fun onRelease(cancelled: Boolean) {
        if (look == PrismPressLook.NONE) return
        releasing = true
        isPressed = false
        if (heldForNavigation) return
        if (look == PrismPressLook.ELASTIC) {
            pressJob?.cancel()
            pressJob = scope.launch {
                launch { pullX.animateTo(0f, PrismMotion.pressSpring) }
                launch { pullY.animateTo(0f, PrismMotion.pressSpring) }
                if (!cancelled && progress.value < PrismMotion.LIFT_SNAP) {
                    progress.animateTo(1f, PrismMotion.pressSpring) {
                        if (value >= PrismMotion.LIFT_SNAP) {
                            scope.launch { progress.stop() }
                        }
                    }
                }
                if (releasing) {
                    progress.animateTo(0f, PrismMotion.pressSpring)
                }
            }
            return
        }

        pressJob?.cancel()
        pressJob = scope.launch {
            when (look) {
                PrismPressLook.TINT -> {
                    if (cancelled) {
                        progress.snapTo(0f)
                    } else {
                        if (progress.value < 0.8f) {
                            progress.snapTo(1f)
                            delay(60L)
                        }
                        progress.animateTo(0f, tween(PrismMotion.TINT_RELEASE_MS, easing = FastOutSlowInEasing))
                    }
                }
                PrismPressLook.INK -> {
                    if (!cancelled) {
                        // 快速轻触补播一次短脉冲，防止滚动防误触延迟导致轻点无反馈
                        if (progress.value < 0.85f) {
                            sparkleJob?.cancel()
                            sparkleJob = scope.launch {
                                sparkle.snapTo(0f)
                                sparkle.animateTo(1f, tween(PrismMotion.SPARKLE_MS, easing = LinearEasing))
                            }
                            progress.animateTo(1f, tween(65, easing = FastOutSlowInEasing))
                        }
                        delay(90L)
                    }
                    progress.animateTo(0f, tween(PrismMotion.INK_FADE_OUT_MS, easing = FastOutSlowInEasing))
                }
                else -> Unit
            }
        }
    }

    /** iOS 导航行点击：立即定格按压高亮并驻留，直到离开后再返回本页时柔缓淡出。 */
    fun pinForNavigation() {
        if (look != PrismPressLook.INK) return
        heldForNavigation = true
        sawScreenLeave = false
        pressJob?.cancel()
        navFallbackJob?.cancel()
        pressJob = scope.launch {
            progress.snapTo(1f)
        }
        // 若点击的是弹窗或外部跳转未触发栈切换，280ms 后自动柔和退场避免常亮卡死
        navFallbackJob = scope.launch {
            delay(280L)
            if (heldForNavigation && !sawScreenLeave) {
                heldForNavigation = false
                progress.animateTo(0f, tween(PrismMotion.INK_FADE_OUT_MS, easing = FastOutSlowInEasing))
            }
        }
    }

    /** 离开当前页时取消兜底定时器，保持按压高亮驻留直至返回。 */
    fun markScreenLeft() {
        if (!heldForNavigation) return
        sawScreenLeave = true
        navFallbackJob?.cancel()
    }

    /** 从子页返回本页后：短暂停留一拍（180ms）让用户看清来源行，再柔和淡出（380ms）。 */
    fun fadeAfterReturn() {
        if (!heldForNavigation) return
        navFallbackJob?.cancel()
        pressJob?.cancel()
        pressJob = scope.launch {
            progress.snapTo(1f)
            delay(PrismMotion.NAV_RETURN_HOLD_MS)
            heldForNavigation = false
            sawScreenLeave = false
            progress.animateTo(0f, tween(PrismMotion.NAV_RETURN_FADE_MS, easing = FastOutSlowInEasing))
        }
    }
}

@Composable
fun rememberPrismPressState(look: PrismPressLook): PrismPressState {
    val scope = rememberCoroutineScope()
    return remember(look, scope) { PrismPressState(scope, look) }
}

/**
 * 统一的 Prism 交互表面修饰符，严格保证渲染管线顺序：
 * 1. `onSizeChanged` → 2. `graphicsLayer`（ELASTIC 膨胀/位移、Light TINT 淡化、禁用态整块降透）
 * → 3. `clip(shape)` + `background` + 可选 `border`
 * → 4. `drawWithContent`（Dark TINT +20% 白提亮 / INK 617ms 微光波纹 + 状态层）
 * → 5. `pointerInput`（0 帧按压捕获 + 嵌套仲裁）+ `clickable(indication = null)` + 触觉反馈。
 */
fun Modifier.prismInteractiveSurface(
    shape: Shape,
    backgroundColor: Color,
    look: PrismPressLook = PrismPressLook.INK,
    enabled: Boolean = true,
    borderWidth: Dp = 0.dp,
    borderColor: Color = Color.Transparent,
    inkColor: Color? = null,
    maxElasticGrowth: Dp = 12.dp,
    haptic: PrismHaptic = PrismHaptic.NONE,
    role: Role? = null,
    state: PrismPressState? = null,
    holdOnNavigate: Boolean = false,
    navHighlightKey: String? = null,
    onPressedChange: ((Boolean) -> Unit)? = null,
    onClick: (() -> Unit)? = null,
): Modifier = composed {
    val c = Prism.colors
    val view = LocalView.current
    val density = LocalDensity.current
    val inScrollable = LocalPrismInScrollable.current
    val screenActive = LocalPrismScreenActive.current
    val navStore = LocalPrismNavHighlight.current
    val parentClaim = LocalPrismPressClaim.current
    val effectiveLook = if (onClick == null || !enabled) PrismPressLook.NONE else look
    val pressState = state ?: rememberPrismPressState(effectiveLook)
    val interaction = remember { MutableInteractionSource() }
    val maxGrowthPx = with(density) { maxElasticGrowth.toPx() }
    val resolvedInk = inkColor ?: c.text

    // 当父页从子页返回重建时，若本行是刚才触发跳转的行，则从 1f 驻留 180ms 后柔缓淡出
    LaunchedEffect(navHighlightKey, screenActive) {
        val key = navHighlightKey
        if (screenActive && key != null && navStore != null && navStore.pendingKey == key) {
            val elapsed = System.currentTimeMillis() - navStore.leftAtMs
            if (elapsed > 80L) {
                navStore.consumeIf(key)
                pressState.pinForNavigation()
                pressState.fadeAfterReturn()
            }
        }
    }

    LaunchedEffect(screenActive) {
        if (!screenActive) {
            pressState.markScreenLeft()
        } else if (pressState.heldForNavigation && pressState.sawScreenLeave) {
            pressState.fadeAfterReturn()
        }
    }

    LaunchedEffect(pressState.isPressed, pressState.heldForNavigation) {
        onPressedChange?.invoke(pressState.isPressed || pressState.heldForNavigation)
    }

    var m: Modifier = this.onSizeChanged { pressState.sizePx = it }

    // 1. 整体变换层（置于 background 之前，确保底色与文字同步缩放/淡化）
    m = m.graphicsLayer {
        if (!enabled) {
            alpha = PrismMotion.DISABLED_ALPHA
        } else {
            val p = pressState.progress.value
            when (effectiveLook) {
                PrismPressLook.ELASTIC -> {
                    clip = false
                    val longest = max(size.width, size.height)
                    val growth = PrismMotion.elasticGrowth(longest, maxGrowthPx)
                    val swell = 1f + p * growth
                    val px = pressState.pullX.value
                    val py = pressState.pullY.value
                    val stretchX = if (size.width > 0f) 1f + (abs(px) / size.width) * PrismMotion.PULL_STRETCH else 1f
                    val stretchY = if (size.height > 0f) 1f + (abs(py) / size.height) * PrismMotion.PULL_STRETCH else 1f
                    scaleX = swell * stretchX
                    scaleY = swell * stretchY
                    translationX = px
                    translationY = py
                }
                PrismPressLook.TINT -> {
                    if (!c.dark) {
                        alpha = 1f - PrismMotion.TINT_LIGHT_FADE * p
                    }
                }
                else -> Unit
            }
        }
    }

    // 2. 裁切 + 底色 + 可选描边
    m = m.clip(shape)
    if (backgroundColor.alpha > 0f) {
        m = m.background(backgroundColor, shape)
    }
    if (borderWidth > 0.dp && borderColor.alpha > 0f) {
        m = m.border(borderWidth, borderColor, shape)
    }

    // 3. 内部高光/微光叠加层（暗色 TINT +20% 白提亮；INK 叠层 + 617ms 触点扩散光波）
    if (effectiveLook == PrismPressLook.INK || (effectiveLook == PrismPressLook.TINT && c.dark)) {
        m = m.drawWithContent {
            drawContent()
            val p = pressState.progress.value
            if (effectiveLook == PrismPressLook.TINT && c.dark && p > 0.001f) {
                drawRect(Color.White.copy(alpha = PrismMotion.TINT_DARK_LIFT * p))
            } else if (effectiveLook == PrismPressLook.INK) {
                val baseAlpha = if (c.dark) PrismMotion.INK_ALPHA_DARK else PrismMotion.INK_ALPHA_LIGHT
                if (p > 0.001f) {
                    drawRect(resolvedInk.copy(alpha = baseAlpha * p))
                }
                val sp = pressState.sparkle.value
                if (sp > 0.001f && sp < 0.999f) {
                    val radiusScale = FastOutSlowInEasing.transform((sp / 0.75f).coerceIn(0f, 1f))
                    val waveAlpha = when {
                        sp < 0.13f -> sp / 0.13f
                        sp < 0.40f -> 1f
                        else -> (1f - (sp - 0.40f) / 0.60f).coerceIn(0f, 1f)
                    }
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val origin = if (pressState.touchOrigin == Offset.Unspecified) center else pressState.touchOrigin
                    val lerpT = (radiusScale * 2f).coerceIn(0f, 1f)
                    val drawCenter = Offset(
                        origin.x + (center.x - origin.x) * lerpT,
                        origin.y + (center.y - origin.y) * lerpT,
                    )
                    val maxRadius = hypot(size.width, size.height) * 0.5f * 1.45f * radiusScale.coerceAtLeast(0.05f)
                    if (maxRadius > 1f && waveAlpha > 0.001f) {
                        val peak = resolvedInk.copy(alpha = baseAlpha * 0.75f * waveAlpha)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(peak, peak.copy(alpha = peak.alpha * 0.45f), Color.Transparent),
                                center = drawCenter,
                                radius = maxRadius,
                            ),
                            radius = maxRadius,
                            center = drawCenter,
                        )
                    }
                }
            }
        }
    }

    // 4. 手势追踪 + 语义 + 点击（不消耗 tap，与 clickable 和谐协作）
    if (onClick != null) {
        if (role != null) {
            m = m.semantics { this.role = role }
        }
        if (enabled && effectiveLook != PrismPressLook.NONE) {
            m = m.pointerInput(effectiveLook, inScrollable, onClick) {
                val slop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Main)
                    if (parentClaim?.claimedByChild == true) return@awaitEachGesture
                    val startPos = down.position
                    val delayHold = inScrollable && effectiveLook != PrismPressLook.ELASTIC
                    pressState.onPressDown(startPos, delayInScrollable = delayHold)
                    var cancelled = false
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) {
                            // 注意：不能用 change.isConsumed 判取消，因为 clickable 正常点击会消费抬手事件
                            if (change == null) cancelled = true
                            break
                        }
                        val delta = change.position - startPos
                        if (effectiveLook == PrismPressLook.ELASTIC) {
                            pressState.onDragPull(delta)
                            if (hypot(delta.x, delta.y) > slop * 3.5f) {
                                cancelled = true
                                break
                            }
                        } else {
                            if (change.isConsumed || hypot(delta.x, delta.y) > slop) {
                                cancelled = true
                                break
                            }
                        }
                    }
                    pressState.onRelease(cancelled = cancelled)
                }
            }
        }
        m = m.clickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled,
            onClick = {
                if (holdOnNavigate && effectiveLook == PrismPressLook.INK) {
                    pressState.pinForNavigation()
                    if (navHighlightKey != null) navStore?.mark(navHighlightKey)
                }
                view.prismHaptic(haptic)
                onClick()
            },
        )
    }
    m
}
