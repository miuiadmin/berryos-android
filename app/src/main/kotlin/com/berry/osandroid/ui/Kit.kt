package com.berry.osandroid.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.Stable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.berry.osandroid.R
import com.berry.osandroid.engine.RuntimeState
import com.berry.osandroid.engine.RuntimeStep
import com.berry.osandroid.engine.Stage
import com.berry.osandroid.engine.StepState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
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
}.getOrNull() ?: "0.3.4"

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

/**
 * iOS 大标题折叠状态：内容上滑时先收起大标题区，顶栏内联标题淡入；
 * 回滑到顶部时重新展开。通过 nestedScroll 与任意内部滚动容器联动。
 */
@androidx.compose.runtime.Stable
class PrismCollapseState {
    var offset by androidx.compose.runtime.mutableFloatStateOf(0f)
    var maxOffset: Float = 0f

    val progress: Float
        get() = if (maxOffset > 0.5f) (offset / maxOffset).coerceIn(0f, 1f) else 0f

    val nestedScrollConnection: androidx.compose.ui.input.nestedscroll.NestedScrollConnection =
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPreScroll(
                available: androidx.compose.ui.geometry.Offset,
                source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
            ): androidx.compose.ui.geometry.Offset {
                if (available.y < 0f && offset < maxOffset) {
                    val delta = (-available.y).coerceAtMost(maxOffset - offset)
                    offset += delta
                    return androidx.compose.ui.geometry.Offset(0f, -delta)
                }
                return androidx.compose.ui.geometry.Offset.Zero
            }

            override fun onPostScroll(
                consumed: androidx.compose.ui.geometry.Offset,
                available: androidx.compose.ui.geometry.Offset,
                source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
            ): androidx.compose.ui.geometry.Offset {
                if (available.y > 0f && offset > 0f) {
                    val delta = available.y.coerceAtMost(offset)
                    offset -= delta
                    return androidx.compose.ui.geometry.Offset(0f, delta)
                }
                return androidx.compose.ui.geometry.Offset.Zero
            }
        }
}

/**
 * iOS 风格下拉回弹：只能在顶部向下拉，阻尼递增、越拉越紧；
 * 向上越界不产生位移；松手使用弹簧动画自动回到 0。
 */
@Stable
class PrismBounceState {
    var pull by mutableFloatStateOf(0f)
        private set
    private var job: Job? = null
    private val flight = Animatable(0f)

    fun addPull(dy: Float, maxPx: Float) {
        if (dy <= 0f || maxPx <= 0f) return
        job?.cancel()
        val factor = (1f - (pull / maxPx).coerceIn(0f, 0.96f))
        pull = (pull + dy * factor).coerceAtMost(maxPx)
    }

    /** 向上拖动时先把下拉位移收回；返回值是消费掉的负位移。 */
    fun consumeUp(dy: Float): Float {
        if (dy >= 0f || pull <= 0f) return 0f
        job?.cancel()
        val reduce = (-dy).coerceAtMost(pull)
        pull -= reduce
        return -reduce
    }

    fun springBack(scope: CoroutineScope) {
        if (pull <= 0f) return
        job?.cancel()
        job = scope.launch {
            flight.snapTo(pull)
            flight.animateTo(
                0f,
                spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
            ) {
                pull = value.coerceAtLeast(0f)
            }
            pull = 0f
        }
    }

    fun reset() {
        job?.cancel()
        pull = 0f
    }
}

private fun PrismBounceState.bounceConnection(
    maxPx: Float,
    scope: CoroutineScope,
    allowPositive: Boolean = true,
): NestedScrollConnection = object : NestedScrollConnection {
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (available.y < 0f && pull > 0f) {
            val c = consumeUp(available.y)
            return Offset(0f, c)
        }
        return Offset.Zero
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (available.y > 0f && allowPositive) {
            addPull(available.y, maxPx)
            return Offset(0f, available.y)
        }
        // available.y < 0: 底部越界不消费、不位移，交给 overscrollEffect=null 直接忽略
        return Offset.Zero
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (pull > 0f) {
            springBack(scope)
            return available
        }
        return Velocity.Zero
    }
}

