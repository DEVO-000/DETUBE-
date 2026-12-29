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
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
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

    @Volatile var cachedProfileHistoryAccountId: String? = null
    private var _profileCloudHistory: List<VideoCardItem> = emptyList()
    var profileCloudHistory: List<VideoCardItem>
        @Synchronized get() = _profileCloudHistory
        @Synchronized set(value) {
            _profileCloudHistory = if (value.size > 120) value.take(120) else value
        }
    @Volatile var profileCloudHistoryCont: String? = null
    @Volatile var cachedSubsSyncedAccountId: String? = null
    @Volatile var lastLibrarySyncMs: Long = 0L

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

    @Synchronized
    fun exportToJson(): JSONObject {
        flushActiveSession(endSession = false)
        val s = _stats.value
        return JSONObject().apply {
            put("appSec", s.totalAppSec)
            put("watchSec", s.totalWatchSec)
            put("spSec", s.sponsorSavedSec)
            put("spCnt", s.sponsorSkippedCount)
            put("vidCnt", s.videosWatchedCount)
            put("launches", s.appLaunches)
            put("firstMs", s.firstUsedMs)
            put("days", s.activeDaysCount)
        }
    }

    @Synchronized
    fun mergeFromCloud(obj: JSONObject?) {
        if (obj == null) return
        val cur = _stats.value
        val cFirst = obj.optLong("firstMs", 0L)
        val mergedFirst = when {
            cur.firstUsedMs <= 0L -> cFirst
            cFirst <= 0L -> cur.firstUsedMs
            else -> minOf(cur.firstUsedMs, cFirst)
        }
        val next = UsageStatsSnapshot(
            totalAppSec = maxOf(cur.totalAppSec, obj.optLong("appSec", 0L)),
            totalWatchSec = maxOf(cur.totalWatchSec, obj.optLong("watchSec", 0L)),
            sponsorSavedSec = maxOf(cur.sponsorSavedSec, obj.optLong("spSec", 0L)),
            sponsorSkippedCount = maxOf(cur.sponsorSkippedCount, obj.optInt("spCnt", 0)),
            videosWatchedCount = maxOf(cur.videosWatchedCount, obj.optInt("vidCnt", 0)),
            appLaunches = maxOf(cur.appLaunches, obj.optInt("launches", 0)),
            firstUsedMs = mergedFirst,
            activeDaysCount = maxOf(cur.activeDaysCount, obj.optInt("days", 1))
        )
        if (next != cur) {
            _stats.value = next
            prefs?.edit()
                ?.putLong(KEY_APP_SEC, next.totalAppSec)
                ?.putLong(KEY_WATCH_SEC, next.totalWatchSec)
                ?.putLong(KEY_SPONSOR_SEC, next.sponsorSavedSec)
                ?.putInt(KEY_SPONSOR_CNT, next.sponsorSkippedCount)
                ?.putInt(KEY_VIDEOS_CNT, next.videosWatchedCount)
                ?.putInt(KEY_LAUNCHES, next.appLaunches)
                ?.putLong(KEY_FIRST_MS, next.firstUsedMs)
                ?.putInt(KEY_ACTIVE_DAYS, next.activeDaysCount)
                ?.apply()
        }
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
    private const val CLOUD_INVITES_URL = "https://nothingtube-sync-default-rtdb.europe-west1.firebasedatabase.app/rooms/NT_INVITES"
    private const val KEY_ACL_CACHE = "user_acl_cache_json"
    private const val INVITE_ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"

    data class InviteLinkEntry(
        val code: String,
        val badge: String = "",
        val colorHex: String = "",
        val beta: Boolean = true,
        val maxUses: Int = 1,
        val usedCount: Int = 0,
        val note: String = "",
        val usedBy: String = "",
        val createdAt: Long = 0L
    )

    data class InviteRedeemResult(
        val code: String,
        val badgeSpec: String,
        val betaGranted: Boolean,
        val targetName: String
    )

    private val _invites = MutableStateFlow<List<InviteLinkEntry>>(emptyList())
    val invites: StateFlow<List<InviteLinkEntry>> = _invites.asStateFlow()

    private val _pendingInviteCode = MutableStateFlow<String?>(null)
    val pendingInviteCode: StateFlow<String?> = _pendingInviteCode.asStateFlow()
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
            val isBuiltinSession = unlockedHash == "builtin_v15"
            _isUnlocked.value = sessionFresh && (isBuiltinSession || (isStrongPbkdf2Hash(storedPin) && constantTimeEquals(unlockedHash, storedPin)))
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

    private fun readLocalFriendCode(): String = SocialFriendsManager.myFriendCode.value.trim()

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

    data class ResolvedBadgeVisual(
        val label: String,
        val iconKey: String,
        val startHex: String,
        val endHex: String
    )

    fun isSystemStyleTarget(raw: String): Boolean =
        raw.trim().startsWith("__badge_style:", ignoreCase = true)

    fun getSystemStyleEntry(badgeType: String): UserAclEntry? {
        val target = "__badge_style:${badgeType.trim().lowercase(Locale.ROOT)}"
        return _userAcl.value.firstOrNull { it.rawTarget.equals(target, ignoreCase = true) }
    }

    fun splitBadgeIconAndLabel(rawBadge: String): Pair<String, String> {
        val trimmed = rawBadge.trim()
        val colon = trimmed.indexOf(':')
        if (colon in 2..8) {
            val prefix = trimmed.substring(0, colon).lowercase(Locale.ROOT)
            if (prefix in setOf("none", "crown", "bolt", "check", "star", "fire", "shield", "spark")) {
                return prefix to trimmed.substring(colon + 1).trim()
            }
        }
        val upper = trimmed.uppercase(Locale.ROOT)
        val autoIcon = when {
            upper == "DEV" || upper.contains("DEV") -> "bolt"
            upper == "ADMIN" || upper.contains("OWNER") -> "shield"
            upper == "MOD" -> "check"
            upper == "VIP" || upper.contains("PRO") -> "crown"
            upper == "BETA" -> "spark"
            upper == "NT" -> "star"
            else -> "spark"
        }
        return autoIcon to trimmed
    }

    private fun splitGradientHex(rawColor: String, defStart: String, defEnd: String): Pair<String, String> {
        val clean = rawColor.trim()
        if (clean.isEmpty()) return defStart to defEnd
        val parts = clean.split('-').map { it.trim() }.filter { it.startsWith("#") && it.length == 7 }
        return when {
            parts.size >= 2 -> parts[0] to parts[1]
            parts.size == 1 -> parts[0] to shiftHexForGradient(parts[0])
            else -> defStart to defEnd
        }
    }

    private fun shiftHexForGradient(hex: String): String = try {
        val c = android.graphics.Color.parseColor(hex)
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(c, hsv)
        hsv[0] = (hsv[0] + 22f) % 360f
        hsv[2] = (hsv[2] * 0.86f).coerceIn(0.18f, 1f)
        String.format(Locale.US, "#%06X", android.graphics.Color.HSVToColor(hsv) and 0x00FFFFFF)
    } catch (_: Throwable) {
        hex
    }

    fun resolveBadgeVisual(rawBadge: String): ResolvedBadgeVisual {
        val clean = rawBadge.trim()
        if (clean.startsWith("custom:")) {
            val body = clean.removePrefix("custom:")
            val parts = body.split("|")
            val (iconKey, lbl) = splitBadgeIconAndLabel(parts.getOrNull(0).orEmpty())
            val (sHex, eHex) = splitGradientHex(parts.getOrNull(1).orEmpty(), "#FE2C55", "#25F4EE")
            return ResolvedBadgeVisual(lbl.take(18).ifBlank { "NT" }, iconKey, sHex, eHex)
        }
        val key = clean.lowercase(Locale.ROOT)
        val override = getSystemStyleEntry(key)
        val (defLabel, defIcon, defS, defE) = when (key) {
            "dev" -> listOf("DEV", "bolt", "#FF1744", "#FF6D00")
            "beta" -> listOf("BETA", "spark", "#7C3AED", "#06B6D4")
            else -> listOf("NT", "check", "#2B3040", "#475569")
        }
        if (override != null) {
            val (oIcon, oLbl) = if (override.badge.isNotBlank()) splitBadgeIconAndLabel(override.badge) else (defIcon to defLabel)
            val (sHex, eHex) = splitGradientHex(override.colorHex, defS, defE)
            return ResolvedBadgeVisual(oLbl.take(18).ifBlank { defLabel }, oIcon, sHex, eHex)
        }
        return ResolvedBadgeVisual(defLabel, defIcon, defS, defE)
    }

    suspend fun saveGlobalBadgeStyle(
        badgeType: String,
        label: String,
        iconKey: String,
        colorSpec: String
    ): Result<String> {
        val typeKey = badgeType.trim().lowercase(Locale.ROOT)
        val safeLabel = label.trim().take(16).ifBlank { typeKey.uppercase(Locale.ROOT) }
        val encodedBadge = "$iconKey:$safeLabel".take(24)
        return saveUserAclEntry(
            rawTarget = "__badge_style:$typeKey",
            badge = encodedBadge,
            colorHex = colorSpec.trim().take(16),
            beta = false
        )
    }

    fun resolveCustomBadgeForAuthor(authorName: String, channelId: String = ""): String? {
        val list = _userAcl.value
        if (list.isEmpty()) return null
        val candidates = LinkedHashSet<String>()
        if (authorName.isNotBlank()) candidates.add(normalizeTarget(authorName))
        if (channelId.isNotBlank()) candidates.add(normalizeTarget(channelId))
        if (candidates.isEmpty()) return null
        val hit = list.firstOrNull { entry ->
            !isSystemStyleTarget(entry.rawTarget) &&
                entry.badge.isNotBlank() &&
                normalizeTarget(entry.rawTarget) in candidates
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

    private val aclJsonMedia = "application/json; charset=utf-8".toMediaType()

    fun syncUserAclBlocking() {
        try {
            val req = Request.Builder()
                .url("$CLOUD_ACL_URL.json")
                .header("Accept", "application/json")
                .get()
                .build()
            NetworkClient.okHttpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string()?.trim().orEmpty()
                    val parsed = parseAclJson(body)
                    _userAcl.value = parsed
                    prefs?.edit()?.putString(KEY_ACL_CACHE, if (body == "null" || body.isBlank()) "{}" else body)?.apply()
                }
            }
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
        val cleanBadge = badge.trim().take(24)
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
            val req = Request.Builder()
                .url("$CLOUD_ACL_URL/$key.json")
                .put(payload.toRequestBody(aclJsonMedia))
                .header("Accept", "application/json")
                .build()
            NetworkClient.okHttpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val entry = UserAclEntry(key, cleanTarget, cleanBadge, cleanColor, beta, ts)
                    val updated = (_userAcl.value.filterNot { it.key == key } + entry).sortedByDescending { it.updatedAt }
                    _userAcl.value = updated
                    saveAclCache(updated)
                    Result.success("Сохранено: $cleanTarget")
                } else {
                    Result.failure(IllegalStateException("Firebase HTTP ${resp.code}"))
                }
            }
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun deleteUserAclEntry(key: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("$CLOUD_ACL_URL/$key.json")
                .delete()
                .build()
            NetworkClient.okHttpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val updated = _userAcl.value.filterNot { it.key == key }
                    _userAcl.value = updated
                    saveAclCache(updated)
                    Result.success("Удалено")
                } else {
                    Result.failure(IllegalStateException("Firebase HTTP ${resp.code}"))
                }
            }
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    fun extractInviteCode(raw: String?): String? {
        val text = raw?.trim().orEmpty()
        if (text.isBlank()) return null
        val patterns = listOf(
            Regex("[?&]nt_invite=([A-Za-z0-9]{6,12})", RegexOption.IGNORE_CASE),
            Regex("nothingtube://(?:invite|beta)/([A-Za-z0-9]{6,12})", RegexOption.IGNORE_CASE),
            Regex("^//nt:invite\\s+([A-Za-z0-9]{6,12})$", RegexOption.IGNORE_CASE),
            Regex("^NTI-([A-Za-z0-9]{6,12})$", RegexOption.IGNORE_CASE)
        )
        for (rx in patterns) {
            val m = rx.find(text)?.groupValues?.getOrNull(1)?.uppercase(Locale.US)
            if (!m.isNullOrBlank()) return m
        }
        return null
    }

    fun handleIncomingIntent(intent: android.content.Intent?): Boolean {
        if (intent == null) return false
        val code = extractInviteCode(intent.dataString)
            ?: extractInviteCode(intent.getStringExtra(android.content.Intent.EXTRA_TEXT))
            ?: return false
        _pendingInviteCode.value = code
        return true
    }

    fun queueInviteCode(code: String) {
        val clean = code.trim().uppercase(Locale.US)
        if (clean.length in 6..12 && clean.all { it in 'A'..'Z' || it in '0'..'9' }) {
            _pendingInviteCode.value = clean
        }
    }

    fun clearPendingInviteCode() {
        _pendingInviteCode.value = null
    }

    fun buildInviteUrl(code: String): String = "https://www.youtube.com/?nt_invite=$code"

    fun buildDirectInviteUrl(code: String): String = "nothingtube://invite/$code"

    fun buildInviteShareText(entry: InviteLinkEntry): String {
        val perks = buildList {
            if (entry.badge.isNotBlank()) {
                val (_, lbl) = splitBadgeIconAndLabel(entry.badge)
                add("бейдж $lbl")
            }
            if (entry.beta) add("бета-обновления")
        }.joinToString(" + ").ifBlank { "доступ" }
        return "Приглашение в NothingTube ($perks)!\nОткрой ссылку в приложении NothingTube или вставь её в поиск приложения:\n${buildInviteUrl(entry.code)}\nКод: NTI-${entry.code}"
    }

    private fun generateInviteCode(): String {
        val sb = StringBuilder(8)
        for (i in 0 until 8) sb.append(INVITE_ALPHABET[secureRandom.nextInt(INVITE_ALPHABET.length)])
        return sb.toString()
    }

    fun syncInvitesAsync() {
        devScope.launch { syncInvitesBlocking() }
    }

    fun syncInvitesBlocking() {
        try {
            val req = Request.Builder()
                .url("$CLOUD_INVITES_URL.json")
                .header("Accept", "application/json")
                .get()
                .build()
            NetworkClient.okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use
                val raw = resp.body?.string()?.trim().orEmpty()
                if (raw.isBlank() || raw == "null" || !raw.startsWith("{")) {
                    _invites.value = emptyList()
                    return@use
                }
                val root = JSONObject(raw)
                val out = ArrayList<InviteLinkEntry>()
                val keys = root.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val o = root.optJSONObject(k) ?: continue
                    val code = o.optString("code", k).trim().uppercase(Locale.US)
                    if (code.length !in 6..12) continue
                    out.add(
                        InviteLinkEntry(
                            code = code,
                            badge = o.optString("badge", "").trim(),
                            colorHex = o.optString("color", "").trim(),
                            beta = o.optBoolean("beta", false),
                            maxUses = o.optInt("maxUses", 1),
                            usedCount = o.optInt("usedCount", 0),
                            note = o.optString("note", "").trim(),
                            usedBy = o.optString("usedBy", "").trim(),
                            createdAt = o.optLong("createdAt", 0L)
                        )
                    )
                }
                _invites.value = out.sortedByDescending { it.createdAt }
            }
        } catch (_: Throwable) {
        }
    }

    suspend fun createInviteLink(
        badge: String,
        colorHex: String,
        beta: Boolean,
        maxUses: Int,
        note: String
    ): Result<InviteLinkEntry> = withContext(Dispatchers.IO) {
        val cleanBadge = badge.trim().take(24)
        val cleanColor = colorHex.trim().take(16)
        val cleanNote = note.trim().take(40)
        if (cleanBadge.isEmpty() && !beta) {
            return@withContext Result.failure(IllegalArgumentException("Укажи бейдж или включи бета-доступ"))
        }
        val code = generateInviteCode()
        val now = System.currentTimeMillis()
        val entry = InviteLinkEntry(
            code = code,
            badge = cleanBadge,
            colorHex = cleanColor,
            beta = beta,
            maxUses = maxUses.coerceIn(0, 500),
            usedCount = 0,
            note = cleanNote,
            usedBy = "",
            createdAt = now
        )
        val payload = JSONObject().apply {
            put("code", entry.code)
            put("badge", entry.badge)
            put("color", entry.colorHex)
            put("beta", entry.beta)
            put("maxUses", entry.maxUses)
            put("usedCount", entry.usedCount)
            put("note", entry.note)
            put("usedBy", entry.usedBy)
            put("createdAt", entry.createdAt)
        }.toString()
        try {
            val req = Request.Builder()
                .url("$CLOUD_INVITES_URL/$code.json")
                .put(payload.toRequestBody(aclJsonMedia))
                .header("Accept", "application/json")
                .build()
            NetworkClient.okHttpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    _invites.value = (listOf(entry) + _invites.value.filterNot { it.code == code }).sortedByDescending { it.createdAt }
                    Result.success(entry)
                } else {
                    Result.failure(IllegalStateException("Firebase HTTP ${resp.code}"))
                }
            }
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun deleteInviteLink(code: String): Result<String> = withContext(Dispatchers.IO) {
        val clean = code.trim().uppercase(Locale.US)
        try {
            val req = Request.Builder()
                .url("$CLOUD_INVITES_URL/$clean.json")
                .delete()
                .build()
            NetworkClient.okHttpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    _invites.value = _invites.value.filterNot { it.code == clean }
                    Result.success("Ссылка $clean удалена")
                } else {
                    Result.failure(IllegalStateException("Firebase HTTP ${resp.code}"))
                }
            }
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun redeemInviteCode(context: Context, rawCode: String): Result<InviteRedeemResult> = withContext(Dispatchers.IO) {
        val code = rawCode.trim().uppercase(Locale.US)
        if (code.length !in 6..12 || !code.all { it in 'A'..'Z' || it in '0'..'9' }) {
            return@withContext Result.failure(IllegalArgumentException("Некорректный код приглашения"))
        }
        try {
            kotlinx.coroutines.withTimeout(18_000L) {
            SocialFriendsManager.init(context.applicationContext)
            val getReq = Request.Builder()
                .url("$CLOUD_INVITES_URL/$code.json")
                .header("Accept", "application/json")
                .get()
                .build()
            val raw = NetworkClient.okHttpClient.newCall(getReq).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext Result.failure(IllegalStateException("Ошибка проверки ссылки (HTTP ${resp.code})"))
                resp.body?.string()?.trim().orEmpty()
            }
            if (raw.isBlank() || raw == "null" || !raw.startsWith("{")) {
                return@withContext Result.failure(IllegalStateException("Ссылка недействительна или уже удалена"))
            }
            val obj = JSONObject(raw)
            val maxUses = obj.optInt("maxUses", 1)
            val usedCount = obj.optInt("usedCount", 0)
            if (maxUses > 0 && usedCount >= maxUses) {
                return@withContext Result.failure(IllegalStateException("Лимит активаций этой ссылки исчерпан ($usedCount/$maxUses)"))
            }
            val badge = obj.optString("badge", "").trim()
            val colorHex = obj.optString("color", "").trim()
            val beta = obj.optBoolean("beta", false)
            if (badge.isEmpty() && !beta) {
                return@withContext Result.failure(IllegalStateException("В ссылке не заданы права доступа"))
            }
            if (YouTubeAuthManager.isLoggedIn() && YouTubeAuthManager.activeAccount.value?.handle.isNullOrBlank()) {
                try {
                    val info = YouTubeAccountApi.fetchAccountProfile()
                    if (info != null) {
                        YouTubeAuthManager.updateActiveAccountProfile(info.name, info.handle, info.avatarUrl, info.pageId)
                    }
                } catch (_: Throwable) {
                }
            }
            val acc = YouTubeAuthManager.activeAccount.value
            val fc = readLocalFriendCode()
            val realHandle = acc?.handle?.trim()?.takeIf { it.isNotBlank() && !it.contains("@gmail.", true) && !it.contains("@mail.", true) }
            val target = realHandle
                ?: acc?.name?.trim()?.takeIf { it.isNotBlank() }
                ?: fc.takeIf { it.length == 6 }?.let { "USR$it" }
                ?: return@withContext Result.failure(IllegalStateException("Сначала войди в аккаунт Google"))

            val saveRes = saveUserAclEntry(target, badge, colorHex, beta)
            if (saveRes.isFailure) {
                return@withContext Result.failure(saveRes.exceptionOrNull() ?: IllegalStateException("Не удалось сохранить права"))
            }
            val prevUsedBy = obj.optString("usedBy", "").trim()
            val nextUsedBy = if (prevUsedBy.isBlank()) target else "$prevUsedBy, $target".take(140)
            val patchObj = JSONObject().apply {
                put("usedCount", usedCount + 1)
                put("usedBy", nextUsedBy)
            }
            try {
                val patchReq = Request.Builder()
                    .url("$CLOUD_INVITES_URL/$code.json")
                    .patch(patchObj.toString().toRequestBody(aclJsonMedia))
                    .header("Accept", "application/json")
                    .build()
                NetworkClient.okHttpClient.newCall(patchReq).execute().close()
            } catch (_: Throwable) {
            }
            if (beta) {
                AppSettings.setBetaUpdatesEnabled(true)
                AppUpdater.onBetaChannelToggled(context.applicationContext, true)
            }
            val spec = if (badge.isNotBlank()) {
                if (colorHex.isNotBlank()) "custom:$badge|$colorHex" else "custom:$badge"
            } else ""
            NetworkClient.log("Инвайт $code активирован для $target (beta=$beta)")
            Result.success(InviteRedeemResult(code, spec, beta, target))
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

object CloudProfileManager {
    private const val DB_ROOMS_URL = "https://nothingtube-sync-default-rtdb.europe-west1.firebasedatabase.app/rooms"
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile private var activeRoomId: String? = null
    @Volatile private var activeHandle: String = ""
    @Volatile private var activeGoogleName: String = ""
    @Volatile private var activeAvatarUrl: String? = null
    @Volatile private var isApplyingCloud: Boolean = false
    @Volatile private var lastPushMs: Long = 0L
    @Volatile private var pushJob: Job? = null

    private val _syncStatus = MutableStateFlow("")
    val syncStatus: StateFlow<String> = _syncStatus.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    fun stableScopeId(handle: String?): String? {
        val norm = handle?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (norm.length < 2) return null
        return SecureStorage.sha256Hex("nt_profile_v1:$norm").take(18)
    }

    fun onLoggedOut() {
        activeRoomId = null
        activeHandle = ""
        activeGoogleName = ""
        activeAvatarUrl = null
        _syncStatus.value = ""
        _isSyncing.value = false
        WatchHistoryManager.setActiveAccountScope(null)
    }

    fun syncForGoogleAccountAsync(name: String, handle: String, avatarUrl: String?, force: Boolean = false) {
        val cleanName = name.trim()
        val cleanHandle = handle.trim()
        val cleanAvatar = avatarUrl?.trim()?.takeIf { it.startsWith("http") }
        val scopeHash = stableScopeId(cleanHandle)
        if (scopeHash == null) {
            if (cleanName.isNotBlank()) {
                WatchPartyManager.syncDefaultNickname(cleanName)
                SocialFriendsManager.updateProfileAppearance(cleanName, cleanAvatar)
            }
            return
        }
        val roomId = "NTP_$scopeHash"
        WatchHistoryManager.setActiveAccountScope("p_$scopeHash")
        if (!force && activeRoomId == roomId && _syncStatus.value.startsWith("Единый профиль")) {
            SocialFriendsManager.updateProfileAppearance(cleanName, cleanAvatar)
            return
        }
        activeRoomId = roomId
        activeHandle = cleanHandle
        activeGoogleName = cleanName
        activeAvatarUrl = cleanAvatar
        scope.launch {
            syncForRoomBlocking(roomId, cleanName, cleanHandle, cleanAvatar)
        }
    }

    fun pushCurrentProfileAsync(force: Boolean = false) {
        if (isApplyingCloud) return
        val roomId = activeRoomId ?: return
        val now = System.currentTimeMillis()
        if (!force && now - lastPushMs < 15_000L) {
            if (pushJob?.isActive == true) return
            pushJob = scope.launch {
                delay(15_000L)
                val curRoom = activeRoomId ?: return@launch
                if (!isApplyingCloud) {
                    pushCurrentProfileBlocking(curRoom, activeGoogleName, activeHandle, activeAvatarUrl)
                }
            }
            return
        }
        pushJob?.cancel()
        scope.launch {
            pushCurrentProfileBlocking(roomId, activeGoogleName, activeHandle, activeAvatarUrl)
        }
    }

    private suspend fun syncForRoomBlocking(roomId: String, name: String, handle: String, avatarUrl: String?) {
        _isSyncing.value = true
        _syncStatus.value = "Синхронизация профиля…"
        try {
            val req = Request.Builder()
                .url("$DB_ROOMS_URL/$roomId.json")
                .header("Accept", "application/json")
                .get()
                .build()
            val raw = NetworkClient.okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
                resp.body?.string()?.trim().orEmpty()
            }
            if (raw.startsWith("{")) {
                val obj = JSONObject(raw)
                val fc = obj.optString("fc", "").trim().uppercase(Locale.US)
                val cid = obj.optString("cid", "").trim()
                val cloudName = obj.optString("name", "").trim().ifBlank { name }
                val cloudAvatar = avatarUrl ?: obj.optString("avatar", "").trim().takeIf { it.startsWith("http") }
                isApplyingCloud = true
                try {
                    WatchPartyManager.adoptUnifiedIdentity(cid, cloudName.ifBlank { name })
                    SocialFriendsManager.adoptUnifiedIdentity(
                        cloudCode = fc,
                        displayName = cloudName.ifBlank { name },
                        avatarUrl = cloudAvatar,
                        cloudFriends = obj.optJSONArray("friends"),
                        cloudDmRead = obj.optJSONObject("dmRead"),
                        linkedDev = obj.optString("linkedDev", "")
                    )
                    UsageStatsManager.mergeFromCloud(obj.optJSONObject("stats"))
                    obj.optJSONArray("watchLater")?.let { UserLibraryManager.importWatchLaterJson(it) }
                    obj.optJSONArray("liked")?.let { UserLibraryManager.importLikedJson(it) }
                } finally {
                    isApplyingCloud = false
                }
                DevModeManager.syncUserAclAsync()
                SocialFriendsManager.refreshNow()
                SocialFriendsManager.refreshAllDmPreviews()
                _syncStatus.value = "Единый профиль восстановлен"
                NetworkClient.log("Профиль восстановлен из облака ($fc)")
                pushCurrentProfileBlocking(roomId, name, handle, cloudAvatar)
            } else {
                WatchPartyManager.syncDefaultNickname(name)
                SocialFriendsManager.updateProfileAppearance(name, avatarUrl)
                pushCurrentProfileBlocking(roomId, name, handle, avatarUrl)
                _syncStatus.value = "Единый профиль сохранён"
                NetworkClient.log("Создан единый облачный профиль (${SocialFriendsManager.myFriendCode.value})")
            }
        } catch (t: Throwable) {
            NetworkClient.log("Облачный профиль: ${t.javaClass.simpleName}")
            if (name.isNotBlank()) {
                WatchPartyManager.syncDefaultNickname(name)
                SocialFriendsManager.updateProfileAppearance(name, avatarUrl)
            }
            _syncStatus.value = "Google подключён"
        } finally {
            _isSyncing.value = false
        }
    }

    private fun capJsonArray(src: JSONArray, max: Int): JSONArray {
        if (src.length() <= max) return src
        val out = JSONArray()
        for (i in 0 until max) out.put(src.get(i))
        return out
    }

    private fun pushCurrentProfileBlocking(roomId: String, name: String, handle: String, avatarUrl: String?) {
        val fc = SocialFriendsManager.myFriendCode.value.trim().uppercase(Locale.US)
        if (fc.length != 6) return
        try {
            val displayNick = WatchPartyManager.nickname.value.takeIf { !it.startsWith("Зритель ") } ?: name.ifBlank { WatchPartyManager.nickname.value }
            val body = JSONObject().apply {
                put("fc", fc)
                put("cid", WatchPartyManager.getClientId())
                put("name", displayNick.take(40))
                put("handle", handle.take(64))
                put("avatar", avatarUrl.orEmpty().take(320))
                put("linkedDev", SocialFriendsManager.linkedDeviceCode.value)
                put("friends", SocialFriendsManager.exportFriendsJson())
                put("dmRead", SocialFriendsManager.exportDmReadJson())
                put("stats", UsageStatsManager.exportToJson())
                put("watchLater", capJsonArray(UserLibraryManager.exportWatchLaterJson(), 80))
                put("liked", capJsonArray(UserLibraryManager.exportLikedJson(), 80))
                put("ts", System.currentTimeMillis())
            }
            val req = Request.Builder()
                .url("$DB_ROOMS_URL/$roomId.json")
                .put(body.toString().toRequestBody(JSON_MEDIA))
                .header("Accept", "application/json")
                .build()
            NetworkClient.okHttpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    lastPushMs = System.currentTimeMillis()
                }
            }
        } catch (_: Throwable) {
        }
    }
}

