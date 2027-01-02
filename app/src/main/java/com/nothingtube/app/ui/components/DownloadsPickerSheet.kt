package com.nothingtube.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.nothingtube.app.data.SavedVideoFile
import com.nothingtube.app.data.VideoDownloadManager
import com.nothingtube.app.data.YouTubeRepository
import com.nothingtube.app.ui.theme.NothingColors
import java.io.File

/**
 * Bottom sheet with the videos that are already downloaded ("Скачанные видео").
 * Tapping a row plays the file; the trash icon removes it.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun DownloadsPickerSheet(
    files: List<SavedVideoFile>,
    onDismiss: () -> Unit,
    onSelect: (SavedVideoFile) -> Unit,
    onDelete: ((SavedVideoFile) -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isLight = NothingColors.isLightTheme
    val detube = NothingColors.detubeDesign
    val container = if (detube) (if (isLight) com.nothingtube.app.ui.theme.DetubePalette.SheetLight else com.nothingtube.app.ui.theme.DetubePalette.SheetDark)
        else if (isLight) Color(0xFFF7F7F5) else Color(0xFF141518)
    val rowBg = NothingColors.Surface

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = container,
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 12.dp, top = 4.dp, bottom = 10.dp)
            ) {
                if (detube) {
                    com.nothingtube.app.ui.detube.DetubeKnot(size = 30.dp, tint = NothingColors.TextPrimary)
                } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(NothingColors.Red.copy(alpha = 0.16f))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        tint = NothingColors.Red,
                        modifier = Modifier.size(19.dp)
                    )
                }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Скачанные видео",
                        color = NothingColors.TextPrimary,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 18.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (files.isEmpty()) "Офлайн-библиотека пуста" else "Доступно офлайн: ${files.size}",
                        color = NothingColors.TextSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onDismiss)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Закрыть",
                        tint = NothingColors.TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (files.isEmpty()) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 36.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(if (isLight) Color(0xFFECECEA) else Color(0xFF232529))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            tint = NothingColors.TextSecondary,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Здесь появятся скачанные видео",
                        color = NothingColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Нажмите «Скачать» под любым видео, чтобы смотреть его офлайн без интернета.",
                        color = NothingColors.TextSecondary,
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 520.dp)
                ) {
                    items(files, key = { it.path }) { file ->
                        DownloadedVideoRow(
                            file = file,
                            rowBg = rowBg,
                            onClick = { onSelect(file) },
                            onDelete = onDelete?.let { cb -> { cb(file) } }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadedVideoRow(
    file: SavedVideoFile,
    rowBg: Color,
    onClick: () -> Unit,
    onDelete: (() -> Unit)?
) {
    val meta = remember(file.path) { VideoDownloadManager.getOfflineMeta(file.path) }
    val isAudio = file.path.endsWith(".m4a", ignoreCase = true)
    val posSec = remember(file.path) { VideoDownloadManager.getOfflinePositionSec(file.path) }
    val durSec = meta?.durationSec ?: 0f
    val frac = if (durSec > 1f) (posSec / durSec).coerceIn(0f, 1f) else 0f
    val title = meta?.title?.takeIf { it.isNotBlank() } ?: file.name
    val subtitle = buildString {
        append(if (isAudio) "Аудио" else "Видео")
        append("  •  ")
        append(file.sizeText)
        append("  •  ")
        append(file.dateText)
        if (posSec >= 2f) {
            append("  •  с ${YouTubeRepository.formatDuration(posSec.toLong())}")
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(rowBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(width = 96.dp, height = 56.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (NothingColors.isLightTheme) Color(0xFFECECEA) else Color(0xFF26282C))
        ) {
            val thumb = meta?.thumbnailUrl
            if (!thumb.isNullOrBlank() && File(file.path).exists()) {
                AsyncImage(
                    model = thumb,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (isAudio) {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = Color(0xFF30D158),
                    modifier = Modifier.size(26.dp)
                )
            } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Color(0xB3000000))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = NothingColors.TextPrimary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.5.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = subtitle,
                color = NothingColors.TextSecondary,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (frac > 0.01f) {
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { frac },
                    color = NothingColors.Red,
                    trackColor = NothingColors.SurfaceElevated,
                    strokeCap = StrokeCap.Round,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(CircleShape)
                )
            }
        }
        if (onDelete != null) {
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .border(1.dp, NothingColors.Border, CircleShape)
                    .clickable(onClick = onDelete)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = "Удалить",
                    tint = NothingColors.Red,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
