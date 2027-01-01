package com.nothingtube.app.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

data class ByeDpiPreset(
    val id: String,
    val title: String,
    val desc: String,
    val args: List<String>,
    val mobilePriority: Int = 5
)

data class AutoPickResult(
    val preset: ByeDpiPreset?,
    val summary: String,
    val success: Boolean
)

object NativeByeDpiEngine {
    private const val SCORE_PREFS = "nothingtube_dpi_scores_v1"
    private const val KEY_MIGRATION_VER = "_dpi_migration_ver"
    private const val CURRENT_MIGRATION_VER = 10
    private val watchdogScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile private var scorePrefs: SharedPreferences? = null
    @Volatile private var cloudPresetsList: List<ByeDpiPreset> = emptyList()
    @Volatile private var cloudPresetIds: Set<String> = emptySet()
    private val scoreCache = ConcurrentHashMap<String, Int>()

    fun init(context: Context) {
        if (scorePrefs != null) return
        synchronized(this) {
            if (scorePrefs != null) return
            val appCtx = context.applicationContext
            val sp = appCtx.getSharedPreferences(SCORE_PREFS, Context.MODE_PRIVATE)
            scorePrefs = sp
            val savedVer = sp.getInt(KEY_MIGRATION_VER, 0)
            if (savedVer < CURRENT_MIGRATION_VER) {
                scoreCache.clear()
                sp.edit().clear().putInt(KEY_MIGRATION_VER, CURRENT_MIGRATION_VER).apply()
                val bestId = presets.firstOrNull { it.id == "dis_split_ladder_2026" }?.id ?: presets.first().id
                if (AppSettings.nativeDpiPresetWifi.value != "custom") {
                    AppSettings.setPresetForNetwork("wifi", bestId, triggerRestart = false)
                }
                if (AppSettings.nativeDpiPresetMobile.value != "custom") {
                    AppSettings.setPresetForNetwork("mobile", bestId, triggerRestart = false)
                }
                YouTubeRepository.clearStreamCache()
                NetworkClient.log("DPI авто-миграция v$CURRENT_MIGRATION_VER -> $bestId")
            } else {
                for ((k, v) in sp.all) {
                    if (k != KEY_MIGRATION_VER && v is Int) scoreCache[k] = v
                }
            }
        }
    }

    fun applyCloudPresets(context: Context, list: List<ByeDpiPreset>, isNewRevision: Boolean) {
        if (list.isEmpty()) return
        cloudPresetsList = list
        cloudPresetIds = list.map { it.id }.toHashSet()
        if (isNewRevision) {
            val appCtx = context.applicationContext
            init(appCtx)
            if (isStrategyLockedFresh() && activePresetId != null && list.any { it.id == activePresetId }) {
                NetworkClient.log("DPI база обновлена (текущая стратегия работает — без сброса)")
                return
            }
            scoreCache.clear()
            scorePrefs?.edit()?.clear()?.putInt(KEY_MIGRATION_VER, CURRENT_MIGRATION_VER)?.apply()
            val topId = list.first().id
            if (AppSettings.nativeDpiPresetWifi.value != "custom") {
                AppSettings.setPresetForNetwork("wifi", topId, triggerRestart = false)
            }
            if (AppSettings.nativeDpiPresetMobile.value != "custom") {
                AppSettings.setPresetForNetwork("mobile", topId, triggerRestart = false)
            }
            val needByeDpi = NothingDpiProxy.isByeDpiOnlyActive() ||
                (CustomProxyEngine.hybridModeEnabled.value && !NothingDpiProxy.isVpnActive.value &&
                    (NothingDpiProxy.effectiveMode.value == "custom_vpn" || NothingDpiProxy.effectiveMode.value == "custom_proxy"))
            if (needByeDpi) {
                hotSwap(appCtx, topId)
                NetworkClient.evictAllConnections(prewarm = false)
                YouTubeRepository.clearStreamCache()
            }
        }
    }

    fun ensureAliveAsync(context: Context) {
        val shouldRun = NothingDpiProxy.isByeDpiOnlyActive() ||
            (CustomProxyEngine.hybridModeEnabled.value && !NothingDpiProxy.isVpnActive.value &&
                (NothingDpiProxy.effectiveMode.value == "custom_vpn" || NothingDpiProxy.effectiveMode.value == "custom_proxy"))
        if (!shouldRun) return
        val appCtx = context.applicationContext
        watchdogScope.launch {
            val p = activePort
            val proc = process
            val portReachable = if (p > 0 && proc != null && proc.isAlive) {
                try {
                    Socket().use { s ->
                        s.connect(InetSocketAddress("127.0.0.1", p), 150)
                        true
                    }
                } catch (_: Throwable) {
                    false
                }
            } else {
                false
            }
            val stillNeed = NothingDpiProxy.isByeDpiOnlyActive() ||
                (CustomProxyEngine.hybridModeEnabled.value && !NothingDpiProxy.isVpnActive.value &&
                    (NothingDpiProxy.effectiveMode.value == "custom_vpn" || NothingDpiProxy.effectiveMode.value == "custom_proxy"))
            if (!portReachable && stillNeed) {
                NetworkClient.log("ByeDPI сторож: ядро выгружено в фоне — перезапуск")
                stop()
                val netType = NothingDpiProxy.currentNetType()
                val target = AppSettings.getPresetForNetwork(netType)
                val newPort = hotSwap(appCtx, target)
                if (newPort > 0) {
                    NothingDpiProxy.clearDnsCache()
                    NetworkClient.evictAllConnections(prewarm = true)
                    warmUpLivePort()
                }
            }
        }
    }

