package com.berry.osandroid.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalOverscrollFactory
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
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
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
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.berry.osandroid.R
import com.berry.osandroid.engine.RuntimeState
import com.berry.osandroid.engine.RuntimeStep
import com.berry.osandroid.engine.Stage
import com.berry.osandroid.engine.StepState
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs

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
}.getOrNull() ?: "0.3.12"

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
 * Berry Design 统一页面转场容器：
 * 为任意路由栈或子页状态提供一致的「视差边缘推入 + 柔和淡入淡出」转场、
 * `SaveableStateHolder` 滚动位置/大标题折叠保持，以及 `LocalPrismScreenActive` 导航行高亮驻留联动。
 */
@Composable
fun <T> PrismPageTransition(
    targetState: T,
    isForward: (initial: T, target: T) -> Boolean,
    stateKey: (T) -> String,
    modifier: Modifier = Modifier.fillMaxSize(),
    label: String = "berry-page",
    content: @Composable (T) -> Unit,
) {
    val holder = rememberSaveableStateHolder()
    val activeKey = stateKey(targetState)
    AnimatedContent(
        targetState = targetState,
        modifier = modifier,
        transitionSpec = { PrismMotion.pageTransitionSpec(isForward(initialState, targetState)) },
        contentKey = { stateKey(it) },
        label = label,
    ) { state ->
        val key = stateKey(state)
        CompositionLocalProvider(LocalPrismScreenActive provides (key == activeKey)) {
            holder.SaveableStateProvider(key) {
                content(state)
            }
        }
    }
}

/**
 * iOS 大标题折叠状态：内容上滑先收起大标题、顶栏居中内联标题淡入，
 * 回滑到顶部展开，松手处于半折叠态时以临界阻尼弹簧自动吸附至展开或收起。
 */
@Stable
class PrismCollapseState(
    initialOffset: Float = 0f,
    initialMaxOffset: Float = 0f,
) {
    var offset by mutableFloatStateOf(initialOffset)
    var maxOffset by mutableFloatStateOf(initialMaxOffset)

    val progress: Float
        get() {
            val cur = offset
            val max = maxOffset
            return if (max > 0.5f) (cur / max).coerceIn(0f, 1f) else 0f
        }

    /** 当子滚动容器处于已滚动状态（如路由返回恢复滚动位置）时，强制保证大标题处于收起态，绝不叠压内容。 */
    fun ensureCollapsedIfScrolled(scrolledDown: Boolean) {
        if (scrolledDown && maxOffset > 0.5f && offset < maxOffset) {
            offset = maxOffset
        }
    }

    suspend fun snapIfPartial() {
        if (maxOffset <= 1f || offset <= 0.5f || offset >= maxOffset - 0.5f) return
        val target = if (progress >= 0.5f) maxOffset else 0f
        val anim = Animatable(offset)
        anim.animateTo(
            target,
            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = PRISM_BOUNCE_STIFFNESS),
        ) {
            offset = value.coerceIn(0f, maxOffset)
        }
    }

    val nestedScrollConnection: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (available.y < 0f && offset < maxOffset) {
                val delta = (-available.y).coerceAtMost(maxOffset - offset)
                offset += delta
                return Offset(0f, -delta)
            }
            return Offset.Zero
        }

        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (available.y > 0f && offset > 0f) {
                val delta = available.y.coerceAtMost(offset)
                offset -= delta
                return Offset(0f, delta)
            }
            return Offset.Zero
        }

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
            snapIfPartial()
            return Velocity.Zero
        }
    }

    companion object {
        val Saver = listSaver<PrismCollapseState, Float>(
            save = { listOf(it.offset, it.maxOffset) },
            restore = { PrismCollapseState(it.getOrElse(0) { 0f }, it.getOrElse(1) { 0f }) },
        )
    }
}

internal val LocalPrismCollapseState = compositionLocalOf<PrismCollapseState?> { null }

