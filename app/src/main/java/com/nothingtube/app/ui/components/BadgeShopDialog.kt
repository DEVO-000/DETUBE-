package com.nothingtube.app.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.nothingtube.app.data.AppSettings
import com.nothingtube.app.data.AutoTranslateManager.uiText
import com.nothingtube.app.data.DevModeManager
import com.nothingtube.app.data.NetworkClient
import com.nothingtube.app.data.NothingHaptics
import com.nothingtube.app.data.SocialFriendsManager
import com.nothingtube.app.data.YouTubeAuthManager
import com.nothingtube.app.ui.theme.NothingColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject

private data class ShopBadgeTier(
    val id: String,
    val spec: String,
    val titleRu: String,
    val titleEn: String,
    val descRu: String,
    val descEn: String
)

@Composable
fun BadgeShopDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val isLight = NothingColors.isLightTheme
    val accentBtns by AppSettings.accentButtonsEnabled.collectAsState()
    val liveAccent = rememberLiquidGlassAccentColor()
    val myCode by SocialFriendsManager.myFriendCode.collectAsState()
    val activeAcc by YouTubeAuthManager.activeAccount.collectAsState()
    val aclList by DevModeManager.userAcl.collectAsState()
    val devUnlocked by DevModeManager.isUnlocked.collectAsState()
    val savedBot by AppSettings.badgeBotUsername.collectAsState()

    var cloudBotName by remember { mutableStateOf("") }
    var selectedTierId by remember { mutableStateOf("pro") }
    var codeInput by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var statusErr by remember { mutableStateOf(false) }
    var showBotConfig by remember { mutableStateOf(false) }
    var botEditDraft by remember(savedBot) { mutableStateOf(savedBot) }

    val effectiveBot = cloudBotName.ifBlank { savedBot }.removePrefix("@").ifBlank { "NothingTubeBadgeBot" }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            try {
                val req = Request.Builder()
                    .url("https://nothingtube-sync-default-rtdb.europe-west1.firebasedatabase.app/rooms/NT_SHOP_CONFIG.json")
                    .header("Accept", "application/json")
                    .get()
                    .build()
                NetworkClient.probeHttpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string()?.trim().orEmpty()
                    if (resp.isSuccessful && raw.startsWith("{")) {
                        val b = JSONObject(raw).optString("botUsername", "").trim().removePrefix("@")
                        if (b.isNotBlank()) cloudBotName = b
                    }
                }
            } catch (_: Throwable) {
            }
        }
    }

    val tiers = remember {
        listOf(
            ShopBadgeTier("pro", "PRO|#C084FC", "PRO", "PRO", "Фиолетовый знак в комментариях и чатах", "Violet badge in comments & chats"),
            ShopBadgeTier("vip", "VIP|#F5C451", "VIP", "VIP", "Золотая корона + приоритет в бете", "Gold crown + beta priority"),
            ShopBadgeTier("verified", "VERIFIED|#34D399", "Верификация", "Verified", "Изумрудная галочка подтверждённого профиля", "Emerald verified checkmark"),
            ShopBadgeTier("supporter", "SUPPORTER|#38BDF8", "Спонсор", "Supporter", "Значок поддержки разработки NothingTube", "Support NothingTube development")
        )
    }

    val currentBadge = remember(activeAcc, myCode, aclList, devUnlocked) {
        activeAcc?.handle?.let { DevModeManager.resolveCustomBadgeForAuthor(it) }
            ?: activeAcc?.name?.let { DevModeManager.resolveCustomBadgeForAuthor(it) }
            ?: myCode.takeIf { it.length == 6 }?.let { DevModeManager.resolveCustomBadgeForAuthor("USR$it") }
            ?: if (devUnlocked) "dev" else "nt"
    }

    val cardBg = if (isLight) Color.White else Color(0xFF1C1D20)
    val wellBg = if (isLight) Color(0xFFE9E9E6) else Color(0xFF2B2D31)
    val primaryFg = if (isLight) Color(0xFF121316) else Color(0xFFF3F4F6)
    val secondaryFg = if (isLight) Color(0xFF5D6068) else Color(0xFF9B9EA6)
    val ctaBg = when {
        accentBtns -> liveAccent
        isLight -> Color(0xFF141518)
        else -> Color.White
    }
    val ctaFg = when {
        accentBtns -> if (liveAccent.luminance() > 0.62f) Color(0xFF121316) else Color.White
        isLight -> Color.White
        else -> Color(0xFF121316)
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = cardBg,
            border = if (isLight) BorderStroke(0.6.dp, Color(0xFFE6E6E2)) else null,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = uiText("Бейджи и верификация", "Badges & Verification"),
                            color = primaryFg,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                        Text(
                            text = uiText("Оформление через Telegram-бота @$effectiveBot", "Verified via Telegram bot @$effectiveBot"),
                            color = secondaryFg,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (devUnlocked) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(wellBg)
                                    .clickable { showBotConfig = !showBotConfig }
                            ) {
                                Icon(Icons.Rounded.Settings, contentDescription = "Бот", tint = primaryFg, modifier = Modifier.size(17.dp))
                            }
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(wellBg)
                                .clickable(onClick = onDismiss)
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Закрыть", tint = primaryFg, modifier = Modifier.size(18.dp))
                        }
                    }
                }

                if (showBotConfig && devUnlocked) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = botEditDraft,
                            onValueChange = { botEditDraft = it.take(40) },
                            placeholder = { Text("username бота без @", color = secondaryFg, fontSize = 12.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = wellBg,
                                unfocusedContainerColor = wellBg,
                                focusedBorderColor = primaryFg,
                                unfocusedBorderColor = Color.Transparent,
                                focusedTextColor = primaryFg,
                                unfocusedTextColor = primaryFg
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(ctaBg)
                                .clickable {
                                    AppSettings.setBadgeBotUsername(botEditDraft)
                                    cloudBotName = ""
                                    showBotConfig = false
                                    GlassToastManager.show("Бот @${AppSettings.badgeBotUsername.value} сохранён")
                                }
                                .padding(horizontal = 14.dp, vertical = 14.dp)
                        ) {
                            Text("OK", color = ctaFg, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(wellBg)
                        .padding(horizontal = 13.dp, vertical = 10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(uiText("Сейчас:", "Active:"), color = secondaryFg, fontSize = 12.sp)
                        PremiumCommentBadge(badgeSpec = currentBadge)
                    }
                    if (myCode.length == 6) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(cardBg)
                                .clickable {
                                    clipboard.setText(AnnotatedString(myCode))
                                    NothingHaptics.confirm()
                                    GlassToastManager.show("ID $myCode скопирован")
                                }
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Text("ID $myCode", color = primaryFg, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 10.5.sp)
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = secondaryFg, modifier = Modifier.size(12.dp))
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    tiers.forEach { tier ->
                        val sel = selectedTierId == tier.id
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(wellBg)
                                .border(if (sel) 1.5.dp else 0.dp, if (sel) ctaBg else Color.Transparent, RoundedCornerShape(16.dp))
                                .clickable {
                                    NothingHaptics.tick()
                                    selectedTierId = tier.id
                                }
                                .padding(horizontal = 13.dp, vertical = 11.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                PremiumCommentBadge(badgeSpec = tier.spec)
                                Text(
                                    text = uiText(tier.descRu, tier.descEn),
                                    color = secondaryFg,
                                    fontSize = 11.5.sp,
                                    maxLines = 2
                                )
                            }
                            if (sel) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.size(22.dp).clip(CircleShape).background(ctaBg)
                                ) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, tint = ctaFg, modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(ctaBg)
                        .clickable {
                            NothingHaptics.confirm()
                            val codePart = myCode.ifBlank { "GUEST" }
                            val tgUrl = "https://t.me/$effectiveBot?start=badge_${selectedTierId}_${codePart}"
                            try {
                                val i = Intent(Intent.ACTION_VIEW, Uri.parse(tgUrl)).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                                context.startActivity(i)
                            } catch (_: Throwable) {
                                GlassToastManager.show(uiText("Установи Telegram для перехода к боту", "Install Telegram to open the bot"), isError = true)
                            }
                        }
                        .padding(vertical = 12.dp)
                ) {
                    Icon(Icons.Rounded.Send, contentDescription = null, tint = ctaFg, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = uiText("Перейти в Telegram-бот", "Open Telegram Bot"),
                        color = ctaFg,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp
                    )
                }

                Text(
                    text = uiText("Уже оплатили? Введите код от бота или обновите статус:", "Already purchased? Paste bot code or check status:"),
                    color = secondaryFg,
                    fontSize = 11.5.sp
                )

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = codeInput,
                        onValueChange = { codeInput = it.take(120); statusMsg = null },
                        placeholder = { Text(uiText("Код активации от бота...", "Bot activation code..."), color = secondaryFg, fontSize = 12.5.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = wellBg,
                            unfocusedContainerColor = wellBg,
                            focusedBorderColor = ctaBg,
                            unfocusedBorderColor = Color.Transparent,
                            focusedTextColor = primaryFg,
                            unfocusedTextColor = primaryFg
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (codeInput.isNotBlank() && !busy) ctaBg else wellBg)
                            .clickable(enabled = codeInput.isNotBlank() && !busy) {
                                busy = true
                                statusMsg = null
                                scope.launch {
                                    val cleanCode = DevModeManager.extractInviteCode(codeInput) ?: codeInput.trim()
                                    val res = DevModeManager.redeemInviteCode(context, cleanCode)
                                    res.onSuccess {
                                        NothingHaptics.confirm()
                                        codeInput = ""
                                        statusErr = false
                                        statusMsg = uiText("Бейдж активирован для ${it.targetName}!", "Badge activated for ${it.targetName}!")
                                        GlassToastManager.show(uiText("Бейдж активирован!", "Badge activated!"))
                                    }.onFailure {
                                        statusErr = true
                                        statusMsg = it.message ?: uiText("Неверный код", "Invalid code")
                                    }
                                    busy = false
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 14.dp)
                    ) {
                        Text(if (busy) "..." else "OK", color = if (codeInput.isNotBlank() && !busy) ctaFg else secondaryFg, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(wellBg)
                        .clickable(enabled = !busy) {
                            busy = true
                            scope.launch {
                                withContext(Dispatchers.IO) { DevModeManager.syncUserAclBlocking() }
                                statusErr = false
                                statusMsg = uiText("Статус бейджей обновлён из облака", "Badge status synced from cloud")
                                GlassToastManager.show(uiText("Статус обновлён", "Status refreshed"))
                                busy = false
                            }
                        }
                        .padding(vertical = 10.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, tint = primaryFg, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(uiText("Проверить покупку в облаке", "Verify purchase from cloud"), color = primaryFg, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
                }

                if (!statusMsg.isNullOrBlank()) {
                    Text(
                        text = statusMsg.orEmpty(),
                        color = if (statusErr) Color(0xFFFF453A) else Color(0xFF34C759),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}
