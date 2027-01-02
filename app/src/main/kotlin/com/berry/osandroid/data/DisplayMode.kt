package com.berry.osandroid.data

/**
 * Display modes passed to BerryOS through fw_cfg `opt/berry/display` (`WxH[@Hz]`).
 *
 * Validation mirrors BerryBoot's `Geometry::new`: sides in [16, 32768], width aligned up to
 * 32 px, framebuffer `alignedWidth * 4 * height` at most 64 MiB, refresh in [1, 1000] (60 default).
 * Pure JVM code so it can be unit-tested.
 */
object DisplayModes {
    /** Default used by releases up to 0.3.1; migrated once to [DEFAULT] for smoother TCG output. */
    const val LEGACY_DEFAULT = "1920x1080@60"
    /** Smooth TCG default: same 640×360 dp layout as 1080p, 9× fewer guest pixels. */
    const val DEFAULT = "640x360@60"

    private const val MIN_EDGE = 16
    private const val MAX_EDGE = 32768
    private const val MAX_FB_BYTES = 64L shl 20

    data class Preset(
        val mode: String,
        val label: String,
        val labelEn: String = label,
        val portrait: Boolean = false,
        val featured: Boolean = false,
    )

    /** Built-in combinations offered in the wizard and device settings. */
    val presets: List<Preset> = listOf(
        Preset("640x360@60", "640×360 流畅", "640×360 smooth", portrait = false, featured = true),
        Preset("960x540@60", "960×540 横屏", "960×540 landscape", portrait = false, featured = true),
        Preset("1280x720@60", "1280×720 横屏", "1280×720 landscape", portrait = false, featured = true),
        Preset("1920x1080@60", "1920×1080 横屏", "1920×1080 landscape", portrait = false, featured = true),
        Preset("1280x800@60", "1280×800 横屏", "1280×800 landscape"),
        Preset("1600x900@60", "1600×900 横屏", "1600×900 landscape"),
        Preset("1024x768@60", "1024×768 横屏", "1024×768 landscape"),
        Preset("800x600@60", "800×600 横屏", "800×600 landscape"),
        Preset("2560x1440@60", "2560×1440 横屏", "2560×1440 landscape"),
        Preset("1080x1920@60", "1080×1920 竖屏", "1080×1920 portrait", portrait = true),
        Preset("480x1000@60", "480×1000 竖屏", "480×1000 portrait", portrait = true),
    )

    val featuredPresets: List<Preset> get() = presets.filter { it.featured }

    private val INPUT = Regex("""^\s*(\d{1,5})\s*[xX×*]\s*(\d{1,5})(?:\s*@\s*(\d{1,4}))?\s*$""")

    fun alignedWidth(width: Int): Int = (width + 31) and 31.inv()

    /** Parses `WxH[@Hz]` and returns the canonical `WxH@Hz`, or null when out of range. */
    fun parse(input: String): String? {
        val m = INPUT.find(input) ?: return null
        val w = m.groupValues[1].toIntOrNull() ?: return null
        val h = m.groupValues[2].toIntOrNull() ?: return null
        val hzRaw = m.groupValues[3]
        val hz = if (hzRaw.isEmpty()) 60 else (hzRaw.toIntOrNull() ?: return null)
        if (w !in MIN_EDGE..MAX_EDGE || h !in MIN_EDGE..MAX_EDGE) return null
        if (hz !in 1..1000) return null
        val aw = alignedWidth(w)
        if (aw > MAX_EDGE) return null
        if (aw.toLong() * 4L * h.toLong() > MAX_FB_BYTES) return null
        return "${w}x${h}@${hz}"
    }

    private fun parts(mode: String): Triple<Int, Int, Int>? {
        val canon = parse(mode) ?: return null
        val (dims, hz) = canon.split('@', limit = 2).let { it[0] to it.getOrElse(1) { "60" } }
        val (w, h) = dims.split('x', limit = 2).let { it[0].toInt() to it[1].toInt() }
        return Triple(w, h, hz.toInt())
    }

    /** Short built-in button label, e.g. `1920×1080`. */
    fun label(mode: String): String = parts(mode)?.let { (w, h, _) -> "$w×$h" } ?: mode

    /** Full summary, e.g. `1920×1080 @ 60 Hz`. */
    fun summary(mode: String): String = parts(mode)?.let { (w, h, hz) -> "$w×$h @ $hz Hz" } ?: mode

    /** Effective output width after the 32 px ramfb alignment (e.g. 1080 → 1088). */
    fun effectiveWidth(mode: String): Int? = parts(mode)?.let { (w, _, _) -> alignedWidth(w) }
}
