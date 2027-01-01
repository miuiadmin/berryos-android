package com.berry.osandroid.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One BerryOS device/container created from a raw disk image. */
data class Container(
    val id: String,
    val name: String,
    val imagePath: String,
    val fileName: String,
    val sizeBytes: Long,
    val sha256: String,
    val abi: String,
    val edition: String,
    val semver: String?,
    val ident: String?,
    val level: Int?,
    val valid: Boolean,
    val ramMiB: Int,
    val cpus: Int,
    val accel: String,
    val netUser: Boolean,
    val createdAt: Long,
    val lastStartedAt: Long? = null,
)

data class ImportProgress(
    val phaseZh: String,
    val phaseEn: String,
    val fraction: Float?,
)

data class PendingImport(
    val id: String,
    val displayName: String,
    val sourceUri: String,
    val file: java.io.File,
    val report: ImageReport,
)

fun guessEdition(fileName: String, abi: String): String {
    val f = fileName.lowercase()
    return when {
        "diagnostic" in f || "diag" in f -> "diagnostics"
        "preview" in f -> "preview"
        "desktop" in f -> "desktop"
        "headless" in f -> "headless"
        "shell" in f -> "shell"
        "core" in f -> "core"
        else -> if (abi == "x86_64") "x86_64" else "arm64"
    }
}

fun formatDateTime(millis: Long): String =
    java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).format(java.util.Date(millis))

fun defaultName(displayName: String): String {
    val base = displayName.substringAfterLast('/').removeSuffix(".img").removeSuffix(".raw").removeSuffix(".dd")
    return base.ifBlank { "BerryOS" }.take(40)
}

class ContainerStore(private val ctx: Context) {
    private val root = java.io.File(ctx.filesDir, "berryos")
    val imagesDir = java.io.File(root, "images").also { it.mkdirs() }
    private val storeFile = java.io.File(root, "containers.json")

    private val _containers = kotlinx.coroutines.flow.MutableStateFlow<List<Container>>(emptyList())
    val containers: kotlinx.coroutines.flow.StateFlow<List<Container>> = _containers

    init {
        load()
    }

    @Synchronized
    private fun load() {
        val parsed = runCatching {
            if (!storeFile.isFile) return@runCatching emptyList()
            val arr = org.json.JSONArray(storeFile.readText())
            (0 until arr.length()).map { toContainer(arr.getJSONObject(it)) }
        }.getOrDefault(emptyList())
        // Drop entries whose image vanished (e.g. user cleared app data partially).
        _containers.value = parsed.filter { java.io.File(it.imagePath).isFile }
    }

    @Synchronized
    private fun persist(list: List<Container>) {
        runCatching {
            val arr = org.json.JSONArray()
            list.forEach { arr.put(fromContainer(it)) }
            val tmp = java.io.File(root, "containers.json.tmp")
            tmp.writeText(arr.toString())
            if (!tmp.renameTo(storeFile)) {
                storeFile.writeText(arr.toString())
                tmp.delete()
            }
        }
    }

    @Synchronized
    fun add(c: Container) {
        val list = _containers.value + c
        _containers.value = list
        persist(list)
    }

    @Synchronized
    fun update(id: String, change: (Container) -> Container): Container? {
        var changed: Container? = null
        val list = _containers.value.map { c ->
            if (c.id == id) change(c).also { changed = it } else c
        }
        if (changed != null) {
            _containers.value = list
            persist(list)
        }
        return changed
    }

    @Synchronized
    fun remove(id: String, deleteImage: Boolean = true) {
        val gone = _containers.value.firstOrNull { it.id == id } ?: return
        _containers.value = _containers.value.filterNot { it.id == id }
        persist(_containers.value)
        if (deleteImage) {
            runCatching { java.io.File(gone.imagePath).delete() }
        }
    }

    @Synchronized
    fun discardImage(file: java.io.File) {
        runCatching { file.delete() }
    }

