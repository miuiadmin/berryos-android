package com.berry.osandroid.ui

import android.graphics.BlurMaskFilter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/** 底部悬浮导航栏给可滚动页面预留的动态高度；无 Dock 页面为 0。 */
val LocalPrismDockInset = staticCompositionLocalOf { 0.dp }

/**
 * 外侧专属柔和双层阴影（对齐 prism_ui `outer_shadows.dart`）：
 * 通过 `ClipOp.Difference` 镂空内部形状，避免阴影穿透半透明 Liquid Glass 底色发灰显脏。
 */
fun Modifier.prismOuterShadow(
    shape: Shape,
    blurRadius: Dp = 20.dp,
    offsetY: Dp = 6.dp,
    alpha: Float = 0.10f,
    contactBlur: Dp = 3.dp,
    contactAlpha: Float = 0.04f,
): Modifier = this.drawBehind {
    if (size.width <= 0f || size.height <= 0f || (alpha <= 0f && contactAlpha <= 0f)) return@drawBehind
    val outline = shape.createOutline(size, layoutDirection, this)
    val shapePath = Path().apply {
        when (outline) {
            is Outline.Rectangle -> addRect(outline.rect)
            is Outline.Rounded -> addRoundRect(outline.roundRect)
            is Outline.Generic -> addPath(outline.path)
        }
    }
    clipPath(shapePath, clipOp = ClipOp.Difference) {
        drawIntoCanvas { canvas ->
            if (alpha > 0f && blurRadius > 0.dp) {
                val p1 = android.graphics.Paint().apply {
                    isAntiAlias = true
                    color = Color.Black.copy(alpha = alpha).toArgb()
                    maskFilter = BlurMaskFilter(blurRadius.toPx().coerceAtLeast(1f), BlurMaskFilter.Blur.NORMAL)
                }
                canvas.save()
                canvas.translate(0f, offsetY.toPx())
                canvas.nativeCanvas.drawPath(shapePath.asAndroidPath(), p1)
                canvas.restore()
            }
            if (contactAlpha > 0f && contactBlur > 0.dp) {
                val p2 = android.graphics.Paint().apply {
                    isAntiAlias = true
                    color = Color.Black.copy(alpha = contactAlpha).toArgb()
                    maskFilter = BlurMaskFilter(contactBlur.toPx().coerceAtLeast(1f), BlurMaskFilter.Blur.NORMAL)
                }
                canvas.save()
                canvas.translate(0f, 1.dp.toPx())
                canvas.nativeCanvas.drawPath(shapePath.asAndroidPath(), p2)
                canvas.restore()
            }
        }
    }
}

/** 兼容入口：保持旧签名，内部已升级为正确顺序的 `prismInteractiveSurface`。 */
@Composable
fun Modifier.prismClickable(
    shape: Shape,
    enabled: Boolean = true,
    role: Role? = null,
    onClick: () -> Unit,
): Modifier = this.prismInteractiveSurface(
    shape = shape,
    backgroundColor = Color.Transparent,
    look = PrismPressLook.TINT,
    enabled = enabled,
    role = role,
    onClick = onClick,
)

/**
 * Liquid Glass 浮层材质（对齐 prism_ui `liquid_glass.dart`）：
 * 外侧裁剪双层柔和投影 + 半透明表面 + 对角方向性镜面微光 rim + 超细外沿 hairline。
 */
@Composable
fun Modifier.prismGlass(
    shape: Shape = PrismShapes.full,
    shadow: Dp = 18.dp,
): Modifier {
    val c = Prism.colors
    return when (Prism.glassTier) {
        PrismGlassResolved.FULL -> {
            val shadowAlpha = if (c.dark) 0.28f else 0.085f
            val contactAlpha = if (c.dark) 0.14f else 0.04f
            val bg = Brush.verticalGradient(listOf(c.glassTop, c.glassBottom))
            val rimBrush = Brush.linearGradient(
                colors = if (c.dark) {
                    listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.05f), Color.White.copy(alpha = 0.14f))
                } else {
                    listOf(Color.White.copy(alpha = 0.72f), Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.42f))
                },
            )
            this
                .prismOuterShadow(
                    shape = shape,
                    blurRadius = shadow,
                    offsetY = if (shadow > 10.dp) 8.dp else 4.dp,
                    alpha = shadowAlpha,
                    contactAlpha = contactAlpha,
                )
                .clip(shape)
                .background(bg)
                .border(0.75.dp, rimBrush, shape)
                .border(0.5.dp, c.glassHairline, shape)
        }
        PrismGlassResolved.FROSTED -> {
            this
                .prismOuterShadow(
                    shape = shape,
                    blurRadius = (shadow * 0.65f).coerceAtMost(12.dp),
                    offsetY = 4.dp,
                    alpha = if (c.dark) 0.20f else 0.06f,
                    contactAlpha = 0f,
                )
                .clip(shape)
                .background(c.glassTop)
                .border(0.5.dp, c.glassHairline, shape)
        }
        PrismGlassResolved.SOLID -> {
            this
                .prismOuterShadow(
                    shape = shape,
                    blurRadius = 6.dp,
                    offsetY = 2.dp,
                    alpha = if (c.dark) 0.16f else 0.045f,
                    contactAlpha = 0f,
                )
                .clip(shape)
                .background(c.floating)
                .border(0.5.dp, c.glassHairline, shape)
        }
    }
}

/**
 * Prism 卡片（对齐 prism_ui `Card`）：
 * 默认 0 边框、0 阴影、圆角 `16.dp`（分组列表传 `PrismShapes.group` 26.dp），纯靠面层明度差分层。
 * 可点击卡片使用 `PrismPressLook.INK`（200ms 平滑淡入淡出 + 617ms 触点微光波纹）。
 */
