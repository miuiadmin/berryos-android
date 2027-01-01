package com.berry.osandroid.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.berry.osandroid.R
import com.berry.osandroid.data.Container
import com.berry.osandroid.data.ContainerStore
import com.berry.osandroid.data.formatDateTime
import com.berry.osandroid.engine.BerryEngine
import com.berry.osandroid.engine.RfbClient
import com.berry.osandroid.engine.RuntimeState
import com.berry.osandroid.engine.Stage
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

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
    var sub by remember(c.id, initialPage) { mutableStateOf(initialPage) }
    var gone by remember { mutableStateOf(false) }
    val states by engine.states.collectAsState()
    val state = states[c.id] ?: RuntimeState()
    val active = state.stage == Stage.VERIFYING || state.stage == Stage.PREPARING || state.stage == Stage.STARTING || state.stage == Stage.RUNNING || state.stage == Stage.STOPPING
    val failed = state.stage == Stage.FAILED

    if (gone) {
        Sure(
            L.z("删除 ${c.name}？", "Delete ${c.name}?"),
            L.z(
                "容器及其镜像文件（${formatBytes(c.sizeBytes)}）会从设备上删除，无法恢复。",
                "The container and its image file (${formatBytes(c.sizeBytes)}) are removed from this device. This cannot be undone.",
            ),
            L.z("删除", "Delete"),
            danger = true,
            close = { gone = false },
        ) {
            engine.forget(c.id)
            store.remove(c.id)
            onBack()
        }
    }

    when (sub) {
        "perf" -> PerfPage(c, store, active, onBack = { sub = "" })
        "perms" -> DevicePermPage(c, onBack = { sub = "" })
        "logs" -> LogsPage(c, state, onBack = { sub = "" })
        "storage" -> StoragePage(c, engine, onBack = { sub = "" }, onDelete = { gone = true })
        "about" -> AboutPage(c, engine, onBack = { sub = "" })
        "live" -> LivePage(c, state, onBack = { sub = "" }, onStart = onStart, onStop = onStop)
        else -> {
            BackHandler(onBack = onBack)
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
                if (state.busy) append("${(state.fraction * 100).toInt()}% ")
                when {
                    state.stage == Stage.RUNNING && state.startedAt != null -> {
                        append(L.z("已运行 ", "up "))
                        append(elapsed(state.startedAt))
                    }
                    state.busy || failed -> append(stageText(state.stage))
                    else -> append("v").append(c.semver ?: "?")
                }
            }
            val perms = rememberDevicePerms(active)
            Page(
                title = c.name,
                back = onBack,
                subtitle = listOf("v" + (c.semver ?: "?"), c.abi, c.edition).joinToString(" · "),
                actions = {
                    var menu by remember { mutableStateOf(false) }
                    IconButton({ menu = true }, shapes = IconButtonDefaults.shapes()) { Sign(R.drawable.ic_more_vert, L.z("更多", "More")) }
                    DropdownMenu(menu, { menu = false }, shape = MaterialTheme.shapes.large) {
                        DropdownMenuItem(
                            text = { Text(L.z("删除容器", "Delete container")) },
                            onClick = { menu = false; gone = true },
                            leadingIcon = { Sign(R.drawable.ic_delete) },
                            enabled = !active,
                        )
                    }
                },
            ) { pad ->
                PageColumn(pad) {
                    Surface(Modifier.fillMaxWidth(), RoundedCornerShape(36.dp), color = back, contentColor = fore) {
                        Column(Modifier.padding(24.dp), Arrangement.spacedBy(20.dp)) {
                            Head(stageText(state.stage), below, { Face(faceKind(c), active, 64.dp) })
                            val showSteps = state.steps.isNotEmpty() && (state.busy || failed || state.stage == Stage.OFF)
                            AnimatedVisibility(showSteps) {
                                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                    if (state.busy) StageBar(state.stage, state)
                                    StepList(state.steps, state)
                                }
                            }
                            if (failed && state.errorZh != null) {
                                Text(
                                    L.z(state.errorZh, state.errorEn ?: state.errorZh),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = fore.copy(alpha = 0.9f),
                                )
                            }
                            PowerButtons(
                                state = state,
                                active = active,
                                failed = failed,
                                start = onStart,
                                stop = onStop,
                                show = { if (state.stage == Stage.RUNNING) sub = "live" else onStart() },
                                onOpen = null,
                            )
                        }
                    }
                    Group {
                        page(R.drawable.ic_speed, L.z("性能与配置", "Performance"), "${c.ramMiB} MiB · ${c.cpus} ${L.z("核", "cores")} · TCG") { sub = "perf" }
                        page(R.drawable.ic_wifi, L.z("网络", "Network"), if (c.netUser) L.z("用户态网络 · 开", "User-mode networking · on") else L.z("离线", "Offline")) { sub = "perf" }
                        page(R.drawable.ic_camera, L.z("设备权限", "Device permissions"), perms.summary()) { sub = "perms" }
                        page(R.drawable.ic_description, L.z("日志", "Logs"), L.z("${state.log.size} 行 · 步骤与串口输出", "${state.log.size} lines · steps and serial")) { sub = "logs" }
                        page(R.drawable.ic_folder, L.z("文件与存储", "Files and storage"), "${c.fileName} · ${formatBytes(c.sizeBytes)}") { sub = "storage" }
                        page(R.drawable.ic_info, L.z("关于此容器", "About this container"), L.z("版本、构建标识与引擎状态", "Version, build stamp and engine")) { sub = "about" }
                    }
                }
            }
        }
    }
}

