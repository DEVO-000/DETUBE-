package com.nothingtube.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.nothingtube.app.data.AppSettings
import com.nothingtube.app.ui.theme.NothingColors
import com.nothingtube.app.ui.theme.tvClickable
import com.nothingtube.app.ui.theme.tvFocusOutline

private val CalmEaseOut = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

fun Modifier.nothingDotGrid(spacing: Dp = 20.dp, dotRadius: Dp = 0.85.dp): Modifier = drawWithCache {
    val step = spacing.toPx().coerceAtLeast(4f)
    val strokeW = (dotRadius.toPx() * 2f).coerceAtLeast(1f)
    val cols = (size.width / step).toInt() + 1
    val rows = (size.height / step).toInt() + 1
    val pts = ArrayList<Offset>((cols * rows).coerceAtLeast(0))
    var y = step / 2f
    while (y < size.height) {
        var x = step / 2f
        while (x < size.width) {
            pts.add(Offset(x, y))
            x += step
        }
        y += step
    }
    onDrawBehind {
        if (pts.isNotEmpty()) {
            drawPoints(
                points = pts,
                pointMode = PointMode.Points,
                color = NothingColors.DotGrid,
                strokeWidth = strokeW,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
fun DotMatrixPlayEmblem(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val u = size.minDimension / 10f
        val r = u * 0.42f
        val cols = listOf(
            Pair(2.2f, listOf(1.5f, 2.7f, 3.9f, 5.0f, 6.1f, 7.3f, 8.5f)),
            Pair(4.1f, listOf(2.7f, 3.9f, 5.0f, 6.1f, 7.3f)),
            Pair(6.0f, listOf(3.9f, 5.0f, 6.1f))
        )
        for ((cx, ys) in cols) {
            for (cy in ys) {
                drawCircle(color = NothingColors.White, radius = r, center = Offset(cx * u, cy * u))
            }
        }
        drawCircle(color = NothingColors.Red, radius = r * 1.15f, center = Offset(7.9f * u, 5.0f * u))
    }
}

@Composable
fun IosSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    checkedTrackColor: Color = Color(0xFF34C759)
) {
    val isLight = NothingColors.isLightTheme
    val accentBtns by AppSettings.accentButtonsEnabled.collectAsState()
    val liveAccent = rememberLiquidGlassAccentColor()
    val onTrack = when {
        accentBtns -> liveAccent
        isLight -> Color(0xFF141518)
        else -> Color(0xFFFFFFFF)
    }
    val onThumb = when {
        accentBtns -> if (liveAccent.luminance() > 0.62f) Color(0xFF121316) else Color.White
        isLight -> Color.White
        else -> Color(0xFF141518)
    }
    val offTrack = if (isLight) Color(0xFFE6E6E2) else Color(0xFF28292E)
    val trackColor by animateColorAsState(
        targetValue = if (checked) onTrack else offTrack,
        animationSpec = tween(190, easing = CalmEaseOut),
        label = "m3SwTrack"
    )
    val thumbSize by animateDpAsState(
        targetValue = if (checked) 24.dp else 16.dp,
        animationSpec = spring(dampingRatio = 0.70f, stiffness = 520f),
        label = "m3SwSize"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 25.dp else 7.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 520f),
        label = "m3SwOffset"
    )
    val thumbCol by animateColorAsState(
        targetValue = when {
            checked -> onThumb
            isLight -> Color(0xFF6E7078)
            else -> Color(0xFF93969F)
        },
        animationSpec = tween(180),
        label = "m3SwThumbCol"
    )
    val borderCol = if (checked) Color.Transparent else if (isLight) Color(0xFFB5B6BA) else Color(0xFF63656E)
    Box(
        modifier = modifier
            .size(width = 52.dp, height = 30.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .clip(CircleShape)
            .background(trackColor)
            .border(if (checked) 0.dp else 1.5.dp, borderCol, CircleShape)
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onCheckedChange(!checked) }
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset(x = thumbOffset)
                .size(thumbSize)
                .clip(CircleShape)
                .background(thumbCol)
        )
    }
}

