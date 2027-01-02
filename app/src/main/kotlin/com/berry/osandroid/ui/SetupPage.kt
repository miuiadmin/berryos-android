package com.berry.osandroid.ui

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.StatFs
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.berry.osandroid.R
import com.berry.osandroid.data.Container
import com.berry.osandroid.data.ContainerStore
import com.berry.osandroid.data.DisplayModes
import com.berry.osandroid.data.ImageReport
import com.berry.osandroid.data.ImportProgress
import com.berry.osandroid.data.PendingImport
import com.berry.osandroid.data.guessEdition
import com.berry.osandroid.data.importImage
import com.berry.osandroid.engine.BerryEngine
import kotlinx.coroutines.CancellationException

private val IMPORT_STEPS = listOf("file", "contents", "config", "permissions", "name", "check")
private const val MAX_NAME = 40
private val EDITION_WORDS = setOf("desktop", "headless", "shell", "core", "diagnostics", "preview")

@Composable
fun ImportSetupPage(
    uri: Uri?,
    displayName: String,
    store: ContainerStore,
    engine: BerryEngine,
    onCancel: () -> Unit,
    onCreated: (Container) -> Unit,
    preloaded: PendingImport? = null,
) {
    val ctx = LocalContext.current
    var pending by remember { mutableStateOf<PendingImport?>(preloaded) }
    var progress by remember { mutableStateOf<ImportProgress?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var freeBytes by remember { mutableStateOf(if (preloaded != null) runCatching { StatFs(ctx.filesDir.absolutePath).availableBytes }.getOrDefault(0L) else 0L) }
    var attempt by remember { mutableIntStateOf(0) }
    // Set once the container is created: the page may still be sliding out while the new device
    // page animates in, so its close button / back handler must not discard the image or create twice.
    var created by remember { mutableStateOf(false) }

    LaunchedEffect(uri, attempt) {
        val source = uri ?: return@LaunchedEffect
        error = null
        progress = null
        pending = null
        try {
            val done = importImage(ctx, store, source, displayName) { progress = it }
            pending = done
            freeBytes = runCatching { StatFs(ctx.filesDir.absolutePath).availableBytes }.getOrDefault(0L)
            progress = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = errorText(e)
            progress = null
        }
    }

    val p = pending
    val report = p?.report
    val valid = report?.valid == true
    val abi = report?.abi?.takeIf { it != "unknown" } ?: guessAbi(displayName)
    val edition = guessEdition(displayName, abi)
    val version = report?.semver?.takeIf { it.isNotBlank() } ?: versionFromName(rawStem(displayName))
    val versionLabel = version?.let { "v$it" } ?: L.z("未标注版本", "unversioned")
    val formLabel = editionLabel(edition, abi)
    val baseHint = remember(displayName, report, abi, edition) {
        uniqueName(store, suggestedName(displayName, report, abi, edition))
    }

    var name by remember { mutableStateOf(baseHint) }
    var nameEdited by remember { mutableStateOf(false) }
    LaunchedEffect(baseHint) { if (!nameEdited) name = baseHint }
    var ramMiB by remember { mutableIntStateOf(512) }
    var cpus by remember { mutableIntStateOf(2) }
    var netUser by remember { mutableStateOf(true) }
    var displayMode by remember { mutableStateOf(DisplayModes.DEFAULT) }
    var permTick by remember { mutableIntStateOf(0) }
    var step by remember { mutableIntStateOf(if (preloaded != null) 1 else 0) }
    val at = IMPORT_STEPS[step]

    // Imported and downloaded images stay in the image library, so closing the wizard keeps them.
    val discardAndLeave = {
        if (!created) onCancel()
    }
    BackHandler(enabled = !created) { if (step > 0) step-- else discardAndLeave() }

    val retry = at == "file" && error != null
    val nextEnabled = when (at) {
        "file" -> p != null
        "contents" -> valid
        "name" -> name.isNotBlank() || baseHint.isNotBlank()
        else -> true
    }
    val preview = Container(
        id = p?.id ?: "pending",
        name = name.trim().ifEmpty { baseHint },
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
        displayMode = displayMode,
    )

    val perms = rememberPermissions(ctx, permTick)
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permTick++ }
    val settingsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { permTick++ }
    val focus = LocalFocusManager.current

    fun create() {
        if (created) return
        val pp = p ?: return
        created = true
        val entryId = store.findImageByPath(pp.file.absolutePath)?.id ?: store.findImageBySha(pp.report.sha256)?.id
        val c = preview.copy(
            id = "c-" + System.currentTimeMillis().toString(36) + "-" + java.util.UUID.randomUUID().toString().take(4),
            imageId = entryId,
            imagePath = pp.file.absolutePath,
            fileName = pp.displayName,
            name = name.trim().ifEmpty { baseHint },
            createdAt = System.currentTimeMillis(),
        )
        store.add(c)
        onCreated(c)
    }

    fun forward() {
        focus.clearFocus()
        if (at == "check") create() else if (nextEnabled) step++
    }

    val onwardText = when {
        at == "check" -> L.z("创建", "Create")
        retry -> L.z("重试", "Try again")
        at == "file" && p == null -> L.z("正在读取", "Reading")
        at == "contents" && !valid -> L.z("镜像不可用", "Image unusable")
        else -> L.z("下一步", "Next")
    }
    val onwardIcon = when {
        at == "check" -> R.drawable.ic_add
        retry -> R.drawable.ic_refresh
        else -> null
    }

    Steps(
        step = step,
        count = IMPORT_STEPS.size,
        close = { discardAndLeave() },
        back = if (step > 0) ({ step-- }) else null,
        next = { h ->
            Onward(
                text = onwardText,
                h = h,
                icon = onwardIcon,
                enabled = retry || nextEnabled,
                onClick = {
                    if (retry) {
                        error = null
                        progress = null
                        pending = null
                        attempt++
                    } else {
                        forward()
                    }
                },
            )
        },
    ) { i ->
        when (IMPORT_STEPS[i]) {
            "file" -> {
                val reading = p == null && error == null
                val s = MaterialTheme.colorScheme
                val cardColor by animateColorAsState(
                    when {
                        error != null -> s.errorContainer
                        p != null && valid -> s.primaryContainer
                        else -> s.surfaceBright
                    },
                    MaterialTheme.motionScheme.defaultEffectsSpec(),
                    label = "file card",
                )
                val cardFore by animateColorAsState(
                    when {
                        error != null -> s.onErrorContainer
                        p != null && valid -> s.onPrimaryContainer
                        else -> s.onSurface
                    },
                    MaterialTheme.motionScheme.defaultEffectsSpec(),
                    label = "file card foreground",
                )
                val summary = listOfNotNull(
                    versionLabel,
                    abi,
                    formLabel,
                    formatBytes(report?.sizeBytes ?: 0L),
                ).joinToString(" · ")
                Question(
                    icon = when {
                        valid -> R.drawable.ic_check_circle
                        error != null -> R.drawable.ic_warning
                        else -> R.drawable.ic_upload_file
                    },
                    title = L.z("镜像文件", "Image file"),
                    below = when {
                        valid -> L.z("镜像已复制并校验通过，已保存到镜像库，可以继续。", "The image is copied, verified and saved to the image library; you can go on.")
                        error != null -> L.z("复制或校验没有完成，请看下面的原因。", "Copying or verification did not finish; see the reason below.")
                        p != null -> L.z("镜像已复制，但引导文件不完整；下一步可查看详情。", "The image is copied, but the boot chain is incomplete; tap Next for details.")
                        else -> L.z("先在应用里复制并校验，再决定怎么运行它。", "It is copied into the app and verified before it runs.")
                    },
                ) {
                    Card(
                        Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(36.dp),
                        colors = CardDefaults.cardColors(containerColor = cardColor, contentColor = cardFore),
                    ) {
                        Column(Modifier.padding(24.dp), Arrangement.spacedBy(20.dp)) {
                            Head(
                                title = when {
                                    error != null -> L.z("读取失败", "Could not read")
                                    reading -> L.z("正在读取镜像", "Reading the image")
                                    else -> baseHint
                                },
                                below = when {
                                    error != null || reading -> displayName
                                    else -> summary + if (!valid) "\n" + L.z("引导文件不完整。", "Boot files are incomplete.") else ""
                                },
                                circle = {
                                    when {
                                        reading -> Busy(64.dp)
                                        error != null -> Box(
                                            Modifier.size(64.dp).background(s.error, CircleShape),
                                            Alignment.Center,
                                        ) { Sign(R.drawable.ic_warning, null, Modifier.size(32.dp), s.onError) }
                                        else -> Face(abi, valid, 64.dp)
                                    }
                                },
                            )
                            if (reading) {
                                val prog = progress
                                val frac = prog?.fraction?.coerceIn(0f, 1f)
                                val shown by animateFloatAsState(
                                    frac ?: 0f,
                                    WavyProgressIndicatorDefaults.ProgressAnimationSpec,
                                    label = "import",
                                )
                                Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        Arrangement.SpaceBetween,
                                        Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            prog?.let { L.z(it.phaseZh, it.phaseEn) } ?: L.z("准备读取", "Preparing"),
                                            Modifier.weight(1f),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Text(
                                            if (frac != null) "${(frac * 100).toInt()}%" else "…",
                                            style = MaterialTheme.typography.labelLargeEmphasized,
                                        )
                                    }
                                    if (frac != null) {
                                        LinearWavyProgressIndicator({ shown }, Modifier.fillMaxWidth())
                                    } else {
                                        LinearWavyProgressIndicator(Modifier.fillMaxWidth())
                                    }
                                }
                            }
                        }
                    }
                    if (reading) {
                        Notice(
                            R.drawable.ic_info,
                            L.z(
                                "复制到私有目录时同时计算 SHA-256，并识别 UEFI 引导文件与 .berryver 版本烙印。",
                                "SHA-256, UEFI boot files and the .berryver stamp are inspected while copying.",
                            ),
                        )
                    }
                    error?.let {
                        Notice(R.drawable.ic_error, it, true)
                        Notice(
                            R.drawable.ic_info,
                            L.z(
                                "可以点“重试”再读一次，或关闭此页重新选择镜像文件。",
                                "Tap Try again, or close this page to pick another image file.",
                            ),
                        )
                    }
                }
            }
            "contents" -> {
                val r = report
                Question(
                    icon = if (valid) R.drawable.ic_check_circle else R.drawable.ic_warning,
                    title = if (valid) L.z("镜像校验通过", "Image verified") else L.z("镜像不可用", "Image cannot be used"),
                    below = if (valid) {
                        L.z("引导链完整，可以继续创建容器。", "The boot chain is complete; you can go on.")
                    } else {
                        L.z(
                            "缺少引导所需文件，请看下面的问题；关闭此页后可重新选择镜像。",
                            "Boot files are missing; see below, or close this page to pick another image.",
                        )
                    },
                ) {
                    if (r != null) {
                        Group {
                            line(
                                R.drawable.ic_bolt,
                                L.z("UEFI 引导", "UEFI boot"),
                                r.bootFile ?: L.z("未找到 BOOTAA64.EFI / BOOTX64.EFI", "no BOOTAA64.EFI / BOOTX64.EFI"),
                            )
                            line(
                                R.drawable.ic_terminal,
                                L.z("内核", "Kernel"),
                                if (r.hasKernel) "KERNEL.ELF" else L.z("未找到 KERNEL.ELF", "KERNEL.ELF missing"),
                            )
                            line(
                                R.drawable.ic_folder,
                                L.z("初始盘与根文件系统", "Initrd and rootfs"),
                                listOfNotNull(if (r.hasInitrd) "INITRD.BIN" else null, if (r.hasRootfs) "ROOTFS.CPI" else null)
                                    .joinToString(" · ")
                                    .ifEmpty { L.z("均未找到", "neither found") },
                            )
                        }
                        Group(L.z("校验详情", "Verification details")) {
                            info(
                                R.drawable.ic_layers,
                                L.z("版本", "Version"),
                                listOfNotNull(versionLabel, formLabel).joinToString(" · "),
                            )
                            info(
                                R.drawable.ic_badge,
                                L.z("根文件系统烙印", "Rootfs stamp"),
                                r.berryver ?: L.z("未检测到 .berryver", "no .berryver found"),
                            )
                            info(
                                R.drawable.ic_storage,
                                L.z("分区表", "Partitions"),
                                if (r.gpt) L.z("GPT · ${r.partitions.size} 个分区", "GPT · ${r.partitions.size} entries") else L.z("无 GPT", "no GPT"),
                            )
                            info(R.drawable.ic_lock, "SHA-256", r.sha256)
                        }
                        if (!r.valid) {
                            r.problems.forEach { Notice(R.drawable.ic_error, problemText(it), true) }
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
                        R.drawable.ic_speed, L.z("处理器核心", "CPU cores"),
                        listOf(1 to "1", 2 to "2", 4 to "4"),
                        cpus,
                    ) { cpus = it }
                    switch(
                        R.drawable.ic_wifi, L.z("用户态网络", "User-mode networking"),
                        L.z("QEMU slirp · 无需 root", "QEMU slirp · no root needed"),
                        netUser,
                    ) { netUser = it }
                }
                ResolutionGroup(current = displayMode, enabled = true, onChange = { displayMode = it })
                Notice(
                    R.drawable.ic_bolt,
                    L.z(
                        "加速方式：QEMU TCG（软件模拟），兼容性优先；Android 应用内没有硬件虚拟化接口。",
                        "Acceleration: QEMU TCG (software emulation) for compatibility; apps have no hardware virtualisation API on Android.",
                    ),
                )
            }
            "permissions" -> Question(
                R.drawable.ic_notifications,
                L.z("允许哪些权限", "What it may use"),
                L.z("这些是 Android 运行时权限；设备桥接与镜像内驱动在后续阶段接入。", "Android runtime permissions; device bridges and guest drivers come in a later phase."),
            ) {
                Group(
                    note = L.z(
                        "全部为可选项；不授权也可以创建和启动容器，之后可在系统设置里开启。",
                        "All optional; you can create and start the container without them and grant them later in Settings.",
                    ),
                ) {
                    tap(
                        R.drawable.ic_notifications, L.z("通知", "Notifications"),
                        L.z("前台服务保活时在通知栏显示运行状态", "Shows the foreground-service status while running"),
                        end = { Mark(perms.notes) },
                    ) {
                        if (Build.VERSION.SDK_INT >= 33) {
                            permLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                        } else {
                            openNotificationSettings(ctx, settingsLauncher)
                        }
                    }
                    tap(
                        R.drawable.ic_camera, L.z("摄像头与麦克风", "Camera and microphone"),
                        L.z("供容器里的 BerryOS 应用使用", "For BerryOS apps inside the container"),
                        end = { Mark(perms.cameraMic) },
                    ) {
                        permLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
                    }
                    tap(
                        R.drawable.ic_wifi, L.z("位置", "Location"),
                        L.z("位置与 Wi-Fi 名称", "Location and Wi-Fi name"),
                        end = { Mark(perms.location) },
                    ) {
                        permLauncher.launch(
                            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                        )
                    }
                }
            }
            "name" -> Question(
                if (abi == "x86_64") R.drawable.ic_laptop_mac else R.drawable.ic_phone_android,
                L.z("它叫什么", "What is it called"),
                L.z("默认名取自镜像的版本与形态，随时可以改。", "The default comes from the image's version and edition; it can be changed at any time."),
            ) {
                OutlinedTextField(
                    name,
                    { nameEdited = true; name = it.take(MAX_NAME) },
                    Modifier.fillMaxWidth(),
                    placeholder = {
                        Text(
                            baseHint,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    textStyle = MaterialTheme.typography.titleLarge,
                    singleLine = true,
                    shape = MaterialTheme.shapes.large,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions { forward() },
                )
            }
            else -> {
                val bundled = remember(abi) { engine.engineBundled(preview) }
                val engineReady = remember { runCatching { engine.assets.isReady() }.getOrDefault(false) }
                val granted = buildList {
                    if (perms.notes) add(L.z("通知", "notifications"))
                    if (perms.cameraMic) add(L.z("摄像头与麦克风", "camera & mic"))
                    if (perms.location) add(L.z("位置", "location"))
                }
                val permText = granted.joinToString(if (L.lang == Lang.ZH) "、" else ", ").ifEmpty {
                    L.z("未授权（可选）", "none (optional)")
                }
                val configText = listOf(
                    "$ramMiB MiB",
                    "$cpus ${if (cpus == 1) L.z("核", "core") else L.z("核", "cores")}",
                    if (netUser) L.z("用户态网络", "user-mode network") else L.z("无网络", "no network"),
                ).joinToString(" · ")
                val imageText = "$versionLabel\n" + listOfNotNull(formLabel, abi).joinToString(" · ")
                val diskNeed = if (abi == "x86_64") 0L else (16L shl 20)
                val engineNeed = if (engineReady) 0L else (200L shl 20)
                val startNeed = engineNeed + diskNeed
                val tightSpace = freeBytes > 0 && startNeed > 0 && freeBytes < startNeed
                Question(
                    R.drawable.ic_check_circle,
                    L.z("就这样创建", "Create it like this"),
                    L.z("确认后镜像保留在镜像库中，以后还能用它创建更多容器。", "The image stays in the library and can be reused for more containers."),
                ) {
                    Group {
                        info(R.drawable.ic_sell, L.z("名称", "Name"), name.trim().ifEmpty { baseHint })
                        info(R.drawable.ic_layers, L.z("镜像", "Image"), imageText)
                        info(R.drawable.ic_storage, L.z("大小", "Size"), formatBytes(report?.sizeBytes ?: 0L))
                        info(R.drawable.ic_memory, L.z("配置", "Resources"), configText)
                        info(R.drawable.ic_screen_rotation, L.z("分辨率", "Resolution"), DisplayModes.summary(displayMode))
                        info(R.drawable.ic_lock, L.z("权限", "Permissions"), permText)
                        info(
                            R.drawable.ic_bolt, L.z("引擎", "Engine"),
                            when {
                                !bundled -> L.z("未打包", "not bundled")
                                engineReady -> L.z("QEMU 11.1.4 · 已就绪", "QEMU 11.1.4 · ready")
                                else -> L.z("QEMU 11.1.4 · 首次启动准备", "QEMU 11.1.4 · prepared on first start")
                            },
                        )
                    }
                    Notice(
                        R.drawable.ic_storage,
                        when {
                            freeBytes <= 0 -> L.z("暂时无法读取可用空间。", "Free space is unavailable right now.")
                            tightSpace -> L.z(
                                "可用空间仅剩 ${formatBytes(freeBytes)}，首次启动约需 ${formatBytes(startNeed)}，建议先腾出空间。",
                                "Only ${formatBytes(freeBytes)} free; the first start needs about ${formatBytes(startNeed)}. Free some space first.",
                            )
                            else -> L.z("可用空间 ${formatBytes(freeBytes)}。", "${formatBytes(freeBytes)} free.")
                        },
                        bad = tightSpace,
                    )
                    Notice(
                        R.drawable.ic_info,
                        if (abi != "x86_64") {
                            L.z(
                                "首次启动会准备引擎文件，并自动创建 16 MiB FAT16 桌面数据盘。",
                                "The first start prepares engine files and creates a 16 MiB FAT16 desktop data disk.",
                            )
                        } else {
                            L.z(
                                "首次启动会准备引擎文件；该镜像不创建额外的数据盘。",
                                "The first start prepares engine files; no extra data disk is created for this image.",
                            )
                        },
                    )
                    if (!bundled) {
                        Notice(
                            R.drawable.ic_error,
                            L.z(
                                "该架构（$abi）的引擎没有随应用打包，创建后可能无法启动。",
                                "The engine for $abi is not bundled with the app; this container may not start.",
                            ),
                            bad = true,
                        )
                    }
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
    } else {
        ctx.getSystemService(NotificationManager::class.java)?.areNotificationsEnabled() ?: true
    }
    val cam = ctx.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    val mic = ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    val loc = ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    // Reading tick registers the state read so a result triggers recomposition.
    return remember(ctx, tick, notes, cam, mic, loc) { PermState(notes, cam && mic, loc) }
}

private fun errorText(e: Throwable): String {
    val m = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
    val lower = m.lowercase()
    return when {
        m == "cannot open the selected file" -> L.z(
            "无法打开所选文件，可能已被移动或无法读取。",
            "Cannot open the selected file; it may have moved or is unreadable.",
        )
        "no space left" in lower || "enospc" in lower -> L.z(
            "设备空间不足，无法复制镜像。",
            "Not enough free space to copy the image.",
        )
        else -> m
    }
}

private fun problemText(problem: String): String = when (problem) {
    "missing EFI/BOOT/BOOTAA64.EFI or BOOTX64.EFI" -> L.z(
        "缺少 EFI/BOOT/BOOTAA64.EFI 或 BOOTX64.EFI",
        "missing EFI/BOOT/BOOTAA64.EFI or BOOTX64.EFI",
    )
    "missing KERNEL.ELF" -> L.z("缺少 KERNEL.ELF", "missing KERNEL.ELF")
    "missing INITRD.BIN / ROOTFS.CPI" -> L.z("缺少 INITRD.BIN 或 ROOTFS.CPI", "missing INITRD.BIN / ROOTFS.CPI")
    else -> problem
}

private val ABI_X86 = Regex("""(?:^|[^a-z0-9])(?:x86[_-]?64|x64|amd64)(?:[^a-z0-9]|$)""")

private fun guessAbi(displayName: String): String =
    if (ABI_X86.containsMatchIn(displayName.lowercase())) "x86_64" else "arm64"

/** File name without directories and archive extension, hyphens and all. */
private fun rawStem(displayName: String): String =
    displayName.substringAfterLast('/')
        .substringAfterLast('\\')
        .replace(Regex("""\.(img|raw|dd|bin|iso|qcow2)$""", RegexOption.IGNORE_CASE), "")
        .trim()

/** The stem as readable words, for when no version is stamped in the image; `x86_64` stays whole. */
private fun prettyStem(raw: String): String =
    raw.replace(Regex("""(?<=[A-Za-z])[_\-]+|[_\-]+(?=[A-Za-z])"""), " ").replace(Regex("""\s+"""), " ").trim()

private val NAME_VERSION = Regex(
    """(?:^|[^0-9A-Za-z.])v?(\d+\.\d+(?:\.\d+)?(?:-(?:alpha|beta|rc|pre|dev|snapshot)(?:\.?[0-9A-Za-z]+)*)?)""",
    RegexOption.IGNORE_CASE,
)

private fun versionFromName(raw: String): String? =
    NAME_VERSION.find(raw)?.groupValues?.getOrNull(1)?.trimEnd('.', '-', '+')?.takeIf { it.isNotEmpty() }

/** The edition word to show, or null when it is unknown or would only repeat the architecture. */
private fun editionLabel(edition: String, abi: String): String? = when {
    edition.isBlank() || edition == "unknown" -> null
    edition == abi -> null
    else -> edition
}

/** A short, friendly default name from the image's verified metadata, falling back to the file name. */
private fun suggestedName(displayName: String, report: ImageReport?, abi: String, edition: String): String {
    val raw = rawStem(displayName)
    val stem = prettyStem(raw)
    val ver = report?.semver?.takeIf { it.isNotBlank() } ?: versionFromName(raw)
    val ed = when {
        edition in EDITION_WORDS -> edition
        abi == "x86_64" || abi == "arm64" -> abi
        else -> null
    }
    val built = when {
        ver != null && ed != null -> "BerryOS v$ver $ed"
        ver != null -> "BerryOS v$ver"
        ed != null && stem.isBlank() -> "BerryOS $ed"
        else -> stem.ifBlank { "BerryOS" }
    }
    return built.trim().take(MAX_NAME)
}

private fun uniqueName(store: ContainerStore, base: String): String {
    val taken = store.containers.value.mapTo(HashSet()) { it.name }
    if (base !in taken) return base
    var n = 2
    while (true) {
        val suffix = " $n"
        val candidate = base.take((MAX_NAME - suffix.length).coerceAtLeast(0)) + suffix
        if (candidate !in taken) return candidate
        n++
    }
}