@Composable
private fun PerfPage(c: Container, store: ContainerStore, active: Boolean, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    Page(L.z("性能与配置", "Performance"), onBack, c.name) { pad ->
        PageColumn(pad) {
            Group {
                choice(
                    R.drawable.ic_memory, L.z("内存", "Memory"),
                    listOf(512 to "512 MiB", 1024 to "1 GiB", 2048 to "2 GiB", 4096 to "4 GiB"),
                    c.ramMiB, enabled = !active,
                ) { v -> store.update(c.id) { it.copy(ramMiB = v) } }
                choice(
                    R.drawable.ic_tune, L.z("处理器核心", "CPU cores"),
                    listOf(1 to "1", 2 to "2", 4 to "4"),
                    c.cpus, enabled = !active,
                ) { v -> store.update(c.id) { it.copy(cpus = v) } }
            }
            Group(L.z("网络", "Network")) {
                switch(
                    R.drawable.ic_wifi, L.z("用户态网络", "User-mode networking"),
                    L.z("QEMU slirp · 无需 root", "QEMU slirp · no root needed"),
                    c.netUser, enabled = !active,
                ) { v -> store.update(c.id) { it.copy(netUser = v) } }
            }
            Group(L.z("引擎", "Engine")) {
                info(R.drawable.ic_bolt, L.z("加速方式", "Acceleration"), "QEMU TCG")
                info(R.drawable.ic_layers, L.z("引擎版本", "Engine"), "QEMU 11.1.4")
                info(R.drawable.ic_storage, L.z("桌面数据盘", "Data disk"), if (c.abi == "x86_64") "—" else "16 MiB FAT16")
            }
            if (active) {
                Notice(R.drawable.ic_info, L.z("运行中不能改配置，先停止容器。", "Stop the container before changing these settings."))
            }
        }
    }
}

data class DevicePerms(val notes: Boolean, val cameraMic: Boolean, val location: Boolean) {
    fun summary(): String = buildList {
        add(L.z("通知", "Notifications") + if (notes) " ✓" else " ✗")
        add(L.z("相机/麦克风", "Camera/mic") + if (cameraMic) " ✓" else " ✗")
        add(L.z("位置", "Location") + if (location) " ✓" else " ✗")
    }.joinToString(" · ")
}

@Composable
private fun rememberDevicePerms(tick: Any): DevicePerms {
    val ctx = LocalContext.current
    val notes = if (Build.VERSION.SDK_INT >= 33) ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED else true
    val cam = ctx.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    val mic = ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    val loc = ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    return remember(tick, notes, cam, mic, loc) { DevicePerms(notes, cam && mic, loc) }
}

@Composable
private fun DevicePermPage(c: Container, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { tick++ }
    val perms = rememberDevicePerms(tick)
    Page(L.z("设备权限", "Device permissions"), onBack, c.name) { pad ->
        PageColumn(pad) {
            Group(
                note = L.z(
                    "这些是 Android 运行时权限；摄像头/麦克风/位置真正交给镜像里的 BerryOS 应用还需要引擎设备桥接与 guest 驱动（阶段 2）。",
                    "These are Android runtime permissions; passing camera/mic/location into guest BerryOS apps still needs the engine bridges and guest drivers (phase 2).",
                ),
            ) {
                tap(
                    R.drawable.ic_notifications, L.z("通知", "Notifications"),
                    if (perms.notes) L.z("已授权", "Granted") else L.z("点击请求 Android 权限", "Tap to request"),
                    end = { Mark(perms.notes) },
                    onClick = { launcher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS)) },
                )
                tap(
                    R.drawable.ic_camera, L.z("摄像头与麦克风", "Camera and microphone"),
                    if (perms.cameraMic) L.z("已授权", "Granted") else L.z("点击请求 Android 权限", "Tap to request"),
                    end = { Mark(perms.cameraMic) },
                    onClick = { launcher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)) },
                )
                tap(
                    R.drawable.ic_wifi, L.z("位置", "Location"),
                    if (perms.location) L.z("已授权", "Granted") else L.z("点击请求 Android 权限", "Tap to request"),
                    end = { Mark(perms.location) },
                    onClick = { launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) },
                )
            }
        }
    }
}