@Composable
fun PrismCard(
    modifier: Modifier = Modifier,
    shape: Shape = PrismShapes.card,
    color: Color = Prism.colors.card,
    contentColor: Color = Prism.colors.text,
    border: Boolean = false,
    padding: PaddingValues = PaddingValues(0.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Prism.colors
    val claim = remember { PrismPressClaim() }
    val surfaceMod = if (onClick != null) {
        modifier.prismInteractiveSurface(
            shape = shape,
            backgroundColor = color,
            look = PrismPressLook.INK,
            borderWidth = if (border) 1.dp else 0.dp,
            borderColor = if (border) c.border else Color.Transparent,
            inkColor = contentColor,
            haptic = PrismHaptic.NONE,
            onClick = onClick,
        )
    } else {
        modifier
            .clip(shape)
            .background(color)
            .then(if (border) Modifier.border(1.dp, c.border, shape) else Modifier)
    }
    Box(surfaceMod) {
        CompositionLocalProvider(
            LocalContentColor provides contentColor,
            LocalPrismPressClaim provides claim,
        ) {
            Column(Modifier.padding(padding), content = content)
        }
    }
}

enum class PrismButtonKind { FILLED, TONAL, SOFT, PLAIN, DESTRUCTIVE }

/**
 * Prism 全胶囊按钮：
 * - 统一 `CircleShape`；`FILLED`/`TONAL`/`SOFT`/`DESTRUCTIVE` 采用 `ELASTIC` 弹性微膨，`PLAIN` 采用 `TINT`；
 * - 严格保证 `prismInteractiveSurface` 包裹底色与文字，禁用态整体 0.38f 不再底色满饱和。
 */
@Composable
fun PrismButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: PrismButtonKind = PrismButtonKind.TONAL,
    icon: Int? = null,
    enabled: Boolean = true,
    height: Dp = 44.dp,
) {
    val c = Prism.colors
    val targetBg = when (kind) {
        PrismButtonKind.FILLED -> c.primary
        PrismButtonKind.TONAL -> c.block
        PrismButtonKind.SOFT -> c.primaryContainer
        PrismButtonKind.PLAIN -> Color.Transparent
        PrismButtonKind.DESTRUCTIVE -> c.block
    }
    val targetFg = when (kind) {
        PrismButtonKind.FILLED -> c.onPrimary
        PrismButtonKind.TONAL -> c.text
        PrismButtonKind.SOFT -> c.onPrimaryContainer
        PrismButtonKind.PLAIN -> c.primary
        PrismButtonKind.DESTRUCTIVE -> c.error
    }
    val bg by animateColorAsState(targetBg, tween(PrismMotion.LOOK_MORPH_MS), label = "prism-btn-bg")
    val fg by animateColorAsState(targetFg, tween(PrismMotion.LOOK_MORPH_MS), label = "prism-btn-fg")
    val look = if (kind == PrismButtonKind.PLAIN) PrismPressLook.TINT else PrismPressLook.ELASTIC
    val haptic = if (kind == PrismButtonKind.FILLED || kind == PrismButtonKind.DESTRUCTIVE) {
        PrismHaptic.TAP
    } else {
        PrismHaptic.NONE
    }
    Row(
        modifier
            .heightIn(min = height)
            .prismInteractiveSurface(
                shape = PrismShapes.button,
                backgroundColor = bg,
                look = look,
                enabled = enabled,
                maxElasticGrowth = 10.dp,
                haptic = haptic,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = if (kind == PrismButtonKind.PLAIN) 12.dp else 18.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Sign(icon, null, Modifier.size(18.dp), fg)
            Spacer(Modifier.width(7.dp))
        }
        Text(
            text,
            style = PrismType.button,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 顶栏标准 `44.dp` 圆形玻璃/实心胶囊按钮（对齐 prism_ui `TonalButtonSize.bar`）。 */
@Composable
fun PrismBarButton(
    icon: Int,
    label: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Prism.colors.text,
    enabled: Boolean = true,
) {
    val c = Prism.colors
    val glass = Prism.liquidGlass
    val pressState = rememberPrismPressState(PrismPressLook.ELASTIC)
    val density = LocalDensity.current
    val maxGrowthPx = with(density) { 10.dp.toPx() }
    Box(
        modifier
            .size(44.dp)
            .onSizeChanged { pressState.sizePx = it }
            .graphicsLayer {
                if (!enabled) {
                    alpha = PrismMotion.DISABLED_ALPHA
                } else {
                    val p = pressState.progress.value
                    val longest = max(size.width, size.height)
                    val swell = 1f + p * PrismMotion.elasticGrowth(longest, maxGrowthPx)
                    scaleX = swell
                    scaleY = swell
                    translationX = pressState.pullX.value
                    translationY = pressState.pullY.value
                }
            }
            .then(
                if (glass) {
                    Modifier.prismGlass(CircleShape, shadow = 8.dp)
                } else {
                    Modifier
                        .clip(CircleShape)
                        .background(c.card)
                },
            )
            .prismInteractiveSurface(
                shape = CircleShape,
                backgroundColor = Color.Transparent,
                look = PrismPressLook.ELASTIC,
                enabled = enabled,
                state = pressState,
                haptic = PrismHaptic.NONE,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Sign(icon, label, Modifier.size(22.dp), tint)
    }
}

@Composable
fun PrismIconButton(
    icon: Int,
    label: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Prism.colors.text,
    background: Color = Prism.colors.block,
    size: Dp = 44.dp,
    enabled: Boolean = true,
    plain: Boolean = false,
) {
    Box(
        modifier
            .size(size)
            .prismInteractiveSurface(
                shape = CircleShape,
                backgroundColor = if (plain) Color.Transparent else background,
                look = if (plain) PrismPressLook.TINT else PrismPressLook.ELASTIC,
                enabled = enabled,
                maxElasticGrowth = 10.dp,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Sign(icon, label, Modifier.size(size * 0.52f), tint)
    }
}

@Composable
fun PrismGlyphButton(
    text: String,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Color.White,
    background: Color = Color.White.copy(alpha = 0.14f),
    size: Dp = 42.dp,
) {
    Box(
        modifier
            .size(size)
            .prismInteractiveSurface(
                shape = PrismShapes.full,
                backgroundColor = background,
                look = PrismPressLook.ELASTIC,
                maxElasticGrowth = 8.dp,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = PrismType.title3, color = tint)
    }
}

/**
 * Prism 开关（对齐 prism_ui `Switch`）：
 * - 52×32dp 轨道 + 24dp 静态滑块（静止 0 阴影，不整体发虚）；
 * - 切换中段按 sin(π·t) 水平拉伸至 32×22dp；按压或拖动时滑块抬升膨胀至 30×30dp 并浮现柔和阴影；
 * - 支持点击（带 180ms 抬升保持）与水平拖拽切换 + 触觉反馈 + 父行按压仲裁。
 */
@Composable
fun PrismSwitch(
    on: Boolean,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    val c = Prism.colors
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val parentClaim = LocalPrismPressClaim.current
    val density = LocalDensity.current

    val progress = remember { Animatable(if (on) 1f else 0f) }
    val lift = remember { Animatable(0f) }
    var dragging by remember { mutableStateOf(false) }

    LaunchedEffect(on) {
        if (!dragging) {
            progress.animateTo(if (on) 1f else 0f, PrismMotion.switchThumbSpring)
        }
    }

    val trackColor by animateColorAsState(
        if (progress.value >= 0.5f) c.primary else c.inset,
        tween(PrismMotion.LOOK_MORPH_MS),
        label = "prism-switch-track",
    )
    val thumbColor by animateColorAsState(
        if (progress.value >= 0.5f) c.onPrimary else Color.White,
        tween(PrismMotion.LOOK_MORPH_MS),
        label = "prism-switch-thumb",
    )

    val trackW = 52.dp
    val trackH = 32.dp
    val travelPx = with(density) { 20.dp.toPx() }

    Box(
        Modifier
            .size(56.dp, 44.dp)
            .graphicsLayer { alpha = if (enabled) 1f else PrismMotion.DISABLED_ALPHA }
            .semantics { this.role = Role.Switch }
            .pointerInput(enabled, on) {
                if (!enabled) return@pointerInput
                val slop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    parentClaim?.claimedByChild = true
                    val startX = down.position.x
                    val startProgress = progress.value
                    var moved = false
                    var dragFraction = startProgress
                    val liftJob = scope.launch {
                        lift.animateTo(1f, tween(PrismMotion.SWITCH_PRESS_MS))
                    }
                    try {
                        while (true) {
                            val ev = awaitPointerEvent(PointerEventPass.Main)
                            val ch = ev.changes.firstOrNull { it.id == down.id }
                            if (ch == null || !ch.pressed) break
                            val dx = ch.position.x - startX
                            if (!moved && abs(dx) > slop * 0.6f) {
                                moved = true
                                dragging = true
                            }
                            if (moved) {
                                ch.consume()
                                dragFraction = (startProgress + dx / travelPx).coerceIn(0f, 1f)
                                scope.launch { progress.snapTo(dragFraction) }
                            }
                        }
                        val nextOn = if (moved) dragFraction >= 0.5f else !on
                        if (nextOn != on) {
                            view.prismHaptic(if (nextOn) PrismHaptic.TOGGLE_ON else PrismHaptic.TOGGLE_OFF)
                            onChange(nextOn)
                        }
                        scope.launch {
                            progress.animateTo(if (nextOn) 1f else 0f, PrismMotion.switchThumbSpring)
                        }
                    } finally {
                        dragging = false
                        parentClaim?.claimedByChild = false
                        liftJob.cancel()
                        scope.launch {
                            if (!moved) delay(PrismMotion.SWITCH_TAP_LIFT_MS)
                            lift.animateTo(0f, tween(PrismMotion.SWITCH_PRESS_MS))
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val p = progress.value.coerceIn(0f, 1f)
        val l = lift.value.coerceIn(0f, 1f)
        val midStretch = sin(p * PI).toFloat()
        val thumbW = (24f + midStretch * 8f + l * 6f).dp
        val thumbH = (24f - midStretch * 2f + l * 5f).dp
        val inset = 4.dp
        val xOffset = inset + (trackW - inset * 2 - thumbW) * p

        Box(
            Modifier
                .size(trackW, trackH)
                .clip(CircleShape)
                .background(trackColor),
        )
        Box(
            Modifier
                .width(trackW)
                .height(trackH),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                Modifier
                    .offset { IntOffset(xOffset.roundToPx(), 0) }
                    .size(thumbW, thumbH)
                    .prismOuterShadow(
                        shape = CircleShape,
                        blurRadius = 6.dp,
                        offsetY = 2.dp,
                        alpha = 0.20f * l,
                        contactAlpha = 0f,
                    )
                    .clip(CircleShape)
                    .background(thumbColor),
            )
        }
    }
}

/**
 * Prism 分段控件（对齐 prism_ui `SegmentedControl`）：
 * - 44dp 高、4dp 内距、外轨与滑块同为 `CircleShape`（100% 同心）；
 * - 滑块填充 `c.primary`，双层 `clipRect` 实现文字随滑块滑动逐像素反白；
 * - 支持点击弹簧滑移（`travelSpring`）+ 水平抓拖切换（`followSpring`）+ 跨段触觉。
 */
@Composable
fun <T> PrismSegmented(
    options: List<Pair<T, String>>,
    value: T,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onChange: (T) -> Unit,
) {
    if (options.isEmpty()) return
    val c = Prism.colors
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val count = options.size
    val selectedIndex = options.indexOfFirst { it.first == value }.coerceAtLeast(0)
    val thumbPos = remember { Animatable(selectedIndex.toFloat()) }
    var dragging by remember { mutableStateOf(false) }
    var lastHapticIdx by remember { mutableIntStateOf(selectedIndex) }
    val lift = remember { Animatable(0f) }

    LaunchedEffect(selectedIndex, count) {
        if (!dragging) {
            thumbPos.animateTo(selectedIndex.toFloat().coerceIn(0f, (count - 1).toFloat()), PrismMotion.travelSpring)
        }
    }

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(44.dp)
            .graphicsLayer { alpha = if (enabled) 1f else PrismMotion.DISABLED_ALPHA }
            .clip(CircleShape)
            .background(c.inset)
            .padding(4.dp)
            .pointerInput(options, enabled, value) {
                if (!enabled || count <= 1) return@pointerInput
                val slop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val segW = (size.width / count.toFloat()).coerceAtLeast(1f)
                    val downIdx = (down.position.x / segW).toInt().coerceIn(0, count - 1)
                    val grabbedThumb = abs(downIdx - thumbPos.value) < 0.7f
                    var moved = false
                    lastHapticIdx = selectedIndex
                    val liftJob = scope.launch { lift.animateTo(1f, PrismMotion.liftSpring) }
                    try {
                        while (true) {
                            val ev = awaitPointerEvent(PointerEventPass.Main)
                            val ch = ev.changes.firstOrNull { it.id == down.id }
                            if (ch == null || !ch.pressed) break
                            val dx = ch.position.x - down.position.x
                            if (!moved && abs(dx) > slop * 0.5f && grabbedThumb) {
                                moved = true
                                dragging = true
                            }
                            if (moved) {
                                ch.consume()
                                val raw = (ch.position.x / segW - 0.5f)
                                val clamped = when {
                                    raw < 0f -> prismRubberBand(raw, 0.35f)
                                    raw > count - 1f -> (count - 1f) + prismRubberBand(raw - (count - 1f), 0.35f)
                                    else -> raw
                                }
                                val snapped = clamped.roundToInt().coerceIn(0, count - 1)
                                if (snapped != lastHapticIdx) {
                                    lastHapticIdx = snapped
                                    view.prismHaptic(PrismHaptic.SELECTION)
                                }
                                scope.launch { thumbPos.snapTo(clamped) }
                            }
                        }
                        val targetIdx = if (moved) {
                            thumbPos.value.roundToInt().coerceIn(0, count - 1)
                        } else {
                            downIdx
                        }
                        if (options[targetIdx].first != value) {
                            if (!moved) view.prismHaptic(PrismHaptic.SELECTION)
                            onChange(options[targetIdx].first)
                        }
                        scope.launch {
                            thumbPos.animateTo(targetIdx.toFloat(), PrismMotion.travelSpring)
                        }
                    } finally {
                        dragging = false
                        liftJob.cancel()
                        scope.launch { lift.animateTo(0f, PrismMotion.liftSpring) }
                    }
                }
            },
    ) {
        val segWidth = maxWidth / count.toFloat()
        val density = LocalDensity.current
        val segWidthPx = with(density) { segWidth.toPx() }
        val thumbLeftPx = (thumbPos.value * segWidthPx)
        val thumbRightPx = thumbLeftPx + segWidthPx
        val l = lift.value

        // 底层未选中文字
        Row(Modifier.fillMaxSize()) {
            options.forEach { (_, label) ->
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    Text(
                        label,
                        style = PrismType.subheadline.copy(fontWeight = FontWeight.Medium),
                        color = c.secondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 6.dp),
                    )
                }
            }
        }

        // 滑动主色胶囊滑块
        Box(
            Modifier
                .offset { IntOffset(thumbLeftPx.roundToInt(), 0) }
                .width(segWidth)
                .fillMaxHeight()
                .graphicsLayer {
                    val s = 1f + 0.025f * l
                    scaleX = s
                    scaleY = s
                }
                .prismOuterShadow(
                    shape = CircleShape,
                    blurRadius = 6.dp,
                    offsetY = 2.dp,
                    alpha = 0.09f * l,
                    contactAlpha = 0f,
                )
                .clip(CircleShape)
                .background(c.primary),
        )

        // 顶层按滑块区域裁剪的反白文字（滑动过程中平滑双色过渡）
        Row(
            Modifier
                .fillMaxSize()
                .drawWithContent {
                    clipRect(
                        left = thumbLeftPx.coerceIn(0f, size.width),
                        top = 0f,
                        right = thumbRightPx.coerceIn(0f, size.width),
                        bottom = size.height,
                    ) {
                        this@drawWithContent.drawContent()
                    }
                },
        ) {
            options.forEach { (_, label) ->
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    Text(
                        label,
                        style = PrismType.subheadline.copy(fontWeight = FontWeight.SemiBold),
                        color = c.onPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 6.dp),
                    )
                }
            }
        }
    }
}

/** 独立可交互全胶囊筛选 Chip（36dp 高，无未选中边框）。 */
@Composable
fun PrismFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val c = Prism.colors
    val bg by animateColorAsState(
        if (selected) c.primary else c.block,
        tween(PrismMotion.LOOK_MORPH_MS),
        label = "prism-chip-bg",
    )
    val fg by animateColorAsState(
        if (selected) c.onPrimary else c.text,
        tween(PrismMotion.LOOK_MORPH_MS),
        label = "prism-chip-fg",
    )
    Box(
        modifier
            .heightIn(min = 36.dp)
            .prismInteractiveSurface(
                shape = PrismShapes.chip,
                backgroundColor = bg,
                look = if (selected) PrismPressLook.NONE else PrismPressLook.INK,
                enabled = enabled,
                inkColor = fg,
                haptic = if (selected) PrismHaptic.NONE else PrismHaptic.SELECTION,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = PrismType.subheadline.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            ),
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 紧凑状态标签（对齐 prism_ui `TonalChip`：8dp 圆角、caption1 SemiBold）。 */
@Composable
fun PrismTag(
    text: String,
    modifier: Modifier = Modifier,
    background: Color = Prism.colors.block,
    contentColor: Color = Prism.colors.secondaryText,
) {
    Box(
        modifier
            .clip(PrismShapes.sm)
            .background(background)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = PrismType.caption1.copy(fontWeight = FontWeight.SemiBold),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> PrismChoiceFlow(
    options: List<Pair<T, String>>,
    now: T,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onChange: (T) -> Unit,
) {
    FlowRow(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { (k, label) ->
            val selected = k == now
            PrismFilterChip(
                label = label,
                selected = selected,
                enabled = enabled,
                onClick = { if (!selected) onChange(k) },
            )
        }
    }
}

@Composable
private fun PrismFieldShell(
    focused: Boolean,
    isError: Boolean,
    shape: Shape,
    modifier: Modifier = Modifier,
    errorText: String? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val c = Prism.colors
    val targetBorderColor = when {
        isError -> c.error
        focused -> c.primary
        else -> Color.Transparent
    }
    val borderColor by animateColorAsState(targetBorderColor, tween(167), label = "prism-field-border-color")
    val borderWidth by animateDpAsState(if (focused || isError) 2.dp else 0.dp, tween(167), label = "prism-field-border-w")

    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(shape)
                .background(c.block)
                .then(if (borderWidth > 0.dp) Modifier.border(borderWidth, borderColor, shape) else Modifier)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            content()
        }
        AnimatedVisibility(visible = !errorText.isNullOrEmpty(), enter = fadeIn(tween(150)), exit = fadeOut(tween(120))) {
            Text(
                errorText.orEmpty(),
                style = PrismType.footnote,
                color = c.error,
                modifier = Modifier.padding(start = 14.dp, top = 6.dp),
            )
        }
    }
}

@Composable
fun PrismField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    enabled: Boolean = true,
    isError: Boolean = false,
    errorText: String? = null,
    singleLine: Boolean = true,
    shape: Shape = PrismShapes.md,
    textStyle: TextStyle = PrismType.body,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val c = Prism.colors
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    PrismFieldShell(focused, isError, shape, modifier, errorText) {
        leading?.invoke()
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.weight(1f),
            enabled = enabled,
            singleLine = singleLine,
            textStyle = textStyle.copy(color = if (enabled) c.text else c.tertiaryText),
            cursorBrush = SolidColor(if (isError) c.error else c.primary),
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            visualTransformation = visualTransformation,
            interactionSource = interaction,
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty() && placeholder.isNotEmpty()) {
                        Text(placeholder, style = textStyle, color = c.secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    inner()
                }
            },
        )
        trailing?.invoke()
    }
}

