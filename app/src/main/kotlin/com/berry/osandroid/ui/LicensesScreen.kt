package com.berry.osandroid.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

private data class LicenseDoc(val titleZh: String, val titleEn: String, val asset: String)

private val DOCS = listOf(
    LicenseDoc("完整第三方声明", "Third-party notices", "NOTICE.txt"),
    LicenseDoc("QEMU — GNU GPL v2.0", "QEMU — GNU GPL v2.0", "GPL-2.0.txt"),
    LicenseDoc("Termux 运行库许可说明 — LGPL-2.1", "Termux runtime — LGPL-2.1", "LGPL-2.1.txt"),
    LicenseDoc("EDK2 固件 — BSD-2-Clause-Patent", "EDK2 firmware — BSD-2-Clause-Patent", "BSD-2-Clause-Patent.txt"),
    LicenseDoc("MIT 许可文本", "MIT license text", "MIT.txt"),
    LicenseDoc("Termux 组件清单（96 个包）", "Termux component list (96 packages)", "TERMUX-COMPONENTS.txt"),
)

private val SOURCES = listOf(
    "QEMU source" to "https://github.com/qemu/qemu/tree/v11.1.4",
    "Termux packages" to "https://github.com/termux/termux-packages",
    "EDK2 firmware" to "https://github.com/tianocore/edk2",
)

@Composable
fun LicensesScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    var doc by remember { mutableStateOf<LicenseDoc?>(null) }

    BackHandler {
        if (doc != null) doc = null else onBack()
    }

    val current = doc
    if (current == null) {
        Page(
            title = L.z("开源许可", "Open-source licenses"),
            back = onBack,
            subtitle = L.z("第三方声明与许可证原文", "Third-party notices and license texts"),
        ) { pad ->
            PageColumn(pad) {
                Group(title = L.z("随应用分发的组件", "Components bundled with the app")) {
                    InfoRow(Glyph.Bolt, "QEMU", "11.1.4 · GPL-2.0")
                    InfoRow(Glyph.Cpu, L.z("UEFI 固件", "UEFI firmware"), "AAVMF / OVMF · BSD-2-Clause-Patent")
                    InfoRow(Glyph.Layers, L.z("Termux 运行库", "Termux runtime"), L.z("96 个包 · 见清单", "96 packages · see list"))
                    InfoRow(Glyph.Info, L.z("应用框架", "App framework"), "AndroidX · Compose · Kotlin · Apache-2.0")
                }
                Group(
                    title = L.z("许可证与声明", "Licenses and notices"),
                    note = L.z(
                        "QEMU 以 GPL-2.0 分发：对应源码可从上游地址或本仓库的 tools/fetch-engine.py 获取（它会下载清单中精确版本的 Termux 包）。发布 APK 时请随附源码或有效的书面提供承诺。",
                        "QEMU is distributed under GPL-2.0: corresponding source is available at the upstream URL or through tools/fetch-engine.py in this repository (it fetches the exact Termux package versions in the list). When publishing an APK, attach the source or a valid written offer.",
                    ),
                ) {
                    DOCS.forEach { d ->
                        KitRow(
                            title = L.z(d.titleZh, d.titleEn),
                            icon = Glyph.Logs,
                            subtitle = d.asset,
                            onClick = { doc = d },
                        )
                    }
                }
                Group(title = L.z("上游源码", "Upstream source")) {
                    SOURCES.forEach { (name, url) ->
                        KitRow(
                            title = name,
                            icon = Glyph.Shield,
                            subtitle = url,
                            onClick = { openUrl(ctx, url) },
                        )
                    }
                }
            }
        }
    } else {
        Page(
            title = L.z(current.titleZh, current.titleEn),
            back = { doc = null },
            subtitle = current.asset,
        ) { pad ->
            PageColumn(pad) {
                val text = remember(current.asset) {
                    runCatching {
                        ctx.assets.open("licenses/${current.asset}").bufferedReader().use { it.readText() }
                    }.getOrDefault(L.z("无法读取 ${current.asset}", "Cannot read ${current.asset}"))
                }
                Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceBright) {
                    SelectionContainer {
                        Text(
                            text,
                            style = if (current.asset == "NOTICE.txt" || current.asset == "TERMUX-COMPONENTS.txt") {
                                MaterialTheme.typography.bodyMedium
                            } else {
                                MaterialTheme.typography.bodySmall
                            },
                            fontFamily = if (current.asset == "NOTICE.txt") FontFamily.Default else FontFamily.Monospace,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
                if (current.asset == "NOTICE.txt") {
                    RowButtons(
                        onBack = { doc = null },
                        onOpen = { openUrl(ctx, "https://www.qemu.org/") },
                    )
                }
            }
        }
    }
}

@Composable
private fun RowButtons(onBack: () -> Unit, onOpen: () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TonalButton(L.z("返回", "Back"), onClick = onBack)
        OnwardButton(L.z("打开 QEMU 官网", "Open qemu.org"), icon = Glyph.Shield, onClick = onOpen)
    }
}

private fun openUrl(ctx: Context, url: String) {
    runCatching {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}