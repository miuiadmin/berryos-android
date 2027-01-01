package com.berry.osandroid.data

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Creates the persistent FAT16 desktop data volume BerryOS expects next to the boot image.
 *
 * Mirrors tools/core_data.py (`create(..., desktop=True, mib=16)`):
 *  - LBA 0: small MBR with one partition (type 0x06) starting at LBA 2048, 32768 sectors,
 *    and the "BerryOS Desk v1!" marker;
 *  - LBA 2048: FAT16 boot sector ("BERRYOS ", 512 B sectors, 4 sectors/cluster, 2 FATs,
 *    512 root entries, 32 sectors per FAT, hidden sectors 2048, label BERRYDATA);
 *  - two identical FAT copies starting with f8 ff ff ff; root directory holds the volume label.
 *
 * The BerryOS block driver (vblk) accepts any MBR disk and reports BLK_OK, which is the gate
 * svcmgr uses to hand the launcher its fs/app/input gifts (including input_h for pointer input).
 * The volume lives in app-private storage and persists across boots of the same container.
 */
object DataDisk {
    const val MIB = 16
    private const val START = 2048
    private const val SECTORS = 32768 // 16 MiB / 512
    private const val SPF = 32
    private const val OFFSET = START * 512
    private const val SIZE = OFFSET + SECTORS * 512
    private const val VOLUME_ID = 0x42525953 // "BRS"
    private const val LABEL = "BERRYDATA  "
    private const val SEAL = "BerryOS Desk v1!"

    fun fileFor(ctx: android.content.Context, containerId: String): File {
        val dir = File(ctx.filesDir, "berryos/data").also { it.mkdirs() }
        return File(dir, "$containerId.data.img")
    }

    fun ensure(ctx: android.content.Context, containerId: String): File {
        val f = fileFor(ctx, containerId)
        if (isValid(f)) return f
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.delete()
        create(tmp)
        if (!tmp.renameTo(f)) {
            tmp.delete()
            create(f)
        }
        return f
    }

    fun isValid(f: File): Boolean {
        if (!f.isFile || f.length() != SIZE.toLong()) return false
        return runCatching {
            RandomAccessFile(f, "r").use { raf ->
                val hdr = ByteArray(OFFSET + 512)
                raf.readFully(hdr)
                val head = hdr.copyOfRange(0, OFFSET + 512)
                head.contentEquals(buildHeader().copyOfRange(0, OFFSET + 512)) &&
                    (hdr[OFFSET].toInt() and 0xFF) == 0xEB && String(hdr, OFFSET + 3, 8, Charsets.US_ASCII) == "BERRYOS "
            }
        }.getOrDefault(false)
    }

    fun create(f: File) {
        f.parentFile?.mkdirs()
        RandomAccessFile(f, "rw").use { raf ->
            raf.setLength(SIZE.toLong())
            val hdr = buildHeader()
            raf.seek(0)
            raf.write(hdr)
            val fat = byteArrayOf(0xF8.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte())
            for (i in 0 until 2) {
                raf.seek((OFFSET + (1 + i * SPF) * 512).toLong())
                raf.write(fat)
            }
            raf.seek((OFFSET + (1 + 2 * SPF) * 512).toLong())
            raf.write(dirEntry())
            raf.fd.sync()
        }
    }

    private fun buildHeader(): ByteArray {
        val data = ByteArray(OFFSET + 512)
        SEAL.toByteArray(Charsets.US_ASCII).copyInto(data, 0)
        data[450] = 0x06
        ByteBuffer.wrap(data, 454, 8).order(ByteOrder.LITTLE_ENDIAN).putInt(START).putInt(SECTORS)
        data[510] = 0x55
        data[511] = 0xAA.toByte()

        val boot = OFFSET
        val jmpOem = byteArrayOf(0xEB.toByte(), 0x3C, 0x90.toByte()) + "BERRYOS ".toByteArray(Charsets.US_ASCII)
        jmpOem.copyInto(data, boot) // 11 bytes
        val b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        var p = boot + 11
        b.putShort(p, 512); p += 2 // bytes per sector
        b.put(p, 4); p += 1 // sectors per cluster
        b.putShort(p, 1); p += 2 // reserved sectors
        b.put(p, 2); p += 1 // FAT count
        b.putShort(p, 512); p += 2 // root entries
        b.putShort(p, SECTORS.toShort()); p += 2 // total sectors 16 (32768 fits)
        b.put(p, 0xF8.toByte()); p += 1 // media
        b.putShort(p, SPF.toShort()); p += 2 // sectors per FAT
        b.putShort(p, 63); p += 2 // sectors per track
        b.putShort(p, 255); p += 2 // heads
        b.putInt(p, START); p += 4 // hidden sectors
        b.putInt(p, 0) // total sectors 32
        data[boot + 38] = 0x29
        b.putInt(boot + 39, VOLUME_ID)
        LABEL.toByteArray(Charsets.US_ASCII).copyInto(data, boot + 43)
        "FAT16   ".toByteArray(Charsets.US_ASCII).copyInto(data, boot + 54)
        data[boot + 510] = 0x55
        data[boot + 511] = 0xAA.toByte()
        return data
    }

    private fun dirEntry(): ByteArray {
        val e = ByteArray(32)
        LABEL.toByteArray(Charsets.US_ASCII).copyInto(e, 0)
        e[11] = 0x08
        // deterministic timestamp 2020-01-01 (DATE 0x5021, TIME 0), first cluster 0, size 0
        e[24] = 0x21
        e[25] = 0x50
        return e
    }
}