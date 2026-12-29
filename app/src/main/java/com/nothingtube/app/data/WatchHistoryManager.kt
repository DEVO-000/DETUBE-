package com.nothingtube.app.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class WatchHistoryEntry(
    val video: VideoCardItem,
    val positionSec: Float,
    val durationSec: Float,
    val watchedAtMs: Long
)

data class SubscribedChannel(
    val key: String,
    val url: String?,
    val name: String,
    val avatarUrl: String?,
    val subscribersText: String
)

object WatchHistoryManager {
    private const val PREFS_NAME = "nothingtube_history_v1"
    private const val KEY_HISTORY = "history_json"
    private const val KEY_VIDEO_REACTIONS = "video_reactions_json"
    private const val KEY_COMMENT_REACTIONS = "comment_reactions_json"
    private const val KEY_SUBSCRIPTIONS = "subscriptions_json"
    private const val KEY_SEARCH_HISTORY = "search_history_json"
    private const val MAX_HISTORY = 100
    private const val MAX_SEARCH_HISTORY = 25

    @Volatile
    private var prefs: SharedPreferences? = null

    @Volatile
    private var activeAccountScope: String = ""

    private val ucIdRegex = Regex("/channel/(UC[a-zA-Z0-9_-]{16,})")
    private val handleRegex = Regex("/(@[^/?#]+)")

    private fun scopedKey(base: String): String {
        val sc = activeAccountScope
        return if (sc.isBlank()) base else "${base}_$sc"
    }

    private val _history = MutableStateFlow(emptyList<WatchHistoryEntry>())
    val history: StateFlow<List<WatchHistoryEntry>> = _history.asStateFlow()

    private val _videoReactions = MutableStateFlow(emptyMap<String, Int>())
    val videoReactions: StateFlow<Map<String, Int>> = _videoReactions.asStateFlow()

    private val _commentReactions = MutableStateFlow(emptyMap<String, Int>())
    val commentReactions: StateFlow<Map<String, Int>> = _commentReactions.asStateFlow()

    private val _subscriptions = MutableStateFlow(emptyList<SubscribedChannel>())
    val subscriptions: StateFlow<List<SubscribedChannel>> = _subscriptions.asStateFlow()

    private val _searchHistory = MutableStateFlow(emptyList<String>())
    val searchHistory: StateFlow<List<String>> = _searchHistory.asStateFlow()

    fun init(context: Context) {
        if (prefs != null) return
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = sp
        reloadCurrentScope()
    }

    fun setActiveAccountScope(accountId: String?) {
        val sp = prefs ?: return
        val nextScope = accountId?.trim().orEmpty()
        if (nextScope == activeAccountScope) return
        if (nextScope.isNotBlank() && !sp.getBoolean("migrated_legacy_scope_v1", false)) {
            val ed = sp.edit()
            listOf(KEY_HISTORY, KEY_VIDEO_REACTIONS, KEY_COMMENT_REACTIONS, KEY_SUBSCRIPTIONS, KEY_SEARCH_HISTORY).forEach { base ->
                val legacyVal = sp.getString(base, null)
                val targetKey = "${base}_$nextScope"
                if (!legacyVal.isNullOrBlank() && !sp.contains(targetKey)) {
                    ed.putString(targetKey, legacyVal)
                }
            }
            ed.putBoolean("migrated_legacy_scope_v1", true).apply()
        }
        activeAccountScope = nextScope
        reloadCurrentScope()
    }

    private fun reloadCurrentScope() {
        val sp = prefs ?: return
        _history.value = parseHistory(sp.getString(scopedKey(KEY_HISTORY), null))
        _videoReactions.value = parseIntMap(sp.getString(scopedKey(KEY_VIDEO_REACTIONS), null))
        _commentReactions.value = parseIntMap(sp.getString(scopedKey(KEY_COMMENT_REACTIONS), null))
        _subscriptions.value = parseSubscriptions(sp.getString(scopedKey(KEY_SUBSCRIPTIONS), null))
        _searchHistory.value = parseStringList(sp.getString(scopedKey(KEY_SEARCH_HISTORY), null))
    }

