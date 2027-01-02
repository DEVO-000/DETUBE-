package com.nothingtube.app.ui.detube

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.nothingtube.app.data.AppUpdater
import com.nothingtube.app.data.NothingHaptics
import com.nothingtube.app.ui.theme.DetubePalette
import com.nothingtube.app.ui.theme.NothingColors
import kotlin.random.Random

/**
 * "Вышло обновление" card in the DETUBE+ design: a dark starry header with the wordmark and the version,
 * the changelog as a ✓ list, and the pill buttons «Обновить» / «Позже».
 */
@Composable
fun DetubeUpdateDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val uiState by AppUpdater.state.collectAsState()
    val release = uiState.availableRelease ?: return
    val currentVer = remember { AppUpdater.getCurrentVersionName(context) }
    val hasDownloaded = !uiState.downloadedApkPath.isNullOrBlank()
    val light = NothingColors.isLightTheme
    val cardBg = if (light) Color.White else Color(0xFF161618)
    val ink = if (light) DetubePalette.Ink else DetubePalette.Light
    val space = Color(0xFF010208)
    val stars = remember { List(70) { Triple(Random.nextFloat(), Random.nextFloat(), 0.6f + Random.nextFloat() * 1.6f) } }
    val accent = NothingColors.Red

    Dialog(
        onDismissRequest = { if (!uiState.isDownloading) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 20.dp)
                .shadow(elevation = 28.dp, shape = RoundedCornerShape(34.dp), clip = false)
                .clip(RoundedCornerShape(34.dp))
                .background(cardBg)
                .padding(8.dp)
        ) {
            // --- starry header ---
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(27.dp))
                    .background(space)
            ) {
                Canvas(modifier = Modifier.fillMaxWidth().height(190.dp)) {
                    stars.forEach { (x, y, r) ->
                        drawCircle(color = Color.White.copy(alpha = 0.55f + 0.4f * (r - 0.6f) / 1.6f), radius = r, center = Offset(x * size.width, y * size.height))
                    }
                    drawRect(
                        brush = Brush.verticalGradient(
                            listOf(Color(0xFF01030A).copy(alpha = 0.45f), Color(0xFF01030A).copy(alpha = 0.18f), Color(0xFF01030A).copy(alpha = 0.05f), Color.Black.copy(alpha = 0.18f))
                        )
                    )
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 44.dp)
                ) {
                    DetubeWordmark(height = 26.dp, tint = Color.White)
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Вышло обновление",
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 24.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = buildString {
                                append(release.tagName.removePrefix("v"))
                                append("  •  v$currentVer → ${release.tagName}")
                                val sizeTxt = AppUpdater.formatMb(release.apkSizeBytes)
                                if (sizeTxt.isNotBlank()) append(" • $sizeTxt")
                            },
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.5.sp
                        )
                    }
                }
            }

            // --- changelog ---
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp, start = 18.dp, end = 18.dp)
                    .heightIn(min = 60.dp, max = 240.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                val lines = release.changelog.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith(">") && !it.startsWith("SHA-256") }
                if (lines.isEmpty()) {
                    CheckRow(text = "Новая версия DETUBE+ готова к установке", ink = ink, light = light)
                } else {
                    lines.forEach { raw ->
                        when {
                            raw.startsWith("#") -> {
                                Text(
                                    text = raw.trimStart('#').trim(),
                                    color = ink,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 16.sp,
                                    modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
                                )
                            }
                            raw.startsWith("- ") || raw.startsWith("* ") || raw.startsWith("• ") -> CheckRow(
                                text = raw.drop(2).replace("**", "").trim(),
                                ink = ink,
                                light = light
                            )
                            else -> Text(
                                text = raw.replace("**", ""),
                                color = ink.copy(alpha = 0.72f),
                                fontSize = 14.sp,
                                lineHeight = 19.sp,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            if (uiState.isDownloading) {
                Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
                    val pct = (uiState.downloadProgress * 100f).toInt().coerceIn(0, 100)
                    val doneTxt = AppUpdater.formatMb(uiState.downloadedBytes)
                    val totTxt = AppUpdater.formatMb(uiState.totalBytes)
                    Text(
                        text = "Скачивание $pct%" + if (totTxt.isNotBlank()) "  •  $doneTxt / $totTxt" else "",
                        color = ink.copy(alpha = 0.7f),
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { uiState.downloadProgress.coerceIn(0f, 1f) },
                        color = accent,
                        trackColor = if (light) Color(0xFFEDEDEF) else Color(0xFF26262A),
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape)
                    )
                }
            }
            if (uiState.needsInstallPermission) {
                Text(
                    text = "Включите «Разрешить установку из этого источника» для DETUBE+, затем вернитесь и нажмите «Установить».",
                    color = Color(0xFFE0A100),
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                )
            }
            if (uiState.errorMessage != null) {
                Text(
                    text = uiState.errorMessage ?: "",
                    color = accent,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                )
            }

            // --- buttons ---
            Column(modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp)) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .clip(CircleShape)
                        .background(if (light) Color.Black else Color.White)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                            NothingHaptics.tap()
                            if (uiState.isDownloading) {
                                AppUpdater.cancelDownload()
                            } else if (hasDownloaded) {
                                AppUpdater.installDownloadedApk(context)
                            } else {
                                AppUpdater.startDownloadAndInstall(context)
                            }
                        }
                        .padding(horizontal = 36.dp, vertical = 13.dp)
                ) {
                    Text(
                        text = if (uiState.isDownloading) "Отменить" else if (hasDownloaded) "Установить" else "Обновить",
                        color = if (light) Color.White else Color.Black,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .clip(CircleShape)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                            if (!uiState.isDownloading) onDismiss()
                        }
                        .padding(horizontal = 24.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = "Позже",
                        color = ink.copy(alpha = 0.5f),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun CheckRow(text: String, ink: Color, light: Boolean) {
    Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(vertical = 6.dp)) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(if (light) Color(0xFFF1F1F3) else Color(0xFF242427))
        ) {
            Text(text = "✓", color = ink, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(text = text, color = ink, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 3.dp))
    }
}

