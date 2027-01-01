package com.berry.osandroid.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.berry.osandroid.engine.RuntimeState
import com.berry.osandroid.engine.RuntimeStep
import com.berry.osandroid.engine.Stage
import com.berry.osandroid.engine.StepState

/** A page: a bar that folds, the way back, and the content below it (Material 3 Expressive layout). */
@Composable
fun Page(
    title: String,
    back: (() -> Unit)? = null,
    subtitle: String? = null,
    large: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
    fab: @Composable () -> Unit = {},
    bottom: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val colors = TopAppBarDefaults.topAppBarColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
    val head: @Composable () -> Unit = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    val sub: (@Composable () -> Unit)? = subtitle?.takeIf { it.isNotEmpty() }?.let {
        { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
    val nav: @Composable () -> Unit = {
        if (back != null) {
            FilledTonalIconButton(
                onClick = back,
                shapes = IconButtonDefaults.shapes(),
                modifier = Modifier.padding(horizontal = 4.dp),
            ) { GlyphIcon(Glyph.Back) }
        }
    }
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        floatingActionButton = fab,
        bottomBar = bottom,
        topBar = {
            if (large) {
                LargeFlexibleTopAppBar(title = head, subtitle = sub, navigationIcon = nav, actions = actions, scrollBehavior = scroll, colors = colors)
            } else {
                MediumFlexibleTopAppBar(title = head, subtitle = sub, navigationIcon = nav, actions = actions, scrollBehavior = scroll, colors = colors)
            }
        },
        content = content,
    )
}

/** The usual scrolling column of a page, not wider than reads well. */
@Composable
fun PageColumn(p: PaddingValues, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), Alignment.TopCenter) {
        Column(
            Modifier
                .widthIn(max = 720.dp)
                .fillMaxWidth()
                .padding(p)
                .consumeWindowInsets(p)
                .imePadding()
                .padding(horizontal = 16.dp)
                .padding(top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            content()
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** A circular glyph badge: the same everywhere. */
@Composable
fun Art(glyph: Glyph, size: Dp = 44.dp, on: Boolean = false, tint: Color? = null) {
    val s = MaterialTheme.colorScheme
    Box(
        Modifier.size(size).background(if (on) s.primary else s.primaryContainer, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        GlyphIcon(glyph, iconSize = size * 0.5f, tint = tint ?: if (on) s.onPrimary else s.onPrimaryContainer)
    }
}

/** Head of a card: a circle, and right of it what it is and how it stands. */
@Composable
fun Head(
    title: String,
    below: String,
    circle: @Composable () -> Unit,
    end: (@Composable () -> Unit)? = null,
) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        circle()
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (below.isNotEmpty()) {
                Text(
                    below,
                    style = MaterialTheme.typography.bodyMedium,
                    color = androidx.compose.material3.LocalContentColor.current.copy(alpha = 0.8f),
                    maxLines = 8,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        end?.invoke()
    }
}

@Composable
fun Busy(size: Dp = 24.dp, colour: Color = MaterialTheme.colorScheme.primary) {
    CircularProgressIndicator(
        Modifier.size(size),
        color = colour,
        strokeWidth = (size / 9).coerceAtLeast(2.dp),
        trackColor = colour.copy(alpha = 0.2f),
    )
}

@Composable
fun Pill(text: String, container: Color, content: Color) {
    Surface(shape = CircleShape, color = container, contentColor = content) {
        Text(
            text,
            Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
        )
    }
}

@Composable
fun stageText(stage: Stage): String = when (stage) {
    Stage.OFF -> L.z("已停止", "Stopped")
    Stage.VERIFYING -> L.z("校验镜像", "Verifying image")
    Stage.PREPARING -> L.z("准备设备", "Preparing devices")
    Stage.STARTING -> L.z("启动引擎", "Starting engine")
    Stage.RUNNING -> L.z("运行中", "Running")
    Stage.STOPPING -> L.z("正在停止", "Stopping")
    Stage.FAILED -> L.z("未启动", "Not started")
}

/** The steps of a start or stop; at the end of a line what there is to say about it. */
@Composable
fun StepList(steps: List<RuntimeStep>) {
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        steps.forEachIndexed { i, step ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                val c = MaterialTheme.colorScheme.onPrimaryContainer
                Box(Modifier.size(24.dp), Alignment.Center) {
                    when (step.state) {
                        StepState.DONE -> GlyphIcon(Glyph.Check, tint = c, iconSize = 22.dp)
                        StepState.RUNNING -> Busy(20.dp, c)
                        StepState.FAILED -> GlyphIcon(Glyph.Warning, tint = c, iconSize = 22.dp)
                        StepState.PENDING -> Box(
                            Modifier.size(18.dp).background(c.copy(alpha = 0.08f), CircleShape),
                        )
                    }
                }
                Spacer(Modifier.width(14.dp))
                Text(
                    L.z(step.zh, step.en),
                    Modifier.weight(1f),
                    color = c.copy(alpha = if (step.state == StepState.PENDING) 0.5f else 1f),
                    style = if (step.state == StepState.RUNNING) MaterialTheme.typography.bodyLarge.let { it.copy(fontWeight = FontWeight.SemiBold) } else MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                step.ms?.let { ms ->
                    Spacer(Modifier.width(8.dp))
                    Text(String.format(java.util.Locale.US, "%.1f s", ms / 1000f), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

/** The joined, rounded rows of a group (Material's segmented-list look). */
@Composable
fun Group(
    title: String? = null,
    note: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (title != null) {
            Text(
                title,
                Modifier.padding(start = 8.dp),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.titleSmallEmphasized,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp), content = content)
        if (note != null) {
            Text(
                note,
                Modifier.padding(start = 8.dp, end = 8.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

/**
 * One joined row: leading glyph or art, title, optional supporting text,
 * trailing content or a chevron when it leads somewhere.
 */
@Composable
fun KitRow(
    title: String,
    icon: Glyph? = null,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    danger: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    longValue: Boolean = false,
) {
    val s = MaterialTheme.colorScheme
    val contentColor = when {
        !enabled -> s.onSurface.copy(alpha = 0.38f)
        danger -> s.error
        else -> s.onSurface
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(enabled = enabled, onClick = onClick) else Modifier),
        shape = MaterialTheme.shapes.medium,
        color = s.surfaceBright,
        contentColor = contentColor,
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (leading != null) leading()
            else if (icon != null) GlyphIcon(icon, tint = if (danger && enabled) s.error else s.onSurfaceVariant)
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = contentColor)
                if (subtitle != null) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (danger && enabled) s.error.copy(alpha = 0.85f) else if (enabled) s.onSurfaceVariant else contentColor,
                    )
                }
            }
            if (trailing != null) trailing()
            else if (onClick != null) GlyphIcon(Glyph.Chevron, tint = s.onSurfaceVariant)
        }
    }
}

/** A read-only key/value row: a long value stands under its title. */
@Composable
fun InfoRow(icon: Glyph?, title: String, value: String) {
    val s = MaterialTheme.colorScheme
    val long = value.length > 24
    Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.medium, color = s.surfaceBright) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = if (long) Alignment.Top else Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (icon != null) GlyphIcon(icon, tint = s.onSurfaceVariant)
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (long) {
                    Text(value, style = MaterialTheme.typography.bodyMedium, color = s.onSurfaceVariant)
                }
            }
            if (!long) {
                Text(
                    value,
                    style = MaterialTheme.typography.bodyMedium.let { it.copy(fontWeight = FontWeight.SemiBold) },
                    textAlign = TextAlign.End,
                )
            }
        }
    }
}

/** Something is not there, or not possible right now. */
@Composable
fun NothingCard(glyph: Glyph, title: String, below: String, action: (@Composable () -> Unit)? = null) {
    Surface(Modifier.fillMaxWidth(), RoundedCornerShape(36.dp), color = MaterialTheme.colorScheme.surfaceBright) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Head(title, below, { Art(glyph, 64.dp) })
            action?.invoke()
        }
    }
}

@Composable
fun SureDialog(
    title: String,
    text: String,
    yes: String,
    danger: Boolean = false,
    close: () -> Unit,
    done: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = close,
        confirmButton = {
            Button(
                onClick = { close(); done() },
                shapes = ButtonDefaults.shapes(),
                colors = if (danger) ButtonDefaults.buttonColors(MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.onError) else ButtonDefaults.buttonColors(),
            ) { Text(yes) }
        },
        dismissButton = { TextButton(onClick = close, shapes = ButtonDefaults.shapes()) { Text(L.z("取消", "Cancel")) } },
        title = { Text(title) },
        text = { Text(text) },
        icon = if (danger) { { GlyphIcon(Glyph.Warning) } } else null,
    )
}