@Composable
fun PrismField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    enabled: Boolean = true,
    isError: Boolean = false,
    errorText: String? = null,
    singleLine: Boolean = true,
    shape: Shape = PrismShapes.md,
    textStyle: TextStyle = PrismType.body,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val c = Prism.colors
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    PrismFieldShell(focused, isError, shape, modifier, errorText) {
        leading?.invoke()
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.weight(1f),
            enabled = enabled,
            singleLine = singleLine,
            textStyle = textStyle.copy(color = if (enabled) c.text else c.tertiaryText),
            cursorBrush = SolidColor(if (isError) c.error else c.primary),
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            visualTransformation = visualTransformation,
            interactionSource = interaction,
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.text.isEmpty() && placeholder.isNotEmpty()) {
                        Text(placeholder, style = textStyle, color = c.secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    inner()
                }
            },
        )
        trailing?.invoke()
    }
}

/**
 * Prism 弹窗（对齐 prism_ui `AlertDialog`）：
 * - 最大宽 `348.dp`，`34.dp` 圆角，使用 `surface.floating` + Liquid Glass（外侧柔和投影）；
 * - 1.12f → 1.0f 弹簧入场动画 + `safeDrawing` 避让挖孔与输入法。
 */
@Composable
fun PrismDialog(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scale = remember { Animatable(1.12f) }
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { scale.animateTo(1f, PrismMotion.dialogPopSpring) }
        launch { alpha.animateTo(1f, tween(180)) }
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Top + WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal,
                    ),
                )
                .padding(horizontal = 24.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier
                    .widthIn(min = 280.dp, max = 348.dp)
                    .fillMaxWidth()
                    .graphicsLayer {
                        scaleX = scale.value
                        scaleY = scale.value
                        this.alpha = alpha.value
                    }
                    .prismGlass(PrismShapes.alert, shadow = 24.dp)
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                content = content,
            )
        }
    }
}

