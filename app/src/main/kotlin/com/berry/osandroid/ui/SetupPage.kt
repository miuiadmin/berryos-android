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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.berry.osandroid.data.Container
import com.berry.osandroid.data.ContainerStore
import com.berry.osandroid.data.ImportProgress
import com.berry.osandroid.data.PendingImport
import com.berry.osandroid.data.defaultName
import com.berry.osandroid.data.guessEdition
import com.berry.osandroid.data.importImage
import com.berry.osandroid.engine.BerryEngine
import kotlinx.coroutines.launch
import java.util.Locale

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

@Composable
fun ImportSetupPage(
    uri: Uri,
    displayName: String,
    store: ContainerStore,
    engine: BerryEngine,
    onCancel: () -> Unit,
    onCreated: (Container) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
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
    when {
        error != null -> {
            Page(title = L.z("导入镜像", "Import image"), back = onCancel, subtitle = displayName) { pad ->
                PageColumn(pad) {
                    NothingCard(
                        Glyph.Warning,
                        L.z("导入失败", "Import failed"),
                        error ?: "",
                    ) { OnwardButton(L.z("返回", "Back"), onClick = onCancel) }
                }
            }
        }
        p == null -> {
            Page(title = L.z("导入镜像", "Import image"), back = onCancel, subtitle = displayName) { pad ->
                PageColumn(pad) {
                    val pr = progress
                    Surface(Modifier.fillMaxWidth(), RoundedCornerShape(36.dp), color = MaterialTheme.colorScheme.surfaceBright) {
                        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                            Head(
                                title = L.z(pr?.phaseZh ?: "正在准备导入", pr?.phaseEn ?: "Preparing import"),
                                below = displayName + (pr?.fraction?.let { " · ${(it * 100).toInt()}%" } ?: ""),
                                circle = { Art(Glyph.Image, 64.dp) },
                            )
                            val f = pr?.fraction
                            if (f != null) LinearProgressIndicator(progress = { f.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                            else LinearProgressIndicator(Modifier.fillMaxWidth())
                            Text(
                                L.z(
                                    "镜像会复制到应用私有目录，并计算 SHA-256、识别引导文件与 .berryver 版本标识。",
                                    "The image is copied into app-private storage while SHA-256, boot files and the .berryver stamp are inspected.",
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
        else -> SetupContent(
            pending = p,
            store = store,
            engine = engine,
            onCancel = onCancel,
            onCreated = onCreated,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SetupContent(
    pending: PendingImport,
    store: ContainerStore,
    engine: BerryEngine,
    onCancel: () -> Unit,
    onCreated: (Container) -> Unit,
) {
    val ctx = LocalContext.current
    val report = pending.report
    var name by remember { mutableStateOf(defaultName(pending.displayName)) }
    var ramMiB by remember { mutableIntStateOf(1024) }
    var cpus by remember { mutableIntStateOf(2) }
    var netUser by remember { mutableStateOf(true) }
    var permTick by remember { mutableIntStateOf(0) }

    val discardAndLeave = {
        store.discardImage(pending.file)
        onCancel()
    }
    BackHandler(onBack = discardAndLeave)

    val abi = report.abi
    val edition = guessEdition(pending.displayName, abi)
    val preview = Container(
        id = pending.id,
        name = name,
        imagePath = pending.file.absolutePath,
        fileName = pending.displayName,
        sizeBytes = report.sizeBytes,
        sha256 = report.sha256,
        abi = abi,
        edition = edition,
        semver = report.semver,
        ident = report.ident,
        level = report.level,
        valid = report.valid,
        ramMiB = ramMiB,
        cpus = cpus,
        accel = "tcg",
        netUser = netUser,
        createdAt = System.currentTimeMillis(),
    )
    val bundled = remember(abi) { engine.engineBundled(preview) }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permTick++
    }
    val camera = granted(ctx, Manifest.permission.CAMERA, permTick)
    val mic = granted(ctx, Manifest.permission.RECORD_AUDIO, permTick)
    val location = granted(ctx, Manifest.permission.ACCESS_FINE_LOCATION, permTick)
    val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
    val memInfo = android.app.ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
    val stat = StatFs(ctx.filesDir.absolutePath)
    val freeBytes = stat.availableBytes
    val hostArm64 = Build.SUPPORTED_ABIS.any { it == "arm64-v8a" }

    Page(
        title = L.z("创建容器", "New container"),
        back = discardAndLeave,
        subtitle = preview.name,
    ) { pad ->
        PageColumn(pad) {
            // --- image summary card ---
            Surface(Modifier.fillMaxWidth(), RoundedCornerShape(36.dp), color = MaterialTheme.colorScheme.surfaceBright) {
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    Head(
                        title = preview.name,
                        below = listOf(
                            "v" + (report.semver ?: "?"),
                            abi,
                            edition,
                            formatBytes(report.sizeBytes),
                        ).joinToString(" · "),
                        circle = { Art(Glyph.Image, 64.dp, on = report.valid) },
                        end = {
                            GlyphIcon(
                                if (report.valid) Glyph.Check else Glyph.Warning,
                                tint = if (report.valid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                iconSize = 32.dp,
                            )
                        },
                    )
                    if (report.valid) {
                        Text(
                            L.z("镜像校验通过，引导链完整", "Image verified — boot chain is complete"),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    } else {
                        Text(
                            L.z("镜像不可用：", "Image cannot be used:"),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                        report.problems.forEach { Text("· $it", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
                    }
                }
            }

            // --- what was found ---
            Group(title = L.z("镜像内容", "What the image contains")) {
                CheckRow(report.bootFile != null, L.z("UEFI 引导", "UEFI boot"), report.bootFile ?: L.z("未找到 BOOTAA64.EFI / BOOTX64.EFI", "no BOOTAA64.EFI / BOOTX64.EFI"))
                CheckRow(report.hasKernel, L.z("内核", "Kernel"), if (report.hasKernel) "KERNEL.ELF" else L.z("未找到 KERNEL.ELF", "KERNEL.ELF missing"))
                CheckRow(
                    report.hasInitrd || report.hasRootfs,
                    L.z("初始盘与根文件系统", "Initrd and rootfs"),
                    listOfNotNull(
                        if (report.hasInitrd) "INITRD.BIN" else null,
                        if (report.hasRootfs) "ROOTFS.CPI" else null,
                    ).joinToString(" · ").ifEmpty { L.z("均未找到", "neither found") },
                )
                InfoRow(
                    Glyph.Bolt,
                    L.z("根文件系统标识 .berryver", ".berryver rootfs stamp"),
                    report.berryver ?: L.z("未检测到", "not found"),
                )
                InfoRow(
                    Glyph.Storage,
                    L.z("分区表", "Partitions"),
                    if (report.gpt) L.z("GPT · ${report.partitions.size} 个分区", "GPT · ${report.partitions.size} entries") else L.z("无 GPT 分区表", "no GPT"),
                )
                InfoRow(Glyph.Shield, "SHA-256", report.sha256)
            }

            // --- name + runtime options ---
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(40) },
                label = { Text(L.z("容器名称", "Container name")) },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            )

            Group(title = L.z("运行配置", "Runtime")) {
                Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceBright) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(L.z("内存", "Memory"), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            Text("$ramMiB MiB", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        }
                        Slider(
                            value = ramMiB.toFloat(),
                            onValueChange = { ramMiB = ((it / 256f).toInt() * 256).coerceIn(512, 6144) },
                            valueRange = 512f..6144f,
                        )
                        Text(
                            L.z("设备可用内存 ${formatBytes(memInfo.availMem)}，建议 1024–2048 MiB", "Available host memory ${formatBytes(memInfo.availMem)}; 1024–2048 MiB recommended"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceBright) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(L.z("处理器核心", "CPU cores"), style = MaterialTheme.typography.titleMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(1, 2, 4).forEach { n ->
                                FilterChip(selected = cpus == n, onClick = { cpus = n }, label = { Text("$n") })
                            }
                        }
                        Text(L.z("加速方式：QEMU TCG（Android 应用内无硬件虚拟化接口）", "Acceleration: QEMU TCG (no hardware virtualization API for apps on Android)"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                KitRow(
                    title = L.z("用户态网络", "User-mode networking"),
                    subtitle = L.z("QEMU slirp：容器可访问网络，无需 root", "QEMU slirp: guest gets network without root"),
                    icon = Glyph.Wifi,
                    trailing = { Switch(checked = netUser, onCheckedChange = { netUser = it }) },
                )
            }

            // --- device permissions ---
            Group(
                title = L.z("设备接口权限", "Device permissions"),
                note = L.z(
                    "允许权限是第一步：Android 权限交给应用，真正的摄像头/麦克风/传感器桥接还需要引擎与镜像内 BerryOS 驱动（见 docs/engine-plan.md）。",
                    "Granting permissions is the first step: bridging the camera, microphone and sensors also needs the engine and guest drivers (see docs/engine-plan.md).",
                ),
            ) {
                PermissionRow(ctx, Glyph.Camera, L.z("摄像头", "Camera"), camera, permTick) { permLauncher.launch(arrayOf(Manifest.permission.CAMERA)) }
                PermissionRow(ctx, Glyph.Mic, L.z("麦克风", "Microphone"), mic, permTick) { permLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO)) }
                PermissionRow(ctx, Glyph.Location, L.z("位置", "Location"), location, permTick) { permLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }
            }

            // --- host checks ---
            Group(title = L.z("设备检查", "Host checks")) {
                CheckRow(abi == "unknown" || hostArm64 == (abi == "arm64"), L.z("架构", "Architecture"), L.z("镜像 $abi · 主机 ${Build.SUPPORTED_ABIS.joinToString("/")}", "image $abi · host ${Build.SUPPORTED_ABIS.joinToString("/")}"))
                CheckRow(freeBytes > report.sizeBytes, L.z("存储空间", "Storage"), L.z("剩余 ${formatBytes(freeBytes)}", "${formatBytes(freeBytes)} free"))
                CheckRow(
                    engine.engineBundled(preview),
                    L.z("启动引擎", "Boot engine"),
                    if (bundled) L.z("已打包：${engine.engineBinaryName(preview)}", "bundled: ${engine.engineBinaryName(preview)}")
                    else L.z("尚未打包：可创建容器并校验镜像，启动将提示引擎待接入", "not bundled yet: container + verification work; starting reports the engine as pending"),
                )
            }

            // --- actions ---
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TonalButton(L.z("取消", "Cancel"), onClick = discardAndLeave)
                Spacer(Modifier.weight(1f))
                OnwardButton(
                    L.z("创建容器", "Create container"),
                    enabled = report.valid && name.isNotBlank(),
                    icon = Glyph.Check,
                    onClick = {
                        val c = preview.copy(name = name.trim().ifEmpty { defaultName(pending.displayName) })
                        store.add(c)
                        onCreated(c)
                    },
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun CheckRow(ok: Boolean, title: String, detail: String) {
    val s = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.medium, color = s.surfaceBright) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            GlyphIcon(if (ok) Glyph.Check else Glyph.Warning, tint = if (ok) s.primary else s.error)
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = s.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun PermissionRow(
    ctx: Context,
    icon: Glyph,
    title: String,
    granted: Boolean,
    permTick: Int,
    request: () -> Unit,
) {
    val s = MaterialTheme.colorScheme
    KitRow(
        title = title,
        icon = icon,
        subtitle = if (granted) L.z("已授权", "Granted") else L.z("点击请求 Android 权限", "Tap to request the Android permission"),
        onClick = if (granted) null else request,
        trailing = {
            Pill(
                if (granted) L.z("已授权", "Granted") else L.z("未授权", "Not granted"),
                if (granted) s.primaryContainer else s.surfaceContainerHigh,
                if (granted) s.onPrimaryContainer else s.onSurfaceVariant,
            )
        },
    )
}

private fun granted(ctx: Context, perm: String, @Suppress("UNUSED_PARAMETER") tick: Int): Boolean =
    ctx.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED