package com.nothingtube.app.ui.detube

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nothingtube.app.data.NothingHaptics
import com.nothingtube.app.ui.theme.DetubePalette
import com.nothingtube.app.ui.theme.NothingColors
import kotlin.math.exp
import kotlin.math.sin

/**
 * Shared state of the pull-to-refresh "light": the feed's pull gesture writes the drag progress here,
 * the dock draws the light (white in the dark theme, blue in the light theme) that drops into the dock
 * and spreads along it, as in the DETUBE+ design.
 */
object DetubeRefreshFx {
    /** Drag progress 0..1 (1 = release will refresh). */
    var pull by mutableFloatStateOf(0f)
    /** A refresh triggered by the pull is running (light burst animation). */
    var refreshing by mutableStateOf(false)
    /** uptime (ms) when the burst started; 0 when idle. */
    var startedAtMs by mutableLongStateOf(0L)

    /** Duration of the burst part of the animation, ms. */
    const val BURST_MS = 1600L

    fun begin() {
        refreshing = true
        startedAtMs = android.os.SystemClock.uptimeMillis()
    }

    fun end() {
        refreshing = false
        startedAtMs = 0L
    }
}

/** Colors of the DETUBE+ dock for the current theme. */
class DetubeDockColors(
    val background: Color,
    val border: Color,
    val iconTint: Color,
    val light: Color,
    val badgeBg: Color,
    val badgeFg: Color
)

@Composable
fun rememberDetubeDockColors(searching: Boolean): DetubeDockColors {
    val light = NothingColors.isLightTheme
    val bg = when {
        searching && light -> DetubePalette.DockLightSearching
        searching -> DetubePalette.DockDarkSearching
        light -> DetubePalette.DockLight
        else -> DetubePalette.DockDark
    }
    // Animate between the translucent and the opaque (search) states.
    val animated by animateColorAsState(bg, tween(180), label = "detubeDockBg")
    return remember(animated, light) {
        DetubeDockColors(
            background = animated,
            border = if (light) DetubePalette.BorderLight else DetubePalette.BorderDark,
            iconTint = if (light) DetubePalette.Ink else DetubePalette.Light,
            light = if (light) Color(0xFF1F6FEB) else Color.White,
            badgeBg = NothingColors.Red,
            badgeFg = Color.White
        )
    }
}

/** Normalised time of the current burst (0..1.4), or -1 when no burst is running. */
@Composable
private fun rememberBurstProgress(): Float {
    var nowMs by remember { mutableFloatStateOf(0f) }
    val active = DetubeRefreshFx.refreshing
    val pulling = DetubeRefreshFx.pull > 0.001f
    LaunchedEffect(active, pulling) {
        if (active || pulling) {
            while (true) {
                withFrameNanos { nowMs = it / 1_000_000f }
                if (!DetubeRefreshFx.refreshing && DetubeRefreshFx.pull <= 0.001f) break
            }
        }
    }
    return if (!active) -1f else ((nowMs - DetubeRefreshFx.startedAtMs) / DetubeRefreshFx.BURST_MS).coerceAtLeast(0f)
}

/**
 * The DETUBE+ top dock: a floating pill under the status bar with the brand on the left and the
 * Search / Catalog / Downloads / Notifications buttons on the right. In search mode the pill becomes
 * opaque and is filled by the search field ([searchContent]).
 */