@Composable
fun MinimalCrownIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val crown = Path().apply {
            moveTo(w * 0.16f, h * 0.80f)
            lineTo(w * 0.08f, h * 0.30f)
            lineTo(w * 0.33f, h * 0.54f)
            lineTo(w * 0.50f, h * 0.16f)
            lineTo(w * 0.67f, h * 0.54f)
            lineTo(w * 0.92f, h * 0.30f)
            lineTo(w * 0.84f, h * 0.80f)
            close()
        }
        drawPath(path = crown, color = tint)
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.16f, h * 0.85f),
            size = androidx.compose.ui.geometry.Size(w * 0.68f, h * 0.10f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(h * 0.05f, h * 0.05f)
        )
    }
}

@Composable
fun PremiumCommentBadge(
    badgeSpec: String,
    modifier: Modifier = Modifier
) {
    val isLight = NothingColors.isLightTheme
    val aclSnapshot by com.nothingtube.app.data.DevModeManager.userAcl.collectAsState()
    val visual = remember(badgeSpec, aclSnapshot) {
        com.nothingtube.app.data.DevModeManager.resolveBadgeVisual(badgeSpec)
    }
    val rawTrim = badgeSpec.trim()
    val rawLow = rawTrim.lowercase(java.util.Locale.US)
    val explicitHex = remember(rawTrim) {
        Regex("#[0-9a-fA-F]{6}").find(rawTrim)?.value
    }
    val isMinimalNt = rawLow == "nt"
    val isDev = rawLow == "dev" || rawLow.startsWith("dev|") || visual.label.equals("DEV", true)
    val isBeta = rawLow == "beta" || rawLow.startsWith("beta|") || visual.label.equals("BETA", true)
    val isVip = rawLow == "vip" || rawLow.startsWith("vip|") || rawLow.contains("vip") || visual.label.equals("VIP", true)

    val baseTint = remember(explicitHex, visual.startHex, isDev, isBeta, isVip, isMinimalNt) {
        val parsedExplicit = explicitHex?.let {
            try { Color(android.graphics.Color.parseColor(it)) } catch (_: Throwable) { null }
        }
        val parsedVisual = visual.startHex.trim().takeIf { Regex("^#[0-9a-fA-F]{6}$").matches(it) }?.let { hex ->
            if (isVip && (hex.equals("#FF1744", true) || hex.equals("#D71921", true))) null
            else try { Color(android.graphics.Color.parseColor(hex)) } catch (_: Throwable) { null }
        }
        when {
            parsedExplicit != null -> parsedExplicit
            isMinimalNt -> Color(0xFF9CA3AF)
            isDev -> Color(0xFFFF4D4F)
            isBeta -> Color(0xFF60A5FA)
            isVip -> parsedVisual ?: Color(0xFFF5C451)
            parsedVisual != null -> parsedVisual
            else -> Color(0xFF9CA3AF)
        }
    }

    val bgCol = when {
        isMinimalNt -> if (isLight) Color(0xFFEBEBE7) else Color(0xFF26282D)
        isLight -> baseTint.copy(alpha = 0.14f)
        else -> baseTint.copy(alpha = 0.16f)
    }
    val borderCol = when {
        isMinimalNt -> if (isLight) Color(0xFFD6D6D2) else Color(0xFF35373E)
        else -> baseTint.copy(alpha = if (isLight) 0.44f else 0.50f)
    }
    val tintLuma = 0.2126f * baseTint.red + 0.7152f * baseTint.green + 0.0722f * baseTint.blue
    val fgCol = when {
        isMinimalNt -> if (isLight) Color(0xFF4B4D54) else Color(0xFFD1D5DB)
        isLight && tintLuma > 0.60f -> Color(
            red = (baseTint.red * 0.56f).coerceIn(0f, 1f),
            green = (baseTint.green * 0.56f).coerceIn(0f, 1f),
            blue = (baseTint.blue * 0.56f).coerceIn(0f, 1f),
            alpha = 1f
        )
        isLight -> Color(
            red = (baseTint.red * 0.72f).coerceIn(0f, 1f),
            green = (baseTint.green * 0.72f).coerceIn(0f, 1f),
            blue = (baseTint.blue * 0.72f).coerceIn(0f, 1f),
            alpha = 1f
        )
        tintLuma < 0.26f -> Color(
            red = (baseTint.red * 0.55f + 0.45f).coerceIn(0f, 1f),
            green = (baseTint.green * 0.55f + 0.45f).coerceIn(0f, 1f),
            blue = (baseTint.blue * 0.55f + 0.45f).coerceIn(0f, 1f),
            alpha = 1f
        )
        else -> Color(
            red = (baseTint.red * 0.85f + 0.15f).coerceIn(0f, 1f),
            green = (baseTint.green * 0.85f + 0.15f).coerceIn(0f, 1f),
            blue = (baseTint.blue * 0.85f + 0.15f).coerceIn(0f, 1f),
            alpha = 1f
        )
    }
    val displayLabel = when {
        isVip -> "VIP"
        isDev -> "DEV"
        isBeta -> "BETA"
        else -> visual.label.uppercase(java.util.Locale.US)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.5.dp),
        modifier = modifier
            .clip(CircleShape)
            .background(bgCol)
            .border(0.8.dp, borderCol, CircleShape)
            .padding(horizontal = 7.dp, vertical = 2.5.dp)
    ) {
        when {
            isVip -> MinimalCrownIcon(tint = fgCol, modifier = Modifier.size(width = 11.dp, height = 9.5.dp))
            isDev -> Icon(imageVector = Icons.Rounded.Bolt, contentDescription = null, tint = fgCol, modifier = Modifier.size(10.dp))
            isBeta -> Icon(imageVector = Icons.Rounded.AutoAwesome, contentDescription = null, tint = fgCol, modifier = Modifier.size(9.5.dp))
            else -> {
                val otherIcon = when (visual.iconKey) {
                    "crown" -> Icons.Rounded.WorkspacePremium
                    "bolt" -> Icons.Rounded.Bolt
                    "check" -> Icons.Rounded.CheckCircle
                    "star" -> Icons.Rounded.Star
                    "fire" -> Icons.Rounded.LocalFireDepartment
                    "shield" -> Icons.Rounded.Shield
                    "spark" -> Icons.Rounded.AutoAwesome
                    else -> null
                }
                if (otherIcon != null) {
                    Icon(imageVector = otherIcon, contentDescription = null, tint = fgCol, modifier = Modifier.size(10.dp))
                }
            }
        }
        Text(
            text = displayLabel,
            color = fgCol,
            fontWeight = FontWeight.Bold,
            fontSize = 9.sp,
            letterSpacing = 0.55.sp,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
fun PremiumAuroraBackdrop(
    artTheme: String,
    accent: Color,
    isLight: Boolean,
    liteMode: Boolean = false,
    modifier: Modifier = Modifier
) {
    val phase = if (liteMode) {
        0.4f
    } else {
        val transition = rememberInfiniteTransition(label = "aurora4k")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 6.2831855f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 22_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "auroraPhase"
        ).value
    }
    val palette = remember(artTheme, accent, isLight) {
        when (artTheme) {
            "aurora" -> if (isLight) {
                listOf(Color(0xFFF3F8FA), Color(0xFF10B981), Color(0xFF06B6D4), Color(0xFF7C3AED))
            } else {
                listOf(Color(0xFF04080E), Color(0xFF10B981), Color(0xFF06B6D4), Color(0xFF7C3AED))
            }
            "nocturnal" -> if (isLight) {
                listOf(Color(0xFFF8F4FA), Color(0xFFEC4899), Color(0xFF6366F1), Color(0xFF22D3EE))
            } else {
                listOf(Color(0xFF080510), Color(0xFFEC4899), Color(0xFF6366F1), Color(0xFF22D3EE))
            }
            "alpine" -> if (isLight) {
                listOf(Color(0xFFF2F6FC), Color(0xFF2563EB), Color(0xFF38BDF8), Color(0xFF818CF8))
            } else {
                listOf(Color(0xFF040812), Color(0xFF2563EB), Color(0xFF38BDF8), Color(0xFF6366F1))
            }
            "crimson" -> if (isLight) {
                listOf(Color(0xFFFAF3F4), Color(0xFFE11D48), Color(0xFFF59E0B), Color(0xFF9333EA))
            } else {
                listOf(Color(0xFF0C0408), Color(0xFFE11D48), Color(0xFFF97316), Color(0xFF9333EA))
            }
            "custom_4k" -> if (isLight) {
                listOf(Color(0xFFF4F3FA), Color(0xFF4F46E5), Color(0xFF9333EA), Color(0xFF0EA5E9))
            } else {
                listOf(Color(0xFF04040C), Color(0xFF4F46E5), Color(0xFFA855F7), Color(0xFF0EA5E9))
            }
            else -> if (isLight) {
                listOf(Color(0xFFF4F5FA), accent, Color(0xFF3B82F6), Color(0xFF8B5CF6))
            } else {
                listOf(Color(0xFF05060A), accent, Color(0xFF2563EB), Color(0xFF7C3AED))
            }
        }
    }
    val starSeeds = remember {
        List(36) { i ->
            val fx = ((i * 73 + 19) % 100) / 100f
            val fy = ((i * 41 + 11) % 62) / 100f
            val r = 0.8f + (i % 3) * 0.55f
            Triple(fx, fy, r)
        }
    }
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas
        drawRect(color = palette[0])
        val alphaScale = if (isLight) 0.16f else 0.30f
        val sx = kotlin.math.sin(phase.toDouble()).toFloat()
        val cx = kotlin.math.cos(phase.toDouble()).toFloat()
        val sx2 = kotlin.math.sin((phase * 1.4f + 1.1f).toDouble()).toFloat()
        val cx2 = kotlin.math.cos((phase * 0.8f + 2.2f).toDouble()).toFloat()

        val c1 = Offset(w * (0.20f + 0.12f * sx), h * (0.12f + 0.06f * cx))
        val r1 = w * 0.92f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(palette[1].copy(alpha = alphaScale * 1.15f), palette[1].copy(alpha = alphaScale * 0.25f), Color.Transparent),
                center = c1,
                radius = r1
            ),
            radius = r1,
            center = c1
        )

        val c2 = Offset(w * (0.84f + 0.10f * cx2), h * (0.26f + 0.09f * sx2))
        val r2 = w * 0.85f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(palette[2].copy(alpha = alphaScale), palette[2].copy(alpha = alphaScale * 0.18f), Color.Transparent),
                center = c2,
                radius = r2
            ),
            radius = r2,
            center = c2
        )

        val c3 = Offset(w * (0.48f - 0.14f * sx2), h * (0.78f + 0.08f * cx))
        val r3 = w * 0.95f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(palette[3].copy(alpha = alphaScale * 0.78f), Color.Transparent),
                center = c3,
                radius = r3
            ),
            radius = r3,
            center = c3
        )

        if (!isLight && (artTheme == "custom_4k" || artTheme == "aurora" || artTheme == "nocturnal")) {
            starSeeds.forEachIndexed { idx, (fx, fy, rad) ->
                val twinkle = 0.22f + 0.42f * (0.5f + 0.5f * kotlin.math.sin((phase * 2f + idx * 0.9f).toDouble()).toFloat())
                drawCircle(
                    color = Color.White.copy(alpha = twinkle),
                    radius = rad.dp.toPx(),
                    center = Offset(fx * w, fy * h)
                )
            }
        }
    }
}

