package com.berry.osandroid.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.berry.osandroid.R

private data class LicenseDoc(val titleZh: String, val titleEn: String, val asset: String)

private const val QEMU_SOURCE = "https://github.com/qemu/qemu/tree/v11.1.4"

private val DOCS = listOf(
    LicenseDoc("完整第三方声明", "Third-party notices", "NOTICE.txt"),
    LicenseDoc("QEMU — GNU GPL v2.0", "QEMU — GNU GPL v2.0", "GPL-2.0.txt"),
    LicenseDoc("Termux 运行库 — LGPL-2.1", "Termux runtime — LGPL-2.1", "LGPL-2.1.txt"),
    LicenseDoc("EDK2 固件 — BSD-2-Clause-Patent", "EDK2 firmware — BSD-2-Clause-Patent", "BSD-2-Clause-Patent.txt"),
    LicenseDoc("MIT 许可文本", "MIT license text", "MIT.txt"),
    LicenseDoc("Termux 组件清单（96 个包）", "Termux component list (96 packages)", "TERMUX-COMPONENTS.txt"),
)

private data class Source(val zh: String, val en: String, val url: String)

private val SOURCES = listOf(
    Source("QEMU 源码", "QEMU source", QEMU_SOURCE),
    Source("Termux 软件包", "Termux packages", "https://github.com/termux/termux-packages"),
    Source("EDK2 固件", "EDK2 firmware", "https://github.com/tianocore/edk2"),
)

