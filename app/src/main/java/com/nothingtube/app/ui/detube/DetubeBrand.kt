package com.nothingtube.app.ui.detube

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nothingtube.app.R

/** Letter outlines of the "DETUBE+" wordmark (same artwork as the DETUBE+ splash), SVG viewBox 258 556 762 130. */
private val WORDMARK_LETTERS = listOf(
        "M268.2 564.8L264.2 570.5L262.5 577.5L262.5 663.8L264.2 671.5L267.2 676.0L273.2 679.8L278.5 681.0L323.8 680.8L334.2 679.0L344.2 675.8L351.0 672.5L360.8 665.5L368.0 658.0L374.5 648.5L379.5 635.5L380.8 626.5L380.8 614.8L377.5 600.5L372.5 589.8L365.2 580.2L356.2 572.5L347.0 567.0L335.5 562.8L326.5 561.0L320.8 560.5L279.2 560.5L273.5 561.8ZM296.2 586.8L301.5 585.5L317.5 585.5L328.0 588.0L333.8 590.8L339.5 595.0L343.8 599.5L346.5 603.8L348.8 608.8L350.8 616.0L351.0 623.0L349.5 631.2L348.0 635.2L345.0 640.5L337.0 648.8L333.8 651.0L326.8 654.0L317.0 656.0L300.8 656.0L296.0 654.8L293.8 652.8L292.5 649.2L292.5 591.8L293.5 589.2Z",
        "M404.2 563.2L400.5 567.5L398.2 574.0L398.2 667.8L400.2 674.0L404.5 678.5L407.2 680.0L411.2 681.0L470.5 681.0L476.0 679.0L479.5 675.8L481.8 670.5L481.2 664.0L479.8 661.0L477.8 659.0L474.2 657.0L470.0 656.0L430.2 656.0L427.5 653.5L427.2 641.0L427.5 635.8L429.0 633.8L431.0 632.8L467.8 632.8L473.5 630.8L477.2 626.8L478.5 623.0L478.8 619.2L477.2 614.5L473.0 610.2L466.2 608.0L430.2 608.0L427.5 605.5L427.2 590.0L427.8 588.5L430.2 586.5L470.2 586.5L474.0 585.5L477.8 583.2L479.8 581.2L481.8 577.8L482.2 571.8L480.5 566.5L478.0 563.5L474.5 561.5L467.5 560.5L412.0 560.5L408.5 561.2Z",
        "M495.0 562.0L491.2 564.8L488.2 570.0L488.2 578.0L489.2 580.5L491.8 583.5L495.0 585.5L498.8 586.5L519.5 586.5L522.5 589.2L522.5 667.8L523.2 671.5L525.5 675.8L527.8 678.0L531.0 680.0L534.0 681.0L540.0 681.0L543.0 680.0L546.0 678.2L548.2 675.8L550.2 672.2L551.2 668.0L551.2 589.2L553.2 587.0L554.5 586.5L574.8 586.5L580.8 584.2L583.5 581.8L585.5 577.8L585.8 572.2L585.2 569.2L583.0 565.2L581.2 563.5L577.8 561.5L573.8 560.5L500.8 560.5Z",
        "M599.0 563.2L596.2 566.2L594.0 573.2L593.8 634.5L594.5 640.8L596.5 648.8L599.0 655.2L603.0 662.2L610.0 670.0L618.8 676.2L627.2 679.8L636.0 682.0L640.5 682.5L656.5 682.2L668.2 679.2L679.0 673.5L687.8 665.8L691.8 660.2L696.8 650.0L699.8 636.5L699.8 574.2L698.8 569.8L696.5 565.5L694.0 563.0L691.2 561.5L686.5 560.2L680.8 560.8L676.8 562.5L673.5 565.5L671.0 570.5L670.2 575.0L670.5 633.8L669.2 639.8L666.0 646.5L660.2 652.0L653.2 655.0L649.2 655.8L644.5 655.8L637.2 654.0L631.2 650.5L627.0 645.8L624.2 639.5L623.5 634.5L623.5 573.8L622.5 569.5L618.8 563.8L613.2 560.8L607.0 560.2L602.8 561.2Z",
        "M724.5 563.0L720.2 567.5L718.5 570.8L717.5 574.5L717.5 667.2L718.8 671.8L720.8 675.2L724.2 678.5L730.8 681.0L778.8 681.0L790.5 678.5L800.5 673.5L805.8 668.8L809.8 663.2L812.8 656.2L814.2 648.5L813.5 639.0L812.5 635.5L809.2 629.0L804.5 623.5L796.2 618.5L796.8 617.5L800.0 615.5L805.5 609.2L808.5 602.8L809.5 598.0L809.8 591.0L809.2 587.5L807.5 581.5L804.2 575.5L798.2 569.0L792.2 565.0L787.0 562.8L780.2 561.2L771.5 560.5L731.8 560.5L728.2 561.2ZM745.2 634.5L747.5 631.8L749.5 631.0L771.8 631.0L778.5 632.5L782.5 635.0L785.0 638.2L786.0 642.0L786.0 647.0L785.2 649.8L783.8 652.2L781.0 655.0L776.0 657.2L773.2 657.8L749.0 657.5L746.0 655.2L745.0 652.2ZM745.2 588.5L747.2 585.8L749.5 584.5L770.5 584.5L774.8 585.2L778.8 587.0L781.8 590.2L783.2 596.0L782.8 600.0L780.0 604.8L775.0 607.8L772.5 608.2L748.8 608.0L746.0 606.0L745.0 604.0Z",
        "M834.5 563.0L830.8 566.8L829.0 570.5L828.2 574.0L828.2 667.2L829.0 671.2L830.5 674.5L835.0 678.8L841.2 681.0L899.8 681.0L906.0 678.8L910.0 674.5L911.5 669.8L911.5 667.0L910.5 663.5L907.2 659.0L904.5 657.2L900.2 656.0L859.2 656.0L857.0 654.2L856.5 653.0L856.5 636.5L857.2 634.8L860.2 632.8L896.2 632.8L900.0 631.8L903.5 629.8L906.8 625.2L907.5 619.2L906.5 615.0L903.0 610.8L900.0 609.0L896.2 608.0L859.0 607.8L857.0 606.0L856.5 604.5L856.5 590.2L857.0 588.8L860.0 586.5L899.2 586.5L903.2 585.5L906.8 583.5L910.5 578.8L911.5 575.2L911.5 572.0L909.8 567.0L906.8 563.5L904.5 562.0L899.5 560.5L841.2 560.5L838.0 561.2Z",
)

