package com.berry.osandroid.ui

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.StatFs
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.berry.osandroid.BerryApplication
import com.berry.osandroid.R
import com.berry.osandroid.data.AppRelease
import com.berry.osandroid.data.Container
import com.berry.osandroid.data.ImageEntry
import com.berry.osandroid.data.UpdateDownload
import com.berry.osandroid.data.UpdateInfo
import com.berry.osandroid.data.UpdateManager
import com.berry.osandroid.data.UpdatePhase
import kotlinx.coroutines.flow.MutableStateFlow

/** What the grant rows show; re-read whenever a request comes back. */
private data class Granted(val notes: Boolean, val cameraMic: Boolean, val location: Boolean)

/** The settings tab: what belongs to BerryOS for Android and not to one container. */
@Composable
fun SettingsScreen(onBack: (() -> Unit)? = null) {
    val ctx = LocalContext.current
    var route by rememberSaveable { mutableStateOf("") }
    if (route == "licenses") {
        LicensesScreen(onBack = { route = "" })
        return
    }
    val app = ctx.applicationContext as? BerryApplication
    // The store's StateFlow: counts follow imports, deletions and downloads without a redraw.
    val noneContainers = remember { MutableStateFlow(emptyList<Container>()) }
    val noneImages = remember { MutableStateFlow<List<ImageEntry>>(emptyList()) }
    val containers by (app?.store?.containers ?: noneContainers).collectAsState()
    val images by (app?.store?.images ?: noneImages).collectAsState()
    val free = remember { runCatching { StatFs(ctx.filesDir.absolutePath).availableBytes }.getOrDefault(0L) }
    val version = remember { appVersionName(ctx) }
    val count = containers.size
    val countText = L.z("$count 个", if (count == 1) "1 container" else "$count containers")
    val imgCount = images.size
    val imgCountText = L.z("$imgCount 个", if (imgCount == 1) "1 image" else "$imgCount images")

    Page(L.z("设置", "Settings"), onBack, null, large = true) { pad ->
        PageColumn(pad) {
            Surface(Modifier.fillMaxWidth(), RoundedCornerShape(36.dp), MaterialTheme.colorScheme.primaryContainer) {
                Box(Modifier.padding(24.dp)) {
                    Head(
                        "BerryOS Android",
                        L.z("版本 $version · 在 Android 上运行 BerryOS 镜像", "Version $version · run BerryOS images on Android"),
                        { Art(R.drawable.ic_layers, 64.dp, true) },
                    )
                }
            }

            UpdateSection(ctx = ctx, updates = app?.updates, version = version)

            Group(L.z("外观", "Appearance")) {
                choice(
                    R.drawable.ic_contrast, L.z("深色模式", "Dark mode"),
                    listOf(DarkMode.SYSTEM to L.z("跟随系统", "System"), DarkMode.LIGHT to L.z("浅色", "Light"), DarkMode.DARK to L.z("深色", "Dark")),
                    AppState.darkMode,
                ) { AppState.setDark(ctx, it) }
                switch(
                    R.drawable.ic_palette, L.z("动态取色", "Dynamic color"),
                    L.z("Material You：跟随壁纸与系统配色；关闭后使用 BerryOS 品牌配色", "Material You: follow the wallpaper and system palette; off uses the BerryOS palette"),
                    AppState.dynamicColor,
                ) { AppState.setDynamic(ctx, it) }
            }

            Group(L.z("语言", "Language")) {
                choice(
                    R.drawable.ic_edit, L.z("界面语言", "Interface language"),
                    listOf(Lang.ZH to "简体中文", Lang.EN to "English"),
                    L.lang,
                ) { AppState.setLang(ctx, it) }
            }

            PermissionSettings(ctx)

            Group(L.z("存储", "Storage")) {
                info(R.drawable.ic_layers, L.z("容器", "Containers"), countText)
                info(R.drawable.ic_image, L.z("镜像库", "Image library"), imgCountText)
                info(R.drawable.ic_storage, L.z("可用空间", "Free space"), formatBytes(free))
            }

            Group(L.z("引擎", "Engine")) {
                info(R.drawable.ic_bolt, "QEMU", L.z("11.1.4 · 已打包", "11.1.4 · bundled"))
                info(R.drawable.ic_screen_rotation, L.z("默认分辨率", "Default resolution"), L.z("1920×1080@60 · 每容器可调", "1920×1080@60 · per-container editable"))
                info(R.drawable.ic_speed, L.z("加速方式", "Acceleration"), "QEMU TCG")
                info(R.drawable.ic_layers, L.z("后台保活", "Background"), L.z("前台服务 + WakeLock", "Foreground service + wake lock"))
            }

            Group(
                L.z("关于", "About"),
                L.z(
                    "界面布局参考 Droidmony（AGPL-3.0，无代码复用）；应用图标同 Berry IPA Runtime（Berry 3 莓果线稿）；界面图标为 Material Symbols（Apache-2.0）。",
                    "Layout modelled on Droidmony (AGPL-3.0, no code reused); app icon shared with Berry IPA Runtime (Berry 3 berry line art); UI icons are Material Symbols (Apache-2.0).",
                ),
            ) {
                tap(R.drawable.ic_license, L.z("开源许可", "Open-source licenses"), L.z("QEMU GPL-2.0 · EDK2 · Termux 组件", "QEMU GPL-2.0 · EDK2 · Termux components")) { route = "licenses" }
                info(R.drawable.ic_info, L.z("应用", "App"), "BerryOS Android $version")
                info(R.drawable.ic_phone_android, L.z("包名", "Package"), ctx.packageName)
            }
        }
    }
}

