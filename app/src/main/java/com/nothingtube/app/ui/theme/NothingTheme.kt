package com.nothingtube.app.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.nothingtube.app.data.AppSettings
import com.nothingtube.app.data.UiStyleExtras
import com.nothingtube.app.ui.player.PlayerAmbientBridge
import java.io.File

/**
 * DETUBE+ design palette (the look of the DETUBE+ app): monochrome surfaces with a single blue accent,
 * large radii and the rounded Nunito typeface. Dark: #0F0F0F / #161618 / #F1F1F1; light: #FAFAFC / #FFFFFF / #0F0F0F.
 */
object DetubePalette {
    val BlueDark = Color(0xFF3EA6FF)
    val BlueLight = Color(0xFF1F5CF2)
    val DockDark = Color(0xD9161618)      // rgba(22,22,24,.85)
    val DockDarkSearching = Color(0xFF151519)
    val DockLight = Color(0xCCFAFAFC)     // rgba(250,250,252,.8)
    val DockLightSearching = Color(0xFFFAFAFC)
    val SheetDark = Color(0xF518181B)     // rgba(24,24,27,.96)
    val SheetLight = Color(0xFAFAFAFC)
    val BorderDark = Color(0x1EFFFFFF)    // rgba(255,255,255,.12)
    val BorderLight = Color(0x0F000000)   // rgba(0,0,0,.06)
    val Light = Color(0xFFF1F1F1)
    val Ink = Color(0xFF0F0F0F)
}

val DetubeFontFamily: FontFamily by lazy {
    FontFamily(
        androidx.compose.ui.text.font.Font(com.nothingtube.app.R.font.nunito_regular, FontWeight.Normal),
        androidx.compose.ui.text.font.Font(com.nothingtube.app.R.font.nunito_semibold, FontWeight.SemiBold),
        androidx.compose.ui.text.font.Font(com.nothingtube.app.R.font.nunito_bold, FontWeight.Bold),
        androidx.compose.ui.text.font.Font(com.nothingtube.app.R.font.nunito_extrabold, FontWeight.ExtraBold)
    )
}

