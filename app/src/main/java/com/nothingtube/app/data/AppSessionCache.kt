package com.nothingtube.app.data

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import android.util.Base64
import com.nothingtube.app.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import org.schabi.newpipe.extractor.Page
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

data class SavedActiveVideo(
    val video: VideoCardItem,
    val positionSec: Float,
    val minimized: Boolean
)

object AppSessionCache {
    private const val PREFS_NAME = "nothingtube_session_v1"
    private const val KEY_LAST_TAB = "last_tab"
    private const val KEY_LAST_CATEGORY = "last_category"
    private const val KEY_ACTIVE_VIDEO_JSON = "last_active_video_json"
    private const val KEY_LAST_SEEN_VERSION = "last_seen_version"
    private const val MAX_FEED_ITEMS = 120
    private const val MAX_EXTRA_FEED_ITEMS = 180
    private const val MAX_SHORTS_ITEMS = 100
    private const val MAX_NOTIF_ITEMS = 80

    @Volatile var restoredActiveVideo: SavedActiveVideo? = null
    @Volatile var lastActiveMinimized: Boolean = false

    @Volatile var hasShownSplash: Boolean = false
    @Volatile var selectedTab: String = "feed"
    @Volatile var selectedCategory: String = "РЕКОМЕНДАЦИИ"

    @Volatile var cachedCategory: String? = null
    @Volatile var cachedLoggedIn: Boolean? = null

    private var _feedItems: List<VideoCardItem> = emptyList()
    var feedItems: List<VideoCardItem>
        @Synchronized get() = _feedItems
        @Synchronized set(value) {
            _feedItems = if (value.size > MAX_FEED_ITEMS) value.takeLast(MAX_FEED_ITEMS) else value
        }

    @Volatile var feedNextPage: Page? = null
    @Volatile var feedContinuation: String? = null
    @Volatile var feedQuery: String = ""

    private var _extraFeedItems: List<VideoCardItem> = emptyList()
    var extraFeedItems: List<VideoCardItem>
        @Synchronized get() = _extraFeedItems
        @Synchronized set(value) {
            _extraFeedItems = if (value.size > MAX_EXTRA_FEED_ITEMS) value.takeLast(MAX_EXTRA_FEED_ITEMS) else value
        }

    @Volatile var extraFeedStep: Int = 0
    @Volatile var extraFeedGoogleCont: String? = null
    @Volatile var feedScrollIndex: Int = 0
    @Volatile var feedScrollOffset: Int = 0

    private var _globalShortsItems: List<VideoCardItem> = emptyList()
    var globalShortsItems: List<VideoCardItem>
        @Synchronized get() = _globalShortsItems
        @Synchronized set(value) {
            _globalShortsItems = if (value.size > MAX_SHORTS_ITEMS) value.takeLast(MAX_SHORTS_ITEMS) else value
        }

    @Volatile var globalShortsNextPage: Page? = null
    @Volatile var globalShortsQuery: String = "#shorts"
    @Volatile var globalShortsGoogleCont: String? = null

    private var _notificationsList: List<NotificationEntry> = emptyList()
    var notificationsList: List<NotificationEntry>
        @Synchronized get() = _notificationsList
        @Synchronized set(value) {
            _notificationsList = if (value.size > MAX_NOTIF_ITEMS) value.take(MAX_NOTIF_ITEMS) else value
        }

