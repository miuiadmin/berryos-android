package com.berry.osandroid.data

import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile
import java.security.MessageDigest

/** One GPT partition entry, kept small on purpose: the Files / About pages show it. */
data class PartitionInfo(
    val name: String,
    val type: String,
    val startLba: Long,
    val sectors: Long,
)

/**
 * What a BerryOS raw disk image says about itself.
 *
 * Pure JVM code (no Android types) so it can be unit-tested on the desktop JVM.
 * The inspector makes one streaming pass over the file: SHA-256 plus a marker
 * scan for the boot-chain file names and the `.berryver` rootfs stamp that
 * mkcpio.py writes (`<ident>|level <n>|v<semver>`).
 */
data class ImageReport(
    val sizeBytes: Long,
    val sha256: String,
    val gpt: Boolean,
    val partitions: List<PartitionInfo>,
    val hasBootAA64: Boolean,
    val hasBootX64: Boolean,
    val hasKernel: Boolean,
    val hasInitrd: Boolean,
    val hasRootfs: Boolean,
    val hasHello: Boolean,
    val ident: String?,
    val level: Int?,
    val semver: String?,
) {
    val abi: String
        get() = when {
            hasBootX64 -> "x86_64"
            hasBootAA64 -> "arm64"
            else -> "unknown"
        }

    val bootFile: String?
        get() = when {
            hasBootAA64 -> "BOOTAA64.EFI"
            hasBootX64 -> "BOOTX64.EFI"
            else -> null
        }

    /** True when the boot chain a BerryOS UEFI image needs is present. */
    val valid: Boolean
        get() = bootFile != null && hasKernel && (hasInitrd || hasRootfs)

    val problems: List<String>
        get() = buildList {
            if (bootFile == null) add("missing EFI/BOOT/BOOTAA64.EFI or BOOTX64.EFI")
            if (!hasKernel) add("missing KERNEL.ELF")
            if (!hasInitrd && !hasRootfs) add("missing INITRD.BIN / ROOTFS.CPI")
        }

    /** `.berryver` stamp as written into the rootfs archive. */
    val berryver: String?
        get() = if (ident != null && level != null && semver != null) "$ident|level $level|v$semver" else null

    val versionLabel: String
        get() = semver?.let { "v$it" } ?: "unknown"
}

object ImageInspector {
    private const val CHUNK = 4 * 1024 * 1024
    private const val TAIL = 256

    private const val MARK_BOOT_AA64 = "BOOTAA64.EFI"
    private const val MARK_BOOT_AA64_83 = "BOOTAA64EFI"
    private const val MARK_BOOT_X64 = "BOOTX64.EFI"
    private const val MARK_BOOT_X64_83 = "BOOTX64EFI"
    private const val MARK_KERNEL = "KERNEL.ELF"
    private const val MARK_KERNEL_83 = "KERNEL  ELF"
    private const val MARK_INITRD = "INITRD.BIN"
    private const val MARK_INITRD_83 = "INITRD  BIN"
    private const val MARK_ROOTFS = "ROOTFS.CPI"
    private const val MARK_HELLO = "HELLO.TXT"
    private const val MARK_HELLO_83 = "HELLO   TXT"

    // <ident>|level <n>|v<semver>; ident is a 12-hex commit (optionally -dirty) or "nogit".
    private val BERRYVER_RE = Regex("""([0-9A-Za-z._-]{1,40})\|level (\d+)\|v([0-9][0-9A-Za-z.+\-]{0,40})""")

    // GPT type GUIDs, little-endian byte order as stored on disk.
    private val ESP_GUID = byteArrayOf(
        0x28, 0x73, 0x2A, 0xC1.toByte(), 0x1F, 0xF8.toByte(), 0xD2.toByte(), 0x11,
        0xBA.toByte(), 0x4B, 0x00, 0xA0.toByte(), 0xC9.toByte(), 0x3E, 0xC9.toByte(), 0x3B,
    )
    private val BASIC_DATA_GUID = byteArrayOf(
        0xA2.toByte(), 0xA0.toByte(), 0xD0.toByte(), 0xEB.toByte(), 0xE5.toByte(), 0xB9.toByte(), 0x33, 0x44,
        0x87.toByte(), 0xC0.toByte(), 0x68, 0xB6.toByte(), 0xB7.toByte(), 0x26, 0x99.toByte(), 0xC7.toByte(),
    )

