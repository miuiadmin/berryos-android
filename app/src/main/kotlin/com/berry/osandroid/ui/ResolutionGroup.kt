package com.berry.osandroid.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.berry.osandroid.R
import com.berry.osandroid.data.DisplayModes

/**
 * Display-resolution editor: built-in `WxH@60Hz` combinations plus a custom `WxH[@Hz]` dialog.
 * The value is stored on the container and passed to BerryOS via fw_cfg `opt/berry/display` on
 * next start (changing it is disabled while the container is running).
 */
@Composable
fun ResolutionGroup(
    current: String,
    enabled: Boolean,
    onChange: (String) -> Unit,
) {
    val canon = DisplayModes.parse(current) ?: DisplayModes.DEFAULT
    var ask by remember { mutableStateOf(false) }
    if (ask) {
        Ask(
            title = L.z("自定义分辨率", "Custom resolution"),
            value = canon,
            hint = "1600x900@60",
            check = { v ->
                if (DisplayModes.parse(v) == null) {
                    L.z(
                        "格式 宽x高[@Hz]，如 1600x900@60；每边 16–32768，显存 ≤ 64 MiB，宽度按 32 对齐",
                        "Use WxH[@Hz], e.g. 1600x900@60; 16–32768 per side, ≤ 64 MiB framebuffer, width aligns to 32",
                    )
                } else null
            },
            close = { ask = false },
        ) { v ->
            ask = false
            DisplayModes.parse(v)?.let(onChange)
        }
    }
    Group(
        L.z("显示", "Display"),
        L.z(
            "当前 ${DisplayModes.summary(canon)}。横屏选「1920×1080 横屏」，竖屏才选「1080×1920 竖屏」；运行中修改会自动重启容器生效。TCG 软渲染下 640×360 最流畅，1080p 更清晰但帧率较低。",
            "Current ${DisplayModes.summary(canon)}. Pick “1920×1080 landscape” for landscape; “1080×1920 portrait” is portrait only. Changes while running restart the container automatically. Under TCG, 640×360 is smoothest; 1080p is sharper but slower.",
        ),
    ) {
        choice(
            R.drawable.ic_screen_rotation, L.z("内置分辨率", "Built-in resolution"),
            DisplayModes.presets.map { it.mode to it.label },
            canon, enabled,
        ) { onChange(it) }
        tap(
            R.drawable.ic_edit, L.z("自定义分辨率", "Custom resolution"),
            if (enabled) {
                L.z("当前 ${DisplayModes.summary(canon)} · 点击输入", "Current ${DisplayModes.summary(canon)} · tap to edit")
            } else {
                L.z("当前 ${DisplayModes.summary(canon)} · 运行中不可修改", "Current ${DisplayModes.summary(canon)} · stop to change")
            },
            enabled = enabled,
            end = {
                if (canon !in DisplayModes.presets.map { it.mode }) {
                    Text(
                        L.z("自定义", "custom"),
                        style = MaterialTheme.typography.labelMediumEmphasized,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            },
        ) { ask = true }
    }
}
