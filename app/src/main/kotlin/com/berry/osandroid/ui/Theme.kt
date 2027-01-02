package com.berry.osandroid.ui

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

enum class Lang { ZH, EN }

/** Tiny bilingual helper: L.z("中文", "English") follows the chosen language. */
object L {
    var lang by mutableStateOf(Lang.ZH)
    fun z(zh: String, en: String): String = if (lang == Lang.ZH) zh else en
}

enum class DarkMode(val key: String) { SYSTEM("system"), LIGHT("light"), DARK("dark") }

/** App-wide settings, observable from Compose and persisted in SharedPreferences. */
object AppState {
    private const val PREFS = "berryos"
    var darkMode by mutableStateOf(DarkMode.SYSTEM)
    var dynamicColor by mutableStateOf(true)
    var gitlabProject by mutableStateOf("")
    var colorStyle by mutableStateOf(PrismColorStyle.VIVID)
    var primarySeed by mutableStateOf(0xFFF44847L)
    var liquidGlass by mutableStateOf(true)

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(ctx: Context) {
        val p = prefs(ctx)
        darkMode = DarkMode.entries.firstOrNull { it.key == p.getString("dark", "system") } ?: DarkMode.SYSTEM
        dynamicColor = p.getBoolean("dynamic", true)
        gitlabProject = p.getString("gitlab_project", "") ?: ""
        colorStyle = PrismColorStyle.fromKey(p.getString("color_style", "vivid"))
        primarySeed = p.getLong("primary_seed", 0xFFF44847L)
        liquidGlass = p.getBoolean("liquid_glass", true)
        val code = p.getString("lang", null)
        L.lang = when (code) {
            "zh" -> Lang.ZH
            "en" -> Lang.EN
            else -> Lang.ZH
        }
    }

    fun setDark(ctx: Context, v: DarkMode) {
        darkMode = v
        prefs(ctx).edit().putString("dark", v.key).apply()
    }

    fun setDynamic(ctx: Context, v: Boolean) {
        dynamicColor = v
        prefs(ctx).edit().putBoolean("dynamic", v).apply()
    }

    fun setLang(ctx: Context, v: Lang) {
        L.lang = v
        prefs(ctx).edit().putString("lang", if (v == Lang.ZH) "zh" else "en").apply()
    }

    fun setGitlabProject(ctx: Context, v: String) {
        gitlabProject = v.trim()
        prefs(ctx).edit().putString("gitlab_project", gitlabProject).apply()
    }

    fun setColorStyle(ctx: Context, v: PrismColorStyle) {
        colorStyle = v
        prefs(ctx).edit().putString("color_style", v.key).apply()
    }

    fun setPrimarySeed(ctx: Context, v: Long) {
        primarySeed = v
        prefs(ctx).edit().putLong("primary_seed", v).apply()
    }

    fun setLiquidGlass(ctx: Context, v: Boolean) {
        liquidGlass = v
        prefs(ctx).edit().putBoolean("liquid_glass", v).apply()
    }
}

private val BerryLight = lightColorScheme(
    primary = Color(0xFF3E5F8C),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD5E3FF),
    onPrimaryContainer = Color(0xFF0B1D36),
    secondary = Color(0xFF4F6478),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD2E8FE),
    onSecondaryContainer = Color(0xFF0B1E2E),
    tertiary = Color(0xFF2E7D6C),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFA9F2E0),
    onTertiaryContainer = Color(0xFF002B24),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF8F9FF),
    onBackground = Color(0xFF191C20),
    surface = Color(0xFFF8F9FF),
    onSurface = Color(0xFF191C20),
    surfaceVariant = Color(0xFFDFE2EA),
    onSurfaceVariant = Color(0xFF41474F),
    surfaceBright = Color(0xFFF8F9FF),
    surfaceDim = Color(0xFFD8DDE5),
    surfaceContainer = Color(0xFFEDF1F7),
    surfaceContainerLow = Color(0xFFF2F4FA),
    surfaceContainerHigh = Color(0xFFE7EBF1),
    surfaceContainerHighest = Color(0xFFE1E6ED),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    outline = Color(0xFF72777F),
    outlineVariant = Color(0xFFC2C7CF),
)