    fun addSearchQuery(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        val next = (listOf(trimmed) + _searchHistory.value.filter { !it.equals(trimmed, ignoreCase = true) })
            .take(MAX_SEARCH_HISTORY)
        _searchHistory.value = next
        persistStringList(KEY_SEARCH_HISTORY, next)
    }

    fun removeSearchQuery(query: String) {
        val next = _searchHistory.value.filter { !it.equals(query, ignoreCase = true) }
        _searchHistory.value = next
        persistStringList(KEY_SEARCH_HISTORY, next)
    }

    fun clearSearchHistory() {
        _searchHistory.value = emptyList()
        prefs?.edit()?.remove(scopedKey(KEY_SEARCH_HISTORY))?.apply()
    }

    fun canonicalKey(url: String): String {
        return InnerTubeFallback.extractVideoId(url) ?: url.trim()
    }

    fun channelKey(channelUrl: String?, channelName: String): String {
        val cleanUrl = channelUrl?.trim().orEmpty()
        if (cleanUrl.isNotBlank()) {
            ucIdRegex.find(cleanUrl)?.groupValues?.get(1)?.let { return "uc:" + it.lowercase() }
            handleRegex.find(cleanUrl)?.groupValues?.get(1)?.let { return "h:" + it.lowercase() }
            return cleanUrl.substringBefore('?').trimEnd('/').lowercase()
        }
        return "name:" + channelName.trim().lowercase()
    }

    private fun isSameChannel(existing: SubscribedChannel, targetKey: String, targetUrl: String?, targetName: String): Boolean {
        if (existing.key == targetKey) return true
        val hasTargetUrl = !targetUrl.isNullOrBlank()
        val hasExistingUrl = !existing.url.isNullOrBlank()
        if (hasTargetUrl && hasExistingUrl) return false
        val nameKey = "name:" + targetName.trim().lowercase()
        return existing.key == nameKey || existing.name.equals(targetName.trim(), ignoreCase = true)
    }

    fun isSubscribed(channelUrl: String?, channelName: String): Boolean {
        val k = channelKey(channelUrl, channelName)
        return _subscriptions.value.any { isSameChannel(it, k, channelUrl, channelName) }
    }

    fun toggleSubscription(
        channelUrl: String?,
        channelName: String,
        avatarUrl: String?,
        subscribersText: String = ""
    ): Boolean {
        val cleanName = channelName.trim().ifBlank { "Канал" }
        val k = channelKey(channelUrl, cleanName)
        val current = _subscriptions.value.toMutableList()
        val existingIdx = current.indexOfFirst { isSameChannel(it, k, channelUrl, cleanName) }
        val nowSubscribed = if (existingIdx >= 0) {
            current.removeAt(existingIdx)
            false
        } else {
            current.add(
                0,
                SubscribedChannel(
                    key = k,
                    url = channelUrl?.takeIf { it.isNotBlank() },
                    name = cleanName,
                    avatarUrl = avatarUrl?.takeIf { it.isNotBlank() },
                    subscribersText = subscribersText
                )
            )
            true
        }
        _subscriptions.value = current
        persistSubscriptions(current)
        return nowSubscribed
    }

    fun syncSubscriptionState(
        channelUrl: String?,
        channelName: String,
        avatarUrl: String?,
        subscribed: Boolean
    ) {
        val cleanName = channelName.trim().ifBlank { "Канал" }
        val k = channelKey(channelUrl, cleanName)
        val current = _subscriptions.value.toMutableList()
        val existingIdx = current.indexOfFirst { isSameChannel(it, k, channelUrl, cleanName) }
        if (subscribed && existingIdx < 0) {
            current.add(
                0,
                SubscribedChannel(
                    key = k,
                    url = channelUrl?.takeIf { it.isNotBlank() },
                    name = cleanName,
                    avatarUrl = avatarUrl?.takeIf { it.isNotBlank() },
                    subscribersText = ""
                )
            )
            _subscriptions.value = dedupeSubscriptions(current)
            persistSubscriptions(_subscriptions.value)
        } else if (!subscribed && existingIdx >= 0) {
            current.removeAt(existingIdx)
            _subscriptions.value = current
            persistSubscriptions(current)
        }
    }