private fun buildDetubeTypography(): Typography {
    val base = Typography()
    val f = DetubeFontFamily
    return Typography(
        displayLarge = TextStyle(fontFamily = f, fontWeight = FontWeight.ExtraBold, fontSize = 26.sp, letterSpacing = (-0.3).sp),
        displayMedium = base.displayMedium.copy(fontFamily = f, fontWeight = FontWeight.ExtraBold),
        displaySmall = base.displaySmall.copy(fontFamily = f, fontWeight = FontWeight.ExtraBold),
        headlineLarge = base.headlineLarge.copy(fontFamily = f, fontWeight = FontWeight.ExtraBold),
        headlineMedium = base.headlineMedium.copy(fontFamily = f, fontWeight = FontWeight.ExtraBold),
        headlineSmall = base.headlineSmall.copy(fontFamily = f, fontWeight = FontWeight.ExtraBold),
        titleLarge = TextStyle(fontFamily = f, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, letterSpacing = (-0.2).sp),
        titleMedium = TextStyle(fontFamily = f, fontWeight = FontWeight.Bold, fontSize = 15.sp, letterSpacing = (-0.1).sp),
        titleSmall = base.titleSmall.copy(fontFamily = f, fontWeight = FontWeight.Bold),
        bodyLarge = base.bodyLarge.copy(fontFamily = f, fontWeight = FontWeight.Normal),
        bodyMedium = TextStyle(fontFamily = f, fontWeight = FontWeight.Normal, fontSize = 14.5.sp, lineHeight = 20.sp),
        bodySmall = base.bodySmall.copy(fontFamily = f, fontWeight = FontWeight.Normal),
        labelLarge = base.labelLarge.copy(fontFamily = f, fontWeight = FontWeight.Bold),
        labelMedium = base.labelMedium.copy(fontFamily = f, fontWeight = FontWeight.Bold),
        labelSmall = TextStyle(fontFamily = f, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
    )
}

object NothingColors {
    var isLightTheme by mutableStateOf(false)
    /** True when the DETUBE+ design preset is active (see UiStyleManager.isDetubeDesign). */
    var detubeDesign by mutableStateOf(false)
    var accentColor by mutableStateOf(Color(0xFFD71921))
    var customTextColor by mutableStateOf<Color?>(null)
    var buttonColorMode by mutableStateOf("interface")
    var customButtonColor by mutableStateOf(Color(0xFFD71921))
    var accentIconsEnabled by mutableStateOf(false)
    var appFontFamily by mutableStateOf<FontFamily>(FontFamily.SansSerif)
    var overrideMonoFont by mutableStateOf(false)
    val MonoFont: FontFamily get() = if (overrideMonoFont) appFontFamily else FontFamily.Monospace

    val Black: Color get() = if (detubeDesign) (if (isLightTheme) Color(0xFFFAFAFC) else Color(0xFF0F0F0F)) else if (isLightTheme) Color(0xFFF3F3F0) else Color(0xFF111214)
    val Surface: Color get() = if (detubeDesign) (if (isLightTheme) Color(0xFFFFFFFF) else Color(0xFF161618)) else if (isLightTheme) Color(0xFFFFFFFF) else Color(0xFF1C1D20)
    val SurfaceElevated: Color get() = if (detubeDesign) (if (isLightTheme) Color(0xFFF1F1F3) else Color(0xFF1F1F22)) else if (isLightTheme) Color(0xFFE9E9E6) else Color(0xFF2B2D31)
    val Border: Color get() = if (detubeDesign) (if (isLightTheme) Color(0xFFE2E2E6) else Color(0xFF2C2C30)) else if (isLightTheme) Color(0xFFD8D8D4) else Color(0xFF32343A)
    val BorderSubtle: Color get() = if (detubeDesign) (if (isLightTheme) Color(0xFFEBEBEF) else Color(0xFF222226)) else if (isLightTheme) Color(0xFFE6E6E2) else Color(0xFF26282C)
    val White: Color get() = if (detubeDesign) (if (isLightTheme) DetubePalette.Ink else DetubePalette.Light) else customTextColor ?: if (isLightTheme) Color(0xFF111318) else Color(0xFFF3F4F7)
    val TextPrimary: Color get() = White
    val TextSecondary: Color get() = if (detubeDesign) (if (isLightTheme) Color(0xFF77777C) else Color(0xFF8E8E93)) else customTextColor?.copy(alpha = 0.76f) ?: if (isLightTheme) Color(0xFF4E5361) else Color(0xFFADAFB9)
    val TextMuted: Color get() = if (detubeDesign) (if (isLightTheme) Color(0xFF9A9A9F) else Color(0xFF6A6A6F)) else customTextColor?.copy(alpha = 0.58f) ?: if (isLightTheme) Color(0xFF5E6472) else Color(0xFF878B98)
    val Red: Color get() = accentColor
    val RedGlow: Color get() = accentColor.copy(alpha = 0.18f)
    val DotGrid: Color get() = if (isLightTheme) Color(0x12111318) else Color(0x16FFFFFF)

    val isButtonsColored: Boolean get() = buttonColorMode != "interface"
    val ButtonBg: Color get() = when (buttonColorMode) {
        "same" -> accentColor
        "custom" -> customButtonColor
        else -> if (isLightTheme) Color(0xFF141518) else Color(0xFFFFFFFF)
    }
    val ButtonFg: Color get() = if (buttonColorMode == "interface") {
        if (isLightTheme) Color(0xFFFFFFFF) else Color(0xFF121316)
    } else {
        val bg = ButtonBg
        val lum = 0.299f * bg.red + 0.587f * bg.green + 0.114f * bg.blue
        if (lum > 0.62f) Color(0xFF121316) else Color.White
    }
    val ButtonIdleBg: Color get() = if (isButtonsColored) {
        ButtonBg.copy(alpha = if (isLightTheme) 0.15f else 0.22f)
    } else {
        SurfaceElevated
    }
    val IconTint: Color get() = if (accentIconsEnabled) {
        val base = if (buttonColorMode == "custom") customButtonColor else accentColor
        val lum = 0.299f * base.red + 0.587f * base.green + 0.114f * base.blue
        when {
            !isLightTheme && lum < 0.20f -> lerp(base, Color.White, 0.55f)
            isLightTheme && lum > 0.80f -> lerp(base, Color(0xFF141518), 0.55f)
            else -> base
        }
    } else {
        White
    }
    val IconSecondaryTint: Color get() = if (accentIconsEnabled) {
        IconTint.copy(alpha = 0.78f)
    } else {
        TextSecondary
    }
}

private fun buildNothingTypography(family: FontFamily): Typography {
    val base = Typography()
    return Typography(
        displayLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSize = 26.sp,
            letterSpacing = (-0.6).sp,
            fontFeatureSettings = "tnum"
        ),
        displayMedium = base.displayMedium.copy(fontFamily = family),
        displaySmall = base.displaySmall.copy(fontFamily = family),
        headlineLarge = base.headlineLarge.copy(fontFamily = family),
        headlineMedium = base.headlineMedium.copy(fontFamily = family),
        headlineSmall = base.headlineSmall.copy(fontFamily = family),
        titleLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.SemiBold,
            fontSize = 18.sp,
            letterSpacing = (-0.3).sp,
            fontFeatureSettings = "tnum"
        ),
        titleMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            letterSpacing = (-0.15).sp,
            fontFeatureSettings = "tnum"
        ),
        titleSmall = base.titleSmall.copy(fontFamily = family),
        bodyLarge = base.bodyLarge.copy(fontFamily = family, fontFeatureSettings = "tnum"),
        bodyMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Normal,
            fontSize = 14.5.sp,
            lineHeight = 20.sp,
            fontFeatureSettings = "tnum"
        ),
        bodySmall = base.bodySmall.copy(fontFamily = family),
        labelLarge = base.labelLarge.copy(fontFamily = family),
        labelMedium = base.labelMedium.copy(fontFamily = family),
        labelSmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Medium,
            fontSize = 12.5.sp,
            fontFeatureSettings = "tnum"
        )
    )
}

