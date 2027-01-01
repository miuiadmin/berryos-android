package com.berry.osandroid.ui

import android.Manifest
import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import com.berry.osandroid.engine.RfbClient
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.min
import kotlin.math.roundToInt
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.berry.osandroid.data.Container
import com.berry.osandroid.data.ContainerStore
import com.berry.osandroid.data.formatDateTime
import com.berry.osandroid.engine.BerryEngine
import com.berry.osandroid.engine.RuntimeState
import com.berry.osandroid.engine.Stage
import java.util.Locale

@Composable
fun DevicePage(
    c: Container,
    engine: BerryEngine,
    store: ContainerStore,
    onBack: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    initialPage: String = "",
) {
    val ctx = LocalContext.current
    var sub by remember(c.id, initialPage) { mutableStateOf(initialPage) }
    var confirmDelete by remember { mutableStateOf(false) }
    val states by engine.states.collectAsState()
    val state = states[c.id] ?: RuntimeState()
    val active = state.stage == Stage.VERIFYING || state.stage == Stage.PREPARING || state.stage == Stage.STARTING || state.stage == Stage.RUNNING || state.stage == Stage.STOPPING
    val failed = state.stage == Stage.FAILED

    if (confirmDelete) {
        SureDialog(
            title = L.z("删除“${c.name}”？", "Delete “${c.name}”?"),
            text = L.z("容器及其镜像文件（${formatBytes(c.sizeBytes)}）会从设备上删除，无法恢复。", "The container and its image file (${formatBytes(c.sizeBytes)}) are removed from the device. This cannot be undone."),
            yes = L.z("删除", "Delete"),
            danger = true,
            close = { confirmDelete = false },
            done = {
                engine.forget(c.id)
                store.remove(c.id)
                onBack()
            },
        )
    }

    when (sub) {
        "logs" -> LogsPage(c, state, onBack = { sub = "" })
        "storage" -> StoragePage(c, engine, onBack = { sub = "" }, onDelete = { confirmDelete = true })
        "about" -> AboutPage(c, engine, onBack = { sub = "" })
        "live" -> LivePage(c, state, onBack = { sub = "" }, onStart = onStart, onStop = onStop)
        else -> {
            BackHandler(onBack = onBack)
            Page(
                title = c.name,
                back = onBack,
                subtitle = listOf("v" + (c.semver ?: "?"), c.abi, c.edition).joinToString(" · "),
            ) { pad ->
                PageColumn(pad) {
                    StatusCard(
                        c = c,
                        state = state,
                        active = active,
                        failed = failed,
                        onStart = onStart,
                        onStop = onStop,
                        onShow = { if (state.stage == Stage.RUNNING) sub = "live" else onStart() },
                    )

                    // --- runtime configuration ---
                    Group(title = L.z("性能与配置", "Performance and configuration")) {
                        Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceBright) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    GlyphIcon(Glyph.Memory, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(Modifier.width(14.dp))
                                    Text(L.z("内存", "Memory"), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                    Text("${c.ramMiB} MiB", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                }
                                Slider(
                                    value = c.ramMiB.toFloat(),
                                    onValueChange = { v ->
                                        val m = ((v / 256f).toInt() * 256).coerceIn(512, 6144)
                                        store.update(c.id) { it.copy(ramMiB = m) }
                                    },
                                    enabled = !active,
                                    valueRange = 512f..6144f,
                                )
                            }
                        }
                        Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceBright) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    GlyphIcon(Glyph.Cpu, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(Modifier.width(14.dp))
                                    Text(L.z("处理器核心", "CPU cores"), style = MaterialTheme.typography.titleMedium)
                                }
                                CoresChoice(c.cpus, enabled = !active) { n ->
                                    store.update(c.id) { it.copy(cpus = n) }
                                }
                            }
                        }
                        InfoRow(Glyph.Bolt, L.z("加速方式", "Acceleration"), L.z("QEMU TCG（软件模拟）", "QEMU TCG (software emulation)"))
                    }

                    Group(title = L.z("网络", "Network")) {
                        KitRow(
                            title = L.z("用户态网络", "User-mode networking"),
                            subtitle = L.z("QEMU slirp · 无需 root 权限", "QEMU slirp · no root needed"),
                            icon = Glyph.Wifi,
                            trailing = {
                                Switch(
                                    checked = c.netUser,
                                    enabled = !active,
                                    onCheckedChange = { v -> store.update(c.id) { it.copy(netUser = v) } },
                                )
                            },
                        )
                    }

                    DevicePermissionsGroup()

                    Group(title = L.z("容器", "Container")) {
                        KitRow(L.z("运行日志", "Logs"), icon = Glyph.Logs, subtitle = L.z("${state.log.size} 行 · 引擎步骤与输出", "${state.log.size} lines · engine steps and output"), onClick = { sub = "logs" })
                        KitRow(L.z("文件与存储", "Files and storage"), icon = Glyph.Storage, subtitle = "${c.fileName} · ${formatBytes(c.sizeBytes)}", onClick = { sub = "storage" })
                        KitRow(L.z("关于此容器", "About this container"), icon = Glyph.Info, subtitle = L.z("版本、构建标识与引擎状态", "Version, build stamp and engine status"), onClick = { sub = "about" })
                        KitRow(
                            L.z("删除容器", "Delete container"),
                            icon = Glyph.Delete,
                            subtitle = L.z("同时删除设备上的镜像文件", "Also removes the image from this device"),
                            danger = true,
                            enabled = !active,
                            onClick = { confirmDelete = true },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusCard(
    c: Container,
    state: RuntimeState,
    active: Boolean,
    failed: Boolean,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onShow: () -> Unit,
) {
    val s = MaterialTheme.colorScheme
    val back = when {
        active -> s.primaryContainer
        failed -> s.errorContainer
        else -> s.surfaceBright
    }
    val fore = when {
        active -> s.onPrimaryContainer
        failed -> s.onErrorContainer
        else -> s.onSurface
    }
    val below = buildString {
        append(stageText(state.stage))
        when {
            state.stage == Stage.RUNNING && state.startedAt != null -> append(" · ").append(L.z("已运行", "up")).append(" ").append(elapsed(state.startedAt))
            state.busy -> append(" · ${(state.fraction * 100).toInt()}%")
            else -> append(" · v").append(c.semver ?: "?")
        }
    }
    Surface(Modifier.fillMaxWidth(), RoundedCornerShape(36.dp), color = back, contentColor = fore) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Head(
                title = stageText(state.stage),
                below = below,
                circle = { Art(if (c.abi == "x86_64") Glyph.Cpu else Glyph.Phone, 64.dp, on = active) },
            )
            AnimatedVisibility(active) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    StageBar(state)
                    if (state.steps.isNotEmpty()) StepList(state.steps)
                }
            }
            if (state.steps.isNotEmpty() && (failed || state.stage == Stage.OFF)) {
                StepList(state.steps)
            }
            if (failed && state.errorZh != null) {
                Text(
                    L.z(state.errorZh, state.errorEn ?: state.errorZh),
                    style = MaterialTheme.typography.bodyMedium,
                    color = fore.copy(alpha = 0.9f),
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        Button(onClick = onShow, enabled = state.stage == Stage.RUNNING, shapes = ButtonDefaults.shapes(), modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                            GlyphIcon(Glyph.Open, iconSize = 20.dp); Spacer(Modifier.width(8.dp)); Text(L.z("显示", "Show"))
                        }
                        FilledTonalButton(onClick = onStop, shapes = ButtonDefaults.shapes(), modifier = Modifier.heightIn(min = 52.dp)) {
                            GlyphIcon(Glyph.Stop, iconSize = 18.dp); Spacer(Modifier.width(6.dp)); Text(L.z("停止", "Stop"))
                        }
                    }
                    else -> {
                        Button(onClick = onStart, shapes = ButtonDefaults.shapes(), modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                            GlyphIcon(Glyph.Play, iconSize = 20.dp); Spacer(Modifier.width(8.dp)); Text(L.z("启动", "Start"))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CoresChoice(now: Int, enabled: Boolean, onChange: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(1, 2, 4).forEach { n ->
            FilterChip(selected = now == n, onClick = { onChange(n) }, enabled = enabled, label = { Text("$n") })
        }
    }
}

@Composable
private fun DevicePermissionsGroup() {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { tick++ }
    val perms = listOf(
        Triple(Manifest.permission.CAMERA, Glyph.Camera, L.z("摄像头", "Camera") to "Camera"),
        Triple(Manifest.permission.RECORD_AUDIO, Glyph.Mic, L.z("麦克风", "Microphone") to "Microphone"),
        Triple(Manifest.permission.ACCESS_FINE_LOCATION, Glyph.Location, L.z("位置", "Location") to "Location"),
    )
    Group(
        title = L.z("设备接口权限", "Device permissions"),
        note = L.z(
            "引擎接入后，QEMU 会通过 Android Camera2 / AudioRecord / Location 桥接把这些设备交给镜像里的 BerryOS 驱动；当前先由应用请求 Android 权限。",
            "Once the engine is bundled, QEMU bridges these through Android Camera2 / AudioRecord / Location to guest drivers; for now the app requests the Android permissions.",
        ),
    ) {
        perms.forEach { (perm, glyph, names) ->
            val ok = ctx.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED && tick >= 0
            KitRow(
                title = L.z(names.first, names.second),
                icon = glyph,
                subtitle = if (ok) L.z("已授权", "Granted") else L.z("点击请求 Android 权限", "Tap to request the Android permission"),
                onClick = if (ok) null else { { launcher.launch(arrayOf(perm)) } },
                trailing = {
                    Pill(
                        if (ok) L.z("已授权", "Granted") else L.z("未授权", "Not granted"),
                        if (ok) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        if (ok) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
            )
        }
    }
}

@Composable
private fun LogsPage(c: Container, state: RuntimeState, onBack: () -> Unit) {
    val ctx = LocalContext.current
    BackHandler(onBack = onBack)
    Page(title = L.z("日志", "Logs"), back = onBack, subtitle = c.name) { pad ->
        PageColumn(pad) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill(stageText(state.stage), MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                Spacer(Modifier.weight(1f))
                if (state.log.isNotEmpty()) {
                    TextButton(onClick = {
                        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("BerryOS log", state.log.joinToString("\n")))
                    }) { Text(L.z("复制全部", "Copy all")) }
                }
            }
            if (state.log.isEmpty()) {
                NothingCard(
                    Glyph.Logs,
                    L.z("还没有日志", "No log yet"),
                    L.z("按下“启动”后，校验步骤、设备检查与引擎命令行都会记录在这里。", "Start the container and the verification steps, device checks and engine command line appear here."),
                )
            } else {
                Surface(Modifier.fillMaxWidth(), RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceBright) {
                    SelectionContainer {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            state.log.forEach { line ->
                                Text(
                                    line,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StoragePage(c: Container, engine: BerryEngine, onBack: () -> Unit, onDelete: () -> Unit) {
    BackHandler(onBack = onBack)
    Page(title = L.z("文件与存储", "Files and storage"), back = onBack, subtitle = c.name) { pad ->
        PageColumn(pad) {
            Group(title = L.z("镜像", "Image")) {
                InfoRow(Glyph.Image, L.z("文件", "File"), c.fileName)
                InfoRow(Glyph.Storage, L.z("路径", "Path"), c.imagePath)
                InfoRow(Glyph.Memory, L.z("大小", "Size"), formatBytes(c.sizeBytes))
                InfoRow(Glyph.Info, L.z("版本", "Version"), "v${c.semver ?: "?"} · level ${c.level ?: "?"}")
                InfoRow(Glyph.Bolt, L.z("构建标识", "Build stamp"), c.ident ?: "unknown")
                InfoRow(Glyph.Shield, "SHA-256", c.sha256)
            }
            Group(
                title = L.z("引擎目录", "Engine files"),
                note = L.z(
                    "引擎与固件位于 files/berryos/engine（libs / firmware / share），串口日志位于 files/berryos/logs/${c.id}.serial.log。",
                    "Engine payload lives in files/berryos/engine (libs / firmware / share); the serial log is files/berryos/logs/${c.id}.serial.log.",
                ),
            ) {
                InfoRow(Glyph.Terminal, L.z("引擎二进制", "Engine binary"), engine.engineBinaryName(c))
                InfoRow(Glyph.Check, L.z("打包状态", "Bundled"), if (engine.engineBundled(c)) L.z("已打包", "yes") else L.z("未打包", "no"))
            }
            KitRow(
                L.z("删除容器与镜像", "Delete container and image"),
                icon = Glyph.Delete,
                subtitle = L.z("此操作不可撤销", "This cannot be undone"),
                danger = true,
                onClick = onDelete,
            )
        }
    }
}

@Composable
private fun AboutPage(c: Container, engine: BerryEngine, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    Page(title = L.z("关于此容器", "About this container"), back = onBack, subtitle = c.name) { pad ->
        PageColumn(pad) {
            Surface(Modifier.fillMaxWidth(), RoundedCornerShape(36.dp), color = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer) {
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Head(
                        title = "BerryOS v${c.semver ?: "?"}",
                        below = listOf(c.edition, c.abi, formatBytes(c.sizeBytes)).joinToString(" · "),
                        circle = { Art(Glyph.Layers, 64.dp, on = true) },
                    )
                    Text(
                        L.z(
                            "此容器由导入的原始磁盘镜像创建；镜像内的版本与构建标识来自根文件系统里的 .berryver 烙印。",
                            "This container was created from an imported raw disk image; its version and build stamp come from the .berryver file inside the rootfs.",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            Group(title = L.z("容器信息", "Container")) {
                InfoRow(Glyph.Phone, L.z("名称", "Name"), c.name)
                InfoRow(Glyph.Info, L.z("版本", "Version"), "v${c.semver ?: "?"}")
                InfoRow(Glyph.Cpu, L.z("架构", "Arch"), c.abi)
                InfoRow(Glyph.Layers, L.z("版本形态", "Edition"), c.edition)
                InfoRow(Glyph.Bolt, L.z("平台等级", "Platform level"), c.level?.toString() ?: "unknown")
                InfoRow(Glyph.Bolt, L.z("构建标识", "Build stamp"), c.ident ?: "unknown")
                InfoRow(Glyph.Memory, L.z("内存配置", "Memory"), "${c.ramMiB} MiB")
                InfoRow(Glyph.Cpu, L.z("处理器核心", "CPU cores"), "${c.cpus}")
                InfoRow(Glyph.Speed, L.z("加速方式", "Acceleration"), "QEMU TCG")
                InfoRow(Glyph.Logs, L.z("创建时间", "Created"), formatDateTime(c.createdAt))
                InfoRow(Glyph.Play, L.z("最近启动", "Last started"), c.lastStartedAt?.let { formatDateTime(it) } ?: "—")
            }
            Group(title = L.z("运行环境", "Runtime")) {
                InfoRow(Glyph.Check, L.z("启动引擎", "Boot engine"), if (engine.engineBundled(c)) L.z("已打包", "bundled") else L.z("未打包（下一里程碑）", "not bundled (next milestone)"))
                InfoRow(Glyph.Shield, L.z("权限模型", "Permissions"), L.z("应用内权限 + 设备桥接", "App permissions + device bridges"))
                InfoRow(Glyph.Info, L.z("应用版本", "App version"), "BerryOS Android 0.1.0")
                InfoRow(Glyph.Cpu, L.z("Android / 设备", "Android / device"), "${Build.VERSION.RELEASE} · ${Build.SUPPORTED_ABIS.firstOrNull() ?: "?"}")
            }
        }
    }
}

@Composable
private fun LivePage(
    c: Container,
    state: RuntimeState,
    onBack: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val running = state.stage == Stage.RUNNING
    val port = state.vncDisplay
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (running && port != null) {
            LiveScreen(c, port, onBack, onStop)
        } else {
            Column(
                Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                GlyphIcon(Glyph.Eye, tint = Color.White.copy(alpha = 0.7f), iconSize = 56.dp)
                Spacer(Modifier.height(16.dp))
                Text(
                    if (state.stage == Stage.FAILED) L.z("容器未启动", "Container is not running") else L.z("画面尚未就绪", "No picture yet"),
                    color = Color.White,
                    style = MaterialTheme.typography.headlineSmallEmphasized,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    L.z(
                        "全屏显示需要容器处于运行中。启动引擎后，这里通过本机 VNC 实时显示 BerryOS 画面，触摸直接注入 virtio-tablet，软键盘注入 virtio-keyboard。",
                        "The full-screen view needs a running container. Once the engine runs this shows the live BerryOS picture over loopback VNC; touch maps to virtio-tablet and the soft keys to virtio-keyboard.",
                    ),
                    color = Color.White.copy(alpha = 0.72f),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                Spacer(Modifier.height(20.dp))
                if (state.errorZh != null && state.stage == Stage.FAILED) {
                    Text(
                        L.z(state.errorZh, state.errorEn ?: state.errorZh),
                        color = Color(0xFFFFDAD6),
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                    Spacer(Modifier.height(16.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (state.stage == Stage.OFF || state.stage == Stage.FAILED) {
                        Button(onClick = onStart, shapes = ButtonDefaults.shapes()) { Text(L.z("启动", "Start")) }
                    }
                    FilledTonalButton(onClick = onBack, shapes = ButtonDefaults.shapes()) { Text(L.z("返回", "Back")) }
                }
            }
        }
    }
}

@Composable
private fun LiveScreen(c: Container, port: Int, onBack: () -> Unit, onStop: () -> Unit) {
    var retry by remember { mutableIntStateOf(0) }
    val rfb = remember(c.id, port, retry) { RfbClient("127.0.0.1", port).also { it.start() } }
    DisposableEffect(rfb) { onDispose { rfb.stop() } }

    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var tick by remember { mutableLongStateOf(0L) }
    var showKb by remember { mutableStateOf(false) }
    var kbText by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("connecting") }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(rfb) {
        var lastGen = 0L
        while (isActive) {
            val sz = rfb.currentSize()
            if (sz != null) {
                val (w, h) = sz
                var bmp = bitmap
                if (bmp == null || bmp.width != w || bmp.height != h) {
                    bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    bitmap = bmp
                }
                val g = rfb.copyIfDirty(bmp, lastGen)
                if (g != lastGen) {
                    lastGen = g
                    tick = g
                }
            }
            status = when {
                rfb.lastError != null && !rfb.connected -> "error"
                rfb.connected -> "live"
                else -> "connecting"
            }
            delay(33)
        }
    }

    LaunchedEffect(showKb) {
        if (showKb) runCatching { focusRequester.requestFocus() }
    }

    val frameTick = tick
    val bmp = bitmap
    val bw = bmp?.width ?: 0
    val bh = bmp?.height ?: 0

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (bmp != null && bw > 0 && bh > 0) {
            Canvas(
                Modifier
                    .fillMaxSize()
                    .pointerInput(rfb, bw, bh) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            fun map(p: Offset): Pair<Int, Int> {
                                val scale = min(size.width.toFloat() / bw, size.height.toFloat() / bh)
                                val dw = bw * scale
                                val dh = bh * scale
                                val ox = (size.width - dw) / 2f
                                val oy = (size.height - dh) / 2f
                                val fx = ((p.x - ox) / scale).roundToInt().coerceIn(0, bw - 1)
                                val fy = ((p.y - oy) / scale).roundToInt().coerceIn(0, bh - 1)
                                return fx to fy
                            }
                            var (fx, fy) = map(down.position)
                            rfb.pointer(1, fx, fy)
                            down.consume()
                            while (true) {
                                val ev = awaitPointerEvent()
                                val change = ev.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    val (ux, uy) = map(change.position)
                                    rfb.pointer(0, ux, uy)
                                    change.consume()
                                    break
                                }
                                val (nx, ny) = map(change.position)
                                if (nx != fx || ny != fy) {
                                    fx = nx
                                    fy = ny
                                    rfb.pointer(1, fx, fy)
                                }
                                change.consume()
                            }
                        }
                    },
            ) {
                if (frameTick >= 0 && bmp != null) {
                    val scale = min(size.width / bw, size.height / bh)
                    val dw = bw * scale
                    val dh = bh * scale
                    val ox = (size.width - dw) / 2f
                    val oy = (size.height - dh) / 2f
                    drawImage(
                        image = bmp.asImageBitmap(),
                        srcOffset = IntOffset.Zero,
                        srcSize = IntSize(bw, bh),
                        dstOffset = IntOffset(ox.roundToInt(), oy.roundToInt()),
                        dstSize = IntSize(dw.roundToInt(), dh.roundToInt()),
                        filterQuality = FilterQuality.Low,
                    )
                }
            }
        }

        if (status == "connecting") {
            Text(
                L.z("正在连接画面…", "Connecting to the picture…"),
                color = Color.White.copy(alpha = 0.85f),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.align(Alignment.Center),
            )
        }
        if (status == "error") {
            Column(
                Modifier.align(Alignment.Center).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GlyphIcon(Glyph.Warning, tint = Color(0xFFFFDAD6), iconSize = 48.dp)
                Text(L.z("画面连接失败", "VNC connection failed"), color = Color.White, style = MaterialTheme.typography.titleLarge)
                Text(rfb.lastError ?: "", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                Spacer(Modifier.height(4.dp))
                Button(onClick = { retry++ }, shapes = ButtonDefaults.shapes()) { Text(L.z("重试", "Retry")) }
            }
        }

        // Top overlay: back, resolution hint, stop
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilledTonalIconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) { GlyphIcon(Glyph.Back) }
            if (status == "live") {
                Pill("${bw}×${bh}", Color.Black.copy(alpha = 0.55f), Color.White)
                if (c.ramMiB > 0) Pill("${c.ramMiB} MiB", Color.Black.copy(alpha = 0.55f), Color.White.copy(alpha = 0.85f))
            }
            Spacer(Modifier.weight(1f))
            FilledTonalIconButton(onClick = onStop, shapes = IconButtonDefaults.shapes()) { GlyphIcon(Glyph.Stop, iconSize = 20.dp) }
        }

        // Bottom overlay: soft keys and keyboard toggle
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(8.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (showKb) {
                Surface(
                    Modifier.fillMaxWidth(),
                    RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            BasicTextField(
                                value = kbText,
                                onValueChange = { new ->
                                    val old = kbText
                                    if (new.length > old.length) {
                                        for (i in old.length until new.length) {
                                            val ks = RfbClient.keysymFor(new[i])
                                            if (ks != 0) rfb.typeKey(ks)
                                        }
                                    } else if (new.length < old.length) {
                                        repeat(old.length - new.length) { rfb.typeKey(RfbClient.KEY_BACKSPACE) }
                                    }
                                    kbText = new
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(focusRequester)
                                    .background(MaterialTheme.colorScheme.surfaceBright, RoundedCornerShape(12.dp))
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                singleLine = true,
                                textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp),
                                decorationBox = { inner ->
                                    Box {
                                        if (kbText.isEmpty()) {
                                            Text(
                                                L.z("键盘输入发送到 BerryOS…", "Type to send keys to BerryOS…"),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontSize = 16.sp,
                                            )
                                        }
                                        inner()
                                    }
                                },
                            )
                            TextButton(onClick = {
                                rfb.typeKey(RfbClient.KEY_BACKSPACE)
                                if (kbText.isNotEmpty()) kbText = kbText.dropLast(1)
                            }) { Text("⌫", fontSize = 20.sp) }
                            TextButton(onClick = {
                                rfb.typeKey(RfbClient.KEY_RETURN)
                                kbText = ""
                            }) { Text("⏎", fontSize = 20.sp) }
                            TextButton(onClick = { rfb.typeKey(RfbClient.KEY_ESCAPE) }) { Text("Esc") }
                        }
                    }
                }
            }
            FilledTonalIconButton(onClick = { showKb = !showKb }, shapes = IconButtonDefaults.shapes()) {
                GlyphIcon(if (showKb) Glyph.Close else Glyph.Terminal, iconSize = 20.dp)
            }
        }
    }
}

private fun elapsed(since: Long): String {
    val total = ((System.currentTimeMillis() - since) / 1000).coerceAtLeast(0)
    val m = total / 60
    val s = total % 60
    return String.format(Locale.US, "%d:%02d", m, s)
}