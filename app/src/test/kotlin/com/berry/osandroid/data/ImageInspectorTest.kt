package com.berry.osandroid.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files

class ImageInspectorTest {
    private fun buildImage(
        markers: List<Pair<Int, ByteArray>>,
        gpt: Boolean = true,
        size: Int = 128 * 1024,
    ): java.io.File {
        val f = Files.createTempFile("berry-img-", ".img").toFile()
        f.deleteOnExit()
        RandomAccessFile(f, "rw").use { raf ->
            raf.setLength(size.toLong())
            if (gpt) {
                val h = ByteArray(92)
                "EFI PART".toByteArray(Charsets.US_ASCII).copyInto(h, 0)
                putLe32(h, 12, 92)
                putLe64(h, 24, 1)
                putLe64(h, 72, 2)
                putLe32(h, 80, 1)
                putLe32(h, 84, 128)
                raf.seek(512)
                raf.write(h)
                val e = ByteArray(128)
                val esp = byteArrayOf(
                    0x28, 0x73, 0x2A, 0xC1.toByte(), 0x1F, 0xF8.toByte(), 0xD2.toByte(), 0x11,
                    0xBA.toByte(), 0x4B, 0x00, 0xA0.toByte(), 0xC9.toByte(), 0x3E, 0xC9.toByte(), 0x3B,
                )
                esp.copyInto(e, 0)
                putLe64(e, 32, 34)
                putLe64(e, 40, 1000)
                val name = "EFIBOOT".toByteArray(Charsets.UTF_16LE)
                name.copyInto(e, 56)
                raf.seek(1024)
                raf.write(e)
            }
            for ((off, bytes) in markers) {
                raf.seek(off.toLong())
                raf.write(bytes)
            }
        }
        return f
    }

    private fun putLe32(b: ByteArray, off: Int, v: Int) {
        val x = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array()
        x.copyInto(b, off)
    }

    private fun putLe64(b: ByteArray, off: Int, v: Long) {
        val x = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(v).array()
        x.copyInto(b, off)
    }

    private fun markers(abi: String = "arm64"): List<Pair<Int, ByteArray>> = listOf(
        4096 to "EFI/BOOT/BOOTAA64.EFI".toByteArray(),
        8192 to "KERNEL.ELF".toByteArray(),
        12288 to "INITRD.BIN".toByteArray(),
        16384 to "ROOTFS.CPI".toByteArray(),
        20480 to ".berryver".toByteArray(),
        20480 to "0123456789ab|level 1|v0.2.1-beta.23".toByteArray(),
    ).let { list ->
        if (abi == "x86_64") list.map { (o, b) -> o to String(b).replace("BOOTAA64.EFI", "BOOTX64.EFI").toByteArray() } else list
    }

    @Test
    fun arm64FullImageIsValid() {
        val f = buildImage(markers())
        val r = ImageInspector.inspect(f)
        assertTrue(r.valid)
        assertEquals("arm64", r.abi)
        assertEquals("BOOTAA64.EFI", r.bootFile)
        assertTrue(r.hasKernel && r.hasInitrd && r.hasRootfs)
        assertEquals("0123456789ab", r.ident)
        assertEquals(1, r.level)
        assertEquals("0.2.1-beta.23", r.semver)
        assertEquals("0123456789ab|level 1|v0.2.1-beta.23", r.berryver)
        assertTrue(r.gpt)
        assertEquals(1, r.partitions.size)
        assertEquals("EFIBOOT", r.partitions[0].name)
        assertEquals("EFI System", r.partitions[0].type)
        assertEquals(967L, r.partitions[0].sectors)
        assertEquals(64, r.sha256.length)
        assertTrue(r.problems.isEmpty())
        f.delete()
    }

    @Test
    fun x86ImageDetected() {
        val f = buildImage(markers("x86_64"))
        val r = ImageInspector.inspect(f)
        assertTrue(r.valid)
        assertEquals("x86_64", r.abi)
        assertEquals("BOOTX64.EFI", r.bootFile)
        f.delete()
    }

    @Test
    fun missingBootChainIsRejected() {
        val f = buildImage(listOf(4096 to "KERNEL.ELF".toByteArray()))
        val r = ImageInspector.inspect(f)
        assertFalse(r.valid)
        assertTrue(r.problems.isNotEmpty())
        assertNull(r.berryver)
        f.delete()
    }

    @Test
    fun markersAcrossChunkBoundaryAreFound() {
        val boundary = 4 * 1024 * 1024
        val list = listOf(
            boundary - 4 to "BOOTAA64.EFI KERNEL.ELF INITRD.BIN ".toByteArray(),
            boundary + 64 to "0123456789ab|level 1|v0.2.1-beta.23".toByteArray(),
            boundary / 2 to "EFI/BOOT/".toByteArray(),
        )
        val f = buildImage(list, gpt = false, size = 4 * 1024 * 1024 + 4096)
        val r = ImageInspector.inspect(f)
        assertTrue("marker spanning chunk edge must be found", r.hasBootAA64)
        assertTrue(r.hasKernel && r.hasInitrd)
        assertNotNull(r.semver)
        assertEquals("0.2.1-beta.23", r.semver)
        assertFalse(r.gpt)
        f.delete()
    }

    @Test
    fun realFat83NamesAreRecognised() {
        // Real mkfat images keep FAT 8.3 directory entries without dots: BOOTAA64EFI, KERNEL  ELF, INITRD  BIN.
        val f = buildImage(
            listOf(
                0x4000 to "BERRYBOOT  ".toByteArray(),
                0x4040 to "HELLO   TXT".toByteArray(),
                0x4060 to "INITRD  BIN".toByteArray(),
                0x4080 to "KERNEL  ELF".toByteArray(),
                0x40A0 to "BOOTAA64EFI".toByteArray(),
                0x8000 to "d1137be07aaa|level 1|v0.2.1-beta.23".toByteArray(),
            ),
        )
        val r = ImageInspector.inspect(f)
        assertTrue(r.valid)
        assertEquals("arm64", r.abi)
        assertEquals("BOOTAA64.EFI", r.bootFile)
        assertTrue(r.hasKernel && hasInitrd(r) && r.hasHello)
        assertEquals("d1137be07aaa", r.ident)
        assertEquals("0.2.1-beta.23", r.semver)
        assertEquals("0123456789ab|level 1|v0.2.1-beta.23".length, r.berryver!!.length)
        f.delete()
    }

    private fun hasInitrd(r: ImageReport) = r.hasInitrd
}