    private fun dedupeSubscriptions(list: List<SubscribedChannel>): List<SubscribedChannel> {
        if (list.size <= 1) return list.map { it.copy(key = channelKey(it.url, it.name)) }
        val out = ArrayList<SubscribedChannel>(list.size)
        val indexByKey = HashMap<String, Int>(list.size)
        val indexByUrl = HashMap<String, Int>(list.size)
        for (raw in list) {
            val normKey = channelKey(raw.url, raw.name)
            val normUrl = raw.url?.trim()?.substringBefore('?')?.trimEnd('/')?.lowercase().orEmpty()
            val existingIdx = indexByKey[normKey] ?: normUrl.takeIf { it.isNotBlank() }?.let { indexByUrl[it] }
            if (existingIdx != null) {
                val old = out[existingIdx]
                out[existingIdx] = old.copy(
                    key = normKey,
                    url = old.url ?: raw.url,
                    avatarUrl = old.avatarUrl ?: raw.avatarUrl,
                    subscribersText = old.subscribersText.ifBlank { raw.subscribersText }
                )
            } else {
                val pos = out.size
                out.add(raw.copy(key = normKey))
                indexByKey[normKey] = pos
                if (normUrl.isNotBlank()) indexByUrl[normUrl] = pos
            }
        }
        return out
    }

    fun replaceCloudSubscriptions(cloud: List<SubscribedChannel>) {
        if (cloud.isEmpty()) return
        val normalized = dedupeSubscriptions(cloud)
        _subscriptions.value = normalized
        persistSubscriptions(normalized)
    }

    fun mergeCloudSubscriptions(cloud: List<SubscribedChannel>) {
        if (cloud.isEmpty()) return
        val current = dedupeSubscriptions(_subscriptions.value).toMutableList()
        var changed = current.size != _subscriptions.value.size
        for (raw in cloud) {
            val c = raw.copy(key = channelKey(raw.url, raw.name))
            val normUrl = c.url?.trim()?.substringBefore('?')?.trimEnd('/')?.lowercase().orEmpty()
            val idx = current.indexOfFirst { ex ->
                isSameChannel(ex, c.key, c.url, c.name) ||
                    (normUrl.isNotBlank() && ex.url?.trim()?.substringBefore('?')?.trimEnd('/')?.lowercase() == normUrl)
            }
            if (idx >= 0) {
                val old = current[idx]
                val updated = old.copy(
                    key = c.key,
                    url = old.url ?: c.url,
                    avatarUrl = c.avatarUrl ?: old.avatarUrl,
                    subscribersText = c.subscribersText.ifBlank { old.subscribersText }
                )
                if (updated != old) {
                    current[idx] = updated
                    changed = true
                }
            } else {
                current.add(c)
                changed = true
            }
        }
        if (changed) {
            val finalClean = dedupeSubscriptions(current)
            _subscriptions.value = finalClean
            persistSubscriptions(finalClean)
        }
    }

    fun exportSubscriptionsJson(): JSONArray {
        val arr = JSONArray()
        for (s in _subscriptions.value) {
            arr.put(
                JSONObject().apply {
                    put("key", s.key)
                    put("url", s.url ?: "")
                    put("name", s.name)
                    put("avatarUrl", s.avatarUrl ?: "")
                    put("subs", s.subscribersText)
                }
            )
        }
        return arr
    }

    fun importSubscriptionsJson(arr: JSONArray): Int {
        val imported = parseSubscriptions(arr.toString())
        if (imported.isEmpty()) return 0
        mergeCloudSubscriptions(imported)
        return imported.size
    }

