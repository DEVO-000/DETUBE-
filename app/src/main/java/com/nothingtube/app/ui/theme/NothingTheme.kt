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

object NothingColors {
    var isLightTheme by mutableStateOf(false)
    var accentColor by mutableStateOf(Color(0xFFD71921))
    var customTextColor by mutableStateOf<Color?>(null)
    var buttonColorMode by mutableStateOf("interface")
    var customButtonColor by mutableStateOf(Color(0xFFD71921))
    var accentIconsEnabled by mutableStateOf(false)
    var appFontFamily by mutableStateOf<FontFamily>(FontFamily.SansSerif)
    var overrideMonoFont by mutableStateOf(false)
    val MonoFont: FontFamily get() = if (overrideMonoFont) appFontFamily else FontFamily.Monospace

    val Black: Color get() = if (isLightTheme) Color(0xFFF3F3F0) else Color(0xFF111214)
    val Surface: Color get() = if (isLightTheme) Color(0xFFFFFFFF) else Color(0xFF1C1D20)
    val SurfaceElevated: Color get() = if (isLightTheme) Color(0xFFE9E9E6) else Color(0xFF2B2D31)
    val Border: Color get() = if (isLightTheme) Color(0xFFD8D8D4) else Color(0xFF32343A)
    val BorderSubtle: Color get() = if (isLightTheme) Color(0xFFE6E6E2) else Color(0xFF26282C)
    val White: Color get() = customTextColor ?: if (isLightTheme) Color(0xFF111318) else Color(0xFFF3F4F7)
    val TextPrimary: Color get() = customTextColor ?: if (isLightTheme) Color(0xFF111318) else Color(0xFFF3F4F7)
    val TextSecondary: Color get() = customTextColor?.copy(alpha = 0.76f) ?: if (isLightTheme) Color(0xFF4E5361) else Color(0xFFADAFB9)
    val TextMuted: Color get() = customTextColor?.copy(alpha = 0.58f) ?: if (isLightTheme) Color(0xFF5E6472) else Color(0xFF878B98)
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

    val resolvedCustomText = if (uiPresetNow != "youtube" && customTextEnabled) Color(customTextArgb) else null
    if (NothingColors.customTextColor != resolvedCustomText) {
        NothingColors.customTextColor = resolvedCustomText
    }

    val dynamicScheme = if (dynamicColorsOn && uiPresetNow != "youtube" && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else null

    val targetAccent = when {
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
    val effBtnMode = if (uiPresetNow == "youtube") "interface" else buttonColorMode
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
    val effAccentIcons = uiPresetNow != "youtube" && accentIconsOn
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

    val scheme = if (useDark) {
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
    val activeTypography = remember(activeFamily) { buildNothingTypography(activeFamily) }

    MaterialTheme(
        colorScheme = scheme,
        typography = activeTypography
    ) {
        CompositionLocalProvider(LocalTextStyle provides activeTypography.bodyLarge) {
            content()
        }
    }
}
