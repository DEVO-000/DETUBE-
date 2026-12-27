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
    val minSide = minOf(cfg.screenWidthDp, cfg.screenHeightDp)
    return cfg.smallestScreenWidthDp >= 600 || minSide >= 600
}

@Composable
fun rememberAdaptiveLayout(): AdaptiveLayoutSpec {
    val cfg = LocalConfiguration.current
    val w = cfg.screenWidthDp
    val h = cfg.screenHeightDp
    val minSide = minOf(w, h)
    val isTrueFoldOrTablet = cfg.smallestScreenWidthDp >= 600 || minSide >= 600
    return remember(w, h, isTrueFoldOrTablet) {
        val tier = when {
            isTrueFoldOrTablet && w >= 840 -> ScreenSizeTier.TABLET
            isTrueFoldOrTablet -> ScreenSizeTier.FOLD_UNFOLDED
            minSide >= 412 -> ScreenSizeTier.LARGE_PHONE
            minSide < 360 -> ScreenSizeTier.SMALL_PHONE
            else -> ScreenSizeTier.PHONE
        }
        val isSmall = tier == ScreenSizeTier.SMALL_PHONE
        val isLarge = tier == ScreenSizeTier.LARGE_PHONE
        val isWide = isTrueFoldOrTablet
        AdaptiveLayoutSpec(
            tier = tier,
            screenWidthDp = w,
            screenHeightDp = h,
            isSmallPhone = isSmall,
            isLargePhone = isLarge,
            isFoldOrTablet = isWide,
            useSideNavRail = isWide,
            feedColumns = when {
                isWide && w >= 840 -> 3
                isWide -> 2
                else -> 1
            },
            shortsGridColumns = when {
                isWide && w >= 840 -> 5
                isWide -> 4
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
