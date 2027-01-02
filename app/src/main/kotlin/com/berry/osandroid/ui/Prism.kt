package com.berry.osandroid.ui

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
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
 * BerryOS Android Prism 设计系统（对齐 FlClash / prism_ui 视觉规范）。
 *
 * 原则：
 * 1. 静态卡片/分组列表 0 边框、0 阴影，靠 HCT 校准明度阶梯（page / card / block / inset）分层；
 * 2. 所有胶囊控件（Button / Dock / Segmented / Chip / BarButton）统一 CircleShape，杜绝非同心圆角；
 * 3. 亮/暗双模式与 vivid / tinted / soft / monochrome 四套风格均遵守 WCAG 对比度与零紫泄漏。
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

/** 语义化图标徽章色槽（取代按 drawable 资源 ID 随机哈希取色）。 */
enum class PrismGlyphTone {
    CONNECTION, // 主色（容器、网络、播放、核心操作）
    DATA,       // +108°（存储、镜像、下载、文件、日志）
    SETTINGS,   // -60°（外观、性能、分辨率、主题、语言）
    SYSTEM,     // 低饱和中性（关于、许可、权限、信息）
    DANGER,     // 语义红（删除、重置、错误）
    SUCCESS,    // 语义绿（运行中、已完成、校验通过）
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
    val tertiaryContainer: Color,
    val onTertiaryContainer: Color,
    val error: Color,
    val onError: Color,
    val errorContainer: Color,
    val onErrorContainer: Color,
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val page: Color,
    val card: Color,
    val block: Color,
    val inset: Color,
    val floating: Color,
    val text: Color,
    val secondaryText: Color,
    val tertiaryText: Color,
    val separator: Color,
    val border: Color,
    val glassTop: Color,
    val glassBottom: Color,
    val glassBorder: Color,
    val glassHairline: Color,
    val scrim: Color,
    val glyphPlates: List<Color>,
    val glyphInks: List<Color>,
)

/**
 * 液态玻璃与模糊性能分级（Berry Design 硬件自适应规范）：
 * - [AUTO]：按内存/系统版本/省电状态自动定级，防止低端机掉帧
 * - [FULL]：Tier 2 完整液态玻璃（高光 rim + 双层外侧柔影 + 透镜弹性 + 透明磨砂）
 * - [FROSTED]：Tier 1 轻量磨砂（单 pass 半透明渐变 + 轻外影，兼顾质感与 60/120fps）
 * - [SOLID]：Tier 0 纯净不透明（零透明混合零模糊，最佳帧率与续航）
 */
enum class PrismGlassTier(val key: String, val zh: String, val en: String) {
    AUTO("auto", "自动", "Auto"),
    FULL("full", "完整液态", "Full"),
    FROSTED("frosted", "轻量磨砂", "Frosted"),
    SOLID("solid", "纯净", "Solid");

    companion object {
        fun fromKey(key: String?): PrismGlassTier =
            entries.firstOrNull { it.key == key } ?: AUTO
    }
}

/** 实际生效的材质渲染档位。 */
enum class PrismGlassResolved(val zh: String, val en: String) {
    FULL("完整液态", "Full"),
    FROSTED("轻量磨砂", "Frosted"),
    SOLID("纯净", "Solid"),
}

/** 纯函数硬件定级（便于单测与跨平台对齐）：API 33+ 且 ≥6GiB 非省电→FULL；≥4GiB→FROSTED；其余→SOLID。 */
fun resolveGlassTier(
    pref: PrismGlassTier,
    totalRamBytes: Long,
    isLowRamDevice: Boolean,
    apiLevel: Int,
    isPowerSaveMode: Boolean,
): PrismGlassResolved = when (pref) {
    PrismGlassTier.FULL -> PrismGlassResolved.FULL
    PrismGlassTier.FROSTED -> PrismGlassResolved.FROSTED
    PrismGlassTier.SOLID -> PrismGlassResolved.SOLID
    PrismGlassTier.AUTO -> when {
        isLowRamDevice || isPowerSaveMode -> PrismGlassResolved.SOLID
        apiLevel >= 33 && totalRamBytes >= (6L shl 30) -> PrismGlassResolved.FULL
        totalRamBytes >= (4L shl 30) -> PrismGlassResolved.FROSTED
        else -> PrismGlassResolved.SOLID
    }
}

