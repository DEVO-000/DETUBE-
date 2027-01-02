package com.nothingtube.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nothingtube.app.ui.theme.NothingColors

/** One entry of the "Каталог" sheet: a feed tab or a catalog section. */
data class CatalogEntry(
    val id: String,
    val title: String,
    val icon: ImageVector
)

/**
 * "Каталог" sheet of the top dock: «Лента» (feed tabs) and «Каталог» (sections).
 * Picking an entry switches the feed to it.
 */
@OptIn(ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun CatalogSheet(
    feedTabs: List<CatalogEntry>,
    catalogSections: List<CatalogEntry>,
    selectedId: String,
    onDismiss: () -> Unit,
    onPick: (CatalogEntry) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isLight = NothingColors.isLightTheme
    val container = if (isLight) Color(0xFFF7F7F5) else Color(0xFF141518)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = container,
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 12.dp, top = 4.dp, bottom = 12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Каталог",
                        color = NothingColors.TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        maxLines = 1
                    )
                    Text(
                        text = "Разделы ленты и каталога",
                        color = NothingColors.TextSecondary,
                        fontSize = 12.sp,
                        maxLines = 1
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

            CatalogSection(title = "Лента", entries = feedTabs, selectedId = selectedId, onPick = onPick)
            if (catalogSections.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                CatalogSection(title = "Каталог", entries = catalogSections, selectedId = selectedId, onPick = onPick)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CatalogSection(
    title: String,
    entries: List<CatalogEntry>,
    selectedId: String,
    onPick: (CatalogEntry) -> Unit
) {
    val isLight = NothingColors.isLightTheme
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Text(
            text = title.uppercase(),
            color = NothingColors.TextMuted,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            entries.forEach { entry ->
                val selected = entry.id == selectedId
                val bg = when {
                    selected && isLight -> Color(0xFF0F0F0F)
                    selected -> NothingColors.Red
                    isLight -> Color.White
                    else -> Color(0xFF1C1D20)
                }
                val fg = when {
                    selected -> Color.White
                    isLight -> Color(0xFF1C1D20)
                    else -> Color(0xFFE6E7EB)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(bg)
                        .clickable { onPick(entry) }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = entry.icon,
                        contentDescription = null,
                        tint = if (selected) Color.White else NothingColors.Red,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = entry.title,
                        color = fg,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        fontSize = 13.5.sp,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
