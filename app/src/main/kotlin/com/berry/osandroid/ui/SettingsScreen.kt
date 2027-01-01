package com.berry.osandroid.ui

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.StatFs
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.berry.osandroid.BerryApplication
import com.berry.osandroid.R
import com.berry.osandroid.data.Container
import kotlinx.coroutines.flow.MutableStateFlow

/** What the grant rows show; re-read whenever a request comes back. */
private data class Granted(val notes: Boolean, val cameraMic: Boolean, val location: Boolean)

/** The second tab: what belongs to BerryOS for Android and not to one container. */
@Composable
fun SettingsScreen(onBack: (() -> Unit)? = null) {
    val ctx = LocalContext.current
    var route by rememberSaveable { mutableStateOf("") }
    if (route == "licenses") {
        LicensesScreen(onBack = { route = "" })
        return
    }
    val app = ctx.applicationContext as? BerryApplication
    // The store's StateFlow: the container count follows imports and deletions without a redraw.
    val none = remember { MutableStateFlow(emptyList<Container>()) }
    val source = app?.store?.containers ?: none
    val containers by source.collectAsState()
    val free = remember { runCatching { StatFs(ctx.filesDir.absolutePath).availableBytes }.getOrDefault(0L) }
    val version = remember { appVersionName(ctx) }
    val count = containers.size
    val countText = L.z("$count 个", if (count == 1) "1 container" else "$count containers")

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
                info(R.drawable.ic_storage, L.z("可用空间", "Free space"), formatBytes(free))
            }

            Group(L.z("引擎", "Engine")) {
                info(R.drawable.ic_bolt, "QEMU", L.z("11.1.4 · 已打包", "11.1.4 · bundled"))
                info(R.drawable.ic_speed, L.z("加速方式", "Acceleration"), "QEMU TCG")
                info(R.drawable.ic_layers, L.z("后台保活", "Background"), L.z("前台服务 + WakeLock", "Foreground service + wake lock"))
            }

            Group(
                L.z("关于", "About"),
                L.z(
                    "界面布局参考 Droidmony（AGPL-3.0，无代码复用）；图标为 Material Symbols（Apache-2.0）。",
                    "Layout modelled on Droidmony (AGPL-3.0, no code reused); icons are Material Symbols (Apache-2.0).",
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
