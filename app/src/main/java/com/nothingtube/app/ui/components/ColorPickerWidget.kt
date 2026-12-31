package com.nothingtube.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nothingtube.app.data.AppSettings
import com.nothingtube.app.data.NothingHaptics
import com.nothingtube.app.ui.theme.NothingColors
import java.util.Locale

@Composable
fun FullColorPalettePicker(
    selectedAccentId: String,
    currentArgb: Long,
    liveColor: Color,
    onPickCustomArgb: (Long) -> Unit,
    onSelectPreset: (String) -> Unit,
    showPresets: Boolean = true,
    modifier: Modifier = Modifier,
    showThemeTargets: Boolean = showPresets
) {
    val initHsv = remember {
        FloatArray(3).apply { android.graphics.Color.colorToHSV(currentArgb.toInt(), this) }
    }
    var hue by remember { mutableFloatStateOf(initHsv[0].coerceIn(0f, 360f)) }
    var sat by remember { mutableFloatStateOf(initHsv[1].coerceIn(0f, 1f)) }
    var value by remember { mutableFloatStateOf(initHsv[2].coerceIn(0f, 1f)) }
    val lastEmittedArgb = remember { longArrayOf(-1L) }

    LaunchedEffect(selectedAccentId, currentArgb) {
        if (selectedAccentId != "ambilight" && currentArgb != lastEmittedArgb[0]) {
            val arr = FloatArray(3)
            android.graphics.Color.colorToHSV(currentArgb.toInt(), arr)
            hue = arr[0].coerceIn(0f, 360f)
            sat = arr[1].coerceIn(0f, 1f)
            value = arr[2].coerceIn(0f, 1f)
        }
    }

    val latestOnPick by rememberUpdatedState(onPickCustomArgb)
    val emitColor: (Float, Float, Float) -> Unit = { h, s, v ->
        val raw = android.graphics.Color.HSVToColor(floatArrayOf(h.coerceIn(0f, 360f), s.coerceIn(0f, 1f), v.coerceIn(0f, 1f)))
        val opaque = (raw.toLong() and 0x00FFFFFFL) or 0xFF000000L
        lastEmittedArgb[0] = opaque
        latestOnPick(opaque)
    }
    val latestHue by rememberUpdatedState(hue)
    val latestSat by rememberUpdatedState(sat)
    val latestVal by rememberUpdatedState(value)
    val latestEmit by rememberUpdatedState(emitColor)

    val hexText = remember(currentArgb, selectedAccentId) {
        if (selectedAccentId == "ambilight") "АВТО"
        else String.format(Locale.US, "#%06X", currentArgb and 0x00FFFFFFL)
    }
    val pureHueColor = remember(hue) {
        Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, 1f, 1f)))
    }
    val hueStops = remember {
        listOf(
            Color(0xFFFF0000),
            Color(0xFFFFFF00),
            Color(0xFF00FF00),
            Color(0xFF00FFFF),
            Color(0xFF0000FF),
            Color(0xFFFF00FF),
            Color(0xFFFF0000)
        )
    }
    val presets = remember {
        listOf(
            Triple("red", "Красный", Color(0xFFD71921)),
            Triple("emerald", "Зелёный", Color(0xFF30D158)),
            Triple("ice", "Голубой", Color(0xFF38BDF8)),
            Triple("violet", "Неон", Color(0xFFA855F7)),
            Triple("amber", "Янтарь", Color(0xFFFFB300)),
            Triple("ambilight", "Авто", Color(0xFFE0E0EA))
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = modifier.fillMaxWidth()) {
        // Быстрые точки + HEX-код текущего цвета
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (showPresets) Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                presets.forEach { (id, _, col) ->
                    val sel = selectedAccentId == id
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .border(
                                width = if (sel) 2.dp else 1.dp,
                                color = if (sel) NothingColors.White else NothingColors.Border,
                                shape = CircleShape
                            )
                            .clickable {
                                NothingHaptics.tick()
                                onSelectPreset(id)
                            }
                            .padding(3.dp)
                    ) {
                        if (id == "ambilight") {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(Brush.sweepGradient(hueStops))
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(col)
                            )
                        }
                    }
                }
                val isBlackPicked = selectedAccentId == "custom" && (currentArgb and 0x00FFFFFFL) == 0L
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .border(if (isBlackPicked) 2.dp else 1.dp, if (isBlackPicked) NothingColors.White else NothingColors.Border, CircleShape)
                        .clickable {
                            NothingHaptics.tick()
                            sat = 0f
                            value = 0f
                            latestOnPick(0xFF000000L)
                        }
                        .padding(3.dp)
                ) {
                    Box(modifier = Modifier.size(22.dp).clip(CircleShape).background(Color.Black))
                }
            } else {
                Spacer(modifier = Modifier.width(1.dp))
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(NothingColors.SurfaceElevated)
                    .border(1.dp, NothingColors.Border, CircleShape)
                    .padding(horizontal = 9.dp, vertical = 5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(liveColor)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = hexText,
                    color = NothingColors.White,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 10.sp
                )
            }
        }

        // 2D-квадрат палитры (насыщенность × яркость)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(156.dp)
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, NothingColors.Border, RoundedCornerShape(16.dp))
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        fun applyPos(pos: Offset) {
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            val nextS = (pos.x / w).coerceIn(0f, 1f)
                            val nextV = (1f - pos.y / h).coerceIn(0f, 1f)
                            sat = nextS
                            value = nextV
                            latestEmit(latestHue, nextS, nextV)
                        }
                        applyPos(down.position)
                        down.consume()
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!ch.pressed) {
                                NothingHaptics.tick()
                                ch.consume()
                                break
                            }
                            applyPos(ch.position)
                            ch.consume()
                        }
                    }
                }
        ) {
            drawRect(brush = Brush.horizontalGradient(listOf(Color.White, pureHueColor)))
            drawRect(brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
            val cx = (sat.coerceIn(0f, 1f)) * size.width
            val cy = (1f - value.coerceIn(0f, 1f)) * size.height
            drawCircle(color = Color.Black.copy(alpha = 0.45f), radius = 11.dp.toPx(), center = Offset(cx, cy), style = Stroke(width = 3.dp.toPx()))
            drawCircle(color = Color.White, radius = 9.dp.toPx(), center = Offset(cx, cy), style = Stroke(width = 2.2.dp.toPx()))
        }

        // Полоса оттенков 0°–360°
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .clip(CircleShape)
                .border(1.dp, NothingColors.Border, CircleShape)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        fun applyX(x: Float) {
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val nextH = ((x / w).coerceIn(0f, 1f)) * 360f
                            hue = nextH
                            latestEmit(nextH, latestSat, latestVal)
                        }
                        applyX(down.position.x)
                        down.consume()
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!ch.pressed) {
                                NothingHaptics.tick()
                                ch.consume()
                                break
                            }
                            applyX(ch.position.x)
                            ch.consume()
                        }
                    }
                }
        ) {
            drawRect(brush = Brush.horizontalGradient(hueStops))
            val cx = ((hue / 360f).coerceIn(0f, 1f)) * size.width
            val cy = size.height / 2f
            drawCircle(color = Color.Black.copy(alpha = 0.45f), radius = 10.dp.toPx(), center = Offset(cx, cy))
            drawCircle(color = pureHueColor, radius = 8.dp.toPx(), center = Offset(cx, cy))
            drawCircle(color = Color.White, radius = 8.dp.toPx(), center = Offset(cx, cy), style = Stroke(width = 2.dp.toPx()))
        }

        if (showThemeTargets) {
            val btnColorMode by AppSettings.buttonColorMode.collectAsState()
            val customBtnArgb by AppSettings.customButtonArgb.collectAsState()
            val accentIconsOn by AppSettings.accentIconsEnabled.collectAsState()

            Spacer(modifier = Modifier.height(2.dp))
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(NothingColors.SurfaceElevated)
                    .border(1.dp, NothingColors.Border, RoundedCornerShape(16.dp))
                    .padding(12.dp)
            ) {
                Text(
                    text = "ЧТО ПЕРЕКРАШИВАТЬ",
                    color = NothingColors.TextSecondary,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf(
                        "interface" to "Интерфейс",
                        "same" to "+ Кнопки",
                        "custom" to "Свой цвет"
                    ).forEach { (modeId, modeLabel) ->
                        val sel = btnColorMode == modeId
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(11.dp))
                                .background(if (sel) NothingColors.ButtonBg else NothingColors.Surface)
                                .border(1.dp, if (sel) NothingColors.ButtonBg else NothingColors.Border, RoundedCornerShape(11.dp))
                                .clickable {
                                    NothingHaptics.tick()
                                    AppSettings.setButtonColorMode(modeId)
                                }
                                .padding(horizontal = 6.dp, vertical = 9.dp)
                        ) {
                            Text(
                                text = modeLabel,
                                color = if (sel) NothingColors.ButtonFg else NothingColors.White,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Text(
                    text = when (btnColorMode) {
                        "same" -> "Интерфейс и кнопки используют один выбранный цвет"
                        "custom" -> "Интерфейс в одном цвете, а кнопки — в отдельном цвете ниже"
                        else -> "Цвет меняется только у интерфейса; кнопки остаются базовыми"
                    },
                    color = NothingColors.TextMuted,
                    fontSize = 11.sp
                )

                if (btnColorMode == "custom") {
                    val btnSwatches = remember {
                        listOf(
                            0xFFD71921L, 0xFF30D158L, 0xFF38BDF8L,
                            0xFFA855F7L, 0xFFFFB300L, 0xFFEC4899L,
                            0xFFFFFFFFL, 0xFF141518L
                        )
                    }
                    Text(
                        text = "ОТДЕЛЬНЫЙ ЦВЕТ КНОПОК",
                        color = NothingColors.TextSecondary,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.fillMaxWidth()) {
                        btnSwatches.forEach { argb ->
                            val sel = (customBtnArgb and 0x00FFFFFFL) == (argb and 0x00FFFFFFL)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(argb))
                                    .border(if (sel) 2.2.dp else 1.dp, if (sel) NothingColors.White else NothingColors.Border, CircleShape)
                                    .clickable {
                                        NothingHaptics.tick()
                                        AppSettings.setCustomButtonArgb(argb)
                                    }
                            )
                        }
                    }
                    FullColorPalettePicker(
                        selectedAccentId = "custom",
                        currentArgb = customBtnArgb,
                        liveColor = Color(customBtnArgb),
                        onPickCustomArgb = { AppSettings.setCustomButtonArgb(it) },
                        onSelectPreset = {},
                        showPresets = false,
                        showThemeTargets = false
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(NothingColors.Surface)
                        .clickable {
                            NothingHaptics.tick()
                            AppSettings.setAccentIconsEnabled(!accentIconsOn)
                        }
                        .padding(horizontal = 11.dp, vertical = 9.dp)
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = "Перекрашивать все иконки",
                            color = NothingColors.White,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.5.sp
                        )
                        Text(
                            text = "Иконки навигации, плеера, карточек и меню",
                            color = NothingColors.TextMuted,
                            fontSize = 10.5.sp
                        )
                    }
                    IosSwitch(
                        checked = accentIconsOn,
                        onCheckedChange = {
                            NothingHaptics.tick()
                            AppSettings.setAccentIconsEnabled(it)
                        }
                    )
                }
            }
        }
    }
}
