package com.berry.osandroid.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.berry.osandroid.R
import com.berry.osandroid.data.Container
import com.berry.osandroid.engine.BerryEngine
import com.berry.osandroid.engine.RuntimeState
import com.berry.osandroid.engine.Stage
import kotlinx.coroutines.flow.MutableStateFlow

/** 给悬浮导航与 FAB 留出的底部滚动余量。 */
internal val FabClearance = 84.dp

@Composable
fun ContainersPage(
    containers: List<Container>,
    engine: BerryEngine,
    onOpen: (Container) -> Unit,
    onCreate: () -> Unit,
    onStart: (Container) -> Unit,
    onStop: (Container) -> Unit,
    onShow: (Container) -> Unit,
    onDownload: () -> Unit = {},
) {
    val states by engine.states.collectAsState()
    val gridState = rememberLazyGridState()
    val c = Prism.colors
    val running = containers.count {
        val st = states[it.id]?.stage ?: Stage.OFF
        st != Stage.OFF && st != Stage.FAILED
    }
    val subtitle = when {
        containers.isEmpty() -> null
        running > 0 -> L.z("${containers.size} 个容器 · $running 个运行中", "${containers.size} containers · $running running")
        else -> L.z("${containers.size} 个容器 · 均已停止", "${containers.size} containers · all stopped")
    }
    val fabExpanded by remember(gridState) { derivedStateOf { gridState.firstVisibleItemIndex == 0 } }
    Page(
        title = L.z("容器", "Containers"),
        back = null,
        subtitle = subtitle,
        large = true,
        actions = {
            PrismBarButton(
                R.drawable.ic_download,
                L.z("在线下载", "Download online"),
                onDownload,
            )
        },
        fab = {
            if (containers.isNotEmpty()) {
                PrismFab(
                    text = L.z("新建容器", "New"),
                    icon = R.drawable.ic_add,
                    expanded = fabExpanded,
                    onClick = onCreate,
                )
            }
        },
    ) { p ->
        val margin = Prism.insets.pageMargin
        val collapse = LocalPrismCollapseState.current
        val scrolledDown by remember(gridState) {
            derivedStateOf { gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 0 }
        }
        LaunchedEffect(scrolledDown, collapse?.maxOffset) {
            collapse?.ensureCollapsedIfScrolled(scrolledDown)
        }
        val bottomPad = p.calculateBottomPadding() + if (containers.isNotEmpty()) FabClearance else 16.dp
        LazyVerticalGrid(
            GridCells.Adaptive(360.dp),
            Modifier.fillMaxSize(),
            gridState,
            PaddingValues(margin, p.calculateTopPadding() + 6.dp, margin, bottomPad),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (containers.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Nothing(
                        R.drawable.ic_phone_android,
                        L.z("还没有容器", "No container yet"),
                        L.z(
                            "一个容器就是一台装在手机里的 BerryOS。在线下载镜像，或选择已导入、已下载的镜像开始：ARM64 桌面版、核心版和 x86_64 版都可以。",
                            "One container is one BerryOS inside your phone. Download an image online, or pick an imported or downloaded one: ARM64 desktop, core and x86_64 editions all work.",
                        ),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            PrismButton(
                                L.z("新建容器", "New container"),
                                onCreate,
                                Modifier.fillMaxWidth(),
                                kind = PrismButtonKind.FILLED,
                                icon = R.drawable.ic_add,
                                height = 48.dp,
                            )
                            PrismButton(
                                L.z("在线下载", "Download online"),
                                onDownload,
                                Modifier.fillMaxWidth(),
                                kind = PrismButtonKind.TONAL,
                                icon = R.drawable.ic_download,
                                height = 48.dp,
                            )
                        }
                    }
                }
            }
            items(containers, key = { it.id }) { ct ->
                DeviceCard(
                    c = ct,
                    state = states[ct.id] ?: RuntimeState(),
                    modifier = Modifier.animateItem(),
                    open = { onOpen(ct) },
                    start = { onStart(ct) },
                    stop = { onStop(ct) },
                    show = { onShow(ct) },
                )
            }
        }
    }
}

