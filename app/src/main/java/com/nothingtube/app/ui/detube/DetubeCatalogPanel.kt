package com.nothingtube.app.ui.detube

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nothingtube.app.data.NothingHaptics
import com.nothingtube.app.ui.components.CatalogEntry
import com.nothingtube.app.ui.theme.DetubePalette
import com.nothingtube.app.ui.theme.NothingColors

/**
 * The "Каталог" panel of the DETUBE+ dock: drops out under the dock from its right corner, with the
 * «Лента» tabs and the «Каталог» sections; a tap outside closes it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetubeCatalogPanel(
    visible: Boolean,
    feedTabs: List<CatalogEntry>,
    catalogSections: List<CatalogEntry>,
    selectedId: String,
    onDismiss: () -> Unit,
    onPick: (CatalogEntry) -> Unit
) {
    val light = NothingColors.isLightTheme
    val sheet = if (light) DetubePalette.SheetLight else DetubePalette.SheetDark
    val border = if (light) DetubePalette.BorderLight else DetubePalette.BorderDark
    val ink = if (light) DetubePalette.Ink else DetubePalette.Light
    val scrim by animateFloatAsState(if (visible) 1f else 0f, tween(200), label = "detubeCatalogScrim")
    Box(modifier = Modifier.fillMaxSize()) {
        if (scrim > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.32f * scrim))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() }
            )
        }
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(160)) + slideInVertically(tween(220)) { -it / 6 } +
                scaleIn(tween(240), initialScale = 0.88f, transformOrigin = TransformOrigin(1f, 0f)),
            exit = fadeOut(tween(120)) + slideOutVertically(tween(140)) { -it / 8 } + scaleOut(tween(140), targetScale = 0.94f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 76.dp, end = 12.dp)
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 300.dp)
                    .shadow(elevation = 18.dp, shape = RoundedCornerShape(26.dp), clip = false)
                    .clip(RoundedCornerShape(26.dp))
                    .background(sheet)
                    .border(1.dp, border, RoundedCornerShape(26.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                CatalogGroup(title = "Лента", entries = feedTabs, selectedId = selectedId, ink = ink, light = light) {
                    NothingHaptics.tick()
                    onPick(it)
                }
                if (catalogSections.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    CatalogGroup(title = "Каталог", entries = catalogSections, selectedId = selectedId, ink = ink, light = light) {
                        NothingHaptics.tick()
                        onPick(it)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CatalogGroup(
    title: String,
    entries: List<CatalogEntry>,
    selectedId: String,
    ink: Color,
    light: Boolean,
    onPick: (CatalogEntry) -> Unit
) {
    val accent = NothingColors.Red
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title.uppercase(),
            color = ink.copy(alpha = 0.55f),
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            letterSpacing = 0.6.sp,
            modifier = Modifier.padding(start = 6.dp, top = 4.dp, bottom = 8.dp)
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            entries.forEach { entry ->
                val selected = entry.id == selectedId
                val bg = when {
                    selected -> accent
                    light -> Color.White
                    else -> Color(0xFF242427)
                }
                val fg = when {
                    selected -> Color.White
                    else -> ink
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(bg)
                        .clickable { onPick(entry) }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = entry.icon,
                        contentDescription = null,
                        tint = if (selected) Color.White else accent,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = entry.title,
                        color = fg,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
