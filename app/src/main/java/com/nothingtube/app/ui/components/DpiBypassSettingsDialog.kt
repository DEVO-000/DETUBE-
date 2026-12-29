package com.nothingtube.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.nothingtube.app.data.AppSettings
import com.nothingtube.app.data.NativeByeDpiEngine
import com.nothingtube.app.data.NothingDpiProxy
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import com.nothingtube.app.ui.theme.NothingColors
import com.nothingtube.app.ui.theme.tvClickable
import kotlinx.coroutines.launch

@Composable
fun DpiBypassSettingsDialog(onDismiss: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    val bypassMode by com.nothingtube.app.data.CustomProxyEngine.bypassMode.collectAsState()
    val proxySummary by com.nothingtube.app.data.CustomProxyEngine.proxySummary.collectAsState()
    val vpnSummary by com.nothingtube.app.data.CustomProxyEngine.vpnSummary.collectAsState()
    val vpnNodeLabels by com.nothingtube.app.data.CustomProxyEngine.vpnNodeLabels.collectAsState()
    val selectedNodeIdx by com.nothingtube.app.data.CustomProxyEngine.selectedVpnNodeIndex.collectAsState()
    val hasSubUrl by com.nothingtube.app.data.CustomProxyEngine.hasSubscriptionUrl.collectAsState()
    val routeAll by com.nothingtube.app.data.CustomProxyEngine.routeAllTraffic.collectAsState()
    val overSysVpn by com.nothingtube.app.data.CustomProxyEngine.useOverSystemVpn.collectAsState()
    val allowInsecure by com.nothingtube.app.data.CustomProxyEngine.allowInsecureTls.collectAsState()
    val hybridOn by com.nothingtube.app.data.CustomProxyEngine.hybridModeEnabled.collectAsState()
    val ipStrategy by com.nothingtube.app.data.CustomProxyEngine.ipStrategy.collectAsState()
    var showNodePicker by remember { mutableStateOf(false) }
    val singBoxReady = remember { com.nothingtube.app.data.NativeVpnEngine.isBinaryAvailable(context) }
    val dpiMode by AppSettings.dpiBypassMode.collectAsState()
    val autopilotOn = bypassMode == "auto_free"
    val wifiPresetId by AppSettings.nativeDpiPresetWifi.collectAsState()
    val mobilePresetId by AppSettings.nativeDpiPresetMobile.collectAsState()
    val vpnActive by NothingDpiProxy.isVpnActive.collectAsState()
    val netType by NothingDpiProxy.networkType.collectAsState()
    val effMode by NothingDpiProxy.effectiveMode.collectAsState()
    val isHealing by NativeByeDpiEngine.isHealing.collectAsState()
    val healStatus by NativeByeDpiEngine.healStatusText.collectAsState()
    val activeTitle by NativeByeDpiEngine.activePresetTitle.collectAsState()
    val cloudState by com.nothingtube.app.data.DpiCloudUpdater.state.collectAsState()
    val scope = rememberCoroutineScope()
    var resettingBypass by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }
    var showManualPresets by remember { mutableStateOf(false) }
    var sendingDpiReport by remember { mutableStateOf(false) }
    var dpiReportStatus by remember { mutableStateOf<String?>(null) }
    var proxyInput by remember { mutableStateOf("") }
    var showProxySecret by remember { mutableStateOf(false) }
    var proxyDefType by remember { mutableStateOf(com.nothingtube.app.data.CustomProxyType.SOCKS5) }
    var vpnKeyInput by remember { mutableStateOf("") }
    var showVpnSecret by remember { mutableStateOf(false) }
    var customStatus by remember { mutableStateOf<String?>(null) }
    var customStatusErr by remember { mutableStateOf(false) }
    var customTesting by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        com.nothingtube.app.data.CustomProxyEngine.init(context)
        NothingDpiProxy.refreshNetworkState()
    }

    val dpiMaxH = (LocalConfiguration.current.screenHeightDp * 0.84f).coerceIn(360f, 760f).dp
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x88000000))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = NothingColors.Surface,
            border = BorderStroke(1.dp, NothingColors.Border),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = dpiMaxH)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
                .staggeredEntrance(true, 0, 28f, 360)
        ) {
            Column(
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
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Rounded.Public,
                            contentDescription = null,
                            tint = if (vpnActive || effMode != "off") Color(0xFF30D158) else NothingColors.Red,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "АВТОПИЛОТ СЕТИ",
                                color = NothingColors.White,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                letterSpacing = 1.2.sp
                            )
                            Text(
                                text = NothingDpiProxy.statusSummary(dpiMode),
                                color = if (vpnActive || effMode != "off") Color(0xFF30D158) else NothingColors.TextSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(NothingColors.SurfaceElevated)
                            .clickable(onClick = onDismiss)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Закрыть",
                            tint = NothingColors.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf("auto_free" to "Автопилот", "custom_proxy" to "Свой прокси").forEach { (id, lbl) ->
                            val sel = bypassMode == id
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .background(if (sel) Color(0xFF30D158).copy(alpha = 0.22f) else NothingColors.SurfaceElevated, RoundedCornerShape(12.dp))
                                    .border(1.dp, if (sel) Color(0xFF30D158) else NothingColors.Border, RoundedCornerShape(12.dp))
                                    .tvClickable(shape = RoundedCornerShape(12.dp), scaleOnFocus = 1.04f) {
                                        NothingDpiProxy.setBypassMode(id)
                                        testResult = null
                                        customStatus = null
                                    }
                                    .padding(vertical = 9.dp, horizontal = 6.dp)
                            ) {
                                Text(lbl, color = if (sel) Color(0xFF30D158) else NothingColors.White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 1)
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf("custom_vpn" to "VPN-ключ", "off" to "Выключен").forEach { (id, lbl) ->
                            val sel = bypassMode == id
                            val col = if (id == "off") NothingColors.Red else Color(0xFF30D158)
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .background(if (sel) col.copy(alpha = 0.22f) else NothingColors.SurfaceElevated, RoundedCornerShape(12.dp))
                                    .border(1.dp, if (sel) col else NothingColors.Border, RoundedCornerShape(12.dp))
                                    .tvClickable(shape = RoundedCornerShape(12.dp), scaleOnFocus = 1.04f) {
                                        NothingDpiProxy.setBypassMode(id)
                                        testResult = null
                                        customStatus = null
                                    }
                                    .padding(vertical = 9.dp, horizontal = 6.dp)
                            ) {
                                Text(lbl, color = if (sel) col else NothingColors.White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 1)
                            }
                        }
                    }
                }
                if (bypassMode == "custom_proxy" || bypassMode == "custom_vpn") {
                    Spacer(modifier = Modifier.height(10.dp))
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(NothingColors.SurfaceElevated)
                            .border(1.dp, NothingColors.Border, RoundedCornerShape(16.dp))
                            .padding(12.dp)
                    ) {
                        if (vpnActive) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0x22FFB300))
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = "Системный VPN активен. Использовать поверх VPN?",
                                    color = Color(0xFFFFB300),
                                    fontSize = 10.5.sp,
                                    modifier = Modifier.weight(1f).padding(end = 6.dp)
                                )
                                Switch(
                                    checked = overSysVpn,
                                    onCheckedChange = {
                                        com.nothingtube.app.data.CustomProxyEngine.setUseOverSystemVpn(it)
                                        NothingDpiProxy.refreshNetworkState(forceReset = true)
                                    }
                                )
                            }
                        }
                        if (bypassMode == "custom_proxy") {
                            Text("ПОЛЬЗОВАТЕЛЬСКИЙ ПРОКСИ", color = Color(0xFF30D158), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 9.5.sp)
                            if (!proxySummary.isNullOrBlank()) {
                                Text("Сохранён: $proxySummary", color = NothingColors.White, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(
                                    com.nothingtube.app.data.CustomProxyType.SOCKS5 to "SOCKS5",
                                    com.nothingtube.app.data.CustomProxyType.HTTP to "HTTP",
                                    com.nothingtube.app.data.CustomProxyType.HTTPS to "HTTPS"
                                ).forEach { (tp, nm) ->
                                    val sel = proxyDefType == tp
                                    Box(
                                        modifier = Modifier
                                            .background(if (sel) NothingColors.Red else NothingColors.Surface, CircleShape)
                                            .tvClickable(shape = CircleShape, scaleOnFocus = 1.05f) { proxyDefType = tp }
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text(nm, color = Color.White, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 9.sp)
                                    }
                                }
                            }
                            androidx.compose.material3.OutlinedTextField(
                                value = proxyInput,
                                onValueChange = { proxyInput = it.replace('\r', ' ').replace('\n', ' ').take(512); customStatus = null },
                                placeholder = { Text("socks5://user:pass@host:port или host:port", color = NothingColors.TextMuted, fontSize = 11.sp) },
                                singleLine = true,
                                visualTransformation = if (showProxySecret) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                                trailingIcon = {
                                    Text(
                                        text = if (showProxySecret) "СКР" else "ПОК",
                                        color = NothingColors.TextSecondary,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 9.sp,
                                        modifier = Modifier.clickable { showProxySecret = !showProxySecret }.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.weight(1f).background(NothingColors.Surface, CircleShape).border(1.dp, NothingColors.Border, CircleShape).tvClickable(shape = CircleShape) {
                                        proxyInput = clipboard.getText()?.text?.trim()?.replace('\r', ' ')?.replace('\n', ' ')?.take(512).orEmpty()
                                    }.padding(vertical = 8.dp)
                                ) { Text("Вставить", color = NothingColors.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.weight(1f).background(Color(0xFF30D158), CircleShape).tvClickable(shape = CircleShape) {
                                        val res = com.nothingtube.app.data.CustomProxyEngine.saveProxy(context, proxyInput, proxyDefType)
                                        res.onSuccess {
                                            proxyInput = ""
                                            customStatusErr = false
                                            customStatus = "Сохранено: ${it.maskedSummary()}"
                                            NothingDpiProxy.setBypassMode("custom_proxy")
                                        }.onFailure {
                                            customStatusErr = true
                                            customStatus = it.message ?: "Ошибка прокси"
                                        }
                                    }.padding(vertical = 8.dp)
                                ) { Text("Сохранить", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.weight(1f).background(NothingColors.Surface, CircleShape).border(1.dp, NothingColors.Border, CircleShape).tvClickable(shape = CircleShape, enabled = !customTesting) {
                                        customTesting = true
                                        customStatus = "Проверка прокси..."
                                        customStatusErr = false
                                        scope.launch {
                                            val cfg = if (proxyInput.isNotBlank()) com.nothingtube.app.data.CustomProxyEngine.parseProxyInput(proxyInput, proxyDefType).getOrNull() else com.nothingtube.app.data.CustomProxyEngine.getSavedProxyConfig()
                                            val msg = com.nothingtube.app.data.CustomProxyEngine.testConnection(cfg)
                                            customStatusErr = msg.startsWith("Ошибка") || msg.contains("Сначала")
                                            customStatus = msg
                                            customTesting = false
                                        }
                                    }.padding(vertical = 8.dp)
                                ) { Text(if (customTesting) "Проверка..." else "Проверить", color = NothingColors.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.weight(1f).background(NothingColors.Surface, CircleShape).border(1.dp, NothingColors.Red.copy(alpha = 0.6f), CircleShape).tvClickable(shape = CircleShape) {
                                        com.nothingtube.app.data.CustomProxyEngine.clearProxy(context)
                                        proxyInput = ""
                                        customStatusErr = false
                                        customStatus = "Прокси удалён"
                                        NothingDpiProxy.setBypassMode("auto_free")
                                    }.padding(vertical = 8.dp)
                                ) { Text("Удалить", color = NothingColors.Red, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                            }
                        } else {
                            Text("VPN-КЛЮЧ (SING-BOX)", color = Color(0xFF30D158), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 9.5.sp)
                            if (!singBoxReady) {
                                Text("Ядро libsingbox.so отсутствует в этой локальной сборке (собирается автоматически на GitHub Actions).", color = Color(0xFFFFB300), fontSize = 10.5.sp)
                            }
                            if (!vpnSummary.isNullOrBlank()) {
                                Text("Сохранён: $vpnSummary", color = NothingColors.White, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                            }
                            androidx.compose.material3.OutlinedTextField(
                                value = vpnKeyInput,
                                onValueChange = { vpnKeyInput = it.take(16_384); customStatus = null },
                                placeholder = { Text("Ключ (vless/vmess/hy2/ss/trojan) или https:// подписка", color = NothingColors.TextMuted, fontSize = 10.5.sp) },
                                singleLine = false,
                                maxLines = 3,
                                visualTransformation = if (showVpnSecret) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                                trailingIcon = {
                                    Text(
                                        text = if (showVpnSecret) "СКР" else "ПОК",
                                        color = NothingColors.TextSecondary,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 9.sp,
                                        modifier = Modifier.clickable { showVpnSecret = !showVpnSecret }.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.weight(1f).background(NothingColors.Surface, CircleShape).border(1.dp, NothingColors.Border, CircleShape).tvClickable(shape = CircleShape, enabled = !customTesting) {
                                        vpnKeyInput = clipboard.getText()?.text?.trim()?.take(16_384).orEmpty()
                                    }.padding(vertical = 8.dp)
                                ) { Text("Вставить", color = NothingColors.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.weight(1f).background(Color(0xFF30D158), CircleShape).tvClickable(shape = CircleShape, enabled = !customTesting) {
                                        val raw = vpnKeyInput.trim()
                                        if (com.nothingtube.app.data.VpnKeyParser.isSubscriptionUrl(raw)) {
                                            customTesting = true
                                            customStatusErr = false
                                            customStatus = "Загрузка подписки..."
                                            scope.launch {
                                                val dl = com.nothingtube.app.data.NativeVpnEngine.fetchSubscription(context, raw)
                                                dl.onSuccess { body ->
                                                    val saved = com.nothingtube.app.data.CustomProxyEngine.saveVpnKey(context, body, sourceSubUrl = raw)
                                                    saved.onSuccess { b ->
                                                        vpnKeyInput = ""
                                                        customStatusErr = false
                                                        val skipInfo = if (b.skippedUnsupported > 0) " (пропущено ${b.skippedUnsupported})" else ""
                                                        customStatus = "Загружено узлов: ${b.profiles.size} из ${b.totalCandidates}$skipInfo"
                                                        NothingDpiProxy.setBypassMode("custom_vpn")
                                                    }.onFailure {
                                                        customStatusErr = true
                                                        customStatus = it.message ?: "Не удалось разобрать подписку"
                                                    }
                                                }.onFailure {
                                                    customStatusErr = true
                                                    customStatus = "Ошибка подписки: ${it.message ?: "нет ответа"}"
                                                }
                                                customTesting = false
                                            }
                                        } else {
                                            val res = com.nothingtube.app.data.CustomProxyEngine.saveVpnKey(context, raw, sourceSubUrl = null)
                                            res.onSuccess { b ->
                                                vpnKeyInput = ""
                                                customStatusErr = false
                                                val msg = if (b.profiles.size > 1) "Сохранено узлов: ${b.profiles.size} (Авто urltest)" else "Ключ сохранён: ${b.profiles.first().maskedSummary()}"
                                                customStatus = msg
                                                NothingDpiProxy.setBypassMode("custom_vpn")
                                            }.onFailure {
                                                customStatusErr = true
                                                customStatus = it.message ?: "Некорректный ключ"
                                            }
                                        }
                                    }.padding(vertical = 8.dp)
                                ) { Text(if (customTesting) "Загрузка..." else "Сохранить", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                            }
                            if (hasSubUrl || vpnNodeLabels.size > 1) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                    if (hasSubUrl) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.weight(1f).background(NothingColors.Surface, CircleShape).border(1.dp, NothingColors.Border, CircleShape).tvClickable(shape = CircleShape, enabled = !customTesting) {
                                                val subUrl = com.nothingtube.app.data.CustomProxyEngine.getSavedSubscriptionUrl()
                                                if (subUrl.isBlank()) return@tvClickable
                                                customTesting = true
                                                customStatusErr = false
                                                customStatus = "Обновление подписки..."
                                                scope.launch {
                                                    val dl = com.nothingtube.app.data.NativeVpnEngine.fetchSubscription(context, subUrl)
                                                    dl.onSuccess { body ->
                                                        val saved = com.nothingtube.app.data.CustomProxyEngine.saveVpnKey(context, body, sourceSubUrl = subUrl)
                                                        saved.onSuccess { b ->
                                                            customStatusErr = false
                                                            customStatus = "Обновлено: ${b.profiles.size} узлов"
                                                            NothingDpiProxy.refreshNetworkState(forceReset = true)
                                                        }.onFailure {
                                                            customStatusErr = true
                                                            customStatus = it.message ?: "Ошибка разбора"
                                                        }
                                                    }.onFailure {
                                                        customStatusErr = true
                                                        customStatus = "Ошибка обновления: ${it.message ?: "нет связи"}"
                                                    }
                                                    customTesting = false
                                                }
                                            }.padding(vertical = 7.dp)
                                        ) { Text("Обновить подписку", color = Color(0xFF30D158), fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold) }
                                    }
                                    if (vpnNodeLabels.size > 1) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.weight(1f).background(NothingColors.Surface, CircleShape).border(1.dp, NothingColors.Border, CircleShape).tvClickable(shape = CircleShape) {
                                                showNodePicker = !showNodePicker
                                            }.padding(vertical = 7.dp)
                                        ) { Text(if (showNodePicker) "Скрыть узлы" else "Узлы (${vpnNodeLabels.size})", color = NothingColors.White, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold) }
                                    }
                                }
                            }
                            if (showNodePicker && vpnNodeLabels.size > 1) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp).verticalScroll(rememberScrollState())
                                ) {
                                    val autoSel = selectedNodeIdx < 0
                                    Box(
                                        modifier = Modifier.fillMaxWidth()
                                            .background(if (autoSel) Color(0x2830D158) else NothingColors.Surface, RoundedCornerShape(9.dp))
                                            .border(1.dp, if (autoSel) Color(0xFF30D158) else NothingColors.Border, RoundedCornerShape(9.dp))
                                            .tvClickable(shape = RoundedCornerShape(9.dp)) {
                                                com.nothingtube.app.data.CustomProxyEngine.setSelectedVpnNodeIndex(-1)
                                                NothingDpiProxy.refreshNetworkState(forceReset = true)
                                                showNodePicker = false
                                            }
                                            .padding(horizontal = 10.dp, vertical = 7.dp)
                                    ) {
                                        Text("Авто (urltest — лучший живой узел)", color = if (autoSel) Color(0xFF30D158) else NothingColors.White, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                    vpnNodeLabels.forEachIndexed { idx, lbl ->
                                        val sel = selectedNodeIdx == idx
                                        Box(
                                            modifier = Modifier.fillMaxWidth()
                                                .background(if (sel) Color(0x2830D158) else NothingColors.Surface, RoundedCornerShape(9.dp))
                                                .border(1.dp, if (sel) Color(0xFF30D158) else NothingColors.Border, RoundedCornerShape(9.dp))
                                                .tvClickable(shape = RoundedCornerShape(9.dp)) {
                                                    com.nothingtube.app.data.CustomProxyEngine.setSelectedVpnNodeIndex(idx)
                                                    NothingDpiProxy.refreshNetworkState(forceReset = true)
                                                    showNodePicker = false
                                                }
                                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Text(lbl, color = if (sel) Color(0xFF30D158) else NothingColors.White, fontSize = 10.sp, maxLines = 1)
                                        }
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.weight(1f).background(NothingColors.Surface, CircleShape).border(1.dp, NothingColors.Border, CircleShape).tvClickable(shape = CircleShape, enabled = !customTesting) {
                                        val keyToTest = vpnKeyInput.trim().ifBlank { com.nothingtube.app.data.CustomProxyEngine.getSavedVpnKeyRaw() }
                                        if (keyToTest.isBlank()) {
                                            customStatusErr = true
                                            customStatus = "Сначала вставь или сохрани VPN-ключ"
                                            return@tvClickable
                                        }
                                        customTesting = true
                                        customStatus = "Проверка VPN-ключа..."
                                        customStatusErr = false
                                        scope.launch {
                                            val msg = com.nothingtube.app.data.NativeVpnEngine.testVpnKey(context, keyToTest, allowInsecure, selectedNodeIdx)
                                            customStatusErr = !msg.startsWith("YouTube")
                                            customStatus = msg
                                            customTesting = false
                                        }
                                    }.padding(vertical = 8.dp)
                                ) { Text(if (customTesting) "Проверка..." else "Проверить", color = NothingColors.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.weight(1f).background(NothingColors.Surface, CircleShape).border(1.dp, NothingColors.Red.copy(alpha = 0.6f), CircleShape).tvClickable(shape = CircleShape) {
                                        com.nothingtube.app.data.CustomProxyEngine.clearVpnKey(context)
                                        com.nothingtube.app.data.NativeVpnEngine.stop()
                                        vpnKeyInput = ""
                                        customStatusErr = false
                                        customStatus = "Ключ удалён"
                                        NothingDpiProxy.setBypassMode("auto_free")
                                    }.padding(vertical = 8.dp)
                                ) { Text("Удалить ключ", color = NothingColors.Red, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                androidx.compose.material3.Checkbox(
                                    checked = allowInsecure,
                                    onCheckedChange = {
                                        com.nothingtube.app.data.CustomProxyEngine.setAllowInsecureTls(it)
                                        NothingDpiProxy.refreshNetworkState(forceReset = true)
                                    }
                                )
                                Text(
                                    text = "Разрешить allowInsecure (небезопасно: риск MITM)",
                                    color = if (allowInsecure) NothingColors.Red else NothingColors.TextSecondary,
                                    fontSize = 10.sp
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text("Маршрут: ${if (routeAll) "Весь клиент" else "Только YouTube (безопасно)"}", color = NothingColors.White, fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp)
                                Text(
                                    text = if (routeAll) "Внимание: вход в Google и сессия пойдут через сторонний сервер" else "Вход в Google идёт мимо стороннего сервера",
                                    color = if (routeAll) Color(0xFFFFB300) else NothingColors.TextSecondary,
                                    fontSize = 10.sp
                                )
                            }
                            Switch(
                                checked = routeAll,
                                onCheckedChange = {
                                    com.nothingtube.app.data.CustomProxyEngine.setRouteAllTraffic(it)
                                    NothingDpiProxy.refreshNetworkState(forceReset = true)
                                }
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text("Гибридный режим (экономия скорости)", color = NothingColors.White, fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp)
                                Text(
                                    text = "API через VPN/Прокси, видео через ByeDPI (при 16КБ — автоперевод в туннель)",
                                    color = NothingColors.TextSecondary,
                                    fontSize = 10.sp
                                )
                            }
                            Switch(
                                checked = hybridOn,
                                onCheckedChange = {
                                    com.nothingtube.app.data.CustomProxyEngine.setHybridModeEnabled(it)
                                    NothingDpiProxy.refreshNetworkState(forceReset = true)
                                }
                            )
                        }
                        if (!customStatus.isNullOrBlank()) {
                            Text(
                                text = customStatus.orEmpty(),
                                color = if (customStatusErr) NothingColors.Red else Color(0xFF30D158),
                                fontSize = 11.sp
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(NothingColors.SurfaceElevated)
                        .border(1.dp, NothingColors.Border, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text("Стратегия IP", color = NothingColors.White, fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("auto" to "Авто", "ipv4" to "IPv4", "ipv6" to "IPv6").forEach { (id, lbl) ->
                            val sel = ipStrategy == id
                            Box(
                                modifier = Modifier
                                    .background(if (sel) NothingColors.Red else NothingColors.Surface, CircleShape)
                                    .tvClickable(shape = CircleShape, scaleOnFocus = 1.05f) {
                                        com.nothingtube.app.data.CustomProxyEngine.setIpStrategy(id)
                                        NothingDpiProxy.clearDnsCache()
                                        com.nothingtube.app.data.NetworkClient.evictAllConnections(prewarm = true)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(lbl, color = Color.White, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 9.5.sp)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))

                Column(
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(NothingColors.SurfaceElevated)
                        .border(1.dp, NothingColors.Border, RoundedCornerShape(14.dp))
                        .padding(12.dp)
                ) {
                    val currentNetLabel = if (vpnActive) "VPN" else NothingDpiProxy.networkLabel(netType)
                    val wifiName = NativeByeDpiEngine.findPreset(wifiPresetId).title
                    val mobileName = NativeByeDpiEngine.findPreset(mobilePresetId).title
                    Text(
                        text = "АКТИВНЫЕ ПРОФИЛИ • СЕЙЧАС: $currentNetLabel",
                        color = NothingColors.Red,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = "Wi-Fi: $wifiName • 4G/5G: $mobileName",
                        color = NothingColors.White,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp
                    )
                    Text(
                        text = when {
                            isHealing -> healStatus ?: "Фоновый подбор лучшей стратегии..."
                            vpnActive -> "Трафик идёт напрямую через твой VPN"
                            autopilotOn -> "Работает: $activeTitle (горячая замена без обрыва видео)"
                            else -> "Обход выключен — прямое подключение"
                        },
                        color = if (isHealing) Color(0xFFFFB300) else NothingColors.TextSecondary,
                        fontSize = 10.sp,
                        lineHeight = 14.sp
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(NothingColors.SurfaceElevated)
                        .border(1.dp, NothingColors.Border, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "СОСТОЯНИЕ СВЯЗИ",
                            color = NothingColors.White,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp
                        )
                        val tr = if (isHealing) healStatus else testResult
                        Text(
                            text = tr ?: "Всё переключается само при смене сети",
                            color = when {
                                isHealing -> Color(0xFFFFB300)
                                tr == null -> NothingColors.TextSecondary
                                tr.startsWith("YouTube") && tr.contains("Видео OK") -> Color(0xFF30D158)
                                tr.startsWith("YouTube") -> Color(0xFFFFB300)
                                else -> NothingColors.Red
                            },
                            fontSize = 11.sp
                        )
                    }
                    if (testing || isHealing) {
                        CircularProgressIndicator(
                            color = NothingColors.Red,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (autopilotOn && !vpnActive) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(NothingColors.Surface)
                                        .border(1.dp, NothingColors.Border, CircleShape)
                                        .clickable {
                                            testResult = null
                                            scope.launch {
                                                val res = NativeByeDpiEngine.autoPickBestPreset(
                                                    context = context,
                                                    netType = netType,
                                                    excludePresetId = NativeByeDpiEngine.activePresetId
                                                )
                                                testResult = res.summary
                                            }
                                        }
                                        .padding(horizontal = 9.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = "ОБНОВИТЬ",
                                        color = NothingColors.White,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 9.sp
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(NothingColors.Red)
                                    .clickable {
                                        testing = true
                                        testResult = null
                                        scope.launch {
                                            testResult = NothingDpiProxy.testYouTubeConnection()
                                            testing = false
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = "ТЕСТ",
                                    color = Color.White,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.sp
                                )
                            }
                        }
                    }
                }

                if (autopilotOn && !vpnActive) {
                    val currentPresetId = if (netType == "mobile") mobilePresetId else wifiPresetId
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(NothingColors.SurfaceElevated)
                            .border(1.dp, NothingColors.Border, RoundedCornerShape(14.dp))
                            .clickable { showManualPresets = !showManualPresets }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "СТРАТЕГИЯ ВРУЧНУЮ (${NothingDpiProxy.networkLabel(netType)})",
                                color = NothingColors.White,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.5.sp
                            )
                            Text(
                                text = "Если автопилот тормозит — выбери профиль вручную",
                                color = NothingColors.TextSecondary,
                                fontSize = 10.5.sp
                            )
                        }
                        Text(
                            text = if (showManualPresets) "СКРЫТЬ" else "ВЫБРАТЬ",
                            color = Color(0xFF30D158),
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp
                        )
                    }
                    if (showManualPresets) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            NativeByeDpiEngine.presets.forEach { preset ->
                                val isSel = preset.id == currentPresetId
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (isSel) Color(0x2230D158) else NothingColors.SurfaceElevated)
                                        .border(1.dp, if (isSel) Color(0xFF30D158) else NothingColors.Border, RoundedCornerShape(12.dp))
                                        .clickable {
                                            com.nothingtube.app.data.NothingHaptics.tick()
                                            AppSettings.setPresetForNetwork(netType, preset.id, triggerRestart = true)
                                            testResult = "Применено: ${preset.title} — нажми ТЕСТ"
                                        }
                                        .padding(horizontal = 11.dp, vertical = 8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = preset.title,
                                            color = if (isSel) Color(0xFF30D158) else NothingColors.White,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.sp
                                        )
                                        if (isSel) {
                                            Text(
                                                text = "АКТИВНА",
                                                color = Color(0xFF30D158),
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 8.5.sp
                                            )
                                        }
                                    }
                                    Text(
                                        text = preset.desc,
                                        color = NothingColors.TextSecondary,
                                        fontSize = 10.sp,
                                        lineHeight = 13.5.sp
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(NothingColors.SurfaceElevated)
                        .border(1.dp, NothingColors.Border, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = "АВТООБНОВЛЕНИЕ И СБРОС ОБХОДА",
                        color = NothingColors.White,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.5.sp
                    )
                    Text(
                        text = cloudState.statusText,
                        color = if (cloudState.rev > 0) Color(0xFF30D158) else NothingColors.TextSecondary,
                        fontSize = 10.5.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .clip(CircleShape)
                                .background(NothingColors.Surface)
                                .border(1.dp, NothingColors.Border, CircleShape)
                                .clickable(enabled = !cloudState.isSyncing) {
                                    scope.launch {
                                        val res = com.nothingtube.app.data.DpiCloudUpdater.syncNow(context, force = true)
                                        testResult = res.getOrElse { it.message ?: "Ошибка обновления базы" }
                                    }
                                }
                                .padding(vertical = 7.dp, horizontal = 8.dp)
                        ) {
                            Text(
                                text = if (cloudState.isSyncing) "ЗАГРУЗКА..." else "ОБНОВИТЬ БАЗУ",
                                color = NothingColors.White,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.sp
                            )
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .clip(CircleShape)
                                .background(NothingColors.Surface)
                                .border(1.dp, NothingColors.Red.copy(alpha = 0.7f), CircleShape)
                                .clickable(enabled = !resettingBypass && !isHealing) {
                                    resettingBypass = true
                                    testResult = "Полный сброс и подбор обхода..."
                                    scope.launch {
                                        val res = NativeByeDpiEngine.hardResetBypassState(context)
                                        testResult = res.summary
                                        resettingBypass = false
                                    }
                                }
                                .padding(vertical = 7.dp, horizontal = 8.dp)
                        ) {
                            Text(
                                text = if (resettingBypass) "СБРОС..." else "СБРОС ОБХОДА",
                                color = NothingColors.Red,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.sp
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(NothingColors.SurfaceElevated)
                        .border(1.dp, NothingColors.Border, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "НЕ ГРУЗИТСЯ С ОБХОДОМ?",
                            color = NothingColors.White,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.5.sp
                        )
                        Text(
                            text = dpiReportStatus ?: "Отправит логи обхода и модель устройства автору (без аккаунта)",
                            color = if (dpiReportStatus?.startsWith("Отчёт") == true) Color(0xFF30D158) else NothingColors.TextSecondary,
                            fontSize = 10.sp,
                            lineHeight = 13.5.sp
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(NothingColors.Surface)
                            .border(1.dp, NothingColors.Border, CircleShape)
                            .clickable(enabled = !sendingDpiReport) {
                                sendingDpiReport = true
                                dpiReportStatus = "Отправка отчёта..."
                                scope.launch {
                                    val res = com.nothingtube.app.data.DpiReportSender.sendDpiReport(
                                        context = context,
                                        reason = "Ручной отчёт из меню Автопилота DPI (${testResult ?: "нет теста"})"
                                    )
                                    dpiReportStatus = res.getOrElse { it.message ?: "Не удалось отправить" }
                                    sendingDpiReport = false
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = if (sendingDpiReport) "..." else "ОТЧЁТ",
                            color = NothingColors.White,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(NothingColors.Red)
                        .clickable(onClick = onDismiss)
                        .padding(vertical = 10.dp)
                ) {
                    Text(
                        text = "ГОТОВО",
                        color = Color.White,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        letterSpacing = 1.sp
                    )
                }
            }
        }
        }
    }
}

private fun readableDevAccent(accent: Color, isLight: Boolean): Color {
    val lum = accent.luminance()
    return when {
        !isLight && lum < 0.22f -> lerp(accent, Color.White, 0.62f)
        isLight && lum > 0.78f -> lerp(accent, Color(0xFF1A1A22), 0.55f)
        else -> accent
    }
}

@Composable
fun DeveloperModeDialog(
    appVersion: String,
    onDismiss: () -> Unit
) = DevConsoleDialog(appVersion = appVersion, onDismiss = onDismiss)

@Composable
fun DevLiveOverlayBadge(
    appVersion: String,
    targetFps: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var liveFps by remember { mutableStateOf(0) }
    var ramMb by remember { mutableStateOf(0) }
    val effDpi by NothingDpiProxy.effectiveMode.collectAsState()
    val vpnNow by NothingDpiProxy.isVpnActive.collectAsState()

    LaunchedEffect(Unit) {
        var frames = 0
        var windowStartNs = 0L
        while (true) {
            androidx.compose.runtime.withFrameNanos { frameNs ->
                if (windowStartNs == 0L) windowStartNs = frameNs
                frames++
                val elapsedNs = frameNs - windowStartNs
                if (elapsedNs >= 500_000_000L) {
                    liveFps = ((frames * 1_000_000_000L) / elapsedNs).toInt().coerceIn(1, 240)
                    val rt = Runtime.getRuntime()
                    ramMb = ((rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L)).toInt()
                    frames = 0
                    windowStartNs = frameNs
                }
            }
        }
    }

    val netTag = when {
        vpnNow -> "VPN"
        effDpi != "off" -> effDpi.uppercase()
        else -> "DIRECT"
    }
    val fpsColor = when {
        liveFps >= 55 -> Color(0xFF30D158)
        liveFps >= 35 -> Color(0xFFFFB300)
        liveFps > 0 -> NothingColors.Red
        else -> NothingColors.TextSecondary
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = modifier
            .clip(CircleShape)
            .background(Color(0xD90A0A0D))
            .border(1.dp, NothingColors.Red.copy(alpha = 0.85f), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 3.dp)
    ) {
        Text(
            text = if (liveFps > 0) "$liveFps FPS" else "${AppSettings.fpsLabel(targetFps)}",
            color = fpsColor,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 8.sp
        )
        Text(
            text = "• ${ramMb}MB • $netTag • v$appVersion",
            color = Color.White,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 8.sp,
            letterSpacing = 0.6.sp
        )
    }
}

@Composable
fun DevConsoleDialog(
    appVersion: String,
    onDismiss: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val unlocked by com.nothingtube.app.data.DevModeManager.isUnlocked.collectAsState()
    val betaChannel by com.nothingtube.app.data.DevModeManager.betaChannelEnabled.collectAsState()
    val cloudPinStatus by com.nothingtube.app.data.DevModeManager.cloudPinStatus.collectAsState()
    val bugReports by com.nothingtube.app.data.CrashBugTracker.reports.collectAsState()
    var passInput by remember { mutableStateOf("") }
    var authError by remember { mutableStateOf<String?>(null) }
    var failCount by remember { mutableStateOf(com.nothingtube.app.data.DevModeManager.getFailCount()) }
    var lockSeconds by remember { mutableStateOf(com.nothingtube.app.data.DevModeManager.remainingLockSeconds()) }
    var activeTab by remember { mutableStateOf("sys") }
    var logFilter by remember { mutableStateOf("all") }
    var showBugTracker by remember { mutableStateOf(false) }
    var savingCloudPass by remember { mutableStateOf(false) }
    var showTgBotPanel by remember { mutableStateOf(false) }
    var tgTokenInput by remember { mutableStateOf("") }
    var tgChatIdInput by remember { mutableStateOf(com.nothingtube.app.data.DpiReportSender.getSavedChatId(context)) }
    var tgBusy by remember { mutableStateOf(false) }
    var dpiCloudReports by remember { mutableStateOf<List<com.nothingtube.app.data.DpiCloudReport>>(emptyList()) }
    var showDpiCloudList by remember { mutableStateOf(false) }
    var botInbox by remember { mutableStateOf<List<com.nothingtube.app.data.TgInboxMessage>>(emptyList()) }
    var showBotInbox by remember { mutableStateOf(false) }
    var replyTargetChatId by remember { mutableStateOf<String?>(null) }
    var replyDraft by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        com.nothingtube.app.data.DevModeManager.checkSessionTimeout()
        com.nothingtube.app.data.DevModeManager.syncCloudPasswordAsync()
    }

    val devOverlay by com.nothingtube.app.data.DevModeManager.devOverlayEnabled.collectAsState()
    val forceWeb by com.nothingtube.app.data.DevModeManager.forceWebPlayer.collectAsState()
    val turboScroll by com.nothingtube.app.data.DevModeManager.turboScrollEnabled.collectAsState()
    val skipProbe by com.nothingtube.app.data.DevModeManager.skipStreamProbe.collectAsState()
    val stats by com.nothingtube.app.data.UsageStatsManager.stats.collectAsState()
    val maxHz by com.nothingtube.app.data.DisplayRefreshManager.maxSupportedHz.collectAsState()
    val targetFps by AppSettings.targetFps.collectAsState()
    val effDpi by NothingDpiProxy.effectiveMode.collectAsState()
    val vpnNow by NothingDpiProxy.isVpnActive.collectAsState()
    val updaterState by com.nothingtube.app.data.AppUpdater.state.collectAsState()

    var diagRunning by remember { mutableStateOf(false) }
    var diagLines by remember { mutableStateOf<List<String>>(emptyList()) }
    var logs by remember { mutableStateOf<List<String>>(emptyList()) }
    var logSearch by remember { mutableStateOf("") }
    var statusNote by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }
    var showPassChange by remember { mutableStateOf(false) }
    var newPassInput by remember { mutableStateOf("") }
    var confirmResetStats by remember { mutableStateOf(false) }
    var confirmCrashTest by remember { mutableStateOf(false) }
    var thumbCacheBytes by remember { mutableStateOf(0L) }
    var apkCacheBytes by remember { mutableStateOf(0L) }
    var memTick by remember { mutableStateOf(0) }
    var audienceStats by remember { mutableStateOf<com.nothingtube.app.data.ClientAudienceStats?>(null) }
    var audienceLoading by remember { mutableStateOf(false) }
    var audienceError by remember { mutableStateOf<String?>(null) }

    fun fmtMb(bytes: Long): String = String.format(java.util.Locale.US, "%.1f МБ", bytes / (1024.0 * 1024.0))

    fun setStatus(msg: String, isErr: Boolean = false) {
        statusNote = msg
        statusIsError = isErr
    }

    fun refreshMetrics() {
        com.nothingtube.app.data.UsageStatsManager.flushActiveSession()
        logs = com.nothingtube.app.data.NetworkClient.getLogs()
        memTick++
        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val thumbSz = NothingImageLoader.getDiskCacheSizeBytes(context)
            val apkSz = try {
                val d = java.io.File(context.cacheDir, "updates")
                if (!d.exists()) 0L else d.listFiles()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L
            } catch (_: Throwable) { 0L }
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                thumbCacheBytes = thumbSz
                apkCacheBytes = apkSz
            }
        }
    }

    LaunchedEffect(lockSeconds) {
        if (lockSeconds > 0) {
            kotlinx.coroutines.delay(1000L)
            lockSeconds -= 1
        }
    }
    fun loadAudience() {
        if (audienceLoading) return
        audienceLoading = true
        audienceError = null
        scope.launch {
            val res = com.nothingtube.app.data.AppUpdater.fetchAudienceStats()
            res.onSuccess { audienceStats = it }
                .onFailure { audienceError = it.message ?: it.javaClass.simpleName }
            audienceLoading = false
        }
    }

    LaunchedEffect(unlocked, activeTab) {
        if (unlocked) {
            refreshMetrics()
            if (activeTab == "acl") {
                com.nothingtube.app.data.DevModeManager.syncUserAclAsync()
            }
            if (activeTab == "users" && audienceStats == null && !audienceLoading) {
                loadAudience()
            }
        }
    }

    val isTvDev = remember { com.nothingtube.app.ui.theme.isTvModeActive(context) }
    val devMaxH = (LocalConfiguration.current.screenHeightDp * 0.92f).coerceIn(440f, 880f).dp
    val devAccent = readableDevAccent(NothingColors.Red, NothingColors.isLightTheme)
    val devBtnText = if (NothingColors.Red.luminance() > 0.62f) Color.Black else Color.White
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = isTvDev)
    ) {
        val dlgView = androidx.compose.ui.platform.LocalView.current
        androidx.compose.runtime.SideEffect {
            try {
                (dlgView.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window?.addFlags(
                    android.view.WindowManager.LayoutParams.FLAG_SECURE
                )
            } catch (_: Throwable) {
            }
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x88000000))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = NothingColors.Surface,
            border = BorderStroke(1.dp, if (unlocked) devAccent.copy(alpha = 0.65f) else NothingColors.Border),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = devMaxH)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
                .staggeredEntrance(true, 0, 24f, 300)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = if (unlocked) Icons.Rounded.Build else Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = NothingColors.Red,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = if (unlocked) "DEV CONSOLE // v$appVersion" else "DEV // ВВЕДИ ПАРОЛЬ",
                                color = NothingColors.White,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                letterSpacing = 1.2.sp
                            )
                            Text(
                                text = if (unlocked) {
                                    "Канал: ${if (betaChannel) "BETA" else "STABLE"} • Android ${android.os.Build.VERSION.RELEASE} • ${maxHz} Гц"
                                } else {
                                    "Скрытая консоль разработчика"
                                },
                                color = NothingColors.TextSecondary,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp
                            )
                        }
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(NothingColors.SurfaceElevated)
                            .clickable(onClick = onDismiss)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Закрыть",
                            tint = NothingColors.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (!unlocked) {
                    val passFocusRequester = remember { androidx.compose.ui.focus.FocusRequester() }
                    val kbController = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
                    val localView = androidx.compose.ui.platform.LocalView.current
                    fun showSoftKeyboardNow() {
                        try { passFocusRequester.requestFocus() } catch (_: Throwable) {}
                        kbController?.show()
                        try {
                            val imm = context.getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
                            imm?.showSoftInput(localView, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
                        } catch (_: Throwable) {}
                    }
                    fun attemptUnlock() {
                        val remLock = com.nothingtube.app.data.DevModeManager.remainingLockSeconds()
                        if (remLock > 0) {
                            lockSeconds = remLock
                            return
                        }
                        if (com.nothingtube.app.data.DevModeManager.verifyPassword(passInput)) {
                            com.nothingtube.app.data.NothingHaptics.confirm()
                            kbController?.hide()
                            passInput = ""
                            authError = null
                            failCount = 0
                            lockSeconds = 0
                        } else {
                            com.nothingtube.app.data.NothingHaptics.tap()
                            passInput = ""
                            val newLock = com.nothingtube.app.data.DevModeManager.remainingLockSeconds()
                            failCount = com.nothingtube.app.data.DevModeManager.getFailCount()
                            if (newLock > 0) {
                                lockSeconds = newLock
                                authError = null
                            } else {
                                authError = "Неверный пароль (попытка $failCount/5)"
                            }
                        }
                    }
                    LaunchedEffect(Unit) {
                        kotlinx.coroutines.delay(180L)
                        showSoftKeyboardNow()
                    }
                    androidx.compose.material3.OutlinedTextField(
                        value = passInput,
                        onValueChange = {
                            passInput = it.replace('\r', ' ').replace('\n', ' ').take(128)
                            authError = null
                        },
                        placeholder = {
                            Text(
                                text = "Введите пароль",
                                color = NothingColors.TextMuted,
                                fontSize = 13.sp
                            )
                        },
                        singleLine = true,
                        enabled = lockSeconds == 0,
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Password,
                            imeAction = androidx.compose.ui.text.input.ImeAction.Done
                        ),
                        keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                            onDone = { attemptUnlock() }
                        ),
                        shape = RoundedCornerShape(14.dp),
                        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = NothingColors.SurfaceElevated,
                            unfocusedContainerColor = NothingColors.SurfaceElevated,
                            focusedBorderColor = NothingColors.Red,
                            unfocusedBorderColor = NothingColors.Border,
                            focusedTextColor = NothingColors.White,
                            unfocusedTextColor = NothingColors.White,
                            cursorColor = NothingColors.Red
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(passFocusRequester)
                            .onPreviewKeyEvent { ev ->
                                if (ev.nativeKeyEvent.action == android.view.KeyEvent.ACTION_DOWN &&
                                    (ev.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_DPAD_CENTER ||
                                        ev.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_ENTER)
                                ) {
                                    showSoftKeyboardNow()
                                }
                                false
                            }
                    )
                    if (!com.nothingtube.app.data.DevModeManager.isPasswordConfigured()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Хэш пароля не задан — добавь DEV_PASS_HASH в GitHub Secrets или NT_DEV_CFG в Firebase",
                            color = Color(0xFFFFB300),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp
                        )
                    } else if (lockSeconds > 0) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Слишком много попыток. Подожди $lockSeconds сек...",
                            color = NothingColors.Red,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp
                        )
                    } else if (authError != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = authError ?: "",
                            color = NothingColors.Red,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp
                        )
                    }
                    if (isTvDev) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(NothingColors.SurfaceElevated, CircleShape)
                                .border(1.dp, NothingColors.Border, CircleShape)
                                .tvClickable(shape = CircleShape, scaleOnFocus = 1.03f) { showSoftKeyboardNow() }
                                .padding(vertical = 10.dp)
                        ) {
                            Text(
                                text = "ОТКРЫТЬ КЛАВИАТУРУ",
                                color = NothingColors.White,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.5.sp
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (lockSeconds == 0) NothingColors.Red else NothingColors.SurfaceElevated, CircleShape)
                            .tvClickable(shape = CircleShape, scaleOnFocus = 1.03f, accentColor = Color.White, enabled = lockSeconds == 0) {
                                attemptUnlock()
                            }
                            .padding(vertical = 11.dp)
                    ) {
                        Text(
                            text = "РАЗБЛОКИРОВАТЬ",
                            color = Color.White,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            letterSpacing = 1.sp
                        )
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf("sys" to "СИСТ.", "acl" to "ДОСТУП", "users" to "ЮЗЕРЫ", "net" to "СЕТЬ", "logs" to "ЛОГИ").forEach { (id, lbl) ->
                            val sel = activeTab == id
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(CircleShape)
                                    .background(if (sel) NothingColors.Red else NothingColors.SurfaceElevated)
                                    .border(1.dp, if (sel) NothingColors.Red else NothingColors.Border, CircleShape)
                                    .clickable {
                                        com.nothingtube.app.data.NothingHaptics.tick()
                                        activeTab = id
                                    }
                                    .padding(vertical = 7.dp, horizontal = 4.dp)
                            ) {
                                Text(
                                    text = lbl,
                                    color = if (sel) Color.White else NothingColors.White,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.sp,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                    ) {
                    when (activeTab) {
                        "acl" -> {
                            DevAclTab(
                                devAccent = devAccent,
                                devBtnText = devBtnText
                            )
                        }
                        "sys" -> {
                            val rt = remember(memTick) { Runtime.getRuntime() }
                            val heapUsed = remember(memTick) { rt.totalMemory() - rt.freeMemory() }
                            val heapMax = remember(memTick) { rt.maxMemory() }
                            val nativeUsed = remember(memTick) { android.os.Debug.getNativeHeapAllocatedSize() }
                            val threads = remember(memTick) { Thread.activeCount() }
                            val poolStats = remember(memTick) { com.nothingtube.app.data.NetworkClient.getPoolStats() }

                            Column(
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(NothingColors.SurfaceElevated)
                                    .border(1.dp, NothingColors.Border, RoundedCornerShape(14.dp))
                                    .padding(12.dp)
                            ) {
                                Text(
                                    text = "ПРОИЗВОДИТЕЛЬНОСТЬ И ПОТОКИ",
                                    color = NothingColors.Red,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    letterSpacing = 1.sp
                                )
                                Text(
                                    text = "Heap: ${fmtMb(heapUsed)} / ${fmtMb(heapMax)} • Native: ${fmtMb(nativeUsed)}",
                                    color = NothingColors.White,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp
                                )
                                Text(
                                    text = "Потоков: $threads • OkHttp пул: ${poolStats.first} (idle ${poolStats.second})",
                                    color = NothingColors.TextSecondary,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp
                                )
                                Text(
                                    text = "Плеер: ${com.nothingtube.app.data.YouTubeRepository.lastStreamSource} (${com.nothingtube.app.data.YouTubeRepository.lastStreamLoadMs} мс)",
                                    color = Color(0xFF30D158),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp
                                )
                                val wvVer = remember {
                                    try {
                                        androidx.webkit.WebViewCompat.getCurrentWebViewPackage(context)?.versionName ?: "неизвестно"
                                    } catch (_: Throwable) {
                                        "неизвестно"
                                    }
                                }
                                Text(
                                    text = "Устройство: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} • WebView $wvVer",
                                    color = NothingColors.TextSecondary,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 9.sp
                                )
                                Text(
                                    text = "В клиенте: ${com.nothingtube.app.data.UsageStatsManager.formatDurationRu(stats.totalAppSec)} • Экономия: ${com.nothingtube.app.data.UsageStatsManager.formatDurationRu(stats.sponsorSavedSec)}",
                                    color = NothingColors.TextSecondary,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                DevToggleCard(
                                    title = "Бета-тест обновлений (микрообновления)",
                                    subtitle = if (betaChannel) "Канал BETA: приходят все тестовые сборки и фиксы" else "Канал STABLE: только крупные релизы (как у всех)",
                                    checked = betaChannel,
                                    onCheckedChange = {
                                        com.nothingtube.app.data.DevModeManager.setBetaChannelEnabled(it)
                                        AppSettings.setBetaUpdatesEnabled(it)
                                        com.nothingtube.app.data.AppUpdater.clearSkippedRelease(context)
                                        setStatus(if (it) "Включён BETA-канал • проверяю сборки..." else "Переключено на STABLE-канал")
                                        if (it) com.nothingtube.app.data.AppUpdater.checkForUpdates(context, manual = true)
                                    }
                                )
                                DevToggleCard(
                                    title = "Dev-оверлей (FPS / RAM / Сеть)",
                                    subtitle = "Живой счётчик кадров и памяти сверху экрана",
                                    checked = devOverlay,
                                    onCheckedChange = { com.nothingtube.app.data.DevModeManager.setDevOverlayEnabled(it) }
                                )
                                DevToggleCard(
                                    title = "Турбо-прокрутка (Lite GPU)",
                                    subtitle = "Отключает сетку точек и кроссфейды обложек для макс. FPS",
                                    checked = turboScroll,
                                    onCheckedChange = { com.nothingtube.app.data.DevModeManager.setTurboScrollEnabled(it) }
                                )
                                DevToggleCard(
                                    title = "Быстрый старт без проверки потоков",
                                    subtitle = "Пропускает HTTP Range-пробу в InnerTube (быстрее на хорошем VPN)",
                                    checked = skipProbe,
                                    onCheckedChange = { com.nothingtube.app.data.DevModeManager.setSkipStreamProbe(it) }
                                )
                                DevToggleCard(
                                    title = "Принудительный WebView-плеер",
                                    subtitle = "Открывать видео сразу через WebView без ExoPlayer",
                                    checked = forceWeb,
                                    onCheckedChange = { com.nothingtube.app.data.DevModeManager.setForceWebPlayer(it) }
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(NothingColors.SurfaceElevated)
                                        .border(1.dp, NothingColors.Border, RoundedCornerShape(12.dp))
                                        .clickable {
                                            com.nothingtube.app.data.NothingHaptics.tap()
                                            com.nothingtube.app.data.AppUpdater.checkForUpdates(context, manual = true)
                                            statusNote = "Проверка обновлений на GitHub запущена"
                                        }
                                        .padding(vertical = 10.dp, horizontal = 6.dp)
                                ) {
                                    Text(
                                        text = if (updaterState.isChecking) "ПРОВЕРКА..." else "ПРОВЕРИТЬ OTA",
                                        color = NothingColors.White,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 9.sp
                                    )
                                }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(NothingColors.SurfaceElevated)
                                        .border(1.dp, NothingColors.Border, RoundedCornerShape(12.dp))
                                        .clickable { showPassChange = !showPassChange }
                                        .padding(vertical = 10.dp, horizontal = 6.dp)
                                ) {
                                    Text(
                                        text = if (showPassChange) "СКРЫТЬ ПАРОЛЬ" else "СМЕНИТЬ ПАРОЛЬ",
                                        color = NothingColors.Red,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 9.sp
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(NothingColors.SurfaceElevated)
                                        .border(1.dp, NothingColors.Border, RoundedCornerShape(12.dp))
                                        .clickable {
                                            com.nothingtube.app.data.NothingHaptics.tick()
                                            showBugTracker = true
                                        }
                                        .padding(vertical = 10.dp, horizontal = 6.dp)
                                ) {
                                    Text(
                                        text = "БАГ-ТРЕКЕР (${bugReports.size})",
                                        color = if (bugReports.isNotEmpty()) Color(0xFFFFB300) else NothingColors.White,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 9.sp
                                    )
                                }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(NothingColors.SurfaceElevated)
                                        .border(1.dp, NothingColors.Border, RoundedCornerShape(12.dp))
                                        .clickable {
                                            com.nothingtube.app.data.NothingHaptics.tick()
                                            com.nothingtube.app.data.AppUpdater.clearSkippedRelease(context)
                                            com.nothingtube.app.data.AppUpdater.checkForUpdates(context, manual = true)
                                            statusNote = "Пропуск OTA сброшен • проверяю релизы"
                                        }
                                        .padding(vertical = 10.dp, horizontal = 6.dp)
                                ) {
                                    Text(
                                        text = "СБРОС ПРОПУСКА",
                                        color = NothingColors.White,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 9.sp
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(NothingColors.SurfaceElevated)
                                        .border(1.dp, NothingColors.Border, RoundedCornerShape(12.dp))
                                        .clickable {
                                            scope.launch {
                                                val json = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                                    AppSettings.exportToJson(true)
                                                }
                                                clipboard.setText(androidx.compose.ui.text.AnnotatedString(json))
                                                com.nothingtube.app.data.NothingHaptics.confirm()
                                                setStatus("JSON-бэкап настроек скопирован в буфер")
                                            }
                                        }
                                        .padding(vertical = 10.dp, horizontal = 6.dp)
                                ) {
                                    Text(
                                        text = "БЭКАП В БУФЕР",
                                        color = NothingColors.White,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 9.sp
                                    )
                                }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(NothingColors.SurfaceElevated)
                                        .border(1.dp, NothingColors.Border, RoundedCornerShape(12.dp))
                                        .clickable {
                                            NothingDpiProxy.applyMode(AppSettings.dpiBypassMode.value)
                                            com.nothingtube.app.data.NothingHaptics.confirm()
                                            statusNote = "DPI-прокси перезапущен"
                                            refreshMetrics()
                                        }
                                        .padding(vertical = 10.dp, horizontal = 6.dp)
                                ) {
                                    Text(
                                        text = "РЕСТАРТ DPI",
                                        color = NothingColors.White,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 9.sp
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(NothingColors.SurfaceElevated)
                                        .border(1.dp, NothingColors.Border, RoundedCornerShape(12.dp))
                                        .clickable {
                                            val report = buildDevDiagnosticReport(context, appVersion, audienceStats)
                                            clipboard.setText(androidx.compose.ui.text.AnnotatedString(report))
                                            com.nothingtube.app.data.NothingHaptics.confirm()
                                            statusNote = "Полный отчёт скопирован в буфер"
                                        }
                                        .padding(vertical = 10.dp, horizontal = 6.dp)
                                ) {
                                    Text(
                                        text = "КОПИРОВАТЬ ОТЧЁТ",
                                        color = Color(0xFF30D158),
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 9.sp
                                    )
                                }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(NothingColors.SurfaceElevated)
                                        .border(1.dp, NothingColors.Border, RoundedCornerShape(12.dp))
                                        .clickable {
                                            try {
                                                val report = buildDevDiagnosticReport(context, appVersion, audienceStats)
                                                val shareIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(android.content.Intent.EXTRA_SUBJECT, "NothingTube v$appVersion Report")
                                                    putExtra(android.content.Intent.EXTRA_TEXT, report)
                                                    addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                                }
                                                context.startActivity(android.content.Intent.createChooser(shareIntent, "Отправить отчёт"))
                                            } catch (_: Throwable) {
                                                statusNote = "Не удалось открыть меню отправки"
                                            }
                                        }
                                        .padding(vertical = 10.dp, horizontal = 6.dp)
                                ) {
                                    Text(
                                        text = "ПОДЕЛИТЬСЯ",
                                        color = NothingColors.White,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 9.sp
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(NothingColors.SurfaceElevated)
                                    .border(1.dp, NothingColors.Border, RoundedCornerShape(12.dp))
                                    .clickable {
                                        showTgBotPanel = !showTgBotPanel
                                        if (showTgBotPanel) {
                                            scope.launch {
                                                val (_, cid) = com.nothingtube.app.data.DpiReportSender.syncTelegramConfigFromCloud(context, force = true)
                                                if (cid.isNotBlank() && tgChatIdInput.isBlank()) tgChatIdInput = cid
                                            }
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = "TELEGRAM-БОТ ОТЧЁТОВ ОБХОДА",
                                    color = NothingColors.White,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.5.sp
                                )
                                Text(
                                    text = if (showTgBotPanel) "СКРЫТЬ" else "НАСТРОИТЬ",
                                    color = Color(0xFF30D158),
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.sp
                                )
                            }
                            if (showTgBotPanel) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(7.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(NothingColors.SurfaceElevated)
                                        .border(1.dp, NothingColors.Border, RoundedCornerShape(14.dp))
                                        .padding(10.dp)
                                ) {
                                    Text(
                                        text = if (com.nothingtube.app.data.DpiReportSender.isConfiguredLocally(context)) "Отправка настроена локально (Chat ID: $tgChatIdInput)" else "Вставь HTTPS Webhook URL (рекомендуется) или локальный Bot Token",
                                        color = NothingColors.TextSecondary,
                                        fontSize = 10.sp
                                    )
                                    androidx.compose.material3.OutlinedTextField(
                                        value = tgTokenInput,
                                        onValueChange = { tgTokenInput = it.replace('\r', ' ').replace('\n', ' ').take(512) },
                                        placeholder = { Text("Webhook https://... или Bot Token", color = NothingColors.TextMuted, fontSize = 11.sp) },
                                        singleLine = true,
                                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                                        shape = RoundedCornerShape(11.dp),
                                        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                                            focusedContainerColor = NothingColors.Surface,
                                            unfocusedContainerColor = NothingColors.Surface,
                                            focusedBorderColor = NothingColors.Red,
                                            unfocusedBorderColor = NothingColors.Border,
                                            focusedTextColor = NothingColors.White,
                                            unfocusedTextColor = NothingColors.White,
                                            cursorColor = NothingColors.Red
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    androidx.compose.material3.OutlinedTextField(
                                        value = tgChatIdInput,
                                        onValueChange = { tgChatIdInput = it.replace('\r', ' ').replace('\n', ' ').take(64) },
                                        placeholder = { Text("Chat ID (например, 123456789 или -100...)", color = NothingColors.TextMuted, fontSize = 11.sp) },
                                        singleLine = true,
                                        shape = RoundedCornerShape(11.dp),
                                        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                                            focusedContainerColor = NothingColors.Surface,
                                            unfocusedContainerColor = NothingColors.Surface,
                                            focusedBorderColor = NothingColors.Red,
                                            unfocusedBorderColor = NothingColors.Border,
                                            focusedTextColor = NothingColors.White,
                                            unfocusedTextColor = NothingColors.White,
                                            cursorColor = NothingColors.Red
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(NothingColors.Red)
                                                .clickable(enabled = !tgBusy) {
                                                    tgBusy = true
                                                    scope.launch {
                                                        val res = com.nothingtube.app.data.DpiReportSender.saveTelegramConfigToCloud(context, tgTokenInput, tgChatIdInput)
                                                        statusNote = res.getOrElse { it.message ?: "Ошибка" }
                                                        if (res.isSuccess) tgTokenInput = ""
                                                        tgBusy = false
                                                    }
                                                }
                                                .padding(vertical = 9.dp)
                                        ) {
                                            Text(if (tgBusy) "..." else "СОХРАНИТЬ", color = Color.White, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 9.sp)
                                        }
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(NothingColors.Surface)
                                                .border(1.dp, NothingColors.Border, RoundedCornerShape(10.dp))
                                                .clickable(enabled = !tgBusy) {
                                                    tgBusy = true
                                                    scope.launch {
                                                        val res = com.nothingtube.app.data.DpiReportSender.sendTestBotMessage(context)
                                                        statusNote = res.getOrElse { it.message ?: "Ошибка теста" }
                                                        tgBusy = false
                                                    }
                                                }
                                                .padding(vertical = 9.dp)
                                        ) {
                                            Text("ТЕСТ БОТА", color = NothingColors.White, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 9.sp)
                                        }
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(NothingColors.Surface)
                                                .border(1.dp, NothingColors.Border, RoundedCornerShape(10.dp))
                                                .clickable(enabled = !tgBusy) {
                                                    tgBusy = true
                                                    showDpiCloudList = true
                                                    scope.launch {
                                                        val res = com.nothingtube.app.data.DpiReportSender.fetchCloudDpiReports()
                                                        res.onSuccess { dpiCloudReports = it }
                                                            .onFailure { statusNote = it.message ?: "Ошибка загрузки" }
                                                        tgBusy = false
                                                    }
                                                }
                                                .padding(vertical = 9.dp)
                                        ) {
                                            Text("ОБЛАКО (${dpiCloudReports.size})", color = Color(0xFF30D158), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 8.5.sp)
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(NothingColors.Surface)
                                                .border(1.dp, NothingColors.Border, RoundedCornerShape(10.dp))
                                                .clickable(enabled = !tgBusy) {
                                                    tgBusy = true
                                                    scope.launch {
                                                        val res = com.nothingtube.app.data.DpiReportSender.sendLatestStableDownloadsToTelegram(context)
                                                        statusNote = res.getOrElse { it.message ?: "Ошибка" }
                                                        tgBusy = false
                                                    }
                                                }
                                                .padding(vertical = 9.dp)
                                        ) {
                                            Text("СКАЧИВАНИЯ В TG", color = NothingColors.White, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 8.5.sp)
                                        }
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(NothingColors.Surface)
                                                .border(1.dp, Color(0xFF30D158).copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                                                .clickable(enabled = !tgBusy) {
                                                    tgBusy = true
                                                    showBotInbox = true
                                                    scope.launch {
                                                        val res = com.nothingtube.app.data.DpiReportSender.fetchBotInboxMessages(context, forwardNewToOwner = true)
                                                        res.onSuccess {
                                                            botInbox = it
                                                            statusNote = "Входящих бота: ${it.size} (новые пересланы в Telegram)"
                                                        }.onFailure {
                                                            statusNote = it.message ?: "Ошибка чтения бота"
                                                        }
                                                        tgBusy = false
                                                    }
                                                }
                                                .padding(vertical = 9.dp)
                                        ) {
                                            Text("ВХОДЯЩИЕ БОТА (${botInbox.size})", color = Color(0xFF30D158), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 8.5.sp)
                                        }
                                    }
                                    if (showBotInbox) {
                                        if (botInbox.isEmpty()) {
                                            Text("Сообщений от пользователей в боте пока нет", color = NothingColors.TextMuted, fontSize = 10.sp)
                                        } else {
                                            botInbox.take(8).forEach { msg ->
                                                val isReplying = replyTargetChatId == msg.chatId
                                                Column(
                                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(NothingColors.Surface)
                                                        .padding(8.dp)
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        modifier = Modifier.fillMaxWidth()
                                                    ) {
                                                        val h = if (msg.username.isNotBlank()) " (@${msg.username})" else ""
                                                        Text("${msg.senderName}$h", color = Color(0xFF30D158), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 9.5.sp)
                                                        Text(
                                                            text = if (isReplying) "ОТМЕНА" else "ОТВЕТИТЬ",
                                                            color = NothingColors.Red,
                                                            fontFamily = FontFamily.Monospace,
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 8.5.sp,
                                                            modifier = Modifier.clickable {
                                                                replyTargetChatId = if (isReplying) null else msg.chatId
                                                                replyDraft = ""
                                                            }
                                                        )
                                                    }
                                                    Text(msg.text, color = NothingColors.White, fontSize = 10.5.sp)
                                                    if (isReplying) {
                                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                            androidx.compose.material3.OutlinedTextField(
                                                                value = replyDraft,
                                                                onValueChange = { replyDraft = it.replace('\r', ' ').replace('\n', ' ').take(500) },
                                                                placeholder = { Text("Ответ от имени бота...", color = NothingColors.TextMuted, fontSize = 10.5.sp) },
                                                                singleLine = true,
                                                                shape = RoundedCornerShape(9.dp),
                                                                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                                                                    focusedContainerColor = NothingColors.SurfaceElevated,
                                                                    unfocusedContainerColor = NothingColors.SurfaceElevated,
                                                                    focusedBorderColor = NothingColors.Red,
                                                                    unfocusedBorderColor = NothingColors.Border,
                                                                    focusedTextColor = NothingColors.White,
                                                                    unfocusedTextColor = NothingColors.White,
                                                                    cursorColor = NothingColors.Red
                                                                ),
                                                                modifier = Modifier.weight(1f)
                                                            )
                                                            Box(
                                                                contentAlignment = Alignment.Center,
                                                                modifier = Modifier
                                                                    .clip(RoundedCornerShape(9.dp))
                                                                    .background(NothingColors.Red)
                                                                    .clickable(enabled = !tgBusy && replyDraft.isNotBlank()) {
                                                                        tgBusy = true
                                                                        scope.launch {
                                                                            val r = com.nothingtube.app.data.DpiReportSender.replyViaBot(context, msg.chatId, replyDraft)
                                                                            statusNote = r.getOrElse { it.message ?: "Ошибка ответа" }
                                                                            if (r.isSuccess) {
                                                                                replyDraft = ""
                                                                                replyTargetChatId = null
                                                                            }
                                                                            tgBusy = false
                                                                        }
                                                                    }
                                                                    .padding(horizontal = 10.dp, vertical = 12.dp)
                                                            ) {
                                                                Text("OK", color = Color.White, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    if (showDpiCloudList) {
                                        if (dpiCloudReports.isEmpty()) {
                                            Text("Облачных отчётов об обходе пока нет", color = NothingColors.TextMuted, fontSize = 10.sp)
                                        } else {
                                            dpiCloudReports.take(6).forEach { rep ->
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(NothingColors.Surface)
                                                        .clickable {
                                                            clipboard.setText(androidx.compose.ui.text.AnnotatedString("${rep.device}\n${rep.network} | ${rep.preset}\n${rep.reason}\n${rep.logs}"))
                                                            statusNote = "Отчёт скопирован"
                                                        }
                                                        .padding(8.dp)
                                                ) {
                                                    Text("${rep.network} • ${rep.preset}", color = Color(0xFF30D158), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 9.sp)
                                                    Text(rep.device, color = NothingColors.White, fontSize = 9.5.sp)
                                                    Text(rep.reason, color = NothingColors.TextSecondary, fontSize = 9.sp)
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (showPassChange) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Смена пароля ($cloudPinStatus) • клиентская запись в Firebase закрыта",
                                    color = NothingColors.TextSecondary,
                                    fontSize = 10.sp
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    androidx.compose.material3.OutlinedTextField(
                                        value = newPassInput,
                                        onValueChange = { newPassInput = it.replace('\r', ' ').replace('\n', ' ').take(128) },
                                        placeholder = { Text("От 10 симв. (буквы + цифры)", color = NothingColors.TextMuted, fontSize = 11.5.sp) },
                                        singleLine = true,
                                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                                            focusedContainerColor = NothingColors.SurfaceElevated,
                                            unfocusedContainerColor = NothingColors.SurfaceElevated,
                                            focusedBorderColor = NothingColors.Red,
                                            unfocusedBorderColor = NothingColors.Border,
                                            focusedTextColor = NothingColors.White,
                                            unfocusedTextColor = NothingColors.White,
                                            cursorColor = NothingColors.Red
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(NothingColors.Red)
                                            .clickable(enabled = !savingCloudPass) {
                                                savingCloudPass = true
                                                scope.launch {
                                                    val res = com.nothingtube.app.data.DevModeManager.changePasswordGlobal(newPassInput)
                                                    res.onSuccess { msg ->
                                                        val cloudJson = com.nothingtube.app.data.DevModeManager.lastGeneratedCloudConfigJson
                                                        if (cloudJson.isNotBlank()) {
                                                            clipboard.setText(androidx.compose.ui.text.AnnotatedString(cloudJson))
                                                        }
                                                        newPassInput = ""
                                                        showPassChange = false
                                                        statusNote = msg
                                                        com.nothingtube.app.data.NothingHaptics.confirm()
                                                    }.onFailure { err ->
                                                        statusNote = err.message ?: "Ошибка смены пароля"
                                                    }
                                                    savingCloudPass = false
                                                }
                                            }
                                            .padding(horizontal = 12.dp, vertical = 14.dp)
                                    ) {
                                        Text(if (savingCloudPass) "..." else "OK", color = Color.White, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                        "users" -> {
                            DevAudienceTab(
                                stats = audienceStats,
                                isLoading = audienceLoading,
                                errorText = audienceError,
                                onRefresh = { loadAudience() }
                            )
                        }
                        "net" -> {
                            val netStats = remember(memTick) { com.nothingtube.app.data.NetworkClient.getNetStats() }
                            val cookieCount = remember(memTick) {
                                com.nothingtube.app.data.YouTubeAuthManager.getCookieString()
                                    ?.split(";")?.count { it.contains("=") } ?: 0
                            }
                            val netTransport = when {
                                vpnNow -> "VPN активен"
                                effDpi != "off" -> "DPI: ${AppSettings.dpiModeLabel(effDpi)} (:${NothingDpiProxy.localPort})"
                                else -> "Прямое соединение"
                            }

                            Column(
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(NothingColors.SurfaceElevated)
                                    .border(1.dp, NothingColors.Border, RoundedCornerShape(14.dp))
                                    .padding(12.dp)
                            ) {
                                Text(
                                    text = "СЕТЬ И СЕССИЯ",
                                    color = NothingColors.Red,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp
                                )
                                Text(
                                    text = "Транспорт: $netTransport",
                                    color = NothingColors.White,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp
                                )
                                Text(
                                    text = "Запросов: ${netStats.first} • Ошибок: ${netStats.second} • Средн. пинг: ${netStats.third} мс",
                                    color = NothingColors.TextSecondary,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp
                                )
                                Text(
                                    text = "Google: ${if (com.nothingtube.app.data.YouTubeAuthManager.isLoggedIn()) "АВТОРИЗОВАН ($cookieCount cookies)" else "НЕТ СЕССИИ"}",
                                    color = if (com.nothingtube.app.data.YouTubeAuthManager.isLoggedIn()) Color(0xFF30D158) else NothingColors.Red,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Column(
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(NothingColors.SurfaceElevated)
                                    .border(1.dp, NothingColors.Border, RoundedCornerShape(14.dp))
                                    .padding(12.dp)
                            ) {
                                Text(
                                    text = "ХРАНИЛИЩЕ И КЭШИ",
                                    color = NothingColors.Red,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp
                                )
                                Text(
                                    text = "Обложки (диск): ${fmtMb(thumbCacheBytes)} • APK-кэш: ${fmtMb(apkCacheBytes)}",
                                    color = NothingColors.White,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp
                                )
                                Text(
                                    text = "Потоков в кэше: ${com.nothingtube.app.data.YouTubeRepository.getStreamCacheSize()} • DNS записей: ${NothingDpiProxy.getDnsCacheSize()}",
                                    color = NothingColors.TextSecondary,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(NothingColors.SurfaceElevated)
                                        .border(1.dp, NothingColors.Border, RoundedCornerShape(12.dp))
                                        .clickable(enabled = !diagRunning) {
                                            diagRunning = true
                                            scope.launch {
                                                diagLines = com.nothingtube.app.data.NetworkClient.runDiagnostics()
                                                refreshMetrics()
                                                diagRunning = false
                                            }
                                        }
                                        .padding(vertical = 10.dp, horizontal = 6.dp)
                                ) {
                                    Text(
                                        text = if (diagRunning) "ПРОВЕРКА..." else "ТЕСТ СЕТИ",
                                        color = NothingColors.White,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 9.sp
                                    )
                                }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(NothingColors.SurfaceElevated)
                                        .border(1.dp, NothingColors.Border, RoundedCornerShape(12.dp))
                                        .clickable {
                                            val ok = com.nothingtube.app.data.YouTubeAuthManager.syncFromCookieManager()
                                            statusNote = if (ok) "Cookies Google синхронизированы" else "Активных cookies входа не найдено"
                                            refreshMetrics()
                                        }
                                        .padding(vertical = 10.dp, horizontal = 6.dp)
                                ) {
                                    Text(
                                        text = "СИНК COOKIES",
                                        color = NothingColors.White,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 9.sp
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(NothingColors.SurfaceElevated)
                                        .border(1.dp, NothingColors.Border, RoundedCornerShape(12.dp))
                                        .clickable {
                                            scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                                NothingImageLoader.clearAllCaches(context)
                                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                                    com.nothingtube.app.data.NothingHaptics.confirm()
                                                    setStatus("Кэш обложек очищен")
                                                    refreshMetrics()
                                                }
                                            }
                                        }
                                        .padding(vertical = 10.dp, horizontal = 6.dp)
                                ) {
                                    Text(
                                        text = "ЧИСТИТЬ ОБЛОЖКИ",
                                        color = NothingColors.White,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 9.sp
                                    )
                                }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(NothingColors.SurfaceElevated)
                                        .border(1.dp, NothingColors.Red.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                                        .clickable {
                                            scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                                NothingImageLoader.clearAllCaches(context)
                                                com.nothingtube.app.data.SponsorBlockApi.clearCache()
                                                com.nothingtube.app.data.YouTubeRepository.clearStreamCache()
                                                com.nothingtube.app.data.YouTubeInteractionsApi.clearSessionCaches()
                                                NothingDpiProxy.clearDnsCache()
                                                com.nothingtube.app.data.AppUpdater.cleanupOldApks(context)
                                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                                    com.nothingtube.app.data.NothingHaptics.confirm()
                                                    setStatus("Все кэши очищены")
                                                    refreshMetrics()
                                                }
                                            }
                                        }
                                        .padding(vertical = 10.dp, horizontal = 6.dp)
                                ) {
                                    Text(
                                        text = "СБРОС ВСЕХ КЭШЕЙ",
                                        color = NothingColors.Red,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 9.sp
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(NothingColors.SurfaceElevated)
                                        .border(1.dp, NothingColors.Border, RoundedCornerShape(12.dp))
                                        .clickable {
                                            scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                                val ok = try {
                                                    val wvCache = java.io.File(context.cacheDir, "WebView")
                                                    if (wvCache.exists()) wvCache.deleteRecursively()
                                                    true
                                                } catch (_: Throwable) {
                                                    false
                                                }
                                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                                    if (ok) {
                                                        com.nothingtube.app.data.NothingHaptics.confirm()
                                                        setStatus("Кэш WebView очищен (вход Google сохранён)")
                                                    } else {
                                                        setStatus("Ошибка очистки кэша WebView", isErr = true)
                                                    }
                                                }
                                            }
                                        }
                                        .padding(vertical = 10.dp, horizontal = 6.dp)
                                ) {
                                    Text(
                                        text = "КЭШ WEBVIEW",
                                        color = NothingColors.White,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 9.sp
                                    )
                                }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(NothingColors.SurfaceElevated)
                                        .border(1.dp, NothingColors.Border, RoundedCornerShape(12.dp))
                                        .clickable {
                                            System.gc()
                                            com.nothingtube.app.data.NothingHaptics.tick()
                                            refreshMetrics()
                                            statusNote = "Сборка мусора (GC) выполнена"
                                        }
                                        .padding(vertical = 10.dp, horizontal = 6.dp)
                                ) {
                                    Text(
                                        text = "ВЫЗВАТЬ GC",
                                        color = NothingColors.White,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 9.sp
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            DevStreamTesterCard(
                                onOpenVideo = { targetUrl ->
                                    val ok = com.nothingtube.app.data.IncomingLinkHandler.openInternalUrl(targetUrl)
                                    if (ok) {
                                        onDismiss()
                                    } else {
                                        setStatus("Не удалось распознать ссылку YouTube", isErr = true)
                                    }
                                },
                                onLogUpdate = { refreshMetrics() }
                            )

                            if (diagLines.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(NothingColors.SurfaceElevated)
                                        .padding(10.dp)
                                ) {
                                    diagLines.forEach { line ->
                                        Text(
                                            text = line,
                                            color = if (line.contains("ОШИБКА")) NothingColors.Red else Color(0xFF30D158),
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 10.sp
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(NothingColors.SurfaceElevated)
                                        .border(1.dp, if (confirmResetStats) NothingColors.Red else NothingColors.Border, RoundedCornerShape(12.dp))
                                        .clickable {
                                            if (!confirmResetStats) {
                                                confirmResetStats = true
                                                statusNote = "Нажми ещё раз для сброса статистики"
                                            } else {
                                                confirmResetStats = false
                                                com.nothingtube.app.data.UsageStatsManager.resetStats()
                                                statusNote = "Статистика сброшена"
                                                refreshMetrics()
                                            }
                                        }
                                        .padding(vertical = 9.dp, horizontal = 6.dp)
                                ) {
                                    Text(
                                        text = if (confirmResetStats) "ПОДТВЕРДИТЬ?" else "СБРОС СТАТ.",
                                        color = if (confirmResetStats) NothingColors.Red else NothingColors.White,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 9.sp
                                    )
                                }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(NothingColors.SurfaceElevated)
                                        .border(1.dp, if (confirmCrashTest) NothingColors.Red else NothingColors.Border, RoundedCornerShape(12.dp))
                                        .clickable {
                                            if (!confirmCrashTest) {
                                                confirmCrashTest = true
                                                statusNote = "Нажми ещё раз для теста краша"
                                            } else {
                                                throw RuntimeException("DevMode manual test crash")
                                            }
                                        }
                                        .padding(vertical = 9.dp, horizontal = 6.dp)
                                ) {
                                    Text(
                                        text = if (confirmCrashTest) "УРОНИТЬ APP?" else "ТЕСТ КРАША",
                                        color = if (confirmCrashTest) NothingColors.Red else NothingColors.TextSecondary,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 9.sp
                                    )
                                }
                            }
                        }
                        else -> {
                            DevLogsTab(
                                logs = logs,
                                logFilter = logFilter,
                                onLogFilterChange = { logFilter = it },
                                logSearch = logSearch,
                                onLogSearchChange = { logSearch = it },
                                bugReports = bugReports,
                                devAccent = devAccent,
                                devBtnText = devBtnText,
                                onOpenBugTracker = { showBugTracker = true },
                                onRefresh = { refreshMetrics() },
                                onStatus = { setStatus(it) }
                            )
                        }
                    }
                    }

                    if (statusNote != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        val looksErr = statusIsError || statusNote?.startsWith("Ошибка", ignoreCase = true) == true || statusNote?.startsWith("Не удалось", ignoreCase = true) == true
                        Text(
                            text = statusNote ?: "",
                            color = if (looksErr) NothingColors.Red else Color(0xFF30D158),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .clip(CircleShape)
                                .background(NothingColors.SurfaceElevated)
                                .border(1.dp, NothingColors.Border, CircleShape)
                                .clickable {
                                    com.nothingtube.app.data.DevModeManager.lockSession()
                                    onDismiss()
                                }
                                .padding(vertical = 10.dp)
                        ) {
                            Text(
                                text = "ВЫЙТИ",
                                color = NothingColors.TextSecondary,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                letterSpacing = 0.8.sp
                            )
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1.6f)
                                .clip(CircleShape)
                                .background(NothingColors.Red)
                                .clickable(onClick = onDismiss)
                                .padding(vertical = 10.dp)
                        ) {
                            Text(
                                text = "ЗАКРЫТЬ",
                                color = devBtnText,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                letterSpacing = 1.sp
                            )
                        }
                    }
                }
            }
        }
        }
    }
    if (showBugTracker) {
        CrashTrackerDialog(onDismiss = { showBugTracker = false })
    }
}

@Composable
private fun DevBadgeColorStudio(
    badgeLabel: String,
    onBadgeLabelChange: (String) -> Unit,
    iconKey: String,
    onIconKeyChange: (String) -> Unit,
    color1Hex: String,
    color2Hex: String,
    onColorsChange: (String, String) -> Unit,
    previewAuthor: String
) {
    var activeStop by remember { mutableStateOf(1) }
    var showPicker by remember { mutableStateOf(false) }
    val gradientPresets = listOf(
        Triple("TikTok", "#FE2C55", "#25F4EE"),
        Triple("Gold", "#F59E0B", "#FDE047"),
        Triple("Ruby", "#FF1744", "#FF6D00"),
        Triple("Cyber", "#8B5CF6", "#EC4899"),
        Triple("Mint", "#10B981", "#06B6D4"),
        Triple("Ocean", "#2563EB", "#38BDF8"),
        Triple("Dark", "#27272A", "#52525B"),
        Triple("Pearl", "#F8FAFC", "#CBD5E1")
    )
    val iconChoices = listOf(
        "none" to "Без",
        "crown" to "VIP",
        "bolt" to "Ток",
        "check" to "Галочка",
        "star" to "Звезда",
        "fire" to "Огонь",
        "shield" to "Щит",
        "spark" to "Искра"
    )
    val colorSpec = "$color1Hex-$color2Hex"
    val previewSpec = if (badgeLabel.isNotBlank()) "custom:$iconKey:${badgeLabel.trim()}|$colorSpec" else ""
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(NothingColors.SurfaceElevated)
                .border(1.dp, NothingColors.Border, RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            YouTubeAvatar(name = previewAuthor.ifBlank { "U" }, avatarUrl = null, size = 30.dp, fontSize = 12.sp)
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        text = previewAuthor.trim().ifBlank { "@username" },
                        color = NothingColors.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        maxLines = 1
                    )
                    if (previewSpec.isNotBlank()) {
                        PremiumCommentBadge(badgeSpec = previewSpec)
                    }
                }
                Text("Крутое видео! Превью бейджа в комментариях", color = NothingColors.TextSecondary, fontSize = 11.sp, maxLines = 1)
            }
        }
        androidx.compose.material3.OutlinedTextField(
            value = badgeLabel,
            onValueChange = { onBadgeLabelChange(it.take(15)) },
            singleLine = true,
            placeholder = { Text("Текст бейджа (пусто = без бейджа)", color = NothingColors.TextMuted, fontSize = 12.sp) },
            shape = RoundedCornerShape(12.dp),
            colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                focusedContainerColor = NothingColors.SurfaceElevated,
                unfocusedContainerColor = NothingColors.SurfaceElevated,
                focusedBorderColor = NothingColors.Red,
                unfocusedBorderColor = NothingColors.Border,
                focusedTextColor = NothingColors.White,
                unfocusedTextColor = NothingColors.White,
                cursorColor = NothingColors.Red
            ),
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
        ) {
            iconChoices.forEach { (id, lbl) ->
                val sel = iconKey == id
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (sel) NothingColors.Red else NothingColors.SurfaceElevated)
                        .border(1.dp, if (sel) NothingColors.Red else NothingColors.Border, CircleShape)
                        .clickable {
                            com.nothingtube.app.data.NothingHaptics.tick()
                            onIconKeyChange(id)
                        }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(lbl, color = if (sel) Color.White else NothingColors.White, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
        ) {
            gradientPresets.forEach { (title, c1, c2) ->
                val col1 = Color(android.graphics.Color.parseColor(c1))
                val col2 = Color(android.graphics.Color.parseColor(c2))
                val sel = color1Hex.equals(c1, true) && color2Hex.equals(c2, true)
                val fg = if (((0.2126f * col1.red + 0.7152f * col1.green + 0.0722f * col1.blue) + (0.2126f * col2.red + 0.7152f * col2.green + 0.0722f * col2.blue)) * 0.5f > 0.64f) Color.Black else Color.White
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(col1, col2)))
                        .border(if (sel) 2.dp else 1.dp, if (sel) Color.White else Color(0x33FFFFFF), RoundedCornerShape(9.dp))
                        .clickable {
                            com.nothingtube.app.data.NothingHaptics.tick()
                            onColorsChange(c1, c2)
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(title, color = fg, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            val c1Val = try { Color(android.graphics.Color.parseColor(color1Hex)) } catch (_: Throwable) { Color(0xFFFE2C55) }
            val c2Val = try { Color(android.graphics.Color.parseColor(color2Hex)) } catch (_: Throwable) { Color(0xFF25F4EE) }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(NothingColors.SurfaceElevated)
                    .border(1.dp, if (showPicker && activeStop == 1) NothingColors.Red else NothingColors.Border, RoundedCornerShape(10.dp))
                    .clickable {
                        activeStop = 1
                        showPicker = if (showPicker && activeStop == 1) false else true
                    }
                    .padding(vertical = 7.dp, horizontal = 8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(c1Val).border(1.dp, Color.White, CircleShape))
                    Text("Цвет 1", color = NothingColors.White, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(NothingColors.SurfaceElevated)
                    .border(1.dp, if (showPicker && activeStop == 2) NothingColors.Red else NothingColors.Border, RoundedCornerShape(10.dp))
                    .clickable {
                        activeStop = 2
                        showPicker = if (showPicker && activeStop == 2) false else true
                    }
                    .padding(vertical = 7.dp, horizontal = 8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(c2Val).border(1.dp, Color.White, CircleShape))
                    Text("Цвет 2", color = NothingColors.White, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(NothingColors.SurfaceElevated)
                    .border(1.dp, NothingColors.Border, RoundedCornerShape(10.dp))
                    .clickable {
                        com.nothingtube.app.data.NothingHaptics.tick()
                        onColorsChange(color1Hex, color1Hex)
                    }
                    .padding(vertical = 7.dp, horizontal = 10.dp)
            ) {
                Text("Моно", color = NothingColors.TextSecondary, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        if (showPicker) {
            val curHex = if (activeStop == 1) color1Hex else color2Hex
            val curArgb = try { (android.graphics.Color.parseColor(curHex).toLong() and 0x00FFFFFFL) or 0xFF000000L } catch (_: Throwable) { 0xFFFE2C55L }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(NothingColors.SurfaceElevated)
                    .border(1.dp, NothingColors.Border, RoundedCornerShape(14.dp))
                    .padding(10.dp)
            ) {
                FullColorPalettePicker(
                    selectedAccentId = "custom",
                    currentArgb = curArgb,
                    liveColor = Color(curArgb),
                    showPresets = false,
                    onSelectPreset = {},
                    onPickCustomArgb = { argb ->
                        val hex = String.format(java.util.Locale.US, "#%06X", argb and 0x00FFFFFFL)
                        if (activeStop == 1) onColorsChange(hex, color2Hex) else onColorsChange(color1Hex, hex)
                    }
                )
            }
        }
    }
}

@Composable
private fun DevAclTab(
    devAccent: Color,
    devBtnText: Color
) {
    val scope = rememberCoroutineScope()
    val aclEntries by com.nothingtube.app.data.DevModeManager.userAcl.collectAsState()
    val friendsList by com.nothingtube.app.data.SocialFriendsManager.friends.collectAsState()
    val myFc by com.nothingtube.app.data.SocialFriendsManager.myFriendCode.collectAsState()
    val activeAcc by com.nothingtube.app.data.YouTubeAuthManager.activeAccount.collectAsState()
    val cloudProfStatus by com.nothingtube.app.data.CloudProfileManager.syncStatus.collectAsState()
    var subMode by remember { mutableStateOf("users") }
    var aclTarget by remember { mutableStateOf("") }
    var aclLabel by remember { mutableStateOf("VIP") }
    var aclIcon by remember { mutableStateOf("crown") }
    var aclColor1 by remember { mutableStateOf("#F59E0B") }
    var aclColor2 by remember { mutableStateOf("#FDE047") }
    var aclBeta by remember { mutableStateOf(true) }
    var aclSearch by remember { mutableStateOf("") }
    var aclBusy by remember { mutableStateOf(false) }
    var aclNote by remember { mutableStateOf<String?>(null) }
    var baseBadgeType by remember { mutableStateOf("dev") }
    var baseLabel by remember { mutableStateOf("DEV") }
    var baseIcon by remember { mutableStateOf("bolt") }
    var baseColor1 by remember { mutableStateOf("#FF1744") }
    var baseColor2 by remember { mutableStateOf("#FF6D00") }

    fun loadBaseStyle(type: String) {
        baseBadgeType = type
        val v = com.nothingtube.app.data.DevModeManager.resolveBadgeVisual(type)
        baseLabel = v.label
        baseIcon = v.iconKey
        baseColor1 = v.startHex
        baseColor2 = v.endHex
    }

    val userEntries = remember(aclEntries) {
        aclEntries.filterNot { com.nothingtube.app.data.DevModeManager.isSystemStyleTarget(it.rawTarget) }
    }
    val filteredAcl = remember(userEntries, aclSearch) {
        val q = aclSearch.trim()
        if (q.isEmpty()) userEntries else userEntries.filter {
            it.rawTarget.contains(q, true) || it.badge.contains(q, true)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(NothingColors.SurfaceElevated)
                .border(1.dp, NothingColors.Border, RoundedCornerShape(14.dp))
                .padding(11.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("ЕДИНЫЙ ПРОФИЛЬ", color = devAccent, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                Text(
                    text = "СИНК",
                    color = Color(0xFF30D158),
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    modifier = Modifier.clickable {
                        activeAcc?.let { a ->
                            com.nothingtube.app.data.CloudProfileManager.syncForGoogleAccountAsync(a.name, a.handle, a.avatarUrl, force = true)
                            aclNote = "Синхронизация профиля запущена"
                        }
                    }
                )
            }
            Text(
                text = "Твой ID: ${com.nothingtube.app.data.DevModeManager.getCurrentUserIdentifiersSummary()}",
                color = NothingColors.White,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.5.sp
            )
            Text(cloudProfStatus.ifBlank { "Локальный режим" }, color = Color(0xFF30D158), fontFamily = FontFamily.Monospace, fontSize = 10.sp)
        }

        SmoothSegmentedControl(
            options = listOf("users" to "Юзеры", "invites" to "Ссылки", "base" to "Базовые"),
            selectedId = subMode,
            onSelect = {
                subMode = it
                if (it == "base") loadBaseStyle(baseBadgeType)
                if (it == "invites") com.nothingtube.app.data.DevModeManager.syncInvitesAsync()
            }
        )

        if (subMode == "invites") {
            DevInvitesSubTab(devBtnText = devBtnText)
        } else if (subMode == "base") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                listOf("dev" to "DEV", "beta" to "BETA", "nt" to "NT").forEach { (id, lbl) ->
                    val sel = baseBadgeType == id
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(if (sel) NothingColors.Red else NothingColors.SurfaceElevated)
                            .border(1.dp, if (sel) NothingColors.Red else NothingColors.Border, CircleShape)
                            .clickable {
                                com.nothingtube.app.data.NothingHaptics.tick()
                                loadBaseStyle(id)
                            }
                            .padding(vertical = 7.dp)
                    ) {
                        Text(lbl, color = if (sel) Color.White else NothingColors.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                }
            }
            DevBadgeColorStudio(
                badgeLabel = baseLabel,
                onBadgeLabelChange = { baseLabel = it },
                iconKey = baseIcon,
                onIconKeyChange = { baseIcon = it },
                color1Hex = baseColor1,
                color2Hex = baseColor2,
                onColorsChange = { c1, c2 -> baseColor1 = c1; baseColor2 = c2 },
                previewAuthor = activeAcc?.handle?.ifBlank { activeAcc?.name } ?: "@NothingUser"
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (aclBusy) NothingColors.Border else NothingColors.Red)
                    .clickable(enabled = !aclBusy) {
                        com.nothingtube.app.data.NothingHaptics.confirm()
                        aclBusy = true
                        aclNote = null
                        scope.launch {
                            val res = com.nothingtube.app.data.DevModeManager.saveGlobalBadgeStyle(
                                badgeType = baseBadgeType,
                                label = baseLabel,
                                iconKey = baseIcon,
                                colorSpec = "$baseColor1-$baseColor2"
                            )
                            aclBusy = false
                            aclNote = res.fold({ "Стиль ${baseBadgeType.uppercase()} сохранён для всех!" }, { "Ошибка: ${it.message}" })
                        }
                    }
                    .padding(vertical = 10.dp)
            ) {
                Text(
                    text = if (aclBusy) "СОХРАНЕНИЕ..." else "ПРИМЕНИТЬ ДЛЯ ВСЕХ (${baseBadgeType.uppercase()})",
                    color = devBtnText,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.5.sp
                )
            }
        } else {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
            ) {
                val selfTarget = activeAcc?.handle?.takeIf { it.isNotBlank() } ?: myFc.takeIf { it.length == 6 }?.let { "USR$it" }.orEmpty()
                if (selfTarget.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(NothingColors.Red.copy(alpha = 0.2f))
                            .border(1.dp, NothingColors.Red.copy(alpha = 0.6f), CircleShape)
                            .clickable { aclTarget = selfTarget }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text("Я: $selfTarget", color = NothingColors.White, fontFamily = FontFamily.Monospace, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
                friendsList.take(8).forEach { fr ->
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(NothingColors.SurfaceElevated)
                            .border(1.dp, NothingColors.Border, CircleShape)
                            .clickable { aclTarget = "USR${fr.code}" }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text("${fr.name} (${fr.code})", color = NothingColors.White, fontSize = 10.5.sp)
                    }
                }
            }
            androidx.compose.material3.OutlinedTextField(
                value = aclTarget,
                onValueChange = { aclTarget = it.replace('\r', ' ').replace('\n', ' ').take(80) },
                singleLine = true,
                placeholder = { Text("@ник, имя или USRxxxxxx", color = NothingColors.TextMuted, fontSize = 12.sp) },
                shape = RoundedCornerShape(12.dp),
                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = NothingColors.SurfaceElevated,
                    unfocusedContainerColor = NothingColors.SurfaceElevated,
                    focusedBorderColor = NothingColors.Red,
                    unfocusedBorderColor = NothingColors.Border,
                    focusedTextColor = NothingColors.White,
                    unfocusedTextColor = NothingColors.White,
                    cursorColor = NothingColors.Red
                ),
                modifier = Modifier.fillMaxWidth()
            )
            DevBadgeColorStudio(
                badgeLabel = aclLabel,
                onBadgeLabelChange = { aclLabel = it },
                iconKey = aclIcon,
                onIconKeyChange = { aclIcon = it },
                color1Hex = aclColor1,
                color2Hex = aclColor2,
                onColorsChange = { c1, c2 -> aclColor1 = c1; aclColor2 = c2 },
                previewAuthor = aclTarget.ifBlank { "@username" }
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(NothingColors.SurfaceElevated)
                    .border(1.dp, if (aclBeta) Color(0xFF7C3AED) else NothingColors.Border, RoundedCornerShape(12.dp))
                    .clickable { aclBeta = !aclBeta }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text("Разрешить бета-обновления", color = NothingColors.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                IosSwitch(checked = aclBeta, onCheckedChange = { aclBeta = it }, checkedTrackColor = Color(0xFF7C3AED))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (aclBusy) NothingColors.Border else NothingColors.Red)
                        .clickable(enabled = !aclBusy) {
                            com.nothingtube.app.data.NothingHaptics.confirm()
                            aclBusy = true
                            aclNote = null
                            val encodedBadge = if (aclLabel.trim().isNotBlank()) "$aclIcon:${aclLabel.trim()}" else ""
                            scope.launch {
                                val res = com.nothingtube.app.data.DevModeManager.saveUserAclEntry(
                                    rawTarget = aclTarget,
                                    badge = encodedBadge,
                                    colorHex = "$aclColor1-$aclColor2",
                                    beta = aclBeta
                                )
                                aclBusy = false
                                aclNote = res.fold(
                                    onSuccess = { msg -> aclTarget = ""; msg },
                                    onFailure = { err -> "Ошибка: ${err.message ?: "не удалось сохранить"}" }
                                )
                            }
                        }
                        .padding(vertical = 10.dp)
                ) {
                    Text(if (aclBusy) "СОХРАНЕНИЕ..." else "СОХРАНИТЬ", color = devBtnText, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(NothingColors.SurfaceElevated)
                        .border(1.dp, NothingColors.Border, RoundedCornerShape(12.dp))
                        .clickable {
                            com.nothingtube.app.data.NothingHaptics.tick()
                            com.nothingtube.app.data.DevModeManager.syncUserAclAsync()
                            aclNote = "Список обновлён"
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text("↻", color = NothingColors.White, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
            if (userEntries.size > 3) {
                androidx.compose.material3.OutlinedTextField(
                    value = aclSearch,
                    onValueChange = { aclSearch = it.replace('\r', ' ').replace('\n', ' ').take(80) },
                    singleLine = true,
                    placeholder = { Text("Поиск по списку...", color = NothingColors.TextMuted, fontSize = 11.5.sp) },
                    shape = RoundedCornerShape(12.dp),
                    colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = NothingColors.SurfaceElevated,
                        unfocusedContainerColor = NothingColors.SurfaceElevated,
                        focusedBorderColor = NothingColors.Red,
                        unfocusedBorderColor = NothingColors.Border,
                        focusedTextColor = NothingColors.White,
                        unfocusedTextColor = NothingColors.White,
                        cursorColor = NothingColors.Red
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Text("СПИСОК (${filteredAcl.size}/${userEntries.size})", color = NothingColors.TextMuted, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 10.sp)
            if (filteredAcl.isEmpty()) {
                Text(
                    text = if (userEntries.isEmpty()) "Пока никому не выдан бейдж или бета-доступ" else "Ничего не найдено",
                    color = NothingColors.TextMuted,
                    fontSize = 11.sp
                )
            } else {
                filteredAcl.forEach { entry ->
                    val badgeSpec = if (entry.badge.isNotBlank()) {
                        if (entry.colorHex.isNotBlank()) "custom:${entry.badge}|${entry.colorHex}" else "custom:${entry.badge}"
                    } else ""
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(11.dp))
                            .background(NothingColors.SurfaceElevated)
                            .border(1.dp, NothingColors.Border, RoundedCornerShape(11.dp))
                            .clickable {
                                aclTarget = entry.rawTarget
                                val (ik, lb) = com.nothingtube.app.data.DevModeManager.splitBadgeIconAndLabel(entry.badge)
                                aclIcon = ik
                                aclLabel = lb
                                val v = com.nothingtube.app.data.DevModeManager.resolveBadgeVisual(badgeSpec.ifBlank { "custom:VIP" })
                                aclColor1 = v.startHex
                                aclColor2 = v.endHex
                                aclBeta = entry.beta
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = entry.rawTarget,
                            color = NothingColors.White,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (badgeSpec.isNotBlank()) {
                            PremiumCommentBadge(badgeSpec = badgeSpec)
                        }
                        if (entry.beta) {
                            PremiumCommentBadge(badgeSpec = "beta")
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0x33D71921))
                                .clickable {
                                    com.nothingtube.app.data.NothingHaptics.tick()
                                    scope.launch {
                                        val r = com.nothingtube.app.data.DevModeManager.deleteUserAclEntry(entry.key)
                                        aclNote = r.fold({ it }, { "Ошибка: ${it.message}" })
                                    }
                                }
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text("✕", color = NothingColors.Red, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                        }
                    }
                }
            }
        }
        if (aclNote != null) {
            Text(
                text = aclNote ?: "",
                color = if (aclNote?.startsWith("Ошибка") == true) NothingColors.Red else Color(0xFF4ADE80),
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp
            )
        }
    }
}

@Composable
private fun DevInvitesSubTab(
    devBtnText: Color
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val invites by com.nothingtube.app.data.DevModeManager.invites.collectAsState()
    var invLabel by remember { mutableStateOf("BETA") }
    var invIcon by remember { mutableStateOf("spark") }
    var invColor1 by remember { mutableStateOf("#7C3AED") }
    var invColor2 by remember { mutableStateOf("#06B6D4") }
    var invBeta by remember { mutableStateOf(true) }
    var invMaxUses by remember { mutableStateOf(1) }
    var invNote by remember { mutableStateOf("") }
    var invBusy by remember { mutableStateOf(false) }
    var invStatus by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        com.nothingtube.app.data.DevModeManager.syncInvitesAsync()
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        DevBadgeColorStudio(
            badgeLabel = invLabel,
            onBadgeLabelChange = { invLabel = it },
            iconKey = invIcon,
            onIconKeyChange = { invIcon = it },
            color1Hex = invColor1,
            color2Hex = invColor2,
            onColorsChange = { c1, c2 -> invColor1 = c1; invColor2 = c2 },
            previewAuthor = "@Тестер"
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(NothingColors.SurfaceElevated)
                .border(1.dp, if (invBeta) Color(0xFF7C3AED) else NothingColors.Border, RoundedCornerShape(12.dp))
                .clickable { invBeta = !invBeta }
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text("Разрешить бета-обновления", color = NothingColors.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            IosSwitch(checked = invBeta, onCheckedChange = { invBeta = it }, checkedTrackColor = Color(0xFF7C3AED))
        }
        Text(
            text = "Лимит активаций (сколько человек смогут открыть ссылку):",
            color = NothingColors.TextSecondary,
            fontSize = 11.sp
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            listOf(1 to "1 раз", 5 to "5 раз", 20 to "20 раз", 0 to "∞").forEach { (lim, lbl) ->
                val sel = invMaxUses == lim
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(if (sel) NothingColors.Red else NothingColors.SurfaceElevated)
                        .border(1.dp, if (sel) NothingColors.Red else NothingColors.Border, CircleShape)
                        .clickable {
                            com.nothingtube.app.data.NothingHaptics.tick()
                            invMaxUses = lim
                        }
                        .padding(vertical = 7.dp)
                ) {
                    Text(lbl, color = if (sel) Color.White else NothingColors.White, fontWeight = FontWeight.Bold, fontSize = 10.5.sp)
                }
            }
        }
        androidx.compose.material3.OutlinedTextField(
            value = invNote,
            onValueChange = { invNote = it.take(40) },
            singleLine = true,
            placeholder = { Text("Заметка (для кого ссылка)", color = NothingColors.TextMuted, fontSize = 12.sp) },
            shape = RoundedCornerShape(12.dp),
            colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                focusedContainerColor = NothingColors.SurfaceElevated,
                unfocusedContainerColor = NothingColors.SurfaceElevated,
                focusedBorderColor = NothingColors.Red,
                unfocusedBorderColor = NothingColors.Border,
                focusedTextColor = NothingColors.White,
                unfocusedTextColor = NothingColors.White,
                cursorColor = NothingColors.Red
            ),
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (invBusy) NothingColors.Border else NothingColors.Red)
                    .clickable(enabled = !invBusy) {
                        com.nothingtube.app.data.NothingHaptics.confirm()
                        invBusy = true
                        invStatus = null
                        val encodedBadge = if (invLabel.trim().isNotBlank()) "$invIcon:${invLabel.trim()}" else ""
                        scope.launch {
                            val res = com.nothingtube.app.data.DevModeManager.createInviteLink(
                                badge = encodedBadge,
                                colorHex = "$invColor1-$invColor2",
                                beta = invBeta,
                                maxUses = invMaxUses,
                                note = invNote
                            )
                            invBusy = false
                            res.onSuccess { created ->
                                invNote = ""
                                clipboard.setText(androidx.compose.ui.text.AnnotatedString(com.nothingtube.app.data.DevModeManager.buildInviteShareText(created)))
                                invStatus = "Создано и скопировано: ${com.nothingtube.app.data.DevModeManager.buildInviteUrl(created.code)}"
                            }.onFailure { err ->
                                invStatus = "Ошибка: ${err.message ?: "сбой"}"
                            }
                        }
                    }
                    .padding(vertical = 10.dp)
            ) {
                Text(
                    text = if (invBusy) "СОЗДАНИЕ..." else "СОЗДАТЬ И СКОПИРОВАТЬ",
                    color = devBtnText,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.5.sp
                )
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(NothingColors.SurfaceElevated)
                    .border(1.dp, NothingColors.Border, RoundedCornerShape(12.dp))
                    .clickable {
                        com.nothingtube.app.data.NothingHaptics.tick()
                        com.nothingtube.app.data.DevModeManager.syncInvitesAsync()
                        invStatus = "Ссылки обновлены"
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text("↻", color = NothingColors.White, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }
        if (invStatus != null) {
            Text(
                text = invStatus.orEmpty(),
                color = if (invStatus?.startsWith("Ошибка") == true) NothingColors.Red else Color(0xFF4ADE80),
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp
            )
        }
        Text("ССЫЛКИ (${invites.size})", color = NothingColors.TextMuted, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 10.sp)
        if (invites.isEmpty()) {
            Text("Активных пригласительных ссылок пока нет", color = NothingColors.TextMuted, fontSize = 11.sp)
        } else {
            invites.forEach { entry ->
                val exhausted = entry.maxUses > 0 && entry.usedCount >= entry.maxUses
                val limStr = if (entry.maxUses <= 0) "${entry.usedCount}/∞" else "${entry.usedCount}/${entry.maxUses}"
                val badgeSpec = if (entry.badge.isNotBlank()) {
                    if (entry.colorHex.isNotBlank()) "custom:${entry.badge}|${entry.colorHex}" else "custom:${entry.badge}"
                } else ""
                Column(
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(NothingColors.SurfaceElevated)
                        .border(1.dp, if (exhausted) NothingColors.Border else Color(0x4434C759), RoundedCornerShape(12.dp))
                        .padding(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "NTI-${entry.code}" + if (entry.note.isNotBlank()) " • ${entry.note}" else "",
                            color = if (exhausted) NothingColors.TextMuted else NothingColors.White,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.5.sp,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(limStr, color = if (exhausted) NothingColors.Red else Color(0xFF34C759), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        if (badgeSpec.isNotBlank()) PremiumCommentBadge(badgeSpec = badgeSpec)
                        if (entry.beta) PremiumCommentBadge(badgeSpec = "beta")
                        Spacer(modifier = Modifier.weight(1f))
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(NothingColors.Surface)
                                .border(1.dp, NothingColors.Border, CircleShape)
                                .clickable {
                                    clipboard.setText(androidx.compose.ui.text.AnnotatedString(com.nothingtube.app.data.DevModeManager.buildInviteShareText(entry)))
                                    com.nothingtube.app.data.NothingHaptics.confirm()
                                    invStatus = "Скопировано: NTI-${entry.code}"
                                }
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text("КОПИР.", color = NothingColors.White, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 9.sp)
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(NothingColors.Surface)
                                .border(1.dp, NothingColors.Border, CircleShape)
                                .clickable {
                                    try {
                                        val share = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(android.content.Intent.EXTRA_TEXT, com.nothingtube.app.data.DevModeManager.buildInviteShareText(entry))
                                            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                        context.startActivity(android.content.Intent.createChooser(share, "Поделиться ссылкой"))
                                    } catch (_: Throwable) {
                                    }
                                }
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text("ПОДЕЛ.", color = Color(0xFF34C759), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 9.sp)
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0x33D71921))
                                .clickable {
                                    com.nothingtube.app.data.NothingHaptics.tick()
                                    scope.launch {
                                        val r = com.nothingtube.app.data.DevModeManager.deleteInviteLink(entry.code)
                                        invStatus = r.fold({ it }, { "Ошибка: ${it.message}" })
                                    }
                                }
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            Text("✕", color = NothingColors.Red, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 9.5.sp)
                        }
                    }
                    if (entry.usedBy.isNotBlank()) {
                        Text("Активировали: ${entry.usedBy}", color = NothingColors.TextMuted, fontSize = 10.sp, maxLines = 2)
                    }
                }
            }
        }
    }
}

@Composable
private fun DevLogsTab(
    logs: List<String>,
    logFilter: String,
    onLogFilterChange: (String) -> Unit,
    logSearch: String,
    onLogSearchChange: (String) -> Unit,
    bugReports: List<com.nothingtube.app.data.BugReportEntry>,
    devAccent: Color,
    devBtnText: Color,
    onOpenBugTracker: () -> Unit,
    onRefresh: () -> Unit,
    onStatus: (String) -> Unit
) {
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
        listOf("all" to "ВСЕ", "err" to "ОШИБКИ", "net" to "СЕТЬ", "player" to "ПЛЕЕР", "crash" to "КРАШИ").forEach { (id, lbl) ->
            val sel = logFilter == id
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(if (sel) NothingColors.Red else NothingColors.SurfaceElevated)
                    .border(1.dp, if (sel) NothingColors.Red else NothingColors.Border, CircleShape)
                    .clickable { onLogFilterChange(id) }
                    .padding(vertical = 6.dp)
            ) {
                Text(
                    text = lbl,
                    color = if (sel) devBtnText else NothingColors.White,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 8.5.sp
                )
            }
        }
    }
    Spacer(modifier = Modifier.height(8.dp))
    if (logFilter == "crash") {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("ОТЧЁТОВ: ${bugReports.size}", color = NothingColors.TextMuted, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 9.5.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("ОТКРЫТЬ ТРЕКЕР", color = Color(0xFF30D158), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 9.5.sp, modifier = Modifier.clickable(onClick = onOpenBugTracker))
                if (bugReports.isNotEmpty()) {
                    Text("ОЧИСТИТЬ", color = NothingColors.Red, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 9.5.sp, modifier = Modifier.clickable { com.nothingtube.app.data.CrashBugTracker.clearAll(); onStatus("Краши очищены") })
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        if (bugReports.isEmpty()) {
            Text("Ошибок и крашей не зафиксировано", color = NothingColors.TextMuted, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                bugReports.take(15).forEach { rep ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(NothingColors.SurfaceElevated)
                            .border(1.dp, NothingColors.Border, RoundedCornerShape(12.dp))
                            .clickable {
                                clipboard.setText(androidx.compose.ui.text.AnnotatedString(com.nothingtube.app.data.CrashBugTracker.formatReportForCopy(rep)))
                                onStatus("Отчёт ${rep.tag} скопирован")
                            }
                            .padding(10.dp)
                    ) {
                        Text("[${rep.level}] ${rep.tag}", color = if (rep.level == "CRASH") NothingColors.Red else Color(0xFFFFB300), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                        Text(rep.message, color = NothingColors.White, fontSize = 11.sp, maxLines = 3)
                    }
                }
            }
        }
    } else {
        androidx.compose.material3.OutlinedTextField(
            value = logSearch,
            onValueChange = { onLogSearchChange(it.replace('\r', ' ').replace('\n', ' ').take(80)) },
            singleLine = true,
            placeholder = { Text("Поиск по логам...", color = NothingColors.TextMuted, fontSize = 11.5.sp) },
            shape = RoundedCornerShape(12.dp),
            colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                focusedContainerColor = NothingColors.SurfaceElevated,
                unfocusedContainerColor = NothingColors.SurfaceElevated,
                focusedBorderColor = NothingColors.Red,
                unfocusedBorderColor = NothingColors.Border,
                focusedTextColor = NothingColors.White,
                unfocusedTextColor = NothingColors.White,
                cursorColor = NothingColors.Red
            ),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
        val filteredLogs = remember(logs, logFilter, logSearch) {
            val base = when (logFilter) {
                "err" -> logs.filter { it.contains("ERR", true) || it.contains("ОШИБКА", true) || it.contains("сбой", true) || it.contains("403") }
                "net" -> logs.filter { it.contains("HTTP") || it.contains("DPI") || it.contains("VPN") || it.contains("GET") || it.contains("POST") || it.contains("Профиль") }
                "player" -> logs.filter { it.contains("EXO", true) || it.contains("WebView", true) || it.contains("HLS") || it.contains("MP4") || it.contains("Invidious") || it.contains("NewPipe") || it.contains("SponsorBlock") || it.contains("Поток") }
                else -> logs
            }
            val q = logSearch.trim()
            if (q.isEmpty()) base else base.filter { it.contains(q, true) }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "ЗАПИСЕЙ: ${filteredLogs.size}",
                color = NothingColors.TextMuted,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 9.5.sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "ОБНОВИТЬ",
                    color = NothingColors.White,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.5.sp,
                    modifier = Modifier.clickable(onClick = onRefresh)
                )
                Text(
                    text = "КОПИРОВАТЬ",
                    color = Color(0xFF30D158),
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.5.sp,
                    modifier = Modifier.clickable {
                        clipboard.setText(androidx.compose.ui.text.AnnotatedString(filteredLogs.joinToString("\n")))
                        onStatus("Скопировано строк: ${filteredLogs.size}")
                    }
                )
                Text(
                    text = "ОЧИСТИТЬ",
                    color = NothingColors.Red,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.5.sp,
                    modifier = Modifier.clickable {
                        com.nothingtube.app.data.NetworkClient.clearLogs()
                        onRefresh()
                        onStatus("Журнал очищен")
                    }
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Column(
            verticalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(NothingColors.SurfaceElevated)
                .border(1.dp, NothingColors.Border, RoundedCornerShape(12.dp))
                .padding(10.dp)
        ) {
            if (filteredLogs.isEmpty()) {
                Text("Записей по фильтру нет", color = NothingColors.TextMuted, fontFamily = FontFamily.Monospace, fontSize = 9.5.sp)
            } else {
                filteredLogs.take(150).forEach { l ->
                    Text(
                        text = l,
                        color = if (l.contains("ERR", true) || l.contains("ОШИБКА", true) || l.contains("сбой", true)) devAccent else NothingColors.TextSecondary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.5.sp,
                        lineHeight = 13.5.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun DevToggleCard(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(NothingColors.SurfaceElevated)
            .border(1.dp, NothingColors.Border, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, color = NothingColors.White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            Text(subtitle, color = NothingColors.TextSecondary, fontSize = 10.sp)
        }
        IosSwitch(
            checked = checked,
            onCheckedChange = {
                com.nothingtube.app.data.NothingHaptics.tick()
                onCheckedChange(it)
            },
            checkedTrackColor = Color(0xFF34C759)
        )
    }
}

@Composable
private fun DevAudienceTab(
    stats: com.nothingtube.app.data.ClientAudienceStats?,
    isLoading: Boolean,
    errorText: String?,
    onRefresh: () -> Unit
) {
    val audContext = androidx.compose.ui.platform.LocalContext.current
    val audScope = rememberCoroutineScope()
    var sendingStableDl by remember { mutableStateOf(false) }
    var stableDlStatus by remember { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            val audAccent = readableDevAccent(NothingColors.Red, NothingColors.isLightTheme)
            Text(
                text = "АУДИТОРИЯ // GITHUB RELEASES",
                color = audAccent,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                letterSpacing = 1.sp
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(NothingColors.SurfaceElevated)
                    .border(1.dp, NothingColors.Border, CircleShape)
                    .clickable(enabled = !isLoading, onClick = onRefresh)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = if (isLoading) "..." else "ОБНОВИТЬ",
                    color = NothingColors.White,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp
                )
            }
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(NothingColors.Red)
                .clickable(enabled = !sendingStableDl) {
                    sendingStableDl = true
                    stableDlStatus = "Запрос последнего крупного релиза..."
                    audScope.launch {
                        val res = com.nothingtube.app.data.DpiReportSender.sendLatestStableDownloadsToTelegram(audContext)
                        stableDlStatus = res.getOrElse { it.message ?: "Ошибка отправки" }
                        sendingStableDl = false
                    }
                }
                .padding(vertical = 10.dp, horizontal = 10.dp)
        ) {
            Text(
                text = if (sendingStableDl) "ОТПРАВКА В TELEGRAM..." else "ОТПРАВИТЬ СКАЧИВАНИЯ КРУПНОГО РЕЛИЗА В TG",
                color = Color.White,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 9.5.sp
            )
        }
        if (!stableDlStatus.isNullOrBlank()) {
            Text(
                text = stableDlStatus ?: "",
                color = if (stableDlStatus?.startsWith("Отправлено") == true) Color(0xFF30D158) else NothingColors.Red,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp
            )
        }

        when {
            isLoading && stats == null -> {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 22.dp)
                ) {
                    CircularProgressIndicator(color = NothingColors.Red, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                }
            }
            errorText != null && stats == null -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(NothingColors.SurfaceElevated)
                        .border(1.dp, NothingColors.Red, RoundedCornerShape(14.dp))
                        .padding(12.dp)
                ) {
                    Text("Не удалось загрузить статистику GitHub", color = NothingColors.Red, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(errorText, color = NothingColors.TextSecondary, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                }
            }
            stats != null -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(NothingColors.SurfaceElevated)
                            .border(1.dp, NothingColors.Border, RoundedCornerShape(14.dp))
                            .padding(11.dp)
                    ) {
                        Text("ВСЕГО СКАЧИВАНИЙ", color = NothingColors.TextMuted, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 8.sp)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(stats.totalDownloads.toString(), color = Color(0xFF30D158), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        Text("релизов: ${stats.releasesCount}", color = NothingColors.TextSecondary, fontSize = 10.sp)
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(NothingColors.SurfaceElevated)
                            .border(1.dp, NothingColors.Border, RoundedCornerShape(14.dp))
                            .padding(11.dp)
                    ) {
                        Text("НА ПОСЛЕДНЕЙ", color = NothingColors.TextMuted, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 8.sp)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(stats.latestDownloads.toString(), color = NothingColors.White, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        Text(stats.latestTag.ifBlank { "—" }, color = readableDevAccent(NothingColors.Red, NothingColors.isLightTheme), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(NothingColors.SurfaceElevated)
                            .border(1.dp, NothingColors.Border, RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Text("Звёзды GitHub: ${stats.stars}", color = NothingColors.White, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(NothingColors.SurfaceElevated)
                            .border(1.dp, NothingColors.Border, RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Text("Форки: ${stats.forks}", color = NothingColors.White, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                    }
                }

                if (stats.recentReleases.isNotEmpty()) {
                    val maxDl = (stats.recentReleases.maxOfOrNull { it.downloads } ?: 1L).coerceAtLeast(1L)
                    Column(
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(NothingColors.SurfaceElevated)
                            .border(1.dp, NothingColors.Border, RoundedCornerShape(14.dp))
                            .padding(12.dp)
                    ) {
                        Text("ПОСЛЕДНИЕ РЕЛИЗЫ", color = NothingColors.TextMuted, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 9.sp)
                        stats.recentReleases.forEach { rel ->
                            val frac = (rel.downloads.toFloat() / maxDl.toFloat()).coerceIn(0.03f, 1f)
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "${rel.tagName} (${rel.publishedAt})",
                                        color = NothingColors.White,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp
                                    )
                                    Text(
                                        text = "${rel.downloads} скач.",
                                        color = Color(0xFF30D158),
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(CircleShape)
                                        .background(NothingColors.Surface)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(frac)
                                            .height(4.dp)
                                            .clip(CircleShape)
                                            .background(NothingColors.Red)
                                    )
                                }
                            }
                        }
                    }
                }

                Text(
                    text = "Статистика берётся из GitHub Releases без сервера. Для точного числа пользователей онлайн прямо сейчас нужен внешний heartbeat-сервер.",
                    color = NothingColors.TextMuted,
                    fontSize = 10.sp,
                    lineHeight = 14.sp
                )
            }
        }
    }
}

@Composable
private fun DevStreamTesterCard(
    onOpenVideo: (String) -> Unit,
    onLogUpdate: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    var testing by remember { mutableStateOf(false) }
    var output by remember { mutableStateOf<String?>(null) }
    var isErr by remember { mutableStateOf(false) }

    fun normalizeInput(raw: String): String {
        val t = raw.trim()
        if (t.isBlank()) return ""
        if (t.startsWith("http://") || t.startsWith("https://")) return t
        val vid = com.nothingtube.app.data.InnerTubeFallback.extractVideoId(t)
        return if (vid != null) "https://www.youtube.com/watch?v=$vid" else "https://www.youtube.com/watch?v=$t"
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(NothingColors.SurfaceElevated)
            .border(1.dp, NothingColors.Border, RoundedCornerShape(14.dp))
            .padding(12.dp)
    ) {
        Text(
            text = "ТЕСТЕР ПОТОКОВ И ВИДЕО",
            color = NothingColors.Red,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp
        )
        androidx.compose.material3.OutlinedTextField(
            value = input,
            onValueChange = { input = it.replace('\r', ' ').replace('\n', ' ').take(300) },
            placeholder = { Text("Вставь URL YouTube или 11-симв. ID", color = NothingColors.TextMuted, fontSize = 11.sp) },
            singleLine = true,
            shape = RoundedCornerShape(11.dp),
            colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                focusedContainerColor = NothingColors.Surface,
                unfocusedContainerColor = NothingColors.Surface,
                focusedBorderColor = NothingColors.Red,
                unfocusedBorderColor = NothingColors.Border,
                focusedTextColor = NothingColors.White,
                unfocusedTextColor = NothingColors.White,
                cursorColor = NothingColors.Red
            ),
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(11.dp))
                    .background(NothingColors.Surface)
                    .border(1.dp, NothingColors.Border, RoundedCornerShape(11.dp))
                    .clickable(enabled = !testing && input.isNotBlank()) {
                        val target = normalizeInput(input)
                        testing = true
                        output = null
                        isErr = false
                        scope.launch {
                            val st = System.currentTimeMillis()
                            try {
                                val d = com.nothingtube.app.data.YouTubeRepository.loadStreamDetails(target, forceRefresh = true)
                                val ms = System.currentTimeMillis() - st
                                val qs = d.qualities.joinToString(", ") { it.label }.ifBlank { "нет" }
                                output = "OK ($ms мс) • ${d.title.take(40)}\nКачества: $qs\nHLS: ${if (!d.hlsUrl.isNullOrBlank()) "ДА" else "НЕТ"} • Субт.: ${d.subtitles.size}"
                                isErr = false
                            } catch (t: Throwable) {
                                val ms = System.currentTimeMillis() - st
                                output = "ОШИБКА ($ms мс): ${t.message ?: t.javaClass.simpleName}"
                                isErr = true
                            } finally {
                                testing = false
                                onLogUpdate()
                            }
                        }
                    }
                    .padding(vertical = 9.dp)
            ) {
                Text(
                    text = if (testing) "ЗАГРУЗКА..." else "ТЕСТ ПОТОКА",
                    color = NothingColors.White,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp
                )
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(0.75f)
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (input.isNotBlank()) NothingColors.Red else NothingColors.Surface)
                    .clickable(enabled = input.isNotBlank()) {
                        val target = normalizeInput(input)
                        if (target.isNotBlank()) onOpenVideo(target)
                    }
                    .padding(vertical = 9.dp)
            ) {
                Text(
                    text = "ОТКРЫТЬ",
                    color = Color.White,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp
                )
            }
        }
        if (output != null) {
            Text(
                text = output ?: "",
                color = if (isErr) NothingColors.Red else Color(0xFF30D158),
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                lineHeight = 13.sp
            )
        }
    }
}

private fun buildDevDiagnosticReport(
    context: android.content.Context,
    appVersion: String,
    audience: com.nothingtube.app.data.ClientAudienceStats?
): String {
    val rt = Runtime.getRuntime()
    val heapUsedMb = (rt.totalMemory() - rt.freeMemory()) / (1024.0 * 1024.0)
    val heapMaxMb = rt.maxMemory() / (1024.0 * 1024.0)
    val nativeMb = android.os.Debug.getNativeHeapAllocatedSize() / (1024.0 * 1024.0)
    val wvVer = try {
        androidx.webkit.WebViewCompat.getCurrentWebViewPackage(context)?.versionName ?: "unknown"
    } catch (_: Throwable) {
        "unknown"
    }
    val netStats = com.nothingtube.app.data.NetworkClient.getNetStats()
    val pool = com.nothingtube.app.data.NetworkClient.getPoolStats()
    val usage = com.nothingtube.app.data.UsageStatsManager.stats.value
    val logs = com.nothingtube.app.data.NetworkClient.getLogs().take(35)
    return buildString {
        appendLine("=== NothingTube v$appVersion Diagnostic Report ===")
        appendLine("Device: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} (${android.os.Build.SUPPORTED_ABIS.joinToString(", ")})")
        appendLine("Android: ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT}) | WebView: $wvVer")
        appendLine("Display: max ${com.nothingtube.app.data.DisplayRefreshManager.maxSupportedHz.value}Hz | target ${AppSettings.fpsLabel(AppSettings.targetFps.value)}")
        appendLine(String.format(java.util.Locale.US, "RAM: Heap %.1f/%.1fMB | Native %.1fMB | Threads: %d", heapUsedMb, heapMaxMb, nativeMb, Thread.activeCount()))
        appendLine("Network: VPN=${NothingDpiProxy.isVpnActive.value}, DPI=${NothingDpiProxy.effectiveMode.value}, Auth=${com.nothingtube.app.data.YouTubeAuthManager.isLoggedIn()}")
        appendLine("HTTP: req=${netStats.first}, err=${netStats.second}, avg=${netStats.third}ms, pool=${pool.first}/${pool.second}")
        appendLine("Stream: ${com.nothingtube.app.data.YouTubeRepository.lastStreamSource} (${com.nothingtube.app.data.YouTubeRepository.lastStreamLoadMs}ms)")
        appendLine("Usage: app=${com.nothingtube.app.data.UsageStatsManager.formatDurationRu(usage.totalAppSec)}, watch=${com.nothingtube.app.data.UsageStatsManager.formatDurationRu(usage.totalWatchSec)}, saved=${com.nothingtube.app.data.UsageStatsManager.formatDurationRu(usage.sponsorSavedSec)}")
        if (audience != null) {
            appendLine("Audience: total=${audience.totalDownloads}, latest(${audience.latestTag})=${audience.latestDownloads}, stars=${audience.stars}")
        }
        appendLine("--- Logs (${logs.size}) ---")
        logs.forEach { appendLine(com.nothingtube.app.data.SecureStorage.redactSensitive(it)) }
    }
}
