package com.berry.osandroid.engine

import android.graphics.Bitmap
import java.io.BufferedInputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Minimal RFB 3.8 client for the loopback QEMU VNC server (`-vnc 127.0.0.1:<display>`).
 *
 * Speaks security type 1 (None), requests a 32bpp little-endian true-colour pixel format
 * (red shift 16, green 8, blue 0) and Raw encoding plus the DesktopSize pseudo-encoding.
 * Raw pixels arrive as B,G,R,pad; they are decoded into ARGB ints for an Android Bitmap.
 * Pointer and key events are sent back to QEMU (virtio-tablet / virtio-keyboard).
 */
class RfbClient(private val host: String, private val port: Int) {
    // Guarded by lock: width/height/pixels/generation
    private val lock = Any()
    @Volatile var width: Int = 0
        private set
    @Volatile var height: Int = 0
        private set
    @Volatile var generation: Long = 0L
        private set
    private var pixels: IntArray = IntArray(0)

    @Volatile var connected: Boolean = false
        private set
    @Volatile var lastError: String? = null
        private set
    @Volatile var updates: Long = 0L
        private set

    private data class DirtyRect(val x: Int, val y: Int, val w: Int, val h: Int)

    /** Pending changes since the last [copyIfDirty]; copied row-wise to the Bitmap. */
    private val dirtyRects = ArrayList<DirtyRect>()
    private var dirtyPixels = 0L
    private var dirtyFull = true
    /** Reusable raw pixel buffer: avoids allocating an 8 MiB array for every full-screen rect. */
    private var rawBuf = ByteArray(0)

    private val running = AtomicBoolean(false)
    /** Single writer thread: Android forbids socket writes on the main thread (pointer/key come from UI). */
    private val writer = Executors.newSingleThreadExecutor { r -> Thread(r, "berry-rfb-w").apply { isDaemon = true } }
    private var thread: Thread? = null
    private var sock: Socket? = null
    private val ioLock = Any()
    private var output: OutputStream? = null

    fun start() {
        if (!running.compareAndSet(false, true)) return
        thread = Thread({ run() }, "berry-rfb").apply {
            isDaemon = true
            start()
        }
    }

    fun stop() {
        running.set(false)
        runCatching { sock?.close() }
        runCatching { writer.shutdownNow() }
    }

    /** Current framebuffer dimensions, or null before ServerInit. */
    fun currentSize(): Pair<Int, Int>? = synchronized(lock) {
        if (width <= 0 || height <= 0) null else width to height
    }

    /**
     * Copies the latest pixels into [bitmap] when it changed since [since].
     * Returns the last copied generation; equals [since] when nothing was copied.
     */
    fun copyIfDirty(bitmap: Bitmap, since: Long): Long {
        synchronized(lock) {
            if (generation == since) return since
            if (width <= 0 || height <= 0 || bitmap.width != width || bitmap.height != height) return since
            if (dirtyFull || dirtyRects.isEmpty()) {
                bitmap.setPixels(pixels, 0, width, 0, 0, width, height)
            } else {
                for (r in dirtyRects) {
                    val x = r.x.coerceIn(0, width)
                    val y = r.y.coerceIn(0, height)
                    val w = r.w.coerceAtMost(width - x)
                    val h = r.h.coerceAtMost(height - y)
                    if (w > 0 && h > 0) {
                        bitmap.setPixels(pixels, y * width + x, width, x, y, w, h)
                    }
                }
            }
            dirtyRects.clear()
            dirtyPixels = 0L
            dirtyFull = false
            return generation
        }
    }

    fun pointer(mask: Int, x: Int, y: Int) {
        if (!connected) return
        val b = ByteBuffer.allocate(6).order(ByteOrder.BIG_ENDIAN)
        b.put(5)
        b.put(mask.toByte())
        b.putShort(x.coerceIn(0, 65535).toShort())
        b.putShort(y.coerceIn(0, 65535).toShort())
        sendAsync(b.array())
    }

