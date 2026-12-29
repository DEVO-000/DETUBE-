package com.nothingtube.app.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.util.Collections
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class FriendEntry(
    val code: String,
    val name: String,
    val addedAtMs: Long = 0L,
    val isOnline: Boolean = false,
    val currentRoomCode: String = "",
    val currentVideoTitle: String = "",
    val lastSeenMs: Long = 0L,
    val avatarUrl: String? = null
)

data class FriendRequestEntry(
    val fromCode: String,
    val fromName: String,
    val createdAtMs: Long
)

data class DirectMessage(
    val id: String,
    val senderCode: String,
    val senderName: String,
    val text: String,
    val videoId: String = "",
    val videoUrl: String = "",
    val videoTitle: String = "",
    val videoChannel: String = "",
    val videoThumb: String = "",
    val timestampMs: Long = 0L
) {
    fun toVideoCard(): VideoCardItem? {
        if (videoId.length != 11) return null
        val safeUrl = videoUrl.ifBlank { "https://www.youtube.com/watch?v=$videoId" }
        return VideoCardItem(
            id = safeUrl,
            url = safeUrl,
            title = videoTitle.ifBlank { "Видео от $senderName" },
            channel = videoChannel.ifBlank { "YouTube" },
            avatarUrl = null,
            thumbnailUrl = videoThumb.ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" },
            durationText = "",
            metaText = "ОТ ДРУГА • $senderName",
            isLive = false
        )
    }
}

typealias DmThreadMap = Map<String, List<DirectMessage>>
typealias DmReadTsMap = Map<String, Long>

data class DeviceHandoffEntry(
    val fromCode: String,
    val deviceName: String,
    val videoId: String,
    val videoUrl: String,
    val title: String,
    val channel: String,
    val thumbnailUrl: String,
    val positionSec: Float,
    val updatedAtMs: Long
) {
    fun toVideoCard(): VideoCardItem {
        val safeUrl = videoUrl.ifBlank { "https://www.youtube.com/watch?v=$videoId" }
        return VideoCardItem(
            id = safeUrl,
            url = safeUrl,
            title = title.ifBlank { "Видео YouTube" },
            channel = channel.ifBlank { "YouTube" },
            avatarUrl = null,
            thumbnailUrl = thumbnailUrl.ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" },
            durationText = "",
            metaText = "С УСТРОЙСТВА • $deviceName",
            isLive = false
        )
    }
}

data class WatchInvite(
    val id: String,
    val fromCode: String,
    val fromName: String,
    val roomCode: String,
    val videoId: String,
    val videoUrl: String,
    val title: String,
    val channel: String,
    val thumbnailUrl: String,
    val createdAtMs: Long
) {
    fun toVideoCard(): VideoCardItem {
        val safeUrl = videoUrl.ifBlank { "https://www.youtube.com/watch?v=$videoId" }
        return VideoCardItem(
            id = safeUrl,
            url = safeUrl,
            title = title.ifBlank { "Совместный просмотр" },
            channel = channel.ifBlank { "YouTube" },
            avatarUrl = null,
            thumbnailUrl = thumbnailUrl.ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" },
            durationText = "",
            metaText = "ПРИГЛАШЕНИЕ • $roomCode",
            isLive = false
        )
    }
}

object SocialFriendsManager {
    private const val DB_BASE_URL = "https://nothingtube-sync-default-rtdb.europe-west1.firebasedatabase.app"
    private const val PREFS_NAME = "nothingtube_friends_v1"
    private const val KEY_MY_CODE = "my_friend_code"
    private const val KEY_FRIENDS_JSON = "friends_list_json"
    private const val KEY_DM_READ_TS = "dm_read_ts_json"
    private const val KEY_LINKED_DEVICE_CODE = "linked_device_code"
    private const val KEY_HANDOFF_SHARING = "handoff_sharing_enabled"
    private const val KEY_DM_CACHE_JSON = "dm_cache_json"
    private const val KEY_MY_AVATAR = "my_avatar_url"
    private const val KEY_FRIEND_ALIASES = "friend_aliases_json"
    private const val CODE_ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    private val strictFriendCodeRegex = Regex("^[A-Z0-9]{6}$")
    private val strictFirebaseKeyRegex = Regex("^[a-zA-Z0-9_-]{1,64}$")
    private val strictVideoIdRegex = Regex("^[a-zA-Z0-9_-]{11}$")
    private fun safeYoutubeUrl(vid: String): String = "https://www.youtube.com/watch?v=$vid"
    private fun safeThumbUrl(vid: String): String = "https://i.ytimg.com/vi/$vid/hqdefault.jpg"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val random = SecureRandom()
    private val dismissedInviteIds = Collections.synchronizedSet(HashSet<String>())
    private val lastDmRoomRaw = ConcurrentHashMap<String, String>()
    private val lastPushedReadMsgTs = ConcurrentHashMap<String, Long>()
    private val friendAliases = ConcurrentHashMap<String, String>()

    @Volatile private var prefs: SharedPreferences? = null
    @Volatile private var isForeground: Boolean = false
    @Volatile private var pollJob: Job? = null
    @Volatile private var lastPresencePushMs: Long = 0L
    @Volatile private var lastFriendsStatusMs: Long = 0L
    @Volatile private var lastMailboxRaw: String = ""
    @Volatile private var lastHandoffPushMs: Long = 0L

    private val _myFriendCode = MutableStateFlow("")
    val myFriendCode: StateFlow<String> = _myFriendCode.asStateFlow()

    private val _myAvatarUrl = MutableStateFlow<String?>(null)
    val myAvatarUrl: StateFlow<String?> = _myAvatarUrl.asStateFlow()

    private val _friends = MutableStateFlow<List<FriendEntry>>(emptyList())
    val friends: StateFlow<List<FriendEntry>> = _friends.asStateFlow()

