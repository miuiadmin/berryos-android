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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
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

private fun seedLabel(color: Color): String = when (color) {
    Color(0xFFF44847) -> L.z("莓红", "Berry red")
    Color(0xFF007AFF) -> L.z("海蓝", "Blue")
    Color(0xFF34C759) -> L.z("青绿", "Green")
    Color(0xFFAF52DE) -> L.z("葡萄紫", "Purple")
    Color(0xFFFF9500) -> L.z("暖橙", "Orange")
    else -> L.z("玫粉", "Pink")
}

/** The settings tab: what belongs to BerryOS for Android and not to one container. */
@Composable
fun SettingsScreen(
    onBack: (() -> Unit)? = null,
    onOpenLicenses: (() -> Unit)? = null,
) {
    val ctx = LocalContext.current
    var route by rememberSaveable { mutableStateOf("") }
    PrismPageTransition(
        targetState = route,
        isForward = { init, target -> init.isEmpty() && target.isNotEmpty() },
        stateKey = { "settings:$it" },
        label = "settings-sub",
    ) { currentRoute ->
    if (currentRoute == "licenses") {
        LicensesScreen(onBack = { route = "" })
    } else {
    val app = ctx.applicationContext as? BerryApplication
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
    val c = Prism.colors

    Page(L.z("设置", "Settings"), onBack, L.z("BerryOS Android $version", "BerryOS Android $version"), large = true) { pad ->
        PageColumn(pad) {
            PrismCard(
                modifier = Modifier.fillMaxWidth(),
                shape = PrismShapes.group,
                color = c.primaryContainer,
                contentColor = c.onPrimaryContainer,
                padding = PaddingValues(16.dp),
            ) {
                Head(
                    "BerryOS Android",
                    L.z("版本 $version · 在 Android 上运行 BerryOS 镜像", "Version $version · run BerryOS images on Android"),
                    { Art(R.drawable.ic_layers, 52.dp, true) },
                )
            }

            UpdateSection(ctx = ctx, updates = app?.updates, version = version)

            Group(L.z("外观", "Appearance")) {
                segmented(
                    R.drawable.ic_contrast, L.z("深色模式", "Dark mode"),
                    listOf(
                        DarkMode.SYSTEM to L.z("跟随系统", "System"),
                        DarkMode.LIGHT to L.z("浅色", "Light"),
                        DarkMode.DARK to L.z("深色", "Dark"),
                    ),
                    AppState.darkMode,
                ) { AppState.setDark(ctx, it) }
                switch(
                    R.drawable.ic_palette, L.z("动态取色", "Dynamic color"),
                    L.z("跟随系统壁纸取色；点选下方主色时自动切为自定义", "Follow wallpaper palette; tapping an accent below switches to custom"),
                    AppState.dynamicColor,
                ) { AppState.setDynamic(ctx, it) }
                choice(
                    R.drawable.ic_tune, L.z("配色风格", "Color style"),
                    PrismColorStyle.entries.map { it to L.z(it.zh, it.en) },
                    AppState.colorStyle,
                ) { AppState.setColorStyle(ctx, it) }
                custom(
                    R.drawable.ic_palette,
                    L.z("主色", "Accent color"),
                    if (AppState.dynamicColor) {
                        L.z("当前正在使用动态取色 · 点选色块即可切换", "Dynamic color active · tap a swatch to switch")
                    } else {
                        seedLabel(Color(AppState.primarySeed))
                    },
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .graphicsLayer { alpha = if (AppState.dynamicColor) 0.58f else 1f },
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PrismSeedChoices.forEach { (hex, swatchColor) ->
                            val active = !AppState.dynamicColor && AppState.primarySeed == hex
                            Box(
                                Modifier
                                    .size(36.dp)
                                    .prismInteractiveSurface(
                                        shape = CircleShape,
                                        backgroundColor = swatchColor,
                                        look = PrismPressLook.ELASTIC,
                                        maxElasticGrowth = 8.dp,
                                        haptic = PrismHaptic.SELECTION,
                                        role = Role.RadioButton,
                                        onClick = {
                                            AppState.setPrimarySeed(ctx, hex)
                                            AppState.setDynamic(ctx, false)
                                        },
                                    )
                                    .then(
                                        if (active) Modifier.border(2.5.dp, c.text, CircleShape) else Modifier,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (active) {
                                    Sign(R.drawable.ic_check_circle, seedLabel(swatchColor), Modifier.size(18.dp), Color.White)
                                }
                            }
                        }
                    }
                }
                val resolvedTier = Prism.glassTier
                custom(
                    R.drawable.ic_layers,
                    L.z("液态与模糊分级", "Glass & blur tier"),
                    if (AppState.glassTier == PrismGlassTier.AUTO) {
                        L.z(
                            "自动适配本机硬件 · 当前生效：${resolvedTier.zh}",
                            "Auto-graded for this device · active: ${resolvedTier.en}",
                        )
                    } else {
                        L.z(
                            "手动指定：${resolvedTier.zh}（低端机或省电建议选自动或纯净）",
                            "Manual: ${resolvedTier.en} (Auto or Solid recommended for low-RAM / battery)",
                        )
                    },
                ) {
                    PrismChoiceFlow(
                        options = PrismGlassTier.entries.map { it to L.z(it.zh, it.en) },
                        now = AppState.glassTier,
                    ) { AppState.setGlassTier(ctx, it) }
                }
            }

            Group(L.z("语言", "Language")) {
                segmented(
                    R.drawable.ic_description, L.z("界面语言", "Interface language"),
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
                info(R.drawable.ic_screen_rotation, L.z("默认分辨率", "Default resolution"), "640×360@60")
                info(R.drawable.ic_speed, L.z("加速方式", "Acceleration"), "QEMU TCG")
                info(R.drawable.ic_layers, L.z("后台保活", "Background"), L.z("前台服务 + WakeLock", "Foreground service + wake lock"))
            }

            Group(L.z("关于", "About")) {
                tap(R.drawable.ic_license, L.z("开源许可", "Open-source licenses"), L.z("QEMU GPL-2.0 · EDK2 · Termux 组件", "QEMU GPL-2.0 · EDK2 · Termux components")) {
                    if (onOpenLicenses != null) onOpenLicenses() else route = "licenses"
                }
                info(R.drawable.ic_info, L.z("应用", "App"), "BerryOS Android $version")
                info(R.drawable.ic_phone_android, L.z("包名", "Package"), ctx.packageName)
            }
        }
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
    val c = Prism.colors
    PrismCard(
        Modifier.fillMaxWidth(),
        shape = PrismShapes.group,
        color = c.primaryContainer,
        contentColor = c.onPrimaryContainer,
        padding = PaddingValues(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Head(
                L.z("发现新版本 v${rel.version}", "Update v${rel.version} available"),
                listOfNotNull(
                    L.z("当前 v$currentVersion", "Installed v$currentVersion"),
                    rel.apkName.takeIf { it.isNotBlank() },
                    rel.sizeBytes.takeIf { it > 0 }?.let { formatBytes(it) },
                ).joinToString(" · "),
                { Art(R.drawable.ic_download, 52.dp, true) },
            )
            if (rel.notes.isNotBlank()) {
                Text(rel.notes.take(1400), style = PrismType.footnote, color = c.onPrimaryContainer)
            }
            val dl = download?.takeIf { it.release.version == rel.version }
            when {
                dl != null && dl.active -> {
                    PrismProgress(dl.fraction, height = 6.dp)
                    Text(
                        if (dl.phase == UpdatePhase.VERIFYING) {
                            L.z("正在校验 SHA-256… ${(dl.fraction * 100).toInt()}%", "Verifying SHA-256… ${(dl.fraction * 100).toInt()}%")
                        } else {
                            "${(dl.fraction * 100).toInt()}% · ${formatBytes(dl.bytes)} / ${if (dl.total > 0) formatBytes(dl.total) else "?"}"
                        },
                        style = PrismType.footnote.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
                    )
                }
                dl != null && dl.phase == UpdatePhase.READY -> {
                    if (dl.needsPermission) {
                        Notice(
                            R.drawable.ic_warning,
                            L.z(
                                "请在系统设置中允许「安装未知应用」，返回后再次点击安装。",
                                "Allow \"Install unknown apps\" in system settings, then come back and tap Install again.",
                            ),
                            neutral = true,
                        )
                    } else {
                        Text(
                            if (rel.apkSha256 != null) L.z("更新包已下载并通过 SHA-256 校验。", "The update is downloaded and its SHA-256 digest matches.")
                            else L.z("更新包已下载，可以安装。", "The update is downloaded and ready to install."),
                            style = PrismType.footnote,
                            color = c.onPrimaryContainer.copy(alpha = 0.85f),
                        )
                    }
                    PrismButton(
                        if (dl.needsPermission) L.z("授权并安装", "Allow and install") else L.z("安装更新", "Install update"),
                        { updates?.install(dl) },
                        Modifier.fillMaxWidth(),
                        kind = PrismButtonKind.FILLED,
                        icon = R.drawable.ic_bolt,
                    )
                }
                dl != null && dl.phase == UpdatePhase.FAILED -> {
                    Text(
                        L.z(dl.errorZh ?: "更新下载失败", dl.errorEn ?: "update download failed"),
                        style = PrismType.footnote,
                        color = c.onPrimaryContainer,
                    )
                    PrismButton(
                        L.z("重试下载", "Try again"),
                        { updates?.downloadAndInstall() },
                        Modifier.fillMaxWidth(),
                        kind = PrismButtonKind.FILLED,
                        icon = R.drawable.ic_refresh,
                    )
                }
                else -> {
                    PrismButton(
                        L.z("下载并安装", "Download and install"),
                        { updates?.downloadAndInstall() },
                        Modifier.fillMaxWidth(),
                        kind = PrismButtonKind.FILLED,
                        icon = R.drawable.ic_download,
                    )
                    if (rel.htmlUrl.isNotBlank()) {
                        PrismButton(
                            L.z("在浏览器中打开", "Open in browser"),
                            {
                                runCatching {
                                    ctx.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(rel.htmlUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                    )
                                }
                            },
                            Modifier.fillMaxWidth(),
                            kind = PrismButtonKind.TONAL,
                            icon = R.drawable.ic_open_in_new,
                        )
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