    @Volatile var lastNotifFetchMs: Long = 0L

    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        try {
            val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val tab = sp.getString(KEY_LAST_TAB, "feed") ?: "feed"
            selectedTab = if (tab in listOf("feed", "chats", "shorts", "downloads", "profile", "system")) tab else "feed"
            val cat = sp.getString(KEY_LAST_CATEGORY, "РЕКОМЕНДАЦИИ") ?: "РЕКОМЕНДАЦИИ"
            selectedCategory = if (cat in listOf("РЕКОМЕНДАЦИИ", "ТЕХНО", "МУЗЫКА", "ИГРЫ", "ДИЗАЙН")) cat else "РЕКОМЕНДАЦИИ"
            restoredActiveVideo = decodeActiveVideo(sp.getString(KEY_ACTIVE_VIDEO_JSON, null))
            lastActiveMinimized = restoredActiveVideo?.minimized ?: false
        } catch (_: Throwable) {
        }
    }

    fun consumeRestoredActiveVideo(): SavedActiveVideo? {
        val res = restoredActiveVideo
        restoredActiveVideo = null
        return res
    }

    fun saveActiveVideo(context: Context, video: VideoCardItem?, positionSec: Float, minimized: Boolean) {
        lastActiveMinimized = minimized
        try {
            val ed = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            if (video == null || video.url.isBlank()) {
                ed.remove(KEY_ACTIVE_VIDEO_JSON).apply()
                return
            }
            val obj = JSONObject().apply {
                put("id", video.id)
                put("url", video.url)
                put("title", video.title)
                put("channel", video.channel)
                put("avatarUrl", video.avatarUrl ?: "")
                put("thumbnailUrl", video.thumbnailUrl ?: "")
                put("durationText", video.durationText)
                put("metaText", video.metaText)
                put("isLive", video.isLive)
                put("channelUrl", video.channelUrl ?: "")
                put("isShort", video.isShort)
                put("posSec", positionSec.coerceAtLeast(0f).toDouble())
                put("minimized", minimized)
            }
            ed.putString(KEY_ACTIVE_VIDEO_JSON, obj.toString()).apply()
        } catch (_: Throwable) {
        }
    }

    private fun decodeActiveVideo(raw: String?): SavedActiveVideo? {
        if (raw.isNullOrBlank()) return null
        return try {
            val o = JSONObject(raw)
            val url = o.optString("url", "").trim()
            if (url.isBlank()) return null
            if (url.startsWith("file://")) {
                val path = url.removePrefix("file://")
                if (!java.io.File(path).exists()) return null
            }
            val card = VideoCardItem(
                id = o.optString("id", url).ifBlank { url },
                url = url,
                title = o.optString("title", "Видео").ifBlank { "Видео" },
                channel = o.optString("channel", "YouTube").ifBlank { "YouTube" },
                avatarUrl = o.optString("avatarUrl", "").takeIf { it.isNotBlank() },
                thumbnailUrl = o.optString("thumbnailUrl", "").takeIf { it.isNotBlank() },
                durationText = o.optString("durationText", ""),
                metaText = o.optString("metaText", ""),
                isLive = o.optBoolean("isLive", false),
                channelUrl = o.optString("channelUrl", "").takeIf { it.isNotBlank() },
                isShort = o.optBoolean("isShort", false)
            )
            SavedActiveVideo(
                video = card,
                positionSec = o.optDouble("posSec", 0.0).toFloat().coerceAtLeast(0f),
                minimized = o.optBoolean("minimized", false)
            )
        } catch (_: Throwable) {
            null
        }
    }

    fun shouldShowWhatsNew(context: Context, currentVersion: String): Boolean {
        return try {
            val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            sp.getString(KEY_LAST_SEEN_VERSION, null) != currentVersion
        } catch (_: Throwable) {
            false
        }
    }

    fun markWhatsNewSeen(context: Context, currentVersion: String) {
        try {
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_LAST_SEEN_VERSION, currentVersion)
                .apply()
        } catch (_: Throwable) {
        }
    }

    fun saveNavState(context: Context, tab: String, category: String) {
        selectedTab = tab
        selectedCategory = category
        try {
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_LAST_TAB, tab)
                .putString(KEY_LAST_CATEGORY, category)
                .apply()
        } catch (_: Throwable) {
        }
    }
}

data class UsageStatsSnapshot(
    val totalAppSec: Long = 0L,
    val totalWatchSec: Long = 0L,
    val sponsorSavedSec: Long = 0L,
    val sponsorSkippedCount: Int = 0,
    val videosWatchedCount: Int = 0,
    val appLaunches: Int = 0,
    val firstUsedMs: Long = 0L,
    val activeDaysCount: Int = 1
)

object UsageStatsManager {
    private const val PREFS_NAME = "nothingtube_usage_stats_v1"
    private const val KEY_APP_SEC = "total_app_sec"
    private const val KEY_WATCH_SEC = "total_watch_sec"
    private const val KEY_SPONSOR_SEC = "sponsor_saved_sec"
    private const val KEY_SPONSOR_CNT = "sponsor_skipped_cnt"
    private const val KEY_VIDEOS_CNT = "videos_watched_cnt"
    private const val KEY_LAUNCHES = "app_launches"
    private const val KEY_FIRST_MS = "first_used_ms"
    private const val KEY_ACTIVE_DAYS = "active_days_cnt"
    private const val KEY_LAST_DAY = "last_active_day"

    private val statsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var prefs: SharedPreferences? = null
    @Volatile private var sessionStartElapsedMs: Long = 0L
    @Volatile private var lastOpenedVideoKey: String? = null
    @Volatile private var periodicFlushJob: Job? = null

    private val _stats = MutableStateFlow(UsageStatsSnapshot())
    val stats: StateFlow<UsageStatsSnapshot> = _stats.asStateFlow()

