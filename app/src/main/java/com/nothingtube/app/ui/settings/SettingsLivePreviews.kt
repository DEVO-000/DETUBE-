package com.nothingtube.app.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.nothingtube.app.ui.theme.NothingColors
import java.io.File
import kotlin.math.roundToInt

@Composable
internal fun StyleAndNavLivePreview(
    uiPreset: String,
    themeMode: String,
    navStyle: String,
    tvMode: String,
    isLight: Boolean,
    accent: Color
) {
    val frameBg = when (themeMode) {
        "light" -> Color(0xFFF3F3F0)
        "dark" -> Color(0xFF0E1014)
        else -> if (isLight) Color(0xFFF3F3F0) else Color(0xFF0E1014)
    }
    val darkFrame = frameBg == Color(0xFF0E1014)
    val cardBg = if (darkFrame) Color(0xFF1C1D22) else Color.White
    val fg = if (darkFrame) Color(0xFFF3F4F7) else Color(0xFF121316)
    val sub = if (darkFrame) Color(0xFF989CA6) else Color(0xFF5D6068)
    val isYt = com.nothingtube.app.data.UiStyleManager.isYtLayout(uiPreset)
    val isGlass = !isYt && navStyle == "glass"

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(106.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(frameBg)
            .border(0.7.dp, NothingColors.Border, RoundedCornerShape(16.dp))
            .padding(10.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.fillMaxSize()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = when (uiPreset) {
                        "youtube" -> "YouTube"
                        "custom" -> "Свой стиль"
                        else -> "NothingTube"
                    },
                    color = fg,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.5.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (tvMode == "on") {
                        PreviewMiniChip("TV D-Pad", accent, Color.White)
                    }
                    PreviewMiniChip(
                        text = when (themeMode) {
                            "dark" -> "Тёмная"
                            "light" -> "Светлая"
                            else -> "Авто"
                        },
                        bg = cardBg,
                        fg = sub
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(if (isYt) 6.dp else 12.dp))
                    .background(cardBg)
                    .padding(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(56.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(if (isYt) 4.dp else 8.dp))
                        .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.55f), Color(0xFF1D2230))))
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                    Box(modifier = Modifier.fillMaxWidth(0.84f).height(6.dp).clip(CircleShape).background(fg.copy(alpha = 0.78f)))
                    Box(modifier = Modifier.fillMaxWidth(0.52f).height(4.5.dp).clip(CircleShape).background(sub.copy(alpha = 0.55f)))
                }
            }
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth()) {
                if (isYt) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(cardBg).padding(vertical = 4.dp)
                    ) {
                        listOf(Icons.Rounded.Home, Icons.Rounded.PlayArrow, Icons.Rounded.Download, Icons.Rounded.Person).forEachIndexed { idx, ic ->
                            Icon(ic, contentDescription = null, tint = if (idx == 0) fg else sub, modifier = Modifier.size(13.dp))
                        }
                    }
                } else if (isGlass) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(cardBg.copy(alpha = 0.72f))
                            .border(0.8.dp, Color.White.copy(alpha = if (darkFrame) 0.25f else 0.7f), CircleShape)
                            .padding(horizontal = 10.dp, vertical = 3.5.dp)
                    ) {
                        listOf(Icons.Rounded.Home, Icons.Rounded.PlayArrow, Icons.Rounded.Download, Icons.Rounded.Tune).forEachIndexed { idx, ic ->
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (idx == 0) accent.copy(alpha = 0.26f) else Color.Transparent)
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Icon(ic, contentDescription = null, tint = if (idx == 0) (if (darkFrame) Color.White else accent) else sub, modifier = Modifier.size(12.dp))
                            }
                        }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.clip(CircleShape).background(NothingColors.ButtonBg).padding(horizontal = 9.dp, vertical = 3.5.dp)
                        ) {
                            Icon(Icons.Rounded.Home, contentDescription = null, tint = NothingColors.ButtonFg, modifier = Modifier.size(11.dp))
                            Text("Главная", color = NothingColors.ButtonFg, fontWeight = FontWeight.Bold, fontSize = 9.sp)
                        }
                        listOf(Icons.Rounded.PlayArrow, Icons.Rounded.Download, Icons.Rounded.Tune).forEach { ic ->
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(21.dp).clip(RoundedCornerShape(7.dp)).background(cardBg)) {
                                Icon(ic, contentDescription = null, tint = sub, modifier = Modifier.size(11.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun DpiScaleLivePreview(
    uiScaleDpi: Int,
    sysDpi: Int,
    isLight: Boolean,
    primaryFg: Color,
    secondaryFg: Color
) {
    val eff = if (uiScaleDpi > 0) uiScaleDpi else sysDpi
    val ratio = (eff.toFloat() / sysDpi.coerceAtLeast(160).toFloat()).coerceIn(0.72f, 1.38f)
    val animRatio by animateFloatAsState(ratio, tween(180), label = "dpiPrevRatio")
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (isLight) Color(0xFFF3F3F0) else Color(0xFF131418))
            .border(0.6.dp, NothingColors.Border, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size((28f * animRatio).coerceIn(22f, 40f).dp)
                .clip(CircleShape)
                .background(NothingColors.ButtonBg)
        ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = NothingColors.ButtonFg, modifier = Modifier.size((16f * animRatio).coerceIn(12f, 24f).dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Пример заголовка видео",
                color = primaryFg,
                fontWeight = FontWeight.SemiBold,
                fontSize = (13f * animRatio).coerceIn(10f, 18f).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Масштаб ${(animRatio * 100f).roundToInt()}% от системного",
                color = secondaryFg,
                fontSize = (10.5f * animRatio).coerceIn(8.5f, 14f).sp,
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun ColorsAndIconsLivePreview(
    isLight: Boolean,
    primaryFg: Color,
    secondaryFg: Color
) {
    val bg = if (isLight) Color(0xFFF3F3F0) else Color(0xFF131418)
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .border(0.7.dp, NothingColors.Red.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
            .padding(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(28.dp).clip(CircleShape).background(NothingColors.ButtonIdleBg)
                ) {
                    Icon(Icons.Rounded.Home, contentDescription = null, tint = NothingColors.IconTint, modifier = Modifier.size(15.dp))
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(28.dp).clip(CircleShape).background(NothingColors.ButtonIdleBg)
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = NothingColors.IconTint, modifier = Modifier.size(15.dp))
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(28.dp).clip(CircleShape).background(NothingColors.ButtonIdleBg)
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = null, tint = NothingColors.IconTint, modifier = Modifier.size(15.dp))
                }
            }
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(NothingColors.ButtonBg)
                    .padding(horizontal = 11.dp, vertical = 5.dp)
            ) {
                Text("Кнопка", color = NothingColors.ButtonFg, fontWeight = FontWeight.Bold, fontSize = 11.sp)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(modifier = Modifier.weight(1f).height(4.dp).clip(CircleShape).background(NothingColors.Border)) {
                Box(modifier = Modifier.fillMaxWidth(0.65f).height(4.dp).clip(CircleShape).background(NothingColors.Red))
            }
            Text("Интерфейс", color = primaryFg, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
        }
        Text(
            text = "Акцент полосы, цвет кнопок и перекраска иконок обновляются сразу",
            color = secondaryFg,
            fontSize = 10.5.sp
        )
    }
}

@Composable
internal fun FontLivePreviewCard(
    fontStyle: String,
    customFontName: String,
    isLight: Boolean,
    primaryFg: Color,
    secondaryFg: Color,
    accent: Color
) {
    val label = when (fontStyle) {
        "serif" -> "Засечки (Serif)"
        "mono" -> "Моноширинный"
        "custom" -> customFontName.ifBlank { "Свой шрифт" }
        else -> "Стандартный (Sans)"
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (isLight) Color(0xFFF3F3F0) else Color(0xFF131418))
            .border(0.6.dp, NothingColors.Border, RoundedCornerShape(14.dp))
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text("Превью шрифта", color = secondaryFg, fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
            PreviewMiniChip(label, accent.copy(alpha = 0.18f), accent)
        }
        Text(
            text = "Съешь ещё этих мягких булок 12:34",
            color = primaryFg,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "DETUBE+ • 4K 60fps • Автопилот DPI работает",
            color = secondaryFg,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun WallpaperDimLivePreview(
    wallpaperPath: String,
    wallpaperDim: Float,
    isLight: Boolean,
    accent: Color
) {
    val hasWall = wallpaperPath.isNotBlank() && File(wallpaperPath).exists()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 14.dp, top = 12.dp)
            .height(82.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (isLight) Color(0xFFE9E9E6) else Color(0xFF12141A))
            .border(0.6.dp, NothingColors.Border, RoundedCornerShape(14.dp))
    ) {
        if (hasWall) {
            AsyncImage(
                model = File(wallpaperPath),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background((if (isLight) Color.White else Color.Black).copy(alpha = wallpaperDim.coerceIn(0.25f, 0.92f)))
            )
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(
                    Brush.linearGradient(
                        listOf(accent.copy(alpha = 0.28f), Color(0xFF1B2336), Color(0xFF101218))
                    )
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(10.dp)
        ) {
            Text(
                text = if (hasWall) "Обои активны" else "Фон без обоев",
                color = if (isLight && hasWall && wallpaperDim > 0.6f) Color(0xFF121316) else Color.White,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp
            )
            if (hasWall) {
                PreviewMiniChip("Затемнение ${(wallpaperDim * 100f).roundToInt()}%", Color(0x99000000), Color.White)
            }
        }
    }
}

@Composable
internal fun AmbientVideoLivePreviewCard(
    enabled: Boolean,
    mode: String,
    intensity: Float,
    reach: Float,
    blurDp: Int,
    isLight: Boolean
) {
    val animAlpha by animateFloatAsState(if (enabled) intensity.coerceIn(0.15f, 1f) else 0f, tween(220), label = "ambPrevA")
    val animReach by animateFloatAsState(reach.coerceIn(0.25f, 1f), tween(220), label = "ambPrevR")
    val isVideo = mode == "video"
    val bg = if (isLight) Color(0xFFECECE9) else Color(0xFF0E1014)

    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .weight(0.95f)
                    .height(114.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(bg)
                    .border(0.7.dp, NothingColors.Border, RoundedCornerShape(14.dp))
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val topH = h * 0.14f
                    val vidH = h * 0.42f
                    val vBot = topH + vidH
                    if (animAlpha > 0.01f) {
                        if (isVideo) {
                            val spread = (h - vBot) * animReach
                            val blurFactor = (blurDp / 64f).coerceIn(0.2f, 1f)
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(Color(0xFF38BDF8).copy(alpha = animAlpha * 0.75f), Color(0xFF22C55E).copy(alpha = animAlpha * 0.85f)),
                                    startY = 0f,
                                    endY = vBot
                                ),
                                topLeft = Offset.Zero,
                                size = Size(w, vBot)
                            )
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0xFF22C55E).copy(alpha = animAlpha * (0.90f - blurFactor * 0.18f)),
                                        Color(0xFF15803D).copy(alpha = animAlpha * 0.45f),
                                        Color.Transparent
                                    ),
                                    startY = vBot,
                                    endY = vBot + spread
                                ),
                                topLeft = Offset(0f, vBot),
                                size = Size(w, spread)
                            )
                        } else {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    listOf(Color(0xFF22C55E).copy(alpha = animAlpha * 0.72f), Color.Transparent),
                                    center = Offset(w * 0.5f, vBot),
                                    radius = w * (0.55f + animReach * 0.35f)
                                ),
                                radius = w * (0.55f + animReach * 0.35f),
                                center = Offset(w * 0.5f, vBot)
                            )
                        }
                    }
                    drawRect(
                        brush = Brush.verticalGradient(
                            listOf(Color(0xFF60A5FA), Color(0xFF86EFAC), Color(0xFF16A34A)),
                            startY = topH,
                            endY = vBot
                        ),
                        topLeft = Offset(0f, topH),
                        size = Size(w, vidH)
                    )
                    drawRoundRect(
                        color = Color(0x8814161D),
                        topLeft = Offset(w * 0.08f, vBot + 8.dp.toPx()),
                        size = Size(w * 0.84f, 18.dp.toPx()),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )
                }
                Text(
                    text = "Портрет",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 5.dp)
                )
            }
            Box(
                modifier = Modifier
                    .weight(1.25f)
                    .height(114.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black)
                    .border(0.7.dp, NothingColors.Border, RoundedCornerShape(14.dp))
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val sideW = w * 0.18f
                    if (animAlpha > 0.01f) {
                        if (isVideo) {
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(Color.Black.copy(alpha = 0.65f - animReach * 0.45f), Color(0xFF38BDF8).copy(alpha = animAlpha * 0.88f)),
                                    startX = 0f,
                                    endX = sideW
                                ),
                                topLeft = Offset.Zero,
                                size = Size(sideW + 2f, h)
                            )
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(Color(0xFF22C55E).copy(alpha = animAlpha * 0.88f), Color.Black.copy(alpha = 0.65f - animReach * 0.45f)),
                                    startX = w - sideW,
                                    endX = w
                                ),
                                topLeft = Offset(w - sideW - 2f, 0f),
                                size = Size(sideW + 2f, h)
                            )
                        } else {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    listOf(Color(0xFF38BDF8).copy(alpha = animAlpha * 0.78f), Color.Transparent),
                                    center = Offset(sideW * 0.4f, h * 0.5f),
                                    radius = h * (0.5f + animReach * 0.35f)
                                ),
                                radius = h * (0.5f + animReach * 0.35f),
                                center = Offset(sideW * 0.4f, h * 0.5f)
                            )
                            drawCircle(
                                brush = Brush.radialGradient(
                                    listOf(Color(0xFF22C55E).copy(alpha = animAlpha * 0.78f), Color.Transparent),
                                    center = Offset(w - sideW * 0.4f, h * 0.5f),
                                    radius = h * (0.5f + animReach * 0.35f)
                                ),
                                radius = h * (0.5f + animReach * 0.35f),
                                center = Offset(w - sideW * 0.4f, h * 0.5f)
                            )
                        }
                    }
                    drawRect(
                        brush = Brush.horizontalGradient(
                            listOf(Color(0xFF38BDF8), Color(0xFF86EFAC), Color(0xFF22C55E)),
                            startX = sideW,
                            endX = w - sideW
                        ),
                        topLeft = Offset(sideW, 0f),
                        size = Size(w - sideW * 2f, h)
                    )
                }
                Text(
                    text = if (!enabled) "Выключено" else "Полный экран",
                    color = Color.White.copy(alpha = 0.88f),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 5.dp)
                )
            }
        }
    }
}

