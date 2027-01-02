package com.berry.osandroid.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * BerryOS Android 的 Prism 设计系统。
 *
 * 视觉语言移植自 FlClash 使用的 prism_ui（iOS 风格连续曲率、分组列表、
 * Material You 动态取色与四种配色风格），用 Jetpack Compose 原生绘制，
 * 不引入 Flutter 运行时。
 */
enum class PrismColorStyle(val key: String, val zh: String, val en: String) {
    VIVID("vivid", "鲜明", "Vivid"),
    TINTED("tinted", "着色", "Tinted"),
    SOFT("soft", "柔和", "Soft"),
    MONOCHROME("monochrome", "单色", "Monochrome");

    companion object {
        fun fromKey(key: String?): PrismColorStyle =
            entries.firstOrNull { it.key == key } ?: VIVID
    }
}

@Immutable
data class PrismColors(
    val dark: Boolean,
    val style: PrismColorStyle,
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val secondary: Color,
    val onSecondary: Color,
    val secondaryContainer: Color,
    val onSecondaryContainer: Color,
    val tertiary: Color,
    val onTertiary: Color,
    val error: Color,
    val onError: Color,
    val errorContainer: Color,
    val onErrorContainer: Color,
    val success: Color,
    val warning: Color,
    val page: Color,
    val card: Color,
    val block: Color,
    val inset: Color,
    val text: Color,
    val secondaryText: Color,
    val tertiaryText: Color,
    val separator: Color,
    val border: Color,
    val glassTop: Color,
    val glassBottom: Color,
    val glassBorder: Color,
    val glyphPlates: List<Color>,
    val glyphInks: List<Color>,
)

@Immutable
data class PrismTokens(
    val colors: PrismColors,
    val liquidGlass: Boolean,
)

val LocalPrism = staticCompositionLocalOf {
    PrismTokens(prismColors(Color(0xFFF44847), false, PrismColorStyle.VIVID, null), true)
}

object Prism {
    val colors: PrismColors
        @androidx.compose.runtime.Composable
        get() = LocalPrism.current.colors

    val liquidGlass: Boolean
        @androidx.compose.runtime.Composable
        get() = LocalPrism.current.liquidGlass
}

/** FlClash 默认主色（red accent）。 */
val PrismDefaultRed = Color(0xFFF44847)

/** 主题可选主色，顺序对应 FlClash 风格的红 / 蓝 / 绿 / 紫 / 橙 / 粉。 */
val PrismSeedChoices: List<Pair<Long, Color>> = listOf(
    0xFFF44847L to Color(0xFFF44847),
    0xFF007AFFL to Color(0xFF007AFF),
    0xFF34C759L to Color(0xFF34C759),
    0xFFAF52DEL to Color(0xFFAF52DE),
    0xFFFF9500L to Color(0xFFFF9500),
    0xFFFF2D55L to Color(0xFFFF2D55),
)

private fun clamp01(v: Float): Float = v.coerceIn(0f, 1f)

private fun rgbToHsl(color: Color): FloatArray {
    val r = color.red
    val g = color.green
    val b = color.blue
    val mx = max(r, max(g, b))
    val mn = min(r, min(g, b))
    val l = (mx + mn) / 2f
    val d = mx - mn
    val s = if (d == 0f) 0f else d / (1f - abs(2f * l - 1f)).coerceAtLeast(0.0001f)
    val h = when {
        d == 0f -> 0f
        mx == r -> 60f * (((g - b) / d) % 6f)
        mx == g -> 60f * (((b - r) / d) + 2f)
        else -> 60f * (((r - g) / d) + 4f)
    }
    return floatArrayOf((h + 360f) % 360f, clamp01(s), clamp01(l))
}

private fun hsl(h: Float, s: Float, l: Float): Color =
    Color.hsl(if (h < 0f) (h % 360f + 360f) % 360f else h % 360f, clamp01(s), clamp01(l))