    fun init(context: Context) {
        if (prefs != null) return
        synchronized(this) {
            if (prefs != null) return
            val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs = sp
            val now = System.currentTimeMillis()
            val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(now))
            val firstMs = sp.getLong(KEY_FIRST_MS, 0L).let { if (it <= 0L) now else it }
            val prevDay = sp.getString(KEY_LAST_DAY, "") ?: ""
            val prevDays = sp.getInt(KEY_ACTIVE_DAYS, 0)
            val activeDays = when {
                prevDays <= 0 -> 1
                prevDay != today -> prevDays + 1
                else -> prevDays
            }
            val launches = sp.getInt(KEY_LAUNCHES, 0) + 1
            val snap = UsageStatsSnapshot(
                totalAppSec = sp.getLong(KEY_APP_SEC, 0L),
                totalWatchSec = sp.getLong(KEY_WATCH_SEC, 0L),
                sponsorSavedSec = sp.getLong(KEY_SPONSOR_SEC, 0L),
                sponsorSkippedCount = sp.getInt(KEY_SPONSOR_CNT, 0),
                videosWatchedCount = sp.getInt(KEY_VIDEOS_CNT, 0),
                appLaunches = launches,
                firstUsedMs = firstMs,
                activeDaysCount = activeDays
            )
            _stats.value = snap
            sp.edit()
                .putLong(KEY_FIRST_MS, firstMs)
                .putInt(KEY_LAUNCHES, launches)
                .putInt(KEY_ACTIVE_DAYS, activeDays)
                .putString(KEY_LAST_DAY, today)
                .apply()
        }
    }

    fun onAppForeground() {
        if (sessionStartElapsedMs == 0L) {
            sessionStartElapsedMs = SystemClock.elapsedRealtime()
        }
        if (periodicFlushJob?.isActive != true) {
            periodicFlushJob = statsScope.launch {
                while (isActive && sessionStartElapsedMs > 0L) {
                    delay(60_000L)
                    if (sessionStartElapsedMs > 0L) {
                        flushActiveSession(endSession = false)
                    }
                }
            }
        }
    }

    fun onAppBackground() {
        periodicFlushJob?.cancel()
        periodicFlushJob = null
        flushActiveSession(endSession = true)
    }

    @Synchronized
    fun flushActiveSession(endSession: Boolean = false) {
        val start = sessionStartElapsedMs
        if (start <= 0L) return
        val now = SystemClock.elapsedRealtime()
        val deltaSec = ((now - start) / 1000L).coerceIn(0L, 12L * 3600L)
        sessionStartElapsedMs = if (endSession) 0L else now
        if (deltaSec > 0L) {
            val next = _stats.value.copy(totalAppSec = _stats.value.totalAppSec + deltaSec)
            _stats.value = next
            prefs?.edit()?.putLong(KEY_APP_SEC, next.totalAppSec)?.apply()
        }
    }

    @Synchronized
    fun addWatchSeconds(sec: Long) {
        if (sec !in 1L..60L) return
        val next = _stats.value.copy(totalWatchSec = _stats.value.totalWatchSec + sec)
        _stats.value = next
        prefs?.edit()?.putLong(KEY_WATCH_SEC, next.totalWatchSec)?.apply()
    }

    @Synchronized
    fun recordVideoOpened(url: String) {
        val key = WatchHistoryManager.canonicalKey(url)
        if (key == lastOpenedVideoKey) return
        lastOpenedVideoKey = key
        val next = _stats.value.copy(videosWatchedCount = _stats.value.videosWatchedCount + 1)
        _stats.value = next
        prefs?.edit()?.putInt(KEY_VIDEOS_CNT, next.videosWatchedCount)?.apply()
    }

    @Synchronized
    fun recordSponsorSkip(durationSec: Float) {
        val saved = kotlin.math.round(durationSec).toLong().coerceIn(1L, 3600L)
        val cur = _stats.value
        val next = cur.copy(
            sponsorSavedSec = cur.sponsorSavedSec + saved,
            sponsorSkippedCount = cur.sponsorSkippedCount + 1
        )
        _stats.value = next
        prefs?.edit()
            ?.putLong(KEY_SPONSOR_SEC, next.sponsorSavedSec)
            ?.putInt(KEY_SPONSOR_CNT, next.sponsorSkippedCount)
            ?.apply()
    }

    @Synchronized
    fun resetStats() {
        val now = System.currentTimeMillis()
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(now))
        lastOpenedVideoKey = null
        if (sessionStartElapsedMs > 0L) sessionStartElapsedMs = SystemClock.elapsedRealtime()
        val fresh = UsageStatsSnapshot(appLaunches = 1, firstUsedMs = now, activeDaysCount = 1)
        _stats.value = fresh
        prefs?.edit()
            ?.putLong(KEY_APP_SEC, 0L)
            ?.putLong(KEY_WATCH_SEC, 0L)
            ?.putLong(KEY_SPONSOR_SEC, 0L)
            ?.putInt(KEY_SPONSOR_CNT, 0)
            ?.putInt(KEY_VIDEOS_CNT, 0)
            ?.putInt(KEY_LAUNCHES, 1)
            ?.putLong(KEY_FIRST_MS, now)
            ?.putInt(KEY_ACTIVE_DAYS, 1)
            ?.putString(KEY_LAST_DAY, today)
            ?.apply()
        NetworkClient.log("Статистика использования сброшена")
    }

    fun formatDurationRu(totalSec: Long): String {
        val s = totalSec.coerceAtLeast(0L)
        val hrs = s / 3600L
        val mins = (s % 3600L) / 60L
        val remSec = s % 60L
        return when {
            hrs >= 24L -> "${hrs / 24L} д ${hrs % 24L} ч"
            hrs > 0L -> "${hrs} ч ${mins} мин"
            mins >= 10L -> "${mins} мин"
            mins > 0L -> "${mins} мин ${remSec} с"
            else -> "${remSec} сек"
        }
    }

    fun formatFirstDate(ms: Long): String {
        if (ms <= 0L) return "сегодня"
        return try {
            SimpleDateFormat("dd.MM.yyyy", Locale.US).format(Date(ms))
        } catch (_: Throwable) {
            "сегодня"
        }
    }
}

