package com.berry.osandroid.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.StatFs
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.berry.osandroid.R
import com.berry.osandroid.data.Container
import com.berry.osandroid.data.ContainerStore
import com.berry.osandroid.data.ImportProgress
import com.berry.osandroid.data.PendingImport
import com.berry.osandroid.data.defaultName
import com.berry.osandroid.data.guessEdition
import com.berry.osandroid.data.importImage
import com.berry.osandroid.engine.BerryEngine

private val IMPORT_STEPS = listOf("file", "contents", "config", "permissions", "name", "check")

@Composable
fun ImportSetupPage(
    uri: Uri,
    displayName: String,
    store: ContainerStore,
    engine: BerryEngine,
    onCancel: () -> Unit,
    onCreated: (Container) -> Unit,
) {
    val ctx = context()
    var pending by remember { mutableStateOf<PendingImport?>(null) }
    var progress by remember { mutableStateOf<ImportProgress?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(uri) {
        error = null
        runCatching { importImage(ctx, store, uri, displayName) { progress = it } }
            .onSuccess { pending = it; progress = null }
            .onFailure { error = it.message ?: it.javaClass.simpleName; progress = null }
    }

    val p = pending
    val report = p?.report
    val abi = report?.abi ?: "arm64"
    val edition = guessEdition(displayName, abi)
    val hint = defaultName(displayName)

    var name by remember { mutableStateOf(hint) }
    var ramMiB by remember { mutableIntStateOf(512) }
    var cpus by remember { mutableIntStateOf(2) }
    var netUser by remember { mutableStateOf(true) }
    var permTick by remember { mutableIntStateOf(0) }
    var step by remember { mutableIntStateOf(0) }
    val at = IMPORT_STEPS[step]

    val discardAndLeave = {
        p?.let { store.discardImage(it.file) }
        onCancel()
    }
    BackHandler { if (step > 0) step-- else discardAndLeave() }

    val valid = report?.valid == true
    val nextEnabled = when (at) {
        "file" -> p != null
        "contents" -> valid
        "name" -> name.isNotBlank()
        else -> true
    }
    val preview = Container(
        id = p?.id ?: "pending",
        name = name.ifBlank { hint },
        imagePath = p?.file?.absolutePath ?: "",
        fileName = p?.displayName ?: displayName,
        sizeBytes = report?.sizeBytes ?: 0L,
        sha256 = report?.sha256 ?: "",
        abi = abi,
        edition = edition,
        semver = report?.semver,
        ident = report?.ident,
        level = report?.level,
        valid = valid,
        ramMiB = ramMiB,
        cpus = cpus,
        accel = "tcg",
        netUser = netUser,
        createdAt = System.currentTimeMillis(),
    )
    val bundled = remember(abi) { engine.engineBundled(preview) }
    val perms = rememberPermissions(ctx, permTick)
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permTick++ }
    val freeBytes = remember { StatFs(ctx.filesDir.absolutePath).availableBytes }

    fun create() {
        val pp = p ?: return
        val c = preview.copy(
            id = pp.id,
            imagePath = pp.file.absolutePath,
            fileName = pp.displayName,
            name = name.trim().ifEmpty { hint },
            createdAt = System.currentTimeMillis(),
        )
        store.add(c)
        onCreated(c)
    }

    fun forward() {
        if (at == "check") create() else if (nextEnabled) step++
    }

    Steps(
        step = step,
        count = IMPORT_STEPS.size,
        close = { discardAndLeave() },
        back = if (step > 0) ({ step-- }) else null,
        next = { h ->
            Onward(
                text = if (at == "check") L.z("创建", "Create") else L.z("下一步", "Next"),
                h = h,
                icon = if (at == "check") R.drawable.ic_add else null,
                enabled = nextEnabled,
                onClick = { forward() },
            )
        },
    ) { i ->
        when (IMPORT_STEPS[i]) {
            "file" -> {
                Question(
                    icon = if (valid) R.drawable.ic_check_circle else R.drawable.ic_folder,
                    title = L.z("镜像文件", "Image file"),
                    below = L.z("先在应用里复制并校验，再决定怎么运行它。", "It is copied into the app and verified before it runs."),
                ) {
                    val reading = p == null && error == null
                    val prog = progress
                    Card(
                        Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(36.dp),
                        colors = CardDefaults.cardColors(
                            if (valid) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceBright,
                        ),
                    ) {
                        Box(Modifier.padding(24.dp)) {
                            Head(
                                title = when {
                                    reading -> L.z("正在读取", "Reading")
                                    p != null -> hint
                                    else -> displayName
                                },
                                below = when {
                                    reading -> listOfNotNull(
                                        prog?.let { L.z(it.phaseZh, it.phaseEn) },
                                        prog?.fraction?.let { "${(it * 100).toInt()}%" },
                                    ).joinToString(" · ")
                                    p != null -> listOf(
                                        "v" + (report?.semver ?: "?"), abi, edition, formatBytes(report?.sizeBytes ?: 0L),
                                    ).joinToString(" · ")
                                    else -> error ?: ""
                                },
                                circle = { if (reading) Busy(64.dp) else Face(if (abi == "x86_64") "laptop" else "phone", true, 64.dp) },
                            )
                        }
                    }
                    if (reading) {
                        val f = prog?.fraction
                        if (f != null) LinearProgressIndicator({ f.coerceIn(0f, 1f) }, Modifier.fillMaxWidth())
                        Notice(
                            R.drawable.ic_info,
                            L.z(
                                "复制到私有目录时同时计算 SHA-256，并识别 UEFI 引导文件与 .berryver 版本烙印。",
                                "SHA-256, UEFI boot files and the .berryver stamp are inspected while copying.",
                            ),
                        )
                    }
                    error?.let { Notice(R.drawable.ic_error, it, true) }
                }
            }
            "contents" -> {
                val r = report
                Question(
                    icon = if (valid) R.drawable.ic_check_circle else R.drawable.ic_warning,
                    title = if (valid) L.z("镜像校验通过", "Image verified") else L.z("镜像不可用", "Image cannot be used"),
                    below = if (valid) L.z("引导链完整，可以继续创建容器。", "The boot chain is complete; you can go on.")
                    else L.z("缺少引导所需文件，请看下面的问题。", "Boot files are missing; see below."),
                ) {
                    if (r != null) {
                        Group {
                            line(R.drawable.ic_bolt, L.z("UEFI 引导", "UEFI boot"), r.bootFile ?: L.z("未找到 BOOTAA64.EFI / BOOTX64.EFI", "no BOOTAA64.EFI / BOOTX64.EFI"))
                            line(R.drawable.ic_terminal, L.z("内核", "Kernel"), if (r.hasKernel) "KERNEL.ELF" else L.z("未找到 KERNEL.ELF", "KERNEL.ELF missing"))
                            line(
                                R.drawable.ic_folder,
                                L.z("初始盘与根文件系统", "Initrd and rootfs"),
                                listOfNotNull(if (r.hasInitrd) "INITRD.BIN" else null, if (r.hasRootfs) "ROOTFS.CPI" else null)
                                    .joinToString(" · ").ifEmpty { L.z("均未找到", "neither found") },
                            )
                            info(R.drawable.ic_badge, L.z("根文件系统烙印", "Rootfs stamp"), r.berryver ?: L.z("未检测到", "not found"))
                            info(R.drawable.ic_storage, L.z("分区表", "Partitions"), if (r.gpt) L.z("GPT · ${r.partitions.size} 个分区", "GPT · ${r.partitions.size} entries") else L.z("无 GPT", "no GPT"))
                            info(R.drawable.ic_lock, "SHA-256", r.sha256)
                        }
                        if (!r.valid) {
                            r.problems.forEach { Notice(R.drawable.ic_error, it, true) }
                        }
                    }
                }
            }
            "config" -> Question(
                R.drawable.ic_tune,
                L.z("运行配置", "Runtime"),
                L.z("给这个容器分配内存、处理器与网络。", "How much memory, CPU and network the container gets."),
            ) {
                Group {
                    choice(
                        R.drawable.ic_memory, L.z("内存", "Memory"),
                        listOf(512 to "512 MiB", 1024 to "1 GiB", 2048 to "2 GiB", 4096 to "4 GiB"),
                        ramMiB,
                    ) { ramMiB = it }
                    choice(
                        R.drawable.ic_tune, L.z("处理器核心", "CPU cores"),
                        listOf(1 to "1", 2 to "2", 4 to "4"),
                        cpus,
                    ) { cpus = it }
                    switch(
                        R.drawable.ic_wifi, L.z("用户态网络", "User-mode networking"),
                        L.z("QEMU slirp · 无需 root", "QEMU slirp · no root needed"),
                        netUser,
                    ) { netUser = it }
                }
                Notice(
                    R.drawable.ic_bolt,
                    L.z(
                        "加速方式：QEMU TCG（软件模拟）；Android 应用内没有硬件虚拟化接口。",
                        "Acceleration: QEMU TCG (software emulation); apps have no hardware virtualisation API on Android.",
                    ),
                )
            }
            "permissions" -> Question(
                R.drawable.ic_notifications,
                L.z("允许哪些权限", "What it may use"),
                L.z("这些是 Android 运行时权限；设备桥接与镜像内驱动在后续阶段接入。", "Android runtime permissions; device bridges and guest drivers come in a later phase."),
            ) {
                Group {
                    tap(
                        R.drawable.ic_notifications, L.z("通知", "Notifications"),
                        L.z("前台服务保活时在通知栏显示运行状态", "Shows the foreground-service status while running"),
                        end = { Mark(perms.notes) },
                        onClick = { permLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS)) },
                    )
                    tap(
                        R.drawable.ic_camera, L.z("摄像头与麦克风", "Camera and microphone"),
                        L.z("供容器里的 BerryOS 应用使用", "For BerryOS apps inside the container"),
                        end = { Mark(perms.cameraMic) },
                        onClick = {
                            permLauncher.launch(
                                arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO),
                            )
                        },
                    )
                    tap(
                        R.drawable.ic_wifi, L.z("位置", "Location"),
                        L.z("位置与 Wi-Fi 名称", "Location and Wi-Fi name"),
                        end = { Mark(perms.location) },
                        onClick = {
                            permLauncher.launch(
                                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                            )
                        },
                    )
                }
            }
            "name" -> Question(
                if (abi == "x86_64") R.drawable.ic_laptop_mac else R.drawable.ic_phone_android,
                L.z("它叫什么", "What is it called"),
                L.z("随时可以改。", "It can be changed at any time."),
            ) {
                OutlinedTextField(
                    name,
                    { name = it.take(40) },
                    Modifier.fillMaxWidth(),
                    placeholder = { Text(hint, style = MaterialTheme.typography.titleLarge) },
                    textStyle = MaterialTheme.typography.titleLarge,
                    singleLine = true,
                    shape = MaterialTheme.shapes.large,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions { forward() },
                )
            }
            else -> Question(
                R.drawable.ic_check_circle,
                L.z("就这样创建", "Create it like this"),
                L.z("确认后镜像保存在这台设备上，可以随时启动。", "The image stays on this device and can be started at any time."),
            ) {
                Group {
                    info(R.drawable.ic_sell, L.z("名称", "Name"), name.trim().ifEmpty { hint })
                    info(R.drawable.ic_layers, L.z("镜像", "Image"), "v${report?.semver ?: "?"}\n$edition · $abi")
                    info(R.drawable.ic_memory, L.z("配置", "Resources"), "$ramMiB MiB · $cpus ${L.z("核", "cores")}")
                    info(R.drawable.ic_storage, L.z("大小", "Size"), formatBytes(report?.sizeBytes ?: 0L))
                    info(R.drawable.ic_bolt, L.z("引擎", "Engine"), if (bundled) L.z("QEMU 11.1.4 · 已打包", "QEMU 11.1.4 · bundled") else L.z("未打包", "not bundled"))
                    info(R.drawable.ic_folder, L.z("可用空间", "Free space"), formatBytes(freeBytes))
                }
                if (abi != "x86_64") {
                    Notice(
                        R.drawable.ic_info,
                        L.z(
                            "首次启动会释放引擎文件并自动创建 16 MiB FAT16 桌面数据盘。",
                            "First start extracts the engine files and creates a 16 MiB FAT16 desktop data disk.",
                        ),
                    )
                }
            }
        }
    }
}

data class PermState(val notes: Boolean, val cameraMic: Boolean, val location: Boolean)

@Composable
private fun rememberPermissions(ctx: Context, tick: Int): PermState {
    val notes = if (Build.VERSION.SDK_INT >= 33) {
        ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    } else true
    val cam = ctx.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    val mic = ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    val loc = ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    // Reading tick registers the state read so a result triggers recomposition.
    return remember(ctx, tick, notes, cam, mic, loc) { PermState(notes, cam && mic, loc) }
}

@Composable
private fun context(): Context = androidx.compose.ui.platform.LocalContext.current