    fun inspect(file: File, onProgress: (Float) -> Unit = {}): ImageReport {
        require(file.isFile) { "not a file: $file" }
        val size = file.length()
        val digest = MessageDigest.getInstance("SHA-256")
        var hasAA64 = false
        var hasX64 = false
        var hasKernel = false
        var hasInitrd = false
        var hasRootfs = false
        var hasHello = false
        var ident: String? = null
        var level: Int? = null
        var semver: String? = null
        var found = 0
        var tail = ""
        var read = 0L
        var lastPct = -1
        FileInputStream(file).use { input ->
            val buf = ByteArray(CHUNK)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                digest.update(buf, 0, n)
                read += n
                if (found < 6 || semver == null) {
                    val chunk = String(buf, 0, n, Charsets.ISO_8859_1)
                    val window = if (tail.isEmpty()) chunk else tail + chunk
                    if (!hasAA64 && (window.contains(MARK_BOOT_AA64) || window.contains(MARK_BOOT_AA64_83))) { hasAA64 = true; found++ }
                    if (!hasX64 && (window.contains(MARK_BOOT_X64) || window.contains(MARK_BOOT_X64_83))) { hasX64 = true; found++ }
                    if (!hasKernel && (window.contains(MARK_KERNEL) || window.contains(MARK_KERNEL_83))) { hasKernel = true; found++ }
                    if (!hasInitrd && (window.contains(MARK_INITRD) || window.contains(MARK_INITRD_83))) { hasInitrd = true; found++ }
                    if (!hasRootfs && window.contains(MARK_ROOTFS)) { hasRootfs = true; found++ }
                    if (!hasHello && (window.contains(MARK_HELLO) || window.contains(MARK_HELLO_83))) { hasHello = true; found++ }
                    if (semver == null) {
                        // Prefer the last match in the window: the rootfs archive is written late in the image.
                        val m = BERRYVER_RE.findAll(window).lastOrNull()
                        if (m != null) {
                            val g = m.groupValues
                            val candidate = g[1].takeIf { it == "nogit" || Regex("[0-9a-f]{12}(-dirty)?").matches(it) }
                            if (candidate != null) {
                                ident = candidate
                                level = g[2].toIntOrNull()
                                semver = g[3]
                            }
                        }
                    }
                    tail = window.takeLast(TAIL)
                }
                val pct = if (size > 0) ((read * 100) / size).toInt().coerceIn(0, 100) else 100
                if (pct != lastPct) {
                    lastPct = pct
                    onProgress(read.toFloat() / size.coerceAtLeast(1L))
                }
            }
        }
        onProgress(1f)
        val (gpt, parts) = parseGpt(file)
        return ImageReport(
            sizeBytes = size,
            sha256 = digest.digest().joinToString("") { "%02x".format(it) },
            gpt = gpt,
            partitions = parts,
            hasBootAA64 = hasAA64,
            hasBootX64 = hasX64,
            hasKernel = hasKernel,
            hasInitrd = hasInitrd,
            hasRootfs = hasRootfs,
            hasHello = hasHello,
            ident = ident,
            level = level,
            semver = semver,
        )
    }

    private fun parseGpt(file: File): Pair<Boolean, List<PartitionInfo>> {
        return try {
            RandomAccessFile(file, "r").use { raf -> parseGptRaf(raf) }
        } catch (e: Exception) {
            false to emptyList()
        }
    }

    private fun parseGptRaf(raf: RandomAccessFile): Pair<Boolean, List<PartitionInfo>> {
        if (raf.length() < 1024) return false to emptyList()
        raf.seek(512)
        val h = ByteArray(92)
        raf.readFully(h)
        if (String(h, 0, 8, Charsets.US_ASCII) != "EFI PART") return false to emptyList()
        val entryLba = le64(h, 72)
        val count = le32(h, 80).coerceIn(0, 128)
        val entrySize = le32(h, 84)
        if (entrySize < 128 || entryLba == 0L) return true to emptyList()
        val out = ArrayList<PartitionInfo>()
        raf.seek(entryLba * 512)
        val entry = ByteArray(entrySize)
        for (i in 0 until count) {
            raf.readFully(entry)
            if (entry.copyOfRange(0, 16).all { it == 0.toByte() }) continue
            val typeBytes = entry.copyOfRange(0, 16)
            val type = when {
                typeBytes.contentEquals(ESP_GUID) -> "EFI System"
                typeBytes.contentEquals(BASIC_DATA_GUID) -> "Basic data"
                else -> guidString(typeBytes)
            }
            val firstLba = le64(entry, 32)
            val lastLba = le64(entry, 40)
            val name = utf16Name(entry, 56, 72)
            out += PartitionInfo(
                name = name.ifEmpty { "Partition " + (i + 1) },
                type = type,
                startLba = firstLba,
                sectors = if (lastLba >= firstLba) lastLba - firstLba + 1 else 0,
            )
        }
        return true to out
    }

    private fun le32(b: ByteArray, off: Int): Int =
        (b[off].toInt() and 0xFF) or
            ((b[off + 1].toInt() and 0xFF) shl 8) or
            ((b[off + 2].toInt() and 0xFF) shl 16) or
            ((b[off + 3].toInt() and 0xFF) shl 24)

    private fun le64(b: ByteArray, off: Int): Long =
        (le32(b, off).toLong() and 0xFFFFFFFFL) or (le32(b, off + 4).toLong() shl 32)

    private fun utf16Name(b: ByteArray, off: Int, len: Int): String {
        val sb = StringBuilder()
        var i = 0
        while (i + 1 < len) {
            val c = ((b[off + i].toInt() and 0xFF) or ((b[off + i + 1].toInt() and 0xFF) shl 8))
            if (c == 0) break
            sb.append(c.toChar())
            i += 2
        }
        return sb.toString()
    }

    private fun guidString(g: ByteArray): String {
        fun hex(vararg idx: Int) = idx.joinToString("") { "%02X".format(g[it]) }
        return "${hex(3, 2, 1, 0)}-${hex(5, 4)}-${hex(7, 6)}-${hex(8, 9)}-${hex(10, 11, 12, 13, 14, 15)}"
    }
}