/** 8 步 easeInOut 顶栏渐变遮罩（对齐 prism_ui `FloatingHeader`：滚动内容柔和溶隐，无硬裁切线）。 */
@Composable
private fun rememberFloatingHeaderBrush(pageColor: Color): Brush = remember(pageColor) {
    // 状态栏与 56dp 标题行保持高不透明度确保居中标题与状态栏清晰，底部 30% 柔缓溶隐（无硬线）
    val stops = arrayOf(
        0.00f to pageColor.copy(alpha = 0.99f),
        0.64f to pageColor.copy(alpha = 0.97f),
        0.78f to pageColor.copy(alpha = 0.88f),
        0.88f to pageColor.copy(alpha = 0.56f),
        0.95f to pageColor.copy(alpha = 0.20f),
        1.00f to pageColor.copy(alpha = 0.00f),
    )
    Brush.verticalGradient(colorStops = stops)
}

/**
 * Prism 页面骨架（对齐 prism_ui `PrismScaffold` + `FloatingHeader`）：
 * - 悬浮 Scroll-Under 顶栏（8 步 easeInOut 渐变遮罩 + 44dp 玻璃/实心圆形 `PrismBarButton`）；
 * - 大标题动态实测高度 + 松手自动吸附 + 与下拉回弹同步平移防撕裂 + 短内容页锁定不误折叠；
 * - 双向（顶部 + 底部）iOS 橡皮筋回弹（全局 `LocalOverscrollFactory` + 短内容同源兜底）。
 */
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
    val density = LocalDensity.current
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val collapse = rememberSaveable(saver = PrismCollapseState.Saver) { PrismCollapseState() }
    val coordinator = remember { PrismOverscrollCoordinator() }
    val shortFallback = remember {
        PrismBouncePhysics { offset -> coordinator.reportChildOffset(offset) }
    }
    val pageOverscrollFactory = remember(coordinator) { PrismBounceOverscrollFactory(coordinator) }

    // 实测大标题区真实高度（支持多行副标题与大字体，不再硬编码截断）
    var measuredLargePx by remember(large, title, subtitle) {
        mutableFloatStateOf(
            if (large) {
                collapse.maxOffset.takeIf { it > 0.5f }
                    ?: with(density) { (44.dp + if (subtitle.isNullOrEmpty()) 8.dp else 28.dp).toPx() }
            } else 0f,
        )
    }

    LaunchedEffect(measuredLargePx, large) {
        val targetMax = if (large) measuredLargePx else 0f
        val wasFullyCollapsed = collapse.maxOffset > 0.5f && collapse.offset >= collapse.maxOffset - 1f
        collapse.maxOffset = targetMax
        if (wasFullyCollapsed && targetMax > 0.5f) {
            collapse.offset = targetMax
        } else if (collapse.offset > targetMax) {
            collapse.offset = targetMax
        }
    }

    val scrollConnection = remember(large, collapse, coordinator, shortFallback) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!coordinator.handledByChild) {
                    // 短内容页：仅允许双向橡皮筋拖拉，不误折叠大标题
                    if (source != NestedScrollSource.UserInput) return Offset.Zero
                    val consumedY = shortFallback.consumeReturnDrag(available.y)
                    return if (consumedY != 0f) Offset(0f, consumedY) else Offset.Zero
                }
                if (large) {
                    return collapse.nestedScrollConnection.onPreScroll(available, source)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (!coordinator.handledByChild) {
                    if (source != NestedScrollSource.UserInput) return Offset.Zero
                    if (abs(available.y) > 0.01f) {
                        shortFallback.absorbOverscrollDrag(available.y)
                        return Offset(0f, available.y)
                    }
                    return Offset.Zero
                }
                if (large) {
                    return collapse.nestedScrollConnection.onPostScroll(consumed, available, source)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!coordinator.handledByChild && abs(shortFallback.visualOffset) > 0.5f) {
                    shortFallback.springBack(velocityY = available.y, isEdgeImpact = false)
                    return available
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (!coordinator.handledByChild) {
                    if (abs(shortFallback.visualOffset) > 0.5f || abs(available.y) > 300f) {
                        shortFallback.springBack(
                            velocityY = available.y,
                            isEdgeImpact = abs(shortFallback.visualOffset) <= 0.5f,
                        )
                    }
                } else if (large) {
                    collapse.snapIfPartial()
                }
                return Velocity.Zero
            }
        }
    }

    val barRowHeight = 56.dp
    val remainingLargeDp = if (large) {
        with(density) { (measuredLargePx - collapse.offset).coerceAtLeast(0f).toDp() }
    } else 0.dp
    val topContentInset = statusTop + barRowHeight + remainingLargeDp

    CompositionLocalProvider(LocalOverscrollFactory provides pageOverscrollFactory) {
        Box(
            Modifier
                .fillMaxSize()
                .background(c.page)
                .nestedScroll(scrollConnection),
        ) {
            Column(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .imePadding()
                        .clipToBounds()
                        .onSizeChanged { if (it.height > 0) shortFallback.viewportExtent = it.height.toFloat() }
                        .graphicsLayer { translationY = shortFallback.visualOffset },
                ) {
                    CompositionLocalProvider(
                        LocalPrismInScrollable provides true,
                        LocalPrismCollapseState provides if (large) collapse else null,
                    ) {
                        content(PaddingValues(top = topContentInset, bottom = dockInset))
                    }
                }
                bottom()
            }

            // 悬浮顶栏 + 8 步 easeInOut 渐变遮罩 + 可折叠大标题
            PrismTopBar(
                title = title,
                back = back,
                subtitle = subtitle,
                large = large,
                actions = actions,
                collapse = collapse,
                pullPx = coordinator.activePullPx,
                onMeasureLarge = { hPx ->
                    if (hPx > 0 && abs(hPx - measuredLargePx) > 1f) {
                        measuredLargePx = hPx.toFloat()
                    }
                },
            )

            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = Prism.insets.pageMargin, bottom = 14.dp + dockInset),
            ) {
                fab()
            }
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
    pullPx: Float,
    onMeasureLarge: (Int) -> Unit,
) {
    val c = Prism.colors
    val margin = Prism.insets.pageMargin
    val progress = collapse.progress
    val compactAlpha = if (large) ((progress - 0.45f) / 0.40f).coerceIn(0f, 1f) else 1f
    val headerBrush = rememberFloatingHeaderBrush(c.page)

    Column(Modifier.fillMaxWidth()) {
        // 固定悬浮工具栏（含向上覆盖状态栏 + 向下 14dp 柔和渐变遮罩）
        Box(Modifier.fillMaxWidth()) {
            Box(
                Modifier
                    .matchParentSize()
                    .background(headerBrush),
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(bottom = 8.dp)
                    .heightIn(min = 56.dp)
                    .padding(horizontal = margin),
            ) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (back != null) {
                        PrismBarButton(R.drawable.ic_arrow_back, L.z("返回", "Back"), back)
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        content = actions,
                    )
                }

                if (large && compactAlpha > 0.01f) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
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
        }

        // 大标题区：平移折叠（零重排）+ 跟随顶部下拉回弹防撕裂
        if (large && progress < 0.99f) {
            val titleAlpha = (1f - progress * 1.35f).coerceIn(0f, 1f)
            val subAlpha = (1f - progress * 1.55f).coerceIn(0f, 1f)
            Box(
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        // 仅在未折叠态或下拉态跟随回弹，避免滚动中途底部回弹带动隐藏的大标题
                        val syncPull = if (collapse.offset <= 1f) pullPx else pullPx.coerceAtLeast(0f)
                        translationY = -collapse.offset + syncPull
                    }
                    .onSizeChanged { if (it.height > 0) onMeasureLarge(it.height) }
                    .padding(horizontal = margin + 4.dp)
                    .padding(bottom = 10.dp),
            ) {
                Column(Modifier.fillMaxWidth()) {
                    Text(
                        title,
                        style = PrismType.largeTitle,
                        color = c.text.copy(alpha = titleAlpha),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() },
                    )
                    if (!subtitle.isNullOrEmpty()) {
                        Text(
                            subtitle,
                            style = PrismType.footnote,
                            color = c.secondaryText.copy(alpha = subAlpha),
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

/** 页面滚动列：自适应水平边距（16/20dp），自动继承全局双向 iOS 橡皮筋 OverscrollEffect。 */
@Composable
fun PageColumn(p: PaddingValues, content: @Composable ColumnScope.() -> Unit) {
    val margin = Prism.insets.pageMargin
    val scrollState = rememberScrollState()
    val collapse = LocalPrismCollapseState.current
    LaunchedEffect(scrollState.value > 0, collapse?.maxOffset) {
        collapse?.ensureCollapsedIfScrolled(scrollState.value > 0)
    }
    Box(
        Modifier
            .fillMaxSize()
            .verticalScroll(scrollState),
        Alignment.TopCenter,
    ) {
        Column(
            Modifier
                .widthIn(max = 720.dp)
                .fillMaxWidth()
                .padding(p)
                .consumeWindowInsets(p)
                .padding(horizontal = margin)
                .padding(top = 4.dp, bottom = 24.dp),
            Arrangement.spacedBy(PrismSpacing.sectionGap),
        ) {
            content()
        }
    }
}

/**
 * 卡片/列表行标题：自动继承 `LocalContentColor`，在 `primaryContainer`/`errorContainer` 彩色卡片上保持高对比。
 */
@Composable
fun Head(title: String, below: String, circle: @Composable () -> Unit, end: (@Composable () -> Unit)? = null) {
    val c = Prism.colors
    val fg = LocalContentColor.current
    val subColor = if (fg == c.text) c.secondaryText else fg.copy(alpha = 0.76f)
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        circle()
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                style = PrismType.title3.copy(fontWeight = FontWeight.SemiBold),
                color = fg,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (below.isNotEmpty()) {
                Text(
                    below,
                    style = PrismType.subheadline,
                    color = subColor,
                    maxLines = 8,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        end?.invoke()
    }
}

/** Prism 圆角方形 glyph 徽章（支持确定性语义色与危险色）。 */
@Composable
fun Art(icon: Int, size: Dp = 40.dp, on: Boolean = false, danger: Boolean = false) {
    PrismBadge(icon, size = size, selected = on && !danger, danger = danger)
}

/** 设备形态徽章：运行中为主色，停止为块底。 */
@Composable
fun Face(kind: String, awake: Boolean, size: Dp = 52.dp, modifier: Modifier = Modifier) {
    val c = Prism.colors
    val back by animateColorAsState(if (awake) c.primary else c.block, tween(PrismMotion.LOOK_MORPH_MS), label = "face-bg")
    val fore by animateColorAsState(if (awake) c.onPrimary else c.primary, tween(PrismMotion.LOOK_MORPH_MS), label = "face-fg")
    val icon = when (kind) {
        "pc", "laptop", "x86_64" -> R.drawable.ic_laptop_mac
        "tablet" -> R.drawable.ic_tablet
        else -> R.drawable.ic_phone_android
    }
    Box(
        modifier
            .size(size)
            .clip(PrismSquircle(size * 0.27f))
            .background(back),
        Alignment.Center,
    ) {
        Sign(icon, null, Modifier.size(size * 0.54f), fore)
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
    val fg = LocalContentColor.current
    val subColor = if (fg == c.text) c.secondaryText else fg.copy(alpha = 0.72f)
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        steps.forEachIndexed { i, x ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(24.dp), Alignment.Center) {
                    when {
                        i == failed -> Sign(R.drawable.ic_warning, null, Modifier.size(22.dp), c.error)
                        i < now -> Sign(R.drawable.ic_check_circle, null, Modifier.size(22.dp), c.primary)
                        i == now -> Busy(20.dp, c.primary)
                        else -> Box(Modifier.size(18.dp).border(2.dp, subColor.copy(alpha = 0.45f), CircleShape))
                    }
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    x,
                    Modifier.weight(1f),
                    color = if (i > now) subColor.copy(alpha = 0.65f) else fg,
                    style = if (i == now && i != failed) PrismType.subheadline.copy(fontWeight = FontWeight.SemiBold) else PrismType.subheadline,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                end(i)?.let {
                    Spacer(Modifier.width(8.dp))
                    Text(it, style = PrismType.footnote, color = subColor)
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
    val fg = LocalContentColor.current
    val track = fg.copy(alpha = 0.14f)
    if (g == Stage.STOPPING) {
        PrismProgress(null, height = 5.dp, trackColor = track)
    } else {
        val p by animateFloatAsState(stagePart(g, s), tween(280), label = "stage")
        PrismProgress(p, height = 5.dp, trackColor = track)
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

/**
 * 空状态视图（对齐 prism_ui `NullStatus`）：去外框卡片，画布光学居中、柔色几何底形 + 居中标题说明 + 紧凑操作。
 */
@Composable
fun Nothing(icon: Int, title: String, below: String, action: (@Composable () -> Unit)? = null) {
    val c = Prism.colors
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 36.dp, horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 320.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .size(96.dp)
                    .clip(PrismShapes.floating)
                    .background(c.primary.copy(alpha = if (c.dark) 0.18f else 0.11f)),
                contentAlignment = Alignment.Center,
            ) {
                Sign(icon, null, Modifier.size(44.dp), c.primary)
            }
            Spacer(Modifier.height(20.dp))
            Text(
                title,
                style = PrismType.headline,
                color = c.text,
                textAlign = TextAlign.Center,
            )
            if (below.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    below,
                    style = PrismType.subheadline,
                    color = c.secondaryText,
                    textAlign = TextAlign.Center,
                )
            }
            if (action != null) {
                Spacer(Modifier.height(22.dp))
                action()
            }
        }
    }
}

@Composable
fun Notice(icon: Int, text: String, bad: Boolean = false, neutral: Boolean = false) {
    PrismNotice(icon, text, bad, neutral = neutral)
}

/** 分组列表（iOS inset grouped list）：整组一张 26dp 无边框无阴影卡片，动态对齐分隔线。 */
internal data class PrismRowEntry(
    val hasLeading: Boolean,
    val content: @Composable (PrismRowPlacement, (Boolean) -> Unit) -> Unit,
)

class Rows @PublishedApi internal constructor() {
    internal val items = ArrayList<PrismRowEntry>()
    fun row(hasLeading: Boolean = false, content: @Composable (PrismRowPlacement, (Boolean) -> Unit) -> Unit) {
        items.add(PrismRowEntry(hasLeading, content))
    }
}

data class PrismRowPlacement(val first: Boolean, val last: Boolean)

/**
 * 必须为 `inline`，避免 Compose 在 `rows` lambda 内部创建独立重组作用域并反复向同一个 `Rows.items` 追加重复行。
 */
@Composable
inline fun Group(title: String? = null, note: String? = null, rows: @Composable Rows.() -> Unit) {
    val r = Rows()
    r.rows()
    Joined(title, note, r)
}

@Composable
fun Joined(title: String?, note: String?, r: Rows) {
    if (r.items.isEmpty()) return
    val c = Prism.colors
    val rowPad = Prism.insets.rowHorizontal
    var pressedIndex by remember(r.items.size) { mutableIntStateOf(-1) }

    Column(Modifier.fillMaxWidth()) {
        if (title != null) PrismSectionHeader(title)
        PrismCard(shape = PrismShapes.group, color = c.card, border = false) {
            r.items.forEachIndexed { i, entry ->
                if (i > 0) {
                    val hideSep = pressedIndex == i || pressedIndex == i - 1
                    val sepAlpha by animateFloatAsState(
                        if (hideSep) 0f else 1f,
                        tween(120),
                        label = "prism-sep-$i",
                    )
                    // 动态对齐该行标题左起点：有 28dp Badge 槽位则 rowPad + 28 + 12，无图标则对齐 rowPad
                    val startInset = if (entry.hasLeading) rowPad + 40.dp else rowPad
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(start = startInset, end = rowPad)
                            .height(0.5.dp)
                            .graphicsLayer { alpha = sepAlpha }
                            .background(c.separator),
                    )
                }
                entry.content(PrismRowPlacement(first = i == 0, last = i == r.items.lastIndex)) { isPressed ->
                    pressedIndex = when {
                        isPressed -> i
                        pressedIndex == i -> -1
                        else -> pressedIndex
                    }
                }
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
    multiline: Boolean = false,
    haptic: PrismHaptic = PrismHaptic.NONE,
    holdOnNavigate: Boolean = false,
    navHighlightKey: String? = null,
    onPressedChange: ((Boolean) -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    verticalAlignment: Alignment.Vertical = Alignment.CenterVertically,
    padding: PaddingValues? = null,
    body: @Composable ColumnScope.() -> Unit,
) {
    val c = Prism.colors
    val rowPad = Prism.insets.rowHorizontal
    val resolvedPadding = padding ?: PaddingValues(
        horizontal = rowPad,
        vertical = if (multiline) 10.dp else 12.dp,
    )
    val selectedBg by animateColorAsState(
        if (selected) c.primary.copy(alpha = if (c.dark) 0.18f else 0.08f) else Color.Transparent,
        tween(PrismMotion.LOOK_MORPH_MS),
        label = "prism-row-sel",
    )
    val claim = remember { PrismPressClaim() }

    Row(
        Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = if (multiline) 54.dp else 48.dp)
            .prismInteractiveSurface(
                shape = RectangleShape,
                backgroundColor = selectedBg,
                look = if (onClick != null) PrismPressLook.INK else PrismPressLook.NONE,
                enabled = enabled,
                inkColor = c.text,
                haptic = haptic,
                holdOnNavigate = holdOnNavigate,
                navHighlightKey = navHighlightKey,
                onPressedChange = onPressedChange,
                onClick = onClick,
            )
            .padding(resolvedPadding),
        verticalAlignment = verticalAlignment,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CompositionLocalProvider(LocalPrismPressClaim provides claim) {
            leading?.invoke()
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp), content = body)
            trailing?.invoke()
        }
    }
}

fun Rows.tap(
    icon: Int?,
    title: String,
    below: String? = null,
    enabled: Boolean = true,
    danger: Boolean = false,
    end: (@Composable () -> Unit)? = null,
    showChevron: Boolean = (end == null),
    onClick: () -> Unit,
) = row(hasLeading = icon != null) { p, onPress ->
    val c = Prism.colors
    PrismRowShell(
        placement = p,
        enabled = enabled,
        multiline = below != null,
        holdOnNavigate = showChevron,
        navHighlightKey = if (showChevron) "tap:$title" else null,
        onPressedChange = onPress,
        onClick = onClick,
        leading = icon?.let { { PrismBadge(it, size = 28.dp, danger = danger) } },
        trailing = when {
            end != null && showChevron -> {
                {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        end()
                        Sign(R.drawable.ic_expand_more, null, Modifier.size(18.dp).turned(), c.tertiaryText)
                    }
                }
            }
            end != null -> { { end() } }
            showChevron -> { { Sign(R.drawable.ic_expand_more, null, Modifier.size(18.dp).turned(), c.tertiaryText) } }
            else -> null
        },
    ) {
        Text(
            title,
            style = PrismType.body,
            color = when {
                danger -> c.error
                enabled -> c.text
                else -> c.tertiaryText
            },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (below != null) {
            Text(below, style = PrismType.subheadline, color = c.secondaryText, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

fun Rows.page(icon: Int, title: String, below: String, onClick: () -> Unit) = row(hasLeading = true) { p, onPress ->
    val c = Prism.colors
    PrismRowShell(
        placement = p,
        multiline = below.isNotEmpty(),
        holdOnNavigate = true,
        navHighlightKey = "page:$title",
        onPressedChange = onPress,
        onClick = onClick,
        leading = { PrismBadge(icon, size = 28.dp) },
        trailing = { Sign(R.drawable.ic_expand_more, null, Modifier.size(18.dp).turned(), c.tertiaryText) },
    ) {
        Text(title, style = PrismType.body, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (below.isNotEmpty()) {
            Text(below, style = PrismType.subheadline, color = c.secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

fun Rows.pick(icon: Int, title: String, below: String, on: Boolean, enabled: Boolean = true, onClick: () -> Unit) = row(hasLeading = true) { p, onPress ->
    val c = Prism.colors
    PrismRowShell(
        placement = p,
        enabled = enabled,
        selected = on,
        multiline = below.isNotEmpty(),
        haptic = PrismHaptic.SELECTION,
        onPressedChange = onPress,
        onClick = onClick,
        leading = { PrismBadge(icon, size = 28.dp, selected = on) },
        trailing = {
            if (on) {
                Sign(R.drawable.ic_check_circle, null, Modifier.size(22.dp), c.primary)
            } else {
                Box(Modifier.size(20.dp).border(1.5.dp, c.tertiaryText, CircleShape))
            }
        },
    ) {
        Text(title, style = PrismType.body, color = c.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (below.isNotEmpty()) {
            Text(below, style = PrismType.subheadline, color = c.secondaryText, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

fun Rows.line(icon: Int?, title: String, below: String?, badgeTone: PrismGlyphTone? = null) = row(hasLeading = icon != null) { p, _ ->
    val c = Prism.colors
    PrismRowShell(
        placement = p,
        multiline = below != null,
        leading = icon?.let { { PrismBadge(it, size = 28.dp, glyphTone = badgeTone) } },
    ) {
        Text(title, style = PrismType.body, color = c.text)
        if (below != null) Text(below, style = PrismType.subheadline, color = c.secondaryText)
    }
}

private fun visualCharWidth(text: String): Int = text.sumOf { ch -> if (ch.code > 0x2E80) 2 else 1 }

fun Rows.info(icon: Int?, title: String, value: String, mono: Boolean = false) = row(hasLeading = icon != null) { p, _ ->
    val c = Prism.colors
    // 按中英文真实视觉宽度判断是否换行，彻底消除标题被挤成「默认分...」或长值被硬切 180dp 的截断问题
    val long = '\n' in value || mono || (visualCharWidth(title) + visualCharWidth(value) > 30)
    PrismRowShell(
        placement = p,
        multiline = long,
        leading = icon?.let { { PrismBadge(it, size = 28.dp) } },
    ) {
        if (long) {
            Text(title, style = PrismType.body, color = c.text)
            Text(
                value,
                style = if (mono) PrismType.mono else PrismType.subheadline,
                color = c.secondaryText,
            )
        } else {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    title,
                    style = PrismType.body,
                    color = c.text,
                    maxLines = 1,
                    softWrap = false,
                )
                Text(
                    value,
                    modifier = Modifier.weight(1f),
                    style = PrismType.subheadline,
                    color = c.secondaryText,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

fun Rows.switch(icon: Int?, title: String, below: String? = null, on: Boolean, enabled: Boolean = true, set: (Boolean) -> Unit) = row(hasLeading = icon != null) { p, onPress ->
    val c = Prism.colors
    PrismRowShell(
        placement = p,
        enabled = enabled,
        multiline = below != null,
        haptic = if (on) PrismHaptic.TOGGLE_OFF else PrismHaptic.TOGGLE_ON,
        onPressedChange = onPress,
        onClick = { if (enabled) set(!on) },
        leading = icon?.let { { PrismBadge(it, size = 28.dp) } },
        trailing = { PrismSwitch(on, enabled) { set(it) } },
    ) {
        Text(title, style = PrismType.body, color = c.text)
        if (below != null) {
            Text(below, style = PrismType.subheadline, color = c.secondaryText, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

fun <T> Rows.choice(icon: Int?, title: String, options: List<Pair<T, String>>, now: T, enabled: Boolean = true, set: (T) -> Unit) = row(hasLeading = icon != null) { p, _ ->
    val c = Prism.colors
    val rowPad = Prism.insets.rowHorizontal
    PrismRowShell(
        placement = p,
        multiline = true,
        leading = icon?.let { { PrismBadge(it, size = 28.dp) } },
        verticalAlignment = Alignment.Top,
        padding = PaddingValues(horizontal = rowPad, vertical = 12.dp),
    ) {
        Text(title, style = PrismType.body, color = c.text)
        Spacer(Modifier.height(6.dp))
        PrismChoiceFlow(options, now, enabled = enabled, onChange = set)
    }
}

/** 2~3 项互斥单选行：使用全胶囊滑动 `PrismSegmented`，比 Chip 流更紧凑利落。 */
fun <T> Rows.segmented(icon: Int?, title: String, options: List<Pair<T, String>>, now: T, enabled: Boolean = true, set: (T) -> Unit) = row(hasLeading = icon != null) { p, _ ->
    val c = Prism.colors
    val rowPad = Prism.insets.rowHorizontal
    PrismRowShell(
        placement = p,
        multiline = true,
        leading = icon?.let { { PrismBadge(it, size = 28.dp) } },
        verticalAlignment = Alignment.Top,
        padding = PaddingValues(horizontal = rowPad, vertical = 12.dp),
    ) {
        Text(title, style = PrismType.body, color = c.text)
        Spacer(Modifier.height(8.dp))
        PrismSegmented(options, now, enabled = enabled, onChange = set)
    }
}

/** 自定义任意内容行（用于主色圆点色板等定制控件，保持同组对齐与分隔线规范）。 */
fun Rows.custom(icon: Int?, title: String, below: String? = null, content: @Composable ColumnScope.() -> Unit) = row(hasLeading = icon != null) { p, _ ->
    val c = Prism.colors
    val rowPad = Prism.insets.rowHorizontal
    PrismRowShell(
        placement = p,
        multiline = true,
        leading = icon?.let { { PrismBadge(it, size = 28.dp) } },
        verticalAlignment = Alignment.Top,
        padding = PaddingValues(horizontal = rowPad, vertical = 12.dp),
    ) {
        Text(title, style = PrismType.body, color = c.text)
        if (below != null) {
            Text(below, style = PrismType.subheadline, color = c.secondaryText)
        }
        Spacer(Modifier.height(8.dp))
        content()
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
            errorText = wrong,
            shape = PrismShapes.xl,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions { if (wrong == null) done(v.text.trim()) },
        )
        Spacer(Modifier.height(18.dp))
        PrismAlertActions(
            confirmText = "OK",
            onConfirm = { done(v.text.trim()) },
            dismissText = L.z("取消", "Cancel"),
            onDismiss = close,
            confirmEnabled = wrong == null,
        )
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

/** 创建向导步骤页：统一边距，自动接入全局双向橡皮筋回弹 + 短内容兜底。 */
@Composable
fun Question(icon: Int, title: String, below: String, content: @Composable ColumnScope.() -> Unit) {
    val c = Prism.colors
    val margin = Prism.insets.pageMargin
    val coordinator = remember { PrismOverscrollCoordinator() }
    val shortFallback = remember { PrismBouncePhysics() }
    val factory = remember(coordinator) { PrismBounceOverscrollFactory(coordinator) }
    val fallbackConn = rememberShortContentBounceConnection(shortFallback, coordinator)

    CompositionLocalProvider(
        LocalOverscrollFactory provides factory,
        LocalPrismInScrollable provides true,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(c.page)
                .nestedScroll(fallbackConn)
                .clipToBounds()
                .onSizeChanged { if (it.height > 0) shortFallback.viewportExtent = it.height.toFloat() }
                .graphicsLayer { translationY = shortFallback.visualOffset },
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                Alignment.TopCenter,
            ) {
                Column(
                    Modifier
                        .widthIn(max = 560.dp)
                        .fillMaxWidth()
                        .padding(horizontal = margin)
                        .padding(top = 20.dp, bottom = 24.dp),
                    Arrangement.spacedBy(PrismSpacing.sectionGap),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Art(icon, 52.dp)
                        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                            Text(title, style = PrismType.title2, color = c.text)
                            if (below.isNotEmpty()) Text(below, style = PrismType.subheadline, color = c.secondaryText)
                        }
                    }
                    content()
                }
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
    val margin = Prism.insets.pageMargin
    val part by animateFloatAsState((step + 1f) / count, tween(280), label = "step")
    Column(
        Modifier.fillMaxSize().background(c.page).systemBarsPadding().imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (step >= 0) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = margin, vertical = 8.dp).heightIn(min = 52.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (close != null) {
                    PrismBarButton(R.drawable.ic_close, L.z("关闭", "Close"), close)
                } else {
                    Spacer(Modifier.width(4.dp))
                }
                PrismProgress(part, Modifier.weight(1f), height = 5.dp)
                Text(
                    "${step + 1} / $count",
                    Modifier.padding(end = if (skip == null) 4.dp else 0.dp),
                    style = PrismType.footnote.copy(fontWeight = FontWeight.SemiBold),
                    color = c.secondaryText,
                )
                if (skip != null) {
                    PrismButton(L.z("稍后", "Later"), skip, kind = PrismButtonKind.PLAIN, height = 36.dp)
                }
            }
        }
        AnimatedContent(
            step,
            Modifier.weight(1f).fillMaxWidth(),
            transitionSpec = { PrismMotion.pageTransitionSpec(targetState >= initialState) },
            label = "step",
        ) { content(it) }
        val h = 48.dp
        Row(
            Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = margin, vertical = 12.dp),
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
fun TonalButton(
    text: String,
    enabled: Boolean = true,
    icon: Int? = null,
    modifier: Modifier = Modifier.fillMaxWidth(),
    onClick: () -> Unit,
) {
    PrismButton(text, onClick, modifier, kind = PrismButtonKind.TONAL, icon = icon, enabled = enabled)
}

@Composable
fun OnwardButton(
    text: String,
    enabled: Boolean = true,
    icon: Int? = null,
    modifier: Modifier = Modifier.fillMaxWidth(),
    onClick: () -> Unit,
) {
    PrismButton(text, onClick, modifier, kind = PrismButtonKind.FILLED, icon = icon, enabled = enabled)
}
