package com.nothingtube.app.ui.auth

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Build
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.nothingtube.app.data.AppSettings
import com.nothingtube.app.data.NothingDpiProxy
import com.nothingtube.app.data.TvAccountPairingManager
import com.nothingtube.app.data.UiStyleManager
import com.nothingtube.app.data.YouTubeAuthManager
import com.nothingtube.app.ui.theme.NothingColors
import com.nothingtube.app.ui.theme.isTvModeActive
import com.nothingtube.app.ui.theme.tvClickable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val LOGIN_URL = "https://accounts.google.com/ServiceLogin?service=youtube&continue=https%3A%2F%2Fm.youtube.com%2F&hl=ru"
private const val COMPAT_UA = "Mozilla/5.0 (Android 9; Mobile; rv:128.0) Gecko/128.0 Firefox/128.0"

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun GoogleLoginScreen(
    onClose: () -> Unit,
    onSuccess: () -> Unit,
    mandatory: Boolean = true,
    addAdditionalAccount: Boolean = false
) {
    val loginContext = androidx.compose.ui.platform.LocalContext.current
    val loginScope = androidx.compose.runtime.rememberCoroutineScope()
    val isTvMode = remember { isTvModeActive(loginContext) }
    var useWebViewOnTv by remember { mutableStateOf(false) }
    var sendingLoginErr by remember { mutableStateOf(false) }
    var loginErrStatus by remember { mutableStateOf<String?>(null) }
    val isYtMode = com.nothingtube.app.data.UiStyleManager.isYtLayout()
    val detubeNow = com.nothingtube.app.data.UiStyleManager.isDetubeDesign()
    val screenBg = if (detubeNow) NothingColors.Black else if (isYtMode) (if (NothingColors.isLightTheme) Color.White else Color(0xFF0F0F0F)) else NothingColors.Black
    val accentCol = if (isYtMode) Color(0xFFFF0033) else NothingColors.Red

    if (isTvMode && !useWebViewOnTv) {
        var pairCode by remember { mutableStateOf(TvAccountPairingManager.generateCode()) }
        var pairStatus by remember { mutableStateOf("Подготовка кода...") }
        var pairReady by remember { mutableStateOf(false) }
        var pairNonce by remember { mutableIntStateOf(0) }
        var pairSucceeded by remember { mutableStateOf(false) }
        val refreshFocus = remember { FocusRequester() }
        DisposableEffect(pairCode) {
            val codeToClean = pairCode
            val appCtx = loginContext.applicationContext
            onDispose {
                if (!pairSucceeded) {
                    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                        TvAccountPairingManager.deleteTvWaitingCode(appCtx, codeToClean)
                    }
                }
            }
        }

        LaunchedEffect(pairCode, pairNonce) {
            pairReady = false
            pairStatus = "Регистрация кода..."
            val reg = TvAccountPairingManager.registerTvWaitingCode(loginContext, pairCode)
            if (reg.isFailure) {
                pairStatus = "Нет связи с облаком (${reg.exceptionOrNull()?.message ?: "сбой"}) — попробуй обновить код или войти через браузер"
                return@LaunchedEffect
            }
            pairReady = true
            pairStatus = "Ожидание подтверждения (E2EE, действует 3 мин)..."
            val startedAt = System.currentTimeMillis()
            while (true) {
                if (System.currentTimeMillis() - startedAt >= 180_000L) {
                    TvAccountPairingManager.deleteTvWaitingCode(loginContext, pairCode)
                    pairCode = TvAccountPairingManager.generateCode()
                    pairNonce++
                    break
                }
                delay(2_200L)
                val received = TvAccountPairingManager.pollPairedAccount(loginContext, pairCode)
                if (received != null) {
                    val ok = YouTubeAuthManager.importPairedAccount(
                        cookie = received.cookie,
                        name = received.name,
                        handle = received.handle,
                        avatarUrl = received.avatarUrl
                    )
                    if (ok) {
                        pairSucceeded = true
                        pairStatus = "Вход выполнен!"
                        onSuccess()
                        break
                    }
                }
            }
        }

        LaunchedEffect(Unit) {
            delay(180L)
            try { refreshFocus.requestFocus() } catch (_: Throwable) {}
        }

        BackHandler {
            if (!mandatory) onClose()
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(screenBg)
                .padding(28.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = NothingColors.Surface,
                border = BorderStroke(1.dp, NothingColors.Border),
                modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxWidth().padding(28.dp)
                ) {
                    Text(
                        text = if (addAdditionalAccount) "ДОБАВИТЬ АККАУНТ НА ТВ" else "ВХОД В NOTHINGTUBE TV",
                        color = accentCol,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        letterSpacing = 1.6.sp
                    )
                    Text(
                        text = "Войдите в аккаунт Google со смартфона",
                        color = NothingColors.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp,
                        textAlign = TextAlign.Center
                    )
                    val prettyCode = "${pairCode.take(4)}-${pairCode.drop(4)}"
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(NothingColors.SurfaceElevated)
                            .border(1.5.dp, accentCol.copy(alpha = 0.75f), RoundedCornerShape(18.dp))
                            .padding(horizontal = 32.dp, vertical = 16.dp)
                    ) {
                        Text(
                            text = prettyCode,
                            color = NothingColors.White,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 34.sp,
                            letterSpacing = 5.sp
                        )
                    }
                    Text(
                        text = "1. Откройте DETUBE+ на телефоне\n2. Перейдите в Настройки → Аккаунт и данные → Войти на телевизоре\n3. Введите этот 8-символьный код (передача защищена E2EE)",
                        color = NothingColors.TextSecondary,
                        fontSize = 14.sp,
                        lineHeight = 21.sp,
                        textAlign = TextAlign.Center
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (pairReady) {
                            CircularProgressIndicator(
                                color = accentCol,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = pairStatus,
                            color = if (pairReady) Color(0xFF30D158) else Color(0xFFFFB300),
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .focusRequester(refreshFocus)
                                .background(accentCol, CircleShape)
                                .tvClickable(shape = CircleShape, scaleOnFocus = 1.06f, accentColor = Color.White) {
                                    pairCode = TvAccountPairingManager.generateCode()
                                    pairNonce++
                                }
                                .padding(horizontal = 20.dp, vertical = 12.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Новый код", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .background(NothingColors.SurfaceElevated, CircleShape)
                                .border(1.dp, NothingColors.Border, CircleShape)
                                .tvClickable(shape = CircleShape, scaleOnFocus = 1.06f) {
                                    useWebViewOnTv = true
                                }
                                .padding(horizontal = 20.dp, vertical = 12.dp)
                        ) {
                            Icon(Icons.Rounded.Public, contentDescription = null, tint = NothingColors.White, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Войти через браузер", color = NothingColors.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        }
                        if (!mandatory) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .background(NothingColors.SurfaceElevated, CircleShape)
                                    .border(1.dp, NothingColors.Border, CircleShape)
                                    .tvClickable(shape = CircleShape, scaleOnFocus = 1.06f, onClick = onClose)
                                    .padding(horizontal = 18.dp, vertical = 12.dp)
                            ) {
                                Text("Отмена", color = NothingColors.TextSecondary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            }
                        }
                    }
                }
            }
        }
        return
    }

    var statusHint by remember { mutableStateOf(if (addAdditionalAccount) "Войди в новый аккаунт Google" else "Войди в Google — окно закроется само") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var failedUrl by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableIntStateOf(10) }
    var reloadNonce by remember { mutableIntStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var completed by remember { mutableStateOf(false) }
    var autoTunnelFallbackTried by remember { mutableStateOf(false) }
    var compatUaMode by remember { mutableStateOf(Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) }
    val vpnActive by NothingDpiProxy.isVpnActive.collectAsState()
    val effDpiMode by NothingDpiProxy.effectiveMode.collectAsState()
    val loginDpiPaused by NothingDpiProxy.isLoginDpiPaused.collectAsState()

    fun applyLoginUa(wv: WebView, compat: Boolean) {
        val rawUa = try { WebSettings.getDefaultUserAgent(wv.context) } catch (_: Throwable) { wv.settings.userAgentString }
        val cleanChromeUa = rawUa
            .replace("; wv)", ")")
            .replace("Version/4.0 ", "")
            .replace("Version/4.0", "")
        wv.settings.userAgentString = if (compat) COMPAT_UA else cleanChromeUa
    }

    fun checkAndFinish(): Boolean {
        if (completed) return true
        if (YouTubeAuthManager.syncFromCookieManager()) {
            completed = true
            onSuccess()
            return true
        }
        return false
    }

    LaunchedEffect(Unit) {
        NothingDpiProxy.refreshNetworkState()
        while (!completed) {
            delay(1_500L)
            if (checkAndFinish()) break
        }
    }

    fun resetSessionAndReload() {
        errorText = null
        failedUrl = null
        statusHint = "Сброс сессии и перезапуск входа..."
        val cm = CookieManager.getInstance()
        cm.removeAllCookies {
            cm.flush()
            webViewRef?.post {
                webViewRef?.apply {
                    applyLoginUa(this, compatUaMode)
                    stopLoading()
                    clearCache(true)
                    clearHistory()
                    loadUrl(LOGIN_URL)
                }
            }
        }
        reloadNonce++
    }

    BackHandler {
        val wv = webViewRef
        if (errorText == null && wv != null && wv.canGoBack()) {
            wv.goBack()
        } else if (isTvMode && useWebViewOnTv) {
            useWebViewOnTv = false
        } else if (!mandatory) {
            onClose()
        } else {
            statusHint = "Для работы клиента необходим вход в аккаунт Google"
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            NothingDpiProxy.setLoginBypassPaused(false)
            if (!completed && addAdditionalAccount) {
                YouTubeAuthManager.cancelAddAccount()
            }
            try {
                webViewRef?.stopLoading()
                webViewRef?.destroy()
            } catch (_: Throwable) {
            }
            webViewRef = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(screenBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when {
                        addAdditionalAccount -> if (isYtMode) "Добавить аккаунт" else "ДОБАВИТЬ АККАУНТ"
                        mandatory -> if (isYtMode) "Вход в Google" else "ВХОД ОБЯЗАТЕЛЕН"
                        else -> if (isYtMode) "Вход в аккаунт Google" else "ВХОД В GOOGLE"
                    },
                    color = NothingColors.White,
                    fontFamily = if (isYtMode) FontFamily.Default else FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (isYtMode) 17.sp else 13.sp
                )
                Text(
                    text = statusHint,
                    color = NothingColors.TextSecondary,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isTvMode) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .background(accentCol, CircleShape)
                            .tvClickable(shape = CircleShape, scaleOnFocus = 1.05f, accentColor = Color.White) {
                                useWebViewOnTv = false
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text("Вход по коду", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .background(if (isYtMode) Color.Transparent else NothingColors.SurfaceElevated, CircleShape)
                        .tvClickable(shape = CircleShape, scaleOnFocus = 1.08f) {
                            errorText = null
                            failedUrl = null
                            if (checkAndFinish()) return@tvClickable
                            webViewRef?.reload()
                        }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Обновить",
                        tint = NothingColors.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
                if (!mandatory) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(36.dp)
                            .background(if (isYtMode) Color.Transparent else NothingColors.SurfaceElevated, CircleShape)
                            .tvClickable(shape = CircleShape, scaleOnFocus = 1.08f, onClick = onClose)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Закрыть",
                            tint = NothingColors.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        if (detubeNow) {
            // DETUBE+ design: brand header above the Google sign-in page.
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 12.dp)
            ) {
                com.nothingtube.app.ui.detube.DetubeKnot(size = 60.dp, tint = NothingColors.TextPrimary)
                Spacer(modifier = Modifier.height(12.dp))
                com.nothingtube.app.ui.detube.DetubeWordmark(height = 19.dp, tint = NothingColors.TextPrimary)
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = if (addAdditionalAccount) "Добавить аккаунт Google" else "Вход в аккаунт Google",
                    color = NothingColors.TextPrimary,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Приложение забирает cookies YouTube этого аккаунта и хранит их в зашифрованном виде",
                    color = NothingColors.TextSecondary,
                    fontSize = 12.5.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 28.dp)
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, bottom = 8.dp)
        ) {
            val transportLabel = when {
                vpnActive -> "Сеть: VPN активен"
                effDpiMode != "off" -> "Сеть: DPI (${AppSettings.dpiModeLabel(effDpiMode)})"
                loginDpiPaused -> "Сеть: прямая (DPI на паузе)"
                else -> "Сеть: прямое соединение"
            }
            val transportColor = when {
                vpnActive -> Color(0xFF30D158)
                effDpiMode != "off" -> Color(0xFFFFB300)
                else -> NothingColors.TextSecondary
            }
            Text(
                text = transportLabel,
                color = transportColor,
                fontWeight = FontWeight.Medium,
                fontSize = 11.sp,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .background(NothingColors.SurfaceElevated, CircleShape)
                        .border(1.dp, if (compatUaMode) accentCol else NothingColors.Border, CircleShape)
                        .tvClickable(shape = CircleShape, scaleOnFocus = 1.05f) {
                            compatUaMode = !compatUaMode
                            errorText = null
                            failedUrl = null
                            webViewRef?.let { wv ->
                                applyLoginUa(wv, compatUaMode)
                                wv.loadUrl(LOGIN_URL)
                            }
                        }
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (compatUaMode) "UA: Совм." else "UA: Станд.",
                        color = NothingColors.White,
                        fontWeight = FontWeight.Medium,
                        fontSize = 10.sp
                    )
                }
                if (!vpnActive && (effDpiMode != "off" || loginDpiPaused)) {
                    Box(
                        modifier = Modifier
                            .background(NothingColors.SurfaceElevated, CircleShape)
                            .border(1.dp, NothingColors.Border, CircleShape)
                            .tvClickable(shape = CircleShape, scaleOnFocus = 1.05f) {
                                NothingDpiProxy.setLoginBypassPaused(!loginDpiPaused)
                                errorText = null
                                failedUrl = null
                                webViewRef?.reload()
                            }
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = if (loginDpiPaused) "Вкл. DPI" else "Пауза DPI",
                            color = NothingColors.White,
                            fontWeight = FontWeight.Medium,
                            fontSize = 10.sp
                        )
                    }
                }
            }
        }

        LinearProgressIndicator(
            progress = { (progress / 100f).coerceIn(0f, 1f) },
            color = accentCol,
            trackColor = NothingColors.SurfaceElevated,
            modifier = Modifier.fillMaxWidth().height(3.dp)
        )

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        isFocusable = true
                        isFocusableInTouchMode = true
                        setBackgroundColor(android.graphics.Color.BLACK)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.databaseEnabled = true
                        settings.loadsImagesAutomatically = true
                        settings.javaScriptCanOpenWindowsAutomatically = true
                        settings.setSupportMultipleWindows(false)
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        @Suppress("DEPRECATION")
                        run {
                            settings.allowFileAccessFromFileURLs = false
                            settings.allowUniversalAccessFromFileURLs = false
                        }
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        settings.cacheMode = WebSettings.LOAD_DEFAULT
                        applyLoginUa(this, compatUaMode)

                        val cm = CookieManager.getInstance()
                        cm.setAcceptCookie(true)
                        cm.setAcceptThirdPartyCookies(this, true)

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                progress = newProgress
                            }
                        }

                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                val u = request?.url?.toString().orEmpty()
                                val host = request?.url?.host?.lowercase(java.util.Locale.US).orEmpty()
                                val allowed = u.startsWith("https://") && (
                                    host == "youtube.com" || host.endsWith(".youtube.com") ||
                                    host == "google.com" || host.endsWith(".google.com") ||
                                    Regex("^accounts\\.google\\.[a-z]{2,3}(\\.[a-z]{2})?$").matches(host) ||
                                    host.endsWith(".gstatic.com") ||
                                    host.endsWith(".googleapis.com") ||
                                    host.endsWith(".googleusercontent.com") ||
                                    host == "g.co" || host.endsWith(".g.co")
                                )
                                return !allowed
                            }

                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                errorText = null
                                failedUrl = null
                                if (url?.contains("youtube.com") == true && checkAndFinish()) return
                                statusHint = "Загрузка..."
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                CookieManager.getInstance().flush()
                                if (checkAndFinish()) return
                                if (url?.contains("youtube.com") == true && !url.contains("accounts.youtube.com")) {
                                    statusHint = "Сессия получена, завершаем вход..."
                                }
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?
                            ) {
                                if (request?.isForMainFrame != true) return
                                if (checkAndFinish()) return
                                val desc = error?.description?.toString().orEmpty()
                                val url = request.url?.toString().orEmpty()
                                val isDnsErr = desc.contains("ERR_NAME_NOT_RESOLVED", ignoreCase = true)
                                if (isDnsErr && !NothingDpiProxy.isVpnActive.value && !autoTunnelFallbackTried) {
                                    autoTunnelFallbackTried = true
                                    NothingDpiProxy.enableDohPreferred()
                                    if (NothingDpiProxy.isLoginDpiPaused.value) {
                                        NothingDpiProxy.setLoginBypassPaused(false)
                                    }
                                    errorText = null
                                    failedUrl = null
                                    statusHint = "Сбой DNS провайдера — переключаем на DoH..."
                                    val target = url.ifBlank { LOGIN_URL }
                                    view?.postDelayed({ view.loadUrl(target) }, 500L)
                                    return
                                }
                                val isTunnelErr = desc.contains("TUNNEL", ignoreCase = true) ||
                                    desc.contains("PROXY", ignoreCase = true)
                                if (isTunnelErr && !NothingDpiProxy.isVpnActive.value && !NothingDpiProxy.isLoginDpiPaused.value && !autoTunnelFallbackTried) {
                                    autoTunnelFallbackTried = true
                                    NothingDpiProxy.setLoginBypassPaused(true)
                                    errorText = null
                                    failedUrl = null
                                    statusHint = "Сбой прокси — переключаем вход напрямую..."
                                    val target = url.ifBlank { LOGIN_URL }
                                    view?.postDelayed({ view.loadUrl(target) }, 350L)
                                    return
                                }
                                failedUrl = url
                                errorText = if (desc.isBlank()) "Тайм-аут соединения при входе" else desc
                                statusHint = "Ошибка загрузки страницы входа"
                            }
                        }

                        if (addAdditionalAccount) {
                            clearCache(true)
                            clearHistory()
                            cm.removeAllCookies {
                                cm.flush()
                                post { loadUrl(LOGIN_URL) }
                            }
                        } else {
                            loadUrl(LOGIN_URL)
                        }
                        post { requestFocus() }
                        webViewRef = this
                    }
                },
                update = { wv ->
                    webViewRef = wv
                    if (reloadNonce > 0 && wv.url.isNullOrBlank()) {
                        wv.loadUrl(LOGIN_URL)
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            if (errorText != null) {
                Column(
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(screenBg)
                        .padding(20.dp)
                ) {
                    Text(
                        text = "Сбой при входе в аккаунт",
                        color = accentCol,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(text = errorText.orEmpty(), color = NothingColors.White, fontSize = 13.sp)
                    if (!failedUrl.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = failedUrl.orEmpty(),
                            color = NothingColors.TextMuted,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier
                                .background(accentCol, RoundedCornerShape(12.dp))
                                .tvClickable(shape = RoundedCornerShape(12.dp), scaleOnFocus = 1.05f, accentColor = Color.White) {
                                    if (checkAndFinish()) return@tvClickable
                                    errorText = null
                                    webViewRef?.loadUrl("https://m.youtube.com/")
                                }
                                .padding(horizontal = 16.dp, vertical = 11.dp)
                        ) {
                            Text("Проверить вход", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                        }
                        Box(
                            modifier = Modifier
                                .background(NothingColors.SurfaceElevated, RoundedCornerShape(12.dp))
                                .border(1.dp, NothingColors.Border, RoundedCornerShape(12.dp))
                                .tvClickable(shape = RoundedCornerShape(12.dp), scaleOnFocus = 1.05f) { resetSessionAndReload() }
                                .padding(horizontal = 16.dp, vertical = 11.dp)
                        ) {
                            Text("Сбросить сессию", color = NothingColors.White, fontSize = 12.5.sp)
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .background(NothingColors.SurfaceElevated, RoundedCornerShape(12.dp))
                            .border(1.dp, NothingColors.Border, RoundedCornerShape(12.dp))
                            .tvClickable(shape = RoundedCornerShape(12.dp), scaleOnFocus = 1.05f) {
                                compatUaMode = !compatUaMode
                                errorText = null
                                failedUrl = null
                                webViewRef?.let { wv ->
                                    applyLoginUa(wv, compatUaMode)
                                    wv.loadUrl(LOGIN_URL)
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = if (compatUaMode) "Попробовать стандартный браузер" else "Включить режим совместимости (Android 8–9)",
                            color = NothingColors.White,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .background(NothingColors.SurfaceElevated, RoundedCornerShape(12.dp))
                            .border(1.dp, accentCol.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                            .tvClickable(shape = RoundedCornerShape(12.dp), scaleOnFocus = 1.05f, enabled = !sendingLoginErr) {
                                sendingLoginErr = true
                                loginErrStatus = "Отправка ошибки..."
                                loginScope.launch {
                                    val res = com.nothingtube.app.data.DpiReportSender.sendErrorReportToTelegram(
                                        context = loginContext,
                                        title = "Вход в Google",
                                        errorText = errorText.orEmpty(),
                                        details = "URL: ${try { val u = java.net.URI(failedUrl.orEmpty()); "${u.scheme ?: "https"}://${u.host.orEmpty()}${u.path.orEmpty()}" } catch (_: Throwable) { "" }} | CompatUA=$compatUaMode | LoginDpiPaused=$loginDpiPaused"
                                    )
                                    loginErrStatus = res.getOrElse { it.message ?: "Не удалось отправить" }
                                    sendingLoginErr = false
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = if (sendingLoginErr) "Отправка..." else "Отправить ошибку в Telegram",
                            color = NothingColors.White,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp
                        )
                    }
                    if (!loginErrStatus.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(text = loginErrStatus.orEmpty(), color = Color(0xFF30D158), fontSize = 11.5.sp)
                    }
                    if (!vpnActive && (effDpiMode != "off" || loginDpiPaused)) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Box(
                            modifier = Modifier
                                .background(NothingColors.SurfaceElevated, RoundedCornerShape(12.dp))
                                .border(1.dp, Color(0xFFFFB300), RoundedCornerShape(12.dp))
                                .tvClickable(shape = RoundedCornerShape(12.dp), scaleOnFocus = 1.05f) {
                                    NothingDpiProxy.setLoginBypassPaused(!loginDpiPaused)
                                    errorText = null
                                    failedUrl = null
                                    webViewRef?.loadUrl(LOGIN_URL)
                                }
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = if (loginDpiPaused) "Вернуть DPI и повторить" else "Отключить DPI на время входа",
                                color = NothingColors.White,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }
    }
}
