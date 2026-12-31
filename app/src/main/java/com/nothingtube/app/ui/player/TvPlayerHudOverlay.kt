package com.nothingtube.app.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nothingtube.app.data.SponsorSegment
import com.nothingtube.app.data.SubtitleOption
import com.nothingtube.app.data.VideoCardItem
import com.nothingtube.app.data.YouTubeRepository
import com.nothingtube.app.ui.components.NothingWatchedVideoCard
import com.nothingtube.app.ui.theme.NothingColors
import com.nothingtube.app.ui.theme.tvClickable
import kotlinx.coroutines.delay

@Composable
internal fun TvPlayerHudOverlay(
    visible: Boolean,
    title: String,
    channel: String,
    qualityBadge: String,
    rateLabel: String,
    captionsLabel: String,
    audioLabel: String,
    isPlaying: Boolean,
    isBuffering: Boolean,
    isMuted: Boolean,
    canGoPrevious: Boolean,
    canGoNext: Boolean,
    currentSec: Float,
    durationSec: Float,
    bufferedSec: Float,
    sponsorSegments: List<SponsorSegment>,
    seekBadgeText: String?,
    onPlayPause: () -> Unit,
    onSeekBy: (Float) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onOpenQuality: () -> Unit,
    onOpenSpeed: () -> Unit,
    onOpenSubtitles: () -> Unit,
    onToggleRuDub: () -> Unit,
    onToggleMute: () -> Unit,
    onOpenRelated: () -> Unit,
    onCloseVideo: () -> Unit
) {
    val prevFocus = remember { FocusRequester() }
    val rewFocus = remember { FocusRequester() }
    val playBtnFocus = remember { FocusRequester() }
    val fwdFocus = remember { FocusRequester() }
    val nextFocus = remember { FocusRequester() }
    val chipQualFocus = remember { FocusRequester() }
    val chipSpeedFocus = remember { FocusRequester() }
    val chipSubsFocus = remember { FocusRequester() }
    val chipAudioFocus = remember { FocusRequester() }
    val chipMuteFocus = remember { FocusRequester() }
    val chipRelFocus = remember { FocusRequester() }
    val chipCloseFocus = remember { FocusRequester() }

    LaunchedEffect(visible) {
        if (visible) {
            delay(70L)
            try { playBtnFocus.requestFocus() } catch (_: Throwable) {}
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (isBuffering && !visible) {
            CircularProgressIndicator(
                color = NothingColors.Red,
                strokeWidth = 3.dp,
                modifier = Modifier.align(Alignment.Center).size(44.dp)
            )
        }

        AnimatedVisibility(
            visible = !seekBadgeText.isNullOrBlank(),
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(180)),
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 28.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0xE00A0B0F))
                    .border(1.5.dp, NothingColors.Red, CircleShape)
                    .padding(horizontal = 18.dp, vertical = 8.dp)
            ) {
                Text(
                    text = seekBadgeText.orEmpty(),
                    color = Color.White,
                    fontFamily = NothingColors.MonoFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }
        }

        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(200)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color(0xCC06070B),
                            0.32f to Color(0x3806070B),
                            0.62f to Color(0x5A06070B),
                            1f to Color(0xEA06070B)
                        )
                    )
                    .padding(horizontal = 36.dp, vertical = 26.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.align(Alignment.TopStart).fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 18.dp)) {
                        Text(
                            text = title,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 21.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = channel,
                            color = Color(0xFFC2C6D4),
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0xAA161924))
                                .border(1.dp, Color(0x33FFFFFF), CircleShape)
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = qualityBadge,
                                color = Color.White,
                                fontFamily = NothingColors.MonoFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = YouTubeRepository.formatDuration(currentSec.toLong().coerceAtLeast(0L)),
                                color = Color.White,
                                fontFamily = NothingColors.MonoFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp
                            )
                            Text(
                                text = YouTubeRepository.formatDuration(durationSec.toLong().coerceAtLeast(0L)),
                                color = Color(0xFFB5B9C7),
                                fontFamily = NothingColors.MonoFont,
                                fontSize = 13.5.sp
                            )
                        }
                        val safeDur = durationSec.coerceAtLeast(1f)
                        val frac = (currentSec / safeDur).coerceIn(0f, 1f)
                        val bufFrac = (bufferedSec / safeDur).coerceIn(0f, 1f)
                        Canvas(modifier = Modifier.fillMaxWidth().height(7.dp)) {
                            val w = size.width
                            val h = size.height
                            val r = CornerRadius(h / 2f, h / 2f)
                            drawRoundRect(Color(0x44FFFFFF), Offset.Zero, Size(w, h), r)
                            if (bufFrac > 0f) {
                                drawRoundRect(Color(0x66FFFFFF), Offset.Zero, Size(w * bufFrac, h), r)
                            }
                            for (seg in sponsorSegments) {
                                val s = (seg.startSec / safeDur).coerceIn(0f, 1f)
                                val e = (seg.endSec / safeDur).coerceIn(s, 1f)
                                drawRoundRect(Color(0xFF30D158), Offset(w * s, 0f), Size((w * (e - s)).coerceAtLeast(4f), h), r)
                            }
                            if (frac > 0f) {
                                drawRoundRect(NothingColors.Red, Offset.Zero, Size(w * frac, h), r)
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (canGoPrevious) {
                            TvCircleCtrlBtn(
                                icon = Icons.Rounded.SkipPrevious,
                                desc = "Предыдущее",
                                sizeDp = 46.dp,
                                iconDp = 24.dp,
                                modifier = Modifier
                                    .focusRequester(prevFocus)
                                    .focusProperties {
                                        up = prevFocus
                                        down = chipQualFocus
                                        left = prevFocus
                                        right = rewFocus
                                    },
                                onClick = onPrevious
                            )
                        }
                        TvCircleCtrlBtn(
                            icon = Icons.Rounded.Replay10,
                            desc = "-10 сек",
                            sizeDp = 48.dp,
                            iconDp = 26.dp,
                            modifier = Modifier
                                .focusRequester(rewFocus)
                                .focusProperties {
                                    up = rewFocus
                                    down = chipSpeedFocus
                                    left = if (canGoPrevious) prevFocus else rewFocus
                                    right = playBtnFocus
                                },
                            onClick = { onSeekBy(-10f) }
                        )
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(60.dp)
                                .focusRequester(playBtnFocus)
                                .focusProperties {
                                    up = playBtnFocus
                                    down = chipAudioFocus
                                    left = rewFocus
                                    right = fwdFocus
                                }
                                .background(NothingColors.Red, CircleShape)
                                .tvClickable(shape = CircleShape, scaleOnFocus = 1.12f, borderWidth = 3.dp, accentColor = Color.White, onClick = onPlayPause)
                        ) {
                            if (isBuffering) {
                                CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp, modifier = Modifier.size(26.dp))
                            } else {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlaying) "Пауза" else "Воспроизвести",
                                    tint = Color.White,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                        TvCircleCtrlBtn(
                            icon = Icons.Rounded.Forward10,
                            desc = "+10 сек",
                            sizeDp = 48.dp,
                            iconDp = 26.dp,
                            modifier = Modifier
                                .focusRequester(fwdFocus)
                                .focusProperties {
                                    up = fwdFocus
                                    down = chipMuteFocus
                                    left = playBtnFocus
                                    right = if (canGoNext) nextFocus else fwdFocus
                                },
                            onClick = { onSeekBy(10f) }
                        )
                        if (canGoNext) {
                            TvCircleCtrlBtn(
                                icon = Icons.Rounded.SkipNext,
                                desc = "Следующее",
                                sizeDp = 46.dp,
                                iconDp = 24.dp,
                                modifier = Modifier
                                    .focusRequester(nextFocus)
                                    .focusProperties {
                                        up = nextFocus
                                        down = chipRelFocus
                                        left = fwdFocus
                                        right = nextFocus
                                    },
                                onClick = onNext
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TvActionChip(
                            icon = Icons.Rounded.Tune,
                            label = qualityBadge,
                            modifier = Modifier.focusRequester(chipQualFocus).focusProperties {
                                up = if (canGoPrevious) prevFocus else rewFocus
                                down = chipQualFocus
                                left = chipQualFocus
                                right = chipSpeedFocus
                            },
                            onClick = onOpenQuality
                        )
                        TvActionChip(
                            icon = Icons.Rounded.Speed,
                            label = rateLabel,
                            modifier = Modifier.focusRequester(chipSpeedFocus).focusProperties {
                                up = rewFocus
                                down = chipSpeedFocus
                                left = chipQualFocus
                                right = chipSubsFocus
                            },
                            onClick = onOpenSpeed
                        )
                        TvActionChip(
                            icon = Icons.Rounded.ClosedCaption,
                            label = "Субт: $captionsLabel",
                            modifier = Modifier.focusRequester(chipSubsFocus).focusProperties {
                                up = playBtnFocus
                                down = chipSubsFocus
                                left = chipSpeedFocus
                                right = chipAudioFocus
                            },
                            onClick = onOpenSubtitles
                        )
                        TvActionChip(
                            icon = Icons.Rounded.VolumeUp,
                            label = audioLabel,
                            modifier = Modifier.focusRequester(chipAudioFocus).focusProperties {
                                up = playBtnFocus
                                down = chipAudioFocus
                                left = chipSubsFocus
                                right = chipMuteFocus
                            },
                            onClick = onToggleRuDub
                        )
                        TvActionChip(
                            icon = if (isMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                            label = if (isMuted) "Без звука" else "Звук",
                            modifier = Modifier.focusRequester(chipMuteFocus).focusProperties {
                                up = fwdFocus
                                down = chipMuteFocus
                                left = chipAudioFocus
                                right = chipRelFocus
                            },
                            onClick = onToggleMute
                        )
                        TvActionChip(
                            icon = Icons.Rounded.VideoLibrary,
                            label = "Похожие",
                            modifier = Modifier.focusRequester(chipRelFocus).focusProperties {
                                up = if (canGoNext) nextFocus else fwdFocus
                                down = chipRelFocus
                                left = chipMuteFocus
                                right = chipCloseFocus
                            },
                            onClick = onOpenRelated
                        )
                        TvActionChip(
                            icon = Icons.Rounded.Close,
                            label = "Закрыть",
                            modifier = Modifier.focusRequester(chipCloseFocus).focusProperties {
                                up = if (canGoNext) nextFocus else fwdFocus
                                down = chipCloseFocus
                                left = chipRelFocus
                                right = chipCloseFocus
                            },
                            onClick = onCloseVideo
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TvCircleCtrlBtn(
    icon: ImageVector,
    desc: String,
    sizeDp: Dp,
    iconDp: Dp,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(sizeDp)
            .background(Color(0xCC1A1D28), CircleShape)
            .border(1.dp, Color(0x33FFFFFF), CircleShape)
            .tvClickable(shape = CircleShape, scaleOnFocus = 1.12f, borderWidth = 2.5.dp, onClick = onClick)
    ) {
        Icon(icon, contentDescription = desc, tint = Color.White, modifier = Modifier.size(iconDp))
    }
}

@Composable
private fun TvActionChip(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .background(Color(0xCC171A24), CircleShape)
            .border(1.dp, Color(0x30FFFFFF), CircleShape)
            .tvClickable(shape = CircleShape, scaleOnFocus = 1.08f, borderWidth = 2.2.dp, onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 8.dp)
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
        Text(label, color = Color.White, fontWeight = FontWeight.Medium, fontSize = 12.5.sp, maxLines = 1)
    }
}

@Composable
internal fun TvPlayerSettingsModal(
    subPage: String,
    onSubPageChange: (String) -> Unit,
    usingExo: Boolean,
    qualityOptions: List<Pair<String, String>>,
    selectedQualityId: String,
    onSelectQuality: (String) -> Unit,
    selectedRate: Float,
    onSelectRate: (Float) -> Unit,
    captionsEnabled: Boolean,
    exoSubtitles: List<SubtitleOption>,
    selectedExoSubtitle: SubtitleOption?,
    onToggleWebCaptions: () -> Unit,
    onSelectExoSubtitle: (SubtitleOption?) -> Unit,
    onReloadStream: () -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler {
        if (subPage != "main") onSubPageChange("main") else onDismiss()
    }
    val speeds = remember { listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f) }
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(subPage) {
        delay(80L)
        try { firstFocus.requestFocus() } catch (_: Throwable) {}
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.fillMaxSize().background(Color(0xB8000000)).padding(24.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = NothingColors.Surface,
            border = BorderStroke(1.dp, NothingColors.Border),
            modifier = Modifier.fillMaxWidth().widthIn(max = 460.dp).heightIn(max = 480.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(20.dp).verticalScroll(rememberScrollState())
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = when (subPage) {
                            "quality" -> "КАЧЕСТВО ВИДЕО"
                            "speed" -> "СКОРОСТЬ"
                            "subtitles" -> "СУБТИТРЫ"
                            else -> "НАСТРОЙКИ ПЛЕЕРА"
                        },
                        color = NothingColors.White,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        letterSpacing = 1.2.sp
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(34.dp)
                            .background(NothingColors.SurfaceElevated, CircleShape)
                            .tvClickable(shape = CircleShape, scaleOnFocus = 1.08f, onClick = onDismiss)
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Закрыть", tint = NothingColors.White, modifier = Modifier.size(18.dp))
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                when (subPage) {
                    "quality" -> {
                        qualityOptions.forEachIndexed { idx, (id, lbl) ->
                            TvModalRow(
                                label = lbl,
                                selected = id == selectedQualityId,
                                modifier = if (idx == 0) Modifier.focusRequester(firstFocus) else Modifier
                            ) { onSelectQuality(id) }
                        }
                    }
                    "speed" -> {
                        speeds.forEachIndexed { idx, sp ->
                            TvModalRow(
                                label = if (sp == 1f) "Обычная (1x)" else "${sp}x",
                                selected = selectedRate == sp,
                                modifier = if (idx == 0) Modifier.focusRequester(firstFocus) else Modifier
                            ) { onSelectRate(sp) }
                        }
                    }
                    "subtitles" -> {
                        if (!usingExo) {
                            TvModalRow("Выкл", !captionsEnabled, Modifier.focusRequester(firstFocus)) {
                                if (captionsEnabled) onToggleWebCaptions() else onDismiss()
                            }
                            TvModalRow("Вкл", captionsEnabled) {
                                if (!captionsEnabled) onToggleWebCaptions() else onDismiss()
                            }
                        } else {
                            TvModalRow("Выкл", selectedExoSubtitle == null, Modifier.focusRequester(firstFocus)) {
                                onSelectExoSubtitle(null)
                            }
                            exoSubtitles.forEach { sub ->
                                TvModalRow(sub.label, selectedExoSubtitle?.url == sub.url) {
                                    onSelectExoSubtitle(sub)
                                }
                            }
                        }
                    }
                    else -> {
                        TvModalRow("Качество видео", false, Modifier.focusRequester(firstFocus)) { onSubPageChange("quality") }
                        TvModalRow("Скорость воспроизведения", false) { onSubPageChange("speed") }
                        TvModalRow("Субтитры", false) { onSubPageChange("subtitles") }
                        TvModalRow("Перезагрузить поток", false) { onReloadStream() }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvModalRow(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
            .fillMaxWidth()
            .background(if (selected) NothingColors.Red.copy(alpha = 0.22f) else NothingColors.SurfaceElevated, RoundedCornerShape(14.dp))
            .tvClickable(shape = RoundedCornerShape(14.dp), scaleOnFocus = 1.03f, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp)
    ) {
        Text(
            text = label,
            color = if (selected) NothingColors.Red else NothingColors.White,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            fontSize = 15.sp
        )
        if (selected) {
            Icon(Icons.Rounded.Check, contentDescription = null, tint = NothingColors.Red, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
internal fun TvRelatedVideosDrawer(
    items: List<VideoCardItem>,
    onSelect: (VideoCardItem) -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)
    val firstCardFocus = remember { FocusRequester() }
    LaunchedEffect(items.isNotEmpty()) {
        if (items.isNotEmpty()) {
            delay(90L)
            try { firstCardFocus.requestFocus() } catch (_: Throwable) {}
        }
    }
    Box(
        contentAlignment = Alignment.BottomCenter,
        modifier = Modifier.fillMaxSize().background(Color(0xB8000000)).padding(24.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = NothingColors.Surface,
            border = BorderStroke(1.dp, NothingColors.Border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(18.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "ПОХОЖИЕ ВИДЕО",
                        color = NothingColors.White,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        letterSpacing = 1.2.sp
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(34.dp)
                            .background(NothingColors.SurfaceElevated, CircleShape)
                            .tvClickable(shape = CircleShape, scaleOnFocus = 1.08f, onClick = onDismiss)
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Закрыть", tint = NothingColors.White, modifier = Modifier.size(18.dp))
                    }
                }
                if (items.isEmpty()) {
                    Text("Рекомендации загружаются...", color = NothingColors.TextSecondary, fontSize = 14.sp)
                } else {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        itemsIndexed(items.take(18), key = { _, it -> it.id }) { idx, item ->
                            Box(modifier = Modifier.width(268.dp).then(if (idx == 0) Modifier.focusRequester(firstCardFocus) else Modifier)) {
                                NothingWatchedVideoCard(
                                    title = item.title,
                                    channel = item.channel,
                                    meta = item.metaText,
                                    duration = item.durationText,
                                    thumbnailUrl = item.thumbnailUrl,
                                    avatarUrl = item.avatarUrl,
                                    isLive = item.isLive,
                                    watchProgress = 0f,
                                    videoUrl = item.url,
                                    onClick = { onSelect(item) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