@Composable
fun DetubeDock(
    modifier: Modifier = Modifier,
    hidden: Boolean = false,
    searching: Boolean = false,
    unreadNotifications: Int = 0,
    savedFilesCount: Int = 0,
    onSearch: () -> Unit,
    onCatalog: () -> Unit,
    onDownloads: () -> Unit,
    onNotifications: () -> Unit,
    onBrand: () -> Unit = {},
    onCloseSearch: () -> Unit = {},
    searchContent: (@Composable () -> Unit)? = null
) {
    val colors = rememberDetubeDockColors(searching)
    val hiddenProgress by animateFloatAsState(
        targetValue = if (hidden) 1f else 0f,
        animationSpec = tween(if (hidden) 220 else 300),
        label = "detubeDockHide"
    )
    val burst = rememberBurstProgress()
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .graphicsLayer {
                    // The dock follows the pull a little and springs back; it slides away when hidden.
                    val p = DetubeRefreshFx.pull.coerceIn(0f, 1f)
                    translationY = -size.height * 1.4f * hiddenProgress + p * 3f * density
                    scaleX = 1f - p * 0.012f
                    scaleY = 1f + p * 0.05f
                    alpha = 1f - hiddenProgress
                }
                .shadow(elevation = 14.dp, shape = CircleShape, clip = false, ambientColor = Color.Black, spotColor = Color.Black)
                .clip(CircleShape)
                .background(colors.background)
                .border(1.dp, colors.border, CircleShape)
        ) {
            // The pull-to-refresh light, drawn under the icons inside the pill.
            DetubeDockLight(colors.light, burst)
            if (searching && searchContent != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(start = 6.dp, end = 10.dp)
                ) {
                    DockIconButton(onClick = onCloseSearch, burst = burst, index = 0) {
                        Icon(Icons.Rounded.ArrowBack, contentDescription = "Закрыть поиск", tint = colors.iconTint, modifier = Modifier.size(22.dp))
                    }
                    Box(modifier = Modifier.weight(1f)) { searchContent() }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onBrand() }
                            .padding(vertical = 6.dp, horizontal = 2.dp)
                    ) {
                        DetubeKnot(size = 24.dp, tint = colors.iconTint)
                        Spacer(modifier = Modifier.width(9.dp))
                        DetubeWordmark(height = 12.5.dp, tint = colors.iconTint)
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    DockIconButton(onClick = onSearch, burst = burst, index = 0) {
                        Icon(Icons.Rounded.Search, contentDescription = "Поиск", tint = colors.iconTint, modifier = Modifier.size(23.dp))
                    }
                    DockIconButton(onClick = onCatalog, burst = burst, index = 1) {
                        Icon(Icons.Rounded.GridView, contentDescription = "Каталог", tint = colors.iconTint, modifier = Modifier.size(22.dp))
                    }
                    DockIconButton(onClick = onDownloads, burst = burst, index = 2) {
                        Icon(Icons.Rounded.Download, contentDescription = "Скачанные видео", tint = colors.iconTint, modifier = Modifier.size(23.dp))
                        if (savedFilesCount > 0) {
                            DockBadge(text = if (savedFilesCount > 9) "9+" else savedFilesCount.toString(), bg = colors.badgeBg, fg = colors.badgeFg)
                        }
                    }
                    DockIconButton(onClick = onNotifications, burst = burst, index = 3) {
                        Icon(Icons.Rounded.NotificationsNone, contentDescription = "Уведомления", tint = colors.iconTint, modifier = Modifier.size(24.dp))
                        if (unreadNotifications > 0) {
                            DockBadge(
                                text = if (unreadNotifications > 9) "9+" else unreadNotifications.toString(),
                                bg = colors.badgeBg,
                                fg = colors.badgeFg
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Sequential jump of the dock icons when the light reaches them during the burst. */
private fun bounceOffset(burst: Float, index: Int): Float {
    if (burst < 0f) return 0f
    val t = burst - 0.45f - index * 0.06f
    return if (t > 0f && t < 0.45f) exp(-t * 9f) * sin(t * 32f) else 0f
}

@Composable
private fun DockIconButton(onClick: () -> Unit, burst: Float, index: Int, content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) {
    val jump = bounceOffset(burst, index)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(42.dp)
            .graphicsLayer {
                translationY = -jump * 14f * density
                val sc = 1f + jump * 0.35f
                scaleX = sc
                scaleY = sc
            }
            .clip(CircleShape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                NothingHaptics.tick()
                onClick()
            },
        content = { content() }
    )
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.DockBadge(text: String, bg: Color, fg: Color) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(5.dp)
            .size(15.dp)
            .clip(CircleShape)
            .background(bg)
    ) {
        Text(text = text, color = fg, fontWeight = FontWeight.Bold, fontSize = 8.sp, maxLines = 1)
    }
}

/**
 * The light of the pull-to-refresh inside the dock.
 *  - while pulling: a soft light appears at the top centre and grows with the drag;
 *  - on release (refresh): the light runs to both edges, comes back, collides in the centre with a flash
 *    and fades.
 */
@Composable
private fun DetubeDockLight(lightColor: Color, burst: Float) {
    val pull = DetubeRefreshFx.pull
    var hapticDone by remember(DetubeRefreshFx.startedAtMs) { mutableStateOf(false) }
    if (burst in 0.45f..0.6f && !hapticDone) {
        hapticDone = true
        NothingHaptics.confirm()
    }
    Canvas(modifier = Modifier.fillMaxWidth().height(56.dp).clipToBounds()) {
        val w = size.width
        val h = size.height
        val mid = w * 0.5f
        if (pull > 0.01f && burst < 0f) {
            // Drag: light gathers at the top centre; the further the pull, the wider it gets.
            val k = pull.coerceIn(0f, 1f)
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(lightColor.copy(alpha = 0.55f * k), lightColor.copy(alpha = 0.18f * k), Color.Transparent),
                    center = Offset(mid, 0f),
                    radius = h * (0.25f + 1.0f * k)
                )
            )
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(lightColor.copy(alpha = 0.16f * k), Color.Transparent),
                    startY = 0f,
                    endY = h * 0.7f
                )
            )
        } else if (burst >= 0f) {
            glowAt(burst, mid, h, lightColor)?.let { drawRect(brush = it) }
        }
    }
}