@Composable
fun NothingPillTag(
    text: String,
    accent: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val isLight = NothingColors.isLightTheme
    val accentBtns by AppSettings.accentButtonsEnabled.collectAsState()
    val liveAccent = rememberLiquidGlassAccentColor()
    val targetBg = when {
        accent && accentBtns -> liveAccent
        accent && isLight -> Color(0xFF141518)
        accent -> Color(0xFFFFFFFF)
        isLight -> Color(0xFFE9E9E6)
        else -> Color(0xFF1E1F23)
    }
    val targetFg = when {
        accent && accentBtns -> if (liveAccent.luminance() > 0.62f) Color(0xFF121316) else Color.White
        accent && isLight -> Color(0xFFFFFFFF)
        accent -> Color(0xFF121316)
        isLight -> Color(0xFF1C1D20)
        else -> Color(0xFFD0D2D8)
    }
    val bg by animateColorAsState(targetValue = targetBg, animationSpec = tween(160, easing = CalmEaseOut), label = "pillBg")
    val fg by animateColorAsState(targetValue = targetFg, animationSpec = tween(150, easing = CalmEaseOut), label = "pillFg")
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .then(
                if (onClick != null) {
                    Modifier
                        .tvFocusOutline(shape = CircleShape, scaleOnFocus = 1.05f, borderWidth = 2.dp, accentColor = if (accent) Color.White else NothingColors.Red)
                        .clip(CircleShape)
                        .background(bg)
                        .bounceClickable(scaleDown = 0.95f, haptic = false, onClick = onClick)
                } else {
                    Modifier
                        .clip(CircleShape)
                        .background(bg)
                }
            )
            .padding(horizontal = 15.dp, vertical = 8.dp)
    ) {
        Text(
            text = text,
            color = fg,
            fontWeight = if (accent) FontWeight.Bold else FontWeight.Medium,
            fontSize = 13.sp,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(fontFeatureSettings = "tnum")
        )
    }
}

