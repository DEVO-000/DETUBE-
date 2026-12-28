package com.nothingtube.app.ui.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.nothingtube.app.data.VideoCardItem
import com.nothingtube.app.ui.theme.NothingColors
import com.nothingtube.app.ui.theme.tvClickable
import kotlinx.coroutines.delay

@Composable
internal fun PlayerEndOverlay(
    nextVideo: VideoCardItem?,
    recommendations: List<VideoCardItem>,
    autoplayCountdownActive: Boolean,
    isFullscreen: Boolean,
    isTvMode: Boolean,
    onPlayNext: () -> Unit,
    onCancelCountdown: () -> Unit,
    onSelectVideo: (VideoCardItem) -> Unit,
    onReplay: () -> Unit,
    onDismiss: () -> Unit
) {
    val primaryFocus = remember { FocusRequester() }
    var secondsLeft by remember(nextVideo?.url, autoplayCountdownActive) { mutableIntStateOf(5) }

    LaunchedEffect(autoplayCountdownActive, nextVideo?.url) {
        if (!autoplayCountdownActive || nextVideo == null) return@LaunchedEffect
        secondsLeft = 5
        while (secondsLeft > 0) {
            delay(1_000L)
            secondsLeft -= 1
        }
        onPlayNext()
    }

    LaunchedEffect(autoplayCountdownActive, nextVideo?.url, isTvMode) {
        if (isTvMode) {
            delay(90L)
            try { primaryFocus.requestFocus() } catch (_: Throwable) {}
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xDE08090D))
            .padding(horizontal = if (isFullscreen || isTvMode) 28.dp else 12.dp, vertical = if (isFullscreen || isTvMode) 18.dp else 10.dp)
    ) {
        if (autoplayCountdownActive && nextVideo != null) {
            Column(
                verticalArrangement = Arrangement.spacedBy(if (isFullscreen || isTvMode) 14.dp else 8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = if (isTvMode) 620.dp else 480.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Видео начнётся через $secondsLeft",
                        color = Color(0xFFE4E6EE),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = if (isFullscreen || isTvMode) 14.sp else 12.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .background(Color(0xCC222530), CircleShape)
                                .tvClickable(shape = CircleShape, scaleOnFocus = 1.06f, accentColor = Color.White, onClick = onReplay)
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Повторить", tint = Color.White, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Повторить", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(28.dp)
                                .background(Color(0xCC222530), CircleShape)
                                .tvClickable(shape = CircleShape, scaleOnFocus = 1.08f, accentColor = Color.White, onClick = onCancelCountdown)
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Отмена", tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .width(if (isFullscreen || isTvMode) 210.dp else 132.dp)
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF1A1D26))
                    ) {
                        if (!nextVideo.thumbnailUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = nextVideo.thumbnailUrl,
                                contentDescription = nextVideo.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        if (nextVideo.durationText.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(6.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(Color(0xD80A0B0F))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = nextVideo.durationText,
                                    color = Color.White,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 10.sp
                                )
                            }
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = nextVideo.title,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = if (isFullscreen || isTvMode) 15.sp else 12.5.sp,
                            lineHeight = if (isFullscreen || isTvMode) 20.sp else 16.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = nextVideo.channel,
                            color = Color(0xFFB5B9C7),
                            fontSize = if (isFullscreen || isTvMode) 13.sp else 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .background(Color(0xFF262934), CircleShape)
                            .tvClickable(shape = CircleShape, scaleOnFocus = 1.04f, accentColor = Color.White, onClick = onCancelCountdown)
                            .padding(vertical = if (isFullscreen || isTvMode) 10.dp else 7.dp)
                    ) {
                        Text("Отмена", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = if (isFullscreen || isTvMode) 13.5.sp else 12.sp)
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(primaryFocus)
                            .background(Color.White, CircleShape)
                            .tvClickable(shape = CircleShape, scaleOnFocus = 1.04f, accentColor = NothingColors.Red, onClick = onPlayNext)
                            .padding(vertical = if (isFullscreen || isTvMode) 10.dp else 7.dp)
                    ) {
                        Text("Воспроизвести", color = Color(0xFF0F0F0F), fontWeight = FontWeight.Bold, fontSize = if (isFullscreen || isTvMode) 13.5.sp else 12.sp)
                    }
                }
            }
        } else {
            val maxCards = if (isFullscreen || isTvMode) 4 else 2
            val shown = remember(recommendations, maxCards) { recommendations.take(maxCards) }
            Column(
                verticalArrangement = Arrangement.spacedBy(if (isFullscreen || isTvMode) 12.dp else 8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = if (isTvMode) 760.dp else 560.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (shown.isNotEmpty()) "Рекомендуемые видео" else "Видео завершено",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = if (isFullscreen || isTvMode) 15.sp else 12.5.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .then(if (shown.isEmpty()) Modifier.focusRequester(primaryFocus) else Modifier)
                                .background(NothingColors.Red, CircleShape)
                                .tvClickable(shape = CircleShape, scaleOnFocus = 1.06f, accentColor = Color.White, onClick = onReplay)
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Повторить", tint = Color.White, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Повторить", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp)
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(28.dp)
                                .background(Color(0xCC222530), CircleShape)
                                .tvClickable(shape = CircleShape, scaleOnFocus = 1.08f, accentColor = Color.White, onClick = onDismiss)
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Скрыть", tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                if (shown.isNotEmpty()) {
                    val rows = if (isFullscreen || isTvMode) shown.chunked(2) else listOf(shown)
                    rows.forEachIndexed { rowIdx, rowItems ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            rowItems.forEachIndexed { colIdx, card ->
                                val isFirst = rowIdx == 0 && colIdx == 0
                                EndRecTile(
                                    video = card,
                                    compact = !isFullscreen && !isTvMode,
                                    modifier = Modifier
                                        .weight(1f)
                                        .then(if (isFirst) Modifier.focusRequester(primaryFocus) else Modifier),
                                    onClick = { onSelectVideo(card) }
                                )
                            }
                            if (rowItems.size == 1 && (isFullscreen || isTvMode)) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EndRecTile(
    video: VideoCardItem,
    compact: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFF181A22),
        border = BorderStroke(0.75.dp, Color(0x28FFFFFF)),
        modifier = modifier.tvClickable(shape = RoundedCornerShape(10.dp), scaleOnFocus = 1.05f, borderWidth = 2.4.dp, accentColor = Color.White, onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
        ) {
            if (!video.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = video.thumbnailUrl,
                    contentDescription = video.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color(0x22000000),
                            0.45f to Color(0x40000000),
                            1f to Color(0xE6050609)
                        )
                    )
            )
            if (video.durationText.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xCC0A0B0F))
                        .padding(horizontal = 5.dp, vertical = 1.5.dp)
                ) {
                    Text(video.durationText, color = Color.White, fontFamily = FontFamily.Monospace, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(horizontal = 7.dp, vertical = 5.dp)
            ) {
                Text(
                    text = video.title,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = if (compact) 10.5.sp else 12.sp,
                    lineHeight = if (compact) 13.sp else 15.sp,
                    maxLines = if (compact) 1 else 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = video.channel,
                    color = Color(0xFFC5C9D6),
                    fontSize = if (compact) 9.5.sp else 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
