package com.nothingtube.app.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.Inet4Address
import java.net.InetAddress
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

data class DpiCloudState(
    val rev: Int = 0,
    val cloudCount: Int = 0,
    val lastSyncMs: Long = 0L,
    val isSyncing: Boolean = false,
    val statusText: String = "Встроенная база стратегий"
)

object DpiCloudUpdater {
    private const val PREFS_NAME = "nothingtube_dpi_cloud_v1"
    private const val KEY_RAW_JSON = "cloud_presets_json"
    private const val KEY_REV = "cloud_presets_rev"
    private const val KEY_LAST_SYNC = "cloud_presets_last_sync"
    private const val SYNC_INTERVAL_MS = 6L * 3_600_000L
    private const val FIREBASE_URL = "https://nothingtube-sync-default-rtdb.europe-west1.firebasedatabase.app/rooms/NT_CONFIG/dpi_presets.json"
    private const val GITHUB_RAW_URL = "https://raw.githubusercontent.com/goglasima704-png/NothingTube/main/dpi_presets.json"
    private const val JSDELIVR_URL = "https://cdn.jsdelivr.net/gh/goglasima704-png/NothingTube@main/dpi_presets.json"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncInFlight = AtomicBoolean(false)
    @Volatile private var prefs: SharedPreferences? = null

    private val _state = MutableStateFlow(DpiCloudState())
    val state: StateFlow<DpiCloudState> = _state.asStateFlow()