/**
 * 自适应弹窗动作栏（对齐 prism_ui `_RenderAlertActions`）：
 * 2 钮文案放得下时并排等宽，超宽时自动转为竖排且取消按钮置底；全部 48dp 全胶囊。
 */
@Composable
fun PrismAlertActions(
    confirmText: String,
    onConfirm: () -> Unit,
    dismissText: String? = null,
    onDismiss: (() -> Unit)? = null,
    destructive: Boolean = false,
    confirmEnabled: Boolean = true,
) {
    val gap = 8.dp
    if (dismissText == null || onDismiss == null) {
        PrismButton(
            text = confirmText,
            onClick = onConfirm,
            modifier = Modifier.fillMaxWidth(),
            kind = if (destructive) PrismButtonKind.DESTRUCTIVE else PrismButtonKind.FILLED,
            enabled = confirmEnabled,
            height = 48.dp,
        )
        return
    }
    Layout(
        modifier = Modifier.fillMaxWidth(),
        content = {
            PrismButton(
                text = dismissText,
                onClick = onDismiss,
                kind = PrismButtonKind.TONAL,
                height = 48.dp,
            )
            PrismButton(
                text = confirmText,
                onClick = onConfirm,
                kind = if (destructive) PrismButtonKind.DESTRUCTIVE else PrismButtonKind.FILLED,
                enabled = confirmEnabled,
                height = 48.dp,
            )
        },
    ) { measurables, constraints ->
        val gapPx = gap.roundToPx()
        val halfWidth = ((constraints.maxWidth - gapPx) / 2).coerceAtLeast(0)
        val dismissIntrinsic = measurables[0].maxIntrinsicWidth(constraints.maxHeight)
        val confirmIntrinsic = measurables[1].maxIntrinsicWidth(constraints.maxHeight)
        val fitsSideBySide = dismissIntrinsic <= halfWidth && confirmIntrinsic <= halfWidth

        if (fitsSideBySide) {
            val cellConstraints = constraints.copy(minWidth = halfWidth, maxWidth = halfWidth)
            val p0 = measurables[0].measure(cellConstraints)
            val p1 = measurables[1].measure(cellConstraints)
            val h = max(p0.height, p1.height)
            layout(constraints.maxWidth, h) {
                p0.placeRelative(0, (h - p0.height) / 2)
                p1.placeRelative(halfWidth + gapPx, (h - p1.height) / 2)
            }
        } else {
            val fullConstraints = constraints.copy(minWidth = constraints.maxWidth, maxWidth = constraints.maxWidth)
            // 竖排时确认在上、取消置底（iOS Alert 规范）
            val pConfirm = measurables[1].measure(fullConstraints)
            val pDismiss = measurables[0].measure(fullConstraints)
            val totalH = pConfirm.height + gapPx + pDismiss.height
            layout(constraints.maxWidth, totalH) {
                pConfirm.placeRelative(0, 0)
                pDismiss.placeRelative(0, pConfirm.height + gapPx)
            }
        }
    }
}

