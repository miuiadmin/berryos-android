package com.berry.osandroid.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** An image offered by an online release source (GitHub / GitLab / custom URL). */
data class RemoteImage(
    val id: String,
    val fileName: String,
    val versionTag: String,
    val edition: String,
    val abi: String,
    val sizeBytes: Long,
    val url: String,
    val sha256: String? = null,
    val source: String = "github",
) {
    val kind: String get() = if (abi == "x86_64") "laptop" else "phone"
}

data class RemoteRelease(
    val tag: String,
    val title: String,
    val publishedAt: String,
    val images: List<RemoteImage>,
)

/** Pure parsers for release APIs so they can be unit-tested without network. */
object ReleaseParsers {
    fun abiOf(name: String): String {
        val l = name.lowercase()
        return when {
            "x86_64" in l || "x86-64" in l || "amd64" in l -> "x86_64"
            "arm64" in l || "aarch64" in l -> "arm64"
            else -> "unknown"
        }
    }

    /** Only the bootable raw disk images; skips `.data.img`, manifests, checksums and logs. */
    fun isImageAsset(name: String): Boolean {
        val l = name.lowercase()
        return l.endsWith(".img") && !l.contains(".data.img") && !l.contains(".bundle") && !l.contains(".sha256")
    }

    fun priority(edition: String, abi: String, name: String): Int {
        val l = name.lowercase()
        return when {
            edition == "desktop" && abi == "arm64" -> 0
            edition == "core" && abi == "arm64" -> 1
            "preview" in l -> 2
            edition == "core" && abi == "x86_64" -> 3
            edition == "diagnostics" -> 4
            else -> 5
        }
    }

    fun sortImages(images: List<RemoteImage>): List<RemoteImage> =
        images.sortedWith(compareBy({ priority(it.edition, it.abi, it.fileName) }, { it.fileName }))

    /** Parses GitHub `/repos/{owner}/{repo}/releases` JSON. */
    fun fromGitHub(json: String): List<RemoteRelease> {
        val arr = JSONArray(json)
        val out = ArrayList<RemoteRelease>()
        for (i in 0 until arr.length()) {
            val r = arr.getJSONObject(i)
            if (r.optBoolean("draft", false)) continue
            val tag = r.optString("tag_name").ifBlank { continue }
            val title = r.optString("name").ifBlank { tag }
            val assets = r.optJSONArray("assets") ?: continue
            val images = ArrayList<RemoteImage>()
            for (j in 0 until assets.length()) {
                val a = assets.getJSONObject(j)
                val name = a.optString("name")
                if (!isImageAsset(name)) continue
                val url = a.optString("browser_download_url").ifBlank { a.optString("url") }
                if (url.isBlank()) continue
                val abi = abiOf(name)
                val digest = a.optString("digest").removePrefix("sha256:").takeIf { it.length == 64 }
                images += RemoteImage(
                    id = "gh:$tag/$name",
                    fileName = name,
                    versionTag = tag,
                    edition = guessEdition(name, abi),
                    abi = abi,
                    sizeBytes = a.optLong("size", 0L),
                    url = url,
                    sha256 = digest,
                    source = "github",
                )
            }
            if (images.isNotEmpty()) {
                out += RemoteRelease(tag, title, r.optString("published_at"), sortImages(images))
            }
        }
        return out
    }