/** 给任意滚动内容套上下拉阻尼回弹（内部滚动容器需设置 overscrollEffect = null）。 */
@Composable
fun PrismBounceContainer(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val bounce = remember { PrismBounceState() }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val maxPull = with(density) { 96.dp.toPx() }
    val connection = remember(bounce, maxPull, scope) {
        bounce.bounceConnection(maxPull, scope)
    }
    Box(
        modifier
            .fillMaxSize()
            .nestedScroll(connection)
            .graphicsLayer { translationY = bounce.pull.coerceAtLeast(0f) },
        content = content,
    )
}

/** prism_ui 风格页面：iOS 大标题可折叠进顶栏、分组背景与悬浮 FAB。 */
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
    val c = Prism.colors
    val dockInset = LocalPrismDockInset.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val collapse = remember { PrismCollapseState() }
    val bounce = remember { PrismBounceState() }
    val scope = rememberCoroutineScope()
    val maxPullPx = with(density) { 96.dp.toPx() }
    val scrollConnection = remember(large, bounce, collapse, maxPullPx, scope) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                var remaining = available
                var consumed = Offset.Zero
                if (remaining.y < 0f && bounce.pull > 0f) {
                    val c = bounce.consumeUp(remaining.y)
                    consumed += Offset(0f, c)
                    remaining -= Offset(0f, c)
                }
                if (large && remaining.y < 0f) {
                    val c = collapse.nestedScrollConnection.onPreScroll(remaining, source)
                    consumed += c
                }
                return consumed
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                var remaining = available.y
                var out = 0f
                if (large && remaining > 0f) {
                    val c = collapse.nestedScrollConnection.onPostScroll(
                        consumed,
                        Offset(available.x, remaining),
                        source,
                    )
                    out += c.y
                    remaining -= c.y
                }
                if (remaining > 0f) {
                    bounce.addPull(remaining, maxPullPx)
                    out += remaining
                }
                // 向上越界（remaining < 0）不消费、不位移、不发光
                return Offset(0f, out)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (bounce.pull > 0f) {
                    bounce.springBack(scope)
                    return available
                }
                return Velocity.Zero
            }
        }
    }
    val titlePx = with(density) { 41.dp.toPx() }
    val subPx = if (subtitle.isNullOrEmpty()) 0f else with(density) { 2.dp.toPx() + 18.dp.toPx() }
    val bottomPx = with(density) { 8.dp.toPx() }
    val maxPx = if (large) titlePx + subPx + bottomPx else 0f
    LaunchedEffect(maxPx, title) {
        collapse.maxOffset = maxPx
        if (collapse.offset > maxPx) collapse.offset = maxPx
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(c.page)
            .nestedScroll(scrollConnection),
    ) {
        Column(Modifier.fillMaxSize()) {
            PrismTopBar(
                title = title,
                back = back,
                subtitle = subtitle,
                large = large,
                actions = actions,
                collapse = collapse,
                maxPx = maxPx,
            )
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .imePadding()
                    .graphicsLayer { translationY = bounce.pull.coerceAtLeast(0f) },
            ) {
                content(PaddingValues(top = 0.dp, bottom = dockInset))
            }
            bottom()
        }
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 16.dp + dockInset),
        ) {
            fab()
        }
    }
}