private fun DrawScope.glowAt(s: Float, mid: Float, h: Float, color: Color): Brush? {
    val cy = h * 0.5f
    return when {
        // 1. runs from the centre to both edges
        s < 0.25f -> {
            val k = s / 0.25f
            val spread = 0.22f + 0.34f * k
            Brush.horizontalGradient(
                0f to Color.Transparent,
                (0.5f - spread).coerceAtLeast(0f) to Color.Transparent,
                0.5f to color.copy(alpha = 0.95f * (1f - 0.35f * k)),
                (0.5f + spread).coerceAtMost(1f) to Color.Transparent,
                1f to Color.Transparent
            )
        }
        // 2. two lights at the edges come back to the centre
        s < 0.5f -> {
            val k = (s - 0.25f) / 0.25f
            val off = mid * 0.9f * (1f - k)
            val r = (26f + 46f * (1f - k)) * 2.2f
            val left = Brush.radialGradient(
                colors = listOf(color.copy(alpha = 0.85f), color.copy(alpha = 0.30f), Color.Transparent),
                center = Offset(mid - off, cy),
                radius = r
            )
            drawRect(brush = left)
            Brush.radialGradient(
                colors = listOf(color.copy(alpha = 0.85f), color.copy(alpha = 0.30f), Color.Transparent),
                center = Offset(mid + off, cy),
                radius = r
            )
        }
        // 3. collision: a flash in the centre that widens and fades
        else -> {
            val k = ((s - 0.5f) / 0.5f).coerceIn(0f, 1f)
            val fade = (1f - k).coerceIn(0f, 1f)
            drawRect(
                brush = Brush.verticalGradient(
                    listOf(color.copy(alpha = 0.22f * fade), color.copy(alpha = 0.06f * fade), color.copy(alpha = 0.12f * fade))
                )
            )
            Brush.radialGradient(
                colors = listOf(color.copy(alpha = 0.75f * fade), color.copy(alpha = 0.28f * fade), Color.Transparent),
                center = Offset(mid, cy),
                radius = mid * (0.25f + 0.95f * k)
            )
        }
    }
}

