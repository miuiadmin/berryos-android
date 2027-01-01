package com.berry.osandroid.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.ui.unit.dp
import com.berry.osandroid.R
import com.berry.osandroid.data.Container
import com.berry.osandroid.engine.BerryEngine
import com.berry.osandroid.engine.RuntimeState
import com.berry.osandroid.engine.Stage

@Composable
fun ContainersPage(
    containers: List<Container>,
    engine: BerryEngine,
    onOpen: (Container) -> Unit,
    onImport: () -> Unit,
    onStart: (Container) -> Unit,
    onStop: (Container) -> Unit,
    onShow: (Container) -> Unit,
) {
    val states by engine.states.collectAsState()
    val gridState = rememberLazyGridState()
    val running = containers.count {
        val st = states[it.id]?.stage ?: Stage.OFF
        st != Stage.OFF && st != Stage.FAILED
    }
    val subtitle = when {
        containers.isEmpty() -> L.z("在 Android 上运行 BerryOS 镜像", "Run BerryOS images on Android")
        running > 0 -> L.z("$running 个运行中 · 共 ${containers.size} 个", "$running running · ${containers.size} total")
        else -> L.z("共 ${containers.size} 个容器", "${containers.size} ${if (containers.size == 1) "container" else "containers"}")
    }
    Page(
        title = L.z("容器", "Containers"),
        back = null,
        subtitle = subtitle,
        large = true,
        fab = {
            if (containers.isNotEmpty()) {
                SmallExtendedFloatingActionButton(
                    text = { Text(L.z("导入镜像", "Import")) },
                    icon = { Sign(R.drawable.ic_add) },
                    onClick = onImport,
                    expanded = remember { derivedStateOf { gridState.firstVisibleItemIndex == 0 } }.value,
                )
            }
        },
    ) { p ->
        LazyVerticalGrid(
            GridCells.Adaptive(340.dp),
            Modifier.fillMaxSize(),
            gridState,
            PaddingValues(16.dp, p.calculateTopPadding() + 8.dp, 16.dp, p.calculateBottomPadding() + 112.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (containers.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Nothing(
                        R.drawable.ic_phone_android,
                        L.z("还没有容器", "No container yet"),
                        L.z(
                            "一个容器就是一台装在手机里的 BerryOS。导入一个原始镜像（.img）开始：ARM64 桌面版、核心版和 x86_64 版都可以。",
                            "One container is one BerryOS inside your phone. Import a raw image (.img) to start: ARM64 desktop, core and x86_64 editions all work.",
                        ),
                    ) {
                        val h = ButtonDefaults.MediumContainerHeight
                        Button(
                            onClick = onImport,
                            modifier = Modifier.padding(top = 12.dp).heightIn(h),
                            shapes = ButtonDefaults.shapesFor(h),
                            contentPadding = ButtonDefaults.contentPaddingFor(h),
                        ) {
                            Sign(R.drawable.ic_add, modifier = Modifier.size(ButtonDefaults.iconSizeFor(h)))
                            Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(h)))
                            Text(L.z("导入镜像", "Import image"))
                        }
                    }
                }
            }
            items(containers, key = { it.id }) { c ->
                DeviceCard(
                    c = c,
                    state = states[c.id] ?: RuntimeState(),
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
) {
    val active = state.stage == Stage.VERIFYING || state.stage == Stage.PREPARING || state.stage == Stage.STARTING || state.stage == Stage.RUNNING || state.stage == Stage.STOPPING
    val failed = state.stage == Stage.FAILED
    val s = MaterialTheme.colorScheme
    val back by animateColorAsState(
        if (active) s.primaryContainer else if (failed) s.errorContainer else s.surfaceBright,
        MaterialTheme.motionScheme.slowEffectsSpec(),
        label = "card",
    )
    val fore = when {
        active -> s.onPrimaryContainer
        failed -> s.onErrorContainer
        else -> s.onSurface
    }
    val below = buildString {
        if (state.busy) append("${(state.fraction * 100).toInt()}% ")
        append(stageText(state.stage))
        append(" · v").append(c.semver ?: "?")
    }
    Card(
        onClick = open,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(36.dp),
        colors = CardDefaults.cardColors(containerColor = back, contentColor = fore),
    ) {
        Column(Modifier.padding(24.dp), Arrangement.spacedBy(20.dp)) {
            Head(c.name, below, { Face(faceKind(c), active, 64.dp) })
            AnimatedVisibility(state.busy) { StageBar(state.stage, state) }
            if (failed && state.errorZh != null) {
                Text(
                    L.z(state.errorZh, state.errorEn ?: state.errorZh),
                    style = MaterialTheme.typography.bodyMedium,
                    color = fore.copy(alpha = 0.85f),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            AnimatedVisibility(state.stage == Stage.RUNNING) {
                Row(Modifier.fillMaxWidth()) {
                    Measure(L.z("版本形态", "Edition"), c.edition)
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
        Text(name, style = MaterialTheme.typography.labelMedium, color = androidx.compose.material3.LocalContentColor.current.copy(alpha = 0.8f))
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
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        when {
            failed -> {
                Button(start, shapes = ButtonDefaults.shapesFor(h), modifier = Modifier.weight(1f).heightIn(h), contentPadding = ButtonDefaults.contentPaddingFor(h)) {
                    Sign(R.drawable.ic_refresh, modifier = Modifier.size(ButtonDefaults.iconSizeFor(h)))
                    Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(h)))
                    Text(L.z("重试", "Try again"))
                }
                FilledTonalButton(stop, shapes = ButtonDefaults.shapesFor(h), modifier = Modifier.heightIn(h), contentPadding = ButtonDefaults.contentPaddingFor(h)) {
                    Text(L.z("关闭", "Reset"))
                }
            }
            active -> {
                Button(show, enabled = state.stage == Stage.RUNNING, shapes = ButtonDefaults.shapesFor(h), modifier = Modifier.weight(1f).heightIn(h), contentPadding = ButtonDefaults.contentPaddingFor(h)) {
                    Sign(R.drawable.ic_open_in_full, modifier = Modifier.size(ButtonDefaults.iconSizeFor(h)))
                    Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(h)))
                    Text(L.z("显示", "Show"))
                }
                FilledTonalButton(stop, shapes = ButtonDefaults.shapesFor(h), modifier = Modifier.heightIn(h), contentPadding = ButtonDefaults.contentPaddingFor(h)) {
                    Sign(R.drawable.ic_power_settings_new, modifier = Modifier.size(ButtonDefaults.iconSizeFor(h)))
                    Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(h)))
                    Text(if (state.stage == Stage.STOPPING) L.z("强制停止", "Force") else L.z("关闭", "Off"))
                }
            }
            else -> {
                Button(start, shapes = ButtonDefaults.shapesFor(h), modifier = Modifier.weight(1f).heightIn(h), contentPadding = ButtonDefaults.contentPaddingFor(h)) {
                    Sign(R.drawable.ic_play_arrow, modifier = Modifier.size(ButtonDefaults.iconSizeFor(h)))
                    Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(h)))
                    Text(L.z("启动", "Start"))
                }
                if (onOpen != null) {
                    FilledTonalButton(onOpen, shapes = ButtonDefaults.shapesFor(h), modifier = Modifier.heightIn(h), contentPadding = ButtonDefaults.contentPaddingFor(h)) {
                        Sign(R.drawable.ic_open_in_full, modifier = Modifier.size(ButtonDefaults.iconSizeFor(h)))
                    }
                }
            }
        }
    }
}