    private fun fromContainer(c: Container) = org.json.JSONObject().apply {
        put("id", c.id)
        put("name", c.name)
        put("imagePath", c.imagePath)
        put("fileName", c.fileName)
        put("sizeBytes", c.sizeBytes)
        put("sha256", c.sha256)
        put("abi", c.abi)
        put("edition", c.edition)
        put("semver", c.semver ?: org.json.JSONObject.NULL)
        put("ident", c.ident ?: org.json.JSONObject.NULL)
        put("level", c.level ?: org.json.JSONObject.NULL)
        put("valid", c.valid)
        put("ramMiB", c.ramMiB)
        put("cpus", c.cpus)
        put("accel", c.accel)
        put("netUser", c.netUser)
        put("createdAt", c.createdAt)
        put("lastStartedAt", c.lastStartedAt ?: org.json.JSONObject.NULL)
    }

    private fun toContainer(o: org.json.JSONObject) = Container(
        id = o.getString("id"),
        name = o.getString("name"),
        imagePath = o.getString("imagePath"),
        fileName = o.optString("fileName", "image.img"),
        sizeBytes = o.optLong("sizeBytes"),
        sha256 = o.optString("sha256"),
        abi = o.optString("abi", "unknown"),
        edition = o.optString("edition", "unknown"),
        semver = o.optString("semver").takeIf { o.has("semver") && !o.isNull("semver") },
        ident = o.optString("ident").takeIf { o.has("ident") && !o.isNull("ident") },
        level = o.optInt("level", -1).takeIf { o.has("level") && !o.isNull("level") && it >= 0 },
        valid = o.optBoolean("valid", true),
        ramMiB = o.optInt("ramMiB", 1024),
        cpus = o.optInt("cpus", 2),
        accel = o.optString("accel", "tcg"),
        netUser = o.optBoolean("netUser", true),
        createdAt = o.optLong("createdAt"),
        lastStartedAt = o.optLong("lastStartedAt", 0L).takeIf { o.has("lastStartedAt") && !o.isNull("lastStartedAt") },
    )
}

/**
 * Copies the picked image into app-private storage and inspects it in one go.
 * Runs on Dispatchers.IO; callers report progress on the main thread.
 */
suspend fun importImage(
    ctx: Context,
    store: ContainerStore,
    uri: Uri,
    displayName: String,
    onProgress: (ImportProgress) -> Unit,
): PendingImport = withContext(Dispatchers.IO) {
    val id = "c-" + System.currentTimeMillis().toString(36)
    val dest = java.io.File(store.imagesDir, "$id.img")
    val resolver = ctx.contentResolver
    var total = -1L
    var label = displayName
    runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val si = c.getColumnIndex(OpenableColumns.SIZE)
                if (ni >= 0 && !c.isNull(ni)) label = c.getString(ni)
                if (si >= 0 && !c.isNull(si)) total = c.getLong(si)
            }
        }
    }

    onProgress(ImportProgress("正在复制镜像", "Copying image", if (total > 0) 0f else null))
    try {
        resolver.openInputStream(uri)?.use { input ->
            java.io.FileOutputStream(dest).use { out ->
                val buf = ByteArray(1024 * 1024)
                var copied = 0L
                var lastPct = -1
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    out.write(buf, 0, n)
                    copied += n
                    if (total > 0) {
                        val pct = ((copied * 100) / total).toInt().coerceIn(0, 100)
                        if (pct != lastPct) {
                            lastPct = pct
                            onProgress(ImportProgress("正在复制镜像", "Copying image", 0.7f * copied / total))
                        }
                    }
                }
                out.fd.sync()
            }
        } ?: error("cannot open the selected file")
    } catch (e: Exception) {
        dest.delete()
        throw e
    }

    onProgress(ImportProgress("正在校验镜像", "Verifying image", 0.7f))
    val report = try {
        ImageInspector.inspect(dest) { p ->
            onProgress(ImportProgress("正在校验镜像", "Verifying image", 0.7f + 0.3f * p))
        }
    } catch (e: Exception) {
        dest.delete()
        throw e
    }
    onProgress(ImportProgress("校验完成", "Verification complete", 1f))
    PendingImport(id, label, uri.toString(), dest, report)
}