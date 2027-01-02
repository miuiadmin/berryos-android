package com.berry.osandroid.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.OverscrollFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Velocity
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sqrt

/** iOS / prism_ui 橡皮筋刚度系数（rubber_band.dart: rubberBandCoefficient = 0.55）。 */
const val PRISM_RUBBER_BAND_COEFFICIENT = 0.55f

/** 回弹弹簧刚度（rad²/s²，ω₀ ≈ 14.83 rad/s，对齐 Flutter BouncingScrollPhysics）。 */
const val PRISM_BOUNCE_STIFFNESS = 220f

/** 回弹弹簧角频率 ω₀ = √k，用于反向甩回时的防过零速度钳制 |v₀| ≤ ω₀|y₀|。 */
val PRISM_BOUNCE_OMEGA0: Float = sqrt(PRISM_BOUNCE_STIFFNESS)

/**
 * 双向橡皮筋正向映射：给定物理越界拉距 [overshoot]（正=顶下拉，负=底上拉）
 * 与参考跨度 [extent]（视口高度），返回平滑渐近的视觉位移，初段增益 0.55x，无硬上限。
 */
fun prismRubberBand(overshoot: Float, extent: Float, coeff: Float = PRISM_RUBBER_BAND_COEFFICIENT): Float {
    if (overshoot == 0f || extent <= 0f) return 0f
    val absX = abs(overshoot)
    val pull = 1f - 1f / (absX * coeff / extent + 1f)
    return pull * extent * sign(overshoot)
}

/**
 * 橡皮筋精确逆映射（prism_ui snap_sheet.dart::_overshootOf）：
 * 用于回弹中途手指重新抓住时，将当前视觉位移无缝反推回线性越界拉距，消除跳变。
 */
fun prismInverseRubberBand(displacement: Float, extent: Float, coeff: Float = PRISM_RUBBER_BAND_COEFFICIENT): Float {
    if (displacement == 0f || extent <= 0f) return 0f
    val reach = abs(displacement).coerceAtMost(extent * 0.99f)
    val raw = (extent / coeff) * (reach / (extent - reach))
    return raw * sign(displacement)
}

/** 橡皮筋在 [rawOvershoot] 处的瞬时斜率 dy/dx，用于把释放速度按当前张力折算进弹簧。 */
fun prismRubberBandSlope(rawOvershoot: Float, extent: Float, coeff: Float = PRISM_RUBBER_BAND_COEFFICIENT): Float {
    if (extent <= 0f) return coeff
    val denom = 1f + coeff * abs(rawOvershoot) / extent
    return coeff / (denom * denom)
}

/** 临界阻尼防过零速度钳制：反向甩回时数学保证轨迹永不穿过 0。 */
fun prismClampReturnVelocity(
    velocityY: Float,
    visualOffset: Float,
    rawOvershoot: Float,
    extent: Float,
): Float {
    if (abs(visualOffset) <= 0.5f) return 0f
    return if (velocityY * visualOffset > 0f) {
        // 同向甩出：按当前橡皮筋斜率折算后再压缩，防飞出屏幕
        val scaled = velocityY * prismRubberBandSlope(rawOvershoot, extent)
        prismRubberBand(scaled, extent * 3.5f)
    } else if (velocityY * visualOffset < 0f) {
        // 反向甩回：临界阻尼下 |v₀| ≤ ω₀|y₀| 充要保证永不过零
        val maxReturn = PRISM_BOUNCE_OMEGA0 * abs(visualOffset)
        sign(velocityY) * min(abs(velocityY), maxReturn)
    } else {
        0f
    }
}

/**
 * 双向（顶部 + 底部）iOS 橡皮筋物理核心。
 *
 * - 顶部下拉：`visualOffset > 0`，底部上拉：`visualOffset < 0`
 * - 无拉伸变形、无边缘发光、无 96dp 硬顶撞墙
 * - 临界阻尼弹簧（`dampingRatio = 1.0f, stiffness = 220f`），绝不振铃过零
 * - 单调代号 `springGen` 杜绝协程取消后的滞后帧覆写
 */