@Immutable
data class PrismListInsets(
    val pageMargin: Dp = 16.dp,
    val rowHorizontal: Dp = 16.dp,
)

@Immutable
data class PrismTokens(
    val colors: PrismColors,
    val glassTier: PrismGlassResolved = PrismGlassResolved.FULL,
    val listInsets: PrismListInsets = PrismListInsets(),
) {
    val liquidGlass: Boolean get() = glassTier != PrismGlassResolved.SOLID
}

val LocalPrism = staticCompositionLocalOf {
    PrismTokens(prismColors(Color(0xFFF44847), false, PrismColorStyle.VIVID, null), PrismGlassResolved.FULL)
}

object Prism {
    val colors: PrismColors
        @Composable
        get() = LocalPrism.current.colors

    val liquidGlass: Boolean
        @Composable
        get() = LocalPrism.current.liquidGlass

    val glassTier: PrismGlassResolved
        @Composable
        get() = LocalPrism.current.glassTier

    val insets: PrismListInsets
        @Composable
        get() = LocalPrism.current.listInsets
}

/** FlClash 默认主色（red accent）。 */
val PrismDefaultRed = Color(0xFFF44847)

/** 主题可选主色：红 / 蓝 / 绿 / 紫 / 橙 / 粉。 */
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

/** prism_ui 错误色避让（errorHue = 25°, 距 35° 内自动偏移 ±45°）。 */
private fun avoidErrorHue(hue: Float, direction: Float): Float {
    val h = ((hue % 360f) + 360f) % 360f
    val diff = abs(((h - 25f + 540f) % 360f) - 180f)
    return if (diff < 35f) ((h + 45f * direction) % 360f + 360f) % 360f else h
}