    /** Parses GitLab `/projects/{id}/releases` JSON (assets.links). */
    fun fromGitLab(json: String): List<RemoteRelease> {
        val arr = JSONArray(json)
        val out = ArrayList<RemoteRelease>()
        for (i in 0 until arr.length()) {
            val r = arr.getJSONObject(i)
            val tag = r.optString("tag_name").ifBlank { continue }
            val title = r.optString("name").ifBlank { tag }
            val links = r.optJSONObject("assets")?.optJSONArray("links") ?: continue
            val images = ArrayList<RemoteImage>()
            for (j in 0 until links.length()) {
                val l = links.getJSONObject(j)
                val name = l.optString("name").ifBlank { l.optString("url").substringAfterLast('/') }
                if (!isImageAsset(name)) continue
                val url = l.optString("direct_asset_url").ifBlank { l.optString("url") }
                if (url.isBlank()) continue
                val abi = abiOf(name)
                images += RemoteImage(
                    id = "gl:$tag/$name",
                    fileName = name,
                    versionTag = tag,
                    edition = guessEdition(name, abi),
                    abi = abi,
                    sizeBytes = 0L,
                    url = url,
                    sha256 = null,
                    source = "gitlab",
                )
            }
            if (images.isNotEmpty()) {
                out += RemoteRelease(tag, title, r.optString("released_at"), sortImages(images))
            }
        }
        return out
    }

    /** Accepts `group/project`, a full GitLab URL or `https://gitlab.com/group/project/-/releases` and returns `group/project`. */
    fun normalizeGitLabProject(input: String): String {
        var s = input.trim()
        if (s.isEmpty()) return ""
        s = s.substringBefore('?').substringBefore('#')
        val marker = "gitlab.com/"
        if (s.contains(marker)) s = s.substringAfter(marker)
        s = s.trim('/')
        val cut = listOf("/-/" , "/releases", "/tree/", "/blob/").map { s.indexOf(it) }.filter { it > 0 }.minOrNull()
        if (cut != null) s = s.substring(0, cut)
        s = s.removeSuffix(".git").trim('/')
        return s
    }
}

private fun httpGet(urlString: String, headers: Map<String, String> = emptyMap()): String {
    val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15000
        readTimeout = 20000
        instanceFollowRedirects = true
        setRequestProperty("User-Agent", "BerryOS-Android/0.1")
        setRequestProperty("Accept", "application/json")
        headers.forEach { (k, v) -> setRequestProperty(k, v) }
    }
    try {
        val code = conn.responseCode
        if (code !in 200..299) {
            val err = runCatching { conn.errorStream?.bufferedReader()?.use { it.readText().take(180) } }.getOrNull().orEmpty()
            throw IOException("HTTP $code${if (err.isNotBlank()) ": ${err.trim()}" else ""}")
        }
        return conn.inputStream.bufferedReader().use { it.readText() }
    } finally {
        conn.disconnect()
    }
}

private fun headSize(url: String): Long = runCatching {
    val conn = (URL(url).openConnection() as HttpURLConnection).apply {
        requestMethod = "HEAD"
        connectTimeout = 5000
        readTimeout = 5000
        instanceFollowRedirects = true
        setRequestProperty("User-Agent", "BerryOS-Android/0.1")
    }
    try {
        if (conn.responseCode in 200..299) conn.contentLengthLong else 0L
    } finally {
        conn.disconnect()
    }
}.getOrDefault(0L)

/** Latest BerryOS releases and their bootable images from GitHub. */
suspend fun fetchGitHubReleases(): List<RemoteRelease> = withContext(Dispatchers.IO) {
    val body = httpGet(
        "https://api.github.com/repos/miuiadmin/BerryOS/releases?per_page=5",
        mapOf("Accept" to "application/vnd.github+json"),
    )
    ReleaseParsers.fromGitHub(body)
}

/** Releases with `.img` asset links from a GitLab project (`group/project` or a gitlab.com URL). */
suspend fun fetchGitLabReleases(projectInput: String): List<RemoteRelease> = withContext(Dispatchers.IO) {
    val project = ReleaseParsers.normalizeGitLabProject(projectInput)
    if (project.isBlank() || '/' !in project) {
        throw IOException("GitLab 项目路径应形如 group/project")
    }
    val enc = URLEncoder.encode(project, "UTF-8")
    val body = httpGet("https://gitlab.com/api/v4/projects/$enc/releases?per_page=5")
    ReleaseParsers.fromGitLab(body).map { rel ->
        rel.copy(images = rel.images.map { img ->
            if (img.sizeBytes > 0) img else img.copy(sizeBytes = headSize(img.url))
        })
    }
}