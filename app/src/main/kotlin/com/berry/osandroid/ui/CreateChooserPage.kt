package com.berry.osandroid.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.berry.osandroid.R
import com.berry.osandroid.data.ContainerStore
import com.berry.osandroid.data.DownloadManager
import com.berry.osandroid.data.DownloadState
import com.berry.osandroid.data.ImageEntry
import com.berry.osandroid.data.RemoteRelease
import com.berry.osandroid.data.fetchGitHubReleases

/**
 * "New container" source picker: pick an image already in the library (imported or downloaded),
 * import a new file from the device, or choose an online GitHub image and download it in place.
 */
@Composable
fun CreateChooserPage(
    images: List<ImageEntry>,
    store: ContainerStore,
    downloads: DownloadManager,
    onBack: () -> Unit,
    onImport: () -> Unit,
    onCreate: (ImageEntry) -> Unit,
    onReviewDownload: (String) -> Unit,
    onOnlinePage: () -> Unit,
) {
    var mode by rememberSaveable { mutableStateOf("import") }
    val sorted = remember(images) { images.sortedByDescending { it.addedAt } }
    val containers by store.containers.collectAsState()
    Page(
        title = L.z("新建容器", "New container"),
        back = onBack,
        subtitle = L.z("在线获取镜像，或从镜像库与设备导入", "Get an image online, or pick one from the library or device"),
        large = true,
    ) { pad ->
        PageColumn(pad) {
            Group(L.z("创建方式", "Create from")) {
                choice(
                    R.drawable.ic_lan, L.z("镜像来源", "Image source"),
                    listOf("import" to L.z("导入 / 镜像库", "Import / library"), "online" to L.z("在线下载", "Online")),
                    mode,
                ) { mode = it }
            }
            when (mode) {
                "online" -> OnlineCreateSection(
                    downloads = downloads,
                    onReview = onReviewDownload,
                    onOnlinePage = onOnlinePage,
                )
                else -> ImportCreateSection(
                    images = sorted,
                    containers = containers,
                    onImport = onImport,
                    onCreate = onCreate,
                    onSwitchOnline = { mode = "online" },
                )
            }
        }
    }
}

@Composable
private fun ImportCreateSection(
    images: List<ImageEntry>,
    containers: List<com.berry.osandroid.data.Container>,
    onImport: () -> Unit,
    onCreate: (ImageEntry) -> Unit,
    onSwitchOnline: () -> Unit,
) {
    if (images.isEmpty()) {
        Nothing(
            R.drawable.ic_image,
            L.z("镜像库是空的", "The image library is empty"),
            L.z(
                "从设备导入一个 .img 原始镜像，或在线下载；导入或下载后的镜像会保存在镜像库，可以反复创建容器。",
                "Import a raw .img image from the device or download one online; it is saved in the library and can be reused for more containers.",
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
                    Text(L.z("从设备导入镜像", "Import from device"))
                }
                FilledTonalButton(
                    onClick = onSwitchOnline,
                    modifier = Modifier.heightIn(h),
                    shapes = ButtonDefaults.shapesFor(h),
                    contentPadding = ButtonDefaults.contentPaddingFor(h),
                ) {
                    Sign(R.drawable.ic_download, modifier = Modifier.size(ButtonDefaults.iconSizeFor(h)))
                    Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(h)))
                    Text(L.z("改为在线下载", "Choose online instead"))
                }
            }
        }
        return
    }
    TonalButton(L.z("从设备导入新镜像", "Import a new image"), icon = R.drawable.ic_add, onClick = onImport)
    Notice(
        R.drawable.ic_info,
        L.z(
            "镜像库中的镜像（含已下载和已导入）任选一个创建容器；同一个镜像可以创建多个容器。",
            "Pick any image in the library (downloaded or imported) to create a container; the same image can back several containers.",
        ),
    )
    images.forEach { entry ->
        val used = containers.count { it.imagePath == entry.filePath || (entry.sha256.isNotBlank() && it.sha256 == entry.sha256) }
        key(entry.id) {
            LibraryImageCard(entry = entry, usedCount = used, onCreate = { onCreate(entry) })
        }
    }
}

@Composable
private fun OnlineCreateSection(
    downloads: DownloadManager,
    onReview: (String) -> Unit,
    onOnlinePage: () -> Unit,
) {
    val states by downloads.states.collectAsState()
    var releases by remember { mutableStateOf<List<RemoteRelease>?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(reload) {
        loading = true
        error = null
        releases = null
        try {
            releases = fetchGitHubReleases()
        } catch (e: Exception) {
            error = e.message ?: e.javaClass.simpleName
        } finally {
            loading = false
        }
    }
    when {
        loading -> Surface(Modifier.fillMaxWidth(), RoundedCornerShape(36.dp), color = MaterialTheme.colorScheme.surfaceBright) {
            Row(
                Modifier.padding(24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Busy(36.dp)
                Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                    Text(L.z("正在获取 GitHub 发布列表…", "Loading GitHub releases…"), style = MaterialTheme.typography.titleMediumEmphasized)
                    Text(
                        "github.com/miuiadmin/BerryOS",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        error != null -> {
            Notice(R.drawable.ic_error, L.z("获取发布列表失败：$error", "Could not load releases: $error"), bad = true)
            TonalButton(L.z("重试", "Retry"), icon = R.drawable.ic_refresh) { reload++ }
        }
        releases.isNullOrEmpty() -> {
            Nothing(
                R.drawable.ic_download,
                L.z("没有可下载的镜像", "No downloadable images"),
                L.z(
                    "GitHub 发布里没有找到 .img 镜像。可以前往下载页使用 GitLab 镜像或自定义链接。",
                    "No .img assets were found in the GitHub releases. Use a GitLab mirror or a custom URL on the Download tab.",
                ),
            ) {
                TonalButton(L.z("打开下载页", "Open Download tab"), icon = R.drawable.ic_download, onClick = onOnlinePage)
            }
        }
        else -> {
            val rel = releases!!.first()
            Notice(
                R.drawable.ic_check_circle,
                L.z(
                    "GitHub 最新发布：${rel.tag}${if (rel.title.isNotBlank() && rel.title != rel.tag) " · ${rel.title}" else ""}",
                    "Latest GitHub release: ${rel.tag}${if (rel.title.isNotBlank() && rel.title != rel.tag) " · ${rel.title}" else ""}",
                ),
            )
            rel.images.forEach { img ->
                key(img.id) {
                    val st: DownloadState? = states[img.id]
                    RemoteImageCard(
                        image = img,
                        state = st,
                        onDownload = { downloads.start(img) },
                        onCancel = { downloads.cancel(img.id) },
                        onReview = { st?.pending?.let { onReview(it.id) } },
                        onDiscard = { downloads.discard(img.id) },
                    )
                }
            }
            TonalButton(
                L.z("下载页：更多版本 / GitLab / 自定义链接", "Download tab: more versions / GitLab / custom URL"),
                icon = R.drawable.ic_open_in_new,
                onClick = onOnlinePage,
            )
        }
    }
}