    fun importGoogleTakeout(rawContent: String): Int {
        val text = rawContent.trim().removePrefix("\uFEFF")
        if (text.isBlank()) return 0
        val parsed = ArrayList<SubscribedChannel>()
        if (text.startsWith("[") || text.startsWith("{")) {
            try {
                val arr = if (text.startsWith("[")) {
                    JSONArray(text)
                } else {
                    val root = JSONObject(text)
                    root.optJSONArray("subscriptions")
                        ?: root.optJSONArray("items")
                        ?: JSONArray().apply { put(root) }
                }
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val snippet = obj.optJSONObject("snippet")
                    val chId = snippet?.optJSONObject("resourceId")?.optString("channelId", "")?.trim()
                        ?.takeIf { it.isNotBlank() }
                        ?: obj.optString("channelId", "").trim().takeIf { it.isNotBlank() }
                    val title = snippet?.optString("title", "")?.trim()?.takeIf { it.isNotBlank() }
                        ?: obj.optString("title", "").trim().takeIf { it.isNotBlank() }
                        ?: obj.optString("name", "").trim()
                    val rawUrl = obj.optString("url", "").trim().takeIf { it.isNotBlank() }
                        ?: obj.optString("channelUrl", "").trim().takeIf { it.isNotBlank() }
                        ?: chId?.let { "https://www.youtube.com/channel/$it" }
                    val thumb = snippet?.optJSONObject("thumbnails")?.optJSONObject("default")?.optString("url", "")
                        ?.takeIf { it.startsWith("http") }
                        ?: obj.optString("avatarUrl", "").takeIf { it.startsWith("http") }
                    if (title.isNotBlank() || !rawUrl.isNullOrBlank()) {
                        val safeName = title.ifBlank { chId ?: "Канал" }
                        parsed.add(
                            SubscribedChannel(
                                key = channelKey(rawUrl, safeName),
                                url = rawUrl,
                                name = safeName,
                                avatarUrl = thumb,
                                subscribersText = ""
                            )
                        )
                    }
                }
            } catch (_: Throwable) {
            }
        } else {
            val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
            for ((lineIdx, line) in lines.withIndex()) {
                val cols = parseCsvLine(line)
                if (cols.size < 2) continue
                val c0 = cols.getOrNull(0).orEmpty().trim()
                val c1 = cols.getOrNull(1).orEmpty().trim()
                val c2 = cols.getOrNull(2).orEmpty().trim()
                if (lineIdx == 0 && (c0.contains("channel", true) || c0.contains("идентификатор", true) || c1.contains("url", true))) {
                    continue
                }
                val url = when {
                    c1.startsWith("http", true) -> c1.replace("http://", "https://")
                    c0.startsWith("UC") && c0.length >= 16 -> "https://www.youtube.com/channel/$c0"
                    else -> null
                }
                val title = c2.ifBlank { c1.takeUnless { it.startsWith("http", true) } ?: c0 }
                if (title.isNotBlank() && (!url.isNullOrBlank() || c0.startsWith("UC"))) {
                    parsed.add(
                        SubscribedChannel(
                            key = channelKey(url, title),
                            url = url,
                            name = title,
                            avatarUrl = null,
                            subscribersText = ""
                        )
                    )
                }
            }
        }
        if (parsed.isEmpty()) return 0
        mergeCloudSubscriptions(parsed)
        NetworkClient.log("Google Takeout: импортировано подписок (${parsed.size})")
        return parsed.size
    }

    private fun parseCsvLine(line: String): List<String> {
        val out = ArrayList<String>(4)
        val cur = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        cur.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                (ch == ',' || ch == ';') && !inQuotes -> {
                    out.add(cur.toString())
                    cur.setLength(0)
                }
                else -> cur.append(ch)
            }
            i++
        }
        out.add(cur.toString())
        return out
    }

    fun getSavedPositionSec(videoUrl: String): Float {
        val key = canonicalKey(videoUrl)
        val entry = _history.value.firstOrNull { canonicalKey(it.video.url) == key } ?: return 0f
        if (entry.positionSec < 3f) return 0f
        if (entry.durationSec > 15f && entry.positionSec >= entry.durationSec - 6f) return 0f
        return entry.positionSec
    }

    fun computeEntryProgress(entry: WatchHistoryEntry): Float {
        if (entry.positionSec < 2f) return 0f
        val dur = if (entry.durationSec > 1f) entry.durationSec else parseDurationTextToSec(entry.video.durationText)
        if (dur <= 1f) return 0.12f
        return (entry.positionSec / dur).coerceIn(0.04f, 1f)
    }

    fun buildProgressMap(entries: List<WatchHistoryEntry>): Map<String, Float> {
        if (entries.isEmpty()) return emptyMap()
        val map = LinkedHashMap<String, Float>(entries.size)
        for (entry in entries) {
            val p = computeEntryProgress(entry)
            if (p > 0f) {
                map[canonicalKey(entry.video.url)] = p
            }
        }
        return map
    }

    private fun parseDurationTextToSec(raw: String): Float {
        val parts = raw.trim().split(":").mapNotNull { it.toIntOrNull() }
        return when (parts.size) {
            2 -> (parts[0] * 60 + parts[1]).toFloat()
            3 -> (parts[0] * 3600 + parts[1] * 60 + parts[2]).toFloat()
            else -> 0f
        }
    }

    fun saveProgress(video: VideoCardItem, positionSec: Float, durationSec: Float) {
        if (video.url.startsWith("file://")) return
        val key = canonicalKey(video.url)
        val safePos = positionSec.coerceAtLeast(0f)
        val safeDur = durationSec.coerceAtLeast(0f)
        val current = _history.value.toMutableList()
        val existingIdx = current.indexOfFirst { canonicalKey(it.video.url) == key }
        val mergedVideo = if (existingIdx >= 0) {
            val old = current[existingIdx].video
            video.copy(
                title = video.title.ifBlank { old.title },
                channel = video.channel.ifBlank { old.channel },
                avatarUrl = video.avatarUrl ?: old.avatarUrl,
                thumbnailUrl = video.thumbnailUrl ?: old.thumbnailUrl,
                durationText = video.durationText.ifBlank { old.durationText },
                metaText = video.metaText.ifBlank { old.metaText },
                channelUrl = video.channelUrl ?: old.channelUrl,
                viewCount = if (video.viewCount >= 0L) video.viewCount else old.viewCount,
                isShort = video.isShort || old.isShort
            )
        } else {
            video
        }
        if (existingIdx >= 0) current.removeAt(existingIdx)
        current.add(
            0,
            WatchHistoryEntry(
                video = mergedVideo,
                positionSec = safePos,
                durationSec = safeDur,
                watchedAtMs = System.currentTimeMillis()
            )
        )
        val trimmed = if (current.size > MAX_HISTORY) current.take(MAX_HISTORY) else current
        _history.value = trimmed
        persistHistory(trimmed)
        if (YouTubeAuthManager.isLoggedIn()) {
            YouTubeAccountApi.onLocalPlaybackProgress(video.url, safePos, safeDur)
        }
    }

    fun clearHistory() {
        _history.value = emptyList()
        prefs?.edit()?.remove(scopedKey(KEY_HISTORY))?.apply()
    }

    fun getVideoReaction(videoKey: String): Int {
        return _videoReactions.value[videoKey] ?: 0
    }

    fun setVideoReaction(videoKey: String, reaction: Int) {
        val map = _videoReactions.value.toMutableMap()
        if (reaction == 0) map.remove(videoKey) else map[videoKey] = reaction
        _videoReactions.value = map
        persistIntMap(KEY_VIDEO_REACTIONS, map)
    }

    fun getCommentReaction(commentId: String): Int {
        return _commentReactions.value[commentId] ?: 0
    }

    fun setCommentReaction(commentId: String, reaction: Int) {
        val map = _commentReactions.value.toMutableMap()
        if (reaction == 0) map.remove(commentId) else map[commentId] = reaction
        if (map.size > 400) {
            val keysToDrop = map.keys.take(map.size - 350)
            keysToDrop.forEach { map.remove(it) }
        }
        _commentReactions.value = map
        persistIntMap(KEY_COMMENT_REACTIONS, map)
    }

    private fun persistStringList(key: String, list: List<String>) {
        val arr = JSONArray()
        for (s in list) arr.put(s)
        prefs?.edit()?.putString(scopedKey(key), arr.toString())?.apply()
    }

    private fun parseStringList(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            val out = ArrayList<String>(arr.length())
            for (i in 0 until arr.length()) {
                val s = arr.optString(i, "").trim()
                if (s.isNotBlank()) out.add(s)
            }
            out
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun persistHistory(list: List<WatchHistoryEntry>) {
        val arr = JSONArray()
        for (item in list) {
            val obj = JSONObject().apply {
                put("id", item.video.id)
                put("url", item.video.url)
                put("title", item.video.title)
                put("channel", item.video.channel)
                put("avatarUrl", item.video.avatarUrl ?: "")
                put("thumbnailUrl", item.video.thumbnailUrl ?: "")
                put("durationText", item.video.durationText)
                put("metaText", item.video.metaText)
                put("isLive", item.video.isLive)
                put("channelUrl", item.video.channelUrl ?: "")
                put("viewCount", item.video.viewCount)
                put("isShort", item.video.isShort)
                put("pos", item.positionSec.toDouble())
                put("dur", item.durationSec.toDouble())
                put("ts", item.watchedAtMs)
            }
            arr.put(obj)
        }
        prefs?.edit()?.putString(scopedKey(KEY_HISTORY), arr.toString())?.apply()
    }

    private fun parseHistory(raw: String?): List<WatchHistoryEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            val out = ArrayList<WatchHistoryEntry>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val url = o.optString("url", "")
                if (url.isBlank()) continue
                val card = VideoCardItem(
                    id = o.optString("id", url),
                    url = url,
                    title = o.optString("title", "Без названия"),
                    channel = o.optString("channel", "YouTube"),
                    avatarUrl = o.optString("avatarUrl", "").takeIf { it.isNotBlank() },
                    thumbnailUrl = o.optString("thumbnailUrl", "").takeIf { it.isNotBlank() },
                    durationText = o.optString("durationText", ""),
                    metaText = o.optString("metaText", ""),
                    isLive = o.optBoolean("isLive", false),
                    channelUrl = o.optString("channelUrl", "").takeIf { it.isNotBlank() },
                    viewCount = o.optLong("viewCount", -1L),
                    isShort = o.optBoolean("isShort", url.contains("/shorts/", ignoreCase = true))
                )
                out.add(
                    WatchHistoryEntry(
                        video = card,
                        positionSec = o.optDouble("pos", 0.0).toFloat(),
                        durationSec = o.optDouble("dur", 0.0).toFloat(),
                        watchedAtMs = o.optLong("ts", 0L)
                    )
                )
            }
            out
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun persistSubscriptions(list: List<SubscribedChannel>) {
        val arr = JSONArray()
        for (s in list) {
            arr.put(
                JSONObject().apply {
                    put("key", s.key)
                    put("url", s.url ?: "")
                    put("name", s.name)
                    put("avatarUrl", s.avatarUrl ?: "")
                    put("subs", s.subscribersText)
                }
            )
        }
        prefs?.edit()?.putString(scopedKey(KEY_SUBSCRIPTIONS), arr.toString())?.apply()
    }

    private fun parseSubscriptions(raw: String?): List<SubscribedChannel> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            val out = ArrayList<SubscribedChannel>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val name = o.optString("name", "").trim()
                if (name.isBlank()) continue
                val url = o.optString("url", "").takeIf { it.isNotBlank() }
                out.add(
                    SubscribedChannel(
                        key = o.optString("key", channelKey(url, name)),
                        url = url,
                        name = name,
                        avatarUrl = o.optString("avatarUrl", "").takeIf { it.isNotBlank() },
                        subscribersText = o.optString("subs", "")
                    )
                )
            }
            dedupeSubscriptions(out)
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun persistIntMap(key: String, map: Map<String, Int>) {
        val obj = JSONObject()
        for ((k, v) in map) obj.put(k, v)
        prefs?.edit()?.putString(scopedKey(key), obj.toString())?.apply()
    }

    private fun parseIntMap(raw: String?): Map<String, Int> {
        if (raw.isNullOrBlank()) return emptyMap()
        return try {
            val obj = JSONObject(raw)
            val out = LinkedHashMap<String, Int>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                out[k] = obj.optInt(k, 0)
            }
            out
        } catch (_: Throwable) {
            emptyMap()
        }
    }
}