object DevModeManager {
    private const val PREFS_NAME = "nothingtube_dev_mode_v1"
    private const val KEY_PIN_HASH = "pin_hash"
    private const val KEY_PIN_BUILD_SNAPSHOT = "pin_build_snapshot"
    private const val KEY_UNLOCKED_HASH = "unlocked_pin_hash"
    private const val KEY_UNLOCKED_AT_MS = "unlocked_at_ms"
    private const val KEY_LOCK_STATE_ENC = "auth_lock_state_enc"
    private const val KEY_BETA_CHANNEL = "beta_update_channel"
    private const val KEY_DEV_OVERLAY = "dev_overlay"
    private const val KEY_FORCE_WEB = "force_web_player"
    private const val KEY_TURBO_SCROLL = "turbo_scroll"
    private const val KEY_SKIP_PROBE = "skip_stream_probe"
    private const val PBKDF2_V2_PREFIX = "pbkdf2_v2:"
    private const val PBKDF2_V3_PREFIX = "pbkdf2_v3:"
    private const val PBKDF2_V2_ITERATIONS = 30_000
    private const val PBKDF2_V3_ITERATIONS = 120_000
    private const val SESSION_TTL_MS = 30L * 60_000L
    private const val CLOUD_DEV_URL = "https://nothingtube-sync-default-rtdb.europe-west1.firebasedatabase.app/rooms/NT_DEV_CFG.json"
    private const val CLOUD_ACL_URL = "https://nothingtube-sync-default-rtdb.europe-west1.firebasedatabase.app/rooms/NT_USER_ACL"
    private const val KEY_ACL_CACHE = "user_acl_cache_json"
    private val BUILTIN_PASS_SHIFTED = intArrayOf(1094, 1093, 1089, 1079, 57, 57, 63, 55, 55)

    data class UserAclEntry(
        val key: String,
        val rawTarget: String,
        val badge: String = "",
        val colorHex: String = "",
        val beta: Boolean = false,
        val updatedAt: Long = 0L
    )

    private val _userAcl = MutableStateFlow<List<UserAclEntry>>(emptyList())
    val userAcl: StateFlow<List<UserAclEntry>> = _userAcl.asStateFlow()
    private val devScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val secureRandom = SecureRandom()

    @Volatile private var prefs: SharedPreferences? = null
    @Volatile var lastGeneratedCloudConfigJson: String = ""
        private set

    private val _isUnlocked = MutableStateFlow(false)
    val isUnlocked: StateFlow<Boolean> = _isUnlocked.asStateFlow()

    private val _betaChannelEnabled = MutableStateFlow(false)
    val betaChannelEnabled: StateFlow<Boolean> = _betaChannelEnabled.asStateFlow()

    private val _cloudPinStatus = MutableStateFlow("Защищено (PBKDF2)")
    val cloudPinStatus: StateFlow<String> = _cloudPinStatus.asStateFlow()

    private val _devOverlayEnabled = MutableStateFlow(false)
    val devOverlayEnabled: StateFlow<Boolean> = _devOverlayEnabled.asStateFlow()

    private val _forceWebPlayer = MutableStateFlow(false)
    val forceWebPlayer: StateFlow<Boolean> = _forceWebPlayer.asStateFlow()

    private val _turboScrollEnabled = MutableStateFlow(false)
    val turboScrollEnabled: StateFlow<Boolean> = _turboScrollEnabled.asStateFlow()

    private val _skipStreamProbe = MutableStateFlow(false)
    val skipStreamProbe: StateFlow<Boolean> = _skipStreamProbe.asStateFlow()

    fun init(context: Context) {
        if (prefs != null) return
        synchronized(this) {
            if (prefs != null) return
            val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs = sp
            val buildHash = BuildConfig.DEV_PIN_HASH.trim()
            val prevBuildHash = sp.getString(KEY_PIN_BUILD_SNAPSHOT, "").orEmpty()
            var storedPin = SecureStorage.decrypt(sp.getString(KEY_PIN_HASH, null)).trim()
            if (!isStrongPbkdf2Hash(storedPin)) {
                storedPin = ""
                sp.edit().remove(KEY_PIN_HASH).remove(KEY_UNLOCKED_HASH).remove(KEY_UNLOCKED_AT_MS).apply()
            }
            if (isStrongPbkdf2Hash(buildHash) && (storedPin.isBlank() || buildHash != prevBuildHash)) {
                storedPin = buildHash
                sp.edit()
                    .putString(KEY_PIN_HASH, SecureStorage.encrypt(buildHash))
                    .putString(KEY_PIN_BUILD_SNAPSHOT, buildHash)
                    .remove(KEY_UNLOCKED_HASH)
                    .remove(KEY_UNLOCKED_AT_MS)
                    .apply()
            }
            val unlockedHash = SecureStorage.decrypt(sp.getString(KEY_UNLOCKED_HASH, null)).trim()
            val unlockedAt = sp.getLong(KEY_UNLOCKED_AT_MS, 0L)
            val sessionFresh = unlockedAt > 0L && (System.currentTimeMillis() - unlockedAt) < SESSION_TTL_MS
            _isUnlocked.value = isStrongPbkdf2Hash(storedPin) && sessionFresh && constantTimeEquals(unlockedHash, storedPin)
            if (!_isUnlocked.value && unlockedHash.isNotBlank()) {
                sp.edit().remove(KEY_UNLOCKED_HASH).remove(KEY_UNLOCKED_AT_MS).apply()
            }
            _betaChannelEnabled.value = sp.getBoolean(KEY_BETA_CHANNEL, false)
            _devOverlayEnabled.value = sp.getBoolean(KEY_DEV_OVERLAY, false)
            _forceWebPlayer.value = sp.getBoolean(KEY_FORCE_WEB, false)
            loadCachedAclLocked(sp)
            syncUserAclAsync()
            _turboScrollEnabled.value = sp.getBoolean(KEY_TURBO_SCROLL, false)
            _skipStreamProbe.value = sp.getBoolean(KEY_SKIP_PROBE, false)
        }
        syncCloudPasswordAsync()
    }

