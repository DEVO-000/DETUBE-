package com.nothingtube.app.data

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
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

object DpiReportSender {
    private const val PREFS_NAME = "nothingtube_tg_report_v1"
    private const val KEY_TOKEN_B64 = "tg_token_b64"
    private const val KEY_CHAT_ID = "tg_chat_id"
    private const val DB_BASE_URL = "https://nothingtube-sync-default-rtdb.europe-west1.firebasedatabase.app"
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    private val timeFmt = SimpleDateFormat("dd.MM HH:mm:ss", Locale.US)

    @Volatile private var prefs: SharedPreferences? = null
    @Volatile private var cachedToken: String = ""
    @Volatile private var cachedChatId: String = ""
    @Volatile private var lastConfigSyncMs: Long = 0L

    private val directClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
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
            cachedToken = decodeB64(sp.getString(KEY_TOKEN_B64, "").orEmpty())
            cachedChatId = sp.getString(KEY_CHAT_ID, "").orEmpty().trim()
        }
    }

    fun getSavedChatId(context: Context): String {
        init(context)
        return cachedChatId
    }

    fun isConfiguredLocally(context: Context): Boolean {
        init(context)
        return cachedToken.isNotBlank() && cachedChatId.isNotBlank()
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

    suspend fun saveTelegramConfigToCloud(
        context: Context,
        botToken: String,
        chatId: String
    ): Result<String> = withContext(Dispatchers.IO) {
        init(context)
        val cleanToken = botToken.trim()
        val cleanChat = chatId.trim()
        if (cleanToken.isNotBlank() && !cleanToken.contains(":")) {
            return@withContext Result.failure(IllegalArgumentException("Неверный формат токена бота"))
        }
        val b64 = encodeB64(cleanToken)
        cachedToken = cleanToken
        cachedChatId = cleanChat
        lastConfigSyncMs = System.currentTimeMillis()
        prefs?.edit()
            ?.putString(KEY_TOKEN_B64, b64)
            ?.putString(KEY_CHAT_ID, cleanChat)
            ?.apply()
        try {
            val body = JSONObject().apply {
                put("token_b64", b64)
                put("chat_id", cleanChat)
                put("updated_at", System.currentTimeMillis())
            }
            val req = Request.Builder()
                .url("$DB_BASE_URL/rooms/NT_CONFIG/tg_report.json")
                .put(body.toString().toRequestBody(JSON_MEDIA))
                .header("Content-Type", "application/json")
                .build()
            directClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("Firebase HTTP ${resp.code}"))
                }
            }
            Result.success(if (cleanToken.isBlank()) "Настройки бота очищены" else "Telegram-бот сохранён для всех пользователей")
        } catch (t: Throwable) {
            Result.failure(IllegalStateException("Сохранено локально, облако: ${t.message ?: t.javaClass.simpleName}"))
        }
    }

    suspend fun syncTelegramConfigFromCloud(context: Context, force: Boolean = false): Pair<String, String> = withContext(Dispatchers.IO) {
        init(context)
        val now = System.currentTimeMillis()
        if (!force && cachedToken.isNotBlank() && cachedChatId.isNotBlank() && (now - lastConfigSyncMs) < 10 * 60_000L) {
            return@withContext cachedToken to cachedChatId
        }
        try {
            val req = Request.Builder()
                .url("$DB_BASE_URL/rooms/NT_CONFIG/tg_report.json")
                .header("Accept", "application/json")
                .get()
                .build()
            directClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty().trim()
                if (resp.isSuccessful && raw.startsWith("{")) {
                    val obj = JSONObject(raw)
                    val tok = decodeB64(obj.optString("token_b64", ""))
                    val cid = obj.optString("chat_id", "").trim()
                    if (tok.isNotBlank() && cid.isNotBlank()) {
                        cachedToken = tok
                        cachedChatId = cid
                        lastConfigSyncMs = now
                        prefs?.edit()
                            ?.putString(KEY_TOKEN_B64, obj.optString("token_b64", ""))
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
        if (tok.isBlank() || cid.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Сначала укажи Bot Token и Chat ID"))
        }
        val ver = AppUpdater.getCurrentVersionName(context)
        val txt = "NothingTube v$ver — тест Telegram-бота отчётов прошёл успешно.\nУстройство: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})"
        postToTelegram(tok, cid, txt)
    }

    suspend fun sendDpiReport(
        context: Context,
        reason: String,
        videoId: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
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
        val logs = NetworkClient.getLogs().take(18).joinToString("\n")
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
            appendLine("Причина: ${reason.take(180)}")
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
                put("reason", reason.take(200))
                put("logs", logs.take(2200))
            }
            val fbReq = Request.Builder()
                .url("$DB_BASE_URL/rooms/NT_DPI_REPORTS/$reportId.json")
                .put(fbBody.toString().toRequestBody(JSON_MEDIA))
                .header("Content-Type", "application/json")
                .build()
            directClient.newCall(fbReq).execute().use { r ->
                savedCloud = r.isSuccessful
            }
        } catch (_: Throwable) {
        }

        val (tok, cid) = syncTelegramConfigFromCloud(appCtx, force = false)
        var tgOk = false
        var tgErr: String? = null
        if (tok.isNotBlank() && cid.isNotBlank()) {
            val tgRes = postToTelegram(tok, cid, reportText)
            if (tgRes.isSuccess) {
                tgOk = true
            } else {
                tgErr = tgRes.exceptionOrNull()?.message
            }
        }

        CrashBugTracker.recordIssue("DPI_Report", "$netLbl | ${presetObj.title}: $reason", "WARN", logs.take(1600))

        when {
            tgOk -> Result.success("Отчёт отправлен разработчику в Telegram")
            savedCloud -> Result.success("Отчёт сохранён в облако разработчика")
            !tgErr.isNullOrBlank() -> Result.failure(IllegalStateException("Не удалось отправить: $tgErr"))
            else -> Result.failure(IllegalStateException("Нет связи для отправки отчёта"))
        }
    }

    suspend fun fetchCloudDpiReports(): Result<List<DpiCloudReport>> = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("$DB_BASE_URL/rooms/NT_DPI_REPORTS.json")
                .header("Accept", "application/json")
                .get()
                .build()
            directClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty().trim()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("HTTP ${resp.code}"))
                }
                if (raw.isBlank() || raw == "null" || !raw.startsWith("{")) {
                    return@withContext Result.success(emptyList())
                }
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
            }
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private fun postToTelegram(token: String, chatId: String, text: String): Result<String> {
        return try {
            val payload = JSONObject().apply {
                put("chat_id", chatId)
                put("text", text)
                put("disable_web_page_preview", true)
            }
            val req = Request.Builder()
                .url("https://api.telegram.org/bot$token/sendMessage")
                .post(payload.toString().toRequestBody(JSON_MEDIA))
                .header("Content-Type", "application/json")
                .build()
            directClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    Result.success("Сообщение доставлено в Telegram")
                } else {
                    val errBody = resp.body?.string().orEmpty().take(120)
                    Result.failure(IllegalStateException("Telegram HTTP ${resp.code}: $errBody"))
                }
            }
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }
}
