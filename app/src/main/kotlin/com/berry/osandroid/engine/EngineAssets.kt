package com.berry.osandroid.engine

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * First-run extraction of the bundled QEMU engine payload:
 *  - assets/engine/libs       -> files/berryos/engine/libs       (Termux .so closure, exact SONAME names)
 *  - assets/engine/firmware   -> files/berryos/engine/firmware   (AAVMF/OVMF pflash pair)
 *  - assets/engine/share/qemu -> files/berryos/engine/share/qemu (QEMU -L directory)
 *
 * The QEMU executables themselves are not here: they ship in jniLibs as
 * libberry-qemu-system-*.so so Android's read-only nativeLibraryDir allows exec.
 */
class EngineAssets(private val ctx: Context) {
    val root = File(ctx.filesDir, "berryos/engine")
    val libsDir = File(root, "libs")
    val firmwareDir = File(root, "firmware")
    val shareDir = File(root, "share/qemu")
    private val stamp = File(root, "engine.stamp")

    fun isReady(): Boolean = stamp.isFile &&
        File(firmwareDir, "AAVMF_CODE.fd").isFile &&
        File(firmwareDir, "AAVMF_VARS.fd").isFile &&
        File(firmwareDir, "OVMF_CODE.fd").isFile &&
        File(firmwareDir, "OVMF_VARS.fd").isFile &&
        libsDir.isDirectory && shareDir.isDirectory

    fun installedVersion(): String? = runCatching { if (stamp.isFile) stamp.readText().trim() else null }.getOrNull()

    /** Extracts the assets on first run (or after an engine version bump). */
    suspend fun ensureExtracted(onProgress: (Int, String) -> Unit = { _, _ -> }) {
        withContext(Dispatchers.IO) {
            val version = runCatching {
                ctx.assets.open("engine/VERSION").bufferedReader().use { it.readText().trim() }
            }.getOrDefault("qemu")
            if (isReady() && installedVersion() == version) {
                onProgress(0, "ready")
                return@withContext
            }
            var count = 0
            fun copyTree(assetPath: String, dest: File) {
                val entries = runCatching { ctx.assets.list(assetPath) }.getOrNull() ?: emptyArray()
                if (entries.isEmpty()) {
                    dest.parentFile?.mkdirs()
                    ctx.assets.open(assetPath).use { input ->
                        dest.outputStream().use { out -> input.copyTo(out, 256 * 1024) }
                    }
                    count++
                    onProgress(count, dest.name)
                } else {
                    dest.mkdirs()
                    for (e in entries) copyTree("$assetPath/$e", File(dest, e))
                }
            }
            listOf(libsDir, firmwareDir, shareDir).forEach { it.deleteRecursively(); it.mkdirs() }
            copyTree("engine/libs", libsDir)
            copyTree("engine/firmware", firmwareDir)
            copyTree("engine/share/qemu", shareDir)
            stamp.writeText(version)
            onProgress(count, "done")
        }
    }
}