val NothingTypography = buildNothingTypography(FontFamily.SansSerif)

@Composable
fun NothingTubeTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    UiStyleExtras.ensureInit(context)
    val themeMode by AppSettings.themeMode.collectAsState()
    val accentId by AppSettings.accentColor.collectAsState()
    val customArgb by AppSettings.customAccentArgb.collectAsState()
    val customTextEnabled by AppSettings.customTextColorEnabled.collectAsState()
    val customTextArgb by AppSettings.customTextArgb.collectAsState()
    val buttonColorMode by AppSettings.buttonColorMode.collectAsState()
    val customButtonArgb by AppSettings.customButtonArgb.collectAsState()
    val accentIconsOn by AppSettings.accentIconsEnabled.collectAsState()
    val uiPresetNow by com.nothingtube.app.data.UiStyleManager.uiPreset.collectAsState()
    val liveAmb by PlayerAmbientBridge.liveAccentColor.collectAsState()
    val dynamicColorsOn by UiStyleExtras.dynamicColorsEnabled.collectAsState()
    val fontStyle by UiStyleExtras.appFontStyle.collectAsState()
    val customFontPath by UiStyleExtras.customFontPath.collectAsState()

    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        "dark" -> true
        "light" -> false
        else -> systemDark
    }
    NothingColors.isLightTheme = !useDark
    val detubeNow = com.nothingtube.app.data.UiStyleManager.isDetubeDesign(uiPresetNow)
    NothingColors.detubeDesign = detubeNow

    val resolvedCustomText = if (!detubeNow && !com.nothingtube.app.data.UiStyleManager.isYtLayout(uiPresetNow) && customTextEnabled) Color(customTextArgb) else null
    if (NothingColors.customTextColor != resolvedCustomText) {
        NothingColors.customTextColor = resolvedCustomText
    }

    val dynamicScheme = if (!detubeNow && dynamicColorsOn && !com.nothingtube.app.data.UiStyleManager.isYtLayout(uiPresetNow) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else null

    val targetAccent = when {
        detubeNow -> if (useDark) DetubePalette.BlueDark else DetubePalette.BlueLight
        dynamicScheme != null -> dynamicScheme.primary
        accentId == "ambilight" -> liveAmb
        accentId == "custom" -> Color(customArgb)
        else -> Color(AppSettings.accentColorArgb(accentId))
    }
    val animatedAccent by animateColorAsState(
        targetValue = targetAccent,
        animationSpec = tween(if (accentId == "custom") 90 else 220),
        label = "globalAccent"
    )
    if (NothingColors.accentColor != animatedAccent) {
        NothingColors.accentColor = animatedAccent
    }
    val effBtnMode = if (com.nothingtube.app.data.UiStyleManager.isYtLayout(uiPresetNow)) "interface" else buttonColorMode
    if (NothingColors.buttonColorMode != effBtnMode) {
        NothingColors.buttonColorMode = effBtnMode
    }
    val animatedCustomBtn by animateColorAsState(
        targetValue = Color(customButtonArgb),
        animationSpec = tween(120),
        label = "globalBtnColor"
    )
    if (NothingColors.customButtonColor != animatedCustomBtn) {
        NothingColors.customButtonColor = animatedCustomBtn
    }
    val effAccentIcons = !com.nothingtube.app.data.UiStyleManager.isYtLayout(uiPresetNow) && accentIconsOn
    if (NothingColors.accentIconsEnabled != effAccentIcons) {
        NothingColors.accentIconsEnabled = effAccentIcons
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !useDark
                controller.isAppearanceLightNavigationBars = !useDark
            }
        }
    }

    val scheme = if (detubeNow) {
        if (useDark) darkColorScheme(
            primary = animatedAccent,
            onPrimary = Color(0xFF0F0F0F),
            background = Color(0xFF0F0F0F),
            onBackground = DetubePalette.Light,
            surface = Color(0xFF161618),
            onSurface = DetubePalette.Light,
            surfaceVariant = Color(0xFF1F1F22),
            onSurfaceVariant = Color(0xFF8E8E93),
            outline = Color(0xFF2C2C30)
        ) else lightColorScheme(
            primary = animatedAccent,
            onPrimary = Color(0xFFFFFFFF),
            background = Color(0xFFFAFAFC),
            onBackground = DetubePalette.Ink,
            surface = Color(0xFFFFFFFF),
            onSurface = DetubePalette.Ink,
            surfaceVariant = Color(0xFFF1F1F3),
            onSurfaceVariant = Color(0xFF77777C),
            outline = Color(0xFFE2E2E6)
        )
    } else if (useDark) {
        darkColorScheme(
            primary = animatedAccent,
            onPrimary = Color(0xFFF3F4F7),
            background = Color(0xFF08090C),
            onBackground = Color(0xFFF3F4F7),
            surface = Color(0xFF13151B),
            onSurface = Color(0xFFF3F4F7),
            surfaceVariant = Color(0xFF1C1F27),
            onSurfaceVariant = Color(0xFFADAFB9),
            outline = Color(0xFF282C36)
        )
    } else {
        lightColorScheme(
            primary = animatedAccent,
            onPrimary = Color(0xFFFFFFFF),
            background = Color(0xFFF6F7F9),
            onBackground = Color(0xFF111318),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF111318),
            surfaceVariant = Color(0xFFEDEEF2),
            onSurfaceVariant = Color(0xFF4E5361),
            outline = Color(0xFFD9DCE3)
        )
    }

    val customFontFamily = remember(customFontPath) {
        if (customFontPath.isBlank()) null
        else try {
            val f = File(customFontPath)
            if (f.exists() && f.length() > 64L) {
                val tf = android.graphics.Typeface.createFromFile(f)
                FontFamily(androidx.compose.ui.text.font.Typeface(tf))
            } else null
        } catch (_: Throwable) {
            null
        }
    }

    val activeFamily = when {
        detubeNow -> DetubeFontFamily
        fontStyle == "custom" && customFontFamily != null -> customFontFamily
        fontStyle == "serif" -> FontFamily.Serif
        fontStyle == "mono" -> FontFamily.Monospace
        else -> FontFamily.SansSerif
    }
    val shouldOverrideMono = (fontStyle == "custom" && customFontFamily != null) || fontStyle == "serif"
    if (NothingColors.appFontFamily != activeFamily) {
        NothingColors.appFontFamily = activeFamily
    }
    if (NothingColors.overrideMonoFont != shouldOverrideMono) {
        NothingColors.overrideMonoFont = shouldOverrideMono
    }
    val activeTypography = remember(activeFamily, detubeNow) { if (detubeNow) buildDetubeTypography() else buildNothingTypography(activeFamily) }

    MaterialTheme(
        colorScheme = scheme,
        typography = activeTypography
    ) {
        CompositionLocalProvider(LocalTextStyle provides activeTypography.bodyLarge) {
            content()
        }
    }
}
