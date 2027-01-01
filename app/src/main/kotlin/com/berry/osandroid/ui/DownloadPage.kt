package com.berry.osandroid.ui

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.berry.osandroid.R
import com.berry.osandroid.data.DownloadManager
import com.berry.osandroid.data.DownloadStage
import com.berry.osandroid.data.DownloadState
import com.berry.osandroid.data.RemoteImage
import com.berry.osandroid.data.RemoteRelease
import com.berry.osandroid.data.ReleaseParsers
import com.berry.osandroid.data.fetchGitHubReleases
import com.berry.osandroid.data.fetchGitLabReleases
import com.berry.osandroid.data.guessEdition
import java.util.Locale

/**
 * Third tab: releases fetched online (GitHub official or a GitLab mirror), one-tap download with
 * live progress (bytes / total / speed / ETA) and automatic verification, plus a direct URL field.
 */
@Composable
fun DownloadPage(downloads: DownloadManager, onReview: (String) -> Unit) {
    val ctx = LocalContext.current
    val states by downloads.states.collectAsState()
    var source by rememberSaveable { mutableStateOf("github") }
    var gitlabProject by rememberSaveable { mutableStateOf(AppState.gitlabProject) }
    var customUrl by rememberSaveable { mutableStateOf("") }
    var releases by remember { mutableStateOf<List<RemoteRelease>?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var selectedTag by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }

    LaunchedEffect(source, reload) {
        loading = true
        error = null
        releases = null
        selectedTag = null
        try {
            val list = if (source == "github") {
                fetchGitHubReleases()
            } else {
                val project = ReleaseParsers.normalizeGitLabProject(gitlabProject)
                if (project.isBlank() || '/' !in project) {
                    throw IllegalArgumentException(L.z("请在下方填写 GitLab 项目路径（group/project）", "Enter a GitLab project path (group/project) below"))
                }
                fetchGitLabReleases(project)
            }
            releases = list
            selectedTag = list.firstOrNull()?.tag
        } catch (e: Exception) {
            error = e.message ?: e.javaClass.simpleName
        } finally {
            loading = false
        }
    }

    Page(
        title = L.z("下载", "Download"),
        back = null,
        subtitle = L.z("在线获取 BerryOS 镜像，一键下载并创建容器", "Get BerryOS images online in one tap"),
        large = true,
        actions = {
            IconButton(onClick = { reload++ }, shapes = IconButtonDefaults.shapes()) {
                Sign(R.drawable.ic_refresh, L.z("刷新", "Refresh"))
            }
        },
    ) { pad ->
        PageColumn(pad) {
            Group(L.z("下载源", "Download source")) {
                choice(
                    R.drawable.ic_lan, L.z("镜像来源", "Source"),
                    listOf("github" to L.z("GitHub 官方", "GitHub official"), "gitlab" to L.z("GitLab 镜像", "GitLab mirror")),
                    source,
                ) {
                    source = it
                }
                info(
                    R.drawable.ic_info, L.z("当前来源", "Current source"),
                    if (source == "github") "github.com/miuiadmin/BerryOS"
                    else ReleaseParsers.normalizeGitLabProject(gitlabProject).ifBlank { "gitlab.com" },
                )
            }

            if (source == "gitlab") {
                Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceBright) {
                    Column(Modifier.padding(16.dp), Arrangement.spacedBy(10.dp)) {
                        Text(L.z("GitLab 项目路径", "GitLab project path"), style = MaterialTheme.typography.titleMedium)
                        OutlinedTextField(
                            value = gitlabProject,
                            onValueChange = { gitlabProject = it.take(160) },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("group/project 或 https://gitlab.com/group/project") },
                            singleLine = true,
                            shape = MaterialTheme.shapes.large,
                        )
                        TonalButton(L.z("保存并加载", "Save and load"), icon = R.drawable.ic_refresh) {
                            AppState.setGitlabProject(ctx, gitlabProject)
                            reload++
                        }
                        Text(
                            L.z(
                                "GitLab 模式读取项目 Releases 中的 .img 资源链接（assets.links）；项目需把镜像作为 Release 资产发布。",
                                "GitLab mode reads .img asset links from the project's Releases (assets.links); images must be published as release assets.",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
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
                            Text(L.z("正在获取发布列表…", "Loading releases…"), style = MaterialTheme.typography.titleMediumEmphasized)
                            Text(
                                if (source == "github") "github.com/miuiadmin/BerryOS" else "gitlab.com/${ReleaseParsers.normalizeGitLabProject(gitlabProject)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                error != null -> {
                    Notice(
                        R.drawable.ic_error,
                        L.z("获取发布列表失败：$error", "Could not load releases: $error"),
                        bad = true,
                    )
                    TonalButton(L.z("重试", "Retry"), icon = R.drawable.ic_refresh) { reload++ }
                }
                releases.isNullOrEmpty() -> Nothing(
                    R.drawable.ic_download,
                    L.z("没有可下载的镜像", "No downloadable images"),
                    L.z(
                        "该来源的 Releases 里没有找到 .img 镜像资源。可以换一个来源，或在下方粘贴镜像直链。",
                        "No .img assets were found in this source's Releases. Try another source or paste a direct image URL below.",
                    ),
                )
                else -> {
                    val list = releases!!
                    val rel = list.firstOrNull { it.tag == selectedTag } ?: list.first()
                    if (list.size > 1) {
                        Group(L.z("版本", "Release")) {
                            choice(
                                R.drawable.ic_layers, L.z("选择版本", "Choose release"),
                                list.map { it.tag to it.tag },
                                rel.tag,
                            ) { selectedTag = it }
                        }
                    } else {
                        Notice(
                            R.drawable.ic_check_circle,
                            L.z("最新发布：${rel.tag}${if (rel.title.isNotBlank() && rel.title != rel.tag) " · ${rel.title}" else ""}", "Latest release: ${rel.tag}${if (rel.title.isNotBlank() && rel.title != rel.tag) " · ${rel.title}" else ""}"),
                        )
                    }
                    rel.images.forEach { img ->
                        key(img.id) {
                            val st = states[img.id]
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
                }
            }

            // Direct URL
            Text(
                L.z("自定义链接", "Custom URL"),
                Modifier.padding(start = 8.dp),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.titleSmallEmphasized,
            )
            Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceBright) {
                Column(Modifier.padding(16.dp), Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = customUrl,
                        onValueChange = { customUrl = it.trim().take(500) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(L.z("镜像直链（.img）", "Direct image URL (.img)")) },
                        placeholder = { Text("https://…/berryos.img") },
                        singleLine = true,
                        shape = MaterialTheme.shapes.large,
                    )
                    val h = ButtonDefaults.MediumContainerHeight
                    Button(
                        onClick = {
                            val url = customUrl.trim()
                            if (url.isNotBlank()) {
                                val name = url.substringBefore('?').substringAfterLast('/').ifBlank { "image.img" }
                                val abi = ReleaseParsers.abiOf(name)
                                downloads.start(
                                    RemoteImage(
                                        id = "custom:" + url.hashCode().toUInt().toString(16),
                                        fileName = name,
                                        versionTag = L.z("自定义", "custom"),
                                        edition = guessEdition(name, abi),
                                        abi = abi,
                                        sizeBytes = 0L,
                                        url = url,
                                        source = "custom",
                                    ),
                                )
                            }
                        },
                        enabled = customUrl.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().heightIn(h),
                        shapes = ButtonDefaults.shapesFor(h),
                        contentPadding = ButtonDefaults.contentPaddingFor(h),
                    ) {
                        Sign(R.drawable.ic_download, modifier = Modifier.size(ButtonDefaults.iconSizeFor(h)))
                        Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(h)))
                        Text(L.z("下载此链接", "Download this URL"))
                    }
                }
            }
            states.values.filter { it.image.source == "custom" }.forEach { st ->
                key(st.image.id) {
                    RemoteImageCard(
                        image = st.image,
                        state = st,
                        onDownload = { downloads.start(st.image) },
                        onCancel = { downloads.cancel(st.image.id) },
                        onReview = { st.pending?.let { onReview(it.id) } },
                        onDiscard = { downloads.discard(st.image.id) },
                    )
                }
            }
        }
    }
}