data class BroadcastAnnouncement(
    val id: String,
    val title: String,
    val body: String,
    val kind: String = "info",
    val updatedAt: Long = 0L
)

object BroadcastManager {
    private const val PREFS_NAME = "nothingtube_session_v1"
    private const val KEY_DISMISSED_ID = "dismissed_broadcast_id"
    private const val CLOUD_URL = "https://nothingtube-sync-default-rtdb.europe-west1.firebasedatabase.app/rooms/NT_BROADCAST.json"
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile private var prefs: SharedPreferences? = null
    @Volatile private var dismissedId: String = ""

    private val _rawBanner = MutableStateFlow<BroadcastAnnouncement?>(null)
    val rawBanner: StateFlow<BroadcastAnnouncement?> = _rawBanner.asStateFlow()

    private val _activeBanner = MutableStateFlow<BroadcastAnnouncement?>(null)
    val activeBanner: StateFlow<BroadcastAnnouncement?> = _activeBanner.asStateFlow()

    fun init(context: Context) {
        if (prefs == null) {
            val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs = sp
            dismissedId = sp.getString(KEY_DISMISSED_ID, "").orEmpty()
        }
        syncAsync()
    }

    fun syncAsync() {
        scope.launch {
            try {
                val req = Request.Builder()
                    .url(CLOUD_URL)
                    .header("Accept", "application/json")
                    .get()
                    .build()
                NetworkClient.okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val raw = resp.body?.string()?.trim().orEmpty()
                    if (raw.isBlank() || raw == "null" || !raw.startsWith("{")) {
                        _rawBanner.value = null
                        _activeBanner.value = null
                        return@use
                    }
                    val o = JSONObject(raw)
                    val id = o.optString("id", "").trim()
                    val body = o.optString("body", "").trim()
                    if (id.isBlank() || body.isBlank()) {
                        _rawBanner.value = null
                        _activeBanner.value = null
                        return@use
                    }
                    val item = BroadcastAnnouncement(
                        id = id,
                        title = o.optString("title", "Объявление").trim().ifBlank { "Объявление" },
                        body = body,
                        kind = o.optString("kind", "info").trim().ifBlank { "info" },
                        updatedAt = o.optLong("ts", 0L)
                    )
                    _rawBanner.value = item
                    _activeBanner.value = if (item.id == dismissedId) null else item
                }
            } catch (_: Throwable) {
            }
        }
    }

    fun dismissLocally(context: Context) {
        val cur = _activeBanner.value ?: return
        dismissedId = cur.id
        _activeBanner.value = null
        try {
            val sp = prefs ?: context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).also { prefs = it }
            sp.edit().putString(KEY_DISMISSED_ID, cur.id).apply()
        } catch (_: Throwable) {
        }
    }

    suspend fun publish(title: String, body: String, kind: String): Result<String> = withContext(Dispatchers.IO) {
        val cleanBody = body.trim().take(260)
        if (cleanBody.length < 2) {
            return@withContext Result.failure(IllegalArgumentException("Введи текст объявления"))
        }
        val cleanTitle = title.trim().take(60).ifBlank { "NothingTube" }
        val cleanKind = if (kind in listOf("info", "update", "warn")) kind else "info"
        val ts = System.currentTimeMillis()
        val id = "bc_$ts"
        val payload = JSONObject().apply {
            put("id", id)
            put("title", cleanTitle)
            put("body", cleanBody)
            put("kind", cleanKind)
            put("ts", ts)
        }.toString()
        try {
            val req = Request.Builder()
                .url(CLOUD_URL)
                .put(payload.toRequestBody(JSON_MEDIA))
                .header("Accept", "application/json")
                .build()
            NetworkClient.okHttpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val item = BroadcastAnnouncement(id, cleanTitle, cleanBody, cleanKind, ts)
                    _rawBanner.value = item
                    _activeBanner.value = item
                    Result.success("Объявление опубликовано для всех")
                } else {
                    Result.failure(IllegalStateException("Firebase HTTP ${resp.code}"))
                }
            }
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun clearRemote(): Result<String> = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder().url(CLOUD_URL).delete().build()
            NetworkClient.okHttpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    _rawBanner.value = null
                    _activeBanner.value = null
                    Result.success("Объявление снято")
                } else {
                    Result.failure(IllegalStateException("Firebase HTTP ${resp.code}"))
                }
            }
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }
}