@Composable
fun NothingVideoCard(
    title: String,
    channel: String,
    meta: String,
    duration: String,
    thumbnailUrl: String? = null,
    avatarUrl: String? = null,
    isLive: Boolean = false,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val isLight = NothingColors.isLightTheme
    val turboScroll by com.nothingtube.app.data.DevModeManager.turboScrollEnabled.collectAsState()
    val thumbReq = remember(thumbnailUrl, turboScroll) {
        if (thumbnailUrl.isNullOrBlank()) null
        else ImageRequest.Builder(context)
            .data(thumbnailUrl)
            .size(640, 360)
            .precision(coil.size.Precision.INEXACT)
            .crossfade(if (turboScroll) 0 else 50)
            .allowHardware(true)
            .build()
    }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (isLight) NothingColors.Surface else Color(0xF013161F),
        border = if (isLight) BorderStroke(0.7.dp, NothingColors.BorderSubtle) else BorderStroke(0.65.dp, Color(0x14FFFFFF)),
        modifier = Modifier
            .fillMaxWidth()
            .tvClickable(shape = RoundedCornerShape(20.dp), scaleOnFocus = 1.035f, onClick = onClick)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(NothingColors.SurfaceElevated)
            ) {
                if (thumbReq == null) {
                    DotMatrixPlayEmblem(
                        modifier = Modifier
                            .size(40.dp)
                            .align(Alignment.Center)
                    )
                } else {
                    AsyncImage(
                        model = thumbReq,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(42.dp)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x8A000000))))
                )
                if (duration.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isLive) NothingColors.Red else Color(0xD80A0B0F))
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        if (isLive) {
                            Box(modifier = Modifier.size(5.5.dp).clip(CircleShape).background(Color.White))
                        }
                        Text(
                            text = duration,
                            color = Color(0xFFF6F7F9),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.5.sp,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.Top,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(NothingColors.SurfaceElevated)
                ) {
                    Text(
                        text = channel.take(1).uppercase(),
                        color = NothingColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                    if (!avatarUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(avatarUrl)
                                .crossfade(false)
                                .build(),
                            contentDescription = channel,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        color = NothingColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        letterSpacing = (-0.2).sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (meta.isNotBlank()) "$channel · $meta" else channel,
                        color = NothingColors.TextSecondary,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
            }
        }
    }
}

