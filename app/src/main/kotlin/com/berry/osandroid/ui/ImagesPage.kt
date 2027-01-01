package com.berry.osandroid.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallExtendedFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.berry.osandroid.R
import com.berry.osandroid.data.ContainerStore
import com.berry.osandroid.data.ImageEntry

/**
 * The saved image library: every downloaded and imported image lives here and can be reused to
 * create any number of containers.
 */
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
            IconButton(onClick = onDownload, shapes = IconButtonDefaults.shapes()) {
                Sign(R.drawable.ic_download, L.z("在线下载", "Download online"))
            }
        },
        fab = {
            if (sorted.isNotEmpty()) {
                SmallExtendedFloatingActionButton(
                    text = { Text(L.z("导入镜像", "Import")) },
                    icon = { Sign(R.drawable.ic_add) },
                    onClick = onImport,
                    expanded = fabExpanded,
                )
            }
        },
    ) { p ->
        LazyColumn(
            Modifier.fillMaxSize(),
            listState,
            PaddingValues(16.dp, p.calculateTopPadding() + 8.dp, 16.dp, p.calculateBottomPadding() + FabClearance),
            verticalArrangement = Arrangement.spacedBy(12.dp),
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
                        val h = ButtonDefaults.MediumContainerHeight
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onImport,
                                modifier = Modifier.padding(top = 12.dp).heightIn(h),
                                shapes = ButtonDefaults.shapesFor(h),
                                contentPadding = ButtonDefaults.contentPaddingFor(h),
                            ) {
                                Sign(R.drawable.ic_add, modifier = Modifier.size(ButtonDefaults.iconSizeFor(h)))
                                Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(h)))
                                Text(L.z("导入镜像", "Import image"))
                            }
                            FilledTonalButton(
                                onClick = onDownload,
                                modifier = Modifier.heightIn(h),
                                shapes = ButtonDefaults.shapesFor(h),
                                contentPadding = ButtonDefaults.contentPaddingFor(h),
                            ) {
                                Sign(R.drawable.ic_download, modifier = Modifier.size(ButtonDefaults.iconSizeFor(h)))
                                Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(h)))
                                Text(L.z("在线下载", "Download online"))
                            }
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
    val s = MaterialTheme.colorScheme
    val version = entry.semver?.takeIf { it.isNotBlank() }?.let { "v$it" } ?: entry.versionTag ?: L.z("未标注版本", "unversioned")
    val source = when (entry.source) {
        "downloaded" -> {
            val tag = entry.versionTag?.takeIf { it.isNotBlank() && it.removePrefix("v") != version.removePrefix("v") }
            if (tag != null) L.z("在线下载 · $tag", "Downloaded · $tag") else L.z("在线下载", "Downloaded")
        }
        "legacy" -> L.z("已有镜像", "Existing")
        else -> L.z("本地导入", "Imported")
    }
    val shownName = entry.fileName.let { if (it.length > 40) it.take(37) + "…" else it }
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(36.dp),
        colors = CardDefaults.cardColors(containerColor = s.surfaceBright, contentColor = s.onSurface),
    ) {
        Column(Modifier.padding(24.dp), Arrangement.spacedBy(16.dp)) {
            Head(
                title = editionTitle(entry.edition, entry.abi),
                below = "$version · ${formatBytes(entry.sizeBytes)} · $source\n$shownName",
                circle = { Face(if (entry.abi == "x86_64") "laptop" else "phone", false, 64.dp) },
            )
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text(
                    "SHA-256 ${entry.sha256.take(12)}…",
                    style = MaterialTheme.typography.bodySmall,
                    color = s.onSurfaceVariant,
                )
                if (usedCount > 0) {
                    Text(
                        L.z("$usedCount 个容器使用中", "$usedCount container${if (usedCount == 1) "" else "s"} using"),
                        style = MaterialTheme.typography.bodySmall,
                        color = s.primary,
                    )
                }
            }
            val h = ButtonDefaults.MediumContainerHeight
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = onCreate,
                    shapes = ButtonDefaults.shapesFor(h),
                    modifier = Modifier.weight(1f).heightIn(h),
                    contentPadding = ButtonDefaults.contentPaddingFor(h),
                ) {
                    Sign(R.drawable.ic_add, modifier = Modifier.size(ButtonDefaults.iconSizeFor(h)))
                    Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(h)))
                    Text(L.z("创建容器", "Create container"))
                }
                if (onDelete != null) {
                    FilledTonalButton(
                        onClick = onDelete,
                        enabled = usedCount == 0,
                        shapes = ButtonDefaults.shapesFor(h),
                        modifier = Modifier.heightIn(h),
                        contentPadding = ButtonDefaults.contentPaddingFor(h),
                    ) {
                        Sign(R.drawable.ic_delete, modifier = Modifier.size(ButtonDefaults.iconSizeFor(h)))
                    }
                }
            }
        }
    }
}
