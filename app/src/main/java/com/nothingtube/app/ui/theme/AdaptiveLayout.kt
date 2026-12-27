package com.nothingtube.app.ui.theme

import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nothingtube.app.BuildConfig
import com.nothingtube.app.data.AppSettings

enum class ScreenSizeTier {
    SMALL_PHONE,
    PHONE,
    LARGE_PHONE,
    FOLD_UNFOLDED,
    TABLET,
    TV
}

@Immutable
data class AdaptiveLayoutSpec(
    val tier: ScreenSizeTier,
    val screenWidthDp: Int,
    val screenHeightDp: Int,
    val isSmallPhone: Boolean,
    val isLargePhone: Boolean,
    val isFoldOrTablet: Boolean,
    val isTvMode: Boolean,
    val useSideNavRail: Boolean,
    val feedColumns: Int,
    val shortsGridColumns: Int,
    val horizPadDp: Dp,
    val cardSpacingDp: Dp,
    val headerIconDp: Dp,
    val settingsMaxWidthDp: Dp,
    val hudScaleMultiplier: Float
)

fun isAndroidTvDevice(context: Context): Boolean {
    return try {
        val uiMode = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
        if (uiMode?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION) return true
        val pm = context.packageManager
        @Suppress("DEPRECATION")
        pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
            pm.hasSystemFeature(PackageManager.FEATURE_TELEVISION)
    } catch (_: Throwable) {
        false
    }
}

fun isTvModeActive(context: Context): Boolean {
    if (BuildConfig.IS_TV_BUILD) return true
    return when (AppSettings.tvModeOverride.value) {
        "on" -> true
        "off" -> false
        else -> isAndroidTvDevice(context)
    }
}

fun isLargeScreenDevice(context: Context): Boolean {
    if (isTvModeActive(context)) return true
    val cfg = context.resources.configuration
    val minSide = minOf(cfg.screenWidthDp, cfg.screenHeightDp)
    return cfg.smallestScreenWidthDp >= 600 || minSide >= 600
}

@Composable
fun rememberAdaptiveLayout(): AdaptiveLayoutSpec {
    val context = LocalContext.current
    val cfg = LocalConfiguration.current
    val tvOverride by AppSettings.tvModeOverride.collectAsState()
    val w = cfg.screenWidthDp
    val h = cfg.screenHeightDp
    val minSide = minOf(w, h)
    val isTv = remember(tvOverride, context) {
        if (BuildConfig.IS_TV_BUILD) true
        else when (tvOverride) {
            "on" -> true
            "off" -> false
            else -> isAndroidTvDevice(context)
        }
    }
    val isTrueFoldOrTablet = cfg.smallestScreenWidthDp >= 600 || minSide >= 600
    return remember(w, h, isTv, isTrueFoldOrTablet) {
        val tier = when {
            isTv -> ScreenSizeTier.TV
            isTrueFoldOrTablet && w >= 840 -> ScreenSizeTier.TABLET
            isTrueFoldOrTablet -> ScreenSizeTier.FOLD_UNFOLDED
            minSide >= 412 -> ScreenSizeTier.LARGE_PHONE
            minSide < 360 -> ScreenSizeTier.SMALL_PHONE
            else -> ScreenSizeTier.PHONE
        }
        val isSmall = tier == ScreenSizeTier.SMALL_PHONE
        val isLarge = tier == ScreenSizeTier.LARGE_PHONE
        val isWide = isTv || isTrueFoldOrTablet
        AdaptiveLayoutSpec(
            tier = tier,
            screenWidthDp = w,
            screenHeightDp = h,
            isSmallPhone = isSmall,
            isLargePhone = isLarge,
            isFoldOrTablet = isWide,
            isTvMode = isTv,
            useSideNavRail = isWide,
            feedColumns = when {
                isWide && w >= 840 -> 3
                isWide && w >= 540 -> 2
                else -> 1
            },
            shortsGridColumns = when {
                isWide && w >= 840 -> 5
                isWide && w >= 540 -> 4
                else -> 3
            },
            horizPadDp = when (tier) {
                ScreenSizeTier.SMALL_PHONE -> 10.dp
                ScreenSizeTier.PHONE -> 14.dp
                ScreenSizeTier.LARGE_PHONE -> 10.dp
                ScreenSizeTier.FOLD_UNFOLDED -> 18.dp
                ScreenSizeTier.TABLET -> 24.dp
                ScreenSizeTier.TV -> if (w >= 840) 26.dp else 16.dp
            },
            cardSpacingDp = when (tier) {
                ScreenSizeTier.SMALL_PHONE -> 10.dp
                ScreenSizeTier.LARGE_PHONE -> 12.dp
                ScreenSizeTier.TV -> 16.dp
                else -> 14.dp
            },
            headerIconDp = when {
                isTv -> 40.dp
                isSmall -> 32.dp
                else -> 36.dp
            },
            settingsMaxWidthDp = when {
                isTv -> 820.dp
                isWide -> 720.dp
                else -> Dp.Unspecified
            },
            hudScaleMultiplier = if (isSmall) 0.86f else 1f
        )
    }
}