@Composable
internal fun RemoteImageCard(
    image: RemoteImage,
    state: DownloadState?,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onReview: () -> Unit,
    onDiscard: () -> Unit,
) {
    val stage = state?.stage
    val active = stage == DownloadStage.DOWNLOADING || stage == DownloadStage.VERIFYING
    val done = stage == DownloadStage.DONE
    val failed = stage == DownloadStage.FAILED
    val s = MaterialTheme.colorScheme
    val back by animateColorAsState(
        when {
            active || done -> s.primaryContainer
            failed -> s.errorContainer
            else -> s.surfaceBright
        },
        MaterialTheme.motionScheme.slowEffectsSpec(),
        label = "dl-card",
    )
    val fore = when {
        active || done -> s.onPrimaryContainer
        failed -> s.onErrorContainer
        else -> s.onSurface
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(36.dp),
        colors = CardDefaults.cardColors(containerColor = back, contentColor = fore),
    ) {
        Column(Modifier.padding(24.dp), Arrangement.spacedBy(16.dp)) {
            Head(
                title = editionTitle(image.edition, image.abi),
                below = when {
                    done -> L.z("${formatBytes(image.sizeBytes)} · 已下载并通过校验，保存在镜像库", "${formatBytes(image.sizeBytes)} · downloaded, verified and saved to the library")
                    active -> L.z("${image.versionTag} · ${formatBytes(if (image.sizeBytes > 0) image.sizeBytes else state?.total ?: 0L)}", "${image.versionTag} · ${formatBytes(if (image.sizeBytes > 0) image.sizeBytes else state?.total ?: 0L)}")
                    else -> buildString {
                        append(image.versionTag)
                        if (image.sizeBytes > 0) append(" · ").append(formatBytes(image.sizeBytes))
                        image.sha256?.let { append(" · sha256 ").append(it.take(12)).append("…") }
                    }
                },
                circle = { Face(image.kind, active || done, 64.dp) },
            )
            when (stage) {
                DownloadStage.DOWNLOADING -> {
                    val frac = state?.fraction ?: 0f
                    LinearWavyProgressIndicator({ frac }, Modifier.fillMaxWidth())
                    val total = state?.total ?: 0L
                    val bytes = state?.bytes ?: 0L
                    val speed = state?.speedBps ?: 0L
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            "${(frac * 100).toInt()}% · ${formatBytes(bytes)} / ${if (total > 0) formatBytes(total) else "?"}",
                            style = MaterialTheme.typography.bodyMediumEmphasized,
                        )
                        val eta = if (total > 0 && speed > 0 && bytes < total) " · " + L.z("剩余 ", "left ") + duration((total - bytes) / speed) else ""
                        Text(
                            (if (speed > 0) "${formatBytes(speed)}/s" else L.z("连接中…", "connecting…")) + eta,
                            style = MaterialTheme.typography.bodySmall,
                            color = fore.copy(alpha = 0.8f),
                            maxLines = 1,
                        )
                    }
                }
                DownloadStage.VERIFYING -> {
                    val vp = state?.verifyProgress ?: 0f
                    LinearWavyProgressIndicator({ vp }, Modifier.fillMaxWidth())
                    Text(
                        L.z("正在校验镜像… ${(vp * 100).toInt()}%", "Verifying image… ${(vp * 100).toInt()}%"),
                        style = MaterialTheme.typography.bodyMediumEmphasized,
                    )
                }
                DownloadStage.FAILED -> {
                    Text(
                        L.z(state?.errorZh ?: "下载失败", state?.errorEn ?: "download failed"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = fore.copy(alpha = 0.9f),
                    )
                }
                DownloadStage.CANCELLED -> {
                    Text(L.z("已取消", "Cancelled"), style = MaterialTheme.typography.bodyMedium, color = fore.copy(alpha = 0.8f))
                }
                else -> Unit
            }
            val h = ButtonDefaults.MediumContainerHeight
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (active) {
                    FilledTonalButton(
                        onClick = onCancel,
                        shapes = ButtonDefaults.shapesFor(h),
                        modifier = Modifier.weight(1f).heightIn(h),
                        contentPadding = ButtonDefaults.contentPaddingFor(h),
                    ) {
                        Sign(R.drawable.ic_close, modifier = Modifier.size(ButtonDefaults.iconSizeFor(h)))
                        Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(h)))
                        Text(L.z("取消下载", "Cancel"))
                    }
                } else if (done) {
                    Button(
                        onClick = onReview,
                        shapes = ButtonDefaults.shapesFor(h),
                        modifier = Modifier.weight(1f).heightIn(h),
                        contentPadding = ButtonDefaults.contentPaddingFor(h),
                    ) {
                        Sign(R.drawable.ic_add, modifier = Modifier.size(ButtonDefaults.iconSizeFor(h)))
                        Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(h)))
                        Text(L.z("创建容器", "Create container"))
                    }
                    FilledTonalButton(
                        onClick = onDiscard,
                        shapes = ButtonDefaults.shapesFor(h),
                        modifier = Modifier.heightIn(h),
                        contentPadding = ButtonDefaults.contentPaddingFor(h),
                    ) {
                        Sign(R.drawable.ic_delete, modifier = Modifier.size(ButtonDefaults.iconSizeFor(h)))
                    }
                } else {
                    Button(
                        onClick = onDownload,
                        shapes = ButtonDefaults.shapesFor(h),
                        modifier = Modifier.weight(1f).heightIn(h),
                        contentPadding = ButtonDefaults.contentPaddingFor(h),
                    ) {
                        Sign(if (failed) R.drawable.ic_refresh else R.drawable.ic_download, modifier = Modifier.size(ButtonDefaults.iconSizeFor(h)))
                        Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(h)))
                        Text(if (failed) L.z("重试", "Retry") else L.z("下载", "Download"))
                    }
                }
            }
        }
    }
}

@Composable
internal fun editionTitle(edition: String, abi: String): String {
    val e = when (edition) {
        "desktop" -> L.z("桌面版", "Desktop")
        "core" -> L.z("核心版", "Core")
        "preview" -> L.z("预览版", "Preview")
        "diagnostics" -> L.z("诊断版", "Diagnostics")
        "headless" -> L.z("无头版", "Headless")
        "shell" -> L.z("命令行版", "Shell")
        else -> edition
    }
    return "$e · $abi"
}

private fun duration(seconds: Long): String {
    val s = seconds.coerceAtLeast(0)
    return if (s >= 3600) String.format(Locale.US, "%d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60)
    else String.format(Locale.US, "%d:%02d", s / 60, s % 60)
}