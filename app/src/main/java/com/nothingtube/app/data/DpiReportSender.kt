package com.nothingtube.app.data

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.Inet4Address
import java.net.InetAddress
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit

data class DpiCloudReport(
    val id: String,
    val timestampMs: Long,
    val device: String,
    val network: String,
    val preset: String,
    val reason: String,
    val logs: String
)

data class TgInboxMessage(
    val updateId: Long,
    val chatId: String,
    val senderName: String,
    val username: String,
    val text: String,
    val dateSec: Long
)

object DpiReportSender {
    private const val PREFS_NAME = "nothingtube_tg_report_v1"
    private const val KEY_TOKEN_B64 = "tg_token_b64"
    private const val KEY_CHAT_ID = "tg_chat_id"
    private const val KEY_WEBHOOK_URL = "tg_webhook_url"
    private const val KEY_PENDING_TG = "pending_tg_queue_v1"
    private const val DB_BASE_URL = "https://nothingtube-sync-default-rtdb.europe-west1.firebasedatabase.app"
    private const val RELEASES_API_URL = "https://api.github.com/repos/goglasima704-png/NothingTube/releases?per_page=100"
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    private val timeFormatter = DateTimeFormatter.ofPattern("dd.MM HH:mm:ss", Locale.US)
    private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile private var prefs: SharedPreferences? = null
    @Volatile private var cachedChatId: String = ""
    @Volatile private var cachedWebhookUrl: String = ""
    @Volatile private var hasPendingTg: Boolean = false
    @Volatile private var lastFlushMs: Long = 0L
    private val flushInFlight = java.util.concurrent.atomic.AtomicBoolean(false)
    private val pendingQueueLock = Any()