@Stable
class PrismBouncePhysics(
    private val onVisualChange: ((Float) -> Unit)? = null,
) {
    private val visualOffsetState = mutableFloatStateOf(0f)
    val visualOffset: Float get() = visualOffsetState.floatValue

    var rawOvershoot: Float = 0f
        private set
    var viewportExtent: Float = 800f

    private var springGen: Int = 0
    var isSpringing: Boolean = false
        private set

    val isActive: Boolean
        get() = abs(visualOffsetState.floatValue) > 0.5f || isSpringing

    private val bounceSpring = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = PRISM_BOUNCE_STIFFNESS,
        visibilityThreshold = 0.5f,
    )

    private fun setVisual(v: Float) {
        val clean = if (abs(v) < 0.05f && !isSpringing) 0f else v
        visualOffsetState.floatValue = clean
        onVisualChange?.invoke(clean)
    }

    /** 手指中途重新接触滚动：立即失效旧弹簧动画并用逆映射无缝衔接当前视觉位移。 */
    fun interruptSpringIfNeeded() {
        if (!isSpringing) return
        springGen++
        isSpringing = false
        val current = visualOffsetState.floatValue
        rawOvershoot = prismInverseRubberBand(current, effectiveExtent())
    }

    private fun effectiveExtent(): Float = viewportExtent.coerceAtLeast(360f)

    /**
     * 双向 Pre-Scroll：如果当前已有越界位移且手指往回推，先 1:1 沿着橡皮筋曲线收回越界量，
     * 返回消费掉的 deltaY。
     */
    fun consumeReturnDrag(deltaY: Float): Float {
        if (deltaY == 0f || rawOvershoot == 0f) return 0f
        // 顶部已拉出 (>0) 且往上推 (<0)，或底部已拉出 (<0) 且往下推 (>0)
        if (rawOvershoot * deltaY >= 0f) return 0f
        interruptSpringIfNeeded()
        val consumed = if (rawOvershoot > 0f) {
            deltaY.coerceAtLeast(-rawOvershoot)
        } else {
            deltaY.coerceAtMost(-rawOvershoot)
        }
        rawOvershoot += consumed
        if (abs(rawOvershoot) < 0.5f) {
            rawOvershoot = 0f
            setVisual(0f)
        } else {
            setVisual(prismRubberBand(rawOvershoot, effectiveExtent()))
        }
        return consumed
    }

    /** 双向 Post-Scroll：吸收顶/底边界未消费的手指拖动量（仅用于 UserInput）。 */
    fun absorbOverscrollDrag(leftoverY: Float) {
        if (leftoverY == 0f) return
        interruptSpringIfNeeded()
        rawOvershoot += leftoverY
        setVisual(prismRubberBand(rawOvershoot, effectiveExtent()))
    }

    /** 松手或撞边后执行临界阻尼弹簧回弹（可挂起，由 `applyToFling` / `onPostFling` 驱动）。 */
    suspend fun springBack(velocityY: Float, isEdgeImpact: Boolean, minImpactVelocityPx: Float = 300f) {
        val extent = effectiveExtent()
        val current = visualOffsetState.floatValue
        val startOffset: Float
        val initialVelocity: Float
        if (abs(current) > 0.5f) {
            startOffset = current
            initialVelocity = prismClampReturnVelocity(velocityY, current, rawOvershoot, extent)
        } else if (isEdgeImpact && abs(velocityY) >= minImpactVelocityPx) {
            // 列表快速甩动撞击顶/底边界：携带剩余速度冲入橡皮筋缓冲再平滑归零
            startOffset = 0f
            initialVelocity = prismRubberBand(velocityY * 0.65f, extent * 4.5f)
        } else {
            rawOvershoot = 0f
            setVisual(0f)
            return
        }

        val myGen = ++springGen
        isSpringing = true
        try {
            animate(
                initialValue = startOffset,
                targetValue = 0f,
                initialVelocity = initialVelocity,
                animationSpec = bounceSpring,
            ) { value, _ ->
                if (springGen == myGen) {
                    setVisual(value)
                    rawOvershoot = prismInverseRubberBand(value, extent)
                }
            }
            if (springGen == myGen) {
                rawOvershoot = 0f
                setVisual(0f)
            }
        } finally {
            if (springGen == myGen) {
                isSpringing = false
                if (abs(visualOffsetState.floatValue) <= 0.5f) {
                    rawOvershoot = 0f
                    setVisual(0f)
                }
            }
        }
    }

    fun reset() {
        springGen++
        isSpringing = false
        rawOvershoot = 0f
        setVisual(0f)
    }
}

/**
 * 协调页面级大标题/短内容兜底与子滚动器 `PrismBounceOverscrollEffect`：
 * - 子滚动器可滚动时设置 [handledByChild] 避免双层叠加；
 * - 同步暴露 [activeTopPullPx] 供大标题区在顶部下拉时跟随平移，消除撕裂。
 */
@Stable
class PrismOverscrollCoordinator {
    var handledByChild: Boolean = false
    var activePullPx by mutableFloatStateOf(0f)
        internal set

    inline fun <T> withChildHandling(block: () -> T): T {
        handledByChild = true
        return try {
            block()
        } finally {
            handledByChild = false
        }
    }

    internal fun reportChildOffset(offsetPx: Float) {
        activePullPx = offsetPx
    }
}

/**
 * Compose Foundation 1.13.1 原生 [OverscrollEffect] 实现：
 * 通过 [LayoutModifierNode] 在 `placeWithLayer` 阶段纯 GPU 平移 `translationY`，
 * 自动享受 `ScrollableAreaKt` 视口裁剪，零重组、零拉伸、零底部发光、顶底对称回弹。
 */