fun prismColors(
    seed: Color,
    dark: Boolean,
    style: PrismColorStyle,
    dynamic: ColorScheme?,
): PrismColors {
    val base = dynamic?.primary ?: seed
    val (hue, rawSat, rawLum) = rgbToHsl(base).let { Triple(it[0], it[1], it[2]) }
    val sat = when (style) {
        PrismColorStyle.VIVID -> rawSat.coerceAtLeast(0.62f)
        PrismColorStyle.TINTED -> rawSat.coerceAtLeast(0.5f)
        PrismColorStyle.SOFT -> rawSat * 0.55f
        PrismColorStyle.MONOCHROME -> 0f
    }
    val primary = when {
        dynamic != null -> dynamic.primary
        style == PrismColorStyle.VIVID || style == PrismColorStyle.TINTED ->
            if (dark) hsl(hue, sat, rawLum.coerceIn(0.6f, 0.68f)) else base
        style == PrismColorStyle.SOFT -> hsl(hue, sat, if (dark) 0.68f else 0.46f)
        else -> hsl(hue, 0f, if (dark) 0.78f else 0.34f)
    }
    val onPrimary = if (primary.luminance() > 0.52f) Color(0xFF161616) else Color.White
    val primaryContainer = hsl(hue, sat * 0.34f, if (dark) 0.26f else 0.9f)
    val onPrimaryContainer = hsl(hue, sat * 0.45f, if (dark) 0.92f else 0.2f)
    val tint = when (style) {
        PrismColorStyle.TINTED -> 0.075f
        PrismColorStyle.VIVID -> 0.022f
        PrismColorStyle.SOFT -> 0.03f
        PrismColorStyle.MONOCHROME -> 0f
    }
    val page = hsl(hue, tint * if (dark) 0.55f else 1f, if (dark) 0.058f else 0.95f)
    val card = hsl(hue, tint * if (dark) 0.85f else 0.45f, if (dark) 0.11f else 0.992f)
    val block = hsl(hue, tint * if (dark) 1.1f else 1.15f, if (dark) 0.165f else 0.905f)
    val inset = hsl(hue, tint * if (dark) 1.2f else 1.25f, if (dark) 0.225f else 0.865f)
    val text = if (dark) Color(0xFFF2F2F7) else Color(0xFF1C1C1E)
    val secondaryText = if (dark) Color(0x99EBEBF5) else Color(0x996C6C70)
    val tertiaryText = if (dark) Color(0x66EBEBF5) else Color(0x806C6C70)
    val separator = if (dark) Color(0x1FFFFFFF) else Color(0x16000000)
    val border = if (dark) Color(0x14FFFFFF) else Color(0x0D000000)
    val secondary = hsl((hue + 16f) % 360f, sat * 0.4f, if (dark) 0.72f else 0.44f)
    val secondaryContainer = hsl(hue, sat * 0.28f, if (dark) 0.24f else 0.9f)
    val tertiary = hsl((hue + 108f) % 360f, sat * 0.75f, if (dark) 0.68f else 0.48f)
    val error = if (dark) Color(0xFFFF453A) else Color(0xFFFF3B30)
    val onError = Color.White
    val errorContainer = if (dark) Color(0xFF4A1714) else Color(0xFFFFE5E3)
    val onErrorContainer = if (dark) Color(0xFFFFDAD6) else Color(0xFF5A0B08)
    val success = if (dark) Color(0xFF30D158) else Color(0xFF34C759)
    val warning = if (dark) Color(0xFFFFD60A) else Color(0xFFFF9F0A)
    val plateTone = if (dark) 0.62f else 0.52f
    val plateSat = max(sat, 0.55f)
    val plates = listOf(
        hsl(hue, plateSat, plateTone),
        hsl(hue + 108f, plateSat, plateTone),
        hsl(hue - 60f, plateSat, plateTone),
        hsl(hue, 0.14f, if (dark) 0.6f else 0.56f),
    )
    val inks = plates.map { p -> if (p.luminance() > 0.5f) hsl(hue, 0.3f, 0.16f) else Color.White }
    val glassTop = card.copy(alpha = if (dark) 0.86f else 0.9f)
    val glassBottom = card.copy(alpha = if (dark) 0.68f else 0.72f)
    val glassBorder = if (dark) Color(0x38FFFFFF) else Color(0xA6FFFFFF)
    return PrismColors(
        dark = dark, style = style,
        primary = primary, onPrimary = onPrimary,
        primaryContainer = primaryContainer, onPrimaryContainer = onPrimaryContainer,
        secondary = secondary, onSecondary = if (secondary.luminance() > 0.5f) Color(0xFF161616) else Color.White,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = if (dark) Color(0xFFE5E5EA) else Color(0xFF1C1C1E),
        tertiary = tertiary, onTertiary = if (tertiary.luminance() > 0.5f) Color(0xFF161616) else Color.White,
        error = error, onError = onError, errorContainer = errorContainer, onErrorContainer = onErrorContainer,
        success = success, warning = warning,
        page = page, card = card, block = block, inset = inset,
        text = text, secondaryText = secondaryText, tertiaryText = tertiaryText,
        separator = separator, border = border,
        glassTop = glassTop, glassBottom = glassBottom, glassBorder = glassBorder,
        glyphPlates = plates, glyphInks = inks,
    )
}

