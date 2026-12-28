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
    private const val DB_BASE_URL = "https://nothingtube-sync-default-rtdb.europe-west1.firebasedatabase.app"
    private const val RELEASES_API_URL = "https://api.github.com/repos/goglasima704-png/NothingTube/releases?per_page=100"
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    private val timeFormatter = DateTimeFormatter.ofPattern("dd.MM HH:mm:ss", Locale.US)
    private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile private var prefs: SharedPreferences? = null
    @Volatile private var cachedChatId: String = ""
    @Volatile private var cachedWebhookUrl: String = ""

    private val ipv4FirstDns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val all = Dns.SYSTEM.lookup(hostname)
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
            cachedWebhookUrl = sp.getString(KEY_WEBHOOK_URL, "").orEmpty().trim()
                .takeIf { it.startsWith("https://") }.orEmpty()
        }
    }

    fun prefetchConfigAsync(context: Context) {
        init(context.applicationContext)
    }

    fun getSavedChatId(context: Context): String {
        init(context)
        return cachedChatId
    }

    fun isConfiguredLocally(context: Context): Boolean {
        init(context)
        return cachedWebhookUrl.startsWith("https://")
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

    private fun executeHttpSmart(
        context: Context,
        method: String,
        url: String,
        jsonBody: String? = null,
        preferBypassWhenNoVpn: Boolean = false,
        extraAccept: String = "application/json"
    ): Pair<Int, String> {
        val vpn = NothingDpiProxy.isVpnActive.value
        val canUseByeDpi = !vpn && (NativeByeDpiEngine.getRunningPort() > 0 || NativeByeDpiEngine.isBinaryAvailable(context))
        if (preferBypassWhenNoVpn && canUseByeDpi) {
            val socksAttempt = try { httpsViaByeDpiSocks(context, method, url, jsonBody, extraAccept) } catch (_: Throwable) { null }
            if (socksAttempt != null && socksAttempt.first in 200..499) return socksAttempt
            return executeDirectHttp(method, url, jsonBody, extraAccept)
        }
        return try {
            executeDirectHttp(method, url, jsonBody, extraAccept)
        } catch (directErr: Throwable) {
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
        if (cleanInput.isBlank()) {
            cachedWebhookUrl = ""
            cachedChatId = ""
            prefs?.edit()?.remove(KEY_WEBHOOK_URL)?.remove(KEY_TOKEN_B64)?.remove(KEY_CHAT_ID)?.apply()
            return@withContext Result.success("Настройки Webhook очищены")
        }
        if (!cleanInput.startsWith("https://")) {
            return@withContext Result.failure(
                IllegalArgumentException("Хранение Bot Token в клиенте отключено по безопасности. Укажи HTTPS Webhook URL серверного прокси")
            )
        }
        cachedWebhookUrl = cleanInput
        cachedChatId = cleanChat
        prefs?.edit()
            ?.putString(KEY_WEBHOOK_URL, cleanInput)
            ?.remove(KEY_TOKEN_B64)
            ?.putString(KEY_CHAT_ID, cleanChat)
            ?.apply()
        Result.success("HTTPS Webhook сохранён локально")
    }

    suspend fun syncTelegramConfigFromCloud(context: Context, force: Boolean = false): Pair<String, String> = withContext(Dispatchers.IO) {
        init(context)
        "" to cachedChatId
    }

    suspend fun sendTestBotMessage(context: Context): Result<String> = withContext(Dispatchers.IO) {
        init(context)
        if (!cachedWebhookUrl.startsWith("https://")) {
            return@withContext Result.failure(IllegalStateException("Укажи HTTPS Webhook URL серверного прокси"))
        }
        val txt = "NothingTube — тест Webhook прошёл успешно.\nУстройство: ${buildDeviceSummary(context)}\nСеть: ${buildNetworkSummary()}"
        postToWebhook(context, txt)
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

        var whOk = false
        var whErr: String? = null
        if (cachedWebhookUrl.startsWith("https://")) {
            val res = postToWebhook(appCtx, msg)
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

        var whOk = false
        var whErr: String? = null
        if (cachedWebhookUrl.startsWith("https://")) {
            val res = postToWebhook(appCtx, tgText)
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
        if (!cachedWebhookUrl.startsWith("https://")) {
            return@withContext Result.failure(IllegalStateException("Сначала укажи HTTPS Webhook в СИСТ."))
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
            val sent = postToWebhook(context, report)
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

        var whOk = false
        var whErr: String? = null
        if (cachedWebhookUrl.startsWith("https://")) {
            val res = postToWebhook(appCtx, reportText)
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

    private fun postToWebhook(context: Context, text: String): Result<String> {
        val wh = cachedWebhookUrl
        if (!wh.startsWith("https://")) return Result.failure(IllegalStateException("Webhook не настроен"))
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