    suspend fun hardResetBypassState(context: Context): AutoPickResult = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        init(appCtx)
        scoreCache.clear()
        scorePrefs?.edit()?.clear()?.putInt(KEY_MIGRATION_VER, CURRENT_MIGRATION_VER)?.apply()
        stop()
        NothingDpiProxy.clearDnsCache()
        NothingDpiProxy.clearFailedMediaNode()
        YouTubeRepository.clearStreamCache()
        NetworkClient.evictAllConnections(prewarm = false)
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            com.nothingtube.app.ui.player.ActiveVideoWebHolder.releaseAll()
        }
        try {
            DpiCloudUpdater.syncNow(appCtx, force = true)
        } catch (_: Throwable) {
        }
        val topId = presets.first().id
        AppSettings.setPresetForNetwork("wifi", topId, triggerRestart = false)
        AppSettings.setPresetForNetwork("mobile", topId, triggerRestart = false)
        NetworkClient.log("DPI: полный сброс состояния (как переустановка)")
        if (NothingDpiProxy.isVpnActive.value) {
            AutoPickResult(findPreset(topId), "Состояние обхода сброшено (сейчас активен VPN)", true)
        } else {
            autoPickBestPreset(appCtx, NothingDpiProxy.currentNetType())
        }
    }

    fun getPresetScore(netType: String, presetId: String): Int {
        val scopedKey = "${NothingDpiProxy.currentNetworkKey()}_$presetId"
        return scoreCache[scopedKey] ?: scoreCache["${netType}_$presetId"] ?: 0
    }

    fun recordPresetOutcome(netType: String, presetId: String?, ok: Boolean) {
        if (presetId.isNullOrBlank() || presetId == "custom") return
        val netKey = NothingDpiProxy.currentNetworkKey()
        val scopedKey = "${netKey}_$presetId"
        val fallbackKey = "${netType}_$presetId"
        val curScoped = scoreCache[scopedKey] ?: 0
        val nextScoped = if (ok) (curScoped + 4).coerceAtMost(32) else (curScoped - 5).coerceAtLeast(-24)
        scoreCache[scopedKey] = nextScoped
        val ed = scorePrefs?.edit()?.putInt(scopedKey, nextScoped)
        if (scopedKey != fallbackKey) {
            val curBase = scoreCache[fallbackKey] ?: 0
            val nextBase = if (ok) (curBase + 2).coerceAtMost(24) else (curBase - 3).coerceAtLeast(-18)
            scoreCache[fallbackKey] = nextBase
            ed?.putInt(fallbackKey, nextBase)
        }
        ed?.apply()
    }

    private val builtInPresets: List<ByeDpiPreset> = listOf(
        ByeDpiPreset(
            id = "dis_split_ladder_2026",
            title = "Лесенка Disorder+Split (2026)",
            desc = "Строгий TLS-фильтр + чередование Disorder/Split по всему SNI -> каскад TLSRec + OOB",
            args = listOf("-Kt", "-d1", "-d3+s", "-s6+s", "-d9+s", "-s12+s", "-d15+s", "-s20+s", "-d25+s", "-s30+s", "-a1", "-At,r,s", "-Kt", "-r1+s", "-d1", "-s2+s", "-s6+s", "-a1", "-At,r,s", "-Kt", "-r1+s", "-o1", "-s2+s", "-a1"),
            mobilePriority = 1
        ),
        ByeDpiPreset(
            id = "ru_sni_disorder_clean_2026",
            title = "Чистый TLS-Каскад 2026 (Без Fake)",
            desc = "Без фейков и TTL: Disorder + SNI Split -> TLSRec+Disorder -> OOB+TLSRec (стабильный для РФ)",
            args = listOf("-Kt", "-d1", "-s1+s", "-s4+s", "-s10+s", "-a1", "-At,r,s", "-Kt", "-r1+s", "-d1", "-s2+s", "-s8+s", "-a1", "-At,r,s", "-Kt", "-r1+s", "-o1", "-s2+s", "-a1"),
            mobilePriority = 1
        ),
        ByeDpiPreset(
            id = "universal_2026_cascade",
            title = "Универсал 2026 (Все сети)",
            desc = "Строгий каскад без split-cancel: TLSRec+Split -> Disorder+SNI -> OOB -> Fake ya.ru TTL4",
            args = listOf("-r1+s", "-s1+s", "-s3+s", "-a1", "-At,r,s", "-r1+s", "-d1", "-s1+s", "-s4+s", "-a1", "-At,r,s", "-r1+s", "-o1", "-s2+s", "-a1", "-At,r,s", "-r1+s", "-f1", "-t4", "-n", "ya.ru", "-d2", "-s1+s", "-a1"),
            mobilePriority = 1
        ),
        ByeDpiPreset(
            id = "tcp_buf_sni_2026",
            title = "TCP-Буфер + SNI Анти-16КБ",
            desc = "Мелкий TCP-буфер 1024Б + Disorder + многослойный срез SNI (против ТСПУ на 4G/Wi-Fi)",
            args = listOf("-b1024", "-r1+s", "-r3+s", "-d1", "-s1+s", "-s4+s", "-a1", "-At,r,s", "-b1024", "-r1+s", "-o1", "-s2+s", "-s6+s", "-a1", "-At,r,s", "-b2048", "-r1+s", "-f1", "-t5", "-n", "ya.ru", "-s1+s", "-a1"),
            mobilePriority = 1
        ),
        ByeDpiPreset(
            id = "fake_ya_ordered_2026",
            title = "Fake Белый SNI (Чистый)",
            desc = "Фейк в начале пакета (ya.ru TTL4 / vk.com TTL5 / max.ru TTL6) + Disorder + срез SNI",
            args = listOf("-r1+s", "-f1", "-t4", "-n", "ya.ru", "-d2", "-s1+s", "-a1", "-At,r,s", "-r1+s", "-f1", "-t5", "-n", "vk.com", "-d2", "-s2+s", "-a1", "-At,r,s", "-r1+s", "-f1", "-t6", "-n", "max.ru", "-o2", "-s1+s", "-a1"),
            mobilePriority = 1
        ),
        ByeDpiPreset(
            id = "whitelist_sni_cascade_2026",
            title = "Белый SNI Каскад (РФ)",
            desc = "Фейки с белыми SNI (ya.ru / vk.com / gosuslugi.ru / ozon.ru) + лесенка TTL 4/5/7/3 + Disorder",
            args = listOf("-f-1", "-t4", "-n", "ya.ru", "-r1+s", "-s1+s", "-d1", "-a1", "-At,r,s", "-f-1", "-t5", "-n", "vk.com", "-r1+s", "-s2+s", "-d1", "-a1", "-At,r,s", "-f-1", "-t7", "-n", "gosuslugi.ru", "-r1+s", "-s1+s", "-d1", "-a1", "-At,r,s", "-f-1", "-t3", "-n", "ozon.ru", "-r1+s", "-s1+s", "-a1"),
            mobilePriority = 1
        ),
        ByeDpiPreset(
            id = "whitelist_sni_sber_wb_2026",
            title = "Белый SNI Каскад #2 (Сбер/WB)",
            desc = "Фейки sberbank.ru TTL4 -> wildberries.ru TTL6 -> mail.ru TTL8 -> avito.ru TTL2 + Disorder",
            args = listOf("-f-1", "-t4", "-n", "sberbank.ru", "-r1+s", "-s1+s", "-d1", "-a1", "-At,r,s", "-f-1", "-t6", "-n", "wildberries.ru", "-r1+s", "-s2+s", "-d1", "-a1", "-At,r,s", "-f-1", "-t8", "-n", "mail.ru", "-r1+s", "-s1+s", "-d1", "-a1", "-At,r,s", "-f-1", "-t2", "-n", "avito.ru", "-r1+s", "-s1+s", "-a1"),
            mobilePriority = 1
        ),
        ByeDpiPreset(
            id = "whitelist_sni_max_2026",
            title = "Белый SNI Max/Rutube + OOB",
            desc = "Фейк max.ru TTL5 -> rutube.ru TTL9 -> Fake MD5 + OOB конец SNI (против жёсткого ТСПУ)",
            args = listOf("-f-1", "-t5", "-n", "max.ru", "-o1", "-r1+s", "-s1+s", "-a1", "-At,r,s", "-f-1", "-t9", "-n", "rutube.ru", "-d1", "-r1+s", "-s2+s", "-a1", "-At,r,s", "-f-1", "-t4", "-n", "ya.ru", "-d1", "-r1+s", "-s2+s", "-a1"),
            mobilePriority = 1
        ),
        ByeDpiPreset(
            id = "whitelist_sni_dzen_kp_2026",
            title = "Белый SNI Мобильный (Дзен/КП)",
            desc = "Фейки dzen.ru TTL5 -> kinopoisk.ru TTL3 -> ok.ru TTL6 -> rbc.ru TTL4 + DisOOB",
            args = listOf("-f-1", "-t5", "-n", "dzen.ru", "-q1+s", "-r1+s", "-s1+s", "-a1", "-At,r,s", "-f-1", "-t3", "-n", "kinopoisk.ru", "-d1", "-r1+s", "-s1+s", "-a1", "-At,r,s", "-f-1", "-t6", "-n", "ok.ru", "-r1+s", "-s2+s", "-a1", "-At,r,s", "-f-1", "-t4", "-n", "rbc.ru", "-r-5+se", "-s-1+se", "-a1"),
            mobilePriority = 1
        ),
        ByeDpiPreset(
            id = "weak_signal_4g_ultra",
            title = "Слабая связь / 3G-4G (Бережный)",
            desc = "Без OOB/TTL: чистый TLSRec + микро-срез для плохого сигнала, потерь пакетов и CGNAT",
            args = listOf("-r1+s", "-s1+s", "-s2+s", "-a1", "-At,r,s", "-r2+s", "-s1+s", "-s5+s", "-a1", "-At,r,s", "-d1", "-r-3+se", "-s-1+se", "-a1"),
            mobilePriority = 1
        ),
        ByeDpiPreset(
            id = "mobile_megafon_mts_2026",
            title = "Мобильный 4G/5G (МТС/МегаФон/Т2)",
            desc = "DisOOB конец SNI -> OOB+TLSRec -> Fake ya.ru TTL5 -> чистый сплит (универсал LTE)",
            args = listOf("-q1+s", "-r-5+se", "-s-1+se", "-a1", "-At,r,s", "-o1", "-r1+s", "-s1+s", "-a1", "-At,r,s", "-f-1", "-t5", "-n", "ya.ru", "-d1", "-r1+s", "-a1", "-At,r,s", "-r1+s", "-r3+s", "-s1+s", "-s4+s", "-a1"),
            mobilePriority = 1
        ),
        ByeDpiPreset(
            id = "wifi_rostelecom_domru_2026",
            title = "Wi-Fi Домашний (РТК/Дом.ру/МТС)",
            desc = "Fake vk.com TTL4 + Fake-Offset -> Disorder + глубокий TLSRec -> OOB -> DisOOB",
            args = listOf("-f-1", "-O1", "-t4", "-n", "vk.com", "-d1", "-r1+s", "-s1+s", "-a1", "-At,r,s", "-d1", "-r1+s", "-r3+s", "-s1+s", "-s5+s", "-a1", "-At,r,s", "-o1+s", "-r1+s", "-s2+s", "-a1", "-At,r,s", "-q1+s", "-r-5+se", "-s-1+se", "-a1"),
            mobilePriority = 2
        ),
        ByeDpiPreset(
            id = "tspu_anti_16kb_heavy_2026",
            title = "ТСПУ Анти-16КБ (Усиленный)",
            desc = "Двойной TLSRec + Disorder -> Fake gosuslugi.ru TTL6 -> Fake MD5 -> OOB SNI-End",
            args = listOf("-d1", "-r1+s", "-r3+s", "-s1+s", "-s3+s", "-a1", "-At,r,s", "-f-1", "-t6", "-n", "gosuslugi.ru", "-d1", "-r1+s", "-s1+s", "-a1", "-At,r,s", "-f-1", "-t4", "-n", "ya.ru", "-d1", "-r1+s", "-a1", "-At,r,s", "-o1", "-r1+s", "-s2+s", "-a1"),
            mobilePriority = 1
        ),
        ByeDpiPreset(
            id = "atomic_split_tls_deep",
            title = "Чистый TLSRec + Split",
            desc = "Без OOB/TTL: многослойная нарезка SNI для любых операторов, слабого 4G и CGNAT",
            args = listOf("-r1+s", "-r3+s", "-s1+s", "-s2+s", "-s6+s", "-s12+s", "-a1"),
            mobilePriority = 1
        ),
        ByeDpiPreset(
            id = "pq_tls13_universal_2026",
            title = "TLS 1.3 PQ + SNI-End",
            desc = "Нарезка начала и конца SNI под постквантовый TLS 1.3 (Android 14–17 и 4G/Wi-Fi)",
            args = listOf("-r1+s", "-r3+s", "-s1+s", "-s3+s", "-a1", "-At,r,s", "-d1", "-r1+s", "-s2+s", "-a1"),
            mobilePriority = 1
        ),
        ByeDpiPreset(
            id = "atomic_disorder_tls",
            title = "Disorder + TLSRec",
            desc = "Перестановка пакетов + TLSRec + двойной срез SNI (Wi-Fi и 4G)",
            args = listOf("-d1", "-r1+s", "-s1+s", "-s4+s", "-a1"),
            mobilePriority = 1
        ),
        ByeDpiPreset(
            id = "ru_fake_ya_2026",
            title = "Fake ya.ru + TLSRec",
            desc = "Фейк TTL 4 с белым SNI ya.ru + Disorder + срез SNI (против блока 16КБ)",
            args = listOf("-f-1", "-t4", "-n", "ya.ru", "-r1+s", "-s1+s", "-d1", "-a1", "-At,r,s", "-f-1", "-t5", "-n", "vk.com", "-r1+s", "-s2+s", "-a1"),
            mobilePriority = 1
        ),
        ByeDpiPreset(
            id = "atomic_disoob_sni",
            title = "4G DisOOB + SNI",
            desc = "DisOOB + TLSRec + срез внутри SNI",
            args = listOf("-q1+s", "-r1+s", "-s1+s", "-a1"),
            mobilePriority = 2
        ),
        ByeDpiPreset(
            id = "atomic_disoob_end",
            title = "4G DisOOB Конец SNI",
            desc = "DisOOB + срез конца SNI (устойчив к TLS 1.3 PQ)",
            args = listOf("-q1+s", "-r-5+se", "-s-1+se", "-a1"),
            mobilePriority = 2
        ),
        ByeDpiPreset(
            id = "atomic_oob_end",
            title = "OOB Конец SNI",
            desc = "TCP OOB + срез конца SNI",
            args = listOf("-o1", "-r-5+se", "-s-1+se", "-a1"),
            mobilePriority = 2
        ),
        ByeDpiPreset(
            id = "atomic_fake_ttl4",
            title = "Fake TTL4 + Disorder",
            desc = "Фейк TTL 4 + подмена SNI + Disorder + TLSRec",
            args = listOf("-f-1", "-t4", "-n", "www.google.com", "-d1", "-r1+s", "-a1"),
            mobilePriority = 2
        ),
        ByeDpiPreset(
            id = "atomic_fake_md5",
            title = "Fake Offset + Disorder",
            desc = "Фейк TTL 5 + смещение + Disorder + TLSRec (совместимо с Android)",
            args = listOf("-f-1", "-O1", "-t5", "-n", "ya.ru", "-d1", "-r1+s", "-s1+s", "-a1"),
            mobilePriority = 2
        ),
        ByeDpiPreset(
            id = "ru_mobile_4g_2026",
            title = "4G/LTE Анти-16КБ 2026",
            desc = "Каскад: OOB + TLSRec -> Disorder + Split SNI -> DisOOB -> чистый срез",
            args = listOf("-o1", "-r1+s", "-a1", "-At,r,s", "-d1", "-r1+s", "-s2+s", "-a1", "-At,r,s", "-q1+s", "-r1+s", "-a1", "-At,r,s", "-r1+s", "-s1+s", "-s5+s", "-s11+s", "-a1"),
            mobilePriority = 2
        ),
        ByeDpiPreset(
            id = "ru_fake_sni_2026",
            title = "Fake SNI + OOB (Универсал)",
            desc = "Каскад: Fake TTL4 + Disorder -> OOB конец SNI -> Fake MD5",
            args = listOf("-f-1", "-t4", "-n", "www.google.com", "-r1+s", "-d1", "-a1", "-At,r,s", "-o1", "-r1+s", "-s2+s", "-a1", "-At,r,s", "-f-1", "-t6", "-n", "vk.com", "-d1", "-r1+s", "-a1"),
            mobilePriority = 3
        ),
        ByeDpiPreset(
            id = "ru_cascade_2026",
            title = "РФ Универсал 2026",
            desc = "Каскад: TLSRec + Split внутри SNI + Disorder -> OOB -> DisOOB -> Fake TTL3",
            args = listOf("-r1+s", "-s1+s", "-d1", "-a1", "-At,r,s", "-o1", "-r1+s", "-s2+s", "-a1", "-At,r,s", "-q1+s", "-r-3+se", "-s1+s", "-a1", "-At,r,s", "-f-1", "-t3", "-n", "www.google.com", "-d1", "-r1+s", "-a1"),
            mobilePriority = 3
        ),
        ByeDpiPreset(
            id = "turbo_sni_2026",
            title = "Турбо SNI 2026",
            desc = "Срез внутри SNI (+1/+2) + Disorder + TLSRec + авто-откат на OOB и Fake TTL4",
            args = listOf("-r1+s", "-s1+s", "-d1", "-a1", "-At,r,s", "-o1", "-r1+s", "-s2+s", "-a1", "-At,r,s", "-f-1", "-t4", "-n", "www.google.com", "-d1", "-r1+s", "-a1"),
            mobilePriority = 3
        ),
        ByeDpiPreset(
            id = "oob_tlsrec_2026",
            title = "OOB + TLSRec Универсал",
            desc = "TCP OOB + двойной срез TLSRec внутри SNI + откат на DisOOB",
            args = listOf("-o1", "-r1+s", "-r3+s", "-s1+s", "-a1", "-At,r,s", "-q1+s", "-r-5+se", "-s-1+se", "-a1"),
            mobilePriority = 3
        ),
        ByeDpiPreset(
            id = "best_13_13",
            title = "Турбо 13/13 (SNI Fix)",
            desc = "TLSRec + Split внутри SNI + авто-откат на Disorder и широкий срез",
            args = listOf("-r1+s", "-s2+s", "-s6+s", "-a1", "-At,r,s", "-d1", "-r1+s", "-s3+s", "-s12+s", "-a1"),
            mobilePriority = 3
        ),
        ByeDpiPreset(
            id = "tspu_16kb_breaker",
            title = "Анти-16КБ Каскад",
            desc = "Дробный TLSRec + Disorder + OOB-откат против зависания ТСПУ после 16 КБ",
            args = listOf("-d1", "-r1+s", "-r2+s", "-s1+s", "-s4+s", "-a1", "-At,r,s", "-o1+s", "-r1+s", "-d2+s", "-a1", "-At,r,s", "-f-1", "-t5", "-n", "www.google.com", "-o1", "-r1+s", "-a1"),
            mobilePriority = 2
        ),
        ByeDpiPreset(
            id = "split_ladder_13",
            title = "Лесенка 4G/LTE",
            desc = "Disorder + нарезка SNI от +1 до +30 (для 4G/LTE/5G)",
            args = listOf("-d1", "-s1+s", "-s3+s", "-s6+s", "-s9+s", "-s12+s", "-s15+s", "-s20+s", "-s30+s", "-a1"),
            mobilePriority = 2
        ),
        ByeDpiPreset(
            id = "disorder_ladder_13",
            title = "Disorder-микс",
            desc = "Перестановка + нарезка SNI до +30 (Wi-Fi и 4G/5G)",
            args = listOf("-d1", "-s1+s", "-s2+s", "-s3+s", "-d6+s", "-s12+s", "-d14+s", "-s20+s", "-d24+s", "-s30+s", "-a1"),
            mobilePriority = 4
        ),
        ByeDpiPreset(
            id = "mobile_pq_sni_end",
            title = "4G PQ SNI-End",
            desc = "OOB + TLSRec от конца SNI (для большого TLS 1.3)",
            args = listOf("-o1", "-r-5+se", "-s-1+se", "-a1", "-At,r,s", "-d1", "-r1+s", "-a1"),
            mobilePriority = 4
        ),
        ByeDpiPreset(
            id = "ggc_fake_sni_oob",
            title = "GGC Fake TTL4",
            desc = "Фейк TTL 4 + SNI + OOB + Split (для видеоузлов googlevideo)",
            args = listOf("-f-1", "-t4", "-n", "www.google.com", "-o1", "-r1+s", "-s1+s", "-a1"),
            mobilePriority = 4
        ),
        ByeDpiPreset(
            id = "mobile_ttl3_sni",
            title = "4G/5G TTL3 SNI",
            desc = "Короткий фейк TTL 3 + подмена SNI + Split + TLSRec",
            args = listOf("-f-1", "-t3", "-n", "www.google.com", "-s1+s", "-r1+s", "-a1"),
            mobilePriority = 5
        ),
        ByeDpiPreset(
            id = "mobile_ttl8_dis",
            title = "Fake TTL8 + Dis",
            desc = "Фейк TTL 8 + подмена SNI + Disorder + TLSRec",
            args = listOf("-f-1", "-t8", "-n", "www.google.com", "-d1", "-r1+s", "-a1"),
            mobilePriority = 6
        ),
        ByeDpiPreset(
            id = "oob_sni_split",
            title = "OOB SNI + Split",
            desc = "Срочный байт TCP OOB внутри SNI + двойной TLSRec",
            args = listOf("-o1+s", "-s1", "-r1+s", "-r3+s", "-a1"),
            mobilePriority = 6
        ),
        ByeDpiPreset(
            id = "deep_tlsrec_universal",
            title = "Глубокий TLSRec",
            desc = "Многослойная фрагментация TLS-записей (для любых ядер Android)",
            args = listOf("-r1+s", "-r2+s", "-r4+s", "-r8+s", "-s1+s", "-s3+s", "-a1", "-At,r,s", "-d1", "-r1+s", "-r5+s", "-s2+s", "-a1"),
            mobilePriority = 3
        ),
        ByeDpiPreset(
            id = "pure_userspace_sni",
            title = "Чистый SNI-Срез",
            desc = "Без OOB/TTL/MD5 — максимальная совместимость со всеми провайдерами",
            args = listOf("-r1+s", "-s1+s", "-s3+s", "-s7+s", "-s14+s", "-s24+s", "-a1", "-At,r,s", "-r3+s", "-s2+s", "-s10+s", "-s20+s", "-a1"),
            mobilePriority = 3
        ),
        ByeDpiPreset(
            id = "ttl_ladder_auto",
            title = "Авто-TTL 3/5/7",
            desc = "Автоматический перебор TTL 3 -> 5 -> 7 с подменой SNI и Disorder",
            args = listOf("-f-1", "-t3", "-n", "www.google.com", "-d1", "-r1+s", "-a1", "-At,r,s", "-f-1", "-t5", "-n", "www.google.com", "-d1", "-r1+s", "-a1", "-At,r,s", "-f-1", "-t7", "-n", "www.google.com", "-s1+s", "-r1+s", "-a1"),
            mobilePriority = 4
        )
    )

    val presets: List<ByeDpiPreset>
        get() {
            val cloud = cloudPresetsList
            if (cloud.isEmpty()) return builtInPresets
            val merged = ArrayList<ByeDpiPreset>(cloud.size + builtInPresets.size)
            val seen = HashSet<String>(cloud.size + builtInPresets.size)
            for (p in cloud) if (seen.add(p.id)) merged.add(p)
            for (p in builtInPresets) if (seen.add(p.id)) merged.add(p)
            return merged
        }

    @Volatile
    var activePort: Int = 0
        private set

    @Volatile
    var activePresetId: String? = null
        private set

    @Volatile
    var activeCustomArgsSnapshot: String = ""
        private set

    @Volatile
    var lastLaunchError: String? = null
        private set

    @Volatile
    private var process: Process? = null

    private val spawnedProcesses = ConcurrentHashMap.newKeySet<Process>()
    private val portCursor = AtomicInteger(23_100 + (System.currentTimeMillis() % 4_000L).toInt())
    private val recentlyUsedPorts = ConcurrentHashMap<Int, Long>()
    private val healingInFlight = AtomicBoolean(false)
    @Volatile private var lastVerifiedOkAtMs: Long = 0L

    fun isStrategyLockedFresh(): Boolean {
        val ts = lastVerifiedOkAtMs
        return ts > 0L && getRunningPort() > 0 && (System.currentTimeMillis() - ts) < 45_000L
    }

    fun invalidateVerificationLock() {
        lastVerifiedOkAtMs = 0L
    }

    private val _isHealing = MutableStateFlow(false)
    val isHealing: StateFlow<Boolean> = _isHealing.asStateFlow()

    private val _healStatusText = MutableStateFlow<String?>(null)
    val healStatusText: StateFlow<String?> = _healStatusText.asStateFlow()

    private val _activePresetTitle = MutableStateFlow(builtInPresets.first().title)
    val activePresetTitle: StateFlow<String> = _activePresetTitle.asStateFlow()

    fun parseCustomArgs(raw: String): List<String> {
        val out = ArrayList<String>()
        val cur = StringBuilder()
        var quote: Char? = null
        for (ch in raw.trim()) {
            when {
                quote != null -> {
                    if (ch == quote) quote = null else cur.append(ch)
                }
                ch == '"' || ch == '\'' -> quote = ch
                ch.isWhitespace() -> {
                    if (cur.isNotEmpty()) {
                        out.add(cur.toString())
                        cur.setLength(0)
                    }
                }
                else -> cur.append(ch)
            }
        }
        if (cur.isNotEmpty()) out.add(cur.toString())
        return sanitizeArgs(out)
    }

    private val safeBareFlagRegex = Regex("^(?:-a[0-9]{1,2}|-A[a-z,]{1,16}|-t[0-9]{1,3}|-g[0-9]{1,3}|-T[0-9]{1,3}|-b[0-9]{3,6}|-M[a-z,]{1,8}|-K[a-z,]{1,8}|-e[a-zA-Z0-9]|-O-?[0-9]{1,4}(?:\\+[a-z]{1,4})?|-(?:s|d|o|q|f|r)-?[0-9]{1,4}(?::[0-9]{1,3}:[0-9]{1,3})?(?:\\+[a-z]{1,4})?)$")
    private val safeSniHostRegex = Regex("^[a-zA-Z0-9][a-zA-Z0-9.-]{1,100}[a-zA-Z0-9]$")

    fun sanitizeArgs(rawArgs: List<String>): List<String> {
        val safe = ArrayList<String>(rawArgs.size)
        var idx = 0
        while (idx < rawArgs.size && safe.size < 80) {
            val tok = rawArgs[idx].trim()
            if (tok == "-n") {
                val next = rawArgs.getOrNull(idx + 1)?.trim().orEmpty()
                if (safeSniHostRegex.matches(next) && !next.contains("..")) {
                    safe.add("-n")
                    safe.add(next)
                }
                idx += 2
            } else if (safeBareFlagRegex.matches(tok)) {
                safe.add(if (tok == "-s-1+se") "-s-3+se" else tok)
                idx++
            } else {
                idx++
            }
        }
        return normalizeDesyncOrder(safe)
    }

    private data class TcpDesyncOp(
        val flag: String,
        val offset: Int,
        val step: String,
        val anchor: String,
        val bucket: Int
    )

    private val tcpDesyncRegex = Regex("^-(s|d|o|q|f)(-?[0-9]{1,4})((?::[0-9]{1,3}:[0-9]{1,3})?)((?:\\+[a-z]{1,4})?)$")

    private fun normalizeDesyncOrder(tokens: List<String>): List<String> {
        if (tokens.isEmpty()) return tokens
        val result = ArrayList<String>(tokens.size)
        val group = ArrayList<String>()
        fun flushGroup() {
            if (group.isEmpty()) return
            val meta = ArrayList<String>()
            val tlsRecs = ArrayList<String>()
            val rawTcp = ArrayList<TcpDesyncOp>()
            var i = 0
            while (i < group.size) {
                val tok = group[i]
                if (tok == "-n" && i + 1 < group.size) {
                    meta.add(tok)
                    meta.add(group[i + 1])
                    i += 2
                    continue
                }
                if (tok.startsWith("-r")) {
                    val safeR = if (tok.contains("+se") || tok.startsWith("-r-")) "-r1+s" else tok
                    if (!tlsRecs.contains(safeR)) tlsRecs.add(safeR)
                    i++
                    continue
                }
                val m = tcpDesyncRegex.matchEntire(tok)
                if (m != null) {
                    val flag = m.groupValues[1]
                    val off = m.groupValues[2].toIntOrNull() ?: 1
                    val step = m.groupValues[3]
                    val anchor = m.groupValues[4]
                    val bucket = when {
                        anchor == "+s" -> 1
                        anchor == "+se" -> 2
                        anchor.isEmpty() && off >= 0 -> 0
                        anchor.isEmpty() && off < 0 -> 3
                        else -> 1
                    }
                    rawTcp.add(TcpDesyncOp(flag, off, step, anchor, bucket))
                } else {
                    meta.add(tok)
                }
                i++
            }
            val adjustedTcp = rawTcp.map { op ->
                when {
                    op.flag == "f" && op.anchor.isEmpty() && op.offset < 0 -> TcpDesyncOp("f", 1, "", "", 0)
                    op.anchor == "+se" -> TcpDesyncOp(op.flag, 2, "", "+s", 1)
                    else -> op
                }
            }
            val sortedTcp = adjustedTcp.sortedWith(
                compareBy<TcpDesyncOp> { it.bucket }
                    .thenBy { it.offset }
                    .thenBy { if (it.flag == "f") 0 else 1 }
            )
            val hasTlsOps = tlsRecs.isNotEmpty() ||
                sortedTcp.any { it.anchor == "+s" || it.anchor == "+se" } ||
                meta.contains("-n")
            val cleanMeta = if (hasTlsOps) {
                meta.filterNot { it.startsWith("-K") }
            } else {
                meta
            }
            if (hasTlsOps) {
                result.add("-Kt")
            } else if (cleanMeta.none { it.startsWith("-K") }) {
                result.add("-Kt,h")
            }
            result.addAll(cleanMeta)
            result.addAll(tlsRecs)
            var lastBucket = -1
            var lastOffset = Int.MIN_VALUE
            var hadTailOp = false
            for (op in sortedTcp) {
                if (op.bucket >= 2) {
                    if (hadTailOp) continue
                    hadTailOp = true
                    result.add("-${op.flag}${op.offset}${op.step}${op.anchor}")
                    lastBucket = op.bucket
                    lastOffset = op.offset
                    continue
                }
                var useOffset = op.offset
                if (op.bucket == lastBucket && useOffset <= lastOffset) {
                    val maxBump = if (op.bucket == 0) 12 else 30
                    if (lastOffset + 1 <= maxBump) {
                        useOffset = lastOffset + 1
                    } else {
                        continue
                    }
                }
                result.add("-${op.flag}${useOffset}${op.step}${op.anchor}")
                lastBucket = op.bucket
                lastOffset = useOffset
            }
            group.clear()
        }
        for (tok in tokens) {
            if (tok.startsWith("-A")) {
                flushGroup()
                result.add(tok)
            } else {
                group.add(tok)
            }
        }
        flushGroup()
        return result
    }

    fun findPreset(id: String): ByeDpiPreset {
        if (id == "custom") {
            val raw = AppSettings.nativeDpiCustomArgs.value.trim()
            val parsed = parseCustomArgs(raw)
            if (parsed.isNotEmpty()) {
                return ByeDpiPreset(
                    id = "custom",
                    title = "Своя",
                    desc = raw.take(72),
                    args = parsed
                )
            }
        }
        return presets.firstOrNull { it.id == id } ?: presets.first()
    }

    fun orderedPresetsForNetwork(netType: String, preferredId: String? = null): List<ByeDpiPreset> {
        val curList = presets
        val allNegative = curList.isNotEmpty() && curList.all { getPresetScore(netType, it.id) < 0 }
        if (allNegative) {
            for (p in curList) scoreCache.remove("${netType}_${p.id}")
        }
        val fastFirstIds = listOf("dis_split_ladder_2026", "ru_sni_disorder_clean_2026", "universal_2026_cascade", "tcp_buf_sni_2026", "fake_ya_ordered_2026", "atomic_split_tls_deep", "weak_signal_4g_ultra")
        val base = curList.sortedWith(
            compareByDescending<ByeDpiPreset> { getPresetScore(netType, it.id) }
                .thenBy { val idx = fastFirstIds.indexOf(it.id); if (idx >= 0) idx else 100 }
                .thenBy { if (netType == "mobile") it.mobilePriority else 5 }
                .thenByDescending { it.id in cloudPresetIds }
                .thenBy { it.args.count { a -> a.startsWith("-A") || a.startsWith("--auto") } }
        )
        val list = ArrayList<ByeDpiPreset>()
        val customRaw = AppSettings.nativeDpiCustomArgs.value.trim()
        if (preferredId == "custom" && customRaw.isNotBlank() && parseCustomArgs(customRaw).isNotEmpty()) {
            list.add(findPreset("custom"))
        } else if (!preferredId.isNullOrBlank()) {
            base.firstOrNull { it.id == preferredId }?.let {
                if (getPresetScore(netType, it.id) >= 0) list.add(it)
            }
        }
        for (p in base) {
            if (list.none { it.id == p.id }) list.add(p)
        }
        return list
    }

    fun resolveBinary(context: Context): File? {
        return try {
            val dir = context.applicationContext.applicationInfo.nativeLibraryDir ?: return null
            val f = File(dir, "libbyedpi.so")
            if (f.exists() && f.isFile && f.length() > 8_192L && f.canExecute()) f else null
        } catch (_: Throwable) {
            null
        }
    }

    fun isBinaryAvailable(context: Context): Boolean = resolveBinary(context) != null

    @Synchronized
    fun hotSwap(context: Context, presetId: String): Int {
        init(context)
        val preset = findPreset(presetId)
        val customNow = if (preset.id == "custom") AppSettings.nativeDpiCustomArgs.value.trim() else ""
        val cur = process
        if (cur != null && cur.isAlive && activePort > 0 && activePresetId == preset.id && activeCustomArgsSnapshot == customNow) {
            _activePresetTitle.value = preset.title
            return activePort
        }
        lastLaunchError = null
        val bin = resolveBinary(context) ?: run {
            lastLaunchError = "libbyedpi.so не найден в APK"
            return activePort
        }
        var newPort = 0
        var newProc: Process? = null
        var lastErrDetail = "сбой старта"
        for (attempt in 1..3) {
            val candPort = allocateFreePort()
            if (candPort <= 0) {
                lastErrDetail = "Не удалось выделить локальный порт"
                break
            }
            val outLog = StringBuilder()
            val candProc = launchProcess(bin, candPort, preset.args, outLog)
            if (candProc == null) {
                lastErrDetail = lastLaunchError ?: "exec failed"
                break
            }
            if (waitForPortReady(candProc, candPort, 1_800L)) {
                newPort = candPort
                newProc = candProc
                break
            }
            val codeStr = try {
                if (!candProc.isAlive) "exit=${candProc.exitValue()}" else "порт не открылся"
            } catch (_: Throwable) {
                "сбой старта"
            }
            val detail = outLog.toString().trim().take(120)
            killProcess(candProc)
            lastErrDetail = if (detail.isNotBlank()) "$codeStr: $detail" else codeStr
            if (attempt < 3) {
                try { Thread.sleep(100L * attempt) } catch (_: InterruptedException) { break }
            }
        }
        if (newProc == null || newPort <= 0) {
            lastLaunchError = lastErrDetail
            NetworkClient.log("ByeDPI ядро ошибка: $lastErrDetail")
            return activePort
        }

        val oldProc = process
        process = newProc
        activePort = newPort
        activePresetId = preset.id
        activeCustomArgsSnapshot = customNow
        _activePresetTitle.value = preset.title
        NetworkClient.log("Автопилот ByeDPI -> ${preset.title} (:$newPort)")

        if (oldProc != null && oldProc != newProc) {
            Thread({
                try {
                    Thread.sleep(4_000L)
                } catch (_: InterruptedException) {
                }
                killProcess(oldProc)
            }, "ByeDpi-GraceStop").apply {
                isDaemon = true
                start()
            }
        }
        return newPort
    }

    fun start(context: Context, presetId: String): Int = hotSwap(context, presetId)

    fun getRunningPort(): Int {
        val cur = process
        return if (cur != null && cur.isAlive) activePort else 0
    }

    fun warmUpLivePort() {
        val port = getRunningPort()
        if (port <= 0) return
        val preset = activePresetId?.let { findPreset(it) }
        val autoCount = preset?.args?.count { it.startsWith("-A") || it.startsWith("--auto") } ?: 0
        val tries = if (autoCount > 0) 2 else 1
        val hosts = listOf("www.youtube.com", "youtubei.googleapis.com", "manifest.googlevideo.com")
        val latch = java.util.concurrent.CountDownLatch(hosts.size)
        val ytOk = AtomicBoolean(false)
        val gvOk = AtomicBoolean(false)
        for (h in hosts) {
            Thread({
                try {
                    val ip = NothingDpiProxy.resolveHostForProbe(h)
                    val res = probeHttpsThroughSocks5(port, h, ip, 2_400, tries)
                    if (res.ok) {
                        if (h == "www.youtube.com") ytOk.set(true)
                        if (h == "manifest.googlevideo.com") gvOk.set(true)
                    }
                } catch (_: Throwable) {
                } finally {
                    latch.countDown()
                }
            }, "ByeDpi-Warm-$h").apply {
                isDaemon = true
                start()
            }
        }
        try {
            latch.await(2_800L, TimeUnit.MILLISECONDS)
        } catch (_: InterruptedException) {
        }
        if (ytOk.get() && gvOk.get()) {
            lastVerifiedOkAtMs = System.currentTimeMillis()
            InnerTubeFallback.markPresetVerified(activePresetId)
        }
    }

    @Synchronized
    fun stop() {
        val cur = process
        process = null
        activePort = 0
        activePresetId = null
        activeCustomArgsSnapshot = ""
        if (cur != null) {
            killProcess(cur)
        }
        val stragglers = spawnedProcesses.toList()
        for (p in stragglers) {
            killProcess(p)
        }
    }

    fun openSocks5Tunnel(
        proxyPort: Int,
        targetHost: String,
        targetPort: Int,
        resolvedIpv4: InetAddress? = null,
        connectTimeoutMs: Int = 5_500
    ): Socket {
        val sock = Socket()
        try {
            sock.tcpNoDelay = true
            sock.keepAlive = true
            try {
                sock.receiveBufferSize = 65_536
                sock.sendBufferSize = 65_536
            } catch (_: Throwable) {
            }
            sock.connect(InetSocketAddress("127.0.0.1", proxyPort), minOf(connectTimeoutMs, 2_500))
            sock.soTimeout = connectTimeoutMs
            val ins = sock.getInputStream()
            val outs = sock.getOutputStream()

            outs.write(byteArrayOf(0x05, 0x01, 0x00))
            outs.flush()
            val greet = readExact(ins, 2)
            if (greet[0].toInt() != 0x05 || greet[1].toInt() != 0x00) {
                throw IOException("SOCKS5 auth err: ${greet[0]}/${greet[1]}")
            }

            val req: ByteArray = if (resolvedIpv4 is Inet4Address) {
                val ip = resolvedIpv4.address
                byteArrayOf(
                    0x05, 0x01, 0x00, 0x01,
                    ip[0], ip[1], ip[2], ip[3],
                    ((targetPort ushr 8) and 0xFF).toByte(),
                    (targetPort and 0xFF).toByte()
                )
            } else {
                val hostBytes = targetHost.toByteArray(Charsets.UTF_8)
                if (hostBytes.size > 255) throw IOException("Host too long")
                ByteArray(7 + hostBytes.size).apply {
                    this[0] = 0x05
                    this[1] = 0x01
                    this[2] = 0x00
                    this[3] = 0x03
                    this[4] = hostBytes.size.toByte()
                    System.arraycopy(hostBytes, 0, this, 5, hostBytes.size)
                    this[5 + hostBytes.size] = ((targetPort ushr 8) and 0xFF).toByte()
                    this[6 + hostBytes.size] = (targetPort and 0xFF).toByte()
                }
            }
            outs.write(req)
            outs.flush()

            val hdr = readExact(ins, 4)
            if (hdr[0].toInt() != 0x05) throw IOException("SOCKS5 bad ver ${hdr[0]}")
            val rep = hdr[1].toInt() and 0xFF
            if (rep != 0) throw IOException("SOCKS5 REP=$rep")
            when (hdr[3].toInt() and 0xFF) {
                0x01 -> readExact(ins, 6)
                0x03 -> {
                    val len = readExact(ins, 1)[0].toInt() and 0xFF
                    readExact(ins, len + 2)
                }
                0x04 -> readExact(ins, 18)
            }
            return sock
        } catch (t: Throwable) {
            try {
                sock.close()
            } catch (_: Throwable) {
            }
            throw t
        }
    }

    private fun readExact(ins: InputStream, count: Int): ByteArray {
        val buf = ByteArray(count)
        var read = 0
        while (read < count) {
            val n = ins.read(buf, read, count - read)
            if (n < 0) throw EOFException("SOCKS5 EOF")
            read += n
        }
        return buf
    }

    private data class ProbeOutcome(
        val ok: Boolean,
        val ms: Long,
        val code: Int,
        val error: String?,
        val attemptsUsed: Int = 1
    )

    private fun probeHttpsThroughSocks5(
        proxyPort: Int,
        host: String,
        resolvedIpv4: InetAddress?,
        timeoutMs: Int = 3_400,
        attempts: Int = 1,
        path: String = "/generate_204",
        minPayloadBytes: Int = 0
    ): ProbeOutcome {
        var last = ProbeOutcome(false, 0L, 0, "No attempt", 1)
        for (attempt in 0 until attempts.coerceAtLeast(1)) {
            val started = System.currentTimeMillis()
            var rawSock: Socket? = null
            var sslSock: SSLSocket? = null
            last = try {
                rawSock = openSocks5Tunnel(proxyPort, host, 443, resolvedIpv4, timeoutMs)
                val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
                sslSock = factory.createSocket(rawSock, host, 443, true) as SSLSocket
                sslSock.soTimeout = timeoutMs
                val params = sslSock.sslParameters
                params.serverNames = listOf(SNIHostName(host))
                params.endpointIdentificationAlgorithm = "HTTPS"
                sslSock.sslParameters = params
                sslSock.startHandshake()

                val req = "GET $path HTTP/1.1\r\nHost: $host\r\nUser-Agent: ${NetworkClient.USER_AGENT}\r\nAccept-Encoding: identity\r\nConnection: close\r\n\r\n"
                val out = sslSock.outputStream
                out.write(req.toByteArray(Charsets.ISO_8859_1))
                out.flush()

                val bis = BufferedInputStream(sslSock.inputStream, 16_384)
                val lineBuf = StringBuilder(64)
                while (lineBuf.length < 256) {
                    val b = bis.read()
                    if (b == -1 || b == '\n'.code) break
                    if (b != '\r'.code) lineBuf.append(b.toChar())
                }
                val statusLine = lineBuf.toString().trim()
                if (statusLine.isEmpty()) throw EOFException("Empty HTTP")
                val parts = statusLine.split(" ")
                val code = parts.getOrNull(1)?.toIntOrNull() ?: 0
                var payloadOk = true
                if (code in 200..399 && minPayloadBytes > 0) {
                    var totalRead = 0
                    val tmp = ByteArray(8_192)
                    val deadline = System.currentTimeMillis() + timeoutMs.toLong()
                    while (totalRead < minPayloadBytes && System.currentTimeMillis() < deadline) {
                        val n = bis.read(tmp)
                        if (n <= 0) break
                        totalRead += n
                    }
                    payloadOk = totalRead >= minPayloadBytes
                }
                val ms = System.currentTimeMillis() - started
                when {
                    code !in 200..499 -> ProbeOutcome(false, ms, code, "HTTP $code", attempt + 1)
                    !payloadOk -> ProbeOutcome(false, ms, code, "16KB stall", attempt + 1)
                    else -> ProbeOutcome(true, ms, code, null, attempt + 1)
                }
            } catch (t: Throwable) {
                val ms = System.currentTimeMillis() - started
                ProbeOutcome(false, ms, 0, t.javaClass.simpleName + (t.message?.let { ": ${it.take(36)}" } ?: ""), attempt + 1)
            } finally {
                try { sslSock?.close() } catch (_: Throwable) {}
                try { rawSock?.close() } catch (_: Throwable) {}
            }
            if (last.ok) return last
        }
        return last
    }

    fun checkActiveHealth(mediaProbeHost: String? = null): Boolean {
        val port = activePort
        val proc = process
        if (port <= 0 || proc == null || !proc.isAlive) return false
        val curAuto = activePresetId?.let { findPreset(it).args.count { a -> a.startsWith("-A") || a.startsWith("--auto") } } ?: 0
        val tries = if (curAuto > 0) 2 else 1
        val ytIp = NothingDpiProxy.resolveHostForProbe("www.youtube.com")
        val imgIp = NothingDpiProxy.resolveHostForProbe("i.ytimg.com")
        val gvIp = NothingDpiProxy.resolveHostForProbe("manifest.googlevideo.com")
        val yt = probeHttpsThroughSocks5(port, "www.youtube.com", ytIp, 2_200, tries)
        if (!yt.ok) return false
        val img = probeHttpsThroughSocks5(
            proxyPort = port,
            host = "i.ytimg.com",
            resolvedIpv4 = imgIp,
            timeoutMs = 3_200,
            attempts = tries,
            path = "/vi/dQw4w9WgXcQ/sddefault.jpg",
            minPayloadBytes = 20_480
        )
        if (!img.ok) return false
        val gv = probeHttpsThroughSocks5(port, "manifest.googlevideo.com", gvIp, 2_400, tries)
        if (!gv.ok) return false
        val realNode = NothingDpiProxy.getSmartMediaProbeHost(mediaProbeHost).trim().lowercase(java.util.Locale.US).takeIf {
            it.endsWith(".googlevideo.com") && it.contains("---sn-")
        }
        if (realNode != null) {
            val nodeIp = NothingDpiProxy.resolveHostForProbe(realNode)
            val nodeProbe = probeHttpsThroughSocks5(port, realNode, nodeIp, 2_800, tries, path = "/generate_204")
            if (!nodeProbe.ok) return false
            val anti16k = probeHttpsThroughSocks5(
                proxyPort = port,
                host = "i.ytimg.com",
                resolvedIpv4 = imgIp,
                timeoutMs = 3_400,
                attempts = tries,
                path = "/vi/dQw4w9WgXcQ/maxresdefault.jpg",
                minPayloadBytes = 32_768
            )
            if (!anti16k.ok) return false
        }
        lastVerifiedOkAtMs = System.currentTimeMillis()
        InnerTubeFallback.markPresetVerified(activePresetId)
        return true
    }

    suspend fun autoPickBestPreset(
        context: Context,
        netType: String = NothingDpiProxy.currentNetType(),
        excludePresetId: String? = null,
        mediaProbeHost: String? = null,
        onProgress: ((String) -> Unit)? = null
    ): AutoPickResult = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        init(appCtx)
        val bin = resolveBinary(appCtx)
            ?: return@withContext AutoPickResult(
                preset = null,
                summary = "Ядро libbyedpi.so не найдено в APK",
                success = false
            )

        if (NothingDpiProxy.isVpnActive.value) {
            return@withContext AutoPickResult(
                preset = null,
                summary = "VPN активен — авто-обход на паузе",
                success = false
            )
        }

        if (!healingInFlight.compareAndSet(false, true)) {
            return@withContext AutoPickResult(
                preset = null,
                summary = _healStatusText.value ?: "Подбор стратегии уже выполняется...",
                success = false
            )
        }

        _isHealing.value = true
        val netLabel = if (netType == "mobile") "4G/5G" else "Wi-Fi"
        val emitStatus: (String) -> Unit = { txt ->
            _healStatusText.value = txt
            onProgress?.invoke(txt)
        }

        try {
            val realMediaNode = NothingDpiProxy.getSmartMediaProbeHost(mediaProbeHost).trim().lowercase(java.util.Locale.US).takeIf {
                it.endsWith(".googlevideo.com") && it.contains("---sn-")
            }
            val nodeShort = realMediaNode?.substringBefore('.')?.take(18) ?: "media"
            if (excludePresetId.isNullOrBlank() && checkActiveHealth(realMediaNode)) {
                val curPreset = activePresetId?.let { findPreset(it) } ?: presets.first()
                val msg = "Обход уже работает стабильно · ${curPreset.title}"
                NetworkClient.log("Автопилот ($netLabel): $msg")
                return@withContext AutoPickResult(curPreset, msg, true)
            }
            emitStatus("Автопилот ($netLabel): подбор обхода...")
            val ytIp = NothingDpiProxy.resolveHostForProbe("www.youtube.com")
            val imgIp = NothingDpiProxy.resolveHostForProbe("i.ytimg.com")
            val gvIp = NothingDpiProxy.resolveHostForProbe("manifest.googlevideo.com")
            val nodeIp = realMediaNode?.let { NothingDpiProxy.resolveHostForProbe(it) }

            val allOrdered = orderedPresetsForNetwork(netType, AppSettings.getPresetForNetwork(netType))
            val scanLimit = if (excludePresetId.isNullOrBlank()) 12 else 16
            val candidates = (if (!excludePresetId.isNullOrBlank()) {
                val others = allOrdered.filter { it.id != excludePresetId }
                val excluded = allOrdered.filter { it.id == excludePresetId }
                others + excluded
            } else {
                allOrdered
            }).take(scanLimit)

            data class CandidateEval(
                val preset: ByeDpiPreset,
                val launchErr: String?,
                val yt: ProbeOutcome?,
                val gv: ProbeOutcome?,
                val node: ProbeOutcome?,
                val firstShotClean: Boolean
            )

            var cascadeWinner: CandidateEval? = null
            var manifestWinner: CandidateEval? = null
            var partialWinner: CandidateEval? = null
            val doneCounter = AtomicInteger(0)

            for (batch in candidates.chunked(5)) {
                if (NothingDpiProxy.isVpnActive.value || AppSettings.dpiBypassMode.value == "off") {
                    return@withContext AutoPickResult(null, "Отменено (активен VPN или обход выключен)", false)
                }
                val evals = coroutineScope {
                    batch.map { preset ->
                        async(Dispatchers.IO) {
                            val testPort = allocateFreePort()
                            if (testPort <= 0) {
                                return@async CandidateEval(preset, "Нет порта", null, null, null, false)
                            }
                            val outBuf = StringBuilder()
                            val testProc = launchProcess(bin, testPort, preset.args, outBuf)
                            if (testProc == null) {
                                return@async CandidateEval(preset, lastLaunchError ?: "exec error", null, null, null, false)
                            }
                            try {
                                if (!waitForPortReady(testProc, testPort, 1_400L)) {
                                    val code = try {
                                        if (!testProc.isAlive) "exit=${testProc.exitValue()}" else "timeout port"
                                    } catch (_: Throwable) {
                                        "no port"
                                    }
                                    val msg = outBuf.toString().trim().take(80)
                                    return@async CandidateEval(preset, if (msg.isNotBlank()) "$code ($msg)" else code, null, null, null, false)
                                }
                                val autoCount = preset.args.count { it.startsWith("-A") || it.startsWith("--auto") }
                                val tries = (autoCount + 1).coerceIn(1, 2)
                                val ytRes = probeHttpsThroughSocks5(testPort, "www.youtube.com", ytIp, 2_000, tries)
                                val (imgRes, gvRes) = if (ytRes.ok) {
                                    coroutineScope {
                                        val imgDef = async(Dispatchers.IO) {
                                            probeHttpsThroughSocks5(
                                                proxyPort = testPort,
                                                host = "i.ytimg.com",
                                                resolvedIpv4 = imgIp,
                                                timeoutMs = 2_800,
                                                attempts = tries,
                                                path = "/vi/dQw4w9WgXcQ/maxresdefault.jpg",
                                                minPayloadBytes = 32_768
                                            )
                                        }
                                        val gvDef = async(Dispatchers.IO) {
                                            probeHttpsThroughSocks5(testPort, "manifest.googlevideo.com", gvIp, 2_400, tries)
                                        }
                                        imgDef.await() to gvDef.await()
                                    }
                                } else {
                                    null to null
                                }
                                val nodeRes = if (gvRes?.ok == true && realMediaNode != null) {
                                    probeHttpsThroughSocks5(testPort, realMediaNode, nodeIp, 2_800, tries)
                                } else {
                                    gvRes
                                }
                                val n = doneCounter.incrementAndGet()
                                emitStatus("Автопилот ($netLabel): $n/${candidates.size} (${preset.title})...")
                                val passedAll = ytRes.ok && imgRes?.ok == true && gvRes?.ok == true && nodeRes?.ok == true
                                val cleanFirstShot = passedAll && ytRes.attemptsUsed == 1 && (gvRes?.attemptsUsed ?: 1) == 1
                                CandidateEval(preset, null, ytRes, gvRes ?: imgRes, nodeRes, cleanFirstShot)
                            } finally {
                                killProcess(testProc)
                            }
                        }
                    }.awaitAll()
                }

                for (ev in evals) {
                    if (ev.launchErr != null) {
                        recordPresetOutcome(netType, ev.preset.id, ok = false)
                        continue
                    }
                    val yt = ev.yt ?: continue
                    val gv = ev.gv
                    val nd = ev.node
                    if (yt.ok && gv?.ok == true && nd?.ok == true) {
                        if (ev.firstShotClean) {
                            if (NothingDpiProxy.isVpnActive.value || AppSettings.dpiBypassMode.value == "off") {
                                return@withContext AutoPickResult(null, "Отменено (активен VPN)", false)
                            }
                            recordPresetOutcome(netType, ev.preset.id, ok = true)
                            AppSettings.setPresetForNetwork(netType, ev.preset.id, triggerRestart = false)
                            hotSwap(appCtx, ev.preset.id)
                            warmUpLivePort()
                            lastVerifiedOkAtMs = System.currentTimeMillis()
                            NothingDpiProxy.clearFailedMediaNode()
                            NetworkClient.evictAllConnections(prewarm = false)
                            YouTubeRepository.clearStreamCache()
                            InnerTubeFallback.markPresetVerified(ev.preset.id)
                            android.os.Handler(android.os.Looper.getMainLooper()).post {
                                com.nothingtube.app.ui.player.ActiveVideoWebHolder.releaseIfParked()
                            }
                            val msg = "YouTube ${yt.ms} мс · Видео OK (${nd.ms} мс) · ${ev.preset.title}"
                            NetworkClient.log("Автопилот ($netLabel) 1-SHOT ГОТОВ: $msg")
                            return@withContext AutoPickResult(ev.preset, msg, true)
                        } else if (cascadeWinner == null || yt.ms < (cascadeWinner.yt?.ms ?: Long.MAX_VALUE)) {
                            cascadeWinner = ev
                        }
                    } else {
                        recordPresetOutcome(netType, ev.preset.id, ok = false)
                    }
                    if (yt.ok && gv?.ok == true && (manifestWinner == null || gv.ms < (manifestWinner.gv?.ms ?: Long.MAX_VALUE))) {
                        manifestWinner = ev
                    }
                    if (yt.ok && (partialWinner == null || yt.ms < (partialWinner.yt?.ms ?: Long.MAX_VALUE))) {
                        partialWinner = ev
                    }
                }
            }

            val bestFallback = cascadeWinner ?: manifestWinner ?: partialWinner
            if (bestFallback != null && !NothingDpiProxy.isVpnActive.value && AppSettings.dpiBypassMode.value != "off") {
                val yt = bestFallback.yt!!
                val fullyOk = bestFallback.gv?.ok == true
                recordPresetOutcome(netType, bestFallback.preset.id, ok = fullyOk)
                AppSettings.setPresetForNetwork(netType, bestFallback.preset.id, triggerRestart = false)
                hotSwap(appCtx, bestFallback.preset.id)
                warmUpLivePort()
                NetworkClient.evictAllConnections(prewarm = false)
                YouTubeRepository.clearStreamCache()
                if (fullyOk) {
                    lastVerifiedOkAtMs = System.currentTimeMillis()
                    InnerTubeFallback.markPresetVerified(bestFallback.preset.id)
                }
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    com.nothingtube.app.ui.player.ActiveVideoWebHolder.releaseIfParked()
                }
                val msg = if (bestFallback.node?.ok == true) {
                    "YouTube ${yt.ms} мс · Видео OK · ${bestFallback.preset.title}"
                } else if (fullyOk) {
                    "YouTube ${yt.ms} мс · Видео OK, узел $nodeShort медленный · ${bestFallback.preset.title}"
                } else {
                    "YouTube ${yt.ms} мс · Видео ограничено · ${bestFallback.preset.title}"
                }
                NetworkClient.log("Автопилот ($netLabel) выбран: $msg")
                return@withContext AutoPickResult(bestFallback.preset, msg, fullyOk)
            }

            AutoPickResult(
                preset = null,
                summary = "На текущей сети ($netLabel) обход не пробился — включи VPN",
                success = false
            )
        } finally {
            _isHealing.value = false
            _healStatusText.value = null
            healingInFlight.set(false)
        }
    }

    @Synchronized
    private fun allocateFreePort(): Int {
        val now = System.currentTimeMillis()
        val it = recentlyUsedPorts.entries.iterator()
        while (it.hasNext()) {
            if (now - it.next().value > 35_000L) it.remove()
        }
        for (attempt in 0 until 80) {
            val candidate = 23_100 + ((portCursor.getAndIncrement() and 0x7FFFFFFF) % 6_800)
            if (recentlyUsedPorts.containsKey(candidate)) continue
            val free = try {
                ServerSocket().use { ss ->
                    ss.reuseAddress = false
                    ss.bind(InetSocketAddress("127.0.0.1", candidate), 1)
                    true
                }
            } catch (_: Throwable) {
                false
            }
            if (free) {
                recentlyUsedPorts[candidate] = now
                return candidate
            }
        }
        return try {
            ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { ss ->
                val p = ss.localPort
                recentlyUsedPorts[p] = now
                p
            }
        } catch (_: Throwable) {
            0
        }
    }

    private fun launchProcess(
        bin: File,
        port: Int,
        extraArgs: List<String>,
        outCapture: StringBuilder? = null
    ): Process? {
        return try {
            val cleanArgs = sanitizeArgs(extraArgs)
            if (cleanArgs.isEmpty()) {
                lastLaunchError = "Нет допустимых аргументов ByeDPI"
                return null
            }
            val cmd = ArrayList<String>(5 + cleanArgs.size).apply {
                add(bin.absolutePath)
                add("-i")
                add("127.0.0.1")
                add("-p")
                add(port.toString())
                addAll(cleanArgs)
            }
            val proc = ProcessBuilder(cmd)
                .redirectErrorStream(true)
                .start()
            spawnedProcesses.add(proc)
            Thread({
                try {
                    BufferedReader(InputStreamReader(proc.inputStream)).use { br ->
                        var logged = 0
                        while (true) {
                            val line = br.readLine() ?: break
                            if (outCapture != null && outCapture.length < 240 && line.isNotBlank()) {
                                if (outCapture.isNotEmpty()) outCapture.append(" | ")
                                outCapture.append(line.trim())
                            }
                            if (logged < 3 && line.isNotBlank()) {
                                NetworkClient.log("ciadpi: ${line.take(90)}")
                                logged++
                            }
                        }
                    }
                } catch (_: Throwable) {
                }
            }, "ByeDpi-Log").apply {
                isDaemon = true
                start()
            }
            proc
        } catch (t: Throwable) {
            lastLaunchError = "${t.javaClass.simpleName}: ${t.message?.take(70) ?: "exec failed"}"
            NetworkClient.log("Ошибка запуска ByeDPI: $lastLaunchError")
            null
        }
    }

    private fun waitForPortReady(proc: Process, port: Int, maxWaitMs: Long): Boolean {
        val deadline = System.currentTimeMillis() + maxWaitMs
        try { Thread.sleep(45L) } catch (_: InterruptedException) { return false }
        while (System.currentTimeMillis() < deadline) {
            if (!proc.isAlive) return false
            val socksOk = try {
                Socket().use { s ->
                    s.soTimeout = 250
                    s.connect(InetSocketAddress("127.0.0.1", port), 150)
                    val outs = s.getOutputStream()
                    val ins = s.getInputStream()
                    outs.write(byteArrayOf(0x05, 0x01, 0x00))
                    outs.flush()
                    val b0 = ins.read()
                    val b1 = ins.read()
                    b0 == 0x05 && b1 == 0x00
                }
            } catch (_: Throwable) {
                false
            }
            if (socksOk) {
                try { Thread.sleep(30L) } catch (_: InterruptedException) { return false }
                return proc.isAlive
            }
            try {
                Thread.sleep(45L)
            } catch (_: InterruptedException) {
                return false
            }
        }
        return false
    }

    private fun killProcess(proc: Process) {
        spawnedProcesses.remove(proc)
        try {
            proc.destroy()
            if (!proc.waitFor(150L, TimeUnit.MILLISECONDS)) {
                proc.destroyForcibly()
            }
        } catch (_: Throwable) {
            try {
                proc.destroyForcibly()
            } catch (_: Throwable) {
            }
        }
    }
}
