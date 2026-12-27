package com.nothingtube.app.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex

fun Modifier.tvFocusHighlight(
    interactionSource: MutableInteractionSource,
    shape: Shape = RoundedCornerShape(14.dp),
    scaleOnFocus: Float = 1.035f,
    borderWidth: Dp = 2.2.dp,
    accentColor: Color? = null
): Modifier = composed {
    val isFocused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isFocused) scaleOnFocus else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
        label = "tvFocusScale"
    )
    val ringColor by animateColorAsState(
        targetValue = if (isFocused) (accentColor ?: NothingColors.Red) else Color.Transparent,
        animationSpec = tween(140),
        label = "tvFocusRing"
    )
    this
        .zIndex(if (isFocused) 4f else 0f)
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .then(if (isFocused) Modifier.border(borderWidth, ringColor, shape) else Modifier)
}

fun Modifier.tvFocusOutline(
    shape: Shape = RoundedCornerShape(14.dp),
    scaleOnFocus: Float = 1.04f,
    borderWidth: Dp = 2.dp,
    accentColor: Color? = null
): Modifier = composed {
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) scaleOnFocus else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
        label = "tvOutlineScale"
    )
    val ringColor by animateColorAsState(
        targetValue = if (isFocused) (accentColor ?: NothingColors.Red) else Color.Transparent,
        animationSpec = tween(140),
        label = "tvOutlineRing"
    )
    this
        .zIndex(if (isFocused) 4f else 0f)
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .then(if (isFocused) Modifier.border(borderWidth, ringColor, shape) else Modifier)
        .onFocusChanged { isFocused = it.isFocused }
}

fun Modifier.tvClickable(
    shape: Shape = RoundedCornerShape(14.dp),
    scaleOnFocus: Float = 1.035f,
    borderWidth: Dp = 2.2.dp,
    accentColor: Color? = null,
    enabled: Boolean = true,
    onClick: () -> Unit
): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    this
        .tvFocusHighlight(
            interactionSource = interaction,
            shape = shape,
            scaleOnFocus = scaleOnFocus,
            borderWidth = borderWidth,
            accentColor = accentColor
        )
        .clip(shape)
        .clickable(
            interactionSource = interaction,
            indication = LocalIndication.current,
            enabled = enabled,
            onClick = onClick
        )
}