@Composable
private fun PrismTopBar(
    title: String,
    back: (() -> Unit)?,
    subtitle: String?,
    large: Boolean,
    actions: @Composable RowScope.() -> Unit,
    collapse: PrismCollapseState,
    maxPx: Float,
) {
    val c = Prism.colors
    val density = LocalDensity.current
    val offset = collapse.offset
    val progress = if (maxPx > 0.5f) (offset / maxPx).coerceIn(0f, 1f) else 0f
    val largeHeight = if (large) {
        with(density) { (maxPx - offset).coerceAtLeast(0f).toDp() }
    } else 0.dp
    val compactAlpha = if (large) ((progress - 0.45f) / 0.4f).coerceIn(0f, 1f) else 1f
    val scrolledLine = if (large) ((progress - 0.85f) / 0.15f).coerceIn(0f, 1f) else 0f
    Column(
        Modifier
            .fillMaxWidth()
            .background(c.page)
            .statusBarsPadding(),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .padding(horizontal = 8.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (back != null) {
                    PrismIconButton(R.drawable.ic_arrow_back, L.z("返回", "Back"), back, plain = true, tint = c.primary)
                } else {
                    Spacer(Modifier.width(8.dp))
                }
                if (!large) {
                    Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                        Text(
                            title,
                            style = PrismType.headline,
                            color = c.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.semantics { heading() },
                        )
                        if (!subtitle.isNullOrEmpty()) {
                            Text(
                                subtitle,
                                style = PrismType.caption1,
                                color = c.secondaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                }
                actions()
            }
            if (large && compactAlpha > 0f) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .padding(horizontal = 56.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        title,
                        style = PrismType.headline,
                        color = c.text.copy(alpha = compactAlpha),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() },
                    )
                }
            }
        }
        if (scrolledLine > 0f) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(0.5.dp)
                    .background(c.separator.copy(alpha = c.separator.alpha * scrolledLine)),
            )
        }
        if (large && largeHeight > 0.dp) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(largeHeight)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(0.dp)),
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .androidxOffset(offset, density = density)
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 8.dp),
                ) {
                    Text(
                        title,
                        style = PrismType.largeTitle,
                        color = c.text.copy(alpha = (1f - progress * 1.35f).coerceIn(0f, 1f)),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() },
                    )
                    if (!subtitle.isNullOrEmpty()) {
                        Text(
                            subtitle,
                            style = PrismType.footnote,
                            color = c.secondaryText.copy(alpha = (1f - progress * 1.5f).coerceIn(0f, 1f)),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun Modifier.androidxOffset(offsetPx: Float, density: androidx.compose.ui.unit.Density): Modifier =
    this.then(
        Modifier.graphicsLayer {
            translationY = -offsetPx
        },
    )

/** 页面滚动列：prism_ui 列表边距（16dp）与分组间距。 */
@Composable
fun PageColumn(p: PaddingValues, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState(), overscrollEffect = null), Alignment.TopCenter) {
        Column(
            Modifier
                .widthIn(max = 720.dp)
                .fillMaxWidth()
                .padding(p)
                .consumeWindowInsets(p)
                .imePadding()
                .padding(horizontal = PrismSpacing.pageMargin)
                .padding(top = 4.dp, bottom = 24.dp),
            Arrangement.spacedBy(PrismSpacing.sectionGap),
        ) {
            content()
        }
    }
}

/** 卡片/列表行标题。 */
@Composable
fun Head(title: String, below: String, circle: @Composable () -> Unit, end: (@Composable () -> Unit)? = null) {
    val c = Prism.colors
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        circle()
        Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
            Text(title, style = PrismType.title3.copy(fontWeight = FontWeight.SemiBold), color = c.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (below.isNotEmpty()) {
                Text(below, style = PrismType.footnote, color = c.secondaryText, maxLines = 8, overflow = TextOverflow.Ellipsis)
            }
        }
        end?.invoke()
    }
}

/** prism_ui 风格的圆角方形 glyph 徽章（FlClash 设置/列表图标）。 */
@Composable
fun Art(icon: Int, size: Dp = 40.dp, on: Boolean = false) {
    PrismBadge(icon, size = size, selected = on, tone = if (on) null else (kotlin.math.abs(icon * 7 + 3) % 4))
}

/** 设备形态徽章：运行中为强调色，停止为 inset 底。 */
@Composable
fun Face(kind: String, awake: Boolean, size: Dp = 56.dp, modifier: Modifier = Modifier) {
    val c = Prism.colors
    val back by animateColorAsState(if (awake) c.primary else c.block, tween(200), label = "face-bg")
    val fore by animateColorAsState(if (awake) c.onPrimary else c.primary, tween(200), label = "face-fg")
    val icon = when (kind) {
        "pc", "laptop", "x86_64" -> R.drawable.ic_laptop_mac
        "tablet" -> R.drawable.ic_tablet
        else -> R.drawable.ic_phone_android
    }
    Box(
        modifier
            .size(size)
            .clip(PrismSquircle(size * 0.28f))
            .background(back),
        Alignment.Center,
    ) {
        Sign(icon, null, Modifier.size(size * 0.52f), fore)
    }
}

@Composable
fun Busy(size: Dp = 24.dp, colour: Color = Prism.colors.primary) {
    PrismSpinner(size, colour)
}

@Composable
fun Ring(whole: Float, size: Dp) {
    PrismRing(whole, size)
}