    fun key(keysym: Int, down: Boolean) {
        if (!connected) return
        val b = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN)
        b.put(4)
        b.put(if (down) 1 else 0)
        b.put(0)
        b.put(0)
        b.putInt(keysym)
        sendAsync(b.array())
    }

    fun typeKey(keysym: Int) {
        key(keysym, true)
        key(keysym, false)
    }

    private fun writeNow(bytes: ByteArray) {
        synchronized(ioLock) {
            val out = output ?: return
            runCatching { out.write(bytes); out.flush() }
        }
    }

    /** Handshake writes happen on the RFB thread itself, in order. */
    private fun send(bytes: ByteArray) = writeNow(bytes)

    /** Input writes come from the UI thread, so hop to the writer thread first. */
    private fun sendAsync(bytes: ByteArray) {
        if (!writer.isShutdown) {
            runCatching { writer.execute { writeNow(bytes) } }
        }
    }

    private fun requestUpdate(incremental: Int, x: Int, y: Int, w: Int, h: Int) {
        val b = ByteBuffer.allocate(10).order(ByteOrder.BIG_ENDIAN)
        b.put(3)
        b.put(incremental.toByte())
        b.putShort(x.toShort())
        b.putShort(y.toShort())
        b.putShort(w.toShort())
        b.putShort(h.toShort())
        send(b.array())
    }

    private fun run() {
        try {
            val s = Socket()
            s.tcpNoDelay = true
            s.connect(InetSocketAddress(host, port), 3000)
            sock = s
            val input = BufferedInputStream(s.getInputStream())
            synchronized(ioLock) { output = s.getOutputStream() }

            // Protocol version
            val serverVer = readN(input, 12)
            val serverText = String(serverVer, Charsets.US_ASCII).trim()
            if (!serverText.startsWith("RFB ")) throw IOException("not an RFB server: $serverText")
            send("RFB 003.008\n".toByteArray(Charsets.US_ASCII))

            // Security types
            val n = input.read()
            if (n < 0) throw EOFException("connection closed during security handshake")
            val types = readN(input, n)
            if (types.none { it.toInt() == 1 }) {
                throw IOException("server requires authentication (types ${types.joinToString(",") { (it.toInt() and 0xFF).toString() }})")
            }
            send(byteArrayOf(1))
            val sec = readN(input, 4)
            if (sec[3].toInt() != 0) throw IOException("security handshake failed")

            // ClientInit (shared = 1)
            send(byteArrayOf(1))
            val init = readN(input, 24)
            val w = u16(init, 0)
            val h = u16(init, 2)
            val nameLen = ByteBuffer.wrap(init, 20, 4).order(ByteOrder.BIG_ENDIAN).int
            if (nameLen > 0) readN(input, nameLen)

            // SetPixelFormat: 32bpp, depth 24, little-endian, true colour, RGB shifts 16/8/0
            val pf = ByteArray(20)
            pf[0] = 0
            pf[4] = 32
            pf[5] = 24
            pf[6] = 0
            pf[7] = 1
            pf[8] = 0; pf[9] = 0xFF.toByte()
            pf[10] = 0; pf[11] = 0xFF.toByte()
            pf[12] = 0; pf[13] = 0xFF.toByte()
            pf[14] = 16; pf[15] = 8; pf[16] = 0
            send(pf)

            // SetEncodings: Raw (0) + DesktopSize (-223)
            val enc = ByteBuffer.allocate(12).order(ByteOrder.BIG_ENDIAN)
                .put(2).put(0).putShort(2).putInt(0).putInt(-223).array()
            send(enc)

            setSize(w, h)
            connected = true
            requestUpdate(0, 0, 0, w, h)

            while (running.get()) {
                when (val type = input.read()) {
                    -1 -> break
                    0 -> readFramebufferUpdate(input)
                    1 -> {
                        readN(input, 1)
                        val count = u16(readN(input, 2), 0)
                        if (count > 0) readN(input, count * 6)
                    }
                    2 -> Unit
                    3 -> {
                        val head = readN(input, 4)
                        val len = ByteBuffer.wrap(head).order(ByteOrder.BIG_ENDIAN).int
                        if (len > 0) readN(input, len)
                    }
                    else -> throw IOException("unexpected RFB server message $type")
                }
            }
        } catch (e: Exception) {
            if (running.get()) lastError = e.message ?: e.javaClass.simpleName
        } finally {
            connected = false
            synchronized(ioLock) { output = null }
            runCatching { sock?.close() }
        }
    }

    private fun readFramebufferUpdate(input: InputStream) {
        readN(input, 1)
        val rects = u16(readN(input, 2), 0)
        var changed = false
        var needFull = false
        for (i in 0 until rects) {
            val hdr = readN(input, 12)
            val x = u16(hdr, 0)
            val y = u16(hdr, 2)
            val rw = u16(hdr, 4)
            val rh = u16(hdr, 6)
            val encoding = ByteBuffer.wrap(hdr, 8, 4).order(ByteOrder.BIG_ENDIAN).int
            when (encoding) {
                0 -> {
                    val bytes = rw.toLong() * rh.toLong() * 4L
                    if (bytes <= 0 || bytes > 64L * 1024 * 1024) throw IOException("bad RFB rect $rw×$rh")
                    val n = bytes.toInt()
                    if (rawBuf.size < n) rawBuf = ByteArray(n)
                    readFully(input, rawBuf, n)
                    synchronized(lock) {
                        if (width > 0 && height > 0 && x < width && y < height) {
                            val cw = minOf(rw, width - x)
                            val ch = minOf(rh, height - y)
                            if (cw > 0 && ch > 0) {
                                val bb = ByteBuffer.wrap(rawBuf, 0, n).order(ByteOrder.LITTLE_ENDIAN)
                                var si = 0
                                for (row in 0 until ch) {
                                    var di = (y + row) * width + x
                                    val end = di + cw
                                    while (di < end) {
                                        // VNC little-endian 32bpp RGBX → Android ARGB int.
                                        pixels[di] = bb.getInt(si) or 0xFF000000.toInt()
                                        si += 4
                                        di++
                                    }
                                    si += (rw - cw) * 4
                                }
                                markDirtyLocked(x, y, cw, ch)
                                updates++
                            }
                        }
                    }
                    changed = true
                }
                -223 -> {
                    // DesktopSize: x = new width, y = new height (rw/rh are ignored)
                    if (x > 0 && y > 0) {
                        setSize(x, y)
                        needFull = true
                        changed = true
                    }
                }
                else -> throw IOException("unsupported encoding $encoding")
            }
        }
        if (changed) synchronized(lock) { generation++ }
        val w = width
        val h = height
        if (needFull) requestUpdate(0, 0, 0, w, h) else requestUpdate(1, 0, 0, w, h)
    }

    private fun markDirtyLocked(x: Int, y: Int, w: Int, h: Int) {
        if (w <= 0 || h <= 0) return
        if (dirtyFull) return
        dirtyPixels += w.toLong() * h.toLong()
        dirtyRects += DirtyRect(x, y, w, h)
        val total = width.toLong() * height.toLong()
        if (dirtyRects.size >= 16 || (total > 0 && dirtyPixels * 2L >= total)) {
            dirtyFull = true
            dirtyRects.clear()
        }
    }

    private fun setSize(w: Int, h: Int) {
        synchronized(lock) {
            if (w == width && h == height) return
            width = w
            height = h
            pixels = IntArray(w * h) { 0xFF000000.toInt() }
            dirtyRects.clear()
            dirtyPixels = 0L
            dirtyFull = true
            generation++
        }
    }

    private fun readFully(input: InputStream, buf: ByteArray, len: Int) {
        var off = 0
        while (off < len) {
            val r = input.read(buf, off, len - off)
            if (r < 0) throw EOFException("connection closed")
            off += r
        }
    }

    private fun readN(input: InputStream, n: Int): ByteArray {
        if (n < 0 || n > 64 * 1024 * 1024) throw IOException("bad RFB length $n")
        val buf = ByteArray(n)
        var off = 0
        while (off < n) {
            val r = input.read(buf, off, n - off)
            if (r < 0) throw EOFException("connection closed")
            off += r
        }
        return buf
    }

    private fun u16(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0xFF) shl 8) or (b[off + 1].toInt() and 0xFF)

    companion object {
        const val KEY_BACKSPACE = 0xFF08
        const val KEY_TAB = 0xFF09
        const val KEY_RETURN = 0xFF0D
        const val KEY_ESCAPE = 0xFF1B
        const val KEY_LEFT = 0xFF51
        const val KEY_UP = 0xFF52
        const val KEY_RIGHT = 0xFF53
        const val KEY_DOWN = 0xFF54

        /** X11 keysym for a typed character (ASCII printable is its own keysym; others use Unicode keysyms). */
        fun keysymFor(c: Char): Int {
            val code = c.code
            return when {
                code == '\n'.code -> KEY_RETURN
                code == '\t'.code -> KEY_TAB
                code in 0x20..0x7E -> code
                code in 0xA0..0x10FFFF -> 0x01000000 or code
                else -> 0
            }
        }
    }
}
