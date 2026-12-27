package com.nothingtube.app.data

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.util.Base64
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
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.Socket
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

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
    private const val KEY_LAST_FWD_UPD = "tg_last_fwd_update_id"
    private const val DB_BASE_URL = "https://nothingtube-sync-default-rtdb.europe-west1.firebasedatabase.app"
    private const val RELEASES_API_URL = "https://api.github.com/repos/goglasima704-png/NothingTube/releases?per_page=100"
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    private val timeFmt = SimpleDateFormat("dd.MM HH:mm:ss", Locale.US)
    private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile private var prefs: SharedPreferences? = null
    @Volatile private var cachedToken: String = ""
    @Volatile private var cachedChatId: String = ""
    @Volatile private var cachedWebhookUrl: String = ""
    @Volatile private var lastConfigSyncMs: Long = 0L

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

    fun init(context: Context) {
        if (prefs != null) return
        synchronized(this) {
            if (prefs != null) return
            val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs = sp
            val rawTok = sp.getString(KEY_TOKEN_B64, "").orEmpty()
            cachedToken = decodeB64(SecureStorage.decrypt(rawTok))
            if (rawTok.isNotBlank() && !SecureStorage.isEncrypted(rawTok)) {
                sp.edit().putString(KEY_TOKEN_B64, SecureStorage.encrypt(rawTok)).apply()
            }
            cachedChatId = sp.getString(KEY_CHAT_ID, "").orEmpty().trim()
            cachedWebhookUrl = sp.getString(KEY_WEBHOOK_URL, "").orEmpty().trim()
        }
    }

    fun prefetchConfigAsync(context: Context) {
        val appCtx = context.applicationContext
        init(appCtx)
        bgScope.launch {
            try { syncTelegramConfigFromCloud(appCtx, force = false) } catch (_: Throwable) {}
        }
    }

    fun getSavedChatId(context: Context): String {
        init(context)
        return cachedChatId
    }

    fun isConfiguredLocally(context: Context): Boolean {
        init(context)
        return cachedWebhookUrl.startsWith("https://") || (cachedToken.isNotBlank() && cachedChatId.isNotBlank())
    }

    private fun encodeB64(raw: String): String {
        if (raw.isBlank()) return ""
        return try {
            Base64.encodeToString(raw.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        } catch (_: Throwable) {
            ""
        }
    }

    private fun decodeB64(b64: String): String {
        if (b64.isBlank()) return ""
        return try {
            String(Base64.decode(b64, Base64.DEFAULT), Charsets.UTF_8).trim()
        } catch (_: Throwable) {
            ""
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

    private fun findHeaderEnd(bytes: ByteArray): Int {
        for (i in 0..(bytes.size - 4)) {
            if (bytes[i] == 13.toByte() && bytes[i + 1] == 10.toByte() && bytes[i + 2] == 13.toByte() && bytes[i + 3] == 10.toByte()) {
                return i
            }
        }
        return -1
    }

    private fun dechunkBytes(src: ByteArray): ByteArray {
        return try {
            val out = ByteArrayOutputStream()
            var pos = 0
            while (pos < src.size) {
                var crlf = pos
                while (crlf + 1 < src.size && !(src[crlf] == 13.toByte() && src[crlf + 1] == 10.toByte())) crlf++
                if (crlf + 1 >= src.size) break
                val sizeLine = String(src, pos, crlf - pos, Charsets.ISO_8859_1).substringBefore(';').trim()
                val chunkLen = sizeLine.toIntOrNull(16) ?: break
                pos = crlf + 2
                if (chunkLen <= 0) break
                val avail = minOf(chunkLen, (src.size - pos).coerceAtLeast(0))
                if (avail > 0) out.write(src, pos, avail)
                pos += avail + 2
            }
            val res = out.toByteArray()
            if (res.isNotEmpty()) res else src
        } catch (_: Throwable) {
            src
        }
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
        val uri = URI(url)
        val host = uri.host ?: throw IllegalArgumentException("Bad host")
        val path = buildString {
            append(uri.rawPath?.takeIf { it.isNotEmpty() } ?: "/")
            if (!uri.rawQuery.isNullOrBlank()) append("?").append(uri.rawQuery)
        }
        val ipv4 = try { InetAddress.getAllByName(host).firstOrNull { it is Inet4Address } } catch (_: Throwable) { null }
        var rawSock: Socket? = null
        var sslSock: SSLSocket? = null
        try {
            rawSock = NativeByeDpiEngine.openSocks5Tunnel(port, host, 443, ipv4, 9_500)
            val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
            sslSock = factory.createSocket(rawSock, host, 443, true) as SSLSocket
            sslSock.soTimeout = 14_000
            val params = sslSock.sslParameters
            params.serverNames = listOf(SNIHostName(host))
            sslSock.sslParameters = params
            sslSock.startHandshake()
            val bodyBytes = jsonBody?.toByteArray(Charsets.UTF_8)
            val head = buildString {
                append("$method $path HTTP/1.1\r\n")
                append("Host: $host\r\n")
                append("User-Agent: NothingTube-Report/2.5\r\n")
                append("Accept: $extraAccept\r\n")
                append("Accept-Encoding: identity\r\n")
                if (bodyBytes != null) {
                    append("Content-Type: application/json; charset=utf-8\r\n")
                    append("Content-Length: ${bodyBytes.size}\r\n")
                }
                append("Connection: close\r\n\r\n")
            }
            val out = sslSock.outputStream
            out.write(head.toByteArray(Charsets.ISO_8859_1))
            if (bodyBytes != null) out.write(bodyBytes)
            out.flush()
            val bis = BufferedInputStream(sslSock.inputStream, 16_384)
            val allOut = ByteArrayOutputStream()
            val buf = ByteArray(8_192)
            while (true) {
                val n = bis.read(buf)
                if (n <= 0) break
                allOut.write(buf, 0, n)
            }
            val rawBytes = allOut.toByteArray()
            val sepIdx = findHeaderEnd(rawBytes)
            if (sepIdx < 0) throw IllegalStateException("Пустой ответ от $host")
            val headerStr = String(rawBytes, 0, sepIdx, Charsets.ISO_8859_1)
            val statusLine = headerStr.lineSequence().firstOrNull().orEmpty()
            val code = statusLine.split(" ").getOrNull(1)?.toIntOrNull() ?: 0
            val isChunked = headerStr.contains("transfer-encoding: chunked", ignoreCase = true)
            val bodySlice = rawBytes.copyOfRange(sepIdx + 4, rawBytes.size)
            val decoded = if (isChunked) dechunkBytes(bodySlice) else bodySlice
            return code to String(decoded, Charsets.UTF_8)
        } finally {
            try { sslSock?.close() } catch (_: Throwable) {}
            try { rawSock?.close() } catch (_: Throwable) {}
        }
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
        val cleanChat = chatId.trim()
        val cleanToken = botToken.trim().ifBlank { if (cleanChat.isNotBlank()) cachedToken else "" }
        if (cleanToken.isNotBlank() && !cleanToken.contains(":") && !cleanToken.startsWith("https://")) {
            return@withContext Result.failure(IllegalArgumentException("Укажи HTTPS Webhook URL или Bot Token"))
        }
        if (cleanToken.startsWith("https://")) {
            cachedWebhookUrl = cleanToken
            cachedToken = ""
            cachedChatId = cleanChat
            lastConfigSyncMs = System.currentTimeMillis()
            prefs?.edit()
                ?.putString(KEY_WEBHOOK_URL, cleanToken)
                ?.remove(KEY_TOKEN_B64)
                ?.putString(KEY_CHAT_ID, cleanChat)
                ?.apply()
            return@withContext Result.success("Webhook сохранён локально (в Firebase настрой webhook_url через консоль)")
        }
        val b64 = encodeB64(cleanToken)
        cachedToken = cleanToken
        cachedChatId = cleanChat
        lastConfigSyncMs = System.currentTimeMillis()
        prefs?.edit()
            ?.putString(KEY_TOKEN_B64, SecureStorage.encrypt(b64))
            ?.putString(KEY_CHAT_ID, cleanChat)
            ?.apply()
        Result.success(if (cleanToken.isBlank()) "Локальные настройки бота очищены" else "Сохранено локально в зашифрованном хранилище")
    }

    suspend fun syncTelegramConfigFromCloud(context: Context, force: Boolean = false): Pair<String, String> = withContext(Dispatchers.IO) {
        init(context)
        val now = System.currentTimeMillis()
        if (!force && (cachedWebhookUrl.startsWith("https://") || (cachedToken.isNotBlank() && cachedChatId.isNotBlank())) && (now - lastConfigSyncMs) < 10 * 60_000L) {
            return@withContext cachedToken to cachedChatId
        }
        try {
            val (code, rawBody) = executeHttpSmart(
                context = context,
                method = "GET",
                url = "$DB_BASE_URL/rooms/NT_CONFIG/tg_report.json",
                preferBypassWhenNoVpn = false
            )
            val raw = rawBody.trim()
            if (code in 200..299) {
                if (raw == "null" || raw.isBlank()) {
                    cachedToken = ""
                    cachedChatId = ""
                    cachedWebhookUrl = ""
                    lastConfigSyncMs = now
                    prefs?.edit()?.remove(KEY_TOKEN_B64)?.remove(KEY_CHAT_ID)?.remove(KEY_WEBHOOK_URL)?.apply()
                } else if (raw.startsWith("{")) {
                    val obj = JSONObject(raw)
                    val wh = obj.optString("webhook_url", "").trim().takeIf { it.startsWith("https://") }.orEmpty()
                    val cid = obj.optString("chat_id", "").trim()
                    lastConfigSyncMs = now
                    if (wh.isNotBlank()) {
                        cachedWebhookUrl = wh
                        cachedToken = ""
                        cachedChatId = cid
                        prefs?.edit()
                            ?.putString(KEY_WEBHOOK_URL, wh)
                            ?.remove(KEY_TOKEN_B64)
                            ?.putString(KEY_CHAT_ID, cid)
                            ?.apply()
                    } else {
                        val rawB64 = obj.optString("token_b64", "").trim()
                        val tok = decodeB64(rawB64)
                        cachedWebhookUrl = ""
                        cachedToken = tok
                        cachedChatId = cid
                        prefs?.edit()
                            ?.remove(KEY_WEBHOOK_URL)
                            ?.putString(KEY_TOKEN_B64, SecureStorage.encrypt(rawB64))
                            ?.putString(KEY_CHAT_ID, cid)
                            ?.apply()
                    }
                }
            }
        } catch (_: Throwable) {
        }
        cachedToken to cachedChatId
    }

    suspend fun sendTestBotMessage(context: Context): Result<String> = withContext(Dispatchers.IO) {
        val (tok, cid) = syncTelegramConfigFromCloud(context, force = true)
        if (cachedWebhookUrl.isBlank() && (tok.isBlank() || cid.isBlank())) {
            return@withContext Result.failure(IllegalStateException("Сначала укажи Webhook или Bot Token и Chat ID"))
        }
        val txt = "NothingTube — тест Telegram прошёл успешно.\nУстройство: ${buildDeviceSummary(context)}\nСеть: ${buildNetworkSummary()}"
        postToTelegramOrWebhook(context, tok, cid, txt)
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
        val tsStr = timeFmt.format(Date(nowMs))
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
                put("device", dev)
                put("network", net)
                put("preset", title.take(80))
                put("reason", safeErr.take(300))
                put("logs", (safeDetails + "\n" + netLogs.joinToString("\n")).trim().take(2400))
            }
            val (fbCode, _) = executeHttpSmart(appCtx, "PUT", "$DB_BASE_URL/rooms/NT_DPI_REPORTS/$repId.json", fbBody.toString())
            savedCloud = fbCode in 200..299
        } catch (_: Throwable) {}

        val (tok, cid) = syncTelegramConfigFromCloud(appCtx, force = false)
        var tgOk = false
        var tgErr: String? = null
        if (cachedWebhookUrl.startsWith("https://") || (tok.isNotBlank() && cid.isNotBlank())) {
            val res = postToTelegramOrWebhook(appCtx, tok, cid, msg)
            if (res.isSuccess) tgOk = true else tgErr = res.exceptionOrNull()?.message
        }
        when {
            tgOk -> Result.success("Ошибка отправлена разработчику в Telegram")
            savedCloud -> Result.success("Отчёт сохранён в облако разработчика")
            !tgErr.isNullOrBlank() -> Result.failure(IllegalStateException("Ошибка отправки: $tgErr"))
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
        val tsStr = timeFmt.format(Date(nowMs))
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
                put("device", if (includeDiagnostics) dev else "hidden")
                put("network", if (includeDiagnostics) net else "hidden")
                put("preset", "Поддержка: $category ($contact)")
                put("reason", cleanMsg.take(500))
                put("logs", logs.take(1500))
            }
            val (fbCode, _) = executeHttpSmart(appCtx, "PUT", "$DB_BASE_URL/rooms/NT_DPI_REPORTS/$supId.json", fbBody.toString())
            savedCloud = fbCode in 200..299
        } catch (_: Throwable) {}

        val (tok, cid) = syncTelegramConfigFromCloud(appCtx, force = false)
        var tgOk = false
        var tgErr: String? = null
        if (cachedWebhookUrl.startsWith("https://") || (tok.isNotBlank() && cid.isNotBlank())) {
            val res = postToTelegramOrWebhook(appCtx, tok, cid, tgText)
            if (res.isSuccess) tgOk = true else tgErr = res.exceptionOrNull()?.message
        }
        when {
            tgOk -> Result.success("Сообщение доставлено в поддержку (Telegram)")
            savedCloud -> Result.success("Сообщение сохранено — разработчик увидит его в консоли")
            !tgErr.isNullOrBlank() -> Result.failure(IllegalStateException("Не удалось отправить: $tgErr"))
            else -> Result.failure(IllegalStateException("Нет соединения для отправки"))
        }
    }

    suspend fun sendLatestStableDownloadsToTelegram(context: Context): Result<String> = withContext(Dispatchers.IO) {
        val (tok, cid) = syncTelegramConfigFromCloud(context, force = true)
        if (cachedWebhookUrl.isBlank() && (tok.isBlank() || cid.isBlank())) {
            return@withContext Result.failure(IllegalStateException("Сначала подключи Telegram в СИСТ."))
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
                appendLine("Дата: ${timeFmt.format(Date())}")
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
            val sent = postToTelegramOrWebhook(context, tok, cid, report)
            if (sent.isSuccess) Result.success("Отправлено в Telegram: ${stable.tag} — ${stable.downloads} скач.") else sent
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun fetchBotInboxMessages(context: Context, forwardNewToOwner: Boolean = true): Result<List<TgInboxMessage>> = withContext(Dispatchers.IO) {
        init(context)
        val (tok, ownerCid) = syncTelegramConfigFromCloud(context, force = true)
        if (tok.isBlank()) return@withContext Result.failure(IllegalStateException("Доступно только с локальным Bot Token"))
        try {
            val (code, bodyStr) = executeHttpSmart(context, "GET", "https://api.telegram.org/bot$tok/getUpdates?limit=30&allowed_updates=%5B%22message%22%5D", preferBypassWhenNoVpn = true)
            if (code !in 200..299) return@withContext Result.failure(IllegalStateException("Telegram HTTP $code"))
            val root = JSONObject(bodyStr)
            val resArr = root.optJSONArray("result") ?: JSONArray()
            val lastFwd = prefs?.getLong(KEY_LAST_FWD_UPD, 0L) ?: 0L
            var maxFwd = lastFwd
            val out = ArrayList<TgInboxMessage>()
            for (i in 0 until resArr.length()) {
                val upd = resArr.optJSONObject(i) ?: continue
                val updId = upd.optLong("update_id", 0L)
                val msg = upd.optJSONObject("message") ?: continue
                val text = msg.optString("text", "").trim()
                if (text.isBlank() || text == "/start") continue
                val chatObj = msg.optJSONObject("chat") ?: continue
                val chatId = chatObj.optLong("id", 0L).toString()
                if (chatId == "0" || chatId == ownerCid) continue
                val fromObj = msg.optJSONObject("from")
                val name = listOf(fromObj?.optString("first_name", "").orEmpty(), fromObj?.optString("last_name", "").orEmpty()).filter { it.isNotBlank() }.joinToString(" ").ifBlank { "Пользователь" }
                val uname = fromObj?.optString("username", "").orEmpty()
                val item = TgInboxMessage(updId, chatId, name, uname, text, msg.optLong("date", 0L))
                out.add(item)
                if (forwardNewToOwner && ownerCid.isNotBlank() && updId > lastFwd) {
                    val handleStr = if (uname.isNotBlank()) " (@$uname)" else ""
                    if (postToTelegramOrWebhook(context, tok, ownerCid, "СООБЩЕНИЕ В БОТ ОТ $name$handleStr [ID: $chatId]:\n\n$text").isSuccess && updId > maxFwd) maxFwd = updId
                }
            }
            if (maxFwd > lastFwd) prefs?.edit()?.putLong(KEY_LAST_FWD_UPD, maxFwd)?.apply()
            Result.success(out.sortedByDescending { it.updateId }.take(15))
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun replyViaBot(context: Context, targetChatId: String, replyText: String): Result<String> = withContext(Dispatchers.IO) {
        val clean = replyText.trim()
        if (clean.isBlank()) return@withContext Result.failure(IllegalArgumentException("Пустой ответ"))
        val (tok, _) = syncTelegramConfigFromCloud(context, force = false)
        if (tok.isBlank()) return@withContext Result.failure(IllegalStateException("Бот не настроен локально"))
        postToTelegramOrWebhook(context, tok, targetChatId.trim(), "Ответ поддержки NothingTube:\n\n$clean")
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
        val tsStr = timeFmt.format(Date(nowMs))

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
                put("device", "v$ver | $devStr")
                put("network", "$netLbl | $effDpi")
                put("preset", "${presetObj.title} (${presetObj.id})")
                put("reason", safeReason)
                put("logs", logs.take(2200))
            }
            val (fbCode, _) = executeHttpSmart(appCtx, "PUT", "$DB_BASE_URL/rooms/NT_DPI_REPORTS/$reportId.json", fbBody.toString())
            savedCloud = fbCode in 200..299
        } catch (_: Throwable) {}

        val (tok, cid) = syncTelegramConfigFromCloud(appCtx, force = false)
        var tgOk = false
        var tgErr: String? = null
        if (cachedWebhookUrl.startsWith("https://") || (tok.isNotBlank() && cid.isNotBlank())) {
            val tgRes = postToTelegramOrWebhook(appCtx, tok, cid, reportText)
            if (tgRes.isSuccess) tgOk = true else tgErr = tgRes.exceptionOrNull()?.message
        }
        CrashBugTracker.recordIssue("DPI_Report", "$netLbl | ${presetObj.title}: $safeReason", "WARN", logs.take(1600))
        when {
            tgOk -> Result.success("Отчёт отправлен разработчику в Telegram")
            savedCloud -> Result.success("Отчёт сохранён в облако разработчика")
            !tgErr.isNullOrBlank() -> Result.failure(IllegalStateException("Не удалось отправить: $tgErr"))
            else -> Result.failure(IllegalStateException("Нет связи для отправки отчёта"))
        }
    }

    suspend fun fetchCloudDpiReports(): Result<List<DpiCloudReport>> = withContext(Dispatchers.IO) {
        try {
            val (code, rawBody) = executeDirectHttp("GET", "$DB_BASE_URL/rooms/NT_DPI_REPORTS.json")
            val raw = rawBody.trim()
            if (code !in 200..299) return@withContext Result.failure(IllegalStateException("HTTP $code"))
            if (raw.isBlank() || raw == "null" || !raw.startsWith("{")) return@withContext Result.success(emptyList())
            val root = JSONObject(raw)
            val out = ArrayList<DpiCloudReport>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val o = root.optJSONObject(k) ?: continue
                out.add(
                    DpiCloudReport(
                        id = o.optString("id", k),
                        timestampMs = o.optLong("ts", 0L),
                        device = o.optString("device", ""),
                        network = o.optString("network", ""),
                        preset = o.optString("preset", ""),
                        reason = o.optString("reason", ""),
                        logs = o.optString("logs", "")
                    )
                )
            }
            Result.success(out.sortedByDescending { it.timestampMs }.take(15))
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private fun postToTelegramOrWebhook(context: Context, token: String, chatId: String, text: String): Result<String> {
        val wh = cachedWebhookUrl
        if (wh.startsWith("https://")) {
            return try {
                val payload = JSONObject().put("text", text)
                val (code, body) = executeHttpSmart(context, "POST", wh, payload.toString(), preferBypassWhenNoVpn = true)
                if (code in 200..299) Result.success("Сообщение доставлено")
                else Result.failure(IllegalStateException("Webhook HTTP $code: ${body.take(120)}"))
            } catch (t: Throwable) {
                Result.failure(t)
            }
        }
        if (token.isBlank() || chatId.isBlank()) return Result.failure(IllegalStateException("Telegram не настроен"))
        return try {
            val payload = JSONObject().apply {
                put("chat_id", chatId)
                put("text", text)
                put("disable_web_page_preview", true)
            }
            val (code, body) = executeHttpSmart(context, "POST", "https://api.telegram.org/bot$token/sendMessage", payload.toString(), preferBypassWhenNoVpn = true)
            if (code in 200..299) Result.success("Сообщение доставлено в Telegram")
            else Result.failure(IllegalStateException("Telegram HTTP $code: ${body.take(120)}"))
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }
}
