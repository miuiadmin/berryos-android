package com.berry.osandroid.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.RandomAccessFile
import java.nio.file.Files

class DataDiskTest {
    @Test
    fun createsValidDesktopFat16Volume() {
        val f = Files.createTempFile("berry-data-", ".img").toFile()
        f.delete()
        DataDisk.create(f)
        assertEquals(17L * 1024 * 1024, f.length())
        assertTrue(DataDisk.isValid(f))
        RandomAccessFile(f, "r").use { raf ->
            val mbr = ByteArray(512)
            raf.readFully(mbr)
            assertEquals("BerryOS Desk v1!", String(mbr, 0, 16, Charsets.US_ASCII))
            assertEquals(0x06, mbr[450].toInt() and 0xFF)
            assertEquals(0x55, mbr[510].toInt() and 0xFF)
            assertEquals(0xAA, mbr[511].toInt() and 0xFF)
            // partition start 2048, sectors 32768 (little endian)
            assertEquals(2048, (mbr[454].toInt() and 0xFF) or ((mbr[455].toInt() and 0xFF) shl 8))
            val boot = ByteArray(512)
            raf.seek(2048L * 512)
            raf.readFully(boot)
            assertEquals("BERRYOS ", String(boot, 3, 8, Charsets.US_ASCII))
            assertEquals("FAT16   ", String(boot, 54, 8, Charsets.US_ASCII))
            assertEquals("BERRYDATA  ", String(boot, 43, 11, Charsets.US_ASCII))
        }
        f.delete()
    }

    @Test
    fun rejectsSmallOrGarbageFile() {
        val f = Files.createTempFile("berry-data-bad-", ".img").toFile()
        f.writeBytes(ByteArray(1024))
        assertFalse(DataDisk.isValid(f))
        f.delete()
    }
}