@Composable
fun StepList(steps: List<String>, now: Int, failed: Int = -1, end: (Int) -> String? = { null }) {
    val c = Prism.colors
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        steps.forEachIndexed { i, x ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(24.dp), Alignment.Center) {
                    when {
                        i == failed -> Sign(R.drawable.ic_warning, null, Modifier.size(22.dp), c.error)
                        i < now -> Sign(R.drawable.ic_check_circle, null, Modifier.size(22.dp), c.primary)
                        i == now -> Busy(20.dp, c.primary)
                        else -> Box(Modifier.size(18.dp).border(2.dp, c.tertiaryText.copy(alpha = 0.5f), CircleShape))
                    }
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    x,
                    Modifier.weight(1f),
                    color = if (i > now) c.tertiaryText else c.text,
                    style = if (i == now && i != failed) PrismType.subheadline.copy(fontWeight = FontWeight.SemiBold) else PrismType.subheadline,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                end(i)?.let {
                    Spacer(Modifier.width(8.dp))
                    Text(it, style = PrismType.footnote, color = c.secondaryText)
                }
            }
        }
    }
}

@Composable
fun StepList(steps: List<RuntimeStep>, state: RuntimeState) {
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
        PrismProgress(null, height = 5.dp)
    } else {
        val p by animateFloatAsState(stagePart(g, s), tween(280), label = "stage")
        PrismProgress(p, height = 5.dp)
    }
}

@Composable
fun Mark(on: Boolean) {
    if (on) {
        Sign(R.drawable.ic_check_circle, L.z("已授权", "Granted"), Modifier.size(22.dp), Prism.colors.primary)
    } else {
        Box(
            Modifier
                .size(20.dp)
                .border(1.5.dp, Prism.colors.tertiaryText, CircleShape)
                .semantics { },
        )
    }
}

@Composable
fun Nothing(icon: Int, title: String, below: String, action: (@Composable () -> Unit)? = null) {
    val c = Prism.colors
    PrismCard(
        modifier = Modifier.fillMaxWidth(),
        shape = PrismShapes.card,
        color = c.card,
        padding = PaddingValues(22.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Head(title, below, { Art(icon, 56.dp) })
            action?.invoke()
        }
    }
}

@Composable
fun Notice(icon: Int, text: String, bad: Boolean = false) {
    PrismNotice(icon, text, bad)
}

/** 分组列表（iOS inset grouped list）：整组一张连续曲率卡片，行间细分隔线。 */
class Rows internal constructor() {
    internal val items = ArrayList<@Composable (PrismRowPlacement) -> Unit>()
    fun row(content: @Composable (PrismRowPlacement) -> Unit) { items.add(content) }
}

data class PrismRowPlacement(val first: Boolean, val last: Boolean)

@Composable
fun Group(title: String? = null, note: String? = null, rows: @Composable Rows.() -> Unit) {
    val r = Rows()
    r.rows()
    Joined(title, note, r)
}

@Composable
fun Joined(title: String?, note: String?, r: Rows) {
    if (r.items.isEmpty()) return
    val c = Prism.colors
    Column(Modifier.fillMaxWidth()) {
        if (title != null) PrismSectionHeader(title)
        PrismCard(shape = PrismShapes.group, color = c.card) {
            r.items.forEachIndexed { i, content ->
                if (i > 0) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 58.dp, end = 16.dp)
                            .height(0.5.dp)
                            .background(c.separator),
                    )
                }
                content(PrismRowPlacement(first = i == 0, last = i == r.items.lastIndex))
            }
        }
        if (note != null) PrismSectionNote(note)
    }
}

@Composable
private fun PrismRowShell(
    placement: PrismRowPlacement,
    leading: (@Composable () -> Unit)?,
    trailing: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
    verticalAlignment: Alignment.Vertical = Alignment.CenterVertically,
    padding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 11.dp),
    body: @Composable ColumnScope.() -> Unit,
) {
    val c = Prism.colors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val bg = when {
        selected -> c.primary.copy(alpha = if (c.dark) 0.18f else 0.08f)
        pressed -> if (c.dark) Color.White.copy(alpha = 0.07f) else Color.Black.copy(alpha = 0.045f)
        else -> Color.Transparent
    }
    Row(
        Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 50.dp)
            .background(bg)
            .then(
                if (onClick != null) Modifier.clickable(
                    interactionSource = interaction,
                    indication = null,
                    enabled = enabled,
                    onClick = onClick,
                ) else Modifier,
            )
            .padding(padding),
        verticalAlignment = verticalAlignment,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp), content = body)
        trailing?.invoke()
    }
}

