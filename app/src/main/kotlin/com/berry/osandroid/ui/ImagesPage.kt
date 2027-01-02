package com.berry.osandroid.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.berry.osandroid.R
import com.berry.osandroid.data.ContainerStore
import com.berry.osandroid.data.ImageEntry

@Composable
fun ImagesPage(
    store: ContainerStore,
    onImport: () -> Unit,
    onDownload: () -> Unit,
    onCreate: (ImageEntry) -> Unit,
) {
    val images by store.images.collectAsState()
    val containers by store.containers.collectAsState()
    val listState = rememberLazyListState()
    var askDelete by remember { mutableStateOf<ImageEntry?>(null) }
    val fabExpanded by remember(listState) { derivedStateOf { listState.firstVisibleItemIndex == 0 } }
    val sorted = remember(images) { images.sortedByDescending { it.addedAt } }
    val c = Prism.colors

    askDelete?.let { entry ->
        Sure(
            L.z("删除镜像？", "Delete image?"),
            L.z(
                "「${entry.fileName}」（${formatBytes(entry.sizeBytes)}）会从设备上删除，无法恢复。",
                "\"${entry.fileName}\" (${formatBytes(entry.sizeBytes)}) will be removed from this device. This cannot be undone.",
            ),
            L.z("删除", "Delete"),
            danger = true,
            close = { askDelete = null },
        ) {
            store.removeImage(entry.id)
        }
    }

    val subtitle = when (sorted.size) {
        0 -> null
        1 -> L.z("已保存 1 个镜像 · 可重复创建容器", "1 saved image · reusable")
        else -> L.z("已保存 ${sorted.size} 个镜像 · 可重复创建容器", "${sorted.size} saved images · reusable")
    }
    Page(
        title = L.z("镜像", "Images"),
        back = null,
        subtitle = subtitle,
        large = true,
        actions = {
            PrismBarButton(
                R.drawable.ic_download,
                L.z("在线下载", "Download online"),
                onDownload,
            )
        },
        fab = {
            if (sorted.isNotEmpty()) {
                PrismFab(
                    text = L.z("导入镜像", "Import"),
                    icon = R.drawable.ic_add,
                    expanded = fabExpanded,
                    onClick = onImport,
                )
            }
        },
    ) { p ->
        val margin = Prism.insets.pageMargin
        val collapse = LocalPrismCollapseState.current
        val scrolledDown by remember(listState) {
            derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0 }
        }
        LaunchedEffect(scrolledDown, collapse?.maxOffset) {
            collapse?.ensureCollapsedIfScrolled(scrolledDown)
        }
        val bottomPad = p.calculateBottomPadding() + if (sorted.isNotEmpty()) FabClearance else 16.dp
        LazyColumn(
            Modifier.fillMaxSize(),
            listState,
            PaddingValues(margin, p.calculateTopPadding() + 6.dp, margin, bottomPad),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (sorted.isEmpty()) {
                item {
                    Nothing(
                        R.drawable.ic_image,
                        L.z("还没有镜像", "No images yet"),
                        L.z(
                            "在线下载或从设备导入的 .img 原始镜像都会保存在这里。同一个镜像可以反复用来创建容器，不必重新下载或导入。",
                            "Downloaded and imported raw .img images are kept here. Reuse the same image for as many containers as you like without downloading or importing it again.",
                        ),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            PrismButton(
                                L.z("导入镜像", "Import image"),
                                onImport,
                                Modifier.fillMaxWidth(),
                                kind = PrismButtonKind.FILLED,
                                icon = R.drawable.ic_add,
                                height = 48.dp,
                            )
                            PrismButton(
                                L.z("在线下载", "Download online"),
                                onDownload,
                                Modifier.fillMaxWidth(),
                                kind = PrismButtonKind.TONAL,
                                icon = R.drawable.ic_download,
                                height = 48.dp,
                            )
                        }
                    }
                }
            }
            items(sorted, key = { it.id }) { entry ->
                val used = containers.count { it.imagePath == entry.filePath || (entry.sha256.isNotBlank() && it.sha256 == entry.sha256) }
                LibraryImageCard(
                    entry = entry,
                    usedCount = used,
                    onCreate = { onCreate(entry) },
                    onDelete = { askDelete = entry },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
}

/** Card for one image in the library, shared by the Images tab and the create chooser. */
@Composable
fun LibraryImageCard(
    entry: ImageEntry,
    usedCount: Int = 0,
    onCreate: () -> Unit,
    onDelete: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val c = Prism.colors
    val version = entry.semver?.takeIf { it.isNotBlank() }?.let { "v$it" } ?: entry.versionTag ?: L.z("未标注版本", "unversioned")
    val source = when (entry.source) {
        "downloaded" -> {
            val tag = entry.versionTag?.takeIf { it.isNotBlank() && it.removePrefix("v") != version.removePrefix("v") }
            if (tag != null) L.z("在线下载 · $tag", "Downloaded · $tag") else L.z("在线下载", "Downloaded")
        }
        "legacy" -> L.z("已有镜像", "Existing")
        else -> L.z("本地导入", "Imported")
    }
    PrismCard(
        modifier = modifier.fillMaxWidth(),
        shape = PrismShapes.card,
        color = c.card,
        padding = PaddingValues(16.dp),
        onClick = onCreate,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Head(
                title = editionTitle(entry.edition, entry.abi),
                below = "$version · ${formatBytes(entry.sizeBytes)} · $source",
                circle = { Face(if (entry.abi == "x86_64") "laptop" else "phone", false, 52.dp) },
            )
            Text(
                entry.fileName,
                style = PrismType.mono,
                color = c.secondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text("SHA-256 ${entry.sha256.take(12)}…", style = PrismType.caption1, color = c.secondaryText)
                if (usedCount > 0) {
                    PrismTag(
                        L.z("$usedCount 个容器使用中", "$usedCount container${if (usedCount == 1) "" else "s"} using"),
                        background = c.primaryContainer,
                        contentColor = c.onPrimaryContainer,
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                PrismButton(
                    L.z("创建容器", "Create container"),
                    onCreate,
                    Modifier.weight(1f),
                    kind = PrismButtonKind.FILLED,
                    icon = R.drawable.ic_add,
                )
                if (onDelete != null) {
                    PrismButton(
                        L.z("删除", "Delete"),
                        onDelete,
                        kind = PrismButtonKind.TONAL,
                        icon = R.drawable.ic_delete,
                        enabled = usedCount == 0,
                    )
                }
            }
        }
    }
}