@Composable
private fun UpdateSection(ctx: Context, updates: UpdateManager?, version: String) {
    val fallbackInfo = remember { MutableStateFlow(UpdateInfo()) }
    val fallbackDownload = remember { MutableStateFlow<UpdateDownload?>(null) }
    val info by (updates?.info ?: fallbackInfo).collectAsState()
    val download by (updates?.download ?: fallbackDownload).collectAsState()
    val rel = info.available

    Group(
        L.z("应用更新", "App updates"),
        L.z(
            "启动时自动连接 GitHub 检查新版本；也可以手动检查、下载 APK 并安装。",
            "Checks GitHub for new versions automatically on launch; you can also check, download the APK and install it here.",
        ),
    ) {
        info(R.drawable.ic_info, L.z("当前版本", "Current version"), "v$version")
        info(
            R.drawable.ic_download, L.z("最新版本", "Latest version"),
            when {
                info.checking -> L.z("检查中…", "Checking…")
                rel != null -> "v${rel.version}"
                info.latestVersion != null -> "v${info.latestVersion}"
                info.checked && info.errorZh == null -> "v$version"
                else -> "—"
            },
        )
        info(
            R.drawable.ic_check_circle, L.z("状态", "Status"),
            when {
                info.checking -> L.z("正在检查更新…", "Checking for updates…")
                rel != null -> L.z("发现新版本 v${rel.version}", "Update v${rel.version} available")
                info.errorZh != null -> L.z("检查失败", "Check failed")
                info.checked -> L.z("已是最新版本", "Up to date")
                else -> L.z("尚未检查", "Not checked yet")
            },
        )
        tap(
            R.drawable.ic_refresh, L.z("检查更新", "Check for updates"),
            if (info.checking) L.z("正在连接 GitHub…", "Contacting GitHub…") else L.z("立即连接 GitHub 检查是否有新版本", "Check GitHub for a new version now"),
            enabled = !info.checking && updates != null,
        ) { updates?.check(true) }
    }
    info.errorZh?.let { Notice(R.drawable.ic_error, L.z(it, info.errorEn ?: it), bad = true) }
    if (rel != null) {
        UpdateReleaseCard(ctx = ctx, rel = rel, currentVersion = info.currentVersion.ifBlank { version }, download = download, updates = updates)
    }
}