fun prismColors(
    seed: Color,
    dark: Boolean,
    style: PrismColorStyle,
    dynamic: ColorScheme?,
): PrismColors {
    val base = dynamic?.primary ?: seed
    val (hue, rawSat, rawLum) = rgbToHsl(base).let { Triple(it[0], it[1], it[2]) }
    val sat = when (style) {
        PrismColorStyle.VIVID -> rawSat.coerceAtLeast(0.65f)
        PrismColorStyle.TINTED -> rawSat.coerceAtLeast(0.58f)
        PrismColorStyle.SOFT -> (rawSat * 0.52f).coerceIn(0.28f, 0.52f)
        PrismColorStyle.MONOCHROME -> 0f
    }

    val primary = when {
        style == PrismColorStyle.MONOCHROME -> if (dark) Color(0xFFF6F6F6) else Color(0xFF1B1B1B)
        dynamic != null && style == PrismColorStyle.VIVID -> dynamic.primary
        style == PrismColorStyle.VIVID || style == PrismColorStyle.TINTED ->
            if (dark) hsl(hue, sat, rawLum.coerceIn(0.56f, 0.68f)) else base
        else -> hsl(hue, sat, if (dark) 0.72f else 0.44f) // SOFT
    }
    val onPrimary = when {
        style == PrismColorStyle.MONOCHROME -> if (dark) Color(0xFF1B1B1B) else Color(0xFFF6F6F6)
        primary.luminance() > 0.46f -> Color(0xFF161616)
        else -> Color.White
    }

    // HCT 校准表面明度阶梯（对照 prism_ui Light T=94/98/94/90, Dark T=6/15/21/27）
    val neutralPage = if (dark) Color(0xFF131313) else Color(0xFFEEEEEE)
    val neutralCard = if (dark) Color(0xFF262626) else Color(0xFFF9F9F9)
    val neutralBlock = if (dark) Color(0xFF323232) else Color(0xFFEEEEEE)
    val neutralInset = if (dark) Color(0xFF404040) else Color(0xFFE2E2E2)

    val tintWeight = when (style) {
        PrismColorStyle.TINTED -> if (dark) 0.085f else 0.055f
        PrismColorStyle.SOFT -> if (dark) 0.030f else 0.020f
        PrismColorStyle.VIVID -> if (dark) 0.014f else 0.008f
        PrismColorStyle.MONOCHROME -> 0f
    }
    val tintSource = hsl(hue, sat.coerceAtLeast(0.45f), if (dark) 0.50f else 0.55f)
    val page = if (tintWeight > 0f) lerp(neutralPage, tintSource, tintWeight) else neutralPage
    val card = if (tintWeight > 0f) lerp(neutralCard, tintSource, tintWeight * if (dark) 0.85f else 0.40f) else neutralCard
    val block = if (tintWeight > 0f) lerp(neutralBlock, tintSource, tintWeight * 1.10f) else neutralBlock
    val inset = if (tintWeight > 0f) lerp(neutralInset, tintSource, tintWeight * 1.25f) else neutralInset
    val floating = if (dark) block else card

    val primaryContainer = when (style) {
        PrismColorStyle.MONOCHROME -> if (dark) Color(0xFF38383A) else Color(0xFFE2E2E2)
        else -> hsl(hue, (sat * 0.48f).coerceAtMost(0.55f), if (dark) 0.25f else 0.91f)
    }
    val onPrimaryContainer = when (style) {
        PrismColorStyle.MONOCHROME -> if (dark) Color(0xFFF6F6F6) else Color(0xFF1B1B1B)
        else -> hsl(hue, (sat * 0.55f).coerceAtMost(0.65f), if (dark) 0.92f else 0.22f)
    }

    val secondary = when (style) {
        PrismColorStyle.MONOCHROME -> if (dark) Color(0xFFC6C6C6) else Color(0xFF474747)
        else -> hsl((hue + 18f) % 360f, sat * 0.42f, if (dark) 0.72f else 0.44f)
    }
    val secondaryContainer = when (style) {
        PrismColorStyle.MONOCHROME -> if (dark) Color(0xFF323232) else Color(0xFFE8E8E8)
        else -> hsl(hue, sat * 0.26f, if (dark) 0.24f else 0.90f)
    }
    val tertiaryHue = avoidErrorHue(hue + 108f, +1f)
    val tertiary = when (style) {
        PrismColorStyle.MONOCHROME -> if (dark) Color(0xFFA8A8A8) else Color(0xFF5C5C5C)
        else -> hsl(tertiaryHue, sat * 0.72f, if (dark) 0.68f else 0.44f)
    }
    val tertiaryContainer = when (style) {
        PrismColorStyle.MONOCHROME -> if (dark) Color(0xFF363636) else Color(0xFFE6E6E6)
        else -> hsl(tertiaryHue, (sat * 0.35f).coerceAtMost(0.45f), if (dark) 0.24f else 0.90f)
    }
    val onTertiaryContainer = when (style) {
        PrismColorStyle.MONOCHROME -> if (dark) Color(0xFFF6F6F6) else Color(0xFF1B1B1B)
        else -> hsl(tertiaryHue, (sat * 0.5f).coerceAtMost(0.6f), if (dark) 0.92f else 0.20f)
    }

    // 文本与分割线（保证 Light secondaryText 对比度 > 7:1，绝不发灰失读）
    val text = if (dark) Color(0xFFF6F6F6) else Color(0xFF1B1B1B)
    val secondaryText = if (dark) Color(0xFFC6C6C6) else Color(0xFF525257)
    val tertiaryText = if (dark) Color(0xFF8E8E93) else Color(0xFF8A8A8E)
    val separator = if (dark) Color(0x26FFFFFF) else Color(0x24000000)
    val border = if (dark) Color(0x22FFFFFF) else Color(0x18000000)

    // 语义状态色（对齐 prism_ui iOS 27 语义色板）
    val error = if (dark) Color(0xFFFF4245) else Color(0xFFFF383C)
    val onError = Color.White
    val errorContainer = if (dark) Color(0xFF471917) else Color(0xFFFFE5E4)
    val onErrorContainer = if (dark) Color(0xFFFFDAD8) else Color(0xFF5F0E0B)
    val success = if (dark) Color(0xFF30D158) else Color(0xFF34C759)
    val onSuccess = Color.White
    val successContainer = if (dark) Color(0xFF163820) else Color(0xFFE3F7E8)
    val warning = if (dark) Color(0xFFFF9F0A) else Color(0xFFFF8D28)
    val warningContainer = if (dark) Color(0xFF402B0E) else Color(0xFFFFF0DE)

    // 4 组语义 GlyphBadge 色板（支持真单色 + 错误色避让）
    val plates: List<Color>
    val inks: List<Color>
    if (style == PrismColorStyle.MONOCHROME) {
        plates = if (dark) {
            listOf(Color(0xFFF2F2F2), Color(0xFFD0D0D0), Color(0xFFAEAEAE), Color(0xFF8C8C8C))
        } else {
            listOf(Color(0xFF202020), Color(0xFF4A4A4A), Color(0xFF707070), Color(0xFF909090))
        }
        inks = plates.map { if (dark) Color(0xFF161616) else Color.White }
    } else {
        val plateL = if (dark) 0.56f else 0.48f
        val plateS = sat.coerceIn(0.45f, 0.85f)
        val dataHue = avoidErrorHue(hue + 108f, +1f)
        val settingsHue = avoidErrorHue(hue - 60f, -1f)
        plates = listOf(
            primary,
            hsl(dataHue, plateS, plateL),
            hsl(settingsHue, plateS, plateL),
            hsl(hue, 0.12f, if (dark) 0.52f else 0.50f),
        )
        inks = plates.mapIndexed { idx, p ->
            if (idx == 0) onPrimary
            else if (p.luminance() > 0.48f) Color(0xFF161616) else Color.White
        }
    }

    // Liquid Glass 表面参数（对齐 prism_ui pill / regular 预设）
    val darkGlassBase = lerp(card, Color.White, 0.08f)
    val glassTop = if (dark) darkGlassBase.copy(alpha = 0.93f) else Color(0xFFFDFDFD).copy(alpha = 0.96f)
    val glassBottom = if (dark) darkGlassBase.copy(alpha = 0.86f) else Color(0xFFF4F4F4).copy(alpha = 0.90f)
    val glassBorder = if (dark) Color(0x2EFFFFFF) else Color(0x88FFFFFF)
    val glassHairline = if (dark) Color(0x14FFFFFF) else Color(0x1A000000)
    val scrim = if (dark) Color(0x7A000000) else Color(0x33000000)

    return PrismColors(
        dark = dark,
        style = style,
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = secondary,
        onSecondary = if (secondary.luminance() > 0.46f) Color(0xFF161616) else Color.White,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = if (dark) Color(0xFFE5E5EA) else Color(0xFF1B1B1B),
        tertiary = tertiary,
        onTertiary = if (tertiary.luminance() > 0.46f) Color(0xFF161616) else Color.White,
        tertiaryContainer = tertiaryContainer,
        onTertiaryContainer = onTertiaryContainer,
        error = error,
        onError = onError,
        errorContainer = errorContainer,
        onErrorContainer = onErrorContainer,
        success = success,
        onSuccess = onSuccess,
        successContainer = successContainer,
        warning = warning,
        warningContainer = warningContainer,
        page = page,
        card = card,
        block = block,
        inset = inset,
        floating = floating,
        text = text,
        secondaryText = secondaryText,
        tertiaryText = tertiaryText,
        separator = separator,
        border = border,
        glassTop = glassTop,
        glassBottom = glassBottom,
        glassBorder = glassBorder,
        glassHairline = glassHairline,
        scrim = scrim,
        glyphPlates = plates,
        glyphInks = inks,
    )
}