@Composable
fun NothingSkeletonCard() {
    val liteMode by AppSettings.liteModeEnabled.collectAsState()
    val isLight = NothingColors.isLightTheme
    val baseCol = if (isLight) Color(0xFFE6E8EF) else Color(0xFF1B1F29)
    val hiCol = if (isLight) Color(0xFFF4F6FA) else Color(0xFF282E3D)
    val shimmerBrush = if (liteMode) {
        Brush.linearGradient(listOf(baseCol, baseCol))
    } else {
        val transition = rememberInfiniteTransition(label = "nothing_shimmer")
        val offset by transition.animateFloat(
            initialValue = -320f,
            targetValue = 980f,
            animationSpec = infiniteRepeatable(
                animation = tween(1250, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "shimmer_x"
        )
        Brush.linearGradient(
            colors = listOf(baseCol, hiCol, baseCol),
            start = Offset(offset, 0f),
            end = Offset(offset + 340f, 180f)
        )
    }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (isLight) NothingColors.Surface else Color(0xF013161F),
        border = if (isLight) BorderStroke(0.7.dp, NothingColors.BorderSubtle) else BorderStroke(0.65.dp, Color(0x14FFFFFF)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 6.dp, end = 6.dp, top = 6.dp)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(shimmerBrush)
            )
            Row(
                verticalAlignment = Alignment.Top,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(shimmerBrush)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.86f)
                            .height(14.dp)
                            .clip(CircleShape)
                            .background(shimmerBrush)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.52f)
                            .height(11.dp)
                            .clip(CircleShape)
                            .background(shimmerBrush)
                    )
                }
            }
        }
    }
}