@Composable
private fun UpdateReleaseCard(
    ctx: Context,
    rel: AppRelease,
    currentVersion: String,
    download: UpdateDownload?,
    updates: UpdateManager?,
) {
    val s = MaterialTheme.colorScheme
    val h = ButtonDefaults.MediumContainerHeight
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(36.dp),
        colors = CardDefaults.cardColors(containerColor = s.primaryContainer, contentColor = s.onPrimaryContainer),
    ) {
        Column(Modifier.padding(24.dp), Arrangement.spacedBy(16.dp)) {
            Head(
                L.z("发现新版本 v${rel.version}", "Update v${rel.version} available"),
                listOfNotNull(
                    L.z("当前 v$currentVersion", "Installed v$currentVersion"),
                    rel.apkName.takeIf { it.isNotBlank() },
                    rel.sizeBytes.takeIf { it > 0 }?.let { formatBytes(it) },
                ).joinToString(" · "),
                { Art(R.drawable.ic_download, 64.dp, true) },
            )
            if (rel.notes.isNotBlank()) {
                Text(
                    rel.notes.take(1400),
                    style = MaterialTheme.typography.bodyMedium,
                    color = s.onPrimaryContainer,
                )
            }
            val dl = download?.takeIf { it.release.version == rel.version }
            when {
                dl != null && dl.active -> {
                    if (dl.phase == UpdatePhase.VERIFYING) {
                        LinearWavyProgressIndicator({ dl.fraction }, Modifier.fillMaxWidth())
                        Text(
                            L.z("正在校验 SHA-256… ${(dl.fraction * 100).toInt()}%", "Verifying SHA-256… ${(dl.fraction * 100).toInt()}%"),
                            style = MaterialTheme.typography.bodyMediumEmphasized,
                        )
                    } else {
                        LinearWavyProgressIndicator({ dl.fraction }, Modifier.fillMaxWidth())
                        Text(
                            "${(dl.fraction * 100).toInt()}% · ${formatBytes(dl.bytes)} / ${if (dl.total > 0) formatBytes(dl.total) else "?"}",
                            style = MaterialTheme.typography.bodyMediumEmphasized,
                        )
                    }
                }
                dl != null && dl.phase == UpdatePhase.READY -> {
                    if (dl.needsPermission) {
                        Notice(
                            R.drawable.ic_warning,
                            L.z(
                                "请在系统设置中允许「安装未知应用」，返回后再次点击安装。",
                                "Allow \"Install unknown apps\" in system settings, then come back and tap Install again.",
                            ),
                        )
                    } else {
                        Text(
                            if (rel.apkSha256 != null) L.z("更新包已下载并通过 SHA-256 校验。", "The update is downloaded and its SHA-256 digest matches.")
                            else L.z("更新包已下载，可以安装。", "The update is downloaded and ready to install."),
                            style = MaterialTheme.typography.bodyMedium,
                            color = s.onPrimaryContainer.copy(alpha = 0.85f),
                        )
                    }
                    Button(
                        onClick = { updates?.install(dl) },
                        shapes = ButtonDefaults.shapesFor(h),
                        modifier = Modifier.fillMaxWidth().heightIn(h),
                        contentPadding = ButtonDefaults.contentPaddingFor(h),
                    ) {
                        Sign(R.drawable.ic_bolt, modifier = Modifier.size(ButtonDefaults.iconSizeFor(h)))
                        Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(h)))
                        Text(if (dl.needsPermission) L.z("授权并安装", "Allow and install") else L.z("安装更新", "Install update"))
                    }
                }
                dl != null && dl.phase == UpdatePhase.FAILED -> {
                    Text(
                        L.z(dl.errorZh ?: "更新下载失败", dl.errorEn ?: "update download failed"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = s.onPrimaryContainer,
                    )
                    Button(
                        onClick = { updates?.downloadAndInstall() },
                        shapes = ButtonDefaults.shapesFor(h),
                        modifier = Modifier.fillMaxWidth().heightIn(h),
                        contentPadding = ButtonDefaults.contentPaddingFor(h),
                    ) {
                        Sign(R.drawable.ic_refresh, modifier = Modifier.size(ButtonDefaults.iconSizeFor(h)))
                        Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(h)))
                        Text(L.z("重试下载", "Try again"))
                    }
                }
                else -> {
                    Button(
                        onClick = { updates?.downloadAndInstall() },
                        shapes = ButtonDefaults.shapesFor(h),
                        modifier = Modifier.fillMaxWidth().heightIn(h),
                        contentPadding = ButtonDefaults.contentPaddingFor(h),
                    ) {
                        Sign(R.drawable.ic_download, modifier = Modifier.size(ButtonDefaults.iconSizeFor(h)))
                        Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(h)))
                        Text(L.z("下载并安装", "Download and install"))
                    }
                    if (rel.htmlUrl.isNotBlank()) {
                        FilledTonalButton(
                            onClick = {
                                runCatching {
                                    ctx.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(rel.htmlUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                    )
                                }
                            },
                            shapes = ButtonDefaults.shapesFor(h),
                            modifier = Modifier.fillMaxWidth().heightIn(h),
                            contentPadding = ButtonDefaults.contentPaddingFor(h),
                        ) {
                            Sign(R.drawable.ic_open_in_new, modifier = Modifier.size(ButtonDefaults.iconSizeFor(h)))
                            Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(h)))
                            Text(L.z("在浏览器中打开", "Open in browser"))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionSettings(ctx: Context) {
    var tick by remember { mutableIntStateOf(0) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { tick++ }
    val settingsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { tick++ }
    // Reading tick registers the state read, so every answer from the system re-checks all three rows.
    val g = remember(tick) {
        Granted(
            notes = if (Build.VERSION.SDK_INT >= 33) {
                ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            } else {
                ctx.getSystemService(NotificationManager::class.java)?.areNotificationsEnabled() ?: true
            },
            cameraMic = ctx.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED &&
                ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED,
            location = ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED,
        )
    }
    Group(
        L.z("设备权限", "Device permissions"),
        L.z(
            "这些是 Android 运行时权限；设备桥接与镜像内 BerryOS 驱动在阶段 2 接入。",
            "Android runtime permissions; device bridges and guest BerryOS drivers arrive in phase 2.",
        ),
    ) {
        tap(
            R.drawable.ic_notifications, L.z("通知", "Notifications"),
            if (g.notes) L.z("已授权", "Granted") else L.z("点击请求", "Tap to request"),
            end = { Mark(g.notes) },
        ) {
            if (Build.VERSION.SDK_INT >= 33) {
                launcher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
            } else {
                openNotificationSettings(ctx, settingsLauncher)
            }
        }
        tap(
            R.drawable.ic_camera, L.z("摄像头与麦克风", "Camera and microphone"),
            if (g.cameraMic) L.z("已授权", "Granted") else L.z("点击请求", "Tap to request"),
            end = { Mark(g.cameraMic) },
        ) {
            launcher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
        }
        tap(
            R.drawable.ic_wifi, L.z("位置", "Location"),
            if (g.location) L.z("已授权", "Granted") else L.z("点击请求", "Tap to request"),
            end = { Mark(g.location) },
        ) {
            launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }
}