@Composable
fun LicensesScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    var doc by remember { mutableStateOf<LicenseDoc?>(null) }
    BackHandler { if (doc != null) doc = null else onBack() }

    val current = doc
    if (current == null) {
        Page(L.z("开源许可", "Open-source licenses"), onBack) { pad ->
            PageColumn(pad) {
                // Droidmony's licence card: the app, what it ships, and the two ways onward.
                Surface(Modifier.fillMaxWidth(), RoundedCornerShape(36.dp), MaterialTheme.colorScheme.primaryContainer) {
                    Column(Modifier.padding(24.dp), Arrangement.spacedBy(20.dp)) {
                        Head(
                            "BerryOS Android",
                            "QEMU 11.1.4 · GPL-2.0 · EDK2 · Termux · Apache-2.0",
                            { Art(R.drawable.ic_license, 64.dp, true) },
                        )
                        Text(
                            L.z(
                                "随应用分发 QEMU、UEFI 固件与 Termux 运行库，各组件按各自的许可证分发；第三方声明与许可证原文见下。",
                                "The app bundles QEMU, UEFI firmware and the Termux runtime, each under its own license; the third-party notices and license texts are below.",
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        val h = ButtonDefaults.MediumContainerHeight
                        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { doc = DOCS.first() },
                                modifier = Modifier.weight(1f).heightIn(h),
                                shapes = ButtonDefaults.shapesFor(h),
                                contentPadding = ButtonDefaults.contentPaddingFor(h),
                            ) { ButtonText(L.z("阅读声明", "Read notices")) }
                            FilledTonalButton(
                                onClick = { openUrl(ctx, QEMU_SOURCE) },
                                modifier = Modifier.weight(1f).heightIn(h),
                                shapes = ButtonDefaults.shapesFor(h),
                                contentPadding = ButtonDefaults.contentPaddingFor(h),
                            ) { ButtonText(L.z("QEMU 源码", "QEMU source")) }
                        }
                    }
                }
                Group(L.z("随应用分发的组件", "Components bundled with the app")) {
                    info(R.drawable.ic_bolt, "QEMU", "11.1.4 · GPL-2.0")
                    info(R.drawable.ic_memory, L.z("UEFI 固件", "UEFI firmware"), "AAVMF / OVMF · BSD-2-Clause-Patent")
                    info(R.drawable.ic_layers, L.z("Termux 运行库", "Termux runtime"), L.z("96 个包 · 见清单", "96 packages · see list"))
                    info(R.drawable.ic_info, L.z("应用框架", "App framework"), "AndroidX · Compose · Kotlin · Apache-2.0")
                    info(R.drawable.ic_palette, L.z("图标", "Icons"), "Material Symbols · Apache-2.0")
                }
                Group(
                    L.z("许可证与声明", "Licenses and notices"),
                    L.z(
                        "QEMU 以 GPL-2.0 分发：对应源码可从上游地址或本仓库的 tools/fetch-engine.py 获取（下载清单中精确版本的 Termux 包）。发布 APK 时请随附源码或有效的书面提供承诺。",
                        "QEMU is distributed under GPL-2.0: corresponding source is at the upstream URL or via tools/fetch-engine.py in this repository (it fetches the exact Termux versions in the list). Attach source or a valid written offer when publishing an APK.",
                    ),
                ) {
                    DOCS.forEach { d ->
                        tap(
                            R.drawable.ic_description,
                            L.z(d.titleZh, d.titleEn),
                            d.asset,
                            end = {
                                Sign(
                                    R.drawable.ic_expand_more,
                                    null,
                                    Modifier.turned(),
                                    MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                        ) { doc = d }
                    }
                }
                Group(L.z("上游源码", "Upstream source")) {
                    SOURCES.forEach { src ->
                        tap(R.drawable.ic_open_in_new, L.z(src.zh, src.en), src.url) { openUrl(ctx, src.url) }
                    }
                }
            }
        }
    } else {
        // A document: the title card on top, then the text as paragraphs so long licences scroll
        // lazily and can be selected a block at a time.
        val mono = current.asset != "NOTICE.txt"
        val style = if (current.asset == "NOTICE.txt" || current.asset == "TERMUX-COMPONENTS.txt") {
            MaterialTheme.typography.bodyMedium
        } else {
            MaterialTheme.typography.bodySmall
        }
        val blocks = remember(current.asset) {
            runCatching {
                ctx.assets.open("licenses/${current.asset}").bufferedReader().use { it.readText() }
                    .trim()
                    .split(Regex("\\n\\s*\\n"))
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
            }.getOrElse { listOf(L.z("无法读取 ${current.asset}", "Cannot read ${current.asset}")) }
        }
        Page(L.z(current.titleZh, current.titleEn), { doc = null }, current.asset) { pad ->
            SelectionContainer {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        16.dp,
                        pad.calculateTopPadding() + 8.dp,
                        16.dp,
                        pad.calculateBottomPadding() + 24.dp,
                    ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        Surface(
                            Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                            RoundedCornerShape(36.dp),
                            MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            Column(Modifier.padding(24.dp), Arrangement.spacedBy(20.dp)) {
                                Head(
                                    L.z(current.titleZh, current.titleEn),
                                    current.asset,
                                    { Art(R.drawable.ic_description, 64.dp, true) },
                                )
                                if (current.asset == "NOTICE.txt") {
                                    val h = ButtonDefaults.MediumContainerHeight
                                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                                        FilledTonalButton(
                                            onClick = { doc = null },
                                            modifier = Modifier.weight(1f).heightIn(h),
                                            shapes = ButtonDefaults.shapesFor(h),
                                            contentPadding = ButtonDefaults.contentPaddingFor(h),
                                        ) { ButtonText(L.z("返回", "Back")) }
                                        Button(
                                            onClick = { openUrl(ctx, "https://www.qemu.org/") },
                                            modifier = Modifier.weight(1f).heightIn(h),
                                            shapes = ButtonDefaults.shapesFor(h),
                                            contentPadding = ButtonDefaults.contentPaddingFor(h),
                                        ) { ButtonText(L.z("打开 QEMU 官网", "Open qemu.org")) }
                                    }
                                }
                            }
                        }
                    }
                    items(blocks) { block ->
                        Text(
                            block,
                            Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 8.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = style,
                            fontFamily = if (mono) FontFamily.Monospace else null,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ButtonText(text: String) = Text(
    text,
    style = MaterialTheme.typography.titleMediumEmphasized,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
)

private fun openUrl(ctx: Context, url: String) {
    runCatching {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
