package com.nothingtube.app.ui.theme

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class ScreenSizeTier {
    SMALL_PHONE,
    PHONE,
    LARGE_PHONE,
    FOLD_UNFOLDED,
    TABLET
}

@Immutable
data class AdaptiveLayoutSpec(
    val tier: ScreenSizeTier,
    val screenWidthDp: Int,
    val screenHeightDp: Int,
    val isSmallPhone: Boolean,
    val isLargePhone: Boolean,
    val isFoldOrTablet: Boolean,
    val useSideNavRail: Boolean,
    val feedColumns: Int,
    val shortsGridColumns: Int,
    val horizPadDp: Dp,
    val cardSpacingDp: Dp,
    val headerIconDp: Dp,
    val settingsMaxWidthDp: Dp,
    val hudScaleMultiplier: Float
)

fun isLargeScreenDevice(context: Context): Boolean {
    val cfg = context.resources.configuration
    return cfg.smallestScreenWidthDp >= 600 || cfg.screenWidthDp >= 600
}

@Composable
fun rememberAdaptiveLayout(): AdaptiveLayoutSpec {
    val cfg = LocalConfiguration.current
    val w = cfg.screenWidthDp
    val h = cfg.screenHeightDp
    return remember(w, h) {
        val tier = when {
            w >= 840 -> ScreenSizeTier.TABLET
            w >= 600 -> ScreenSizeTier.FOLD_UNFOLDED
            w >= 412 -> ScreenSizeTier.LARGE_PHONE
            w < 360 -> ScreenSizeTier.SMALL_PHONE
            else -> ScreenSizeTier.PHONE
        }
        val isSmall = tier == ScreenSizeTier.SMALL_PHONE
        val isLarge = tier == ScreenSizeTier.LARGE_PHONE
        val isWide = tier == ScreenSizeTier.FOLD_UNFOLDED || tier == ScreenSizeTier.TABLET
        AdaptiveLayoutSpec(
            tier = tier,
            screenWidthDp = w,
            screenHeightDp = h,
            isSmallPhone = isSmall,
            isLargePhone = isLarge,
            isFoldOrTablet = isWide,
            useSideNavRail = isWide,
            feedColumns = when {
                w >= 840 -> 3
                w >= 600 -> 2
                else -> 1
            },
            shortsGridColumns = when {
                w >= 840 -> 5
                w >= 600 -> 4
                else -> 3
            },
            horizPadDp = when (tier) {
                ScreenSizeTier.SMALL_PHONE -> 10.dp
                ScreenSizeTier.PHONE -> 14.dp
                ScreenSizeTier.LARGE_PHONE -> 10.dp
                ScreenSizeTier.FOLD_UNFOLDED -> 18.dp
                ScreenSizeTier.TABLET -> 24.dp
            },
            cardSpacingDp = when (tier) {
                ScreenSizeTier.SMALL_PHONE -> 10.dp
                ScreenSizeTier.LARGE_PHONE -> 12.dp
                else -> 14.dp
            },
            headerIconDp = if (isSmall) 32.dp else 36.dp,
            settingsMaxWidthDp = if (isWide) 720.dp else Dp.Unspecified,
            hudScaleMultiplier = if (isSmall) 0.86f else 1f
        )
    }
}