/** Small helper for an action button at the foot of a dialog or page. */
@Composable
fun OnwardButton(text: String, enabled: Boolean = true, icon: Glyph? = null, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shapes = ButtonDefaults.shapes(),
        modifier = Modifier.heightIn(min = 52.dp),
    ) {
        if (icon != null) { GlyphIcon(icon, iconSize = 20.dp); Spacer(Modifier.width(8.dp)) }
        Text(text, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
fun TonalButton(text: String, enabled: Boolean = true, icon: Glyph? = null, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        shapes = ButtonDefaults.shapes(),
        modifier = Modifier.heightIn(min = 52.dp),
    ) {
        if (icon != null) { GlyphIcon(icon, iconSize = 20.dp); Spacer(Modifier.width(8.dp)) }
        Text(text, style = MaterialTheme.typography.titleMedium)
    }
}

/** A thin progress line used on cards while a container is starting. */
@Composable
fun StageBar(state: RuntimeState) {
    if (state.fraction > 0f || state.busy) {
        androidx.compose.material3.LinearProgressIndicator(
            progress = { state.fraction.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
fun Modifier.turned(): Modifier {
    val ltr = LocalLayoutDirection.current == LayoutDirection.Ltr
    return this.rotate(if (ltr) -90f else 90f)
}
