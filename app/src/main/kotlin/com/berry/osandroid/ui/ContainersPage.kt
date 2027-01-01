package com.berry.osandroid.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
    onSettings: () -> Unit,
    onStart: (Container) -> Unit,
    onStop: (Container) -> Unit,
    onShow: (Container) -> Unit,
    onLogs: (Container) -> Unit,
) {
    val gridState = rememberLazyGridState()
    val states by engine.states.collectAsState()
    val running = containers.count { (states[it.id]?.stage ?: Stage.OFF).let { s -> s != Stage.OFF && s != Stage.FAILED } }
    val subtitle = when {
        containers.isEmpty() -> L.z("在 Android 上运行 BerryOS 镜像", "Run BerryOS images on Android")
        running > 0 -> L.z("$running 个运行中 · 共 ${containers.size} 个容器", "$running running · ${containers.size} containers")
        else -> L.z("共 ${containers.size} 个容器", "${containers.size} ${if (containers.size == 1) "container" else "containers"}")
    }
    Page(
        title = L.z("容器", "Containers"),
        subtitle = subtitle,
        large = true,
        fab = {
            if (containers.isNotEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = onImport,
                    shape = RoundedCornerShape(24.dp),
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ) {
                    GlyphIcon(Glyph.Add)
                    Spacer(Modifier.width(10.dp))
                    Text(L.z("导入镜像", "Import image"), style = MaterialTheme.typography.titleMedium)
                }
            }
        },
        bottom = {
            ShortNavigationBar {
                ShortNavigationBarItem(true, {}, { GlyphIcon(Glyph.Layers) }, { Text(L.z("容器", "Containers")) })
                ShortNavigationBarItem(false, onSettings, { GlyphIcon(Glyph.Settings) }, { Text(L.z("设置", "Settings")) })
            }
        },
    ) { p ->
        LazyVerticalGrid(
            GridCells.Adaptive(340.dp),
            Modifier.fillMaxWidth(),
            gridState,
            PaddingValues(16.dp, p.calculateTopPadding() + 8.dp, 16.dp, p.calculateBottomPadding() + 112.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (containers.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    NothingCard(
                        Glyph.Phone,
                        L.z("还没有容器", "No container yet"),
                        L.z(
                            "导入一个 BerryOS 原始镜像（.img）开始：支持 ARM64 桌面版、核心版与 x86_64 版。镜像会在设备上校验并生成容器。",
                            "Import a BerryOS raw image (.img) to begin: ARM64 desktop, core and x86_64 editions are recognised. The image is verified on device and becomes a container.",
                        ),
                    ) {
                        OnwardButton(L.z("导入镜像", "Import image"), icon = Glyph.Add, onClick = onImport)
                    }
                }
            }
            items(containers, { it.id }) { c ->
                DeviceCard(
                    c = c,
                    state = states[c.id] ?: RuntimeState(),
                    onOpen = { onOpen(c) },
                    onStart = { onStart(c) },
                    onStop = { onStop(c) },
                    onShow = { onShow(c) },
                    onLogs = { onLogs(c) },
                )
            }
        }
    }
}

@Composable
private fun DeviceCard(
    c: Container,
    state: RuntimeState,
    onOpen: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onShow: () -> Unit,
    onLogs: () -> Unit,
) {
    val active = state.stage == Stage.VERIFYING || state.stage == Stage.PREPARING || state.stage == Stage.STARTING || state.stage == Stage.RUNNING || state.stage == Stage.STOPPING
    val failed = state.stage == Stage.FAILED
    val s = MaterialTheme.colorScheme
    val back by animateColorAsState(
        when {
            active -> s.primaryContainer
            failed -> s.errorContainer
            else -> s.surfaceBright
        },
        label = "card",
    )
    val fore = when {
        active -> s.onPrimaryContainer
        failed -> s.onErrorContainer
        else -> s.onSurface
    }
    val sub = buildString {
        append(stageText(state.stage))
        append(" · v").append(c.semver ?: "?")
        if (state.busy) append(" · ${(state.fraction * 100).toInt()}%")
    }
    Card(
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(36.dp),
        colors = CardDefaults.cardColors(containerColor = back, contentColor = fore),
    ) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Head(
                title = c.name,
                below = sub,
                circle = { Art(if (c.abi == "x86_64") Glyph.Cpu else Glyph.Phone, 64.dp, on = active) },
            )
            AnimatedVisibility(active) { StageBar(state) }
            if (failed && state.errorZh != null) {
                Text(
                    L.z(state.errorZh, state.errorEn ?: state.errorZh),
                    style = MaterialTheme.typography.bodyMedium,
                    color = fore.copy(alpha = 0.85f),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(Modifier.fillMaxWidth()) {
                Measure(L.z("版本形态", "Edition"), c.edition)
                Measure(L.z("架构", "Arch"), c.abi)
                Measure(L.z("内存", "RAM"), "${c.ramMiB} MiB")
            }
            PowerRow(
                state = state,
                active = active,
                failed = failed,
                onStart = onStart,
                onStop = onStop,
                onShow = onShow,
                onOpen = onOpen,
                onLogs = onLogs,
            )
        }
    }
}

@Composable
private fun RowScope.Measure(name: String, value: String) {
    Column(Modifier.weight(1f)) {
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(name, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
private fun PowerRow(
    state: RuntimeState,
    active: Boolean,
    failed: Boolean,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onShow: () -> Unit,
    onOpen: () -> Unit,
    onLogs: () -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        when {
            failed -> {
                Button(onClick = onStart, shapes = ButtonDefaults.shapes(), modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                    GlyphIcon(Glyph.Refresh, iconSize = 20.dp); Spacer(Modifier.width(8.dp)); Text(L.z("重试", "Try again"))
                }
                FilledTonalButton(onClick = onStop, shapes = ButtonDefaults.shapes(), modifier = Modifier.heightIn(min = 52.dp)) {
                    Text(L.z("关闭", "Reset"))
                }
            }
            active -> {
                Button(
                    onClick = onShow,
                    enabled = state.stage == Stage.RUNNING,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                ) { GlyphIcon(Glyph.Open, iconSize = 20.dp); Spacer(Modifier.width(8.dp)); Text(L.z("显示", "Show")) }
                FilledTonalButton(onClick = onStop, shapes = ButtonDefaults.shapes(), modifier = Modifier.heightIn(min = 52.dp)) {
                    GlyphIcon(Glyph.Stop, iconSize = 18.dp); Spacer(Modifier.width(6.dp)); Text(L.z("停止", "Stop"))
                }
            }
            else -> {
                Button(onClick = onStart, shapes = ButtonDefaults.shapes(), modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                    GlyphIcon(Glyph.Play, iconSize = 20.dp); Spacer(Modifier.width(8.dp)); Text(L.z("启动", "Start"))
                }
                FilledTonalButton(onClick = onOpen, shapes = ButtonDefaults.shapes(), modifier = Modifier.heightIn(min = 52.dp)) {
                    GlyphIcon(Glyph.Logs, iconSize = 18.dp)
                }
            }
        }
    }
}