@Composable
internal fun QualityResolutionLivePreview(
    wifiHeight: Int,
    mobileHeight: Int,
    isLight: Boolean,
    accent: Color
) {
    val bg = if (isLight) Color(0xFFF3F3F0) else Color(0xFF131418)
    fun fmt(h: Int) = when {
        h <= 0 -> "АВТО"
        h >= 2160 -> "4K"
        h >= 1440 -> "2K"
        else -> "${h}p"
    }
    fun sharpnessBars(h: Int) = when {
        h <= 0 -> 4
        h >= 2160 -> 5
        h >= 1080 -> 4
        h >= 720 -> 3
        h >= 480 -> 2
        else -> 1
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
    ) {
        listOf(Triple("Wi-Fi", fmt(wifiHeight), sharpnessBars(wifiHeight)), Triple("4G / 5G", fmt(mobileHeight), sharpnessBars(mobileHeight))).forEach { (net, res, bars) ->
            Column(
                verticalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(13.dp))
                    .background(bg)
                    .border(0.6.dp, NothingColors.Border, RoundedCornerShape(13.dp))
                    .padding(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(net, color = NothingColors.TextSecondary, fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
                    Text(res, color = accent, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.fillMaxWidth()) {
                    for (i in 1..5) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(if (i <= bars) accent else NothingColors.Border)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun GpuEnhanceLivePreview(
    mode: String,
    strength: Float,
    isLight: Boolean
) {
    val s = if (mode == "off") 0f else strength.coerceIn(0.2f, 1f)
    val rightColors = when (mode) {
        "auto" -> listOf(Color(0xFF0F294A), Color(0xFF1D4ED8), Color(0xFF0F172A))
        "sharp" -> listOf(Color(0xFF1E3A5F), Color(0xFF38BDF8), Color(0xFF0F172A))
        "vivid" -> listOf(Color(0xFFE11D48), Color(0xFFF59E0B), Color(0xFF7C3AED))
        else -> listOf(Color(0xFF334155), Color(0xFF475569), Color(0xFF1E293B))
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(62.dp)
            .clip(RoundedCornerShape(14.dp))
            .border(0.6.dp, NothingColors.Border, RoundedCornerShape(14.dp))
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            Box(
                contentAlignment = Alignment.BottomStart,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(Brush.linearGradient(listOf(Color(0xFF334155), Color(0xFF475569), Color(0xFF1E293B))))
                    .padding(7.dp)
            ) {
                PreviewMiniChip("До", Color(0x88000000), Color.White)
            }
            Box(
                contentAlignment = Alignment.BottomEnd,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(Brush.linearGradient(rightColors.map { it.copy(alpha = (0.55f + 0.45f * s).coerceIn(0.55f, 1f)) }))
                    .padding(7.dp)
            ) {
                val lbl = when (mode) {
                    "auto" -> "Кино"
                    "sharp" -> "Чёткость"
                    "vivid" -> "Яркий"
                    else -> "Оригинал"
                }
                PreviewMiniChip(lbl, Color(0x99000000), Color.White)
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .width(1.5.dp)
                .fillMaxHeight()
                .background(Color.White.copy(alpha = 0.7f))
        )
    }
}

@Composable
internal fun FpsSmoothnessLivePreview(
    targetFps: Int,
    isLight: Boolean,
    accent: Color
) {
    val count = when {
        targetFps <= 0 -> 5
        targetFps >= 120 -> 6
        targetFps >= 90 -> 4
        else -> 3
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (isLight) Color(0xFFF3F3F0) else Color(0xFF131418))
            .border(0.6.dp, NothingColors.Border, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            for (i in 0 until count) {
                val frac = (i + 1).toFloat() / count.toFloat()
                Box(
                    modifier = Modifier
                        .size((10f + frac * 6f).dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.25f + frac * 0.75f))
                )
            }
        }
        Text(
            text = if (targetFps <= 0) "Адаптивно" else "$targetFps кадров/сек",
            color = NothingColors.TextSecondary,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            fontSize = 10.5.sp
        )
    }
}

@Composable
internal fun HapticWaveLivePreview(
    profile: String,
    isLight: Boolean,
    accent: Color
) {
    val amp = when (profile) {
        "off" -> 0.08f
        "soft" -> 0.38f
        "crisp" -> 0.95f
        else -> 0.68f
    }
    val bars = listOf(0.3f, 0.7f, 1.0f, 0.55f, 0.85f, 0.4f, 0.9f, 0.5f, 0.25f)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (isLight) Color(0xFFF3F3F0) else Color(0xFF131418))
            .border(0.6.dp, NothingColors.Border, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(22.dp)) {
            bars.forEach { b ->
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height((4f + 18f * b * amp).dp)
                        .clip(CircleShape)
                        .background(if (profile == "off") NothingColors.Border else accent)
                )
            }
        }
        Text(
            text = when (profile) {
                "off" -> "Без отклика"
                "soft" -> "Мягкий импульс"
                "crisp" -> "Чёткий щелчок"
                else -> "Стандартный"
            },
            color = NothingColors.TextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
internal fun SettingInlinePreview(
    title: String,
    active: Boolean,
    valueText: String = "",
    accent: Color = NothingColors.Red,
    isLight: Boolean = NothingColors.isLightTheme
) {
    val kind = resolvePreviewKind(title) ?: return
    val boxBg = if (isLight) Color(0xFFF3F3F0) else Color(0xFF131418)
    val activeTint by animateColorAsState(if (active) accent else NothingColors.TextMuted.copy(alpha = 0.55f), tween(180), label = "inlTint")
    val dimAlpha by animateFloatAsState(if (active) 1f else 0.48f, tween(180), label = "inlAlpha")

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .padding(top = 8.dp)
            .fillMaxWidth()
            .alpha(dimAlpha)
            .clip(RoundedCornerShape(12.dp))
            .background(boxBg)
            .border(0.6.dp, NothingColors.Border.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp)
    ) {
        when (kind) {
            "material_you" -> {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(Color(0xFF38BDF8), Color(0xFF34C759), Color(0xFFA855F7), accent).forEach { c ->
                        Box(modifier = Modifier.size(14.dp).clip(CircleShape).background(c))
                    }
                }
                Text(if (active) "Палитра из системных обоев" else "Фиксированный цвет приложения", color = NothingColors.TextSecondary, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            "avatar_spin" -> {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = activeTint, modifier = Modifier.size(16.dp))
                Text(if (active) "Плавное вращение контура аватара" else "Статичный контур", color = NothingColors.TextSecondary, fontSize = 10.5.sp)
            }
            "compact_cards" -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(modifier = Modifier.width(if (active) 34.dp else 46.dp).height(if (active) 20.dp else 26.dp).clip(RoundedCornerShape(5.dp)).background(activeTint.copy(alpha = 0.35f)))
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Box(modifier = Modifier.width(64.dp).height(4.dp).clip(CircleShape).background(NothingColors.TextPrimary.copy(alpha = 0.7f)))
                        Box(modifier = Modifier.width(42.dp).height(3.5.dp).clip(CircleShape).background(NothingColors.TextMuted))
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                PreviewMiniChip(if (active) "Список" else "Крупно", activeTint.copy(alpha = 0.16f), activeTint)
            }
            "dot_grid" -> {
                Canvas(modifier = Modifier.width(44.dp).height(20.dp)) {
                    val step = 7.dp.toPx()
                    var y = 3.dp.toPx()
                    while (y < size.height) {
                        var x = 3.dp.toPx()
                        while (x < size.width) {
                            drawCircle(activeTint, radius = 1.2.dp.toPx(), center = Offset(x, y))
                            x += step
                        }
                        y += step
                    }
                }
                Text(if (active) "Точечная матрица на фоне" else "Гладкий однотонный фон", color = NothingColors.TextSecondary, fontSize = 10.5.sp)
            }
            "custom_card_elem" -> {
                PreviewMiniChip(if (active) "Виден на карточке" else "Скрыт", activeTint.copy(alpha = 0.16f), activeTint)
                Box(modifier = Modifier.weight(1f).height(4.dp).clip(CircleShape).background(if (active) activeTint.copy(alpha = 0.45f) else NothingColors.Border))
            }
            "swipe_gestures" -> {
                Icon(Icons.Rounded.Brightness6, contentDescription = null, tint = Color(0xFFFFB300), modifier = Modifier.size(15.dp))
                Box(modifier = Modifier.width(26.dp).height(4.dp).clip(CircleShape).background(Color(0xFFFFB300).copy(alpha = 0.7f)))
                Spacer(modifier = Modifier.weight(1f))
                Box(modifier = Modifier.width(26.dp).height(4.dp).clip(CircleShape).background(activeTint.copy(alpha = 0.75f)))
                Icon(Icons.Rounded.VolumeUp, contentDescription = null, tint = activeTint, modifier = Modifier.size(15.dp))
            }
            "dtap" -> {
                val dtLbl = valueText.ifBlank { "10с" }
                PreviewMiniChip("« $dtLbl", activeTint.copy(alpha = 0.18f), activeTint)
                Box(modifier = Modifier.weight(1f).height(4.dp).clip(CircleShape).background(NothingColors.Border)) {
                    Box(modifier = Modifier.fillMaxWidth(0.5f).height(4.dp).clip(CircleShape).background(activeTint))
                }
                PreviewMiniChip("$dtLbl »", activeTint.copy(alpha = 0.18f), activeTint)
            }
            "hold_speed" -> {
                PreviewMiniChip("2X УСКОРЕНИЕ »", activeTint.copy(alpha = 0.2f), activeTint)
                Text(if (active) "Удержи палец на видео" else "Отключено", color = NothingColors.TextSecondary, fontSize = 10.5.sp)
            }
            "pinch_zoom" -> {
                Box(modifier = Modifier.width(42.dp).height(22.dp).clip(RoundedCornerShape(5.dp)).background(Color(0xFF1A1D24)).border(1.dp, activeTint, RoundedCornerShape(5.dp))) {
                    Box(modifier = Modifier.align(Alignment.Center).width(if (active) 40.dp else 26.dp).height(20.dp).background(activeTint.copy(alpha = 0.35f)))
                }
                Text(if (active) "Щипок 2 пальцами растягивает кадр" else "Без масштабирования", color = NothingColors.TextSecondary, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            "autoplay_next" -> {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = activeTint, modifier = Modifier.size(16.dp))
                Text(if (active) "Следующий ролик запустится через 5с" else "Остановка в конце видео", color = NothingColors.TextSecondary, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            "zoom_fill" -> {
                Box(modifier = Modifier.width(44.dp).height(22.dp).clip(RoundedCornerShape(5.dp)).background(Color.Black).border(0.7.dp, NothingColors.Border, RoundedCornerShape(5.dp))) {
                    Box(modifier = Modifier.align(Alignment.Center).fillMaxWidth(if (active) 1f else 0.68f).fillMaxHeight().background(activeTint.copy(alpha = 0.5f)))
                }
                Text(if (active) "На весь экран без полос" else "Исходные пропорции 16:9", color = NothingColors.TextSecondary, fontSize = 10.5.sp)
            }
            "pip" -> {
                Box(modifier = Modifier.width(38.dp).height(24.dp).clip(RoundedCornerShape(5.dp)).background(NothingColors.SurfaceElevated).border(0.6.dp, NothingColors.Border, RoundedCornerShape(5.dp))) {
                    Box(modifier = Modifier.align(Alignment.BottomEnd).padding(2.dp).width(18.dp).height(11.dp).clip(RoundedCornerShape(3.dp)).background(activeTint))
                }
                Text(if (active) "Видео в маленьком окне поверх приложений" else "Сворачивается без окна", color = NothingColors.TextSecondary, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            "bg_audio" -> {
                Icon(Icons.Rounded.Headphones, contentDescription = null, tint = activeTint, modifier = Modifier.size(16.dp))
                Text(if (active) "Звук играет в шторке при сворачивании" else "Пауза при выходе", color = NothingColors.TextSecondary, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            "screen_off" -> {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = activeTint, modifier = Modifier.size(15.dp))
                Text(if (active) "12:00 • Звук продолжает играть" else "Пауза при блокировке экрана", color = NothingColors.TextSecondary, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            "night_audio" -> {
                Canvas(modifier = Modifier.width(46.dp).height(18.dp)) {
                    val mid = size.height / 2f
                    val path = Path().apply {
                        moveTo(0f, mid)
                        val pts = if (active) listOf(0.25f, -0.22f, 0.28f, -0.24f, 0.22f, -0.20f) else listOf(0.85f, -0.9f, 0.25f, -0.95f, 0.8f, -0.2f)
                        val step = size.width / pts.size
                        pts.forEachIndexed { idx, v -> lineTo((idx + 0.5f) * step, mid + v * mid) }
                        lineTo(size.width, mid)
                    }
                    drawPath(path, activeTint, style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round))
                }
                Text(if (active) "Тихие пики и ровная речь" else "Исходная динамика звука", color = NothingColors.TextSecondary, fontSize = 10.5.sp)
            }
            "mini_player" -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.width(62.dp).height(20.dp).clip(RoundedCornerShape(6.dp)).background(NothingColors.SurfaceElevated).padding(horizontal = 4.dp)
                ) {
                    Box(modifier = Modifier.width(16.dp).height(11.dp).clip(RoundedCornerShape(3.dp)).background(activeTint))
                    Spacer(modifier = Modifier.width(4.dp))
                    Box(modifier = Modifier.weight(1f).height(3.5.dp).clip(CircleShape).background(NothingColors.TextSecondary))
                }
                Text(if (active) "Сворачивается вниз при просмотре ленты" else "Закрывается сразу", color = NothingColors.TextSecondary, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            "stats_nerds" -> {
                PreviewMiniChip("AV1 · 1080p60 · 12 Mbps", Color(0xCC0A0B0F), Color(0xFF34C759))
                Text(if (active) "Оверлей поверх видео" else "Скрыто", color = NothingColors.TextSecondary, fontSize = 10.5.sp)
            }
            "high_audio" -> {
                PreviewMiniChip(if (active) "256 kbps HD" else "64 kbps", activeTint.copy(alpha = 0.18f), activeTint)
                Text(if (active) "Максимальный битрейт аудио" else "Экономная дорожка", color = NothingColors.TextSecondary, fontSize = 10.5.sp)
            }
            "data_saver" -> {
                PreviewMiniChip(if (active) "480p · Экономия" else "Полное качество", activeTint.copy(alpha = 0.18f), activeTint)
                Text(if (active) "Меньше расход мобильного трафика" else "Без ограничений", color = NothingColors.TextSecondary, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            "wifi_dl" -> {
                Icon(Icons.Rounded.Download, contentDescription = null, tint = activeTint, modifier = Modifier.size(15.dp))
                Text(if (active) "Загрузки ждут Wi-Fi, 4G на паузе" else "Качает в любой сети", color = NothingColors.TextSecondary, fontSize = 10.5.sp)
            }
            "lite_mode" -> {
                Icon(Icons.Rounded.Speed, contentDescription = null, tint = activeTint, modifier = Modifier.size(15.dp))
                Text(if (active) "Отключены тяжёлые эффекты и blur" else "Все анимации и эффекты включены", color = NothingColors.TextSecondary, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            "ad_skip" -> {
                Box(modifier = Modifier.width(64.dp).height(5.dp).clip(CircleShape).background(NothingColors.Border)) {
                    Box(modifier = Modifier.fillMaxWidth(0.35f).height(5.dp).background(activeTint))
                    Box(modifier = Modifier.padding(start = 24.dp).width(16.dp).height(5.dp).background(Color(0xFF30D158)))
                }
                Text(if (active) "Зелёный сегмент пропустится сам" else "Без автопропуска", color = NothingColors.TextSecondary, fontSize = 10.5.sp)
            }
            "hide_live" -> {
                PreviewMiniChip("● ЭФИР", Color(0xFFD71921).copy(alpha = if (active) 0.25f else 0.9f), Color.White)
                Text(if (active) "Трансляции убраны из ленты" else "Эфиры отображаются", color = NothingColors.TextSecondary, fontSize = 10.5.sp)
            }
            "hide_old" -> {
                PreviewMiniChip("3 г. назад", NothingColors.SurfaceElevated, NothingColors.TextSecondary)
                Text(if (active) "Старые ролики скрываются" else "Показаны все годы", color = NothingColors.TextSecondary, fontSize = 10.5.sp)
            }
            "hide_views" -> {
                Text(if (active) "Канал · 2 дня назад" else "Канал · 142 тыс. просм. · 2 дня", color = NothingColors.TextSecondary, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            "dearrow" -> {
                Text(if (active) "Обзор смартфона (чистый кадр)" else "ШОК!! ЭТО НЕВОЗМОЖНО 😱", color = NothingColors.TextSecondary, fontSize = 10.5.sp, fontWeight = if (active) FontWeight.Normal else FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            "feed_preview" -> {
                val fpLbl = valueText.ifBlank { "Вкл" }
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = activeTint, modifier = Modifier.size(15.dp))
                Text("Автопросмотр в ленте: $fpLbl", color = NothingColors.TextSecondary, fontSize = 10.5.sp)
            }
            "restricted" -> {
                Icon(Icons.Rounded.Block, contentDescription = null, tint = activeTint, modifier = Modifier.size(15.dp))
                Text(if (active) "Контент 18+ отфильтрован" else "Стандартный фильтр", color = NothingColors.TextSecondary, fontSize = 10.5.sp)
            }
            "region" -> {
                val regLbl = valueText.ifBlank { "Россия" }
                Icon(Icons.Rounded.Public, contentDescription = null, tint = activeTint, modifier = Modifier.size(15.dp))
                Text("Тренды и выдача: $regLbl", color = NothingColors.TextSecondary, fontSize = 10.5.sp)
            }
            "auto_translate" -> {
                Icon(Icons.Rounded.Translate, contentDescription = null, tint = activeTint, modifier = Modifier.size(15.dp))
                Text(if (active) "EN → RU заголовки и комментарии" else "Оригинальный язык видео", color = NothingColors.TextSecondary, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            "yt_ru_dub" -> {
                PreviewMiniChip(if (active) "Аудио: RU" else "Оригинал", activeTint.copy(alpha = 0.18f), activeTint)
                Text(if (active) "Автовыбор русской дорожки YouTube" else "Исходная дорожка", color = NothingColors.TextSecondary, fontSize = 10.5.sp)
            }
            "vot_dub" -> {
                PreviewMiniChip("VOT RU", Color(0x28FFB300), Color(0xFFFFB300))
                Text(if (active) "Закадровый нейроперевод Яндекса" else "Выключено", color = NothingColors.TextSecondary, fontSize = 10.5.sp)
            }
            "ask_links" -> {
                PreviewMiniChip("NothingTube", activeTint.copy(alpha = 0.18f), activeTint)
                PreviewMiniChip("YouTube", NothingColors.SurfaceElevated, NothingColors.TextSecondary)
            }
            "auto_dl_fav" -> {
                Icon(Icons.Rounded.Download, contentDescription = null, tint = activeTint, modifier = Modifier.size(15.dp))
                Text(if (active) "Новинки любимых каналов сохраняются сами" else "Только вручную", color = NothingColors.TextSecondary, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            "captions_def" -> {
                Icon(Icons.Rounded.ClosedCaption, contentDescription = null, tint = activeTint, modifier = Modifier.size(16.dp))
                Text(if (active) "Субтитры включаются при открытии ролика" else "Вручную через CC", color = NothingColors.TextSecondary, fontSize = 10.5.sp)
            }
            "sub_size", "sub_align" -> {
                val subLbl = valueText.ifBlank { "Стандарт" }
                Icon(Icons.Rounded.ClosedCaption, contentDescription = null, tint = activeTint, modifier = Modifier.size(16.dp))
                Text("Выбрано: $subLbl", color = NothingColors.TextSecondary, fontSize = 10.5.sp)
            }
            "a11y_hud" -> {
                Icon(Icons.Rounded.Timer, contentDescription = null, tint = activeTint, modifier = Modifier.size(15.dp))
                Text(if (active) "Кнопки плеера не исчезают быстро" else "Автоскрытие через 3.8 сек", color = NothingColors.TextSecondary, fontSize = 10.5.sp)
            }
            "bedtime" -> {
                val bedLbl = valueText.ifBlank { "23:00" }
                Icon(Icons.Rounded.DarkMode, contentDescription = null, tint = activeTint, modifier = Modifier.size(15.dp))
                Text(if (active) "Напомнит отдохнуть в $bedLbl" else "Без ночных напоминаний", color = NothingColors.TextSecondary, fontSize = 10.5.sp)
            }
            "break_rem" -> {
                Icon(Icons.Rounded.Timer, contentDescription = null, tint = activeTint, modifier = Modifier.size(15.dp))
                Text(if (active) "Пауза для глаз: $valueText" else "Без напоминаний о перерыве", color = NothingColors.TextSecondary, fontSize = 10.5.sp)
            }
            "shorts_lim" -> {
                PreviewMiniChip("Shorts", activeTint.copy(alpha = 0.2f), activeTint)
                Text(if (active) "Дневной лимит: $valueText" else "Без ограничения ленты Shorts", color = NothingColors.TextSecondary, fontSize = 10.5.sp)
            }
            "beta_upd" -> {
                PreviewMiniChip("BETA", Color(0x2838BDF8), Color(0xFF38BDF8))
                Text(if (active) "Ранний доступ к тестовым сборкам" else "Только стабильные релизы", color = NothingColors.TextSecondary, fontSize = 10.5.sp)
            }
        }
    }
}

private fun resolvePreviewKind(title: String): String? = when {
    title.contains("Material You", true) -> "material_you"
    title.contains("Вращение фигурки", true) -> "avatar_spin"
    title.contains("Компактные карточки", true) -> "compact_cards"
    title.contains("Точечная сетка", true) -> "dot_grid"
    title.startsWith("Показывать ", true) -> "custom_card_elem"
    title.contains("Свайпы яркости", true) -> "swipe_gestures"
    title.contains("Двойной тап", true) -> "dtap"
    title.contains("Ускорение при удержании", true) -> "hold_speed"
    title.contains("Растянуть щипком", true) -> "pinch_zoom"
    title.contains("Следующее видео", true) -> "autoplay_next"
    title.contains("Растянуть на весь экран", true) -> "zoom_fill"
    title.contains("Картинка в картинке", true) -> "pip"
    title.contains("Фоновый звук", true) -> "bg_audio"
    title.contains("выключенном экране", true) -> "screen_off"
    title.contains("Ночной режим звука", true) -> "night_audio"
    title.contains("Мини-плеер", true) -> "mini_player"
    title.contains("Статистика для сисадминов", true) -> "stats_nerds"
    title.contains("качество аудио", true) -> "high_audio"
    title.contains("экономии трафика", true) -> "data_saver"
    title.contains("только по Wi-Fi", true) -> "wifi_dl"
    title.contains("Лёгкий режим", true) -> "lite_mode"
    title.contains("Автопропуск рекламы", true) -> "ad_skip"
    title.contains("прямые эфиры", true) -> "hide_live"
    title.contains("старше года", true) -> "hide_old"
    title.contains("количество просмотров", true) -> "hide_views"
    title.contains("Анти-кликбейт", true) -> "dearrow"
    title.contains("Воспроизведение в фидах", true) -> "feed_preview"
    title.contains("Безопасный режим", true) -> "restricted"
    title.contains("Местоположение", true) -> "region"
    title.contains("Автоперевод контента", true) -> "auto_translate"
    title.contains("Русская озвучка YouTube", true) -> "yt_ru_dub"
    title.contains("Озвучка Яндекса", true) -> "vot_dub"
    title.contains("открытии ссылок", true) -> "ask_links"
    title.contains("Автозагрузка любимых", true) -> "auto_dl_fav"
    title.contains("Авто-включение субтитров", true) -> "captions_def"
    title.contains("Размер субтитров", true) -> "sub_size"
    title.contains("Позиция субтитров", true) -> "sub_align"
    title.contains("Задержка скрытия HUD", true) || title.contains("Скрывать кнопки", true) -> "a11y_hud"
    title.contains("пора спать", true) -> "bedtime"
    title.contains("делать перерывы", true) -> "break_rem"
    title.contains("Ограничение для Shorts", true) -> "shorts_lim"
    title.contains("Бета-обновления", true) -> "beta_upd"
    else -> null
}

@Composable
private fun PreviewMiniChip(text: String, bg: Color, fg: Color) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .padding(horizontal = 7.dp, vertical = 2.5.dp)
    ) {
        Text(text, color = fg, fontWeight = FontWeight.SemiBold, fontSize = 9.5.sp, maxLines = 1, softWrap = false)
    }
}
