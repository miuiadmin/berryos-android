package com.berry.osandroid.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.berry.osandroid.R
import com.berry.osandroid.data.DisplayModes

/**
 * Display-resolution editor: 4 featured presets inline + full landscape/portrait picker dialog +
 * custom `WxH[@Hz]` dialog. Changes apply automatically (restarting the container when running).
 */
@Composable
fun ResolutionGroup(
    current: String,
    enabled: Boolean,
    onChange: (String) -> Unit,
) {
    val canon = DisplayModes.parse(current) ?: DisplayModes.DEFAULT
    var askCustom by remember { mutableStateOf(false) }
    var showAllPresets by remember { mutableStateOf(false) }
    val allPresetModes = remember { DisplayModes.presets.map { it.mode }.toSet() }
    val isCustom = canon !in allPresetModes

    if (askCustom) {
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
            close = { askCustom = false },
        ) { v ->
            askCustom = false
            DisplayModes.parse(v)?.let(onChange)
        }
    }

    if (showAllPresets) {
        PrismDialog(onDismiss = { showAllPresets = false }) {
            Text(
                L.z("全部预设分辨率", "All resolution presets"),
                style = PrismType.headline,
                color = Prism.colors.text,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(14.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    L.z("横屏预设", "Landscape"),
                    style = PrismType.footnote,
                    color = Prism.colors.secondaryText,
                )
                PrismChoiceFlow(
                    options = DisplayModes.presets.filter { !it.portrait }.map { it.mode to L.z(it.label, it.labelEn) },
                    now = canon,
                    enabled = enabled,
                ) { mode ->
                    showAllPresets = false
                    onChange(mode)
                }
                Text(
                    L.z("竖屏预设", "Portrait"),
                    style = PrismType.footnote,
                    color = Prism.colors.secondaryText,
                )
                PrismChoiceFlow(
                    options = DisplayModes.presets.filter { it.portrait }.map { it.mode to L.z(it.label, it.labelEn) },
                    now = canon,
                    enabled = enabled,
                ) { mode ->
                    showAllPresets = false
                    onChange(mode)
                }
            }
            Spacer(Modifier.height(16.dp))
            PrismButton(
                L.z("关闭", "Close"),
                { showAllPresets = false },
                Modifier.fillMaxWidth(),
                kind = PrismButtonKind.TONAL,
                height = 46.dp,
            )
        }
    }

    Group(
        L.z("显示", "Display"),
        L.z(
            "运行中修改会自动重启容器生效。TCG 软渲染下 640×360 最流畅，1080p 更清晰但帧率较低。",
            "Changes while running restart the container automatically. Under TCG, 640×360 is smoothest; 1080p is sharper but slower.",
        ),
    ) {
        choice(
            R.drawable.ic_screen_rotation,
            L.z("常用分辨率", "Recommended"),
            DisplayModes.featuredPresets.map { it.mode to L.z(it.label, it.labelEn) },
            canon,
            enabled,
        ) { onChange(it) }
        tap(
            R.drawable.ic_tune,
            L.z("更多预设", "More presets"),
            L.z("横屏与竖屏共 ${DisplayModes.presets.size} 组内置组合", "${DisplayModes.presets.size} landscape & portrait presets"),
            enabled = enabled,
            end = if (!isCustom && canon !in DisplayModes.featuredPresets.map { it.mode }) {
                { PrismTag(DisplayModes.label(canon), background = Prism.colors.primaryContainer, contentColor = Prism.colors.onPrimaryContainer) }
            } else null,
            showChevron = true,
        ) { showAllPresets = true }
        tap(
            R.drawable.ic_edit,
            L.z("自定义分辨率", "Custom resolution"),
            L.z("当前 ${DisplayModes.summary(canon)}", "Current ${DisplayModes.summary(canon)}"),
            enabled = enabled,
            end = if (isCustom) {
                { PrismTag(L.z("自定义", "Custom"), background = Prism.colors.primaryContainer, contentColor = Prism.colors.onPrimaryContainer) }
            } else null,
            showChevron = true,
        ) { askCustom = true }
    }
}
