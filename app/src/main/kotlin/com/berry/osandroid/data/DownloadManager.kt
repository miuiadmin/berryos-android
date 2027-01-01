package com.berry.osandroid.data

import android.content.Context
import com.berry.osandroid.EngineService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

enum class DownloadStage { DOWNLOADING, VERIFYING, DONE, FAILED, CANCELLED }

data class DownloadState(
    val image: RemoteImage,
    val stage: DownloadStage = DownloadStage.DOWNLOADING,
    val bytes: Long = 0L,
    val total: Long = 0L,
    val speedBps: Long = 0L,
    val verifyProgress: Float = 0f,
    val errorZh: String? = null,
    val errorEn: String? = null,
    val pending: PendingImport? = null,
) {
    val fraction: Float get() = if (total > 0) (bytes.toFloat() / total).coerceIn(0f, 1f) else 0f
    val active: Boolean get() = stage == DownloadStage.DOWNLOADING || stage == DownloadStage.VERIFYING
}

/**
 * Application-scoped image downloader: streams a remote `.img` into app-private storage with
 * progress (bytes / total / speed), then verifies it with [ImageInspector] and publishes a
 * [PendingImport] that the existing setup wizard can review and create a container from.
 * Downloads keep running while the user moves between tabs/pages.
 */
class DownloadManager(private val ctx: Context, private val store: ContainerStore) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _states = MutableStateFlow<Map<String, DownloadState>>(emptyMap())
    val states: StateFlow<Map<String, DownloadState>> = _states.asStateFlow()

    private val jobs = ConcurrentHashMap<String, Job>()
    private val pendings = ConcurrentHashMap<String, PendingImport>()
    private var lastNotify = 0L

    init {
        // Remove interrupted .part files and any image file not referenced by a container or the image library.
        Thread({
            runCatching {
                val keep = (
                    store.containers.value.map { File(it.imagePath).absolutePath } +
                        store.images.value.map { File(it.filePath).absolutePath }
                    ).toSet()
                val now = System.currentTimeMillis()
                store.imagesDir.listFiles()?.forEach { f ->
                    when {
                        // Never touch a .part that a download started right after launch is writing.
                        f.name.endsWith(".part") -> if (!hasActive()) f.delete()
                        // A freshly renamed image may still be verifying/registering; leave recent files alone.
                        f.name.endsWith(".img") && f.absolutePath !in keep && now - f.lastModified() > 60_000 -> f.delete()
                    }
                }
            }
        }, "berry-dl-cleanup").start()
    }

    fun hasActive(): Boolean = _states.value.values.any { it.active }

    fun stateOf(id: String): DownloadState? = _states.value[id]

    fun pendingOf(downloadId: String): PendingImport? = pendings[downloadId]

    fun start(image: RemoteImage) {
        if (jobs[image.id]?.isActive == true) return
        // Already downloaded and verified (same SHA-256): reuse the library file instead of re-downloading.
        val existing = image.sha256?.takeIf { it.length == 64 }?.let { store.findImageBySha(it) }
        if (existing != null && existing.valid) {
            val pending = PendingImport(existing.id, existing.fileName, "download:${image.url}", File(existing.filePath), existing.report)
            pendings[pending.id] = pending
            _states.update {
                it + (image.id to DownloadState(image, DownloadStage.DONE, bytes = existing.sizeBytes, total = existing.sizeBytes, pending = pending))
            }
            EngineService.stopIfIdle(ctx)
            return
        }
        update(DownloadState(image = image, stage = DownloadStage.DOWNLOADING, total = image.sizeBytes), force = true)
        runCatching { EngineService.start(ctx) }
        jobs[image.id] = scope.launch { run(image) }
    }

    fun cancelAll() {
        jobs.keys.toList().forEach { cancel(it) }
    }

    fun cancel(id: String) {
        jobs.remove(id)?.cancel()
    }

    /**
     * Cancels an active download, or deletes a finished downloaded image from the library when no
     * container uses it, and forgets the download entry. Accepts either the remote image id or the
     * library/pending id.
     */
    fun discard(id: String) {
        val state = _states.value[id] ?: _states.value.values.firstOrNull { it.pending?.id == id }
        val imageKey = state?.image?.id ?: id
        jobs.remove(id)?.cancel()
        jobs.remove(imageKey)?.cancel()
        val pending = pendings.remove(id) ?: state?.pending?.also { pendings.remove(it.id) }
        if (pending != null) {
            val path = pending.file.absolutePath
            val entry = store.images.value.firstOrNull { it.filePath == path } ?: store.findImageBySha(pending.report.sha256)
            if (entry != null && store.containersUsing(entry).isEmpty()) store.removeImage(entry.id)
        }
        _states.update { m -> m.filter { (k, s) -> k != id && k != imageKey && s.pending?.id != id } }
        EngineService.notifyUpdate(ctx)
        EngineService.stopIfIdle(ctx)
    }

    /** Called after the wizard created a container: the image stays in the library, drop the download entry. */
    fun consume(downloadId: String) {
        pendings.remove(downloadId)
        _states.update { m -> m.filter { (_, s) -> s.pending?.id != downloadId } }
        EngineService.notifyUpdate(ctx)
        EngineService.stopIfIdle(ctx)
    }

    /** Forgets a finished/failed entry without deleting the image already saved in the library. */
    fun forget(id: String) {
        val state = _states.value[id] ?: _states.value.values.firstOrNull { it.pending?.id == id }
        val imageKey = state?.image?.id ?: id
        if (jobs[id]?.isActive == true || jobs[imageKey]?.isActive == true) return
        pendings.remove(id)
        state?.pending?.let { pendings.remove(it.id) }
        _states.update { m -> m.filter { (k, s) -> k != id && k != imageKey && s.pending?.id != id } }
    }

    private fun update(st: DownloadState, force: Boolean = false) {
        _states.update { it + (st.image.id to st) }
        val now = System.currentTimeMillis()
        if (force || now - lastNotify >= 1000) {
            lastNotify = now
            EngineService.notifyUpdate(ctx)
        }
    }

    private fun finish(id: String) {
        EngineService.notifyUpdate(ctx)
        EngineService.stopIfIdle(ctx)
    }

    private suspend fun run(image: RemoteImage) {
        val file = File(store.imagesDir, "dl-${UUID.randomUUID().toString().take(8)}.img")
        val part = File(store.imagesDir, file.name + ".part")
        try {
            withContext(Dispatchers.IO) {
                val conn = (URL(image.url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15000
                    readTimeout = 30000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "BerryOS-Android")
                    setRequestProperty("Accept", "*/*")
                }
                try {
                    val code = conn.responseCode
                    if (code !in 200..299) throw IOException("HTTP $code")
                    val total = conn.contentLengthLong.takeIf { it > 0 } ?: image.sizeBytes
                    var bytes = 0L
                    var emaSpeed = 0L
                    var windowStart = System.currentTimeMillis()
                    var windowBytes = 0L
                    var lastUpdate = 0L
                    conn.inputStream.use { input ->
                        FileOutputStream(part).use { out ->
                            val buf = ByteArray(256 * 1024)
                            while (true) {
                                ensureActive()
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                bytes += n
                                windowBytes += n
                                val now = System.currentTimeMillis()
                                if (now - windowStart >= 400) {
                                    val inst = windowBytes * 1000 / (now - windowStart).coerceAtLeast(1)
                                    emaSpeed = if (emaSpeed == 0L) inst else (emaSpeed * 2 + inst) / 3
                                    windowBytes = 0
                                    windowStart = now
                                }
                                if (now - lastUpdate >= 120) {
                                    lastUpdate = now
                                    update(DownloadState(image, DownloadStage.DOWNLOADING, bytes, total, emaSpeed))
                                }
                            }
                            out.fd.sync()
                        }
                    }
                    if (bytes <= 0L) throw IOException("empty file")
                    update(DownloadState(image, DownloadStage.DOWNLOADING, bytes, total, emaSpeed))
                } finally {
                    conn.disconnect()
                }
                if (file.exists()) file.delete()
                if (!part.renameTo(file)) {
                    part.copyTo(file, overwrite = true)
                    part.delete()
                }
            }
            update(DownloadState(image, DownloadStage.VERIFYING, bytes = file.length(), total = file.length()))
            val report = withContext(Dispatchers.IO) {
                ImageInspector.inspect(file) { p ->
                    update(DownloadState(image, DownloadStage.VERIFYING, bytes = file.length(), total = file.length(), verifyProgress = p))
                }
            }
            if (!report.valid) {
                file.delete()
                val problems = report.problems.joinToString("; ")
                update(
                    DownloadState(
                        image, DownloadStage.FAILED,
                        errorZh = "镜像校验未通过：$problems",
                        errorEn = "image verification failed: $problems",
                    ),
                    force = true,
                )
                finish(image.id)
                return
            }
            // Keep the verified image in the library so it can be reused by any number of containers.
            val edition = image.edition.takeIf { it.isNotBlank() && it != "unknown" } ?: guessEdition(image.fileName, report.abi)
            val entry = withContext(Dispatchers.IO) {
                store.registerImage(
                    file = file,
                    displayName = image.fileName,
                    report = report,
                    edition = edition,
                    source = "downloaded",
                    sourceUrl = image.url,
                    versionTag = image.versionTag,
                )
            }
            val pending = PendingImport(
                id = entry.id,
                displayName = entry.fileName,
                sourceUri = "download:${image.url}",
                file = File(entry.filePath),
                report = entry.report,
            )
            pendings[pending.id] = pending
            update(DownloadState(image, DownloadStage.DONE, bytes = entry.sizeBytes, total = entry.sizeBytes, pending = pending), force = true)
            finish(image.id)
        } catch (e: CancellationException) {
            part.delete()
            update(DownloadState(image, DownloadStage.CANCELLED), force = true)
            finish(image.id)
            throw e
        } catch (e: Exception) {
            part.delete()
            file.delete()
            val msg = e.message ?: e.javaClass.simpleName
            update(
                DownloadState(
                    image, DownloadStage.FAILED,
                    errorZh = "下载失败：$msg",
                    errorEn = "download failed: $msg",
                ),
                force = true,
            )
            finish(image.id)
        }
    }
}