    private val ipv4Dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val all = Dns.SYSTEM.lookup(hostname)
            val v4 = all.filterIsInstance<Inet4Address>()
            val other = all.filter { it !is Inet4Address }
            return if (v4.isNotEmpty()) v4 + other else all
        }
    }

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(ipv4Dns)
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(9, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    fun init(context: Context) {
        if (prefs != null) return
        synchronized(this) {
            if (prefs != null) return
            val appCtx = context.applicationContext
            val sp = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs = sp
            val savedRaw = sp.getString(KEY_RAW_JSON, null)
            val savedRev = sp.getInt(KEY_REV, 0)
            val lastSync = sp.getLong(KEY_LAST_SYNC, 0L)
            if (!savedRaw.isNullOrBlank()) {
                val parsed = parsePresetsJson(savedRaw)
                if (parsed != null && parsed.second.isNotEmpty()) {
                    NativeByeDpiEngine.applyCloudPresets(appCtx, parsed.second, isNewRevision = false)
                    _state.value = DpiCloudState(
                        rev = maxOf(savedRev, parsed.first),
                        cloudCount = parsed.second.size,
                        lastSyncMs = lastSync,
                        isSyncing = false,
                        statusText = "Облачная база rev #${maxOf(savedRev, parsed.first)} (${parsed.second.size} стратегий)"
                    )
                }
            }
        }
    }

    fun syncIfDueAsync(context: Context) {
        val appCtx = context.applicationContext
        init(appCtx)
        val last = prefs?.getLong(KEY_LAST_SYNC, 0L) ?: 0L
        if (System.currentTimeMillis() - last < SYNC_INTERVAL_MS) return
        scope.launch { syncNow(appCtx, force = false) }
    }

    suspend fun syncNow(context: Context, force: Boolean = true): Result<String> = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        init(appCtx)
        if (!syncInFlight.compareAndSet(false, true)) {
            return@withContext Result.success("Обновление базы уже идёт...")
        }
        _state.value = _state.value.copy(isSyncing = true)
        try {
            val urls = listOf(FIREBASE_URL, GITHUB_RAW_URL, JSDELIVR_URL)
            val results = coroutineScope {
                urls.map { u ->
                    async(Dispatchers.IO) {
                        val body = fetchUrlSmart(u) ?: return@async null
                        val parsed = parsePresetsJson(body) ?: return@async null
                        if (parsed.second.isEmpty()) null else Triple(parsed.first, body, parsed.second)
                    }
                }.awaitAll().filterNotNull()
            }
            val best = results.maxByOrNull { it.first }
            val bestRev = best?.first ?: -1
            val bestRaw = best?.second
            val bestList = best?.third
            val now = System.currentTimeMillis()
            if (bestList != null && bestRaw != null) {
                val prevRev = prefs?.getInt(KEY_REV, 0) ?: 0
                val isNew = bestRev > prevRev
                prefs?.edit()
                    ?.putString(KEY_RAW_JSON, bestRaw)
                    ?.putInt(KEY_REV, bestRev)
                    ?.putLong(KEY_LAST_SYNC, now)
                    ?.apply()
                NativeByeDpiEngine.applyCloudPresets(appCtx, bestList, isNewRevision = isNew)
                val msg = if (isNew) "Обновлено до rev #$bestRev (${bestList.size} стратегий)" else "Актуальная база rev #$bestRev (${bestList.size} стратегий)"
                _state.value = DpiCloudState(bestRev, bestList.size, now, false, msg)
                NetworkClient.log("DPI база: $msg")
                Result.success(msg)
            } else {
                if (!force) {
                    prefs?.edit()?.putLong(KEY_LAST_SYNC, now - (SYNC_INTERVAL_MS - 30 * 60_000L))?.apply()
                }
                _state.value = _state.value.copy(isSyncing = false)
                Result.failure(IllegalStateException("Не удалось загрузить базу стратегий"))
            }
        } catch (t: Throwable) {
            _state.value = _state.value.copy(isSyncing = false)
            Result.failure(t)
        } finally {
            syncInFlight.set(false)
        }
    }

    private fun parsePresetsJson(raw: String): Pair<Int, List<ByeDpiPreset>>? {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("{")) return null
        return try {
            val root = JSONObject(trimmed)
            val rev = root.optInt("rev", 1)
            val arr = root.optJSONArray("presets") ?: return null
            val out = ArrayList<ByeDpiPreset>(arr.length())
            val safeIdRegex = Regex("^[a-zA-Z0-9_-]{2,48}$")
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id", "").trim()
                if (!safeIdRegex.matches(id) || id == "custom") continue
                val title = o.optString("title", "").trim().take(60)
                val desc = o.optString("desc", "").trim().take(160)
                val prio = o.optInt("mobilePriority", 2).coerceIn(1, 9)
                val argsArr: JSONArray? = o.optJSONArray("args")
                val rawArgs = ArrayList<String>()
                if (argsArr != null) {
                    for (j in 0 until argsArr.length()) {
                        argsArr.optString(j, "").trim().takeIf { it.isNotEmpty() }?.let { rawArgs.add(it) }
                    }
                } else {
                    val rawStr = o.optString("args", "").trim()
                    if (rawStr.isNotBlank()) rawArgs.addAll(NativeByeDpiEngine.parseCustomArgs(rawStr))
                }
                val safeArgs = NativeByeDpiEngine.sanitizeArgs(rawArgs)
                if (title.isNotBlank() && safeArgs.isNotEmpty()) {
                    out.add(ByeDpiPreset(id, title, desc.ifBlank { "Облачная стратегия" }, safeArgs, prio))
                }
            }
            if (out.isEmpty()) null else (rev to out)
        } catch (_: Throwable) {
            null
        }
    }

    private fun fetchUrlSmart(url: String): String? {
        val direct = try {
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", "NothingTube-DpiUpdater/2.5")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string() else null
            }
        } catch (_: Throwable) {
            null
        }
        if (!direct.isNullOrBlank() && direct.trim().startsWith("{")) return direct
        if (NothingDpiProxy.isVpnActive.value) return null
        val port = NativeByeDpiEngine.getRunningPort()
        if (port <= 0) return null
        return try {
            val (code, body) = Socks5TlsClient.execute(
                proxyPort = port,
                method = "GET",
                url = url,
                userAgent = "NothingTube-DpiUpdater/2.5",
                maxResponseBytes = 512 * 1024
            )
            if (code in 200..299 && body.trim().startsWith("{")) body.trim() else null
        } catch (_: Throwable) {
            null
        }
    }
}