@Composable
private fun DeviceCard(
    c: Container,
    state: RuntimeState,
    open: () -> Unit,
    start: () -> Unit,
    stop: () -> Unit,
    show: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val active = state.stage != Stage.OFF && state.stage != Stage.FAILED
    val failed = state.stage == Stage.FAILED
    val p = Prism.colors
    val version = c.semver?.trim()?.takeIf { it.isNotEmpty() }?.let { "v$it" }
    val progress = if (state.busy && state.stage != Stage.STOPPING) {
        "${(state.fraction.coerceIn(0f, 1f) * 100).toInt()}% "
    } else ""
    val below = listOfNotNull(progress + stageText(state.stage), version).joinToString(" · ")
    val reason = state.errorZh?.let { L.z(it, state.errorEn ?: it) } ?: state.errorEn
    val cardColor = if (failed) p.errorContainer else p.card
    val fore = if (failed) p.onErrorContainer else p.text
    val spatial = tween<androidx.compose.ui.unit.IntSize>(220)
    val fade = tween<Float>(200)

    PrismCard(
        modifier = modifier.fillMaxWidth(),
        shape = PrismShapes.card,
        color = cardColor,
        contentColor = fore,
        border = false,
        padding = PaddingValues(16.dp),
        onClick = open,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Head(c.name, below, { Face(faceKind(c), active, 52.dp) })
            if (!active && !failed) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PrismTag(editionTitle(c.edition, c.abi))
                    PrismTag("${c.ramMiB} MiB")
                    PrismTag("${c.cpus} ${L.z("核", "CPU")}")
                }
            }
            AnimatedVisibility(
                visible = state.busy,
                enter = fadeIn(fade) + expandVertically(spatial),
                exit = fadeOut(fade) + shrinkVertically(spatial),
                label = "stage",
            ) {
                StageBar(state.stage, state)
            }
            AnimatedVisibility(
                visible = failed && reason != null,
                enter = fadeIn(fade) + expandVertically(spatial),
                exit = fadeOut(fade) + shrinkVertically(spatial),
                label = "failure",
            ) {
                reason?.let {
                    Text(
                        it,
                        style = PrismType.footnote,
                        color = fore.copy(alpha = 0.85f),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            AnimatedVisibility(
                visible = state.stage == Stage.RUNNING,
                enter = fadeIn(fade) + expandVertically(spatial),
                exit = fadeOut(fade) + shrinkVertically(spatial),
                label = "metrics",
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Measure(L.z("形态", "Edition"), editionTitle(c.edition, c.abi).substringBefore(" · "))
                    Measure(L.z("架构", "Arch"), c.abi)
                    Measure(L.z("内存", "Memory"), "${c.ramMiB} MiB")
                }
            }
            PowerButtons(state, active, failed, start, stop, show, null)
        }
    }
}

@Composable
private fun RowScope.Measure(name: String, value: String) {
    val p = Prism.colors
    Column(
        Modifier
            .weight(1f)
            .clip(PrismShapes.md)
            .background(p.block)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(value, style = PrismType.headline, color = p.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(name, style = PrismType.caption1, color = p.secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

fun faceKind(c: Container): String = if (c.abi == "x86_64") "laptop" else "phone"

@Composable
fun PowerButtons(
    state: RuntimeState,
    active: Boolean,
    failed: Boolean,
    start: () -> Unit,
    stop: () -> Unit,
    show: () -> Unit,
    onOpen: (() -> Unit)?,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            failed -> {
                PrismButton(
                    L.z("重试", "Try again"),
                    start,
                    Modifier.weight(1f),
                    kind = PrismButtonKind.FILLED,
                    icon = R.drawable.ic_refresh,
                )
                PrismButton(
                    L.z("关闭", "Reset"),
                    stop,
                    kind = PrismButtonKind.TONAL,
                    icon = R.drawable.ic_power_settings_new,
                )
            }
            active -> {
                PrismButton(
                    L.z("显示", "Show"),
                    show,
                    Modifier.weight(1f),
                    kind = PrismButtonKind.FILLED,
                    icon = R.drawable.ic_open_in_full,
                    enabled = state.stage != Stage.STOPPING,
                )
                PrismButton(
                    if (state.stage == Stage.STOPPING) L.z("强制停止", "Force") else L.z("关闭", "Off"),
                    stop,
                    kind = PrismButtonKind.TONAL,
                    icon = R.drawable.ic_power_settings_new,
                )
            }
            else -> {
                PrismButton(
                    L.z("启动", "Start"),
                    start,
                    Modifier.weight(1f),
                    kind = PrismButtonKind.FILLED,
                    icon = R.drawable.ic_play_arrow,
                )
                if (onOpen != null) {
                    PrismButton(
                        L.z("打开", "Open"),
                        onOpen,
                        kind = PrismButtonKind.TONAL,
                        icon = R.drawable.ic_open_in_full,
                    )
                }
            }
        }
    }
}