@Composable
fun PrismAlert(
    title: String,
    text: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismissText: String? = null,
    destructive: Boolean = false,
    icon: Int? = null,
) {
    val c = Prism.colors
    PrismDialog(onDismiss = onDismiss) {
        if (icon != null) {
            Sign(icon, null, Modifier.size(30.dp), if (destructive) c.error else c.primary)
            Spacer(Modifier.height(10.dp))
        }
        Text(
            title,
            style = PrismType.headline,
            color = c.text,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 6.dp),
        )
        if (text.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text,
                style = PrismType.subheadline,
                color = c.secondaryText,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 6.dp),
            )
        }
        Spacer(Modifier.height(20.dp))
        PrismAlertActions(
            confirmText = confirmText,
            onConfirm = onConfirm,
            dismissText = dismissText,
            onDismiss = onDismiss,
            destructive = destructive,
        )
    }
}

/**
 * 可拖拽半屏/自适应底部抽屉弹窗（Berry Design Sheet 规范）：
 * - 用于多选项列表、分组选择、上下文菜单与非破坏性表单；居中 [PrismAlert] 仅用于简短决策与危险确认；
 * - 顶部 28dp 圆角 + 36×4dp 拖拽把手；向下拖拽超 28% 或快速下甩收起，向上越界触发 iOS 橡皮筋回弹。
 */