    private val _incomingRequests = MutableStateFlow<List<FriendRequestEntry>>(emptyList())
    val incomingRequests: StateFlow<List<FriendRequestEntry>> = _incomingRequests.asStateFlow()

    private val _incomingInvites = MutableStateFlow<List<WatchInvite>>(emptyList())
    val incomingInvites: StateFlow<List<WatchInvite>> = _incomingInvites.asStateFlow()

    private val _dmMessages = MutableStateFlow<DmThreadMap>(emptyMap())
    val dmMessages: StateFlow<DmThreadMap> = _dmMessages.asStateFlow()

    private val _dmReadTs = MutableStateFlow<DmReadTsMap>(emptyMap())
    val dmReadTs: StateFlow<DmReadTsMap> = _dmReadTs.asStateFlow()

    private val _peerDmReadTs = MutableStateFlow<DmReadTsMap>(emptyMap())
    val peerDmReadTs: StateFlow<DmReadTsMap> = _peerDmReadTs.asStateFlow()

    private val _unreadDmFriendsCount = MutableStateFlow(0)
    val unreadDmFriendsCount: StateFlow<Int> = _unreadDmFriendsCount.asStateFlow()

    private val _linkedDeviceCode = MutableStateFlow("")
    val linkedDeviceCode: StateFlow<String> = _linkedDeviceCode.asStateFlow()

    private val _remoteHandoff = MutableStateFlow<DeviceHandoffEntry?>(null)
    val remoteHandoff: StateFlow<DeviceHandoffEntry?> = _remoteHandoff.asStateFlow()

    private val _handoffSharingEnabled = MutableStateFlow(false)
    val handoffSharingEnabled: StateFlow<Boolean> = _handoffSharingEnabled.asStateFlow()

    fun setHandoffSharingEnabled(enabled: Boolean) {
        _handoffSharingEnabled.value = enabled
        prefs?.edit()?.putBoolean(KEY_HANDOFF_SHARING, enabled)?.apply()
    }