@Composable
private fun LogsPage(c: Container, state: RuntimeState, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val ctx = LocalContext.current
    Page(
        title = L.z("日志", "Logs"),
        back = onBack,
        subtitle = c.name,
        actions = {
            if (state.log.isNotEmpty()) {
                IconButton(
                    onClick = {
                        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("BerryOS log", state.log.joinToString("\n")))
                    },
                    shapes = IconButtonDefaults.shapes(),
                ) { Sign(R.drawable.ic_content_copy, L.z("复制全部", "Copy all")) }
            }
        },
    ) { pad ->
        PageColumn(pad) {
            if (state.log.isEmpty()) {
                Nothing(
                    R.drawable.ic_description,
                    L.z("还没有日志", "No log yet"),
                    L.z("启动容器后，校验步骤、QEMU 命令行、引擎输出与串口日志都会出现在这里。", "Start the container and the steps, QEMU command line, engine output and serial log appear here."),
                )
            } else {
                Surface(Modifier.fillMaxWidth(), RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceBright) {
                    SelectionContainer {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            state.log.forEach { line ->
                                Text(line, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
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
    Page(L.z("文件与存储", "Files and storage"), onBack, c.name) { pad ->
        PageColumn(pad) {
            Group(L.z("镜像", "Image")) {
                info(R.drawable.ic_folder, L.z("文件", "File"), c.fileName)
                info(R.drawable.ic_storage, L.z("路径", "Path"), c.imagePath)
                info(R.drawable.ic_memory, L.z("大小", "Size"), formatBytes(c.sizeBytes))
                info(R.drawable.ic_info, L.z("版本", "Version"), "v${c.semver ?: "?"} · level ${c.level ?: "?"}")
                info(R.drawable.ic_bolt, L.z("构建标识", "Build stamp"), c.ident ?: "unknown")
                info(R.drawable.ic_lock, "SHA-256", c.sha256)
                if (c.abi != "x86_64") info(R.drawable.ic_storage, L.z("桌面数据盘", "Data disk"), L.z("16 MiB FAT16 · 随容器持久化", "16 MiB FAT16 · persists with the container"))
            }
            Group(
                L.z("引擎文件", "Engine files"),
                L.z(
                    "引擎与固件位于 files/berryos/engine（libs / firmware / share），串口日志位于 files/berryos/logs/${c.id}.serial.log。",
                    "Engine payload lives in files/berryos/engine (libs / firmware / share); serial log: files/berryos/logs/${c.id}.serial.log.",
                ),
            ) {
                info(R.drawable.ic_terminal, L.z("引擎二进制", "Engine binary"), engine.engineBinaryName(c))
                info(R.drawable.ic_check_circle, L.z("打包状态", "Bundled"), if (engine.engineBundled(c)) L.z("已打包", "yes") else L.z("未打包", "no"))
            }
            Group {
                tap(
                    R.drawable.ic_delete, L.z("删除容器与镜像", "Delete container and image"),
                    L.z("此操作不可撤销", "This cannot be undone"),
                    danger = true, onClick = onDelete,
                )
            }
        }
    }
}

@Composable
private fun AboutPage(c: Container, engine: BerryEngine, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    Page(L.z("关于此容器", "About this container"), onBack, c.name) { pad ->
        PageColumn(pad) {
            Surface(Modifier.fillMaxWidth(), RoundedCornerShape(36.dp), MaterialTheme.colorScheme.primaryContainer) {
                Box(Modifier.padding(24.dp)) {
                    Head(
                        "BerryOS v${c.semver ?: "?"}",
                        listOf(c.edition, c.abi, formatBytes(c.sizeBytes)).joinToString(" · "),
                        { Art(R.drawable.ic_layers, 64.dp, true) },
                    )
                }
            }
            Group(L.z("容器", "Container")) {
                info(R.drawable.ic_phone_android, L.z("名称", "Name"), c.name)
                info(R.drawable.ic_info, L.z("版本", "Version"), "v${c.semver ?: "?"}")
                info(R.drawable.ic_layers, L.z("架构与形态", "Arch & edition"), "${c.abi} · ${c.edition}")
                info(R.drawable.ic_bolt, L.z("平台等级", "Platform level"), c.level?.toString() ?: "unknown")
                info(R.drawable.ic_badge, L.z("构建标识", "Build stamp"), c.ident ?: "unknown")
                info(R.drawable.ic_memory, L.z("内存配置", "Memory"), "${c.ramMiB} MiB")
                info(R.drawable.ic_tune, L.z("处理器核心", "CPU cores"), "${c.cpus}")
                info(R.drawable.ic_speed, L.z("加速方式", "Acceleration"), "QEMU TCG")
                info(R.drawable.ic_description, L.z("创建时间", "Created"), formatDateTime(c.createdAt))
                info(R.drawable.ic_play_arrow, L.z("最近启动", "Last started"), c.lastStartedAt?.let { formatDateTime(it) } ?: "—")
            }
            Group(L.z("运行环境", "Runtime")) {
                info(R.drawable.ic_check_circle, L.z("启动引擎", "Boot engine"), if (engine.engineBundled(c)) L.z("已打包 · QEMU 11.1.4", "bundled · QEMU 11.1.4") else L.z("未打包", "not bundled"))
                info(R.drawable.ic_lock, L.z("权限模型", "Permissions"), L.z("应用内权限 + 设备桥接", "App permissions + device bridges"))
                info(R.drawable.ic_info, L.z("应用版本", "App version"), "BerryOS Android 0.1.0")
                info(R.drawable.ic_memory, L.z("Android / 设备", "Android / device"), "${Build.VERSION.RELEASE} · ${Build.SUPPORTED_ABIS.firstOrNull() ?: "?"}")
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
    if (running && port != null) {
        LiveScreen(c, port, onBack, onStop)
    } else {
        Page(L.z("显示", "Show"), onBack, c.name) { pad ->
            PageColumn(pad) {
                Nothing(
                    R.drawable.ic_visibility,
                    L.z("画面尚未就绪", "No picture yet"),
                    L.z(
                        "全屏显示需要容器处于运行中。启动后这里通过本机 VNC 实时显示 BerryOS 画面，触摸注入 virtio-tablet，软键盘注入 virtio-keyboard。",
                        "The full-screen view needs a running container. Once started this shows the live BerryOS picture over loopback VNC; touch maps to virtio-tablet and the soft keys to virtio-keyboard.",
                    ),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val h = ButtonDefaults.MediumContainerHeight
                        if (state.stage == Stage.OFF || state.stage == Stage.FAILED) {
                            Button(onStart, shapes = ButtonDefaults.shapesFor(h), modifier = Modifier.weight(1f).heightIn(h), contentPadding = ButtonDefaults.contentPaddingFor(h)) {
                                Sign(R.drawable.ic_play_arrow); Spacer(Modifier.width(8.dp)); Text(L.z("启动", "Start"))
                            }
                        }
                        FilledTonalIconButton(onBack, shapes = IconButtonDefaults.shapes()) { Sign(R.drawable.ic_arrow_back) }
                    }
                }
                if (state.errorZh != null && state.stage == Stage.FAILED) {
                    Notice(R.drawable.ic_error, L.z(state.errorZh, state.errorEn ?: state.errorZh), true)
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
                if (g != lastGen) { lastGen = g; tick = g }
            }
            status = when {
                rfb.lastError != null && !rfb.connected -> "error"
                rfb.connected -> "live"
                else -> "connecting"
            }
            delay(33)
        }
    }

    LaunchedEffect(showKb) { if (showKb) runCatching { focusRequester.requestFocus() } }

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
                L.z("正在连接画面…", "Connecting…"),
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
                Sign(R.drawable.ic_warning, tint = Color(0xFFFFDAD6), modifier = Modifier.size(48.dp))
                Text(L.z("画面连接失败", "VNC connection failed"), color = Color.White, style = MaterialTheme.typography.titleLarge)
                Text(rfb.lastError ?: "", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                Spacer(Modifier.height(4.dp))
                Button(onClick = { retry++ }, shapes = ButtonDefaults.shapes()) { Text(L.z("重试", "Retry")) }
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilledTonalIconButton(onBack, shapes = IconButtonDefaults.shapes()) { Sign(R.drawable.ic_arrow_back, L.z("返回", "Back")) }
            if (status == "live") {
                Surface(shape = RoundedCornerShape(50), color = Color.Black.copy(alpha = 0.55f), contentColor = Color.White) {
                    Text("${bw}×${bh} · ${c.ramMiB} MiB", Modifier.padding(horizontal = 12.dp, vertical = 6.dp), style = MaterialTheme.typography.labelLarge)
                }
            }
            Spacer(Modifier.weight(1f))
            FilledTonalIconButton(onStop, shapes = IconButtonDefaults.shapes()) { Sign(R.drawable.ic_power_settings_new, L.z("停止", "Stop")) }
        }

        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().imePadding().padding(8.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (showKb) {
                Surface(Modifier.fillMaxWidth(), RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Row(
                        Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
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
                                        Text(L.z("键盘输入发送到 BerryOS…", "Type to send keys…"), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 16.sp)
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
            FilledTonalIconButton(onClick = { showKb = !showKb }, shapes = IconButtonDefaults.shapes()) {
                Sign(if (showKb) R.drawable.ic_close else R.drawable.ic_keyboard, L.z("键盘", "Keyboard"))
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