/** 连续曲率圆角（squircle）路径，近似 iOS/prism_ui 的 superellipse。 */
class PrismSquircle(private val radius: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val r = with(density) { radius.toPx() }.coerceAtMost(min(size.width, size.height) / 2f)
        if (r <= 0.01f) return Outline.Rectangle(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height))
        val w = size.width
        val h = size.height
        val k = r * 0.34f
        val path = Path().apply {
            moveTo(r, 0f)
            lineTo(w - r, 0f)
            cubicTo(w - k, 0f, w, k, w, r)
            lineTo(w, h - r)
            cubicTo(w, h - k, w - k, h, w - r, h)
            lineTo(r, h)
            cubicTo(k, h, 0f, h - k, 0f, h - r)
            lineTo(0f, r)
            cubicTo(0f, k, k, 0f, r, 0f)
            close()
        }
        return Outline.Generic(path)
    }
}

object PrismShapes {
    val xs = PrismSquircle(4.dp)
    val sm = PrismSquircle(8.dp)
    val md = PrismSquircle(16.dp)
    val lg = PrismSquircle(20.dp)
    val xl = PrismSquircle(24.dp)
    val group = PrismSquircle(26.dp)
    val card = PrismSquircle(26.dp)
    val alert = PrismSquircle(34.dp)
    val button = PrismSquircle(22.dp)
    val chip = PrismSquircle(16.dp)
    val badge = PrismSquircle(9.dp)
    val full = androidx.compose.foundation.shape.CircleShape
}

/** iOS Dynamic Type 尺度的 1:1 Compose 版（prism_ui typography.dart）。 */
object PrismType {
    private val family = FontFamily.Default
    val display = TextStyle(fontFamily = family, fontSize = 40.sp, lineHeight = 44.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.sp)
    val largeTitle = TextStyle(fontFamily = family, fontSize = 34.sp, lineHeight = 41.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.sp)
    val title1 = TextStyle(fontFamily = family, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.sp)
    val pageTitle = TextStyle(fontFamily = family, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp)
    val title2 = TextStyle(fontFamily = family, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.sp)
    val title3 = TextStyle(fontFamily = family, fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.sp)
    val headline = TextStyle(fontFamily = family, fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp)
    val body = TextStyle(fontFamily = family, fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.sp)
    val callout = TextStyle(fontFamily = family, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.sp)
    val subheadline = TextStyle(fontFamily = family, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.sp)
    val footnote = TextStyle(fontFamily = family, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.sp)
    val caption1 = TextStyle(fontFamily = family, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.sp)
    val caption2 = TextStyle(fontFamily = family, fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.sp)
    // 兼容旧页面里 Material 3 Expressive 的排版名，统一映射到 iOS/prism_ui 尺度。
    val displayLarge = display
    val headlineSmallEmphasized = title2
    val titleLargeEmphasized = title2
    val titleMediumEmphasized = callout.copy(fontWeight = FontWeight.SemiBold)
    val titleSmallEmphasized = footnote.copy(fontWeight = FontWeight.SemiBold)
    val bodyLarge = body
    val bodyLargeEmphasized = body.copy(fontWeight = FontWeight.SemiBold)
    val bodyMedium = subheadline
    val bodyMediumEmphasized = subheadline.copy(fontWeight = FontWeight.SemiBold)
    val bodySmall = footnote
    val labelLarge = footnote.copy(fontWeight = FontWeight.SemiBold)
    val labelLargeEmphasized = footnote.copy(fontWeight = FontWeight.SemiBold)
    val labelMedium = caption1
}