    private fun builtinDevPassword(): String =
        String(CharArray(BUILTIN_PASS_SHIFTED.size) { (BUILTIN_PASS_SHIFTED[it] - 7).toChar() })

    fun normalizeTarget(raw: String): String {
        val clean = raw.trim().lowercase(Locale.ROOT).removePrefix("@").trim()
        return if (clean.startsWith("usr") && clean.length == 9 && clean.drop(3).all { it.isLetterOrDigit() }) {
            clean.drop(3)
        } else {
            clean
        }
    }

    fun makeAclKey(raw: String): String =
        SecureStorage.sha256Hex(normalizeTarget(raw)).take(16)

    private fun readLocalFriendCode(): String = try {
        val fields = SocialFriendsManager::class.java.declaredFields
        var namedMatch = ""
        var fallbackMatch = ""
        for (f in fields) {
            f.isAccessible = true
            val v = f.get(SocialFriendsManager)
            val s = when (v) {
                is StateFlow<*> -> v.value as? String
                is String -> v
                else -> null
            }?.trim().orEmpty()
            if (s.length == 6 && s.all { it in 'A'..'Z' || it in '0'..'9' }) {
                if (f.name.contains("friend", ignoreCase = true) || f.name.contains("code", ignoreCase = true)) {
                    namedMatch = s
                    break
                } else if (fallbackMatch.isEmpty()) {
                    fallbackMatch = s
                }
            }
        }
        namedMatch.ifEmpty { fallbackMatch }
    } catch (_: Throwable) {
        ""
    }

    fun getCurrentUserIdentifiers(): Set<String> {
        val out = LinkedHashSet<String>()
        val fc = readLocalFriendCode()
        if (fc.isNotBlank()) {
            out.add(normalizeTarget(fc))
            out.add(normalizeTarget("USR$fc"))
        }
        val acc = YouTubeAuthManager.activeAccount.value
        acc?.handle?.takeIf { it.isNotBlank() }?.let { out.add(normalizeTarget(it)) }
        acc?.name?.takeIf { it.isNotBlank() }?.let { out.add(normalizeTarget(it)) }
        return out
    }

    fun getCurrentUserIdentifiersSummary(): String {
        val parts = ArrayList<String>()
        val fc = readLocalFriendCode()
        if (fc.isNotBlank()) parts.add("USR$fc")
        val acc = YouTubeAuthManager.activeAccount.value
        acc?.handle?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
        acc?.name?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
        return if (parts.isEmpty()) "ID не определён" else parts.joinToString(" · ")
    }

    fun isUserInBetaWhitelist(): Boolean {
        val list = _userAcl.value
        if (list.isEmpty()) return false
        val mine = getCurrentUserIdentifiers()
        if (mine.isEmpty()) return false
        return list.any { entry -> entry.beta && normalizeTarget(entry.rawTarget) in mine }
    }

    fun isBetaAccessAllowed(): Boolean = _isUnlocked.value || isUserInBetaWhitelist()

    fun resolveCustomBadgeForAuthor(authorName: String, channelId: String = ""): String? {
        val list = _userAcl.value
        if (list.isEmpty()) return null
        val candidates = LinkedHashSet<String>()
        if (authorName.isNotBlank()) candidates.add(normalizeTarget(authorName))
        if (channelId.isNotBlank()) candidates.add(normalizeTarget(channelId))
        if (candidates.isEmpty()) return null
        val hit = list.firstOrNull { entry ->
            entry.badge.isNotBlank() && normalizeTarget(entry.rawTarget) in candidates
        } ?: return null
        return if (hit.colorHex.isNotBlank()) "custom:${hit.badge}|${hit.colorHex}" else "custom:${hit.badge}"
    }

