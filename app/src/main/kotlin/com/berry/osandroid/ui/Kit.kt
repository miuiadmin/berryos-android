package com.berry.osandroid.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.berry.osandroid.R
import com.berry.osandroid.engine.RuntimeState
import com.berry.osandroid.engine.RuntimeStep
import com.berry.osandroid.engine.Stage
import com.berry.osandroid.engine.StepState
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

/** Human-readable byte size (KiB / MiB / GiB). */
fun formatBytes(bytes: Long): String {
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format(Locale.US, "%.2f GiB", gb)
        mb >= 1.0 -> String.format(Locale.US, "%.1f MiB", mb)
        else -> String.format(Locale.US, "%.1f KiB", kb)
    }
}

/** The app's manifest versionName, or a fallback when the package manager cannot answer. */
fun appVersionName(ctx: android.content.Context): String = runCatching {
    val pm = ctx.packageManager
    if (android.os.Build.VERSION.SDK_INT >= 33) {
        pm.getPackageInfo(ctx.packageName, android.content.pm.PackageManager.PackageInfoFlags.of(0)).versionName
    } else {
        @Suppress("DEPRECATION")
        pm.getPackageInfo(ctx.packageName, 0).versionName
    }
}.getOrNull() ?: "0.1.0"

/** Opens this app's notification settings; on Android 12 and older POST_NOTIFICATIONS is not a runtime permission. */
fun openNotificationSettings(ctx: android.content.Context, launcher: androidx.activity.result.ActivityResultLauncher<android.content.Intent>) {
    try {
        launcher.launch(
            android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName),
        )
    } catch (_: Exception) {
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

/** A page: a bar that folds, the way back, and the content below it — same skeleton as Droidmony. */
@Composable
fun Page(
    title: String,
    back: (() -> Unit)?,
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
        if (back != null) FilledTonalIconButton(back, shapes = IconButtonDefaults.shapes(), modifier = Modifier.padding(horizontal = 4.dp)) {
            Sign(R.drawable.ic_arrow_back, L.z("返回", "Back"))
        }
    }
    Scaffold(
        Modifier.nestedScroll(scroll.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        floatingActionButton = fab,
        bottomBar = bottom,
        topBar = {
            if (large) {
                LargeFlexibleTopAppBar(head, subtitle = sub, navigationIcon = nav, actions = actions, scrollBehavior = scroll, colors = colors)
            } else {
                MediumFlexibleTopAppBar(head, subtitle = sub, navigationIcon = nav, actions = actions, scrollBehavior = scroll, colors = colors)
            }
        },
        content = content,
    )
}

/** The usual scrolling column of a page, not wider than reads well (Droidmony's Column(p)). */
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
            Arrangement.spacedBy(20.dp),
        ) {
            content()
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** The head of a card: a circle, and right of it what it is and how it stands. */
@Composable
fun Head(title: String, below: String, circle: @Composable () -> Unit, end: (@Composable () -> Unit)? = null) {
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
fun Art(icon: Int, size: Dp = 44.dp, on: Boolean = false) {
    val s = MaterialTheme.colorScheme
    Box(Modifier.size(size).background(if (on) s.primary else s.primaryContainer, CircleShape), Alignment.Center) {
        Sign(icon, null, Modifier.size(size * 0.5f), if (on) s.onPrimary else s.onPrimaryContainer)
    }
}

/** The device's face: a circle, in the strong colour while it runs. */
@Composable
fun Face(kind: String, awake: Boolean, size: Dp = 64.dp, modifier: Modifier = Modifier) {
    val s = MaterialTheme.colorScheme
    val back by animateColorAsState(if (awake) s.primary else s.primaryContainer, MaterialTheme.motionScheme.slowEffectsSpec(), label = "colour")
    val fore by animateColorAsState(if (awake) s.onPrimary else s.onPrimaryContainer, MaterialTheme.motionScheme.slowEffectsSpec(), label = "colour")
    val icon = when (kind) {
        "pc", "laptop", "x86_64" -> R.drawable.ic_laptop_mac
        "tablet" -> R.drawable.ic_tablet
        else -> R.drawable.ic_phone_android
    }
    Box(modifier.size(size).background(back, CircleShape), Alignment.Center) {
        Sign(icon, null, Modifier.size(size * 0.46f), fore)
    }
}

@Composable
fun Busy(size: Dp = 24.dp, colour: Color = MaterialTheme.colorScheme.primary) {
    CircularProgressIndicator(Modifier.size(size), colour, strokeWidth = (size / 9).coerceAtLeast(2.dp), trackColor = colour.copy(alpha = 0.2f))
}

/** How far something is, around its percentage. */
@Composable
fun Ring(whole: Float, size: Dp) {
    val p by animateFloatAsState(whole, WavyProgressIndicatorDefaults.ProgressAnimationSpec, label = "ring")
    val d = androidx.compose.ui.platform.LocalDensity.current
    val line = remember(d, size) { with(d) { Stroke((size / 15).toPx(), cap = StrokeCap.Round) } }
    Box(Modifier.size(size), Alignment.Center) {
        CircularWavyProgressIndicator(
            { p }, Modifier.fillMaxSize(),
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
            line, line,
            wavelength = size / 4,
        )
        Text(
            "${(whole * 100).toInt()}%",
            style = if (size > 80.dp) MaterialTheme.typography.headlineSmallEmphasized else MaterialTheme.typography.labelLargeEmphasized,
        )
    }
}

/** The steps of something longer: done, now, later; at the end of a line what there is to say about it. */
@Composable
fun StepList(steps: List<String>, now: Int, failed: Int = -1, end: (Int) -> String? = { null }) {
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        steps.forEachIndexed { i, x ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                val c = androidx.compose.material3.LocalContentColor.current
                Box(Modifier.size(24.dp), Alignment.Center) {
                    when {
                        i == failed -> Sign(R.drawable.ic_warning, null, Modifier.size(24.dp))
                        i < now -> Sign(R.drawable.ic_check_circle, null, Modifier.size(24.dp))
                        i == now -> Busy(20.dp, c)
                        else -> Box(Modifier.size(20.dp).border(2.dp, c.copy(alpha = 0.25f), CircleShape))
                    }
                }
                Spacer(Modifier.width(16.dp))
                Text(
                    x,
                    Modifier.weight(1f),
                    color = if (i > now) c.copy(alpha = 0.5f) else c,
                    style = if (i == now && i != failed) MaterialTheme.typography.bodyLargeEmphasized else MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                end(i)?.let { Spacer(Modifier.width(8.dp)); Text(it, style = MaterialTheme.typography.labelLarge) }
            }
        }
    }
}

@Composable
fun StepList(steps: List<RuntimeStep>, state: RuntimeState) {
    // activeStep already picks the running/failed step, and falls back to the completed
    // count when nothing is in flight (e.g. once running, or while stopping).
    val failedIdx = state.steps.indexOfFirst { it.state == StepState.FAILED }
    val displayNow = if (failedIdx >= 0) failedIdx else state.activeStep
    StepList(
        steps = steps.map { L.z(it.zh, it.en) },
        now = displayNow,
        failed = if (state.stage == Stage.FAILED && failedIdx >= 0) failedIdx else -1,
        end = { i -> state.steps.getOrNull(i)?.ms?.let { String.format(Locale.US, "%.1f s", it / 1000f) } },
    )
}

fun stagePart(stage: Stage, s: RuntimeState?): Float = when (stage) {
    Stage.OFF -> 0f
    Stage.RUNNING -> 1f
    Stage.FAILED -> 1f
    Stage.STOPPING -> 0.5f
    else -> s?.fraction ?: 0f
}

@Composable
fun StageBar(g: Stage, s: RuntimeState? = null) {
    if (g == Stage.STOPPING) {
        LinearWavyProgressIndicator(Modifier.fillMaxWidth())
    } else {
        val p by animateFloatAsState(stagePart(g, s), WavyProgressIndicatorDefaults.ProgressAnimationSpec, label = "start")
        LinearWavyProgressIndicator({ p }, Modifier.fillMaxWidth())
    }
}

@Composable
fun Mark(on: Boolean) {
    if (on) Sign(R.drawable.ic_check_circle, null, tint = MaterialTheme.colorScheme.primary)
    else Sign(R.drawable.ic_expand_more, null, Modifier.turned(), MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun Nothing(icon: Int, title: String, below: String, action: (@Composable () -> Unit)? = null) {
    Surface(Modifier.fillMaxWidth(), RoundedCornerShape(36.dp), MaterialTheme.colorScheme.surfaceBright) {
        Column(Modifier.padding(24.dp), Arrangement.spacedBy(20.dp)) {
            Head(title, below, { Art(icon, 64.dp) })
            action?.invoke()
        }
    }
}

@Composable
fun Notice(icon: Int, text: String, bad: Boolean = false) {
    Surface(
        Modifier.fillMaxWidth(),
        MaterialTheme.shapes.large,
        if (bad) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Row(Modifier.padding(16.dp, 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Sign(icon)
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** A group of rows joined as Material's segmented list, under a heading. */
class Rows {
    internal val l = ArrayList<@Composable (ListItemShapes) -> Unit>()
    fun row(r: @Composable (ListItemShapes) -> Unit) { l += r }
}

@Composable
inline fun Group(title: String? = null, note: String? = null, rows: @Composable Rows.() -> Unit) {
    val r = Rows()
    r.rows()
    Joined(title, note, r)
}

@Composable
fun Joined(title: String?, note: String?, r: Rows) {
    if (r.l.isEmpty()) return
    Column {
        if (title != null) {
            Text(
                title,
                Modifier.padding(start = 8.dp, bottom = 8.dp).semantics { heading() },
                MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.titleSmallEmphasized,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
            r.l.forEachIndexed { i, x -> x(ListItemDefaults.segmentedShapes(i, r.l.size)) }
        }
        if (note != null) {
            Text(
                note,
                Modifier.padding(start = 8.dp, end = 8.dp, top = 8.dp),
                MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun rowColors() = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceBright)

fun Rows.tap(
    icon: Int?,
    title: String,
    below: String? = null,
    enabled: Boolean = true,
    danger: Boolean = false,
    end: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) = row { s ->
    val tint = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    SegmentedListItem(
        onClick = onClick,
        shapes = s,
        enabled = enabled,
        colors = rowColors(),
        leadingContent = icon?.let { { Sign(it, tint = if (enabled) tint else androidx.compose.material3.LocalContentColor.current) } },
        supportingContent = below?.let { { Text(it) } },
        trailingContent = end,
    ) { Text(title, color = if (danger && enabled) tint else Color.Unspecified) }
}

fun Rows.page(icon: Int, title: String, below: String, onClick: () -> Unit) = row { s ->
    SegmentedListItem(
        onClick = onClick,
        shapes = s,
        colors = rowColors(),
        verticalAlignment = Alignment.CenterVertically,
        contentPadding = PaddingValues(16.dp, 12.dp),
        leadingContent = { Art(icon) },
        supportingContent = { Text(below, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingContent = { Sign(R.drawable.ic_expand_more, null, Modifier.turned(), MaterialTheme.colorScheme.onSurfaceVariant) },
    ) { Text(title, style = MaterialTheme.typography.titleMediumEmphasized) }
}

fun Rows.pick(icon: Int, title: String, below: String, on: Boolean, enabled: Boolean = true, onClick: () -> Unit) = row { s ->
    SegmentedListItem(
        selected = on,
        onClick = onClick,
        shapes = s,
        enabled = enabled,
        colors = ListItemDefaults.segmentedColors(
            containerColor = MaterialTheme.colorScheme.surfaceBright,
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            selectedSupportingContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        verticalAlignment = Alignment.CenterVertically,
        contentPadding = PaddingValues(16.dp, 14.dp),
        leadingContent = { Art(icon, on = on) },
        supportingContent = { Text(below) },
        trailingContent = { RadioButton(on, null, enabled = enabled) },
    ) { Text(title, style = MaterialTheme.typography.titleMediumEmphasized) }
}

fun Rows.line(icon: Int?, title: String, below: String?) = row { s ->
    SegmentedListItem(
        shapes = s,
        colors = rowColors(),
        leadingContent = icon?.let { { Sign(it) } },
        supportingContent = below?.let { { Text(it) } },
    ) { Text(title) }
}

fun Rows.info(icon: Int?, title: String, value: String) = row { s ->
    val long = value.sumOf { (if (it.code > 0x2e80) 2 else 1).toInt() } > 24
    SegmentedListItem(
        shapes = s,
        colors = rowColors(),
        leadingContent = icon?.let { { Sign(it) } },
        supportingContent = if (long) { { Text(value) } } else null,
        trailingContent = if (long) null else { { Text(value, style = MaterialTheme.typography.bodyMediumEmphasized, textAlign = TextAlign.End) } },
    ) { Text(title) }
}

fun Rows.switch(icon: Int?, title: String, below: String? = null, on: Boolean, enabled: Boolean = true, set: (Boolean) -> Unit) = row { s ->
    SegmentedListItem(
        on,
        set,
        s.copy(selectedShape = s.shape),
        enabled = enabled,
        colors = ListItemDefaults.segmentedColors(
            containerColor = MaterialTheme.colorScheme.surfaceBright,
            selectedContainerColor = MaterialTheme.colorScheme.surfaceBright,
            selectedContentColor = MaterialTheme.colorScheme.onSurface,
            selectedSupportingContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            selectedLeadingContentColor = MaterialTheme.colorScheme.primary,
        ),
        leadingContent = icon?.let { { Sign(it) } },
        supportingContent = below?.let { { Text(below) } },
        trailingContent = {
            Switch(
                on, null, enabled = enabled,
                thumbContent = if (on) { { Sign(R.drawable.ic_check_circle, modifier = Modifier.size(SwitchDefaults.IconSize)) } } else null,
            )
        },
    ) { Text(title) }
}

fun <T> Rows.choice(icon: Int?, title: String, options: List<Pair<T, String>>, now: T, enabled: Boolean = true, set: (T) -> Unit) = row { s ->
    SegmentedListItem(
        shapes = s,
        colors = rowColors(),
        leadingContent = icon?.let { { Sign(it) } },
        verticalAlignment = Alignment.Top,
        supportingContent = { Choice(options, now, enabled, Modifier.padding(top = 8.dp), set) },
    ) { Text(title) }
}

/** Few short options joined in one line, as Material's connected group; longer ones in as many lines as it takes. */
@Composable
fun <T> Choice(options: List<Pair<T, String>>, now: T, enabled: Boolean = true, modifier: Modifier = Modifier, set: (T) -> Unit) {
    val joined = options.sumOf { it.second.sumOf { c -> (if (c.code > 0x2e80) 2 else 1).toInt() } + 3 } <= 34
    @Composable fun one(k: T, n: String, m: Modifier, s: ToggleButtonShapes) = ToggleButton(
        checked = k == now,
        onCheckedChange = { if (k != now) set(k) },
        modifier = m.semantics { role = Role.RadioButton },
        enabled = enabled,
        shapes = s,
        contentPadding = if (joined) PaddingValues(4.dp, 10.dp) else PaddingValues(16.dp, 10.dp),
    ) { Text(n, maxLines = 1) }
    if (joined) {
        Row(modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
            options.forEachIndexed { i, (k, n) ->
                one(
                    k, n,
                    Modifier.weight(1f + n.sumOf { c -> (if (c.code > 0x2e80) 2 else 1).toInt() } * 0.25f),
                    when (i) {
                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        options.size - 1 -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    },
                )
            }
        }
    } else {
        androidx.compose.foundation.layout.FlowRow(modifier.selectableGroup(), Arrangement.spacedBy(6.dp)) {
            for ((k, n) in options) one(k, n, Modifier, ToggleButtonDefaults.shapesFor(ToggleButtonDefaults.size))
        }
    }
}

/** A value that is typed: the dialog asks for it. `check` says what is wrong, or null. */
@Composable
fun Ask(
    title: String,
    value: String,
    hint: String = "",
    check: (String) -> String? = { null },
    close: () -> Unit,
    done: (String) -> Unit,
) {
    var v by remember { mutableStateOf(TextFieldValue(value, TextRange(0, value.length))) }
    val wrong = check(v.text)
    val f = remember { FocusRequester() }
    // The dialog window attaches a frame or so after its content composes; never crash if the
    // focus request lands before the field is attached.
    LaunchedEffect(Unit) {
        try {
            f.requestFocus()
        } catch (_: IllegalStateException) {
        }
    }
    AlertDialog(
        onDismissRequest = close,
        confirmButton = {
            Button(
                onClick = { done(v.text.trim()) },
                shapes = ButtonDefaults.shapes(),
                enabled = wrong == null,
            ) { Text("OK") }
        },
        dismissButton = {
            TextButton(close, shapes = ButtonDefaults.shapes()) { Text(L.z("取消", "Cancel")) }
        },
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = v,
                onValueChange = { v = it },
                modifier = Modifier.fillMaxWidth().focusRequester(f),
                singleLine = true,
                placeholder = { Text(hint) },
                isError = wrong != null,
                supportingText = wrong?.let { msg -> { Text(msg) } },
                shape = MaterialTheme.shapes.large,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions { if (wrong == null) done(v.text.trim()) },
            )
        },
    )
}

@Composable
fun Sure(title: String, text: String, yes: String, danger: Boolean = false, close: () -> Unit, done: () -> Unit) {
    AlertDialog(
        onDismissRequest = close,
        confirmButton = {
            Button(
                onClick = { close(); done() },
                shapes = ButtonDefaults.shapes(),
                colors = if (danger) ButtonDefaults.buttonColors(MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.onError) else ButtonDefaults.buttonColors(),
            ) { Text(yes) }
        },
        dismissButton = { TextButton(close, shapes = ButtonDefaults.shapes()) { Text(L.z("取消", "Cancel")) } },
        title = { Text(title) },
        text = { Text(text) },
        icon = if (danger) { { Sign(R.drawable.ic_warning) } } else null,
    )
}

/** The button at the foot that leads on. */
@Composable
fun RowScope.Onward(text: String, h: Dp, icon: Int? = null, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick, shapes = ButtonDefaults.shapesFor(h), modifier = Modifier.weight(1f).heightIn(h), enabled = enabled) {
        if (icon != null) { Sign(icon); Spacer(Modifier.width(10.dp)) }
        Text(text, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun Question(icon: Int, title: String, below: String, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 20.dp).padding(top = 16.dp, bottom = 24.dp),
            Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Art(icon, 64.dp)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                    Text(title, style = MaterialTheme.typography.headlineSmallEmphasized)
                    if (below.isNotEmpty()) Text(below, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(4.dp))
            content()
        }
    }
}

/** Pages with one question each: how far it is, the question, and at the foot the ways on. */
@Composable
fun Steps(
    step: Int,
    count: Int,
    close: (() -> Unit)?,
    back: (() -> Unit)?,
    skip: (() -> Unit)? = null,
    next: @Composable RowScope.(Dp) -> Unit,
    content: @Composable (Int) -> Unit,
) {
    val m = MaterialTheme.motionScheme
    val slide = m.defaultSpatialSpec<androidx.compose.ui.unit.IntOffset>()
    val fade = m.defaultEffectsSpec<Float>()
    val part by animateFloatAsState((step + 1f) / count, WavyProgressIndicatorDefaults.ProgressAnimationSpec, label = "step")
    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (step >= 0) {
            Row(
                Modifier.fillMaxWidth().padding(12.dp, 8.dp).heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (close != null) {
                    FilledTonalIconButton(close, shapes = IconButtonDefaults.shapes()) { Sign(R.drawable.ic_close, L.z("关闭", "Close")) }
                } else Spacer(Modifier.width(4.dp))
                LinearWavyProgressIndicator({ part }, Modifier.weight(1f))
                Text(
                    "${step + 1} / $count",
                    Modifier.padding(end = if (skip == null) 8.dp else 0.dp),
                    style = MaterialTheme.typography.labelLargeEmphasized,
                )
                if (skip != null) TextButton(skip, shapes = ButtonDefaults.shapes()) { Text(L.z("稍后", "Later")) }
            }
        }
        AnimatedContent(
            step,
            Modifier.weight(1f).fillMaxWidth(),
            transitionSpec = {
                val d = if (targetState >= initialState) 1 else -1
                (slideInHorizontally(slide) { d * it / 3 } + fadeIn(fade)).togetherWith(slideOutHorizontally(slide) { -d * it / 3 } + fadeOut(fade))
            },
            label = "step",
        ) { content(it) }
        val h = ButtonDefaults.MediumContainerHeight
        Row(
            Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(20.dp, 12.dp),
            Arrangement.spacedBy(8.dp),
        ) {
            if (back != null) {
                FilledTonalButton(back, shapes = ButtonDefaults.shapesFor(h), modifier = Modifier.heightIn(h), contentPadding = ButtonDefaults.contentPaddingFor(h)) {
                    Text(L.z("上一步", "Back"), style = MaterialTheme.typography.titleMedium)
                }
            }
            next(h)
        }
    }
}

@Composable
fun Modifier.turned(): Modifier {
    val ltr = LocalLayoutDirection.current == LayoutDirection.Ltr
    return this.rotate(if (ltr) -90f else 90f)
}

@Composable
fun TonalButton(text: String, enabled: Boolean = true, icon: Int? = null, onClick: () -> Unit) {
    val h = ButtonDefaults.MediumContainerHeight
    FilledTonalButton(
        onClick,
        enabled = enabled,
        shapes = ButtonDefaults.shapesFor(h),
        modifier = Modifier.heightIn(h),
        contentPadding = ButtonDefaults.contentPaddingFor(h),
    ) {
        if (icon != null) {
            Sign(icon, modifier = Modifier.size(ButtonDefaults.iconSizeFor(h)))
            Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(h)))
        }
        Text(text, style = MaterialTheme.typography.titleMediumEmphasized)
    }
}

@Composable
fun OnwardButton(text: String, enabled: Boolean = true, icon: Int? = null, onClick: () -> Unit) {
    val h = ButtonDefaults.MediumContainerHeight
    Button(
        onClick,
        enabled = enabled,
        shapes = ButtonDefaults.shapesFor(h),
        modifier = Modifier.heightIn(h),
        contentPadding = ButtonDefaults.contentPaddingFor(h),
    ) {
        if (icon != null) {
            Sign(icon, modifier = Modifier.size(ButtonDefaults.iconSizeFor(h)))
            Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(h)))
        }
        Text(text, style = MaterialTheme.typography.titleMediumEmphasized)
    }
}