/** 硬件加速连续圆角（无单段贝塞尔 C² 折点，支持原生 RenderNode 投影与抗锯齿）。 */
class PrismSquircle(private val radius: Dp) : Shape {
    private val delegate = RoundedCornerShape(radius)
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        delegate.createOutline(size, layoutDirection, density)

    override fun equals(other: Any?): Boolean = other is PrismSquircle && other.radius == radius
    override fun hashCode(): Int = radius.hashCode()
}

/** 标准化 Prism 圆角阶梯（严格同心，全胶囊一律用 CircleShape）。 */
object PrismShapes {
    val xs: Shape = RoundedCornerShape(4.dp)
    val sm: Shape = RoundedCornerShape(8.dp)       // GlyphBadge / Tag
    val md: Shape = RoundedCornerShape(16.dp)      // 独立卡片 / 普通输入框 / Notice
    val lg: Shape = RoundedCornerShape(20.dp)
    val xl: Shape = RoundedCornerShape(24.dp)      // 弹窗内胶囊输入框
    val group: Shape = RoundedCornerShape(26.dp)   // Inset Grouped 分组列表容器
    val card: Shape = RoundedCornerShape(16.dp)    // 独立内容卡片（不再臃肿 26dp）
    val floating: Shape = RoundedCornerShape(28.dp) // Sheet / 浮层
    val alert: Shape = RoundedCornerShape(34.dp)   // iOS 居中弹窗
    val button: Shape = CircleShape                // 全胶囊按钮
    val chip: Shape = CircleShape                  // 全胶囊 Chip
    val badge: Shape = RoundedCornerShape(8.dp)    // 30dp 图标徽章
    val full: Shape = CircleShape
}