data class NothingNavTab(
    val id: String,
    val label: String,
    val icon: ImageVector
)

@Composable
fun NothingBottomBar(
    tabs: List<NothingNavTab>,
    selectedId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val isLight = NothingColors.isLightTheme
    Surface(
        shape = CircleShape,
        color = NothingColors.Surface.copy(alpha = 0.96f),
        border = if (isLight) BorderStroke(0.75.dp, NothingColors.BorderSubtle) else null,
        modifier = modifier
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            tabs.forEach { tab ->
                val selected = tab.id == selectedId
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (selected) NothingColors.SurfaceElevated else Color.Transparent)
                        .clickable { onSelect(tab.id) }
                        .padding(horizontal = 14.dp, vertical = 9.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            tint = if (selected) NothingColors.Red else NothingColors.TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        if (selected) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = tab.label,
                                color = NothingColors.TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

data class GlassToastEvent(
    val id: Long,
    val message: String,
    val isError: Boolean = false
)

object GlassToastManager {
    private val _current = kotlinx.coroutines.flow.MutableStateFlow<GlassToastEvent?>(null)
    val current: kotlinx.coroutines.flow.StateFlow<GlassToastEvent?> = _current

    fun show(message: String, isError: Boolean = false) {
        val clean = message.trim()
        if (clean.isBlank()) return
        _current.value = GlassToastEvent(System.currentTimeMillis(), clean, isError)
    }

    fun dismiss(id: Long) {
        if (_current.value?.id == id) _current.value = null
    }
}

@Composable
fun GlassToastOverlay(modifier: Modifier = Modifier) {
    val event by GlassToastManager.current.collectAsState()
    val isLight = NothingColors.isLightTheme
    LaunchedEffect(event?.id) {
        val cur = event ?: return@LaunchedEffect
        kotlinx.coroutines.delay(2_200L)
        GlassToastManager.dismiss(cur.id)
    }
    androidx.compose.animation.AnimatedVisibility(
        visible = event != null,
        enter = androidx.compose.animation.slideInVertically(spring(dampingRatio = 0.82f, stiffness = 420f)) { it / 2 + 24 } +
            androidx.compose.animation.fadeIn(tween(160)),
        exit = androidx.compose.animation.slideOutVertically(tween(160)) { it / 2 + 24 } +
            androidx.compose.animation.fadeOut(tween(130)),
        modifier = modifier
    ) {
        val ev = event ?: return@AnimatedVisibility
        val dotCol = if (ev.isError) Color(0xFFFF453A) else Color(0xFF22C55E)
        val bg = if (isLight) Color(0xFF191A1D) else Color(0xFFF2F2EE)
        val fg = if (isLight) Color(0xFFFFFFFF) else Color(0xFF121316)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .shadow(elevation = 10.dp, shape = CircleShape, clip = false)
                .clip(CircleShape)
                .background(bg)
                .clickable { GlassToastManager.dismiss(ev.id) }
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotCol)
            )
            Text(
                text = ev.message,
                color = fg,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
