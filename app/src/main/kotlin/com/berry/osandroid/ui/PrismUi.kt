package com.berry.osandroid.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.graphics.Shape
import kotlin.math.abs
import kotlin.math.max

/** 底部悬浮导航栏给可滚动页面预留的高度；传统全屏页面为 0。 */
val LocalPrismDockInset = staticCompositionLocalOf { 0.dp }

@Composable
fun Modifier.prismClickable(
    shape: Shape,
    enabled: Boolean = true,
    role: Role? = null,
    onClick: () -> Unit,
): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val alpha by animateFloatAsState(if (pressed && enabled) 0.64f else 1f, tween(120), label = "prism-press")
    var m = this
    if (role != null) m = m.semantics { this.role = role }
    return m
        .graphicsLayer { this.alpha = if (enabled) alpha else 0.42f }
        .clip(shape)
        .clickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled,
            onClick = onClick,
        )
}

@Composable
fun Modifier.prismGlass(shape: Shape = PrismShapes.group, shadow: Dp = 18.dp): Modifier {
    val c = Prism.colors
    val glass = Prism.liquidGlass
    val bg = if (glass) {
        Brush.verticalGradient(listOf(c.glassTop, c.glassBottom))
    } else {
        SolidColor(c.card)
    }
    return this
        .shadow(shadow, shape, clip = false)
        .clip(shape)
        .background(bg)
        .border(1.dp, if (glass) c.glassBorder else c.border, shape)
}

@Composable
fun PrismCard(
    modifier: Modifier = Modifier,
    shape: Shape = PrismShapes.card,
    color: Color = Prism.colors.card,
    contentColor: Color = Prism.colors.text,
    border: Boolean = true,
    padding: PaddingValues = PaddingValues(0.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Prism.colors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressedOverlay = if (c.dark) Color.White.copy(alpha = 0.07f) else Color.Black.copy(alpha = 0.045f)
    var m = modifier
        .shadow(if (c.dark) 2.dp else 3.dp, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.06f), spotColor = Color.Black.copy(alpha = 0.06f))
        .clip(shape)
        .background(color)
    if (border) m = m.border(1.dp, c.border, shape)
    if (onClick != null) {
        m = m.clickable(interactionSource = interaction, indication = null, onClick = onClick)
    }
    Box(m) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            Column(Modifier.padding(padding), content = content)
        }
        if (pressed && onClick != null) {
            Box(Modifier.matchParentSize().background(pressedOverlay))
        }
    }
}

enum class PrismButtonKind { FILLED, TONAL, SOFT, PLAIN, DESTRUCTIVE }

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
    val bg = when (kind) {
        PrismButtonKind.FILLED -> c.primary
        PrismButtonKind.TONAL -> c.block
        PrismButtonKind.SOFT -> c.primaryContainer
        PrismButtonKind.PLAIN -> Color.Transparent
        PrismButtonKind.DESTRUCTIVE -> c.error.copy(alpha = if (c.dark) 0.22f else 0.12f)
    }
    val fg = when (kind) {
        PrismButtonKind.FILLED -> c.onPrimary
        PrismButtonKind.TONAL -> c.primary
        PrismButtonKind.SOFT -> c.onPrimaryContainer
        PrismButtonKind.PLAIN -> c.primary
        PrismButtonKind.DESTRUCTIVE -> c.error
    }
    val shape = PrismShapes.button
    Row(
        modifier
            .heightIn(min = height)
            .clip(shape)
            .background(bg)
            .prismClickable(shape, enabled, Role.Button, onClick)
            .padding(horizontal = if (kind == PrismButtonKind.PLAIN) 10.dp else 18.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Sign(icon, null, Modifier.size(20.dp), fg)
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text,
            style = PrismType.headline.copy(fontSize = PrismType.callout.fontSize),
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun PrismIconButton(
    icon: Int,
    label: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Prism.colors.primary,
    background: Color = Prism.colors.block,
    size: Dp = 40.dp,
    enabled: Boolean = true,
    plain: Boolean = false,
) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(if (plain) Color.Transparent else background)
            .prismClickable(CircleShape, enabled, Role.Button, onClick),
        contentAlignment = Alignment.Center,
    ) {
        Sign(icon, label, Modifier.size(size * 0.5f), tint)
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
            .clip(PrismShapes.full)
            .background(background)
            .prismClickable(PrismShapes.full, true, Role.Button, onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = PrismType.title3, color = tint)
    }
}

