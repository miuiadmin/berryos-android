package com.berry.osandroid.ui

import android.Manifest
import android.app.ActivityManager
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.os.StatFs
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.berry.osandroid.R
import com.berry.osandroid.data.Container
import com.berry.osandroid.data.ContainerStore
import com.berry.osandroid.data.DataDisk
import com.berry.osandroid.data.DisplayModes
import com.berry.osandroid.data.formatDateTime
import com.berry.osandroid.engine.BerryEngine
import com.berry.osandroid.engine.RfbClient
import com.berry.osandroid.engine.RuntimeState
import com.berry.osandroid.engine.Stage
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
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
    var rename by remember { mutableStateOf(false) }
    val states by engine.states.collectAsState()
    val state = states[c.id] ?: RuntimeState()
    val active = state.stage == Stage.VERIFYING || state.stage == Stage.PREPARING || state.stage == Stage.STARTING || state.stage == Stage.RUNNING || state.stage == Stage.STOPPING
    val failed = state.stage == Stage.FAILED
    var displayRestarting by remember(c.id) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val applyDisplay: (String) -> Unit = { v ->
        val updated = store.update(c.id) { it.copy(displayMode = v) }
        if (updated != null && active && !displayRestarting) {
            displayRestarting = true
            scope.launch {
                engine.stop(c.id)
                var waited = 0
                while (waited < 15_000) {
                    val st = engine.stateOf(c.id).stage
                    if (st == Stage.OFF || st == Stage.FAILED) break
                    delay(120)
                    waited += 120
                }
                if (engine.stateOf(c.id).stage == Stage.OFF) {
                    engine.start(updated)
                    store.update(c.id) { it.copy(lastStartedAt = System.currentTimeMillis()) }
                }
                displayRestarting = false
            }
        }
    }

    if (rename) {
        Ask(
            title = L.z("重命名", "Rename"),
            value = c.name,
            hint = L.z("容器名称", "Container name"),
            check = { v ->
                if (v.isBlank() || v.length > 40) L.z("名称需为 1–40 个字符", "Use 1–40 characters") else null
            },
            close = { rename = false },
        ) { v ->
            rename = false
            store.update(c.id) { it.copy(name = v) }
        }
    }

    if (gone) {
        Sure(
            L.z("删除 ${c.name}？", "Delete ${c.name}?"),
            L.z(
                "容器及其桌面数据盘会被删除，无法恢复；镜像（${formatBytes(c.sizeBytes)}）仍保留在镜像库中，可以再次创建容器。",
                "The container and its data disk are removed and cannot be restored; the image (${formatBytes(c.sizeBytes)}) stays in the image library and can be used again.",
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

    var menu by remember(c.id) { mutableStateOf(false) }
    if (menu) {
        PrismSheet(
            onDismiss = { menu = false },
            title = c.name,
            subtitle = L.z("容器操作 · 向下拖动关闭", "Container actions · swipe down to dismiss"),
        ) {
            PrismButton(
                L.z("重命名", "Rename"),
                { menu = false; rename = true },
                Modifier.fillMaxWidth(),
                kind = PrismButtonKind.TONAL,
                icon = R.drawable.ic_edit,
                height = 48.dp,
            )
            Spacer(Modifier.size(8.dp))
            PrismButton(
                L.z("删除容器", "Delete container"),
                { menu = false; gone = true },
                Modifier.fillMaxWidth(),
                kind = PrismButtonKind.DESTRUCTIVE,
                icon = R.drawable.ic_delete,
                enabled = !active,
                height = 48.dp,
            )
            Spacer(Modifier.size(8.dp))
            PrismButton(
                L.z("取消", "Cancel"),
                { menu = false },
                Modifier.fillMaxWidth(),
                kind = PrismButtonKind.PLAIN,
                height = 44.dp,
            )
        }
    }
    PrismPageTransition(
        targetState = sub,
        isForward = { init, target -> init.isEmpty() && target.isNotEmpty() },
        stateKey = { "device:${c.id}/$it" },
        label = "device-sub",
    ) { pageKey ->
    when (pageKey) {
        "perf" -> PerfPage(
            c, store, active,
            onBack = { sub = "" },
            onDisplayChange = applyDisplay,
            displayRestarting = displayRestarting,
        )
        "net" -> PerfPage(c, store, active, section = "net", onBack = { sub = "" })
        "perms" -> DevicePermPage(c, onBack = { sub = "" })
        "logs" -> LogsPage(c, state, onBack = { sub = "" })
        "storage" -> StoragePage(c, engine, active, onBack = { sub = "" }, onDelete = { gone = true })
        "about" -> AboutPage(c, engine, onBack = { sub = "" })
        "live" -> LivePage(c, state, onBack = { sub = "" }, onStart = onStart, onStop = onStop)
        else -> {
            BackHandler(onBack = onBack)
            val s = Prism.colors
            val back by animateColorAsState(
                when {
                    active -> s.primaryContainer
                    failed -> s.errorContainer
                    else -> s.card
                },
                tween(220),
                label = "status",
            )
            val fore by animateColorAsState(
                when {
                    active -> s.onPrimaryContainer
                    failed -> s.onErrorContainer
                    else -> s.text
                },
                tween(220),
                label = "status foreground",
            )
            val reason = state.errorZh?.let { L.z(it, state.errorEn ?: it) } ?: state.errorEn
            var uptimeTick by remember(state.startedAt) { mutableLongStateOf(0L) }
            LaunchedEffect(state.stage, state.startedAt) {
                while (state.stage == Stage.RUNNING && state.startedAt != null) {
                    delay(1000)
                    uptimeTick++
                }
            }
            val ignoredTick = uptimeTick
            val below = buildString {
                when {
                    state.stage == Stage.RUNNING && state.startedAt != null -> {
                        append(L.z("已运行 ", "up "))
                        append(elapsed(state.startedAt + (ignoredTick * 0L)))
                    }
                    state.busy && state.stage != Stage.STOPPING -> append(L.z("进度 ${(state.fraction * 100).toInt()}%", "Progress ${(state.fraction * 100).toInt()}%"))
                    state.stage == Stage.STOPPING -> append(L.z("正在安全关闭引擎", "Shutting down engine"))
                    failed -> append("v").append(c.semver ?: "?")
                    else -> append("v").append(c.semver ?: "?")
                }
            }
            val perms = rememberDevicePerms(active)
            Page(
                title = c.name,
                back = onBack,
                subtitle = listOf("v" + (c.semver ?: "?"), c.abi, c.edition).joinToString(" · "),
                actions = {
                    PrismBarButton(
                        R.drawable.ic_more_vert,
                        L.z("更多", "More"),
                        { menu = true },
                    )
                },
            ) { pad ->
                PageColumn(pad) {
                    PrismCard(
                        Modifier.fillMaxWidth(),
                        shape = PrismShapes.card,
                        color = back,
                        contentColor = fore,
                        padding = PaddingValues(16.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Head(stageText(state.stage), below, { Face(faceKind(c), active, 52.dp) })
                            val showSteps = state.steps.isNotEmpty() && (state.busy || failed)
                            AnimatedVisibility(showSteps) {
                                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                    if (state.busy) StageBar(state.stage, state)
                                    StepList(state.steps, state)
                                }
                            }
                            if (failed && reason != null) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    Arrangement.spacedBy(10.dp),
                                    Alignment.Top,
                                ) {
                                    Sign(R.drawable.ic_error, null, Modifier.size(20.dp))
                                    Text(
                                        reason,
                                        Modifier.weight(1f),
                                        style = PrismType.bodyMediumEmphasized,
                                        color = fore.copy(alpha = 0.9f),
                                        maxLines = 6,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            PowerButtons(
                                state = state,
                                active = active,
                                failed = failed,
                                start = onStart,
                                stop = onStop,
                                show = { sub = "live" },
                                onOpen = null,
                            )
                        }
                    }
                    Group(
                        note = L.z(
                            "配置保存在本机；容器运行中时部分页面只读或禁用。",
                            "Settings stay on this device; some pages are read-only or disabled while the container runs.",
                        ),
                    ) {
                        page(R.drawable.ic_speed, L.z("性能与配置", "Performance"), "${c.ramMiB} MiB · ${c.cpus} ${L.z("核", "cores")} · ${DisplayModes.label(c.displayMode)}") { sub = "perf" }
                        page(R.drawable.ic_wifi, L.z("网络", "Network"), if (c.netUser) L.z("用户态网络 · 开", "User-mode networking · on") else L.z("离线", "Offline")) { sub = "net" }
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
}

@Composable
private fun PerfPage(
    c: Container,
    store: ContainerStore,
    active: Boolean,
    section: String = "perf",
    onBack: () -> Unit,
    onDisplayChange: (String) -> Unit = { v -> store.update(c.id) { it.copy(displayMode = v) } },
    displayRestarting: Boolean = false,
) {
    BackHandler(onBack = onBack)
    val net = section == "net"
    Page(if (net) L.z("网络", "Network") else L.z("性能与配置", "Performance"), onBack, c.name) { pad ->
        PageColumn(pad) {
            if (active) {
                Notice(
                    R.drawable.ic_info,
                    if (net) {
                        L.z("运行中不能改网络，先停止容器。", "Stop the container before changing network settings.")
                    } else {
                        L.z(
                            "分辨率修改会自动重启容器生效；内存、核心与网络需先停止容器。",
                            "Resolution changes restart the container automatically; stop it to change memory, cores or network.",
                        )
                    },
                )
            }
            if (displayRestarting) {
                Notice(
                    R.drawable.ic_screen_rotation,
                    L.z("正在按新分辨率重启容器…", "Restarting the container with the new resolution…"),
                )
            }
            if (!net) {
                Group(L.z("资源", "Resources")) {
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
                ResolutionGroup(
                    current = c.displayMode,
                    enabled = !displayRestarting,
                    onChange = onDisplayChange,
                )
            }
            Group(L.z("网络", "Network")) {
                switch(
                    R.drawable.ic_wifi, L.z("用户态网络", "User-mode networking"),
                    L.z("QEMU slirp · 无需 root", "QEMU slirp · no root needed"),
                    c.netUser, enabled = !active,
                ) { v -> store.update(c.id) { it.copy(netUser = v) } }
            }
            if (!net) {
                Group(L.z("引擎", "Engine")) {
                    info(R.drawable.ic_bolt, L.z("加速方式", "Acceleration"), "QEMU TCG")
                    info(R.drawable.ic_layers, L.z("引擎版本", "Engine"), "QEMU 11.1.4")
                    info(R.drawable.ic_storage, L.z("桌面数据盘", "Data disk"), if (c.abi == "x86_64") "—" else "16 MiB FAT16")
                }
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

private fun granted(ctx: Context, permission: String): Boolean =
    ctx.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

@Composable
private fun rememberDevicePerms(tick: Any): DevicePerms {
    val ctx = LocalContext.current
    val notes = if (Build.VERSION.SDK_INT >= 33) {
        granted(ctx, Manifest.permission.POST_NOTIFICATIONS)
    } else {
        ctx.getSystemService(NotificationManager::class.java)?.areNotificationsEnabled() ?: true
    }
    val cam = granted(ctx, Manifest.permission.CAMERA)
    val mic = granted(ctx, Manifest.permission.RECORD_AUDIO)
    val loc = granted(ctx, Manifest.permission.ACCESS_FINE_LOCATION)
    return remember(tick, notes, cam, mic, loc) { DevicePerms(notes, cam && mic, loc) }
}

@Composable
private fun DevicePermPage(c: Container, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { tick++ }
    val settingsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { tick++ }
    val perms = rememberDevicePerms(tick)
    val cam = remember(tick) { granted(ctx, Manifest.permission.CAMERA) }
    val mic = remember(tick) { granted(ctx, Manifest.permission.RECORD_AUDIO) }
    val camMicBelow = when {
        perms.cameraMic -> L.z("已授权", "Granted")
        cam || mic -> L.z("部分已授权 · 点击补全", "Partly granted · tap to complete")
        else -> L.z("点击请求 Android 权限", "Tap to request Android permission")
    }
    Page(L.z("设备权限", "Device permissions"), onBack, c.name) { pad ->
        PageColumn(pad) {
            Group(
                L.z("Android 运行时权限", "Android runtime permissions"),
                L.z(
                    "这些是 Android 运行时权限；摄像头/麦克风/位置真正交给镜像里的 BerryOS 应用还需要引擎设备桥接与 guest 驱动（阶段 2）。",
                    "These are Android runtime permissions; passing camera/mic/location into guest BerryOS apps still needs the engine bridges and guest drivers (phase 2).",
                ),
            ) {
                tap(
                    R.drawable.ic_notifications, L.z("通知", "Notifications"),
                    if (perms.notes) L.z("已授权 · 前台服务运行状态显示在通知栏", "Granted · shows the foreground service status") else L.z("点击请求 Android 权限", "Tap to request Android permission"),
                    end = { Mark(perms.notes) },
                    onClick = {
                        if (Build.VERSION.SDK_INT >= 33) {
                            launcher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                        } else {
                            openNotificationSettings(ctx, settingsLauncher)
                        }
                    },
                )
                tap(
                    R.drawable.ic_camera, L.z("摄像头与麦克风", "Camera and microphone"),
                    camMicBelow,
                    end = { Mark(perms.cameraMic) },
                    onClick = { launcher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)) },
                )
                tap(
                    R.drawable.ic_wifi, L.z("位置", "Location"),
                    if (perms.location) L.z("已授权 · 位置与 Wi-Fi 名称", "Granted · location and Wi-Fi name") else L.z("点击请求 Android 权限", "Tap to request Android permission"),
                    end = { Mark(perms.location) },
                    onClick = { launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) },
                )
            }
        }
    }
}

private val logStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 16.sp)

@Composable
private fun LogLine(line: String) {
    val s = Prism.colors
    val lower = line.lowercase(Locale.US)
    val color = when {
        "failed" in lower || "error" in lower || "missing" in lower || "失败" in line || "丢失" in line || "不足" in line -> s.error
        " $ " in line || "engine running" in line || "image ok" in line -> s.primary
        line.startsWith("qemu:") -> s.secondaryText
        else -> s.text
    }
    Text(line, style = logStyle, color = color)
}

@Composable
private fun LogsPage(c: Container, state: RuntimeState, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var copiedMsg by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(copiedMsg) { if (copiedMsg != null) { delay(1800); copiedMsg = null } }
    val list = rememberLazyListState()
    var end by remember { mutableStateOf(true) }
    val log = state.log
    LaunchedEffect(list.isScrollInProgress) { if (!list.isScrollInProgress) end = !list.canScrollForward }
    LaunchedEffect(log.size) { if (end && log.isNotEmpty()) list.scrollToItem(log.size - 1) }
    Page(
        title = L.z("日志", "Logs"),
        back = onBack,
        subtitle = c.name,
        actions = {
            if (log.isNotEmpty()) {
                PrismBarButton(
                    R.drawable.ic_content_copy,
                    L.z("复制全部", "Copy all"),
                    {
                        val text = log.joinToString("\n").takeLast(200_000)
                        (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                            .setPrimaryClip(ClipData.newPlainText("BerryOS log", text))
                        copiedMsg = L.z("已复制 ${log.size} 行日志", "Copied ${log.size} log lines")
                    },
                )
            }
        },
        bottom = {
            copiedMsg?.let {
                PrismNotice(R.drawable.ic_check_circle, it, modifier = Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp))
            }
        },
        fab = {
            if (log.isNotEmpty() && !end) {
                PrismIconButton(
                    R.drawable.ic_expand_more,
                    L.z("跳到最新", "Jump to latest"),
                    { scope.launch { if (log.isNotEmpty()) list.animateScrollToItem(log.size - 1) } },
                    modifier = Modifier.prismOuterShadow(CircleShape, blurRadius = 14.dp, offsetY = 4.dp, alpha = 0.16f),
                    tint = Prism.colors.onPrimary,
                    background = Prism.colors.primary,
                    size = 48.dp,
                )
            }
        },
    ) { pad ->
        if (log.isEmpty()) {
            PageColumn(pad) {
                Nothing(
                    R.drawable.ic_description,
                    L.z("还没有日志", "No log yet"),
                    L.z("启动容器后，校验步骤、QEMU 命令行、引擎输出与串口日志都会出现在这里。", "Start the container and the steps, QEMU command line, engine output and serial log appear here."),
                )
            }
        } else {
            Column(Modifier.fillMaxSize().padding(top = pad.calculateTopPadding()).imePadding()) {
                Text(
                    if (end) {
                        L.z("${log.size} 行 · 新日志自动滚动到最新", "${log.size} lines · new output scrolls to the latest")
                    } else {
                        L.z("${log.size} 行 · 已暂停跟随，点右下角跳到最新", "${log.size} lines · following paused, tap the button to jump to the latest")
                    },
                    Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 8.dp),
                    style = PrismType.footnote,
                    color = Prism.colors.secondaryText,
                )
                Box(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = pad.calculateBottomPadding() + 12.dp)
                        .clip(PrismShapes.card)
                        .background(Prism.colors.card),
                ) {
                    SelectionContainer {
                        LazyColumn(
                            state = list,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            items(log.size) { i -> LogLine(log[i]) }
                        }
                    }
                }
            }
        }
    }
}

private fun hostStorage(ctx: Context): Pair<Long, Long> {
    val sf = StatFs(ctx.filesDir.absolutePath)
    return sf.totalBytes to sf.availableBytes
}

private fun hostMemory(ctx: Context): Pair<Long, Long> {
    val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val mi = ActivityManager.MemoryInfo()
    am.getMemoryInfo(mi)
    return mi.totalMem to mi.availMem
}

@Composable
private fun StoragePage(c: Container, engine: BerryEngine, active: Boolean, onBack: () -> Unit, onDelete: () -> Unit) {
    BackHandler(onBack = onBack)
    val ctx = LocalContext.current
    val disk = remember { hostStorage(ctx) }
    Page(L.z("文件与存储", "Files and storage"), onBack, c.name) { pad ->
        PageColumn(pad) {
            Group(L.z("镜像", "Image")) {
                info(R.drawable.ic_folder, L.z("文件", "File"), c.fileName)
                info(R.drawable.ic_storage, L.z("路径", "Path"), c.imagePath)
                info(R.drawable.ic_memory, L.z("大小", "Size"), formatBytes(c.sizeBytes))
                info(R.drawable.ic_info, L.z("版本", "Version"), "v${c.semver ?: "?"} · ${L.z("等级", "level")} ${c.level ?: "?"}")
                info(R.drawable.ic_bolt, L.z("构建标识", "Build stamp"), c.ident ?: L.z("未知", "unknown"))
                info(R.drawable.ic_lock, "SHA-256", c.sha256)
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
            if (c.abi != "x86_64") {
                val dataFile = remember(c.id) { DataDisk.fileFor(ctx, c.id) }
                var diskTick by remember { mutableIntStateOf(0) }
                val exists = remember(c.id, diskTick) { dataFile.isFile }
                var askReset by remember { mutableStateOf(false) }
                if (askReset) {
                    Sure(
                        L.z("重置桌面数据盘？", "Reset the desktop data disk?"),
                        L.z(
                            "上面的桌面布局和容器里保存的用户数据会被清空，下次启动时自动重建 16 MiB FAT16 数据盘。",
                            "Desktop layout and user data on the disk are erased; a fresh 16 MiB FAT16 disk is created on next start.",
                        ),
                        L.z("重置", "Reset"),
                        danger = true,
                        close = { askReset = false },
                    ) {
                        dataFile.delete()
                        diskTick++
                        askReset = false
                    }
                }
                Group(
                    L.z("桌面数据盘", "Desktop data disk"),
                    L.z("launcher 需要它接收输入与保存布局；随容器持久化。", "The launcher needs it for input and layout; persists with the container."),
                ) {
                    info(
                        R.drawable.ic_storage, L.z("状态", "Status"),
                        if (exists) L.z("${formatBytes(dataFile.length())} · 已创建", "${formatBytes(dataFile.length())} · present")
                        else L.z("下次启动时创建", "created on next start"),
                    )
                    tap(
                        R.drawable.ic_refresh, L.z("重置桌面数据盘", "Reset data disk"),
                        if (active) L.z("容器运行中，先停止再重置", "Stop the container before resetting") else L.z("清空桌面布局与容器内用户数据", "Erase desktop layout and user data"),
                        enabled = !active, danger = true, onClick = { askReset = true },
                    )
                }
            }
            Group(L.z("宿主机", "Host device")) {
                info(R.drawable.ic_storage, L.z("可用空间", "Free space"), "${formatBytes(disk.second)} / ${formatBytes(disk.first)}")
            }
            Group(L.z("危险操作", "Danger zone")) {
                tap(
                    R.drawable.ic_delete, L.z("删除容器", "Delete container"),
                    if (active) L.z("容器运行中，先停止再删除", "Stop the container before deleting") else L.z("镜像会保留在镜像库，可在镜像页单独删除", "The image stays in the library and can be deleted there"),
                    enabled = !active, danger = true, onClick = onDelete,
                )
            }
        }
    }
}

@Composable
private fun AboutPage(c: Container, engine: BerryEngine, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val ctx = LocalContext.current
    val mem = remember { hostMemory(ctx) }
    val disk = remember { hostStorage(ctx) }
    Page(L.z("关于此容器", "About this container"), onBack, c.name) { pad ->
        PageColumn(pad) {
            PrismCard(
                Modifier.fillMaxWidth(),
                shape = PrismShapes.group,
                color = Prism.colors.primaryContainer,
                contentColor = Prism.colors.onPrimaryContainer,
                padding = PaddingValues(16.dp),
            ) {
                Head(
                    "BerryOS v${c.semver ?: "?"}",
                    listOf(c.edition, c.abi, formatBytes(c.sizeBytes)).joinToString(" · "),
                    { Art(R.drawable.ic_layers, 52.dp, true) },
                )
            }
            Group(L.z("容器", "Container")) {
                info(R.drawable.ic_phone_android, L.z("名称", "Name"), c.name)
                info(R.drawable.ic_info, L.z("版本", "Version"), "v${c.semver ?: "?"}")
                info(R.drawable.ic_layers, L.z("架构与形态", "Arch & edition"), "${c.abi} · ${c.edition}")
                info(R.drawable.ic_bolt, L.z("平台等级", "Platform level"), c.level?.toString() ?: L.z("未知", "unknown"))
                info(R.drawable.ic_badge, L.z("构建标识", "Build stamp"), c.ident ?: L.z("未知", "unknown"))
                info(R.drawable.ic_memory, L.z("内存配置", "Memory"), "${c.ramMiB} MiB")
                info(R.drawable.ic_tune, L.z("处理器核心", "CPU cores"), "${c.cpus}")
                info(R.drawable.ic_screen_rotation, L.z("分辨率", "Resolution"), DisplayModes.summary(c.displayMode))
                info(R.drawable.ic_speed, L.z("加速方式", "Acceleration"), "QEMU TCG")
                info(R.drawable.ic_description, L.z("创建时间", "Created"), formatDateTime(c.createdAt))
                info(R.drawable.ic_play_arrow, L.z("最近启动", "Last started"), c.lastStartedAt?.let { formatDateTime(it) } ?: "—")
            }
            Group(L.z("运行环境", "Runtime")) {
                info(R.drawable.ic_check_circle, L.z("启动引擎", "Boot engine"), if (engine.engineBundled(c)) L.z("已打包 · QEMU 11.1.4", "bundled · QEMU 11.1.4") else L.z("未打包", "not bundled"))
                info(R.drawable.ic_lock, L.z("权限模型", "Permissions"), L.z("应用内权限 + 设备桥接", "App permissions + device bridges"))
                info(R.drawable.ic_info, L.z("应用版本", "App version"), "BerryOS Android ${appVersionName(ctx)}")
            }
            Group(L.z("宿主机", "Host device")) {
                info(R.drawable.ic_memory, L.z("可用内存", "Free memory"), "${formatBytes(mem.second)} / ${formatBytes(mem.first)}")
                info(R.drawable.ic_storage, L.z("可用存储", "Free storage"), "${formatBytes(disk.second)} / ${formatBytes(disk.first)}")
                info(R.drawable.ic_phone_android, L.z("Android / 设备", "Android / device"), "${Build.VERSION.RELEASE} · ${Build.SUPPORTED_ABIS.firstOrNull() ?: "?"}")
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
                val preparing = state.busy || (running && port == null)
                if (preparing) {
                    val s = Prism.colors
                    PrismCard(
                        Modifier.fillMaxWidth(),
                        shape = PrismShapes.group,
                        color = s.primaryContainer,
                        contentColor = s.onPrimaryContainer,
                        padding = PaddingValues(16.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                            Head(
                                stageText(state.stage),
                                L.z("画面就绪后自动显示", "The picture appears as soon as it is ready"),
                                { Ring(state.fraction, 64.dp) },
                            )
                            StageBar(state.stage, state)
                            if (state.steps.isNotEmpty()) StepList(state.steps, state)
                            PrismButton(
                                if (state.stage == Stage.STOPPING) L.z("强制停止", "Force") else L.z("停止", "Stop"),
                                onStop,
                                Modifier.fillMaxWidth(),
                                kind = PrismButtonKind.TONAL,
                                icon = R.drawable.ic_power_settings_new,
                            )
                        }
                    }
                } else {
                    val failed = state.stage == Stage.FAILED
                    Nothing(
                        R.drawable.ic_visibility,
                        L.z("画面尚未就绪", "No picture yet"),
                        L.z(
                            "全屏显示需要容器处于运行中。启动后这里通过本机 VNC 实时显示 BerryOS 画面，触摸注入 virtio-tablet，软键盘注入 virtio-keyboard。",
                            "The full-screen view needs a running container. Once started this shows the live BerryOS picture over loopback VNC; touch maps to virtio-tablet and the soft keys to virtio-keyboard.",
                        ),
                    ) {
                        PrismButton(
                            if (failed) L.z("重试", "Try again") else L.z("启动", "Start"),
                            onStart,
                            Modifier.fillMaxWidth(),
                            kind = PrismButtonKind.FILLED,
                            icon = if (failed) R.drawable.ic_refresh else R.drawable.ic_play_arrow,
                            height = 48.dp,
                        )
                    }
                    if (failed && state.errorZh != null) {
                        Notice(R.drawable.ic_error, L.z(state.errorZh, state.errorEn ?: state.errorZh), true)
                    }
                }
            }
        }
    }
}

/** A round floating control over the live picture, dark enough to stay legible on any frame. */
@Composable
private fun LiveButton(icon: Int, label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(48.dp)
            .prismInteractiveSurface(
                shape = CircleShape,
                backgroundColor = Color.Black.copy(alpha = 0.50f),
                look = PrismPressLook.ELASTIC,
                borderWidth = 0.75.dp,
                borderColor = Color.White.copy(alpha = 0.20f),
                maxElasticGrowth = 10.dp,
                haptic = PrismHaptic.NONE,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Sign(icon, label, Modifier.size(24.dp), Color.White)
    }
}

@Composable
private fun LiveScreen(c: Container, port: Int, onBack: () -> Unit, onStop: () -> Unit) {
    var retry by remember { mutableIntStateOf(0) }
    var confirmStop by remember { mutableStateOf(false) }
    val rfb = remember(c.id, port, retry) { RfbClient("127.0.0.1", port).also { it.start() } }
    DisposableEffect(rfb) { onDispose { rfb.stop() } }

    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var tick by remember { mutableLongStateOf(0L) }
    var showKb by remember { mutableStateOf(false) }
    var kbText by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("connecting") }
    var fps by remember { mutableIntStateOf(0) }
    var landscape by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val context = LocalContext.current
    val activity = context as? android.app.Activity
    val originalOrientation = remember { activity?.requestedOrientation ?: android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
    DisposableEffect(Unit) {
        val controller = activity?.window?.insetsController
        runCatching {
            controller?.systemBarsBehavior = android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(android.view.WindowInsets.Type.systemBars())
        }
        onDispose {
            runCatching { controller?.show(android.view.WindowInsets.Type.systemBars()) }
            runCatching {
                if (activity?.requestedOrientation != originalOrientation) {
                    activity?.requestedOrientation = originalOrientation
                }
            }
        }
    }
    val s = Prism.colors
    val fadeSpec = tween<Float>(200)
    val slideSpec = tween<IntOffset>(260)

    BackHandler(enabled = showKb) { showKb = false }
    LaunchedEffect(status) { if (status != "live") showKb = false }

    LaunchedEffect(rfb) {
        var lastGen = 0L
        var frames = 0
        var windowStart = System.currentTimeMillis()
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
                if (g != lastGen) { lastGen = g; tick = g; frames++ }
            }
            val nowMs = System.currentTimeMillis()
            if (nowMs - windowStart >= 1000) {
                fps = frames
                frames = 0
                windowStart = nowMs
            }
            status = when {
                rfb.lastError != null && !rfb.connected -> "error"
                rfb.connected -> "live"
                else -> "connecting"
            }
            // Poll cheaply; RfbClient copies only the dirty rectangles, so a short poll removes
            // an extra 33 ms display latency without burning CPU on unchanged frames.
            delay(8)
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
            Column(
                Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Busy(44.dp, Color.White)
                Text(
                    L.z("正在连接画面…", "Connecting…"),
                    color = Color.White.copy(alpha = 0.88f),
                    style = PrismType.titleMediumEmphasized,
                )
            }
        }
        if (status == "error") {
            PrismCard(
                Modifier.align(Alignment.Center).padding(24.dp).widthIn(max = 420.dp),
                shape = PrismShapes.card,
                color = s.errorContainer,
                contentColor = s.onErrorContainer,
                padding = PaddingValues(16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Head(
                        L.z("画面连接失败", "VNC connection failed"),
                        rfb.lastError ?: L.z("本机 VNC 服务没有应答", "The loopback VNC server did not answer"),
                        { Art(R.drawable.ic_warning, 52.dp, danger = true) },
                    )
                    OnwardButton(L.z("重试", "Retry"), icon = R.drawable.ic_refresh) { retry++ }
                }
            }
        }
        if (confirmStop) {
            Sure(
                title = L.z("停止容器？", "Stop container?"),
                text = L.z("立即关闭正在运行的「${c.name}」并退出画面。", "Shut down \"${c.name}\" and leave the live display."),
                yes = L.z("停止", "Stop"),
                danger = true,
                close = { confirmStop = false },
            ) { onStop() }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LiveButton(R.drawable.ic_arrow_back, L.z("返回", "Back"), onClick = onBack)
            Box(
                Modifier
                    .clip(PrismShapes.full)
                    .background(Color.Black.copy(alpha = 0.5f))
                    .border(0.75.dp, Color.White.copy(alpha = 0.18f), PrismShapes.full),
            ) {
                Row(
                    Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        Modifier.size(8.dp).background(
                            when (status) {
                                "live" -> s.success
                                "error" -> s.error
                                else -> Color.White.copy(alpha = 0.45f)
                            },
                            CircleShape,
                        ),
                    )
                    Text(
                        when {
                            status == "live" && bw > 0 -> {
                                val orient = if (bw >= bh) L.z("横屏", "landscape") else L.z("竖屏", "portrait")
                                val rate = if (fps > 0) " · $fps fps" else ""
                                "${bw}×${bh} · $orient$rate"
                            }
                            status == "error" -> L.z("连接失败", "Disconnected")
                            else -> L.z("正在连接", "Connecting")
                        },
                        style = PrismType.labelLargeEmphasized,
                        color = Color.White,
                        maxLines = 1,
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            LiveButton(R.drawable.ic_power_settings_new, L.z("停止", "Stop"), onClick = { confirmStop = true })
        }

        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AnimatedVisibility(
                visible = showKb && status == "live",
                enter = fadeIn(fadeSpec) + slideInVertically(slideSpec) { it / 2 },
                exit = fadeOut(fadeSpec) + slideOutVertically(slideSpec) { it / 2 },
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(PrismShapes.group)
                        .background(Color(0xFF1C1C1E).copy(alpha = 0.9f))
                        .border(1.dp, Color.White.copy(alpha = 0.16f), PrismShapes.group)
                        .padding(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(PrismShapes.md)
                                .background(Color.White.copy(alpha = 0.12f))
                                .padding(horizontal = 12.dp, vertical = 11.dp),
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
                                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                                singleLine = true,
                                textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
                                cursorBrush = SolidColor(Color.White),
                                decorationBox = { inner ->
                                    Box {
                                        if (kbText.isEmpty()) {
                                            Text(L.z("键盘输入发送到 BerryOS…", "Type to send keys…"), color = Color.White.copy(alpha = 0.55f), fontSize = 16.sp)
                                        }
                                        inner()
                                    }
                                },
                            )
                        }
                        PrismGlyphButton(
                            "⌫",
                            L.z("退格", "Backspace"),
                            {
                                rfb.typeKey(RfbClient.KEY_BACKSPACE)
                                if (kbText.isNotEmpty()) kbText = kbText.dropLast(1)
                            },
                            size = 42.dp,
                        )
                        PrismGlyphButton(
                            "⏎",
                            L.z("回车", "Return"),
                            {
                                rfb.typeKey(RfbClient.KEY_RETURN)
                                kbText = ""
                            },
                            size = 42.dp,
                        )
                        Box(
                            Modifier
                                .height(42.dp)
                                .prismInteractiveSurface(
                                    shape = PrismShapes.full,
                                    backgroundColor = Color.White.copy(alpha = 0.14f),
                                    look = PrismPressLook.ELASTIC,
                                    maxElasticGrowth = 8.dp,
                                    role = Role.Button,
                                    onClick = { rfb.typeKey(RfbClient.KEY_ESCAPE) },
                                )
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("Esc", style = PrismType.callout, color = Color.White)
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LiveButton(R.drawable.ic_screen_rotation, L.z("旋转", "Rotate")) {
                    landscape = !landscape
                    runCatching {
                        activity?.requestedOrientation = if (landscape) {
                            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                        } else {
                            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                        }
                    }
                }
                if (status == "live") {
                    LiveButton(
                        if (showKb) R.drawable.ic_close else R.drawable.ic_keyboard,
                        L.z("键盘", "Keyboard"),
                    ) { showKb = !showKb }
                }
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