/** Berry Design 排版阶梯（针对中英文混排高分屏校准，清爽不拥挤）。 */
object PrismType {
    private val family = FontFamily.Default
    val display = TextStyle(fontFamily = family, fontSize = 36.sp, lineHeight = 42.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.sp)
    val largeTitle = TextStyle(fontFamily = family, fontSize = 31.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp)
    val title1 = TextStyle(fontFamily = family, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp)
    val pageTitle = TextStyle(fontFamily = family, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp)
    val title2 = TextStyle(fontFamily = family, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.1).sp)
    val title3 = TextStyle(fontFamily = family, fontSize = 18.sp, lineHeight = 23.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.sp)
    val headline = TextStyle(fontFamily = family, fontSize = 15.5.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.1).sp)
    val body = TextStyle(fontFamily = family, fontSize = 15.5.sp, lineHeight = 21.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.sp)
    val callout = TextStyle(fontFamily = family, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.sp)
    val subheadline = TextStyle(fontFamily = family, fontSize = 13.5.sp, lineHeight = 18.5.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.sp)
    val button = TextStyle(fontFamily = family, fontSize = 14.5.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp)
    val footnote = TextStyle(fontFamily = family, fontSize = 12.5.sp, lineHeight = 17.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.sp)
    val caption1 = TextStyle(fontFamily = family, fontSize = 11.5.sp, lineHeight = 15.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.sp)
    val caption2 = TextStyle(fontFamily = family, fontSize = 10.5.sp, lineHeight = 13.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.sp)
    val dockLabel = TextStyle(fontFamily = family, fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.1.sp)
    val mono = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.5.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.sp)

    // 兼容旧页面排版名（统一映射至 iOS/prism_ui 尺度）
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