@Composable
fun PrismSwitch(
    on: Boolean,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    val c = Prism.colors
    val track by animateColorAsState(
        if (on) c.primary else c.inset,
        tween(200),
        label = "prism-switch-track",
    )
    val thumb by animateColorAsState(
        if (on) c.onPrimary else Color.White,
        tween(200),
        label = "prism-switch-thumb",
    )
    val offset by animateDpAsState(
        if (on) 22.dp else 2.dp,
        spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "prism-switch-thumb-offset",
    )
    Box(
        Modifier
            .size(52.dp, 44.dp)
            .prismClickable(PrismShapes.full, enabled, Role.Switch) { onChange(!on) },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(52.dp, 32.dp)
                .clip(CircleShape)
                .background(track),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                Modifier
                    .offset(x = offset)
                    .size(28.dp)
                    .shadow(2.dp, CircleShape, clip = false)
                    .clip(CircleShape)
                    .background(thumb),
            )
        }
    }
}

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
    val index = options.indexOfFirst { it.first == value }.coerceAtLeast(0)
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(PrismShapes.chip)
            .background(c.inset.copy(alpha = if (c.dark) 0.7f else 0.8f))
            .padding(3.dp),
    ) {
        val segment = maxWidth / options.size.toFloat()
        val offset by animateDpAsState(segment * index, spring(dampingRatio = 0.82f, stiffness = 520f), label = "prism-seg")
        Box(
            Modifier
                .offset(x = offset)
                .width(segment)
                .fillMaxHeight()
                .shadow(2.dp, PrismShapes.chip, clip = false)
                .clip(PrismShapes.chip)
                .background(if (c.dark) c.block else c.card),
        )
        Row(Modifier.fillMaxSize()) {
            options.forEachIndexed { i, (k, label) ->
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .prismClickable(PrismShapes.chip, enabled, Role.RadioButton) {
                            if (k != value) onChange(k)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        style = PrismType.subheadline.copy(
                            fontWeight = if (i == index) FontWeight.SemiBold else FontWeight.Normal,
                        ),
                        color = when {
                            !enabled -> c.tertiaryText
                            i == index -> c.text
                            else -> c.secondaryText
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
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
    val c = Prism.colors
    FlowRow(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { (k, label) ->
            val selected = k == now
            val shape = PrismShapes.chip
            Box(
                Modifier
                    .heightIn(min = 36.dp)
                    .clip(shape)
                    .background(if (selected) c.primary else c.block)
                    .then(if (selected) Modifier else Modifier.border(1.dp, c.border, shape))
                    .prismClickable(shape, enabled, Role.RadioButton) {
                        if (!selected) onChange(k)
                    }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = PrismType.subheadline.copy(
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    ),
                    color = if (selected) c.onPrimary else c.text,
                    maxLines = 1,
                )
            }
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
    singleLine: Boolean = true,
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
    val shape = PrismShapes.md
    val borderColor = when {
        isError -> c.error
        focused -> c.primary
        else -> c.border
    }
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.block)
            .border(if (focused || isError) 1.5.dp else 1.dp, borderColor, shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        leading?.invoke()
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.weight(1f),
            enabled = enabled,
            singleLine = singleLine,
            textStyle = textStyle.copy(color = if (enabled) c.text else c.tertiaryText),
            cursorBrush = SolidColor(c.primary),
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            visualTransformation = visualTransformation,
            interactionSource = interaction,
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty() && placeholder.isNotEmpty()) {
                        Text(placeholder, style = textStyle, color = c.tertiaryText, maxLines = 1)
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
    singleLine: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    val c = Prism.colors
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val shape = PrismShapes.md
    val borderColor = when {
        isError -> c.error
        focused -> c.primary
        else -> c.border
    }
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.block)
            .border(if (focused || isError) 1.5.dp else 1.dp, borderColor, shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.weight(1f),
            enabled = enabled,
            singleLine = singleLine,
            textStyle = PrismType.body.copy(color = if (enabled) c.text else c.tertiaryText),
            cursorBrush = SolidColor(c.primary),
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            interactionSource = interaction,
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.text.isEmpty() && placeholder.isNotEmpty()) {
                        Text(placeholder, style = PrismType.body, color = c.tertiaryText, maxLines = 1)
                    }
                    inner()
                }
            },
        )
    }
}

