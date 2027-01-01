package com.berry.osandroid.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallExtendedFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.berry.osandroid.R
import com.berry.osandroid.data.Container
import com.berry.osandroid.engine.BerryEngine
import com.berry.osandroid.engine.RuntimeState
import com.berry.osandroid.engine.Stage

/** Droidmony's scroll inset above the extended FAB, plus one FAB margin so the last card's buttons never sit under it. */
internal val FabClearance = 128.dp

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
    val running = containers.count {
        val st = states[it.id]?.stage ?: Stage.OFF
        st != Stage.OFF && st != Stage.FAILED
    }
    val subtitle = when {
        containers.isEmpty() -> null
        running > 0 -> L.z("共 ${containers.size} 个，$running 个正在运行", "$running of ${containers.size} running")
        else -> L.z("共 ${containers.size} 个，均已停止", "${containers.size} ${if (containers.size == 1) "container" else "containers"}")
    }
    val fabExpanded by remember(gridState) { derivedStateOf { gridState.firstVisibleItemIndex == 0 } }
    Page(
        title = L.z("容器", "Containers"),
        back = null,
        subtitle = subtitle,
        large = true,
        actions = {
            IconButton(onClick = onDownload, shapes = IconButtonDefaults.shapes()) {
                Sign(R.drawable.ic_download, L.z("在线下载", "Download online"))
            }
        },
        fab = {
            if (containers.isNotEmpty()) {
                SmallExtendedFloatingActionButton(
                    text = { Text(L.z("新建容器", "New")) },
                    icon = { Sign(R.drawable.ic_add) },
                    onClick = onCreate,
                    expanded = fabExpanded,
                )
            }
        },
    ) { p ->
        LazyVerticalGrid(
            GridCells.Adaptive(340.dp),
            Modifier.fillMaxSize(),
            gridState,
            PaddingValues(16.dp, p.calculateTopPadding() + 8.dp, 16.dp, p.calculateBottomPadding() + FabClearance),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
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
                        val h = ButtonDefaults.MediumContainerHeight
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onCreate,
                                modifier = Modifier.padding(top = 12.dp).heightIn(h),
                                shapes = ButtonDefaults.shapesFor(h),
                                contentPadding = ButtonDefaults.contentPaddingFor(h),
                            ) {
                                Sign(R.drawable.ic_add, modifier = Modifier.size(ButtonDefaults.iconSizeFor(h)))
                                Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(h)))
                                Text(L.z("新建容器", "New container"))
                            }
                            FilledTonalButton(
                                onClick = onDownload,
                                modifier = Modifier.heightIn(h),
                                shapes = ButtonDefaults.shapesFor(h),
                                contentPadding = ButtonDefaults.contentPaddingFor(h),
                            ) {
                                Sign(R.drawable.ic_download, modifier = Modifier.size(ButtonDefaults.iconSizeFor(h)))
                                Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(h)))
                                Text(L.z("在线下载", "Download online"))
                            }
                        }
                    }
                }
            }
            items(containers, key = { it.id }) { c ->
                DeviceCard(
                    c = c,
                    state = states[c.id] ?: RuntimeState(),
                    modifier = Modifier.animateItem(),
                    open = { onOpen(c) },
                    start = { onStart(c) },
                    stop = { onStop(c) },
                    show = { onShow(c) },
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
    val s = MaterialTheme.colorScheme
    val m = MaterialTheme.motionScheme
    val back by animateColorAsState(
        targetValue = when {
            active -> s.primaryContainer
            failed -> s.errorContainer
            else -> s.surfaceBright
        },
        animationSpec = m.slowEffectsSpec(),
        label = "card background",
    )
    val fore by animateColorAsState(
        targetValue = when {
            active -> s.onPrimaryContainer
            failed -> s.onErrorContainer
            else -> s.onSurface
        },
        animationSpec = m.slowEffectsSpec(),
        label = "card foreground",
    )
    val spatial = m.defaultSpatialSpec<IntSize>()
    val fade = m.defaultEffectsSpec<Float>()
    val version = c.semver?.trim()?.takeIf { it.isNotEmpty() }?.let { "v$it" }
    val progress = if (state.busy && state.stage != Stage.STOPPING) {
        "${(state.fraction.coerceIn(0f, 1f) * 100).toInt()}% "
    } else ""
    val below = listOfNotNull(progress + stageText(state.stage), version).joinToString(" · ")
    val reason = state.errorZh?.let { L.z(it, state.errorEn ?: it) } ?: state.errorEn
    Card(
        onClick = open,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(36.dp),
        colors = CardDefaults.cardColors(containerColor = back, contentColor = fore),
    ) {
        Column(Modifier.padding(24.dp), Arrangement.spacedBy(20.dp)) {
            Head(c.name, below, { Face(faceKind(c), active, 64.dp) })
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
                        style = MaterialTheme.typography.bodyMedium,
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
                Row(Modifier.fillMaxWidth()) {
                    Measure(L.z("形态", "Edition"), c.edition)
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
    Column(Modifier.weight(1f)) {
        Text(value, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            name,
            style = MaterialTheme.typography.labelMedium,
            color = LocalContentColor.current.copy(alpha = 0.8f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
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
    val h = ButtonDefaults.MediumContainerHeight
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            failed -> {
                Button(
                    onClick = start,
                    shapes = ButtonDefaults.shapesFor(h),
                    modifier = Modifier.weight(1f).heightIn(h),
                    contentPadding = ButtonDefaults.contentPaddingFor(h),
                ) {
                    Sign(R.drawable.ic_refresh, modifier = Modifier.size(ButtonDefaults.iconSizeFor(h)))
                    Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(h)))
                    Text(L.z("重试", "Try again"))
                }
                FilledTonalButton(
                    onClick = stop,
                    shapes = ButtonDefaults.shapesFor(h),
                    modifier = Modifier.heightIn(h),
                    contentPadding = ButtonDefaults.contentPaddingFor(h),
                ) {
                    Sign(R.drawable.ic_power_settings_new, modifier = Modifier.size(ButtonDefaults.iconSizeFor(h)))
                    Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(h)))
                    Text(L.z("关闭", "Reset"))
                }
            }
            active -> {
                Button(
                    onClick = show,
                    enabled = state.stage != Stage.STOPPING,
                    shapes = ButtonDefaults.shapesFor(h),
                    modifier = Modifier.weight(1f).heightIn(h),
                    contentPadding = ButtonDefaults.contentPaddingFor(h),
                ) {
                    Sign(R.drawable.ic_open_in_full, modifier = Modifier.size(ButtonDefaults.iconSizeFor(h)))
                    Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(h)))
                    Text(L.z("显示", "Show"))
                }
                FilledTonalButton(
                    onClick = stop,
                    shapes = ButtonDefaults.shapesFor(h),
                    modifier = Modifier.heightIn(h),
                    contentPadding = ButtonDefaults.contentPaddingFor(h),
                ) {
                    Sign(R.drawable.ic_power_settings_new, modifier = Modifier.size(ButtonDefaults.iconSizeFor(h)))
                    Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(h)))
                    Text(if (state.stage == Stage.STOPPING) L.z("强制停止", "Force") else L.z("关闭", "Off"))
                }
            }
            else -> {
                Button(
                    onClick = start,
                    shapes = ButtonDefaults.shapesFor(h),
                    modifier = Modifier.weight(1f).heightIn(h),
                    contentPadding = ButtonDefaults.contentPaddingFor(h),
                ) {
                    Sign(R.drawable.ic_play_arrow, modifier = Modifier.size(ButtonDefaults.iconSizeFor(h)))
                    Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(h)))
                    Text(L.z("启动", "Start"))
                }
                if (onOpen != null) {
                    FilledTonalButton(
                        onClick = onOpen,
                        shapes = ButtonDefaults.shapesFor(h),
                        modifier = Modifier.heightIn(h),
                        contentPadding = ButtonDefaults.contentPaddingFor(h),
                    ) {
                        Sign(R.drawable.ic_open_in_full, modifier = Modifier.size(ButtonDefaults.iconSizeFor(h)))
                    }
                }
            }
        }
    }
}
