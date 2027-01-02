package com.berry.osandroid.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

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
    /** Library entry this container was created from (null for containers migrated from older builds). */
    val imageId: String? = null,
    /** Guest display mode (`WxH@Hz`) passed via fw_cfg `opt/berry/display`. */
    val displayMode: String = DisplayModes.DEFAULT,
)

/**
 * A raw BerryOS image kept in the device's image library. Downloaded and imported images stay
 * here so any number of containers can be created from them later.
 */
data class ImageEntry(
    val id: String,
    val filePath: String,
    val fileName: String,
    val report: ImageReport,
    val edition: String,
    /** "downloaded" (GitHub/GitLab/custom URL) or "imported" (picked from device storage). */
    val source: String,
    val sourceUrl: String? = null,
    val versionTag: String? = null,
    val addedAt: Long,
) {
    val abi: String get() = report.abi.takeIf { it != "unknown" } ?: ReleaseParsers.abiOf(fileName)
    val sizeBytes: Long get() = report.sizeBytes
    val sha256: String get() = report.sha256
    val semver: String? get() = report.semver
    val valid: Boolean get() = report.valid
}

data class ImportProgress(
    val phaseZh: String,
    val phaseEn: String,
    val fraction: Float?,
)

data class PendingImport(
    val id: String,
    val displayName: String,
    val sourceUri: String,
    val file: File,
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
    private val root = File(ctx.filesDir, "berryos")
    val imagesDir = File(root, "images").also { it.mkdirs() }
    private val storeFile = File(root, "containers.json")
    private val imagesFile = File(root, "images.json")

    private val _containers = MutableStateFlow<List<Container>>(emptyList())
    val containers: StateFlow<List<Container>> = _containers

    private val _images = MutableStateFlow<List<ImageEntry>>(emptyList())
    val images: StateFlow<List<ImageEntry>> = _images

    init {
        loadImages()
        load()
        migrateLegacyDisplayDefault()
        adoptLegacyImages()
    }

    // ---- containers ----

    @Synchronized
    private fun load() {
        val parsed = runCatching {
            if (!storeFile.isFile) return@runCatching emptyList()
            val arr = JSONArray(storeFile.readText())
            (0 until arr.length()).map { toContainer(arr.getJSONObject(it)) }
        }.getOrDefault(emptyList())
        // Drop entries whose image vanished (e.g. user cleared app data partially).
        _containers.value = parsed.filter { File(it.imagePath).isFile }
    }

    @Synchronized
    private fun persist(list: List<Container>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { arr.put(fromContainer(it)) }
            val tmp = File(root, "containers.json.tmp")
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

    /**
     * One-time move from the old 1920×1080 TCG default to the 640×360 default.
     * TCG renders 9× fewer guest pixels at the same 640×360 dp desktop layout; users can still
     * pick any other preset (or a custom mode) in device settings afterwards.
     */
    @Synchronized
    private fun migrateLegacyDisplayDefault() {
        val marker = File(root, "display-default-v2")
        if (marker.isFile) return
        val list = _containers.value.map {
            if (it.displayMode == DisplayModes.LEGACY_DEFAULT) it.copy(displayMode = DisplayModes.DEFAULT) else it
        }
        if (list != _containers.value) {
            _containers.value = list
            persist(list)
        }
        runCatching { marker.writeText(DisplayModes.DEFAULT) }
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

    /** Removes a container. The image stays in the library unless [deleteImage] is explicitly true. */
    @Synchronized
    fun remove(id: String, deleteImage: Boolean = false) {
        val gone = _containers.value.firstOrNull { it.id == id } ?: return
        _containers.value = _containers.value.filterNot { it.id == id }
        persist(_containers.value)
        if (deleteImage) {
            runCatching { File(gone.imagePath).delete() }
        }
    }

    @Synchronized
    fun discardImage(file: File) {
        runCatching { file.delete() }
    }

    // ---- image library ----

    @Synchronized
    private fun loadImages() {
        val parsed = runCatching {
            if (!imagesFile.isFile) return@runCatching emptyList()
            val arr = JSONArray(imagesFile.readText())
            (0 until arr.length()).map { toImageEntry(arr.getJSONObject(it)) }
        }.getOrDefault(emptyList())
        _images.value = parsed.filter { File(it.filePath).isFile }
    }

    @Synchronized
    private fun persistImages(list: List<ImageEntry>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { arr.put(fromImageEntry(it)) }
            val tmp = File(root, "images.json.tmp")
            tmp.writeText(arr.toString())
            if (!tmp.renameTo(imagesFile)) {
                imagesFile.writeText(arr.toString())
                tmp.delete()
            }
        }
    }

    /** Containers created from (or pointing at) the given image file. */
    fun containersUsing(entry: ImageEntry): List<Container> {
        val path = entry.filePath
        val sha = entry.sha256
        return _containers.value.filter { it.imagePath == path || (sha.isNotBlank() && it.sha256 == sha) }
    }

    @Synchronized
    fun findImage(id: String): ImageEntry? = _images.value.firstOrNull { it.id == id }

    @Synchronized
    fun findImageByPath(path: String): ImageEntry? = _images.value.firstOrNull { it.filePath == path }

    @Synchronized
    fun findImageBySha(sha: String): ImageEntry? =
        if (sha.isBlank()) null else _images.value.firstOrNull { it.report.sha256 == sha && File(it.filePath).isFile }

    /**
     * Saves an inspected image into the library. If an image with the same SHA-256 is already
     * kept, the duplicate copy at [file] is deleted and the existing entry is returned instead.
     */
    @Synchronized
    fun registerImage(
        file: File,
        displayName: String,
        report: ImageReport,
        edition: String,
        source: String,
        sourceUrl: String? = null,
        versionTag: String? = null,
    ): ImageEntry {
        val path = file.absolutePath
        _images.value.firstOrNull { it.filePath == path }?.let { return it }
        if (report.sha256.isNotBlank()) {
            val same = _images.value.firstOrNull { it.report.sha256 == report.sha256 && File(it.filePath).isFile }
            if (same != null) {
                if (same.filePath != path) runCatching { file.delete() }
                if ((same.sourceUrl == null && sourceUrl != null) || (same.versionTag == null && versionTag != null)) {
                    val updated = same.copy(
                        sourceUrl = same.sourceUrl ?: sourceUrl,
                        versionTag = same.versionTag ?: versionTag,
                    )
                    _images.value = _images.value.map { if (it.id == same.id) updated else it }
                    persistImages(_images.value)
                    return updated
                }
                return same
            }
        }
        val entry = ImageEntry(
            id = "img-" + UUID.randomUUID().toString().take(8),
            filePath = path,
            fileName = displayName,
            report = report,
            edition = edition,
            source = source,
            sourceUrl = sourceUrl,
            versionTag = versionTag,
            addedAt = System.currentTimeMillis(),
        )
        _images.value = _images.value + entry
        persistImages(_images.value)
        return entry
    }

    /** Deletes a library entry (and its file). Callers must make sure no container uses it. */
    @Synchronized
    fun removeImage(id: String) {
        val gone = _images.value.firstOrNull { it.id == id } ?: return
        _images.value = _images.value.filterNot { it.id == id }
        persistImages(_images.value)
        runCatching { File(gone.filePath).delete() }
    }

    /** Older builds stored images without a library: adopt every existing container image. */
    @Synchronized
    private fun adoptLegacyImages() {
        val entries = _images.value.toMutableList()
        var changed = false
        val containers = _containers.value.map { c ->
            val path = File(c.imagePath).absolutePath
            var entry = entries.firstOrNull { it.filePath == path }
            if (entry == null) {
                val abi = c.abi
                val report = ImageReport(
                    sizeBytes = c.sizeBytes,
                    sha256 = c.sha256,
                    gpt = false,
                    partitions = emptyList(),
                    hasBootAA64 = abi == "arm64",
                    hasBootX64 = abi == "x86_64",
                    hasKernel = true,
                    hasInitrd = true,
                    hasRootfs = true,
                    hasHello = false,
                    ident = c.ident,
                    level = c.level,
                    semver = c.semver,
                )
                entry = ImageEntry(
                    id = "img-" + UUID.randomUUID().toString().take(8),
                    filePath = path,
                    fileName = c.fileName,
                    report = report,
                    edition = c.edition,
                    source = "legacy",
                    addedAt = c.createdAt,
                )
                entries += entry
                changed = true
            }
            if (c.imageId == null) {
                changed = true
                c.copy(imageId = entry.id)
            } else c
        }
        if (changed) {
            _images.value = entries
            persistImages(entries)
            _containers.value = containers
            persist(containers)
        }
    }

    private fun fromContainer(c: Container) = JSONObject().apply {
        put("id", c.id)
        put("name", c.name)
        put("imagePath", c.imagePath)
        put("fileName", c.fileName)
        put("sizeBytes", c.sizeBytes)
        put("sha256", c.sha256)
        put("abi", c.abi)
        put("edition", c.edition)
        put("semver", c.semver ?: JSONObject.NULL)
        put("ident", c.ident ?: JSONObject.NULL)
        put("level", c.level ?: JSONObject.NULL)
        put("valid", c.valid)
        put("ramMiB", c.ramMiB)
        put("cpus", c.cpus)
        put("accel", c.accel)
        put("netUser", c.netUser)
        put("createdAt", c.createdAt)
        put("lastStartedAt", c.lastStartedAt ?: JSONObject.NULL)
        put("imageId", c.imageId ?: JSONObject.NULL)
        put("displayMode", c.displayMode)
    }

    private fun toContainer(o: JSONObject) = Container(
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
        ramMiB = o.optInt("ramMiB", 512),
        cpus = o.optInt("cpus", 2),
        accel = o.optString("accel", "tcg"),
        netUser = o.optBoolean("netUser", true),
        createdAt = o.optLong("createdAt"),
        lastStartedAt = o.optLong("lastStartedAt", 0L).takeIf { o.has("lastStartedAt") && !o.isNull("lastStartedAt") },
        imageId = o.optString("imageId").takeIf { o.has("imageId") && !o.isNull("imageId") && it.isNotBlank() },
        displayMode = DisplayModes.parse(o.optString("displayMode")) ?: DisplayModes.DEFAULT,
    )

    private fun fromImageEntry(e: ImageEntry) = JSONObject().apply {
        put("id", e.id)
        put("filePath", e.filePath)
        put("fileName", e.fileName)
        put("report", reportToJson(e.report))
        put("edition", e.edition)
        put("source", e.source)
        put("sourceUrl", e.sourceUrl ?: JSONObject.NULL)
        put("versionTag", e.versionTag ?: JSONObject.NULL)
        put("addedAt", e.addedAt)
    }

    private fun toImageEntry(o: JSONObject) = ImageEntry(
        id = o.getString("id"),
        filePath = o.getString("filePath"),
        fileName = o.optString("fileName", "image.img"),
        report = reportFromJson(o.optJSONObject("report") ?: JSONObject()),
        edition = o.optString("edition", "unknown"),
        source = o.optString("source", "imported"),
        sourceUrl = o.optString("sourceUrl").takeIf { o.has("sourceUrl") && !o.isNull("sourceUrl") && it.isNotBlank() },
        versionTag = o.optString("versionTag").takeIf { o.has("versionTag") && !o.isNull("versionTag") && it.isNotBlank() },
        addedAt = o.optLong("addedAt"),
    )

    private fun reportToJson(r: ImageReport) = JSONObject().apply {
        put("sizeBytes", r.sizeBytes)
        put("sha256", r.sha256)
        put("gpt", r.gpt)
        put("partitions", JSONArray().apply {
            r.partitions.forEach { p ->
                put(JSONObject().apply {
                    put("name", p.name)
                    put("type", p.type)
                    put("startLba", p.startLba)
                    put("sectors", p.sectors)
                })
            }
        })
        put("hasBootAA64", r.hasBootAA64)
        put("hasBootX64", r.hasBootX64)
        put("hasKernel", r.hasKernel)
        put("hasInitrd", r.hasInitrd)
        put("hasRootfs", r.hasRootfs)
        put("hasHello", r.hasHello)
        put("ident", r.ident ?: JSONObject.NULL)
        put("level", r.level ?: JSONObject.NULL)
        put("semver", r.semver ?: JSONObject.NULL)
    }

    private fun reportFromJson(o: JSONObject): ImageReport {
        val parts = o.optJSONArray("partitions") ?: JSONArray()
        val partitions = (0 until parts.length()).map { i ->
            val p = parts.getJSONObject(i)
            PartitionInfo(
                name = p.optString("name"),
                type = p.optString("type"),
                startLba = p.optLong("startLba"),
                sectors = p.optLong("sectors"),
            )
        }
        return ImageReport(
            sizeBytes = o.optLong("sizeBytes"),
            sha256 = o.optString("sha256"),
            gpt = o.optBoolean("gpt"),
            partitions = partitions,
            hasBootAA64 = o.optBoolean("hasBootAA64"),
            hasBootX64 = o.optBoolean("hasBootX64"),
            hasKernel = o.optBoolean("hasKernel"),
            hasInitrd = o.optBoolean("hasInitrd"),
            hasRootfs = o.optBoolean("hasRootfs"),
            hasHello = o.optBoolean("hasHello"),
            ident = o.optString("ident").takeIf { o.has("ident") && !o.isNull("ident") && it.isNotBlank() },
            level = o.optInt("level", -1).takeIf { o.has("level") && !o.isNull("level") && it >= 0 },
            semver = o.optString("semver").takeIf { o.has("semver") && !o.isNull("semver") && it.isNotBlank() },
        )
    }
}

/**
 * Copies the picked image into app-private storage, inspects it, then saves it in the image
 * library in one go. Existing images with the same SHA-256 are reused instead of duplicated.
 * Runs on Dispatchers.IO; callers report progress on the main thread.
 */
suspend fun importImage(
    ctx: Context,
    store: ContainerStore,
    uri: Uri,
    displayName: String,
    onProgress: (ImportProgress) -> Unit,
): PendingImport = withContext(Dispatchers.IO) {
    val dest = File(store.imagesDir, "img-" + UUID.randomUUID().toString().take(8) + ".img")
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
    val edition = guessEdition(label, report.abi)
    val entry = store.registerImage(
        file = dest,
        displayName = label,
        report = report,
        edition = edition,
        source = "imported",
        sourceUrl = uri.toString(),
    )
    PendingImport(entry.id, entry.fileName, uri.toString(), File(entry.filePath), entry.report)
}
