package com.berry.osandroid.ui

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import androidx.compose.foundation.LocalOverscrollFactory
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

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
    var glassTier by mutableStateOf(PrismGlassTier.AUTO)
    val liquidGlass: Boolean get() = glassTier != PrismGlassTier.SOLID

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(ctx: Context) {
        val p = prefs(ctx)
        darkMode = DarkMode.entries.firstOrNull { it.key == p.getString("dark", "system") } ?: DarkMode.SYSTEM
        dynamicColor = p.getBoolean("dynamic", true)
        gitlabProject = p.getString("gitlab_project", "") ?: ""
        colorStyle = PrismColorStyle.fromKey(p.getString("color_style", "vivid"))
        primarySeed = p.getLong("primary_seed", 0xFFF44847L)
        val savedTier = p.getString("glass_tier", null)
        glassTier = if (savedTier != null) {
            PrismGlassTier.fromKey(savedTier)
        } else if (p.contains("liquid_glass") && !p.getBoolean("liquid_glass", true)) {
            PrismGlassTier.SOLID
        } else {
            PrismGlassTier.AUTO
        }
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

    fun setGlassTier(ctx: Context, v: PrismGlassTier) {
        glassTier = v
        prefs(ctx).edit().putString("glass_tier", v.key).apply()
    }

    fun setLiquidGlass(ctx: Context, v: Boolean) {
        setGlassTier(ctx, if (v) PrismGlassTier.AUTO else PrismGlassTier.SOLID)
    }
}

/** 根据当前 Android 设备 RAM、低内存标志、API 等级与省电模式自动评估建议的液态玻璃档位。 */
fun detectDeviceGlassTier(ctx: Context, pref: PrismGlassTier = AppState.glassTier): PrismGlassResolved {
    val am = runCatching { ctx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager }.getOrNull()
    val mi = ActivityManager.MemoryInfo()
    am?.getMemoryInfo(mi)
    val lowRam = am?.isLowRamDevice ?: false
    val pm = runCatching { ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager }.getOrNull()
    val powerSave = pm?.isPowerSaveMode ?: false
    return resolveGlassTier(
        pref = pref,
        totalRamBytes = mi.totalMem,
        isLowRamDevice = lowRam,
        apiLevel = Build.VERSION.SDK_INT,
        isPowerSaveMode = powerSave,
    )
}

@Composable
fun BerryTheme(content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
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
            inversePrimary = prism.primary,
            secondary = prism.secondary,
            onSecondary = prism.onSecondary,
            secondaryContainer = prism.secondaryContainer,
            onSecondaryContainer = prism.onSecondaryContainer,
            tertiary = prism.tertiary,
            onTertiary = prism.onTertiary,
            tertiaryContainer = prism.tertiaryContainer,
            onTertiaryContainer = prism.onTertiaryContainer,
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
            surfaceTint = Color.Unspecified,
            surfaceBright = prism.card,
            surfaceDim = prism.page,
            surfaceContainerLowest = if (dark) prism.page else prism.card,
            surfaceContainerLow = if (dark) prism.card else prism.card,
            surfaceContainer = prism.page,
            surfaceContainerHigh = prism.block,
            surfaceContainerHighest = prism.inset,
            outline = prism.secondaryText,
            outlineVariant = prism.separator,
            scrim = prism.scrim,
            inverseSurface = prism.text,
            inverseOnSurface = prism.page,
            primaryFixed = prism.primaryContainer,
            primaryFixedDim = prism.primary,
            onPrimaryFixed = prism.onPrimaryContainer,
            onPrimaryFixedVariant = prism.onPrimaryContainer,
            secondaryFixed = prism.secondaryContainer,
            secondaryFixedDim = prism.secondary,
            onSecondaryFixed = prism.onSecondaryContainer,
            onSecondaryFixedVariant = prism.onSecondaryContainer,
            tertiaryFixed = prism.tertiaryContainer,
            tertiaryFixedDim = prism.tertiary,
            onTertiaryFixed = prism.onTertiaryContainer,
            onTertiaryFixedVariant = prism.onTertiaryContainer,
        )
    }
    val insets = remember(screenWidthDp) {
        if (screenWidthDp > 402) PrismListInsets(20.dp, 20.dp) else PrismListInsets(16.dp, 16.dp)
    }
    val resolvedGlass = remember(AppState.glassTier, ctx) {
        detectDeviceGlassTier(ctx, AppState.glassTier)
    }
    val tokens = remember(prism, resolvedGlass, insets) {
        PrismTokens(prism, resolvedGlass, insets)
    }
    val globalOverscrollFactory = remember { PrismBounceOverscrollFactory(null) }

    CompositionLocalProvider(
        LocalPrism provides tokens,
        LocalOverscrollFactory provides globalOverscrollFactory,
    ) {
        MaterialExpressiveTheme(
            colorScheme = scheme,
            motionScheme = MotionScheme.expressive(),
            content = content,
        )
    }
}
