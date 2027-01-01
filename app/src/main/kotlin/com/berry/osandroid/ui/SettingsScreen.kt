package com.berry.osandroid.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    var route by remember { mutableStateOf("") }
    if (route == "licenses") {
        LicensesScreen(onBack = { route = "" })
        return
    }
    Page(
        title = L.z("设置", "Settings"),
        back = onBack,
        subtitle = "BerryOS Android 0.1.0",
    ) { pad ->
        PageColumn(pad) {
            Group(title = L.z("语言", "Language")) {
                SettingCard {
                    Text(L.z("界面语言", "Interface language"), style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = L.lang == Lang.ZH, onClick = { AppState.setLang(ctx, Lang.ZH) }, label = { Text("简体中文") })
                        FilterChip(selected = L.lang == Lang.EN, onClick = { AppState.setLang(ctx, Lang.EN) }, label = { Text("English") })
                    }
                }
            }

            Group(title = L.z("外观", "Appearance")) {
                SettingCard {
                    Text(L.z("深色模式", "Dark mode"), style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = AppState.darkMode == DarkMode.SYSTEM, onClick = { AppState.setDark(ctx, DarkMode.SYSTEM) }, label = { Text(L.z("跟随系统", "System")) })
                        FilterChip(selected = AppState.darkMode == DarkMode.LIGHT, onClick = { AppState.setDark(ctx, DarkMode.LIGHT) }, label = { Text(L.z("浅色", "Light")) })
                        FilterChip(selected = AppState.darkMode == DarkMode.DARK, onClick = { AppState.setDark(ctx, DarkMode.DARK) }, label = { Text(L.z("深色", "Dark")) })
                    }
                }
                KitRow(
                    title = L.z("动态取色", "Dynamic color"),
                    icon = Glyph.Image,
                    subtitle = L.z("Material You：跟随壁纸与系统配色；关闭后使用 BerryOS 品牌配色", "Material You: follow the wallpaper and system palette; off uses the BerryOS brand palette"),
                    trailing = { Switch(checked = AppState.dynamicColor, onCheckedChange = { AppState.setDynamic(ctx, it) }) },
                )
                KitRow(
                    title = L.z("Material 3 Expressive", "Material 3 Expressive"),
                    icon = Glyph.Layers,
                    subtitle = L.z("大圆角卡片、弹性动效与折叠标题栏均来自平台组件", "Large tonal cards, spring motion and collapsing headers come from the platform components"),
                )
            }

            DevicePermissionsSettings()

            Group(title = L.z("关于", "About")) {
                InfoRow(Glyph.Info, L.z("应用", "App"), "BerryOS Android 0.1.0")
                InfoRow(Glyph.Phone, L.z("包名", "Package"), "com.berry.osandroid")
                InfoRow(Glyph.Check, L.z("启动引擎", "Boot engine"), L.z("已打包 · QEMU 11.1.4", "Bundled · QEMU 11.1.4"))
                InfoRow(Glyph.Shield, L.z("设计", "Design"), L.z("布局对标 Droidmony（无代码复用）", "Layout modelled on Droidmony (no code reused)"))
                KitRow(
                    title = L.z("开源许可", "Open-source licenses"),
                    icon = Glyph.Logs,
                    subtitle = L.z("QEMU GPL-2.0 · EDK2 BSD-2-Clause-Patent · Termux 组件", "QEMU GPL-2.0 · EDK2 BSD-2-Clause-Patent · Termux components"),
                    onClick = { route = "licenses" },
                )
            }
            Text(
                L.z(
                    "BerryOS Android 用来在手机上导入、校验并运行 BerryOS 原始镜像。镜像格式由 BerryOS 工具链生成：FAT 引导卷 + UEFI BOOTAA64.EFI/BOOTX64.EFI + KERNEL.ELF + INITRD.BIN/ROOTFS.CPI。",
                    "BerryOS Android imports, verifies and runs BerryOS raw images on a phone. Images come from the BerryOS toolchain: FAT boot volume + UEFI BOOTAA64.EFI/BOOTX64.EFI + KERNEL.ELF + INITRD.BIN/ROOTFS.CPI.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
    }
}

@Composable
private fun SettingCard(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    androidx.compose.material3.Surface(
        Modifier.fillMaxWidth(),
        MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceBright,
    ) {
        androidx.compose.foundation.layout.Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DevicePermissionsSettings() {
    val ctx: Context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { tick++ }
    val rows = listOf(
        Triple(Manifest.permission.CAMERA, Glyph.Camera, L.z("摄像头", "Camera") to "Camera"),
        Triple(Manifest.permission.RECORD_AUDIO, Glyph.Mic, L.z("麦克风", "Microphone") to "Microphone"),
        Triple(Manifest.permission.ACCESS_FINE_LOCATION, Glyph.Location, L.z("位置", "Location") to "Location"),
    )
    Group(
        title = L.z("设备权限", "Device permissions"),
        note = L.z(
            "这些是 Android 运行时权限；引擎内置后，对应的 Camera2 / AudioRecord / Location 桥接才会把它们交给镜像里的 BerryOS 驱动。",
            "These are Android runtime permissions; only when the engine is bundled do the Camera2 / AudioRecord / Location bridges pass them to guest BerryOS drivers.",
        ),
    ) {
        rows.forEach { (perm, glyph, names) ->
            @Suppress("UNUSED_VARIABLE")
            val t = tick
            val ok = ctx.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED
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