    private val ipv4FirstDns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val all = try {
                Dns.SYSTEM.lookup(hostname)
            } catch (e: java.net.UnknownHostException) {
                val dohIp = NothingDpiProxy.resolveViaDohPublic(hostname)
                if (dohIp != null) listOf(dohIp) else throw e
            }
            val v4 = all.filterIsInstance<Inet4Address>()
            val other = all.filter { it !is Inet4Address }
            return if (v4.isNotEmpty()) v4 + other else all
        }
    }

    private val directClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(ipv4FirstDns)
            .connectTimeout(7, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    private fun formatTimestamp(ms: Long): String {
        return Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(timeFormatter)
    }

    private val tgBotTokenRegex = Regex("^\\d{6,14}:[A-Za-z0-9_-]{20,}$")

    fun init(context: Context) {
        if (prefs != null) return
        synchronized(this) {
            if (prefs != null) return
            val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs = sp
            if (sp.contains(KEY_TOKEN_B64)) {
                sp.edit().remove(KEY_TOKEN_B64).apply()
            }
            cachedChatId = sp.getString(KEY_CHAT_ID, "").orEmpty().trim()
                .ifBlank { AppSettings.devTgChatId.value.trim() }
            cachedWebhookUrl = sp.getString(KEY_WEBHOOK_URL, "").orEmpty().trim()
                .takeIf { it.startsWith("https://") }.orEmpty()
            hasPendingTg = !sp.getString(KEY_PENDING_TG, "").isNullOrBlank()
        }
    }

    fun prefetchConfigAsync(context: Context) {
        val appCtx = context.applicationContext
        init(appCtx)
        flushPendingTelegramAsync(appCtx)
    }

    fun getSavedChatId(context: Context): String {
        init(context)
        return AppSettings.devTgChatId.value.trim().ifBlank { cachedChatId }
    }

    fun getSavedEndpointOrToken(context: Context): String {
        init(context)
        return AppSettings.devTgBotToken.value.trim().ifBlank { cachedWebhookUrl }
    }

    fun isConfiguredLocally(context: Context): Boolean {
        init(context)
        val tok = AppSettings.devTgBotToken.value.trim()
        val chat = getSavedChatId(context)
        return cachedWebhookUrl.startsWith("https://") || (tok.isNotBlank() && chat.isNotBlank())
    }

    fun configStatusSummary(context: Context): String {
        init(context)
        val tok = AppSettings.devTgBotToken.value.trim()
        val chat = getSavedChatId(context)
        return when {
            tok.isNotBlank() && chat.isNotBlank() -> "Telegram-бот подключён (Chat: $chat)"
            cachedWebhookUrl.startsWith("https://") -> "HTTPS Webhook подключён"
            else -> "Облако Firebase → Bug Watch Bot (без локального токена)"
        }
    }

    private fun sanitizeLogs(lines: List<String>, maxItems: Int): List<String> {
        return lines.take(maxItems).map { SecureStorage.redactSensitive(it) }
    }

    private fun buildDeviceSummary(context: Context): String {
        val ver = AppUpdater.getCurrentVersionName(context.applicationContext)
        return "v$ver | ${Build.MANUFACTURER} ${Build.MODEL} | Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
    }

    private fun buildNetworkSummary(): String {
        val vpn = NothingDpiProxy.isVpnActive.value
        val netType = NothingDpiProxy.currentNetType()
        val netLbl = if (vpn) "VPN (${NothingDpiProxy.networkLabel(netType)})" else NothingDpiProxy.networkLabel(netType)
        val effDpi = NothingDpiProxy.effectiveMode.value
        val presetId = NativeByeDpiEngine.activePresetId ?: AppSettings.getPresetForNetwork(netType)
        val presetObj = NativeByeDpiEngine.findPreset(presetId)
        return "$netLbl | $effDpi | ${presetObj.title}"
    }

    private fun httpsViaByeDpiSocks(
        context: Context,
        method: String,
        url: String,
        jsonBody: String? = null,
        extraAccept: String = "application/json"
    ): Pair<Int, String> {
        var port = NativeByeDpiEngine.getRunningPort()
        if (port <= 0 && !NothingDpiProxy.isVpnActive.value) {
            val netType = NothingDpiProxy.currentNetType()
            port = NativeByeDpiEngine.hotSwap(context.applicationContext, AppSettings.getPresetForNetwork(netType))
        }
        if (port <= 0) throw IllegalStateException("ByeDPI порт недоступен")
        return Socks5TlsClient.execute(
            proxyPort = port,
            method = method,
            url = url,
            jsonBody = jsonBody,
            accept = extraAccept,
            userAgent = "NothingTube-Report/2.5",
            connectTimeoutMs = 9_500,
            readTimeoutMs = 14_000
        )
    }

    private fun executeDirectHttp(
        method: String,
        url: String,
        jsonBody: String? = null,
        extraAccept: String = "application/json"
    ): Pair<Int, String> {
        val rb = Request.Builder()
            .url(url)
            .header("User-Agent", "NothingTube-Report/2.5")
            .header("Accept", extraAccept)
        when (method) {
            "POST" -> rb.post((jsonBody ?: "").toRequestBody(JSON_MEDIA)).header("Content-Type", "application/json")
            "PUT" -> rb.put((jsonBody ?: "").toRequestBody(JSON_MEDIA)).header("Content-Type", "application/json")
            else -> rb.get()
        }
        return directClient.newCall(rb.build()).execute().use { resp ->
            resp.code to resp.body?.string().orEmpty()
        }
    }

    private fun executeViaAppProxyHttp(
        method: String,
        url: String,
        jsonBody: String? = null,
        extraAccept: String = "application/json"
    ): Pair<Int, String> {
        val rb = Request.Builder()
            .url(url)
            .header("User-Agent", "NothingTube-Report/2.5")
            .header("Accept", extraAccept)
            .header(DpiAutoReconnect.INTERNAL_PROBE_HEADER, "1")
        when (method) {
            "POST" -> rb.post((jsonBody ?: "").toRequestBody(JSON_MEDIA)).header("Content-Type", "application/json")
            "PUT" -> rb.put((jsonBody ?: "").toRequestBody(JSON_MEDIA)).header("Content-Type", "application/json")
            else -> rb.get()
        }
        return NetworkClient.probeHttpClient.newCall(rb.build()).execute().use { resp ->
            resp.code to resp.body?.string().orEmpty()
        }
    }

    private fun executeHttpSmart(
        context: Context,
        method: String,
        url: String,
        jsonBody: String? = null,
        preferBypassWhenNoVpn: Boolean = false,
        extraAccept: String = "application/json"
    ): Pair<Int, String> {
        val vpn = NothingDpiProxy.isVpnActive.value
        val effMode = NothingDpiProxy.effectiveMode.value
        val useAppTunnel = effMode == "custom_vpn" || effMode == "custom_proxy"
        val canUseByeDpi = !vpn && (NativeByeDpiEngine.getRunningPort() > 0 || NativeByeDpiEngine.isBinaryAvailable(context))
        if (useAppTunnel) {
            val tunAttempt = try { executeViaAppProxyHttp(method, url, jsonBody, extraAccept) } catch (_: Throwable) { null }
            if (tunAttempt != null && tunAttempt.first in 200..499) return tunAttempt
            return executeDirectHttp(method, url, jsonBody, extraAccept)
        }
        if (preferBypassWhenNoVpn && !vpn) {
            val proxyAttempt = try { executeViaAppProxyHttp(method, url, jsonBody, extraAccept) } catch (_: Throwable) { null }
            if (proxyAttempt != null && proxyAttempt.first in 200..499) return proxyAttempt
            if (canUseByeDpi) {
                val socksAttempt = try { httpsViaByeDpiSocks(context, method, url, jsonBody, extraAccept) } catch (_: Throwable) { null }
                if (socksAttempt != null && socksAttempt.first in 200..499) return socksAttempt
            }
            return executeDirectHttp(method, url, jsonBody, extraAccept)
        }
        return try {
            executeDirectHttp(method, url, jsonBody, extraAccept)
        } catch (directErr: Throwable) {
            val proxyAttempt = try { executeViaAppProxyHttp(method, url, jsonBody, extraAccept) } catch (_: Throwable) { null }
            if (proxyAttempt != null && proxyAttempt.first in 200..499) return proxyAttempt
            if (canUseByeDpi) {
                try { httpsViaByeDpiSocks(context, method, url, jsonBody, extraAccept) } catch (_: Throwable) { throw directErr }
            } else {
                throw directErr
            }
        }
    }

    suspend fun saveTelegramConfigToCloud(
        context: Context,
        botToken: String,
        chatId: String
    ): Result<String> = withContext(Dispatchers.IO) {
        init(context)
        val cleanInput = botToken.trim()
        val cleanChat = chatId.trim()
        if (cleanInput.isBlank() && cleanChat.isBlank()) {
            cachedWebhookUrl = ""
            cachedChatId = ""
            AppSettings.setDevTelegramConfig("", "")
            prefs?.edit()?.remove(KEY_WEBHOOK_URL)?.remove(KEY_TOKEN_B64)?.remove(KEY_CHAT_ID)?.apply()
            return@withContext Result.success("Настройки Telegram-бота очищены")
        }
        if (cleanInput.startsWith("https://")) {
            cachedWebhookUrl = cleanInput
            cachedChatId = cleanChat
            AppSettings.setDevTelegramConfig("", cleanChat)
            prefs?.edit()
                ?.putString(KEY_WEBHOOK_URL, cleanInput)
                ?.remove(KEY_TOKEN_B64)
                ?.putString(KEY_CHAT_ID, cleanChat)
                ?.apply()
            return@withContext Result.success("HTTPS Webhook сохранён")
        }
        if (tgBotTokenRegex.matches(cleanInput)) {
            if (cleanChat.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Укажи Chat ID (свой ID или ID группы/канала)"))
            }
            cachedWebhookUrl = ""
            cachedChatId = cleanChat
            AppSettings.setDevTelegramConfig(cleanInput, cleanChat)
            prefs?.edit()
                ?.remove(KEY_WEBHOOK_URL)
                ?.remove(KEY_TOKEN_B64)
                ?.putString(KEY_CHAT_ID, cleanChat)
                ?.apply()
            return@withContext Result.success("Telegram-бот сохранён (только на этом устройстве)")
        }
        Result.failure(
            IllegalArgumentException("Укажи токен бота от @BotFather (формат 123456:ABC...) или https:// Webhook URL")
        )
    }

    suspend fun syncTelegramConfigFromCloud(context: Context, force: Boolean = false): Pair<String, String> = withContext(Dispatchers.IO) {
        init(context)
        getSavedEndpointOrToken(context) to getSavedChatId(context)
    }

    suspend fun sendTestBotMessage(context: Context): Result<String> = withContext(Dispatchers.IO) {
        init(context)
        if (!isConfiguredLocally(context)) {
            return@withContext Result.failure(IllegalStateException("Сначала введи Bot Token + Chat ID (или HTTPS Webhook)"))
        }
        val txt = "NothingTube — тест Telegram-бота прошёл успешно.\nУстройство: ${buildDeviceSummary(context)}\nСеть: ${buildNetworkSummary()}"
        deliverToTelegramOrWebhook(context, txt, enqueueOnFailure = false)
    }

    private fun pushToBugWatchQueue(
        context: Context,
        id: String,
        level: String,
        tag: String,
        message: String,
        device: String,
        details: String
    ): Boolean {
        return try {
            val body = JSONObject().apply {
                put("id", id)
                put("ts", System.currentTimeMillis())
                put("level", level)
                put("tag", tag.take(32))
                put("message", SecureStorage.redactSensitive(message).take(220))
                put("device", device.take(180))
                put("stack", SecureStorage.redactSensitive(details).take(2600))
                put("crumbs", JSONArray())
            }
            val (code, _) = executeHttpSmart(
                context,
                "PUT",
                "$DB_BASE_URL/rooms/NT_BUGS/$id.json",
                body.toString(),
                preferBypassWhenNoVpn = false
            )
            code in 200..299
        } catch (_: Throwable) {
            false
        }
    }

    suspend fun forwardCloudReportsToTelegram(context: Context, hoursBack: Int = 48): Result<String> = withContext(Dispatchers.IO) {
        init(context)
        if (!isConfiguredLocally(context)) {
            return@withContext Result.failure(IllegalStateException("Сначала сохрани Bot Token + Chat ID"))
        }
        try {
            val (code, body) = executeHttpSmart(context, "GET", "$DB_BASE_URL/rooms/NT_BUGS.json")
            if (code !in 200..299 || !body.trim().startsWith("{")) {
                return@withContext Result.failure(IllegalStateException("Нет новых отчётов в облаке (HTTP $code)"))
            }
            val root = JSONObject(body)
            val cutoff = System.currentTimeMillis() - hoursBack * 3600L * 1000L
            val items = ArrayList<JSONObject>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val obj = root.optJSONObject(k) ?: continue
                if (obj.optLong("ts", 0L) >= cutoff) {
                    if (obj.optString("id", "").isBlank()) obj.put("id", k)
                    items.add(obj)
                }
            }
            if (items.isEmpty()) {
                return@withContext Result.success("Новых отчётов за $hoursBack ч нет")
            }
            items.sortByDescending { it.optLong("ts", 0L) }
            val top = items.take(8)
            val digest = buildString {
                appendLine("ОТЧЁТЫ ПОЛЬЗОВАТЕЛЕЙ NOTHINGTUBE (${items.size} за ${hoursBack}ч)")
                top.forEachIndexed { idx, o ->
                    appendLine()
                    appendLine("${idx + 1}. [${o.optString("level", "REPORT")}/${o.optString("tag", "App")}] ${formatTimestamp(o.optLong("ts", 0L))}")
                    appendLine("Устройство: ${o.optString("device", "—").take(120)}")
                    appendLine("Ошибка: ${o.optString("message", "—").take(220)}")
                    val st = o.optString("stack", "").trim()
                    if (st.isNotBlank()) appendLine(st.take(260))
                }
            }.take(3800)
            val sent = deliverToTelegramOrWebhook(context, digest)
            if (sent.isSuccess) Result.success("Отправлено в Telegram: ${top.size} из ${items.size} отчётов") else sent
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun sendErrorReportToTelegram(
        context: Context,
        title: String,
        errorText: String,
        details: String = "",
        extraLogs: List<String> = emptyList()
    ): Result<String> = withContext(Dispatchers.IO) {
        init(context)
        val appCtx = context.applicationContext
        val nowMs = System.currentTimeMillis()
        val tsStr = formatTimestamp(nowMs)
        val dev = buildDeviceSummary(appCtx)
        val net = buildNetworkSummary()
        val safeErr = SecureStorage.redactSensitive(errorText).take(400)
        val safeDetails = SecureStorage.redactSensitive(details).take(1500)
        val netLogs = sanitizeLogs(if (extraLogs.isNotEmpty()) extraLogs else NetworkClient.getLogs(), 12)

        val msg = buildString {
            appendLine("ОШИБКА NOTHINGTUBE: ${title.take(80)}")
            appendLine("Время: $tsStr")
            appendLine("Устройство: $dev")
            appendLine("Сеть: $net")
            appendLine("Ошибка: $safeErr")
            if (safeDetails.isNotBlank()) {
                appendLine("--- Детали ---")
                appendLine(safeDetails)
            }
            if (netLogs.isNotEmpty()) {
                appendLine("--- Логи ---")
                append(netLogs.joinToString("\n").take(1200))
            }
        }.take(3900)

        val repId = "err_${nowMs}_${(100..999).random()}"
        var savedCloud = false
        try {
            val fbBody = JSONObject().apply {
                put("id", repId)
                put("ts", nowMs)
                put("device", dev.take(160))
                put("network", net.take(120))
                put("preset", title.take(140))
                put("reason", safeErr.take(580))
                put("logs", (safeDetails + "\n" + netLogs.joinToString("\n")).trim().take(2400))
            }
            val (fbCode, _) = executeHttpSmart(appCtx, "PUT", "$DB_BASE_URL/rooms/NT_DPI_REPORTS/$repId.json", fbBody.toString())
            savedCloud = fbCode in 200..299
        } catch (_: Throwable) {}
        if (pushToBugWatchQueue(appCtx, repId, "USER_REPORT", title.take(30), safeErr, "$dev | $net", (safeDetails + "\n" + netLogs.joinToString("\n")).trim())) {
            savedCloud = true
        }

        var whOk = false
        var whErr: String? = null
        if (isConfiguredLocally(appCtx)) {
            val res = deliverToTelegramOrWebhook(appCtx, msg)
            if (res.isSuccess) whOk = true else whErr = res.exceptionOrNull()?.message
        }
        when {
            whOk -> Result.success("Ошибка отправлена разработчику")
            savedCloud -> Result.success("Отчёт сохранён в облако разработчика")
            !whErr.isNullOrBlank() -> Result.failure(IllegalStateException("Ошибка отправки: $whErr"))
            else -> Result.failure(IllegalStateException("Нет связи для отправки отчёта"))
        }
    }

    suspend fun sendSupportMessage(
        context: Context,
        category: String,
        userContact: String,
        message: String,
        includeDiagnostics: Boolean = true
    ): Result<String> = withContext(Dispatchers.IO) {
        init(context)
        val cleanMsg = message.trim()
        if (cleanMsg.length < 3) return@withContext Result.failure(IllegalArgumentException("Напишите сообщение (от 3 символов)"))
        val appCtx = context.applicationContext
        val nowMs = System.currentTimeMillis()
        val tsStr = formatTimestamp(nowMs)
        val dev = buildDeviceSummary(appCtx)
        val net = buildNetworkSummary()
        val contact = userContact.trim().ifBlank { "не указан" }
        val logs = if (includeDiagnostics) sanitizeLogs(NetworkClient.getLogs(), 10).joinToString("\n") else ""

        val tgText = buildString {
            appendLine("ПОДДЕРЖКА NOTHINGTUBE [$category]")
            appendLine("Время: $tsStr")
            appendLine("Контакт для ответа: $contact")
            if (includeDiagnostics) {
                appendLine("Устройство: $dev")
                appendLine("Сеть: $net")
            }
            appendLine("--- Сообщение ---")
            appendLine(cleanMsg.take(2000))
            if (logs.isNotBlank()) {
                appendLine("--- Последние логи ---")
                append(logs.take(1000))
            }
        }.take(3900)

        val supId = "sup_${nowMs}_${(100..999).random()}"
        var savedCloud = false
        try {
            val fbBody = JSONObject().apply {
                put("id", supId)
                put("ts", nowMs)
                put("device", if (includeDiagnostics) dev.take(160) else "hidden")
                put("network", if (includeDiagnostics) net.take(120) else "hidden")
                put("preset", "Поддержка: $category ($contact)".take(140))
                put("reason", cleanMsg.take(580))
                put("logs", logs.take(1500))
            }
            val (fbCode, _) = executeHttpSmart(appCtx, "PUT", "$DB_BASE_URL/rooms/NT_DPI_REPORTS/$supId.json", fbBody.toString())
            savedCloud = fbCode in 200..299
        } catch (_: Throwable) {}
        if (pushToBugWatchQueue(appCtx, supId, "USER_REPORT", "Support:$category", "$contact: $cleanMsg", if (includeDiagnostics) "$dev | $net" else "hidden", logs)) {
            savedCloud = true
        }

        var whOk = false
        var whErr: String? = null
        if (isConfiguredLocally(appCtx)) {
            val res = deliverToTelegramOrWebhook(appCtx, tgText)
            if (res.isSuccess) whOk = true else whErr = res.exceptionOrNull()?.message
        }
        when {
            whOk -> Result.success("Сообщение доставлено в поддержку")
            savedCloud -> Result.success("Сообщение сохранено — разработчик увидит его в Firebase Console")
            !whErr.isNullOrBlank() -> Result.failure(IllegalStateException("Не удалось отправить: $whErr"))
            else -> Result.failure(IllegalStateException("Нет соединения для отправки"))
        }
    }

    suspend fun sendLatestStableDownloadsToTelegram(context: Context): Result<String> = withContext(Dispatchers.IO) {
        init(context)
        if (!isConfiguredLocally(context)) {
            return@withContext Result.failure(IllegalStateException("Сначала настрой Telegram-бота в СИСТ."))
        }
        try {
            val (code, rawBody) = executeHttpSmart(context, "GET", RELEASES_API_URL, preferBypassWhenNoVpn = false, extraAccept = "application/vnd.github+json")
            val raw = rawBody.trim()
            if (code !in 200..299 || !raw.startsWith("[")) return@withContext Result.failure(IllegalStateException("GitHub API HTTP $code"))
            val arr = JSONArray(raw)
            data class StableRelInfo(val tag: String, val date: String, val downloads: Long, val assetLines: List<String>)
            var latestStable: StableRelInfo? = null
            var prevStable: StableRelInfo? = null
            var totalStableDl = 0L
            var stableCount = 0
            var totalAllDl = 0L
            var allCount = 0
            for (i in 0 until arr.length()) {
                val r = arr.optJSONObject(i) ?: continue
                if (r.optBoolean("draft", false)) continue
                val tag = r.optString("tag_name", "").trim()
                val isBeta = r.optBoolean("prerelease", false) || tag.contains("beta", true) || tag.contains("alpha", true) || tag.contains("rc", true) || tag.contains("dev", true)
                val assets = r.optJSONArray("assets")
                var relDl = 0L
                val aLines = ArrayList<String>()
                if (assets != null) {
                    for (j in 0 until assets.length()) {
                        val a = assets.optJSONObject(j) ?: continue
                        val cnt = a.optLong("download_count", 0L)
                        relDl += cnt
                        val nm = a.optString("name", "")
                        if (nm.isNotBlank()) aLines.add("  • $nm: $cnt")
                    }
                }
                totalAllDl += relDl
                allCount++
                if (!isBeta) {
                    totalStableDl += relDl
                    stableCount++
                    val pub = r.optString("published_at", "").take(10)
                    val info = StableRelInfo(tag.ifBlank { "release" }, pub, relDl, aLines)
                    if (latestStable == null) latestStable = info else if (prevStable == null) prevStable = info
                }
            }
            val stable = latestStable ?: return@withContext Result.failure(IllegalStateException("На GitHub не найдено стабильных релизов"))
            val report = buildString {
                appendLine("СТАТИСТИКА СКАЧИВАНИЙ NOTHINGTUBE")
                appendLine("Дата: ${formatTimestamp(System.currentTimeMillis())}")
                appendLine()
                appendLine("Последнее крупное обновление: ${stable.tag} (${stable.date})")
                appendLine("Скачиваний: ${stable.downloads}")
                if (stable.assetLines.size > 1) stable.assetLines.forEach { appendLine(it) }
                if (prevStable != null) {
                    appendLine()
                    appendLine("Предыдущее крупное (${prevStable.tag}): ${prevStable.downloads} скач.")
                }
                appendLine()
                appendLine("Всего по крупным релизам ($stableCount): $totalStableDl")
                appendLine("Всего по всем релизам с бетами ($allCount): $totalAllDl")
            }
            val sent = deliverToTelegramOrWebhook(context, report)
            if (sent.isSuccess) Result.success("Отправлено: ${stable.tag} — ${stable.downloads} скач.") else sent
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun fetchBotInboxMessages(context: Context, forwardNewToOwner: Boolean = true): Result<List<TgInboxMessage>> = withContext(Dispatchers.IO) {
        Result.failure(IllegalStateException("Прямое чтение Telegram Bot API из клиента отключено для защиты токена")) 
    }

    suspend fun replyViaBot(context: Context, targetChatId: String, replyText: String): Result<String> = withContext(Dispatchers.IO) {
        Result.failure(IllegalStateException("Прямые ответы через клиент отключены — используй серверный прокси или Telegram"))
    }

    suspend fun sendDpiReport(context: Context, reason: String, videoId: String? = null): Result<String> = withContext(Dispatchers.IO) {
        init(context)
        val appCtx = context.applicationContext
        val ver = AppUpdater.getCurrentVersionName(appCtx)
        val vpn = NothingDpiProxy.isVpnActive.value
        val netType = NothingDpiProxy.currentNetType()
        val netLbl = if (vpn) "VPN (${NothingDpiProxy.networkLabel(netType)})" else NothingDpiProxy.networkLabel(netType)
        val dpiMode = AppSettings.dpiBypassMode.value
        val effDpi = NothingDpiProxy.effectiveMode.value
        val presetId = NativeByeDpiEngine.activePresetId ?: AppSettings.getPresetForNetwork(netType)
        val presetObj = NativeByeDpiEngine.findPreset(presetId)
        val logs = sanitizeLogs(NetworkClient.getLogs(), 18).joinToString("\n")
        val safeReason = SecureStorage.redactSensitive(reason).take(220)
        val devStr = "${Build.MANUFACTURER} ${Build.MODEL} | Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
        val nowMs = System.currentTimeMillis()
        val tsStr = formatTimestamp(nowMs)

        val reportText = buildString {
            appendLine("NothingTube DPI Report (v$ver)")
            appendLine("Время: $tsStr")
            appendLine("Устройство: $devStr")
            appendLine("Сеть: $netLbl | Режим: $dpiMode ($effDpi)")
            appendLine("Стратегия: ${presetObj.title} [${presetObj.id}]")
            if (!videoId.isNullOrBlank()) appendLine("Видео ID: $videoId")
            appendLine("Причина: $safeReason")
            appendLine("Поток: ${YouTubeRepository.lastStreamSource} (${YouTubeRepository.lastStreamLoadMs} мс)")
            if (logs.isNotBlank()) {
                appendLine("--- Логи ---")
                append(logs)
            }
        }.take(3800)

        val reportId = "dpi_${nowMs}_${(100..999).random()}"
        var savedCloud = false
        try {
            val fbBody = JSONObject().apply {
                put("id", reportId)
                put("ts", nowMs)
                put("device", "v$ver | $devStr".take(160))
                put("network", "$netLbl | $effDpi".take(120))
                put("preset", "${presetObj.title} (${presetObj.id})".take(140))
                put("reason", safeReason.take(580))
                put("logs", logs.take(2200))
            }
            val (fbCode, _) = executeHttpSmart(appCtx, "PUT", "$DB_BASE_URL/rooms/NT_DPI_REPORTS/$reportId.json", fbBody.toString())
            savedCloud = fbCode in 200..299
        } catch (_: Throwable) {}
        if (pushToBugWatchQueue(appCtx, reportId, "USER_REPORT", "DPI_Report", "$netLbl | ${presetObj.title}: $safeReason", "v$ver | $devStr", reportText)) {
            savedCloud = true
        }

        var whOk = false
        var whErr: String? = null
        if (isConfiguredLocally(appCtx)) {
            val res = deliverToTelegramOrWebhook(appCtx, reportText)
            if (res.isSuccess) whOk = true else whErr = res.exceptionOrNull()?.message
        }
        CrashBugTracker.recordIssue("DPI_Report", "$netLbl | ${presetObj.title}: $safeReason", "WARN", logs.take(1600))
        when {
            whOk -> Result.success("Отчёт отправлен разработчику")
            savedCloud -> Result.success("Отчёт сохранён в облако разработчика")
            !whErr.isNullOrBlank() -> Result.failure(IllegalStateException("Не удалось отправить: $whErr"))
            else -> Result.failure(IllegalStateException("Нет связи для отправки отчёта"))
        }
    }

    suspend fun fetchCloudDpiReports(): Result<List<DpiCloudReport>> = withContext(Dispatchers.IO) {
        Result.failure(IllegalStateException("Чтение NT_DPI_REPORTS закрыто правилами безопасности — смотри отчёты в Firebase Console"))
    }

    private fun enqueuePendingTelegram(context: Context, text: String) {
        init(context)
        val sp = prefs ?: return
        synchronized(pendingQueueLock) {
            val arr = try { JSONArray(sp.getString(KEY_PENDING_TG, "[]") ?: "[]") } catch (_: Throwable) { JSONArray() }
            val list = ArrayList<String>(arr.length() + 1)
            for (i in 0 until arr.length()) {
                arr.optString(i).takeIf { it.isNotBlank() }?.let { list.add(it) }
            }
            val trimmed = text.take(3900)
            if (list.lastOrNull() != trimmed) list.add(trimmed)
            val capped = if (list.size > 6) list.takeLast(6) else list
            sp.edit().putString(KEY_PENDING_TG, JSONArray(capped).toString()).apply()
            hasPendingTg = capped.isNotEmpty()
        }
    }

    fun flushPendingTelegramAsync(context: Context) {
        val appCtx = context.applicationContext
        init(appCtx)
        if (!hasPendingTg || !isConfiguredLocally(appCtx)) return
        val now = System.currentTimeMillis()
        if (now - lastFlushMs < 8_000L) return
        if (!flushInFlight.compareAndSet(false, true)) return
        lastFlushMs = now
        bgScope.launch {
            try {
                val sp = prefs ?: return@launch
                val pending = synchronized(pendingQueueLock) {
                    val arr = try { JSONArray(sp.getString(KEY_PENDING_TG, "[]") ?: "[]") } catch (_: Throwable) { JSONArray() }
                    List(arr.length()) { i -> arr.optString(i) }.filter { it.isNotBlank() }
                }
                if (pending.isEmpty()) {
                    hasPendingTg = false
                    return@launch
                }
                val remaining = ArrayList<String>()
                var failed = false
                for (msg in pending) {
                    if (failed) {
                        remaining.add(msg)
                        continue
                    }
                    val res = deliverToTelegramOrWebhook(appCtx, msg, enqueueOnFailure = false)
                    if (res.isFailure) {
                        remaining.add(msg)
                        failed = true
                    }
                }
                synchronized(pendingQueueLock) {
                    if (remaining.isEmpty()) {
                        sp.edit().remove(KEY_PENDING_TG).apply()
                        hasPendingTg = false
                    } else {
                        sp.edit().putString(KEY_PENDING_TG, JSONArray(remaining).toString()).apply()
                        hasPendingTg = true
                    }
                }
            } catch (_: Throwable) {
            } finally {
                flushInFlight.set(false)
            }
        }
    }

    private fun deliverToTelegramOrWebhook(context: Context, text: String, enqueueOnFailure: Boolean = true): Result<String> {
        val tok = AppSettings.devTgBotToken.value.trim()
        val chat = getSavedChatId(context)
        val res = if (tok.isNotBlank() && chat.isNotBlank()) {
            try {
                val payload = JSONObject().apply {
                    put("chat_id", chat)
                    put("text", text.take(3900))
                    put("disable_web_page_preview", true)
                }
                val url = "https://api.telegram.org/bot$tok/sendMessage"
                val (code, body) = executeHttpSmart(context, "POST", url, payload.toString(), preferBypassWhenNoVpn = true)
                if (code in 200..299) Result.success("Доставлено в Telegram")
                else Result.failure(IllegalStateException("Telegram HTTP $code: ${body.take(120)}"))
            } catch (t: Throwable) {
                Result.failure(t)
            }
        } else {
            postToWebhook(context, text)
        }
        if (res.isFailure && enqueueOnFailure && isConfiguredLocally(context)) {
            enqueuePendingTelegram(context, text)
        }
        return res
    }

    private fun postToWebhook(context: Context, text: String): Result<String> {
        val wh = cachedWebhookUrl
        if (!wh.startsWith("https://")) return Result.failure(IllegalStateException("Telegram-бот или Webhook не настроены"))
        return try {
            val payload = JSONObject().put("text", text)
            val (code, body) = executeHttpSmart(context, "POST", wh, payload.toString(), preferBypassWhenNoVpn = true)
            if (code in 200..299) Result.success("Сообщение доставлено")
            else Result.failure(IllegalStateException("Webhook HTTP $code: ${body.take(120)}"))
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }
}