@Composable
fun PrismDialog(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Prism.colors
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .padding(horizontal = 28.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier
                    .widthIn(max = 320.dp)
                    .fillMaxWidth()
                    .shadow(28.dp, PrismShapes.alert, clip = false)
                    .clip(PrismShapes.alert)
                    .background(c.card)
                    .border(1.dp, c.border, PrismShapes.alert)
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                content = content,
            )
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
            Sign(icon, null, Modifier.size(32.dp), if (destructive) c.error else c.primary)
            Spacer(Modifier.height(10.dp))
        }
        Text(title, style = PrismType.headline, color = c.text, textAlign = TextAlign.Center)
        if (text.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(text, style = PrismType.footnote, color = c.secondaryText, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (dismissText != null) {
                PrismButton(
                    dismissText,
                    onDismiss,
                    Modifier.weight(1f),
                    kind = PrismButtonKind.TONAL,
                )
            }
            PrismButton(
                confirmText,
                onConfirm,
                Modifier.weight(1f),
                kind = if (destructive) PrismButtonKind.DESTRUCTIVE else PrismButtonKind.FILLED,
            )
        }
    }
}

@Composable
fun PrismProgress(
    progress: Float?,
    modifier: Modifier = Modifier,
    height: Dp = 5.dp,
    color: Color = Prism.colors.primary,
) {
    val c = Prism.colors
    val track = c.inset
    Canvas(modifier.fillMaxWidth().height(height)) {
        val r = size.height / 2f
        drawRoundRect(track, cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r))
        if (progress != null) {
            val p = progress.coerceIn(0f, 1f)
            if (p > 0f) {
                drawRoundRect(
                    color,
                    size = androidx.compose.ui.geometry.Size(max(size.width * p, size.height), size.height),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r),
                )
            }
        }
    }
    if (progress == null) {
        val t = rememberInfiniteTransition(label = "prism-progress")
        val x by t.animateFloat(
            0f, 1f,
            infiniteRepeatable(tween(1100), RepeatMode.Restart),
            label = "prism-progress-x",
        )
        Canvas(modifier.fillMaxWidth().height(height)) {
            val r = size.height / 2f
            drawRoundRect(track, cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r))
            val w = size.width * 0.32f
            val start = (size.width + w) * x - w
            drawRoundRect(
                color,
                topLeft = androidx.compose.ui.geometry.Offset(start.coerceIn(0f, size.width - w), 0f),
                size = androidx.compose.ui.geometry.Size(w, size.height),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r),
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
    val p by animateFloatAsState(whole.coerceIn(0f, 1f), tween(320), label = "prism-ring")
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = this.size.minDimension / 14f
            val inset = stroke / 2f
            drawArc(
                c.inset, 0f, 360f, false,
                topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                size = androidx.compose.ui.geometry.Size(this.size.width - stroke, this.size.height - stroke),
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
            drawArc(
                c.primary, -90f, 360f * p, false,
                topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                size = androidx.compose.ui.geometry.Size(this.size.width - stroke, this.size.height - stroke),
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
        }
        Text(
            label ?: "${(whole * 100).toInt()}%",
            style = if (size > 72.dp) PrismType.title2 else PrismType.footnote.copy(fontWeight = FontWeight.SemiBold),
            color = c.text,
        )
    }
}

