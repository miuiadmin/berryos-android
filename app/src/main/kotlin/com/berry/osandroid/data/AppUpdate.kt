package com.berry.osandroid.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.berry.osandroid.ui.appVersionName
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** A published BerryOS for Android release found on GitHub. */
data class AppRelease(
    val tag: String,
    val version: String,
    val title: String,
    val notes: String,
    val publishedAt: String,
    val htmlUrl: String,
    val apkUrl: String,
    val apkName: String,
    val sizeBytes: Long,
    val apkSha256: String? = null,
)

/** Pure parsing and version comparison, unit-tested on the JVM. */
object UpdateParsers {
    private val VERSION = Regex("""v?(\d+(?:\.\d+)+)""")

    /** `v0.3.0` / `berryos-android-0.3.0.apk` → `0.3.0`. */
    fun versionOf(raw: String): String? =
        VERSION.find(raw.trim())?.groupValues?.getOrNull(1)?.trimEnd('.', '-')

    /** Numeric dotted-version comparison (`0.10.0` > `0.2.0`); missing parts count as zero. */
    fun compareVersions(a: String, b: String): Int {
        val pa = a.trim().removePrefix("v").substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val pb = b.trim().removePrefix("v").substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val x = pa.getOrElse(i) { 0 }
            val y = pb.getOrElse(i) { 0 }
            if (x != y) return if (x > y) 1 else -1
        }
        return 0
    }

    fun isNewer(current: String, latest: String): Boolean = compareVersions(latest, current) > 0

    private fun parseRelease(o: JSONObject): AppRelease? {
        if (o.optBoolean("draft", false) || o.optBoolean("prerelease", false)) return null
        val tag = o.optString("tag_name").ifBlank { return null }
        val version = versionOf(tag) ?: return null
        val assets = o.optJSONArray("assets") ?: return null
        var apkUrl = ""
        var apkName = ""
        var size = 0L
        var sha: String? = null
        for (i in 0 until assets.length()) {
            val a = assets.getJSONObject(i)
            val name = a.optString("name")
            if (!name.endsWith(".apk", ignoreCase = true)) continue
            val url = a.optString("browser_download_url").ifBlank { a.optString("url") }
            if (url.isBlank()) continue
            if (apkUrl.isBlank() || name.startsWith("berryos-android-")) {
                apkUrl = url
                apkName = name
                size = a.optLong("size", 0L)
                sha = a.optString("digest").removePrefix("sha256:").takeIf { it.length == 64 }
            }
        }
        if (apkUrl.isBlank()) return null
        return AppRelease(
            tag = tag,
            version = version,
            title = o.optString("name").ifBlank { tag },
            notes = o.optString("body").trim(),
            publishedAt = o.optString("published_at"),
            htmlUrl = o.optString("html_url"),
            apkUrl = apkUrl,
            apkName = apkName,
            sizeBytes = size,
            apkSha256 = sha,
        )
    }

    /** Parses a GitHub `/releases/{id}` object. */
    fun fromGitHubRelease(json: String): AppRelease? = runCatching { parseRelease(JSONObject(json)) }.getOrNull()

    /** Parses a GitHub `/releases` array and picks the newest non-prerelease release with an APK. */
    fun fromGitHubReleases(json: String): AppRelease? = runCatching {
        val arr = JSONArray(json)
        val all = (0 until arr.length()).mapNotNull { runCatching { parseRelease(arr.getJSONObject(it)) }.getOrNull() }
        all.maxWithOrNull { a, b -> compareVersions(a.version, b.version) }
    }.getOrNull()

    private fun decodeEntities(raw: String): String {
        var s = raw
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&nbsp;", " ")
        s = Regex("""&#x([0-9a-fA-F]+);""").replace(s) { m -> m.groupValues[1].toIntOrNull(16)?.toChar()?.toString() ?: m.value }
        s = Regex("""&#(\d+);""").replace(s) { m -> m.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: m.value }
        return s.replace("&amp;", "&")
    }

    private fun htmlToText(html: String): String = html
        .replace(Regex("""(?i)<br\s*/?>"""), "\n")
        .replace(Regex("""(?i)</(p|li|h[1-6]|div|tr)>"""), "\n")
        .replace(Regex("""(?i)<li>"""), "· ")
        .replace(Regex("""<[^>]+>"""), "")
        .replace(Regex("""\r\n?"""), "\n")
        .replace(Regex("""\n{3,}"""), "\n\n")
        .trim()

    /** Tag version regex for atom entries; skips prerelease tags. */
    private val PRERELEASE = Regex("""(?i)-(alpha|beta|rc|pre|dev|snapshot)""")

    /**
     * Fallback parser for `https://github.com/{owner}/{repo}/releases.atom` (not subject to the
     * REST API rate limit). Release notes come from the entry content; the APK URL follows the
     * repository's `berryos-android-<version>.apk` asset convention.
     */
    fun fromAtom(xml: String): AppRelease? = runCatching {
        val entries = Regex("""<entry>([\s\S]*?)</entry>""").findAll(xml).map { it.groupValues[1] }
        val releases = entries.mapNotNull { e ->
            val href = Regex("""href="([^"]+)"""").find(e)?.groupValues?.get(1)?.let(::decodeEntities) ?: return@mapNotNull null
            val tag = href.substringAfter("/releases/tag/", "").substringBefore('?').substringBefore('#').trim()
            if (tag.isEmpty()) return@mapNotNull null
            val version = versionOf(tag) ?: return@mapNotNull null
            if (PRERELEASE.containsMatchIn(tag)) return@mapNotNull null
            val rawTitle = Regex("""<title>([\s\S]*?)</title>""").find(e)?.groupValues?.get(1) ?: ""
            val title = htmlToText(decodeEntities(rawTitle)).ifBlank { tag }
            val updated = Regex("""<updated>([\s\S]*?)</updated>""").find(e)?.groupValues?.get(1)?.trim().orEmpty()
            val rawNotes = Regex("""<content[^>]*>([\s\S]*?)</content>""").find(e)?.groupValues?.get(1) ?: ""
            val notes = decodeEntities(htmlToText(decodeEntities(rawNotes)))
            val apkName = "berryos-android-$version.apk"
            AppRelease(
                tag = tag,
                version = version,
                title = title,
                notes = notes,
                publishedAt = updated,
                htmlUrl = "https://github.com/miuiadmin/berryos-android/releases/tag/$tag",
                apkUrl = "https://github.com/miuiadmin/berryos-android/releases/download/$tag/$apkName",
                apkName = apkName,
                sizeBytes = 0L,
                apkSha256 = null,
            )
        }.toList()
        releases.maxWithOrNull { a, b -> compareVersions(a.version, b.version) }
    }.getOrNull()
}