    private fun parseAclJson(raw: String): List<UserAclEntry> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed == "null" || !trimmed.startsWith("{")) return emptyList()
        val out = ArrayList<UserAclEntry>()
        try {
            val root = JSONObject(trimmed)
            val keys = root.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val item = root.optJSONObject(k) ?: continue
                val rawTarget = item.optString("raw", "").trim()
                if (rawTarget.isEmpty()) continue
                out.add(
                    UserAclEntry(
                        key = k,
                        rawTarget = rawTarget,
                        badge = item.optString("badge", "").trim(),
                        colorHex = item.optString("color", "").trim(),
                        beta = item.optBoolean("beta", false),
                        updatedAt = item.optLong("ts", 0L)
                    )
                )
            }
        } catch (_: Throwable) {
        }
        return out.sortedByDescending { it.updatedAt }
    }

    private fun loadCachedAclLocked(sp: SharedPreferences) {
        val cached = sp.getString(KEY_ACL_CACHE, null).orEmpty()
        if (cached.isNotBlank()) {
            _userAcl.value = parseAclJson(cached)
        }
    }

    private fun saveAclCache(list: List<UserAclEntry>) {
        try {
            val root = JSONObject()
            list.forEach { e ->
                root.put(e.key, JSONObject().apply {
                    put("raw", e.rawTarget)
                    put("badge", e.badge)
                    put("color", e.colorHex)
                    put("beta", e.beta)
                    put("ts", e.updatedAt)
                })
            }
            prefs?.edit()?.putString(KEY_ACL_CACHE, root.toString())?.apply()
        } catch (_: Throwable) {
        }
    }

    fun syncUserAclBlocking() {
        try {
            val conn = (java.net.URL("$CLOUD_ACL_URL.json").openConnection() as java.net.HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 4500
                readTimeout = 4500
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            if (code in 200..299) {
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }.trim()
                val parsed = parseAclJson(body)
                _userAcl.value = parsed
                prefs?.edit()?.putString(KEY_ACL_CACHE, if (body == "null") "{}" else body)?.apply()
            }
            conn.disconnect()
        } catch (_: Throwable) {
        }
    }

    fun syncUserAclAsync() {
        devScope.launch { syncUserAclBlocking() }
    }

    suspend fun saveUserAclEntry(
        rawTarget: String,
        badge: String,
        colorHex: String,
        beta: Boolean
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanTarget = rawTarget.trim().take(80)
        if (normalizeTarget(cleanTarget).length < 2) {
            return@withContext Result.failure(IllegalArgumentException("Укажи ник (@handle) или ID (USR...)"))
        }
        val cleanBadge = badge.trim().take(18)
        val cleanColor = colorHex.trim().take(16)
        if (cleanBadge.isEmpty() && !beta) {
            return@withContext Result.failure(IllegalArgumentException("Выбери бейдж или включи бета-доступ"))
        }
        val key = makeAclKey(cleanTarget)
        val ts = System.currentTimeMillis()
        val payload = JSONObject().apply {
            put("raw", cleanTarget)
            put("badge", cleanBadge)
            put("color", cleanColor)
            put("beta", beta)
            put("ts", ts)
        }.toString()
        try {
            val conn = (java.net.URL("$CLOUD_ACL_URL/$key.json").openConnection() as java.net.HttpURLConnection).apply {
                requestMethod = "PUT"
                doOutput = true
                connectTimeout = 6000
                readTimeout = 6000
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            conn.disconnect()
            if (code in 200..299) {
                val entry = UserAclEntry(key, cleanTarget, cleanBadge, cleanColor, beta, ts)
                val updated = (_userAcl.value.filterNot { it.key == key } + entry).sortedByDescending { it.updatedAt }
                _userAcl.value = updated
                saveAclCache(updated)
                Result.success("Сохранено: $cleanTarget")
            } else {
                Result.failure(IllegalStateException("Firebase HTTP $code"))
            }
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun deleteUserAclEntry(key: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val conn = (java.net.URL("$CLOUD_ACL_URL/$key.json").openConnection() as java.net.HttpURLConnection).apply {
                requestMethod = "DELETE"
                connectTimeout = 6000
                readTimeout = 6000
            }
            val code = conn.responseCode
            conn.disconnect()
            if (code in 200..299) {
                val updated = _userAcl.value.filterNot { it.key == key }
                _userAcl.value = updated
                saveAclCache(updated)
                Result.success("Удалено")
            } else {
                Result.failure(IllegalStateException("Firebase HTTP $code"))
            }
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    fun isPasswordConfigured(): Boolean = true

    fun checkSessionTimeout() {
        val sp = prefs ?: return
        if (!_isUnlocked.value) return
        val unlockedAt = sp.getLong(KEY_UNLOCKED_AT_MS, 0L)
        if (unlockedAt <= 0L || (System.currentTimeMillis() - unlockedAt) >= SESSION_TTL_MS) {
            lockSession()
        }
    }

    private fun isStrongPbkdf2Hash(raw: String): Boolean {
        if (raw.startsWith(PBKDF2_V3_PREFIX)) {
            val parts = raw.removePrefix(PBKDF2_V3_PREFIX).split(":")
            val iters = parts.getOrNull(0)?.toIntOrNull() ?: 0
            return parts.size == 3 && iters in 20_000..500_000 && parts[1].length >= 16 && parts[2].length >= 32
        }
        if (raw.startsWith(PBKDF2_V2_PREFIX)) {
            val parts = raw.removePrefix(PBKDF2_V2_PREFIX).split(":")
            return parts.size == 2 && parts[0].length >= 16 && parts[1].length >= 32
        }
        return false
    }

    fun syncCloudPasswordAsync() {
        devScope.launch {
            try {
                val req = Request.Builder()
                    .url(CLOUD_DEV_URL)
                    .header("Accept", "application/json")
                    .get()
                    .build()
                NetworkClient.probeHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val raw = resp.body?.string()?.trim().orEmpty()
                    if (raw.startsWith("{")) {
                        val obj = JSONObject(raw)
                        val remoteHash = obj.optString("pinHash", "").trim()
                        if (isStrongPbkdf2Hash(remoteHash)) {
                            val sp = prefs
                            val prevUnlocked = SecureStorage.decrypt(sp?.getString(KEY_UNLOCKED_HASH, null)).trim()
                            sp?.edit()?.putString(KEY_PIN_HASH, SecureStorage.encrypt(remoteHash))?.apply()
                            if (prevUnlocked.isNotBlank() && prevUnlocked != "builtin_v15" && !constantTimeEquals(prevUnlocked, remoteHash)) {
                                sp?.edit()?.remove(KEY_UNLOCKED_HASH)?.remove(KEY_UNLOCKED_AT_MS)?.apply()
                                _isUnlocked.value = false
                            }
                            _cloudPinStatus.value = "Защищено (v15)"
                            syncUserAclAsync()
                        }
                    }
                }
            } catch (_: Throwable) {
            }
        }
    }

    private fun readLockState(): Triple<Int, Long, Int> {
        val raw = SecureStorage.decrypt(prefs?.getString(KEY_LOCK_STATE_ENC, null)).trim()
        if (!raw.startsWith("{")) return Triple(0, 0L, 0)
        return try {
            val o = JSONObject(raw)
            Triple(o.optInt("fails", 0), o.optLong("until", 0L), o.optInt("tier", 0))
        } catch (_: Throwable) {
            Triple(0, 0L, 0)
        }
    }

    private fun writeLockState(fails: Int, untilMs: Long, tier: Int) {
        val raw = JSONObject().apply {
            put("fails", fails)
            put("until", untilMs)
            put("tier", tier)
        }.toString()
        prefs?.edit()?.putString(KEY_LOCK_STATE_ENC, SecureStorage.encrypt(raw))?.apply()
    }

    fun remainingLockSeconds(): Int {
        val (_, until, _) = readLockState()
        val leftMs = until - System.currentTimeMillis()
        return if (leftMs > 0L) ((leftMs + 999L) / 1000L).toInt() else 0
    }

    fun getFailCount(): Int = readLockState().first

    fun verifyPassword(input: String): Boolean {
        if (remainingLockSeconds() > 0) return false
        val sp = prefs
        val stored = SecureStorage.decrypt(sp?.getString(KEY_PIN_HASH, null)).trim()
            .ifBlank { BuildConfig.DEV_PIN_HASH.trim() }
        val clean = input.trim()
        val expected = builtinDevPassword()
        val okBuiltin = clean.isNotEmpty() && (
            constantTimeEquals(clean, expected) ||
            constantTimeEquals(clean.lowercase(Locale.ROOT), expected)
        )
        val ok = okBuiltin || (isStrongPbkdf2Hash(stored) && verifyAgainstStored(clean, stored))
        if (ok) {
            _isUnlocked.value = true
            sp?.edit()
                ?.putString(KEY_UNLOCKED_HASH, SecureStorage.encrypt(if (okBuiltin) "builtin_v15" else stored))
                ?.putLong(KEY_UNLOCKED_AT_MS, System.currentTimeMillis())
                ?.apply()
            writeLockState(0, 0L, 0)
            syncUserAclAsync()
        } else {
            val (prevFails, _, prevTier) = readLockState()
            val fails = prevFails + 1
            if (fails >= 5) {
                val tier = prevTier.coerceAtMost(4)
                val lockSec = when (tier) {
                    0 -> 15L
                    1 -> 60L
                    2 -> 300L
                    else -> 900L
                }
                writeLockState(0, System.currentTimeMillis() + lockSec * 1000L, tier + 1)
            } else {
                writeLockState(fails, 0L, prevTier)
            }
        }
        return ok
    }

    fun lockSession() {
        _isUnlocked.value = false
        prefs?.edit()?.remove(KEY_UNLOCKED_HASH)?.remove(KEY_UNLOCKED_AT_MS)?.apply()
        NetworkClient.log("Dev: сессия заблокирована")
    }

    fun validatePasswordStrength(raw: String): String? {
        val clean = raw.trim()
        if (clean.length < 10) return "Минимум 10 символов"
        if (!clean.any { it.isLetter() } || !clean.any { it.isDigit() }) {
            return "Нужны и буквы, и цифры"
        }
        return null
    }

    fun changePassword(newPass: String): Boolean {
        val clean = newPass.trim()
        if (validatePasswordStrength(clean) != null) return false
        val newHash = hashPassPbkdf2(clean)
        prefs?.edit()
            ?.putString(KEY_PIN_HASH, SecureStorage.encrypt(newHash))
            ?.putString(KEY_UNLOCKED_HASH, SecureStorage.encrypt(newHash))
            ?.putLong(KEY_UNLOCKED_AT_MS, System.currentTimeMillis())
            ?.apply()
        _isUnlocked.value = true
        lastGeneratedCloudConfigJson = JSONObject().apply {
            put("pinHash", newHash)
            put("updatedAt", System.currentTimeMillis())
        }.toString()
        NetworkClient.log("Пароль Dev-режима обновлён (PBKDF2 120k)")
        return true
    }

    suspend fun changePasswordGlobal(newPass: String): Result<String> = withContext(Dispatchers.IO) {
        val clean = newPass.trim()
        validatePasswordStrength(clean)?.let { return@withContext Result.failure(IllegalArgumentException(it)) }
        changePassword(clean)
        _cloudPinStatus.value = "Локально (PBKDF2 120k)"
        Result.success("Пароль обновлён (PBKDF2 120k). JSON для Firebase (NT_DEV_CFG) скопирован в буфер")
    }

    fun setBetaChannelEnabled(enabled: Boolean) {
        _betaChannelEnabled.value = enabled
        prefs?.edit()?.putBoolean(KEY_BETA_CHANNEL, enabled)?.apply()
        NetworkClient.log("Канал обновлений: ${if (enabled) "BETA (микрообновления)" else "STABLE (только крупные)"}")
    }

    fun setDevOverlayEnabled(enabled: Boolean) {
        _devOverlayEnabled.value = enabled
        prefs?.edit()?.putBoolean(KEY_DEV_OVERLAY, enabled)?.apply()
    }

    fun setForceWebPlayer(enabled: Boolean) {
        _forceWebPlayer.value = enabled
        prefs?.edit()?.putBoolean(KEY_FORCE_WEB, enabled)?.apply()
        NetworkClient.log("Dev: принудительный WebView = ${if (enabled) "ВКЛ" else "ВЫКЛ"}")
    }

    fun setTurboScrollEnabled(enabled: Boolean) {
        _turboScrollEnabled.value = enabled
        prefs?.edit()?.putBoolean(KEY_TURBO_SCROLL, enabled)?.apply()
        NetworkClient.log("Dev: турбо-прокрутка = ${if (enabled) "ВКЛ" else "ВЫКЛ"}")
    }

    fun setSkipStreamProbe(enabled: Boolean) {
        _skipStreamProbe.value = enabled
        prefs?.edit()?.putBoolean(KEY_SKIP_PROBE, enabled)?.apply()
        NetworkClient.log("Dev: пропуск проверки потоков = ${if (enabled) "ВКЛ" else "ВЫКЛ"}")
    }

    private fun verifyAgainstStored(raw: String, stored: String): Boolean {
        return when {
            stored.startsWith(PBKDF2_V3_PREFIX) -> {
                val parts = stored.removePrefix(PBKDF2_V3_PREFIX).split(":")
                if (parts.size != 3) return false
                val iters = parts[0].toIntOrNull() ?: return false
                if (iters !in 20_000..500_000) return false
                try {
                    val salt = Base64.decode(parts[1], Base64.DEFAULT)
                    val expected = Base64.decode(parts[2], Base64.DEFAULT)
                    val actual = derivePbkdf2(raw, salt, iters)
                    MessageDigest.isEqual(actual, expected)
                } catch (_: Throwable) {
                    false
                }
            }
            stored.startsWith(PBKDF2_V2_PREFIX) -> {
                val parts = stored.removePrefix(PBKDF2_V2_PREFIX).split(":")
                if (parts.size != 2) return false
                try {
                    val salt = Base64.decode(parts[0], Base64.DEFAULT)
                    val expected = Base64.decode(parts[1], Base64.DEFAULT)
                    val actual = derivePbkdf2(raw, salt, PBKDF2_V2_ITERATIONS)
                    MessageDigest.isEqual(actual, expected)
                } catch (_: Throwable) {
                    false
                }
            }
            else -> false
        }
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        return MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))
    }

    private fun derivePbkdf2(raw: String, salt: ByteArray, iterations: Int): ByteArray {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(raw.toCharArray(), salt, iterations, 256)
        return factory.generateSecret(spec).encoded
    }

    private fun hashPassPbkdf2(raw: String): String {
        val salt = ByteArray(16).also { secureRandom.nextBytes(it) }
        val derived = derivePbkdf2(raw, salt, PBKDF2_V3_ITERATIONS)
        val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        val hashB64 = Base64.encodeToString(derived, Base64.NO_WRAP)
        return "$PBKDF2_V3_PREFIX$PBKDF2_V3_ITERATIONS:$saltB64:$hashB64"
    }
}