@Composable
fun PrismNotice(
    icon: Int,
    text: String,
    bad: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val c = Prism.colors
    val fg = if (bad) c.error else c.primary
    val bg = if (bad) c.errorContainer else c.primaryContainer
    val ink = if (bad) c.onErrorContainer else c.onPrimaryContainer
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

@Composable
fun PrismBadge(
    icon: Int,
    modifier: Modifier = Modifier,
    size: Dp = 30.dp,
    tone: Int? = null,
    selected: Boolean = false,
) {
    val c = Prism.colors
    val idx = tone ?: (abs(icon * 31 + 17) % c.glyphPlates.size)
    val plate = if (selected) c.primary else c.glyphPlates[idx % c.glyphPlates.size]
    val ink = if (selected) c.onPrimary else c.glyphInks[idx % c.glyphInks.size]
    Box(
        modifier
            .size(size)
            .clip(PrismShapes.badge)
            .background(plate),
        contentAlignment = Alignment.Center,
    ) {
        Sign(icon, null, Modifier.size(size * 0.6f), ink)
    }
}

@Composable
fun PrismFab(
    text: String,
    icon: Int,
    expanded: Boolean = true,
    onClick: () -> Unit,
) {
    val c = Prism.colors
    Row(
        Modifier
            .height(48.dp)
            .shadow(14.dp, PrismShapes.full, clip = false)
            .clip(PrismShapes.full)
            .background(c.primary)
            .prismClickable(PrismShapes.full, true, Role.Button, onClick)
            .padding(horizontal = if (expanded) 18.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Sign(icon, text, Modifier.size(22.dp), c.onPrimary)
        AnimatedVisibility(visible = expanded, enter = fadeIn(tween(180)), exit = fadeOut(tween(120))) {
            Row {
                Spacer(Modifier.width(8.dp))
                Text(text, style = PrismType.headline.copy(fontSize = PrismType.callout.fontSize), color = c.onPrimary, maxLines = 1)
            }
        }
    }
}

@Composable
fun PrismNavigationDock(
    items: List<Pair<Int, String>>,
    selected: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Prism.colors
    Box(
        modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .widthIn(max = 440.dp)
                .fillMaxWidth()
                .height(62.dp)
                .prismGlass(PrismShapes.group, shadow = 18.dp)
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEachIndexed { i, (icon, label) ->
                val sel = i == selected
                val shape = PrismShapes.lg
                val bg by animateColorAsState(
                    if (sel) c.primary.copy(alpha = if (c.dark) 0.22f else 0.13f) else Color.Transparent,
                    tween(180),
                    label = "prism-dock-item",
                )
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(shape)
                        .background(bg)
                        .prismClickable(shape, true, Role.Tab) { onSelected(i) }
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Sign(
                        icon,
                        label,
                        Modifier.size(24.dp),
                        tint = if (sel) c.primary else c.secondaryText,
                    )
                    Spacer(Modifier.height(1.dp))
                    Text(
                        label,
                        style = PrismType.caption2.copy(
                            fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                        ),
                        color = if (sel) c.primary else c.secondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** 分组列表标题（prism_ui ListHeader 风格）。 */
@Composable
fun PrismSectionHeader(title: String, modifier: Modifier = Modifier) {
    Text(
        title.uppercase(),
        modifier = modifier.padding(start = PrismSpacing.pageMargin, end = PrismSpacing.pageMargin, top = PrismSpacing.sectionHeaderTop, bottom = PrismSpacing.sectionHeaderBottom),
        style = PrismType.footnote.copy(fontWeight = FontWeight.Medium),
        color = Prism.colors.secondaryText,
    )
}

@Composable
fun PrismSectionNote(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
        style = PrismType.footnote,
        color = Prism.colors.secondaryText,
    )
}

/** 统一页面间距规范（对齐 FlClash mobile: card spacing 8, page margin 16, section gap 16）。 */
object PrismSpacing {
    val pageMargin: Dp = 16.dp
    val sectionGap: Dp = 16.dp
    val sectionHeaderTop: Dp = 20.dp
    val sectionHeaderBottom: Dp = 8.dp
    val cardGap: Dp = 8.dp
    val cardPadding: Dp = 16.dp
}

/** 页内独立分区：分组标题与内容紧贴，分区之间由页面节距控制。 */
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