    fun pushHandoffState(video: VideoCardItem, positionSec: Float, force: Boolean = false) {
        if (!force && !_handoffSharingEnabled.value && _linkedDeviceCode.value.length != 6) return
        val myCode = _myFriendCode.value
        if (myCode.length != 6 || video.url.startsWith("file://")) return
        val vid = InnerTubeFallback.extractVideoId(video.url) ?: return
        val now = System.currentTimeMillis()
        if (!force && now - lastHandoffPushMs < 12_000L) return
        lastHandoffPushMs = now
        scope.launch {
            try {
                val devName = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}".trim().take(40)
                val body = JSONObject().apply {
                    put("deviceName", devName)
                    put("videoId", vid)
                    put("videoUrl", "https://www.youtube.com/watch?v=$vid")
                    put("title", video.title.take(120))
                    put("channel", video.channel.take(70))
                    put("thumbnailUrl", video.thumbnailUrl ?: "https://i.ytimg.com/vi/$vid/hqdefault.jpg")
                    put("positionSec", positionSec.coerceAtLeast(0f).toDouble())
                    put("updatedAtMs", JSONObject().put(".sv", "timestamp"))
                }
                executeJson("PUT", "$DB_BASE_URL/rooms/USR$myCode/handoff.json", body)
            } catch (_: Throwable) {
            }
        }
    }

    suspend fun fetchHandoffFromCode(rawCode: String): Result<DeviceHandoffEntry> = withContext(Dispatchers.IO) {
        val code = extractFriendCode(rawCode)
            ?: return@withContext Result.failure(IllegalArgumentException("Код устройства должен содержать 6 символов"))
        try {
            val req = Request.Builder()
                .url("$DB_BASE_URL/rooms/USR$code/handoff.json")
                .header("Accept", "application/json")
                .get()
                .build()
            apiClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext Result.failure(IllegalStateException("HTTP ${resp.code}"))
                val raw = resp.body?.string()?.trim().orEmpty()
                if (raw.isBlank() || raw == "null" || !raw.startsWith("{")) {
                    return@withContext Result.failure(IllegalStateException("На устройстве $code пока нет сохранённого видео"))
                }
                val o = JSONObject(raw)
                val vid = o.optString("videoId", "").trim()
                if (!strictVideoIdRegex.matches(vid)) {
                    return@withContext Result.failure(IllegalStateException("Видео не найдено"))
                }
                val entry = DeviceHandoffEntry(
                    fromCode = code,
                    deviceName = o.optString("deviceName", "Устройство $code").ifBlank { "Устройство $code" },
                    videoId = vid,
                    videoUrl = safeYoutubeUrl(vid),
                    title = o.optString("title", "Видео YouTube"),
                    channel = o.optString("channel", "YouTube"),
                    thumbnailUrl = safeThumbUrl(vid),
                    positionSec = o.optDouble("positionSec", 0.0).toFloat().coerceAtLeast(0f),
                    updatedAtMs = o.optLong("updatedAtMs", 0L)
                )
                _linkedDeviceCode.value = code
                _handoffSharingEnabled.value = true
                prefs?.edit()?.putString(KEY_LINKED_DEVICE_CODE, code)?.putBoolean(KEY_HANDOFF_SHARING, true)?.apply()
                _remoteHandoff.value = entry
                Result.success(entry)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private val apiClient: OkHttpClient by lazy {
        NetworkClient.okHttpClient.newBuilder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .callTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    private fun recomputeUnreadCount() {
        val myCode = _myFriendCode.value
        val reads = _dmReadTs.value
        var count = 0
        for ((friendCode, msgs) in _dmMessages.value) {
            val last = msgs.lastOrNull() ?: continue
            val seenAt = reads[friendCode] ?: 0L
            if (last.senderCode != myCode && last.timestampMs > seenAt) {
                count++
            }
        }
        _unreadDmFriendsCount.value = count
    }

    fun markDmRead(friendCode: String) {
        val clean = friendCode.trim().uppercase(Locale.US)
        val myCode = _myFriendCode.value
        if (clean.length != 6 || myCode.length != 6) return
        val latestMsgTs = _dmMessages.value[clean]?.lastOrNull()?.timestampMs ?: 0L
        val target = maxOf(_dmReadTs.value[clean] ?: 0L, latestMsgTs, WatchPartyManager.estimatedServerNowMs())
        val next = _dmReadTs.value.toMutableMap()
        next[clean] = target
        _dmReadTs.value = next
        val obj = JSONObject()
        for ((k, v) in next) obj.put(k, v)
        prefs?.edit()?.putString(KEY_DM_READ_TS, obj.toString())?.apply()
        recomputeUnreadCount()
        CloudProfileManager.pushCurrentProfileAsync()

        val prevPushed = lastPushedReadMsgTs[clean] ?: -1L
        if (prevPushed < 0L || latestMsgTs > prevPushed) {
            lastPushedReadMsgTs[clean] = maxOf(latestMsgTs, 1L)
            val roomId = dmRoomId(clean)
            scope.launch {
                try {
                    val body = JSONObject().put("ts", JSONObject().put(".sv", "timestamp"))
                    executeJson("PUT", "$DB_BASE_URL/rooms/$roomId/readBy/$myCode.json", body)
                } catch (_: Throwable) {
                }
            }
        }
    }

    fun isFriendUnread(friendCode: String): Boolean {
        val clean = friendCode.trim().uppercase(Locale.US)
        val last = _dmMessages.value[clean]?.lastOrNull() ?: return false
        val seen = _dmReadTs.value[clean] ?: 0L
        return last.senderCode != _myFriendCode.value && last.timestampMs > seen
    }

    suspend fun refreshAllDmPreviews() = coroutineScope {
        val cur = _friends.value.take(15)
        if (cur.isEmpty()) return@coroutineScope
        cur.map { f ->
            async(Dispatchers.IO) {
                try { fetchDirectMessages(f.code) } catch (_: Throwable) {}
            }
        }.awaitAll()
        recomputeUnreadCount()
    }

    fun init(context: Context) {
        if (prefs != null) return
        synchronized(this) {
            if (prefs != null) return
            val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs = sp
            var savedCode = sp.getString(KEY_MY_CODE, null)?.trim().orEmpty()
            if (savedCode.length != 6) {
                savedCode = generateCode(6)
                sp.edit().putString(KEY_MY_CODE, savedCode).apply()
            }
            _myFriendCode.value = savedCode
            _myAvatarUrl.value = sp.getString(KEY_MY_AVATAR, null)?.takeIf { it.startsWith("http") }
            val savedLinked = sp.getString(KEY_LINKED_DEVICE_CODE, "") ?: ""
            _linkedDeviceCode.value = savedLinked
            _handoffSharingEnabled.value = sp.getBoolean(KEY_HANDOFF_SHARING, savedLinked.length == 6)
            val rawAliases = sp.getString(KEY_FRIEND_ALIASES, null)
            if (!rawAliases.isNullOrBlank() && rawAliases.startsWith("{")) {
                try {
                    val ao = JSONObject(rawAliases)
                    val ks = ao.keys()
                    while (ks.hasNext()) {
                        val k = ks.next().uppercase(Locale.US)
                        val v = ao.optString(k, "").trim()
                        if (k.length == 6 && v.isNotBlank()) friendAliases[k] = v
                    }
                } catch (_: Throwable) {
                }
            }
            _friends.value = decodeFriends(sp.getString(KEY_FRIENDS_JSON, null))
            val rawRead = sp.getString(KEY_DM_READ_TS, null)
            if (!rawRead.isNullOrBlank()) {
                try {
                    val obj = JSONObject(rawRead)
                    val m = LinkedHashMap<String, Long>()
                    val ks = obj.keys()
                    while (ks.hasNext()) {
                        val k = ks.next()
                        m[k] = obj.optLong(k, 0L)
                    }
                    _dmReadTs.value = m
                } catch (_: Throwable) {
                }
            }
            val cachedDm = decodeDmCache(sp.getString(KEY_DM_CACHE_JSON, null))
            if (cachedDm.isNotEmpty()) {
                _dmMessages.value = cachedDm
                recomputeUnreadCount()
            }
        }
        onAppForeground()
    }

    fun onAppForeground() {
        if (prefs == null) return
        isForeground = true
        startPolling()
    }

    fun onAppBackground() {
        isForeground = false
        pollJob?.cancel()
        pollJob = null
    }

    fun onProfileOrRoomChanged() {
        if (prefs == null) return
        scope.launch {
            try {
                pushMyProfile()
            } catch (_: Throwable) {
            }
        }
    }

    fun refreshNow() {
        if (prefs == null) return
        scope.launch {
            try {
                pushMyProfile()
                pollMyMailbox()
                refreshFriendsPresence()
            } catch (_: Throwable) {
            }
        }
    }

    fun extractFriendCode(raw: String): String? {
        val cleaned = raw.trim().uppercase(Locale.US).replace(Regex("[^A-Z0-9]"), "")
        val normalized = when {
            cleaned.startsWith("USR") && cleaned.length == 9 -> cleaned.drop(3)
            cleaned.startsWith("NT") && cleaned.length == 8 -> cleaned.drop(2)
            else -> cleaned
        }
        return if (normalized.length == 6) normalized else null
    }

    private fun dmRoomId(friendCode: String): String {
        val a = _myFriendCode.value.uppercase(Locale.US)
        val b = friendCode.uppercase(Locale.US)
        val first = minOf(a, b)
        val second = maxOf(a, b)
        return "DM_${first}_${second}"
    }

    suspend fun fetchDirectMessages(friendCode: String): List<DirectMessage> = withContext(Dispatchers.IO) {
        val cleanCode = friendCode.trim().uppercase(Locale.US)
        if (cleanCode.length != 6 || _myFriendCode.value.length != 6) return@withContext emptyList()
        val roomId = dmRoomId(cleanCode)
        try {
            val req = Request.Builder()
                .url("$DB_BASE_URL/rooms/$roomId.json")
                .header("Accept", "application/json")
                .get()
                .build()
            val raw = apiClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext _dmMessages.value[cleanCode].orEmpty()
                resp.body?.string()?.trim().orEmpty()
            }
            if (raw.isNotEmpty() && raw == lastDmRoomRaw[cleanCode]) {
                return@withContext _dmMessages.value[cleanCode].orEmpty()
            }
            if (raw.isBlank() || raw == "null" || !raw.startsWith("{")) {
                lastDmRoomRaw[cleanCode] = raw
                if (_dmMessages.value[cleanCode] != null) {
                    val map = _dmMessages.value.toMutableMap()
                    map[cleanCode] = emptyList()
                    _dmMessages.value = map
                }
                return@withContext emptyList()
            }
            lastDmRoomRaw[cleanCode] = raw
            val roomRoot = JSONObject(raw)
            val peerTs = roomRoot.optJSONObject("readBy")
                ?.optJSONObject(cleanCode)
                ?.optLong("ts", 0L) ?: 0L
            if (peerTs > 0L && _peerDmReadTs.value[cleanCode] != peerTs) {
                val pMap = _peerDmReadTs.value.toMutableMap()
                pMap[cleanCode] = peerTs
                _peerDmReadTs.value = pMap
            }

            val msgsObj = roomRoot.optJSONObject("messages")
            if (msgsObj == null) {
                val map = _dmMessages.value.toMutableMap()
                map[cleanCode] = emptyList()
                _dmMessages.value = map
                recomputeUnreadCount()
                return@withContext emptyList()
            }
            val out = ArrayList<DirectMessage>()
            val keys = msgsObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val o = msgsObj.optJSONObject(k) ?: continue
                val txt = o.optString("text", "").trim()
                val rawVid = o.optString("videoId", "").trim()
                val vid = if (strictVideoIdRegex.matches(rawVid)) rawVid else ""
                if (txt.isBlank() && vid.isEmpty()) continue
                out.add(
                    DirectMessage(
                        id = k,
                        senderCode = o.optString("senderCode", ""),
                        senderName = o.optString("senderName", "Друг").ifBlank { "Друг" },
                        text = txt,
                        videoId = vid,
                        videoUrl = if (vid.isNotEmpty()) safeYoutubeUrl(vid) else "",
                        videoTitle = o.optString("videoTitle", ""),
                        videoChannel = o.optString("videoChannel", ""),
                        videoThumb = if (vid.isNotEmpty()) safeThumbUrl(vid) else "",
                        timestampMs = o.optLong("ts", 0L)
                    )
                )
            }
            val sorted = out.sortedBy { it.timestampMs }.takeLast(80)
            val map = _dmMessages.value.toMutableMap()
            map[cleanCode] = sorted
            _dmMessages.value = map
            persistDmCache(map)
            recomputeUnreadCount()
            sorted
        } catch (_: Throwable) {
            _dmMessages.value[cleanCode].orEmpty()
        }
    }

    suspend fun sendDirectMessage(
        friendCode: String,
        text: String,
        video: VideoCardItem? = null
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanCode = friendCode.trim().uppercase(Locale.US)
        val myCode = _myFriendCode.value
        val cleanText = text.trim().take(240)
        val vid = video?.url?.let { InnerTubeFallback.extractVideoId(it) }.orEmpty()
        if (cleanCode.length != 6 || myCode.length != 6) {
            return@withContext Result.failure(IllegalArgumentException("Некорректный код друга"))
        }
        if (cleanText.isBlank() && vid.length != 11) {
            return@withContext Result.failure(IllegalArgumentException("Пустое сообщение"))
        }
        val roomId = dmRoomId(cleanCode)
        val nowMs = WatchPartyManager.estimatedServerNowMs()
        val msgId = "dm_${nowMs}_${generateCode(4)}"
        val localMsg = DirectMessage(
            id = msgId,
            senderCode = myCode,
            senderName = WatchPartyManager.nickname.value,
            text = cleanText,
            videoId = vid,
            videoUrl = if (vid.length == 11) "https://www.youtube.com/watch?v=$vid" else "",
            videoTitle = video?.title?.take(120).orEmpty(),
            videoChannel = video?.channel?.take(70).orEmpty(),
            videoThumb = if (vid.length == 11) (video?.thumbnailUrl ?: "https://i.ytimg.com/vi/$vid/hqdefault.jpg") else "",
            timestampMs = nowMs
        )
        val curMap = _dmMessages.value.toMutableMap()
        curMap[cleanCode] = (curMap[cleanCode].orEmpty() + localMsg).sortedBy { it.timestampMs }.takeLast(80)
        _dmMessages.value = curMap
        persistDmCache(curMap)
        lastDmRoomRaw.remove(cleanCode)
        try {
            val body = JSONObject().apply {
                put("senderCode", myCode)
                put("senderName", WatchPartyManager.nickname.value)
                put("text", cleanText)
                if (vid.length == 11) {
                    put("videoId", vid)
                    put("videoUrl", "https://www.youtube.com/watch?v=$vid")
                    put("videoTitle", video?.title?.take(120).orEmpty())
                    put("videoChannel", video?.channel?.take(70).orEmpty())
                    put("videoThumb", video?.thumbnailUrl ?: "https://i.ytimg.com/vi/$vid/hqdefault.jpg")
                }
                put("ts", JSONObject().put(".sv", "timestamp"))
            }
            executeJson("PUT", "$DB_BASE_URL/rooms/$roomId/messages/$msgId.json", body)
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun addFriendByCode(rawCode: String): Result<FriendEntry> = withContext(Dispatchers.IO) {
        val code = extractFriendCode(rawCode)
            ?: return@withContext Result.failure(IllegalArgumentException("Код друга должен состоять из 6 букв и цифр"))
        val myCode = _myFriendCode.value
        if (code == myCode) {
            return@withContext Result.failure(IllegalArgumentException("Это твой собственный код друга"))
        }
        var friendName = "Друг $code"
        var friendAvatar: String? = null
        var isOnline = false
        var roomCode = ""
        var videoTitle = ""
        var lastSeen = 0L
        try {
            val prof = fetchUserProfile(code)
            if (prof != null) {
                friendName = prof.optString("name", "").trim().ifBlank { friendName }
                friendAvatar = prof.optString("avatarUrl", "").trim().takeIf { it.startsWith("http") }
                lastSeen = prof.optLong("lastSeenMs", 0L)
                val nowSrv = WatchPartyManager.estimatedServerNowMs()
                isOnline = lastSeen > 0L && kotlin.math.abs(nowSrv - lastSeen) < 95_000L
                if (isOnline) {
                    roomCode = prof.optString("roomCode", "").trim()
                    videoTitle = prof.optString("videoTitle", "").trim()
                }
            }
        } catch (_: Throwable) {
        }

        val entry = FriendEntry(
            code = code,
            name = friendName,
            addedAtMs = System.currentTimeMillis(),
            isOnline = isOnline,
            currentRoomCode = roomCode,
            currentVideoTitle = videoTitle,
            lastSeenMs = lastSeen,
            avatarUrl = friendAvatar
        )
        upsertLocalFriend(entry)

        try {
            val reqBody = JSONObject().apply {
                put("fromCode", myCode)
                put("fromName", WatchPartyManager.nickname.value)
                put("createdAtMs", JSONObject().put(".sv", "timestamp"))
            }
            executeJson("PUT", "$DB_BASE_URL/rooms/USR$code/friendReqs/$myCode.json", reqBody)
        } catch (_: Throwable) {
        }
        NetworkClient.log("Друзья: добавлен $friendName ($code)")
        Result.success(entry)
    }

    fun acceptFriendRequest(req: FriendRequestEntry) {
        val safeFrom = req.fromCode.trim().uppercase(Locale.US)
        if (!strictFriendCodeRegex.matches(safeFrom)) return
        scope.launch {
            val entry = FriendEntry(
                code = safeFrom,
                name = req.fromName,
                addedAtMs = System.currentTimeMillis(),
                isOnline = true,
                lastSeenMs = WatchPartyManager.estimatedServerNowMs()
            )
            upsertLocalFriend(entry)
            _incomingRequests.value = _incomingRequests.value.filterNot { it.fromCode == safeFrom }
            lastMailboxRaw = ""
            try {
                deletePath("/rooms/USR${_myFriendCode.value}/friendReqs/$safeFrom.json")
                refreshFriendsPresence()
            } catch (_: Throwable) {
            }
        }
    }

    fun declineFriendRequest(fromCode: String) {
        val safeFrom = fromCode.trim().uppercase(Locale.US)
        if (!strictFriendCodeRegex.matches(safeFrom)) return
        _incomingRequests.value = _incomingRequests.value.filterNot { it.fromCode == safeFrom }
        lastMailboxRaw = ""
        scope.launch {
            try {
                deletePath("/rooms/USR${_myFriendCode.value}/friendReqs/$safeFrom.json")
            } catch (_: Throwable) {
            }
        }
    }

    fun renameFriend(code: String, customName: String) {
        val cleanCode = code.trim().uppercase(Locale.US)
        if (cleanCode.length != 6) return
        val cleanName = customName.trim().take(24)
        if (cleanName.isBlank()) {
            friendAliases.remove(cleanCode)
        } else {
            friendAliases[cleanCode] = cleanName
        }
        try {
            val obj = JSONObject()
            for ((k, v) in friendAliases) obj.put(k, v)
            prefs?.edit()?.putString(KEY_FRIEND_ALIASES, obj.toString())?.apply()
        } catch (_: Throwable) {
        }
        val updated = _friends.value.map { f ->
            if (f.code == cleanCode) f.copy(name = cleanName.ifBlank { "Друг $cleanCode" }) else f
        }
        _friends.value = updated
        persistFriends(updated)
    }

    fun getFriendAlias(code: String): String = friendAliases[code.trim().uppercase(Locale.US)].orEmpty()

    fun removeFriend(code: String) {
        friendAliases.remove(code.trim().uppercase(Locale.US))
        val updated = _friends.value.filterNot { it.code == code }
        _friends.value = updated
        persistFriends(updated)
        CloudProfileManager.pushCurrentProfileAsync()
    }

    suspend fun sendWatchInvite(
        friend: FriendEntry,
        currentVideo: VideoCardItem?,
        currentSec: Float,
        isPlaying: Boolean,
        playbackRate: Float
    ): Result<String> = withContext(Dispatchers.IO) {
        val myCode = _myFriendCode.value
        var wp = WatchPartyManager.state.value
        if (!wp.isActive) {
            if (currentVideo == null || currentVideo.url.startsWith("file://")) {
                return@withContext Result.failure(IllegalStateException("Сначала открой любое видео на YouTube"))
            }
            val created = WatchPartyManager.createRoom(currentVideo, currentSec, isPlaying, playbackRate)
            if (created.isFailure) {
                return@withContext Result.failure(created.exceptionOrNull() ?: IllegalStateException("Не удалось создать комнату"))
            }
            wp = WatchPartyManager.state.value
        }
        val vid = wp.videoId.ifBlank { currentVideo?.url?.let { InnerTubeFallback.extractVideoId(it) }.orEmpty() }
        if (wp.roomCode.isBlank() || vid.length != 11) {
            return@withContext Result.failure(IllegalStateException("Нет активного видео для приглашения"))
        }
        try {
            val invId = "${System.currentTimeMillis()}_${generateCode(4)}"
            val payload = JSONObject().apply {
                put("id", invId)
                put("fromCode", myCode)
                put("fromName", WatchPartyManager.nickname.value)
                put("roomCode", wp.roomCode)
                put("videoId", vid)
                put("videoUrl", wp.videoUrl.ifBlank { "https://www.youtube.com/watch?v=$vid" })
                put("title", wp.title.ifBlank { currentVideo?.title.orEmpty() }.take(120))
                put("channel", wp.channel.ifBlank { currentVideo?.channel.orEmpty() }.take(70))
                put("thumbnailUrl", wp.thumbnailUrl.ifBlank { "https://i.ytimg.com/vi/$vid/hqdefault.jpg" })
                put("createdAtMs", JSONObject().put(".sv", "timestamp"))
            }
            executeJson("PUT", "$DB_BASE_URL/rooms/USR${friend.code}/invites/$invId.json", payload)
            NetworkClient.log("Приглашение отправлено -> ${friend.name} (${wp.roomCode})")
            Result.success("Приглашение отправлено ${friend.name}")
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    fun dismissInvite(inviteId: String) {
        val safeId = inviteId.trim()
        if (!strictFirebaseKeyRegex.matches(safeId)) return
        dismissedInviteIds.add(safeId)
        _incomingInvites.value = _incomingInvites.value.filterNot { it.id == safeId }
        lastMailboxRaw = ""
        scope.launch {
            try {
                deletePath("/rooms/USR${_myFriendCode.value}/invites/$safeId.json")
            } catch (_: Throwable) {
            }
        }
    }

    private fun startPolling() {
        pollJob?.cancel()
        pollJob = scope.launch {
            while (isActive && isForeground) {
                val now = System.currentTimeMillis()
                if (now - lastPresencePushMs >= 35_000L) {
                    lastPresencePushMs = now
                    try { pushMyProfile() } catch (_: Throwable) {}
                }
                try { pollMyMailbox() } catch (_: Throwable) {}
                if (now - lastFriendsStatusMs >= 25_000L && _friends.value.isNotEmpty()) {
                    lastFriendsStatusMs = now
                    try { refreshFriendsPresence() } catch (_: Throwable) {}
                }
                delay(if (WatchPartyManager.state.value.isActive) 5_000L else 10_000L)
            }
        }
    }

    private fun pushMyProfile() {
        val myCode = _myFriendCode.value
        if (myCode.length != 6) return
        val wp = WatchPartyManager.state.value
        val body = JSONObject().apply {
            put("code", myCode)
            put("name", WatchPartyManager.nickname.value)
            put("avatarUrl", _myAvatarUrl.value.orEmpty())
            put("roomCode", if (wp.isActive) wp.roomCode else "")
            put("videoTitle", if (wp.isActive) wp.title.take(80) else "")
            put("lastSeenMs", JSONObject().put(".sv", "timestamp"))
        }
        executeJson("PUT", "$DB_BASE_URL/rooms/USR$myCode/profile.json", body)
    }

    private fun pollMyMailbox() {
        val myCode = _myFriendCode.value
        if (myCode.length != 6) return
        val req = Request.Builder()
            .url("$DB_BASE_URL/rooms/USR$myCode.json")
            .header("Accept", "application/json")
            .get()
            .build()
        val raw = apiClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return
            resp.body?.string()?.trim().orEmpty()
        }
        if (raw.isNotEmpty() && raw == lastMailboxRaw) return
        lastMailboxRaw = raw
        if (raw.isBlank() || raw == "null" || !raw.startsWith("{")) return
        val root = JSONObject(raw)
        val nowServer = WatchPartyManager.estimatedServerNowMs()

        val invObj = root.optJSONObject("invites")
        val parsedInvites = ArrayList<WatchInvite>()
        if (invObj != null) {
            val keys = invObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                if (!strictFirebaseKeyRegex.matches(k)) continue
                val o = invObj.optJSONObject(k) ?: continue
                if (dismissedInviteIds.contains(k)) continue
                val ts = o.optLong("createdAtMs", 0L)
                if (ts > 0L && kotlin.math.abs(nowServer - ts) > 15 * 60_000L) {
                    try { deletePath("/rooms/USR$myCode/invites/$k.json") } catch (_: Throwable) {}
                    continue
                }
                val roomCode = WatchPartyManager.extractRoomCode(o.optString("roomCode", "")) ?: continue
                val vid = o.optString("videoId", "").trim()
                if (!strictVideoIdRegex.matches(vid)) continue
                if (WatchPartyManager.state.value.isActive && WatchPartyManager.state.value.roomCode == roomCode) continue
                val safeFromCode = o.optString("fromCode", "").trim().uppercase(Locale.US).takeIf { strictFriendCodeRegex.matches(it) }.orEmpty()
                parsedInvites.add(
                    WatchInvite(
                        id = k,
                        fromCode = safeFromCode,
                        fromName = o.optString("fromName", "Друг").ifBlank { "Друг" },
                        roomCode = roomCode,
                        videoId = vid,
                        videoUrl = safeYoutubeUrl(vid),
                        title = o.optString("title", "Видео YouTube"),
                        channel = o.optString("channel", "YouTube"),
                        thumbnailUrl = safeThumbUrl(vid),
                        createdAtMs = ts
                    )
                )
            }
        }
        _incomingInvites.value = parsedInvites.sortedByDescending { it.createdAtMs }

        val reqObj = root.optJSONObject("friendReqs")
        val existingCodes = _friends.value.map { it.code }.toHashSet()
        val parsedReqs = ArrayList<FriendRequestEntry>()
        if (reqObj != null) {
            val keys = reqObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val fc = k.trim().uppercase(Locale.US)
                if (!strictFriendCodeRegex.matches(fc) || fc == myCode) continue
                val o = reqObj.optJSONObject(k) ?: continue
                if (existingCodes.contains(fc)) {
                    try { deletePath("/rooms/USR$myCode/friendReqs/$fc.json") } catch (_: Throwable) {}
                    continue
                }
                parsedReqs.add(
                    FriendRequestEntry(
                        fromCode = fc,
                        fromName = o.optString("fromName", "Пользователь $fc").ifBlank { "Пользователь $fc" },
                        createdAtMs = o.optLong("createdAtMs", 0L)
                    )
                )
            }
        }
        _incomingRequests.value = parsedReqs.sortedByDescending { it.createdAtMs }
    }

    private suspend fun refreshFriendsPresence() = coroutineScope {
        val cur = _friends.value
        if (cur.isEmpty()) return@coroutineScope
        val nowServer = WatchPartyManager.estimatedServerNowMs()
        val updated = cur.take(20).map { f ->
            async(Dispatchers.IO) {
                try {
                    val prof = fetchUserProfile(f.code) ?: return@async f.copy(isOnline = false, currentRoomCode = "")
                    val alias = friendAliases[f.code]
                    val name = alias?.takeIf { it.isNotBlank() } ?: prof.optString("name", "").trim().ifBlank { f.name }
                    val avatar = prof.optString("avatarUrl", "").trim().takeIf { it.startsWith("http") } ?: f.avatarUrl
                    val lastSeen = prof.optLong("lastSeenMs", 0L)
                    val online = lastSeen > 0L && kotlin.math.abs(nowServer - lastSeen) < 95_000L
                    val rCode = if (online) prof.optString("roomCode", "").trim() else ""
                    val vTitle = if (online && rCode.isNotBlank()) prof.optString("videoTitle", "").trim() else ""
                    f.copy(
                        name = name,
                        isOnline = online,
                        currentRoomCode = rCode,
                        currentVideoTitle = vTitle,
                        lastSeenMs = lastSeen,
                        avatarUrl = avatar
                    )
                } catch (_: Throwable) {
                    f
                }
            }
        }.awaitAll()
        val tail = if (cur.size > 20) cur.drop(20) else emptyList()
        val merged = (updated + tail).sortedWith(compareByDescending<FriendEntry> { it.currentRoomCode.isNotBlank() }.thenByDescending { it.isOnline }.thenBy { it.name.lowercase(Locale.US) })
        _friends.value = merged
        persistFriends(merged)
    }

    private fun fetchUserProfile(code: String): JSONObject? {
        val req = Request.Builder()
            .url("$DB_BASE_URL/rooms/USR$code/profile.json")
            .header("Accept", "application/json")
            .get()
            .build()
        apiClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val raw = resp.body?.string()?.trim().orEmpty()
            if (raw.isBlank() || raw == "null" || !raw.startsWith("{")) return null
            return JSONObject(raw)
        }
    }

    fun updateProfileAppearance(name: String, avatarUrl: String?) {
        val cleanAv = avatarUrl?.trim()?.takeIf { it.startsWith("http") }
        if (cleanAv != null && cleanAv != _myAvatarUrl.value) {
            _myAvatarUrl.value = cleanAv
            prefs?.edit()?.putString(KEY_MY_AVATAR, cleanAv)?.apply()
        }
        if (name.isNotBlank()) WatchPartyManager.syncDefaultNickname(name)
        onProfileOrRoomChanged()
    }

    fun adoptUnifiedIdentity(
        cloudCode: String,
        displayName: String,
        avatarUrl: String?,
        cloudFriends: JSONArray?,
        cloudDmRead: JSONObject?,
        linkedDev: String?
    ) {
        val safeCode = cloudCode.trim().uppercase(Locale.US)
        if (strictFriendCodeRegex.matches(safeCode) && safeCode != _myFriendCode.value) {
            _myFriendCode.value = safeCode
            prefs?.edit()?.putString(KEY_MY_CODE, safeCode)?.apply()
            lastMailboxRaw = ""
            lastDmRoomRaw.clear()
        }
        val cleanAv = avatarUrl?.trim()?.takeIf { it.startsWith("http") }
        if (cleanAv != null) {
            _myAvatarUrl.value = cleanAv
            prefs?.edit()?.putString(KEY_MY_AVATAR, cleanAv)?.apply()
        }
        val cleanLinked = linkedDev?.trim()?.uppercase(Locale.US).orEmpty()
        if (strictFriendCodeRegex.matches(cleanLinked) && _linkedDeviceCode.value.isBlank()) {
            _linkedDeviceCode.value = cleanLinked
            prefs?.edit()?.putString(KEY_LINKED_DEVICE_CODE, cleanLinked)?.apply()
        }
        if (cloudFriends != null && cloudFriends.length() > 0) {
            val imported = decodeFriends(cloudFriends.toString())
            val mergedMap = LinkedHashMap<String, FriendEntry>()
            for (f in _friends.value) mergedMap[f.code] = f
            for (f in imported) {
                if (f.code == _myFriendCode.value) continue
                val existing = mergedMap[f.code]
                if (existing == null) {
                    mergedMap[f.code] = f
                } else {
                    mergedMap[f.code] = existing.copy(
                        name = existing.name.ifBlank { f.name },
                        avatarUrl = existing.avatarUrl ?: f.avatarUrl
                    )
                }
            }
            val mergedList = mergedMap.values.toList()
            _friends.value = mergedList
            persistFriends(mergedList)
        }
        if (cloudDmRead != null) {
            val nextRead = _dmReadTs.value.toMutableMap()
            val ks = cloudDmRead.keys()
            while (ks.hasNext()) {
                val k = ks.next()
                val v = cloudDmRead.optLong(k, 0L)
                nextRead[k] = maxOf(nextRead[k] ?: 0L, v)
            }
            _dmReadTs.value = nextRead
            val obj = JSONObject()
            for ((k, v) in nextRead) obj.put(k, v)
            prefs?.edit()?.putString(KEY_DM_READ_TS, obj.toString())?.apply()
            recomputeUnreadCount()
        }
        onProfileOrRoomChanged()
    }

    fun exportFriendsJson(): JSONArray {
        val arr = JSONArray()
        for (f in _friends.value) {
            arr.put(
                JSONObject().apply {
                    put("code", f.code)
                    put("name", f.name)
                    put("avatarUrl", f.avatarUrl ?: "")
                    put("addedAtMs", f.addedAtMs)
                }
            )
        }
        return arr
    }

    fun exportDmReadJson(): JSONObject {
        val obj = JSONObject()
        for ((k, v) in _dmReadTs.value) obj.put(k, v)
        return obj
    }

    private fun persistDmCache(map: DmThreadMap) {
        val sp = prefs ?: return
        try {
            val root = JSONObject()
            for ((code, msgs) in map.entries.take(20)) {
                val arr = JSONArray()
                for (m in msgs.takeLast(25)) {
                    arr.put(JSONObject().apply {
                        put("id", m.id)
                        put("sc", m.senderCode)
                        put("sn", m.senderName)
                        put("t", m.text)
                        if (m.videoId.length == 11) {
                            put("vid", m.videoId)
                            put("vt", m.videoTitle)
                            put("vc", m.videoChannel)
                        }
                        put("ts", m.timestampMs)
                    })
                }
                root.put(code, arr)
            }
            sp.edit().putString(KEY_DM_CACHE_JSON, root.toString()).apply()
        } catch (_: Throwable) {
        }
    }

    private fun decodeDmCache(raw: String?): DmThreadMap {
        if (raw.isNullOrBlank() || !raw.startsWith("{")) return emptyMap()
        return try {
            val root = JSONObject(raw)
            val out = LinkedHashMap<String, List<DirectMessage>>()
            val ks = root.keys()
            while (ks.hasNext()) {
                val code = ks.next()
                val arr = root.optJSONArray(code) ?: continue
                val list = ArrayList<DirectMessage>(arr.length())
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val vid = o.optString("vid", "").trim().takeIf { strictVideoIdRegex.matches(it) }.orEmpty()
                    list.add(
                        DirectMessage(
                            id = o.optString("id", "c_$i"),
                            senderCode = o.optString("sc", ""),
                            senderName = o.optString("sn", "Друг"),
                            text = o.optString("t", ""),
                            videoId = vid,
                            videoUrl = if (vid.isNotEmpty()) safeYoutubeUrl(vid) else "",
                            videoTitle = o.optString("vt", ""),
                            videoChannel = o.optString("vc", ""),
                            videoThumb = if (vid.isNotEmpty()) safeThumbUrl(vid) else "",
                            timestampMs = o.optLong("ts", 0L)
                        )
                    )
                }
                if (list.isNotEmpty()) out[code] = list
            }
            out
        } catch (_: Throwable) {
            emptyMap()
        }
    }

    private fun upsertLocalFriend(entry: FriendEntry) {
        val cur = _friends.value.toMutableList()
        val idx = cur.indexOfFirst { it.code == entry.code }
        if (idx >= 0) cur[idx] = entry else cur.add(0, entry)
        _friends.value = cur
        persistFriends(cur)
        CloudProfileManager.pushCurrentProfileAsync()
    }

    private fun persistFriends(list: List<FriendEntry>) {
        val sp = prefs ?: return
        val arr = JSONArray()
        for (f in list) {
            arr.put(
                JSONObject().apply {
                    put("code", f.code)
                    put("name", f.name)
                    put("avatarUrl", f.avatarUrl ?: "")
                    put("addedAtMs", f.addedAtMs)
                }
            )
        }
        sp.edit().putString(KEY_FRIENDS_JSON, arr.toString()).apply()
    }

    private fun decodeFriends(raw: String?): List<FriendEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            val out = ArrayList<FriendEntry>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val code = o.optString("code", "").trim().uppercase(Locale.US)
                if (code.length != 6) continue
                val localAlias = friendAliases[code]
                val resolvedName = localAlias?.takeIf { it.isNotBlank() } ?: o.optString("name", "Друг $code").ifBlank { "Друг $code" }
                out.add(
                    FriendEntry(
                        code = code,
                        name = resolvedName,
                        addedAtMs = o.optLong("addedAtMs", 0L),
                        avatarUrl = o.optString("avatarUrl", "").trim().takeIf { it.startsWith("http") }
                    )
                )
            }
            out
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun executeJson(method: String, url: String, body: JSONObject): JSONObject {
        val req = Request.Builder()
            .url(url)
            .method(method, body.toString().toRequestBody(JSON_MEDIA))
            .header("Accept", "application/json")
            .header("Content-Type", "application/json")
            .build()
        apiClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty().trim()
            if (!resp.isSuccessful) throw IllegalStateException("Firebase HTTP ${resp.code}")
            return if (raw.startsWith("{")) JSONObject(raw) else JSONObject()
        }
    }

    private fun deletePath(path: String) {
        val req = Request.Builder().url("$DB_BASE_URL$path").delete().build()
        apiClient.newCall(req).execute().close()
    }

    private fun generateCode(len: Int): String {
        val sb = StringBuilder(len)
        for (i in 0 until len) {
            sb.append(CODE_ALPHABET[random.nextInt(CODE_ALPHABET.length)])
        }
        return sb.toString()
    }
}