class PrismBounceOverscrollEffect(
    private val coordinator: PrismOverscrollCoordinator? = null,
) : OverscrollEffect {

    internal val physics = PrismBouncePhysics { offset ->
        coordinator?.reportChildOffset(offset)
    }

    override val isInProgress: Boolean
        get() = physics.isActive

    private val layoutNode = object : Modifier.Node(), LayoutModifierNode {
        override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
            val placeable = measurable.measure(constraints)
            if (placeable.height > 0) {
                physics.viewportExtent = placeable.height.toFloat()
            }
            return layout(placeable.width, placeable.height) {
                placeable.placeWithLayer(0, 0) {
                    translationY = physics.visualOffset
                }
            }
        }

        override fun onDetach() {
            physics.reset()
            coordinator?.reportChildOffset(0f)
        }
    }

    override val node: DelegatableNode
        get() = layoutNode

    override fun applyToScroll(
        delta: Offset,
        source: NestedScrollSource,
        performScroll: (Offset) -> Offset,
    ): Offset {
        // 关键：仅吸收 UserInput，不吃 DefaultFlingBehavior 的 SideEffect，
        // 撞边惯性剩余速度会由 applyToFling 完整接力为流畅缓冲回弹，彻底杜绝卡死。
        if (source != NestedScrollSource.UserInput) {
            return if (coordinator != null) {
                coordinator.withChildHandling { performScroll(delta) }
            } else {
                performScroll(delta)
            }
        }

        physics.interruptSpringIfNeeded()

        // 阶段 A：若当前已有越界位移且手指往回推，优先收回越界量
        val preY = physics.consumeReturnDrag(delta.y)
        val remAfterPre = Offset(delta.x, delta.y - preY)

        // 若已在越界态且继续同向往外拉，不再驱动列表内部滚动
        if (physics.rawOvershoot != 0f && remAfterPre.y * physics.rawOvershoot > 0f) {
            physics.absorbOverscrollDrag(remAfterPre.y)
            return delta
        }

        // 阶段 B：分发给嵌套大标题折叠与列表自身滚动
        val scrollConsumed = if (coordinator != null) {
            coordinator.withChildHandling { performScroll(remAfterPre) }
        } else {
            performScroll(remAfterPre)
        }

        // 阶段 C：双向吸收顶/底边界未消费的剩余拖动量
        val leftoverY = remAfterPre.y - scrollConsumed.y
        return if (abs(leftoverY) > 0.01f) {
            physics.absorbOverscrollDrag(leftoverY)
            Offset(scrollConsumed.x, delta.y)
        } else {
            Offset(scrollConsumed.x, preY + scrollConsumed.y)
        }
    }

    override suspend fun applyToFling(
        velocity: Velocity,
        performFling: suspend (Velocity) -> Velocity,
    ) {
        if (abs(physics.visualOffset) > 0.5f) {
            // 已处于越界状态：带速度或静止松手（含 ACTION_CANCEL）平滑弹回
            physics.springBack(velocityY = velocity.y, isEdgeImpact = false)
            return
        }

        val consumed = if (coordinator != null) {
            coordinator.withChildHandling { performFling(velocity) }
        } else {
            performFling(velocity)
        }
        val remainingY = velocity.y - consumed.y
        if (abs(remainingY) > 1f || abs(physics.visualOffset) > 0.5f) {
            physics.springBack(velocityY = remainingY, isEdgeImpact = true)
        }
    }
}

/** 全局 [LocalOverscrollFactory] 工厂：所有列表/网格/弹窗自动获得双向 iOS 橡皮筋回弹。 */
class PrismBounceOverscrollFactory(
    private val coordinator: PrismOverscrollCoordinator? = null,
) : OverscrollFactory {
    override fun createOverscrollEffect(): OverscrollEffect =
        PrismBounceOverscrollEffect(coordinator)

    override fun equals(other: Any?): Boolean =
        other is PrismBounceOverscrollFactory && other.coordinator === coordinator

    override fun hashCode(): Int = coordinator?.let(System::identityHashCode) ?: 1337
}

/**
 * 为短内容页面（Foundation 1.13.1 下 `canScrollForward == false && canScrollBackward == false` 时
 * 不会分发子级 `OverscrollEffect`）提供同源双向橡皮筋兜底连接。
 */
@Composable
fun rememberShortContentBounceConnection(
    physics: PrismBouncePhysics,
    coordinator: PrismOverscrollCoordinator,
): NestedScrollConnection = remember(physics, coordinator) {
    object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (coordinator.handledByChild || source != NestedScrollSource.UserInput) return Offset.Zero
            val consumedY = physics.consumeReturnDrag(available.y)
            return if (consumedY != 0f) Offset(0f, consumedY) else Offset.Zero
        }

        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (coordinator.handledByChild || source != NestedScrollSource.UserInput) return Offset.Zero
            if (abs(available.y) > 0.01f) {
                physics.absorbOverscrollDrag(available.y)
                return Offset(0f, available.y)
            }
            return Offset.Zero
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            if (coordinator.handledByChild) return Velocity.Zero
            if (abs(physics.visualOffset) > 0.5f) {
                physics.springBack(velocityY = available.y, isEdgeImpact = false)
                return available
            }
            return Velocity.Zero
        }

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
            if (coordinator.handledByChild) return Velocity.Zero
            if (abs(physics.visualOffset) > 0.5f || abs(available.y) > 300f) {
                physics.springBack(velocityY = available.y, isEdgeImpact = abs(physics.visualOffset) <= 0.5f)
                return available
            }
            return Velocity.Zero
        }
    }
}
