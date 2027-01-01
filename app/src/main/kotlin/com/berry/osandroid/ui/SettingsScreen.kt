package com.berry.osandroid.ui

import android.Manifest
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.berry.osandroid.BerryApplication
import com.berry.osandroid.R

/** The second tab: what belongs to BerryOS for Android and not to one container. */
@Composable
fun SettingsScreen(onBack: (() -> Unit)? = null) {
    val ctx = LocalContext.current
    var route by remember { mutableStateOf("") }
    if (route == "licenses") {
        LicensesScreen(onBack = { route = "" })
        return
    }
    val app = ctx.applicationContext as? BerryApplication
    val containers = app?.store?.containers?.value ?: emptyList()
    val free = remember { StatFs(ctx.filesDir.absolutePath).availableBytes }

    Page(L.z("设置", "Settings"), onBack, null, large = true) { pad ->
        PageColumn(pad) {
            Surface(Modifier.fillMaxWidth(), RoundedCornerShape(36.dp), MaterialTheme.colorScheme.primaryContainer) {
                Box(Modifier.padding(24.dp)) {
                    Head(
                        "BerryOS Android",
                        L.z("版本 0.1.0 · 在 Android 上运行 BerryOS 镜像", "Version 0.1.0 · run BerryOS images on Android"),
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
                info(R.drawable.ic_layers, L.z("容器", "Containers"), L.z("${containers.size} 个", "${containers.size}"))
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
                info(R.drawable.ic_info, L.z("应用", "App"), "BerryOS Android 0.1.0")
                info(R.drawable.ic_phone_android, L.z("包名", "Package"), "com.berry.osandroid")
            }
        }
    }
}

@Composable
private fun PermissionSettings(ctx: Context) {
    var tick by remember { mutableIntStateOf(0) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { tick++ }
    val t = tick
    val notes = if (Build.VERSION.SDK_INT >= 33) ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED else true
    val cam = ctx.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    val mic = ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    val loc = ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    @Suppress("UNUSED_VARIABLE")
    val unused = t
    Group(
        L.z("设备权限", "Device permissions"),
        L.z(
            "这些是 Android 运行时权限；设备桥接与镜像内 BerryOS 驱动在阶段 2 接入。",
            "Android runtime permissions; device bridges and guest BerryOS drivers arrive in phase 2.",
        ),
    ) {
        tap(R.drawable.ic_notifications, L.z("通知", "Notifications"), if (notes) L.z("已授权", "Granted") else L.z("未授权", "Not granted"), end = { Mark(notes) }) {
            launcher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
        }
        tap(R.drawable.ic_camera, L.z("摄像头与麦克风", "Camera and microphone"), if (cam && mic) L.z("已授权", "Granted") else L.z("未授权", "Not granted"), end = { Mark(cam && mic) }) {
            launcher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
        }
        tap(R.drawable.ic_wifi, L.z("位置", "Location"), if (loc) L.z("已授权", "Granted") else L.z("未授权", "Not granted"), end = { Mark(loc) }) {
            launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }
}