private val BerryDark = darkColorScheme(
    primary = Color(0xFFAAC8FF),
    onPrimary = Color(0xFF0B2E59),
    primaryContainer = Color(0xFF28487A),
    onPrimaryContainer = Color(0xFFD5E3FF),
    secondary = Color(0xFFB7C9DE),
    onSecondary = Color(0xFF213242),
    secondaryContainer = Color(0xFF37495B),
    onSecondaryContainer = Color(0xFFD2E8FE),
    tertiary = Color(0xFF8EECDA),
    onTertiary = Color(0xFF00382F),
    tertiaryContainer = Color(0xFF145E51),
    onTertiaryContainer = Color(0xFFA9F2E0),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF101418),
    onBackground = Color(0xFFE1E2E8),
    surface = Color(0xFF101418),
    onSurface = Color(0xFFE1E2E8),
    surfaceVariant = Color(0xFF41474F),
    onSurfaceVariant = Color(0xFFC1C7CF),
    surfaceBright = Color(0xFF343A42),
    surfaceDim = Color(0xFF101418),
    surfaceContainer = Color(0xFF1A1F24),
    surfaceContainerLow = Color(0xFF191E23),
    surfaceContainerHigh = Color(0xFF232930),
    surfaceContainerHighest = Color(0xFF2D333A),
    surfaceContainerLowest = Color(0xFF0B0F13),
    outline = Color(0xFF8B9199),
    outlineVariant = Color(0xFF41474F),
)


@Composable
fun BerryTheme(content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val dark = when (AppState.darkMode) {
        DarkMode.LIGHT -> false
        DarkMode.DARK -> true
        DarkMode.SYSTEM -> isSystemInDarkTheme()
    }
    val dynamic = remember(dark, AppState.dynamicColor) {
        if (!AppState.dynamicColor) null else runCatching {
            if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        }.getOrNull()
    }
    val seed = Color(AppState.primarySeed)
    val style = AppState.colorStyle
    val prism = remember(dark, style, AppState.primarySeed, dynamic) {
        prismColors(seed, dark, style, dynamic)
    }
    val scheme = remember(prism) {
        val base = if (dark) darkColorScheme() else lightColorScheme()
        base.copy(
            primary = prism.primary,
            onPrimary = prism.onPrimary,
            primaryContainer = prism.primaryContainer,
            onPrimaryContainer = prism.onPrimaryContainer,
            secondary = prism.secondary,
            onSecondary = prism.onSecondary,
            secondaryContainer = prism.secondaryContainer,
            onSecondaryContainer = prism.onSecondaryContainer,
            tertiary = prism.tertiary,
            onTertiary = prism.onTertiary,
            error = prism.error,
            onError = prism.onError,
            errorContainer = prism.errorContainer,
            onErrorContainer = prism.onErrorContainer,
            background = prism.page,
            onBackground = prism.text,
            surface = prism.page,
            onSurface = prism.text,
            surfaceVariant = prism.block,
            onSurfaceVariant = prism.secondaryText,
            surfaceBright = prism.card,
            surfaceDim = prism.page,
            surfaceContainer = prism.page,
            surfaceContainerLow = prism.card,
            surfaceContainerLowest = prism.card,
            surfaceContainerHigh = prism.block,
            surfaceContainerHighest = prism.inset,
            outline = prism.secondaryText,
            outlineVariant = prism.separator,
            inverseSurface = prism.text,
            inverseOnSurface = prism.page,
        )
    }
    val tokens = PrismTokens(prism, AppState.liquidGlass)
    CompositionLocalProvider(LocalPrism provides tokens) {
    MaterialExpressiveTheme(
        colorScheme = scheme,
        motionScheme = MotionScheme.expressive(),
        content = content,
    )
    }
}