/** Reads the `.apk.sha256` asset next to the APK and extracts its 64-hex digest. */
private fun fetchApkSha(apkUrl: String): String? = runCatching {
    val body = httpGet("$apkUrl.sha256", mapOf("Accept" to "*/*"))
    Regex("""\b[0-9a-fA-F]{64}\b""").find(body)?.value?.lowercase()
}.getOrNull()

/**
 * Fetches the newest BerryOS for Android release from `miuiadmin/berryos-android`.
 * The REST API is tried first (size + digest + asset list); if it is rate-limited or unavailable
 * (HTTP 403 on shared IPs), the releases Atom feed and the `.apk.sha256` asset are used instead.
 */
suspend fun fetchLatestAppRelease(): AppRelease? = withContext(Dispatchers.IO) {
    val fromApi = runCatching {
        val body = httpGet(
            "https://api.github.com/repos/miuiadmin/berryos-android/releases?per_page=10",
            mapOf("Accept" to "application/vnd.github+json"),
        )
        UpdateParsers.fromGitHubReleases(body)
    }.getOrNull()
    if (fromApi != null) return@withContext fromApi
    val xml = httpGet(
        "https://github.com/miuiadmin/berryos-android/releases.atom",
        mapOf("Accept" to "application/atom+xml, application/xml, text/xml, */*"),
    )
    val release = UpdateParsers.fromAtom(xml) ?: return@withContext null
    release.copy(apkSha256 = release.apkSha256 ?: fetchApkSha(release.apkUrl))
}