@Composable
fun PrismSheet(
    onDismiss: () -> Unit,
    title: String? = null,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Prism.colors
    val scope = rememberCoroutineScope()
    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    var sheetHeightPx by remember { mutableFloatStateOf(600f) }
    val offsetY = remember { Animatable(900f) }
    val scrimAlpha = remember { Animatable(0f) }

    fun dismissAnimated() {
        scope.launch {
            launch { scrimAlpha.animateTo(0f, tween(180)) }
            offsetY.animateTo(sheetHeightPx + 120f, tween(210))
            onDismiss()
        }
    }

    LaunchedEffect(Unit) {
        launch { scrimAlpha.animateTo(1f, tween(200)) }
        offsetY.animateTo(0f, PrismMotion.travelSpring)
    }

    Dialog(
        onDismissRequest = { dismissAnimated() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val dragProgress = (offsetY.value / sheetHeightPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(c.scrim.copy(alpha = c.scrim.alpha * scrimAlpha.value * (1f - dragProgress * 0.85f)))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { dismissAnimated() },
            )

            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .onSizeChanged { if (it.height > 0) sheetHeightPx = it.height.toFloat() }
                    .graphicsLayer { translationY = offsetY.value }
                    .prismGlass(sheetShape, shadow = 24.dp)
                    .imePadding()
                    .navigationBarsPadding()
                    .pointerInput(Unit) {
                        var lastVelocity = 0f
                        detectVerticalDragGestures(
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                lastVelocity = dragAmount
                                val raw = offsetY.value + dragAmount
                                val next = if (raw < 0f) prismRubberBand(raw, 110f) else raw
                                scope.launch { offsetY.snapTo(next) }
                            },
                            onDragEnd = {
                                if (offsetY.value > sheetHeightPx * 0.28f || lastVelocity > 28f) {
                                    dismissAnimated()
                                } else {
                                    scope.launch { offsetY.animateTo(0f, PrismMotion.travelSpring) }
                                }
                            },
                            onDragCancel = {
                                scope.launch { offsetY.animateTo(0f, PrismMotion.travelSpring) }
                            },
                        )
                    }
                    .padding(horizontal = 20.dp)
                    .padding(top = 10.dp, bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .size(width = 36.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(c.tertiaryText.copy(alpha = 0.45f)),
                )
                if (title != null) {
                    Spacer(Modifier.height(14.dp))
                    Text(
                        title,
                        style = PrismType.headline,
                        color = c.text,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (!subtitle.isNullOrEmpty()) {
                        Spacer(Modifier.height(3.dp))
                        Text(
                            subtitle,
                            style = PrismType.footnote,
                            color = c.secondaryText,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                } else {
                    Spacer(Modifier.height(12.dp))
                }
                content()
            }
        }
    }
}
/** 单轨胶囊进度条（已修复不确定态绘制双轨高度翻倍 Bug）。 */
@Composable
fun PrismProgress(
    progress: Float?,
    modifier: Modifier = Modifier,
    height: Dp = 5.dp,
    color: Color = Prism.colors.primary,
    trackColor: Color = Prism.colors.inset,
) {
    if (progress != null) {
        Canvas(modifier.fillMaxWidth().height(height)) {
            val r = size.height / 2f
            drawRoundRect(trackColor, cornerRadius = CornerRadius(r, r))
            val p = progress.coerceIn(0f, 1f)
            if (p > 0f) {
                drawRoundRect(
                    color,
                    size = Size(max(size.width * p, size.height), size.height),
                    cornerRadius = CornerRadius(r, r),
                )
            }
        }
    } else {
        val t = rememberInfiniteTransition(label = "prism-progress")
        val x by t.animateFloat(
            0f, 1f,
            infiniteRepeatable(tween(1100), RepeatMode.Restart),
            label = "prism-progress-x",
        )
        Canvas(modifier.fillMaxWidth().height(height)) {
            val r = size.height / 2f
            drawRoundRect(trackColor, cornerRadius = CornerRadius(r, r))
            val w = size.width * 0.32f
            val start = (size.width + w) * x - w
            drawRoundRect(
                color,
                topLeft = Offset(start.coerceIn(0f, (size.width - w).coerceAtLeast(0f)), 0f),
                size = Size(w, size.height),
                cornerRadius = CornerRadius(r, r),
            )
        }
    }
}

@Composable
fun PrismSpinner(size: Dp = 22.dp, color: Color = Prism.colors.primary) {
    val t = rememberInfiniteTransition(label = "prism-spinner")
    val angle by t.animateFloat(
        0f, 360f,
        infiniteRepeatable(tween(900), RepeatMode.Restart),
        label = "prism-spinner-angle",
    )
    Canvas(Modifier.size(size)) {
        val stroke = this.size.minDimension / 9f
        drawArc(
            color.copy(alpha = 0.18f),
            0f, 360f, false,
            style = Stroke(stroke, cap = StrokeCap.Round),
        )
        drawArc(
            color,
            angle, 110f, false,
            style = Stroke(stroke, cap = StrokeCap.Round),
        )
    }
}

@Composable
fun PrismRing(whole: Float, size: Dp, label: String? = null) {
    val c = Prism.colors
    val contentColor = LocalContentColor.current
    val p by animateFloatAsState(whole.coerceIn(0f, 1f), tween(320), label = "prism-ring")
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = this.size.minDimension / 14f
            val inset = stroke / 2f
            drawArc(
                contentColor.copy(alpha = 0.16f), 0f, 360f, false,
                topLeft = Offset(inset, inset),
                size = Size(this.size.width - stroke, this.size.height - stroke),
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
            drawArc(
                c.primary, -90f, 360f * p, false,
                topLeft = Offset(inset, inset),
                size = Size(this.size.width - stroke, this.size.height - stroke),
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
        }
        Text(
            label ?: "${(whole * 100).toInt()}%",
            style = if (size > 72.dp) PrismType.title2 else PrismType.footnote.copy(fontWeight = FontWeight.SemiBold),
            color = contentColor,
        )
    }
}

@Composable
fun PrismNotice(
    icon: Int,
    text: String,
    bad: Boolean = false,
    modifier: Modifier = Modifier,
    neutral: Boolean = false,
) {
    val c = Prism.colors
    val fg = when {
        bad -> c.error
        neutral -> c.secondaryText
        else -> c.primary
    }
    val bg = when {
        bad -> c.errorContainer
        neutral -> c.block
        else -> c.primaryContainer
    }
    val ink = when {
        bad -> c.onErrorContainer
        neutral -> c.text
        else -> c.onPrimaryContainer
    }
    Row(
        modifier
            .fillMaxWidth()
            .clip(PrismShapes.md)
            .background(bg)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Sign(icon, null, Modifier.size(20.dp), fg)
        Text(text, Modifier.weight(1f), style = PrismType.footnote, color = ink)
    }
}

/**
 * 确定性图标语义映射（避免按 R.drawable 整数哈希随机乱跳色）。
 */
internal fun semanticGlyphToneForIcon(icon: Int): PrismGlyphTone = when (icon) {
    com.berry.osandroid.R.drawable.ic_delete -> PrismGlyphTone.DANGER
    com.berry.osandroid.R.drawable.ic_check_circle -> PrismGlyphTone.SUCCESS
    com.berry.osandroid.R.drawable.ic_layers,
    com.berry.osandroid.R.drawable.ic_phone_android,
    com.berry.osandroid.R.drawable.ic_play_arrow,
    com.berry.osandroid.R.drawable.ic_wifi,
    com.berry.osandroid.R.drawable.ic_bolt -> PrismGlyphTone.CONNECTION
    com.berry.osandroid.R.drawable.ic_image,
    com.berry.osandroid.R.drawable.ic_download,
    com.berry.osandroid.R.drawable.ic_folder,
    com.berry.osandroid.R.drawable.ic_storage,
    com.berry.osandroid.R.drawable.ic_description -> PrismGlyphTone.DATA
    com.berry.osandroid.R.drawable.ic_palette,
    com.berry.osandroid.R.drawable.ic_speed,
    com.berry.osandroid.R.drawable.ic_memory,
    com.berry.osandroid.R.drawable.ic_tune,
    com.berry.osandroid.R.drawable.ic_screen_rotation,
    com.berry.osandroid.R.drawable.ic_settings,
    com.berry.osandroid.R.drawable.ic_edit -> PrismGlyphTone.SETTINGS
    else -> PrismGlyphTone.SYSTEM
}

/**
 * Prism 图标徽章（对齐 prism_ui `GlyphBadge`）：
 * `30.dp` 盒、`8.dp` 圆角（大尺寸按比例 0.27）、`20.dp` 图标（66%），支持确定性语义色与真单色。
 */
@Composable
fun PrismBadge(
    icon: Int,
    modifier: Modifier = Modifier,
    size: Dp = 30.dp,
    tone: Int? = null,
    glyphTone: PrismGlyphTone? = null,
    selected: Boolean = false,
    danger: Boolean = false,
) {
    val c = Prism.colors
    val resolvedTone = glyphTone ?: when {
        danger -> PrismGlyphTone.DANGER
        tone != null -> PrismGlyphTone.entries[abs(tone) % 4]
        else -> semanticGlyphToneForIcon(icon)
    }
    val (plate, ink) = when {
        danger || resolvedTone == PrismGlyphTone.DANGER -> c.error to c.onError
        resolvedTone == PrismGlyphTone.SUCCESS -> c.success to c.onSuccess
        selected -> c.primary to c.onPrimary
        else -> {
            val idx = when (resolvedTone) {
                PrismGlyphTone.CONNECTION -> 0
                PrismGlyphTone.DATA -> 1
                PrismGlyphTone.SETTINGS -> 2
                else -> 3
            }
            c.glyphPlates[idx] to c.glyphInks[idx]
        }
    }
    val badgeShape = if (size <= 32.dp) PrismShapes.badge else PrismSquircle(size * 0.27f)
    Box(
        modifier
            .size(size)
            .clip(badgeShape)
            .background(plate),
        contentAlignment = Alignment.Center,
    ) {
        Sign(icon, null, Modifier.size(size * 0.65f), ink)
    }
}

/** Prism 悬浮胶囊动作钮（支持水平平滑展开/收起 + 弹性按压 + 外侧柔和投影）。 */
@Composable
fun PrismFab(
    text: String,
    icon: Int,
    expanded: Boolean = true,
    onClick: () -> Unit,
) {
    val c = Prism.colors
    val pressState = rememberPrismPressState(PrismPressLook.ELASTIC)
    val density = LocalDensity.current
    val maxGrowthPx = with(density) { 10.dp.toPx() }
    Row(
        Modifier
            .height(48.dp)
            .onSizeChanged { pressState.sizePx = it }
            .graphicsLayer {
                val p = pressState.progress.value
                val longest = max(size.width, size.height)
                val swell = 1f + p * PrismMotion.elasticGrowth(longest, maxGrowthPx)
                scaleX = swell
                scaleY = swell
                translationX = pressState.pullX.value
                translationY = pressState.pullY.value
            }
            .prismOuterShadow(
                shape = PrismShapes.full,
                blurRadius = 16.dp,
                offsetY = 6.dp,
                alpha = if (c.dark) 0.34f else 0.16f,
                contactAlpha = 0.06f,
            )
            .prismInteractiveSurface(
                shape = PrismShapes.full,
                backgroundColor = c.primary,
                look = PrismPressLook.ELASTIC,
                state = pressState,
                haptic = PrismHaptic.TAP,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = if (expanded) 18.dp else 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Sign(icon, text, Modifier.size(22.dp), c.onPrimary)
        AnimatedVisibility(
            visible = expanded,
            enter = expandHorizontally(tween(220)) + fadeIn(tween(180)),
            exit = shrinkHorizontally(tween(180)) + fadeOut(tween(120)),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(8.dp))
                Text(text, style = PrismType.button, color = c.onPrimary, maxLines = 1)
            }
        }
    }
}

/**
 * Prism 底部悬浮液态玻璃导航 Dock（对齐 prism_ui `NavigationDock`）：
 * - 全胶囊 `CircleShape`（4 项 `maxWidth = 360.dp`，高 `62.dp`，内距 `4.dp`）；
 * - 单一弹簧滑动 Lens 胶囊，支持点击飞滑、按住水平拖拽划选、越界橡皮筋微伸、抬升弹性与跨项触觉；
 * - 图标 `26.dp` + `10sp/12sp Medium` 标签，实时向宿主回调测量高度以杜绝内容/FAB 被遮挡。
 */
@Composable
fun PrismNavigationDock(
    items: List<Pair<Int, String>>,
    selected: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onMeasuredHeight: ((Dp) -> Unit)? = null,
) {
    if (items.isEmpty()) return
    val c = Prism.colors
    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val count = items.size

    val lensPos = remember { Animatable(selected.toFloat()) }
    val dockPress = remember { Animatable(0f) }
    val pullX = remember { Animatable(0f) }
    var dragging by remember { mutableStateOf(false) }
    var lastHapticIdx by remember { mutableIntStateOf(selected) }

    LaunchedEffect(selected, count) {
        if (!dragging) {
            lensPos.animateTo(selected.toFloat().coerceIn(0f, (count - 1).toFloat()), PrismMotion.travelSpring)
        }
    }

    val maxDockWidth = if (count <= 4) (count * 86 + 16).dp else 440.dp
    val lensBg = if (c.dark) c.primary.copy(alpha = 0.24f) else c.primary.copy(alpha = 0.14f)

    Box(
        modifier
            .fillMaxWidth()
            .onSizeChanged { sz ->
                if (onMeasuredHeight != null && sz.height > 0) {
                    onMeasuredHeight(with(density) { sz.height.toDp() })
                }
            }
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        BoxWithConstraints(
            Modifier
                .widthIn(max = maxDockWidth)
                .fillMaxWidth()
                .height(62.dp)
                .graphicsLayer {
                    val swell = 1f + 0.025f * dockPress.value
                    scaleX = swell
                    scaleY = swell
                    translationX = pullX.value
                }
                .prismGlass(PrismShapes.full, shadow = 20.dp)
                .padding(4.dp)
                .pointerInput(items, selected) {
                    val slop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val slotW = (size.width / count.toFloat()).coerceAtLeast(1f)
                        val downIdx = (down.position.x / slotW).toInt().coerceIn(0, count - 1)
                        var moved = false
                        lastHapticIdx = selected
                        val swellJob = scope.launch { dockPress.animateTo(1f, PrismMotion.pressSpring) }
                        try {
                            while (true) {
                                val ev = awaitPointerEvent(PointerEventPass.Main)
                                val ch = ev.changes.firstOrNull { it.id == down.id }
                                if (ch == null || !ch.pressed) break
                                val dx = ch.position.x - down.position.x
                                if (!moved && abs(dx) > slop * 0.55f) {
                                    moved = true
                                    dragging = true
                                }
                                if (moved) {
                                    ch.consume()
                                    val raw = (ch.position.x / slotW) - 0.5f
                                    val clamped = raw.coerceIn(0f, (count - 1).toFloat())
                                    val overshoot = when {
                                        raw < 0f -> raw * slotW
                                        raw > count - 1f -> (raw - (count - 1f)) * slotW
                                        else -> 0f
                                    }
                                    val snapped = clamped.roundToInt().coerceIn(0, count - 1)
                                    if (snapped != lastHapticIdx) {
                                        lastHapticIdx = snapped
                                        view.prismHaptic(PrismHaptic.SELECTION)
                                        onSelected(snapped)
                                    }
                                    scope.launch {
                                        lensPos.snapTo(clamped)
                                        pullX.snapTo(prismRubberBand(overshoot, 28f))
                                    }
                                }
                            }
                            val targetIdx = if (moved) {
                                lensPos.value.roundToInt().coerceIn(0, count - 1)
                            } else {
                                downIdx
                            }
                            if (targetIdx != selected) {
                                view.prismHaptic(PrismHaptic.SELECTION)
                                onSelected(targetIdx)
                            }
                            scope.launch {
                                lensPos.animateTo(targetIdx.toFloat(), PrismMotion.travelSpring)
                            }
                        } finally {
                            dragging = false
                            swellJob.cancel()
                            scope.launch {
                                launch { dockPress.animateTo(0f, PrismMotion.pressSpring) }
                                launch { pullX.animateTo(0f, PrismMotion.pressSpring) }
                            }
                        }
                    }
                },
        ) {
            val slotW = maxWidth / count.toFloat()
            val slotWPx = with(density) { slotW.toPx() }
            val lensOffsetPx = lensPos.value * slotWPx

            // 滑动胶囊 Lens
            Box(
                Modifier
                    .offset { IntOffset(lensOffsetPx.roundToInt(), 0) }
                    .width(slotW)
                    .fillMaxHeight()
                    .graphicsLayer {
                        val lift = 1f + 0.04f * dockPress.value
                        scaleX = lift
                        scaleY = lift
                    }
                    .clip(CircleShape)
                    .background(lensBg),
            )

            // 4 个 Tab 图标与标签
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                items.forEachIndexed { i, (icon, label) ->
                    val sel = i == selected
                    val fg by animateColorAsState(
                        if (sel) c.primary else c.secondaryText,
                        tween(PrismMotion.LOOK_MORPH_MS),
                        label = "prism-dock-fg-$i",
                    )
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .semantics {
                                this.role = Role.Tab
                                contentDescription = label
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Sign(icon, null, Modifier.size(25.dp), tint = fg)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            label,
                            style = PrismType.dockLabel.copy(
                                fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = fg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/** 分组列表标题（原样大小写、14sp SemiBold、不叠加多余顶距）。 */
@Composable
fun PrismSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    topPadding: Dp = PrismSpacing.sectionHeaderTop,
) {
    val margin = Prism.insets.rowHorizontal
    Text(
        title,
        modifier = modifier.padding(
            start = margin,
            end = margin,
            top = topPadding,
            bottom = PrismSpacing.sectionHeaderBottom,
        ),
        style = PrismType.headline.copy(fontSize = 14.sp, lineHeight = 19.sp),
        color = Prism.colors.secondaryText,
    )
}

@Composable
fun PrismSectionNote(text: String, modifier: Modifier = Modifier) {
    val margin = Prism.insets.rowHorizontal
    Text(
        text,
        modifier = modifier.padding(start = margin, end = margin, top = 6.dp),
        style = PrismType.footnote,
        color = Prism.colors.secondaryText,
    )
}

/** 统一页面间距规范（对齐 FlClash / prism_ui 移动端密度）。 */
object PrismSpacing {
    val pageMargin: Dp = 16.dp
    val sectionGap: Dp = 18.dp
    val sectionHeaderTop: Dp = 6.dp
    val sectionHeaderBottom: Dp = 6.dp
    val cardGap: Dp = 8.dp
    val cardPadding: Dp = 16.dp
}

/** 页内独立分区：分组标题与内容紧贴，分区之间由页面节距统一控制。 */
@Composable
fun PrismSection(
    title: String?,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth()) {
        if (title != null) PrismSectionHeader(title)
        content()
    }
}