fun Rows.tap(
    icon: Int?,
    title: String,
    below: String? = null,
    enabled: Boolean = true,
    danger: Boolean = false,
    end: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) = row { p ->
    val c = Prism.colors
    PrismRowShell(
        placement = p,
        enabled = enabled,
        onClick = onClick,
        leading = icon?.let { { PrismBadge(it, size = 30.dp, selected = danger) } },
        trailing = when {
            end != null -> { { end() } }
            onClick != null -> { { Sign(R.drawable.ic_expand_more, null, Modifier.size(18.dp).turned(), c.tertiaryText) } }
            else -> null
        },
    ) {
        Text(title, style = PrismType.callout, color = if (danger) c.error else if (enabled) c.text else c.tertiaryText, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (below != null) Text(below, style = PrismType.footnote, color = c.secondaryText, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

fun Rows.page(icon: Int, title: String, below: String, onClick: () -> Unit) = row { p ->
    val c = Prism.colors
    PrismRowShell(
        placement = p,
        onClick = onClick,
        leading = { PrismBadge(icon, size = 32.dp) },
        trailing = { Sign(R.drawable.ic_expand_more, null, Modifier.size(18.dp).turned(), c.tertiaryText) },
    ) {
        Text(title, style = PrismType.headline, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(below, style = PrismType.footnote, color = c.secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

fun Rows.pick(icon: Int, title: String, below: String, on: Boolean, enabled: Boolean = true, onClick: () -> Unit) = row { p ->
    val c = Prism.colors
    PrismRowShell(
        placement = p,
        enabled = enabled,
        selected = on,
        onClick = onClick,
        leading = { PrismBadge(icon, size = 30.dp, selected = on) },
        trailing = {
            if (on) {
                Sign(R.drawable.ic_check_circle, null, Modifier.size(22.dp), c.primary)
            } else {
                Box(Modifier.size(20.dp).border(1.5.dp, c.tertiaryText, CircleShape))
            }
        },
    ) {
        Text(title, style = PrismType.callout, color = c.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (below.isNotEmpty()) Text(below, style = PrismType.footnote, color = c.secondaryText, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

fun Rows.line(icon: Int?, title: String, below: String?) = row { p ->
    val c = Prism.colors
    PrismRowShell(
        placement = p,
        leading = icon?.let { { Sign(it, null, Modifier.size(22.dp), c.primary) } },
    ) {
        Text(title, style = PrismType.callout, color = c.text)
        if (below != null) Text(below, style = PrismType.footnote, color = c.secondaryText)
    }
}

fun Rows.info(icon: Int?, title: String, value: String) = row { p ->
    val c = Prism.colors
    val long = value.length > 24
    PrismRowShell(
        placement = p,
        leading = icon?.let { { Sign(it, null, Modifier.size(22.dp), c.primary) } },
        trailing = if (long) null else { { Text(value, style = PrismType.footnote, color = c.secondaryText, textAlign = TextAlign.End) } },
    ) {
        Text(title, style = PrismType.callout, color = c.text)
        if (long) Text(value, style = PrismType.footnote, color = c.secondaryText)
    }
}

fun Rows.switch(icon: Int?, title: String, below: String? = null, on: Boolean, enabled: Boolean = true, set: (Boolean) -> Unit) = row { p ->
    val c = Prism.colors
    PrismRowShell(
        placement = p,
        enabled = enabled,
        onClick = { if (enabled) set(!on) },
        leading = icon?.let { { Sign(it, null, Modifier.size(22.dp), c.primary) } },
        trailing = { PrismSwitch(on, enabled) { set(it) } },
    ) {
        Text(title, style = PrismType.callout, color = c.text)
        if (below != null) Text(below, style = PrismType.footnote, color = c.secondaryText, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

fun <T> Rows.choice(icon: Int?, title: String, options: List<Pair<T, String>>, now: T, enabled: Boolean = true, set: (T) -> Unit) = row { p ->
    val c = Prism.colors
    PrismRowShell(
        placement = p,
        leading = icon?.let { { Sign(it, null, Modifier.size(22.dp), c.primary) } },
        verticalAlignment = Alignment.Top,
        padding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(title, style = PrismType.callout, color = c.text)
        Spacer(Modifier.height(2.dp))
        PrismChoiceFlow(options, now, enabled = enabled, onChange = set)
    }
}

@Composable
fun <T> Choice(options: List<Pair<T, String>>, now: T, enabled: Boolean = true, modifier: Modifier = Modifier, set: (T) -> Unit) {
    PrismChoiceFlow(options, now, modifier, enabled, set)
}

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
    val c = Prism.colors
    PrismDialog(onDismiss = close) {
        Text(title, style = PrismType.headline, color = c.text, textAlign = TextAlign.Center)
        Spacer(Modifier.height(14.dp))
        PrismField(
            value = v,
            onValueChange = { v = it },
            placeholder = hint,
            isError = wrong != null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions { if (wrong == null) done(v.text.trim()) },
        )
        if (wrong != null) {
            Spacer(Modifier.height(6.dp))
            Text(wrong, style = PrismType.caption1, color = c.error, modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PrismButton(L.z("取消", "Cancel"), close, Modifier.weight(1f), kind = PrismButtonKind.TONAL)
            PrismButton("OK", { done(v.text.trim()) }, Modifier.weight(1f), enabled = wrong == null, kind = PrismButtonKind.FILLED)
        }
    }
}

@Composable
fun Sure(title: String, text: String, yes: String, danger: Boolean = false, close: () -> Unit, done: () -> Unit) {
    PrismAlert(
        title = title,
        text = text,
        confirmText = yes,
        onConfirm = { close(); done() },
        onDismiss = close,
        dismissText = L.z("取消", "Cancel"),
        destructive = danger,
        icon = if (danger) R.drawable.ic_warning else null,
    )
}

@Composable
fun RowScope.Onward(text: String, h: Dp, icon: Int? = null, enabled: Boolean = true, onClick: () -> Unit) {
    PrismButton(text, onClick, Modifier.weight(1f), kind = PrismButtonKind.FILLED, icon = icon, enabled = enabled, height = h)
}

@Composable
fun Question(icon: Int, title: String, below: String, content: @Composable ColumnScope.() -> Unit) {
    val c = Prism.colors
    PrismBounceContainer(Modifier.background(c.page)) {
        Box(
            Modifier.fillMaxSize().background(c.page).verticalScroll(rememberScrollState(), overscrollEffect = null),
            Alignment.TopCenter,
        ) {
            Column(
                Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 20.dp).padding(top = 24.dp, bottom = 24.dp),
                Arrangement.spacedBy(18.dp),
            ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Art(icon, 56.dp)
                Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
                    Text(title, style = PrismType.title2, color = c.text)
                    if (below.isNotEmpty()) Text(below, style = PrismType.footnote, color = c.secondaryText)
                }
            }
                content()
            }
        }
    }
}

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
    val c = Prism.colors
    val part by animateFloatAsState((step + 1f) / count, tween(280), label = "step")
    Column(
        Modifier.fillMaxSize().background(c.page).systemBarsPadding().imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (step >= 0) {
            Row(
                Modifier.fillMaxWidth().padding(12.dp, 8.dp).heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (close != null) {
                    PrismIconButton(R.drawable.ic_close, L.z("关闭", "Close"), close)
                } else {
                    Spacer(Modifier.width(4.dp))
                }
                PrismProgress(part, Modifier.weight(1f), height = 5.dp)
                Text(
                    "${step + 1} / $count",
                    Modifier.padding(end = if (skip == null) 8.dp else 0.dp),
                    style = PrismType.footnote.copy(fontWeight = FontWeight.SemiBold),
                    color = c.text,
                )
                if (skip != null) {
                    PrismButton(L.z("稍后", "Later"), skip, kind = PrismButtonKind.PLAIN, height = 36.dp)
                }
            }
        }
        AnimatedContent(
            step,
            Modifier.weight(1f).fillMaxWidth(),
            transitionSpec = {
                val d = if (targetState >= initialState) 1 else -1
                (slideInHorizontally(tween(280)) { d * it / 3 } + fadeIn(tween(200))).togetherWith(
                    slideOutHorizontally(tween(280)) { -d * it / 3 } + fadeOut(tween(160)),
                )
            },
            label = "step",
        ) { content(it) }
        val h = 48.dp
        Row(
            Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(20.dp, 12.dp),
            Arrangement.spacedBy(8.dp),
        ) {
            if (back != null) {
                PrismButton(L.z("上一步", "Back"), back, Modifier.heightIn(h), kind = PrismButtonKind.TONAL, height = h)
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
    PrismButton(text, onClick, kind = PrismButtonKind.TONAL, icon = icon, enabled = enabled)
}

@Composable
fun OnwardButton(text: String, enabled: Boolean = true, icon: Int? = null, onClick: () -> Unit) {
    PrismButton(text, onClick, kind = PrismButtonKind.FILLED, icon = icon, enabled = enabled)
}