data class UpdateInfo(
    val currentVersion: String = "",
    val checking: Boolean = false,
    val checked: Boolean = false,
    /** Newer release when an update is available; null when up to date. */
    val available: AppRelease? = null,
    val latestVersion: String? = null,
    val lastCheckedAt: Long = 0L,
    val errorZh: String? = null,
    val errorEn: String? = null,
)

enum class UpdatePhase { DOWNLOADING, VERIFYING, READY, FAILED }

data class UpdateDownload(
    val release: AppRelease,
    val phase: UpdatePhase = UpdatePhase.DOWNLOADING,
    val bytes: Long = 0L,
    val total: Long = 0L,
    val errorZh: String? = null,
    val errorEn: String? = null,
    val filePath: String? = null,
    val needsPermission: Boolean = false,
) {
    val fraction: Float get() = if (total > 0) (bytes.toFloat() / total).coerceIn(0f, 1f) else 0f
    val active: Boolean get() = phase == UpdatePhase.DOWNLOADING || phase == UpdatePhase.VERIFYING
    val ready: Boolean get() = phase == UpdatePhase.READY
}

/**
 * In-app GitHub update checker and APK installer.
 *
 * On launch [autoCheck] asks GitHub for the newest `miuiadmin/berryos-android` release, compares
 * it with the installed version and exposes [info]; the Settings page and the launch dialog can
 * download the APK, verify its SHA-256 digest and hand it to the Android package installer.
 */