private val WORDMARK_PLUS = "M969.0 581.0L965.8 581.8L961.5 584.2L957.8 588.8L956.2 593.5L956.0 610.8L954.2 611.5L936.0 611.5L932.0 613.0L926.5 618.5L925.0 623.2L925.0 627.0L927.0 632.2L929.8 635.2L932.2 636.8L936.2 638.0L955.5 638.0L956.2 638.8L956.2 658.8L958.2 664.8L961.0 667.8L964.8 669.8L967.5 670.5L973.0 670.5L979.5 667.5L983.2 662.2L984.2 658.8L984.5 638.5L985.5 637.8L1004.0 638.0L1008.5 636.8L1012.2 634.2L1014.2 631.8L1015.5 629.0L1016.0 623.8L1015.5 620.5L1013.8 616.8L1009.2 612.8L1005.0 611.5L985.0 611.2L984.2 610.2L984.2 593.5L982.2 587.5L979.2 584.0L975.8 582.0Z"

private const val WORDMARK_VW = 762f
private const val WORDMARK_VH = 130f
private const val WORDMARK_OX = 258f
private const val WORDMARK_OY = 556f


/** The SVG artwork lives at x 258..1020, y 556..686 (viewBox "258 556 762 130"): move absolute nodes into the viewport. */
private fun shifted(nodes: List<androidx.compose.ui.graphics.vector.PathNode>): List<androidx.compose.ui.graphics.vector.PathNode> =
    nodes.map { n ->
        when (n) {
            is androidx.compose.ui.graphics.vector.PathNode.MoveTo -> n.copy(x = n.x - WORDMARK_OX, y = n.y - WORDMARK_OY)
            is androidx.compose.ui.graphics.vector.PathNode.LineTo -> n.copy(x = n.x - WORDMARK_OX, y = n.y - WORDMARK_OY)
            is androidx.compose.ui.graphics.vector.PathNode.CurveTo -> n.copy(x1 = n.x1 - WORDMARK_OX, y1 = n.y1 - WORDMARK_OY, x2 = n.x2 - WORDMARK_OX, y2 = n.y2 - WORDMARK_OY, x3 = n.x3 - WORDMARK_OX, y3 = n.y3 - WORDMARK_OY)
            is androidx.compose.ui.graphics.vector.PathNode.ReflectiveCurveTo -> n.copy(x1 = n.x1 - WORDMARK_OX, y1 = n.y1 - WORDMARK_OY, x2 = n.x2 - WORDMARK_OX, y2 = n.y2 - WORDMARK_OY)
            else -> n
        }
    }

/** "DETUBE+" wordmark as a scalable vector, tinted with [tint]. Height [height], width keeps the 762:130 ratio. */
@Composable
fun DetubeWordmark(
    height: Dp,
    tint: Color,
    modifier: Modifier = Modifier
) {
    val vector = remember(tint) {
        ImageVector.Builder(
            defaultWidth = WORDMARK_VW.dp,
            defaultHeight = WORDMARK_VH.dp,
            viewportWidth = WORDMARK_VW,
            viewportHeight = WORDMARK_VH,
            autoMirror = false
        ).apply {
            val brush = SolidColor(tint)
            WORDMARK_LETTERS.forEach { d -> addPath(pathData = shifted(addPathNodes(d)), fill = brush, pathFillType = PathFillType.EvenOdd) }
            addPath(pathData = shifted(addPathNodes(WORDMARK_PLUS)), fill = brush, pathFillType = PathFillType.EvenOdd)
        }.build()
    }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val width = with(density) { (height.toPx() * WORDMARK_VW / WORDMARK_VH).toDp() }
    Box(modifier = modifier.size(width = width, height = height), contentAlignment = Alignment.Center) {
        Icon(
            imageVector = vector,
            contentDescription = "DETUBE+",
            tint = tint,
            modifier = Modifier.size(width = width, height = height)
        )
    }
}

/** The DETUBE+ knot emblem (app logo). */
@Composable
fun DetubeKnot(
    size: Dp,
    tint: Color,
    modifier: Modifier = Modifier,
    @DrawableRes res: Int = R.drawable.ic_detube_knot
) {
    Icon(
        painter = painterResource(res),
        contentDescription = "DETUBE+",
        tint = tint,
        modifier = modifier.size(size)
    )
}