class UpdateManager(private val ctx: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _info = MutableStateFlow(UpdateInfo(currentVersion = appVersionName(ctx)))
    val info: StateFlow<UpdateInfo> = _info.asStateFlow()

    private val _download = MutableStateFlow<UpdateDownload?>(null)
    val download: StateFlow<UpdateDownload?> = _download.asStateFlow()

    private var lastAutoCheck = 0L
    private var job: kotlinx.coroutines.Job? = null

    /** Silent check run once per launch (throttled to a few minutes if called again). */
    fun autoCheck() {
        if (job?.isActive == true) return
        if (_info.value.checked && System.currentTimeMillis() - lastAutoCheck < 5 * 60 * 1000L) return
        lastAutoCheck = System.currentTimeMillis()
        check(manual = false)
    }

    fun check(manual: Boolean = true) {
        if (job?.isActive == true) return
        _info.update { it.copy(checking = true, errorZh = null, errorEn = null) }
        job = scope.launch {
            try {
                val release = fetchLatestAppRelease()
                val current = appVersionName(ctx)
                val newer = release != null && UpdateParsers.isNewer(current, release.version)
                _info.update {
                    it.copy(
                        checking = false,
                        checked = true,
                        currentVersion = current,
                        available = if (newer) release else null,
                        latestVersion = release?.version,
                        lastCheckedAt = System.currentTimeMillis(),
                        errorZh = if (release == null && manual) "GitHub 上没有找到可用的发布包" else null,
                        errorEn = if (release == null && manual) "No installable release found on GitHub" else null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.message ?: e.javaClass.simpleName
                _info.update {
                    it.copy(
                        checking = false,
                        checked = true,
                        available = null,
                        errorZh = if (manual) "检查更新失败：$msg" else null,
                        errorEn = if (manual) "Update check failed: $msg" else null,
                    )
                }
            }
        }
    }

    /** Downloads the available APK into cache, verifies SHA-256 when GitHub provides a digest, then installs. */
    fun downloadAndInstall() {
        val release = _info.value.available ?: return
        if (_download.value?.active == true) return
        val existing = _download.value?.takeIf { it.ready && it.release.version == release.version && it.filePath?.let { File(it).isFile } == true }
        if (existing != null) {
            install(existing)
            return
        }
        val dir = File(ctx.cacheDir, "updates").also { it.mkdirs() }
        val file = File(dir, "berryos-android-${release.version}.apk")
        var lastUpdate = 0L
        _download.value = UpdateDownload(release, UpdatePhase.DOWNLOADING, total = release.sizeBytes)
        job = scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val part = File(dir, file.name + ".part")
                    val conn = (URL(release.apkUrl).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 15000
                        readTimeout = 30000
                        instanceFollowRedirects = true
                        setRequestProperty("User-Agent", "BerryOS-Android")
                        setRequestProperty("Accept", "*/*")
                    }
                    try {
                        val code = conn.responseCode
                        if (code !in 200..299) throw IOException("HTTP $code")
                        val total = conn.contentLengthLong.takeIf { it > 0 } ?: release.sizeBytes
                        var bytes = 0L
                        conn.inputStream.use { input ->
                            FileOutputStream(part).use { out ->
                                val buf = ByteArray(128 * 1024)
                                while (true) {
                                    val n = input.read(buf)
                                    if (n < 0) break
                                    out.write(buf, 0, n)
                                    bytes += n
                                    val now = System.currentTimeMillis()
                                    if (now - lastUpdate >= 150) {
                                        lastUpdate = now
                                        _download.update { it?.copy(phase = UpdatePhase.DOWNLOADING, bytes = bytes, total = total) }
                                    }
                                }
                                out.fd.sync()
                            }
                        }
                        if (bytes <= 0L) throw IOException("empty file")
                        _download.update { it?.copy(phase = UpdatePhase.DOWNLOADING, bytes = bytes, total = total) }
                    } finally {
                        conn.disconnect()
                    }
                    val sha = release.apkSha256
                    if (sha != null) {
                        _download.update { it?.copy(phase = UpdatePhase.VERIFYING, bytes = part.length(), total = part.length()) }
                        val digest = MessageDigest.getInstance("SHA-256")
                        part.inputStream().use { input ->
                            val buf = ByteArray(256 * 1024)
                            var read = 0L
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                digest.update(buf, 0, n)
                                read += n
                                if (System.currentTimeMillis() - lastUpdate >= 150) {
                                    lastUpdate = System.currentTimeMillis()
                                    _download.update { it?.copy(phase = UpdatePhase.VERIFYING, bytes = read, total = part.length()) }
                                }
                            }
                        }
                        val got = digest.digest().joinToString("") { "%02x".format(it) }
                        if (!got.equals(sha, ignoreCase = true)) {
                            part.delete()
                            throw IOException("SHA-256 mismatch ($got)")
                        }
                    }
                    if (file.exists()) file.delete()
                    if (!part.renameTo(file)) {
                        part.copyTo(file, overwrite = true)
                        part.delete()
                    }
                }
                _download.update { it?.copy(phase = UpdatePhase.READY, bytes = file.length(), total = file.length(), filePath = file.absolutePath) }
                _download.value?.let { install(it) }
            } catch (e: CancellationException) {
                _download.update { it?.copy(phase = UpdatePhase.FAILED, errorZh = "已取消", errorEn = "Cancelled") }
                throw e
            } catch (e: Exception) {
                val msg = e.message ?: e.javaClass.simpleName
                _download.update {
                    it?.copy(phase = UpdatePhase.FAILED, errorZh = "下载更新失败：$msg", errorEn = "Update download failed: $msg")
                }
            }
        }
    }

    /** Starts the Android package installer for the downloaded APK, or asks for the install permission first. */
    fun install(download: UpdateDownload? = _download.value) {
        val dl = download ?: return
        val path = dl.filePath ?: return
        val file = File(path)
        if (!file.isFile) return
        if (Build.VERSION.SDK_INT >= 26 && !ctx.packageManager.canRequestPackageInstalls()) {
            _download.update { it?.copy(needsPermission = true) }
            runCatching {
                val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                ctx.startActivity(intent)
            }
            return
        }
        runCatching {
            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.updates", file)
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(intent)
            _download.update { it?.copy(needsPermission = false) }
        }.onFailure { e ->
            val msg = e.message ?: e.javaClass.simpleName
            _download.update {
                it?.copy(phase = UpdatePhase.FAILED, errorZh = "无法启动安装器：$msg", errorEn = "Cannot start installer: $msg")
            }
        }
    }

    fun dismissDownload() {
        if (_download.value?.active == true) return
        _download.value = null
    }
}
