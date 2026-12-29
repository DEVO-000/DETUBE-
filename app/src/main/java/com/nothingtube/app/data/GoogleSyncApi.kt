package com.nothingtube.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class GoogleHomeBatch(
    val videos: List<VideoCardItem>,
    val shorts: List<VideoCardItem>,
    val continuation: String?
)

object GoogleSyncApi {
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    private const val WEB_CLIENT_VERSION = "2.20260901.00.00"

    private val fallbackVideoTopics = listOf(
        "интересные видео ютуб",
        "технологии гаджеты обзор",
        "игры геймплей лучшее",
        "наука факты документальное",
        "музыка новые клипы",
        "кино разбор трейлеры",
        "дизайн минимализм обзор",
        "майнкрафт выживание хардкор",
        "история тайны загадки",
        "космос вселенная документальный",
        "программирование разработка игр",
        "автомобили тест драйв обзор",
        "путешествия влог страны",
        "эксперименты краш тест",
        "подкаст интервью интересное",
        "киберспорт турнир хайлайты",
        "смартфоны сравнение камер",
        "аниме обзор рекомендации",
        "еда рецепты уличная еда",
        "юмор стендап шоу",
        "искусственный интеллект нейросети",
        "архитектура необычные дома",
        "природа дикие животные 4k",
        "ретро игры ностальгия"
    )

    private val fallbackShortsQueries = listOf(
        "#shorts тренды",
        "#shorts игры",
        "#shorts приколы",
        "#shorts факты",
        "#shorts техно",
        "#shorts майнкрафт",
        "#shorts кино",
        "#shorts топ",
        "#shorts мемы",
        "#shorts лайфхаки",
        "#shorts музыка",
        "#shorts наука",
        "#shorts космос",
        "#shorts гаджеты",
        "#shorts авто",
        "#shorts эксперименты",
        "#shorts еда",
        "#shorts животные",
        "#shorts история",
        "#shorts дизайн"
    )

    fun buildFreshCategoryQuery(category: String, refreshNonce: Int): String {
        val base = YouTubeRepository.queryForCategory(category)
        if (refreshNonce <= 0) return base
        val modifiers = listOf("новое", "сегодня", "лучшее", "2026", "интересное", "популярное", "обзор", "топ", "подборка", "свежее")
        val mod = modifiers[(refreshNonce - 1) % modifiers.size]
        return "$base $mod"
    }

    private fun postBrowse(browseId: String?, continuation: String?): JSONObject? {
        if (!YouTubeAuthManager.isLoggedIn()) return null
        val cookie = YouTubeAuthManager.getCookieString() ?: return null
        val hash = YouTubeAuthManager.buildSapisidHash("https://www.youtube.com") ?: return null

        val payload = JSONObject().apply {
            put(
                "context",
                JSONObject().put(
                    "client",
                    JSONObject().apply {
                        put("clientName", "WEB")
                        put("clientVersion", WEB_CLIENT_VERSION)
                        put("hl", "ru")
                        put("gl", "RU")
                    }
                )
            )
            if (!continuation.isNullOrBlank()) {
                put("continuation", continuation)
            } else if (!browseId.isNullOrBlank()) {
                put("browseId", browseId)
            }
        }

        val rb = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/browse?prettyPrint=false")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .header("User-Agent", NetworkClient.USER_AGENT)
            .header("Accept-Language", "ru-RU,ru;q=0.9")
            .header("Content-Type", "application/json")
            .header("Cookie", cookie)
            .header("Authorization", hash)
            .header("Origin", "https://www.youtube.com")
            .header("X-Origin", "https://www.youtube.com")
            .header("X-Goog-AuthUser", "0")
            .header("X-YouTube-Bootstrap-Logged-In", "true")
            .header("X-YouTube-Client-Name", "1")
            .header("X-YouTube-Client-Version", WEB_CLIENT_VERSION)
        YouTubeAuthManager.getActivePageId()?.let { rb.header("X-Goog-PageId", it) }
        val req = rb.build()

        return NetworkClient.okHttpClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful || !raw.startsWith("{")) null else JSONObject(raw)
        }
    }

    suspend fun fetchGoogleSubscriptions(): List<SubscribedChannel> {
        if (!YouTubeAuthManager.isLoggedIn()) return emptyList()
        return try {
            withTimeout(12_000L) {
                withContext(Dispatchers.IO) {
                    val collected = LinkedHashMap<String, SubscribedChannel>()
                    val browseIds = listOf("FEchannels", "FEsubscriptions")
                    for (bid in browseIds) {
                        val root = try { postBrowse(bid, null) } catch (_: Throwable) { null }
                        if (root != null) {
                            extractChannelsRecursive(root, collected, 0)
                        }
                        if (collected.isNotEmpty()) break
                    }
                    val list = collected.values.toList()
                    if (list.isNotEmpty()) {
                        NetworkClient.log("Google подписки: загружено ${list.size}")
                    }
                    list
                }
            }
        } catch (t: Throwable) {
            NetworkClient.log("Google подписки (пропуск): ${t.javaClass.simpleName}")
            emptyList()
        }
    }

    suspend fun sendSubscriptionAction(channelUrl: String?, subscribe: Boolean): Boolean {
        if (!YouTubeAuthManager.isLoggedIn() || channelUrl.isNullOrBlank()) return false
        return try {
            withTimeout(10_000L) {
                withContext(Dispatchers.IO) {
                    val channelId = Regex("channel/(UC[a-zA-Z0-9_-]+)").find(channelUrl)?.groupValues?.get(1)
                        ?: YouTubeAccountApi.resolveChannelId(channelUrl)
                        ?: return@withContext false
                    val cookie = YouTubeAuthManager.getCookieString() ?: return@withContext false
                    val hash = YouTubeAuthManager.buildSapisidHash("https://www.youtube.com") ?: return@withContext false
                    val endpoint = if (subscribe) {
                        "https://www.youtube.com/youtubei/v1/subscription/subscribe?prettyPrint=false"
                    } else {
                        "https://www.youtube.com/youtubei/v1/subscription/unsubscribe?prettyPrint=false"
                    }
                    val payload = JSONObject().apply {
                        put(
                            "context",
                            JSONObject().put(
                                "client",
                                JSONObject().apply {
                                    put("clientName", "WEB")
                                    put("clientVersion", WEB_CLIENT_VERSION)
                                    put("hl", "ru")
                                    put("gl", "RU")
                                }
                            )
                        )
                        put("channelIds", JSONArray().put(channelId))
                    }
                    val rb = Request.Builder()
                        .url(endpoint)
                        .post(payload.toString().toRequestBody(JSON_MEDIA))
                        .header("User-Agent", NetworkClient.USER_AGENT)
                        .header("Content-Type", "application/json")
                        .header("Cookie", cookie)
                        .header("Authorization", hash)
                        .header("Origin", "https://www.youtube.com")
                        .header("X-Origin", "https://www.youtube.com")
                        .header("X-Goog-AuthUser", "0")
                        .header("X-YouTube-Bootstrap-Logged-In", "true")
                        .header("X-YouTube-Client-Name", "1")
                        .header("X-YouTube-Client-Version", WEB_CLIENT_VERSION)
                    YouTubeAuthManager.getActivePageId()?.let { rb.header("X-Goog-PageId", it) }
                    val req = rb.build()
                    NetworkClient.okHttpClient.newCall(req).execute().use { resp ->
                        val body = resp.body?.string().orEmpty()
                        val ok = resp.isSuccessful && !body.contains("\"error\"", ignoreCase = true)
                        NetworkClient.log("Подписка ($subscribe) $channelId: HTTP ${resp.code} ok=$ok")
                        ok
                    }
                }
            }
        } catch (_: Throwable) {
            false
        }
    }

    suspend fun fetchGoogleHomeRecommendations(continuation: String? = null): GoogleHomeBatch? {
        if (!YouTubeAuthManager.isLoggedIn()) return null
        return try {
            withTimeout(12_000L) {
                withContext(Dispatchers.IO) {
                    val root = postBrowse(if (continuation.isNullOrBlank()) "FEwhat_to_watch" else null, continuation)
                        ?: return@withContext null
                    val videos = LinkedHashMap<String, VideoCardItem>()
                    val shorts = LinkedHashMap<String, VideoCardItem>()
                    val contHolder = arrayOfNulls<String>(1)
                    extractHomeRecursive(root, videos, shorts, contHolder, 0)
                    if (videos.isEmpty() && shorts.isEmpty()) return@withContext null
                    GoogleHomeBatch(
                        videos = videos.values.toList(),
                        shorts = shorts.values.toList(),
                        continuation = contHolder[0]
                    )
                }
            }
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun fetchInfiniteRecommendations(
        seenKeys: Set<String>,
        step: Int,
        category: String = "РЕКОМЕНДАЦИИ",
        googleContinuation: String? = null,
        seedVideoUrls: List<String> = emptyList()
    ): Pair<List<VideoCardItem>, String?> {
        var nextGoogleCont = googleContinuation
        val out = ArrayList<VideoCardItem>()
        val localSeen = HashSet<String>(seenKeys)
        val safeStep = step.coerceAtLeast(0)

        fun addUnique(list: List<VideoCardItem>) {
            for (item in list) {
                val k = WatchHistoryManager.canonicalKey(item.url)
                if (!item.isShort && localSeen.add(k)) {
                    out.add(item)
                }
            }
        }

        // 1. Продолжение главной Google Home по токену continuation (без повторного сброса на первую страницу)
        if (category == "РЕКОМЕНДАЦИИ" && YouTubeAuthManager.isLoggedIn() && !googleContinuation.isNullOrBlank()) {
            val gBatch = fetchGoogleHomeRecommendations(googleContinuation)
            if (gBatch != null) {
                nextGoogleCont = gBatch.continuation?.takeIf { it != googleContinuation }
                addUnique(gBatch.videos)
                if (out.size >= 10) return out to nextGoogleCont
            } else {
                nextGoogleCont = null
            }
        }

        // 2. Бесконечный обход графа похожих видео (из текущей ленты и истории просмотров)
        val history = WatchHistoryManager.history.value
        val seedPool = ArrayList<String>()
        for (u in seedVideoUrls) {
            if (u.isNotBlank() && !u.startsWith("file://") && u !in seedPool) seedPool.add(u)
        }
        if (category == "РЕКОМЕНДАЦИИ") {
            for (h in history.take(25)) {
                val u = h.video.url
                if (u.isNotBlank() && !u.startsWith("file://") && u !in seedPool) seedPool.add(u)
            }
        }
        if (seedPool.isNotEmpty()) {
            val attempts = minOf(3, seedPool.size)
            for (a in 0 until attempts) {
                if (out.size >= 12) break
                val idx = (safeStep * 2 + a * 3) % seedPool.size
                try {
                    val rel = YouTubeAccountApi.fetchRelatedVideos(seedPool[idx])
                    addUnique(rel.items)
                } catch (_: Throwable) {
                }
            }
            if (out.size >= 10) return out to nextGoogleCont
        }

        // 3. Гарантированный добор по подпискам, интересам и ротации 24 тем x 10 модификаторов
        val subs = WatchHistoryManager.subscriptions.value
        val topicMods = listOf("", " 2026", " новое", " лучшее", " обзор", " топ", " интересное", " подборка", " разбор", " свежее")
        for (retry in 0 until 5) {
            if (out.size >= 10) break
            val qStep = safeStep * 2 + retry * 5
            val query = when {
                retry == 0 && category == "РЕКОМЕНДАЦИИ" && subs.isNotEmpty() && safeStep % 2 == 0 -> {
                    val sub = subs[(safeStep / 2) % subs.size]
                    "${sub.name} видео${topicMods[safeStep % topicMods.size]}"
                }
                retry <= 1 -> buildPersonalizedVideoQuery(category, history, qStep)
                else -> {
                    val baseTopic = fallbackVideoTopics[(safeStep * 3 + retry * 4) % fallbackVideoTopics.size]
                    val mod = topicMods[(safeStep + retry) % topicMods.size]
                    "$baseTopic$mod".trim()
                }
            }
            try {
                val page = YouTubeRepository.loadFeed(query)
                addUnique(page.items)
            } catch (_: Throwable) {
            }
        }
        return out to nextGoogleCont
    }

    suspend fun fetchInfiniteShorts(
        seenKeys: Set<String>,
        step: Int,
        googleContinuation: String? = null
    ): Pair<List<VideoCardItem>, String?> {
        var nextGoogleCont = googleContinuation
        val out = ArrayList<VideoCardItem>()
        val localSeen = HashSet<String>(seenKeys)
        val safeStep = step.coerceAtLeast(0)

        fun addShorts(list: List<VideoCardItem>) {
            for (item in list) {
                if (!YouTubeRepository.isStrictShort(item)) continue
                val k = WatchHistoryManager.canonicalKey(item.url)
                if (localSeen.add(k)) {
                    out.add(item.copy(isShort = true))
                }
            }
        }

        // 1. Персональные Shorts прямо из Google Home
        if (YouTubeAuthManager.isLoggedIn() && (!googleContinuation.isNullOrBlank() || safeStep % 2 == 0)) {
            val gBatch = fetchGoogleHomeRecommendations(googleContinuation)
            if (gBatch != null) {
                nextGoogleCont = gBatch.continuation?.takeIf { it != googleContinuation }
                addShorts(gBatch.shorts)
                if (out.size >= 8) return out.shuffled() to nextGoogleCont
            }
        }

        // 2. Персональный запрос Shorts на основе истории просмотров (только реальные Shorts)
        val history = WatchHistoryManager.history.value
        val query = buildPersonalizedShortsQuery(history, safeStep)
        try {
            val res = YouTubeRepository.loadFeed(query)
            addShorts(res.items)
        } catch (_: Throwable) {
        }

        // 3. Добираем свежие Shorts из расширенного пула без повторов
        for (retry in 0 until 4) {
            if (out.size >= 8) break
            val fallbackQ = fallbackShortsQueries[(safeStep * 3 + retry * 2) % fallbackShortsQueries.size]
            try {
                val res = YouTubeRepository.loadFeed(fallbackQ)
                addShorts(res.items)
            } catch (_: Throwable) {
            }
        }

        val finalList = if (out.size > 2) out.shuffled() else out
        return finalList to nextGoogleCont
    }

    private fun buildPersonalizedVideoQuery(
        category: String,
        history: List<WatchHistoryEntry>,
        step: Int
    ): String {
        if (category != "РЕКОМЕНДАЦИИ") {
            val base = YouTubeRepository.queryForCategory(category)
            val modifiers = listOf("новое", "лучшее", "обзор", "2026", "топ", "интересное", "разбор", "подборка", "тренд", "4k", "история", "хиты")
            return "$base ${modifiers[step.coerceAtLeast(0) % modifiers.size]}"
        }
        if (history.isNotEmpty() && step % 3 != 2) {
            val entry = history[step.coerceAtLeast(0) % history.size].video
            val keywords = extractKeywords(entry.title)
            val mods = listOf("", " обзор", " лучшее", " новое", " топ")
            val mod = mods[(step / maxOf(history.size, 1)) % mods.size]
            return if (step % 2 == 0 && entry.channel.isNotBlank() && entry.channel != "YouTube") {
                "${entry.channel} видео$mod"
            } else if (keywords.isNotBlank()) {
                "$keywords$mod"
            } else {
                fallbackVideoTopics[step.coerceAtLeast(0) % fallbackVideoTopics.size]
            }
        }
        return fallbackVideoTopics[step.coerceAtLeast(0) % fallbackVideoTopics.size]
    }

    private fun buildPersonalizedShortsQuery(
        history: List<WatchHistoryEntry>,
        step: Int
    ): String {
        val safeStep = step.coerceAtLeast(0)
        val mods = listOf("", " новое", " 2026", " топ", " лучшее")
        val mod = mods[safeStep % mods.size]
        if (history.isNotEmpty() && safeStep % 3 != 2) {
            val entry = history[safeStep % history.size].video
            val kw = extractKeywords(entry.title)
            return if (safeStep % 2 == 0 && kw.isNotBlank()) {
                "$kw$mod #shorts"
            } else if (entry.channel.isNotBlank() && entry.channel != "YouTube") {
                "${entry.channel}$mod #shorts"
            } else {
                "${fallbackShortsQueries[safeStep % fallbackShortsQueries.size]}$mod"
            }
        }
        return "${fallbackShortsQueries[safeStep % fallbackShortsQueries.size]}$mod"
    }

    private fun extractKeywords(title: String): String {
        val words = title
            .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length >= 4 }
            .take(3)
        return words.joinToString(" ")
    }

    private fun extractChannelsRecursive(
        node: Any?,
        out: LinkedHashMap<String, SubscribedChannel>,
        depth: Int
    ) {
        if (node == null || depth > 26 || out.size >= 250) return
        when (node) {
            is JSONObject -> {
                val chObj = node.optJSONObject("channelRenderer")
                    ?: node.optJSONObject("gridChannelRenderer")
                if (chObj != null) {
                    parseChannelRenderer(chObj)?.let { ch ->
                        if (!out.containsKey(ch.key)) out[ch.key] = ch
                    }
                }
                val guideObj = node.optJSONObject("guideEntryRenderer")
                if (guideObj != null) {
                    parseGuideChannel(guideObj)?.let { ch ->
                        if (!out.containsKey(ch.key)) out[ch.key] = ch
                    }
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    extractChannelsRecursive(node.opt(k), out, depth + 1)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    extractChannelsRecursive(node.opt(i), out, depth + 1)
                }
            }
        }
    }

    private fun parseChannelRenderer(obj: JSONObject): SubscribedChannel? {
        val cid = obj.optString("channelId", "").trim()
        val name = extractText(obj.optJSONObject("title")).trim()
        if (name.isBlank() || cid.isBlank()) return null
        val url = "https://www.youtube.com/channel/$cid"
        val avatar = extractBestThumbnail(obj.optJSONObject("thumbnail"))
        val subs = extractText(obj.optJSONObject("subscriberCountText")).trim()
        return SubscribedChannel(
            key = WatchHistoryManager.channelKey(url, name),
            url = url,
            name = name,
            avatarUrl = avatar,
            subscribersText = subs
        )
    }

    private fun parseGuideChannel(obj: JSONObject): SubscribedChannel? {
        val nav = obj.optJSONObject("navigationEndpoint")
        val browseId = nav?.optJSONObject("browseEndpoint")?.optString("browseId", "").orEmpty()
        if (!browseId.startsWith("UC")) return null
        val name = extractText(obj.optJSONObject("formattedTitle")).trim()
        if (name.isBlank()) return null
        val url = "https://www.youtube.com/channel/$browseId"
        val avatar = extractBestThumbnail(obj.optJSONObject("thumbnail"))
        return SubscribedChannel(
            key = WatchHistoryManager.channelKey(url, name),
            url = url,
            name = name,
            avatarUrl = avatar,
            subscribersText = ""
        )
    }

    private fun extractHomeRecursive(
        node: Any?,
        videos: LinkedHashMap<String, VideoCardItem>,
        shorts: LinkedHashMap<String, VideoCardItem>,
        contHolder: Array<String?>,
        depth: Int
    ) {
        if (node == null || depth > 28) return
        when (node) {
            is JSONObject -> {
                val vObj = node.optJSONObject("videoRenderer")
                    ?: node.optJSONObject("gridVideoRenderer")
                    ?: node.optJSONObject("compactVideoRenderer")
                if (vObj != null) {
                    parseVideoRenderer(vObj)?.let { item ->
                        val k = WatchHistoryManager.canonicalKey(item.url)
                        if (item.isShort) {
                            if (!shorts.containsKey(k)) shorts[k] = item
                        } else {
                            if (!videos.containsKey(k)) videos[k] = item
                        }
                    }
                }
                val reelObj = node.optJSONObject("reelItemRenderer")
                if (reelObj != null) {
                    parseReelRenderer(reelObj)?.let { item ->
                        val k = WatchHistoryManager.canonicalKey(item.url)
                        if (!shorts.containsKey(k)) shorts[k] = item
                    }
                }
                val lockup = node.optJSONObject("shortsLockupViewModel")
                if (lockup != null) {
                    parseShortsLockup(lockup)?.let { item ->
                        val k = WatchHistoryManager.canonicalKey(item.url)
                        if (!shorts.containsKey(k)) shorts[k] = item
                    }
                }
                if (contHolder[0] == null) {
                    val token = node.optJSONObject("continuationCommand")?.optString("token", "")
                    if (!token.isNullOrBlank()) contHolder[0] = token
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    extractHomeRecursive(node.opt(k), videos, shorts, contHolder, depth + 1)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    extractHomeRecursive(node.opt(i), videos, shorts, contHolder, depth + 1)
                }
            }
        }
    }

    private fun parseVideoRenderer(obj: JSONObject): VideoCardItem? {
        val vid = obj.optString("videoId", "").trim()
        if (vid.length != 11) return null
        val title = extractText(obj.optJSONObject("title")).trim()
        if (title.isBlank()) return null
        val owner = extractText(obj.optJSONObject("ownerText")).ifBlank {
            extractText(obj.optJSONObject("longBylineText"))
        }.ifBlank { "YouTube" }
        val lengthTxt = extractText(obj.optJSONObject("lengthText")).trim()
        val viewsTxt = extractText(obj.optJSONObject("shortViewCountText")).ifBlank {
            extractText(obj.optJSONObject("viewCountText"))
        }.trim()
        val dateTxt = extractText(obj.optJSONObject("publishedTimeText")).trim()
        val meta = listOf(viewsTxt, dateTxt).filter { it.isNotBlank() }.joinToString(" • ").ifBlank { "YOUTUBE" }
        if (YouTubeAccountApi.isPaidOrMovieContent(owner, meta, obj)) return null
        val thumb = extractBestThumbnail(obj.optJSONObject("thumbnail"))
            ?: "https://i.ytimg.com/vi/$vid/hqdefault.jpg"
        val chBrowseId = obj.optJSONObject("ownerText")
            ?.optJSONArray("runs")?.optJSONObject(0)
            ?.optJSONObject("navigationEndpoint")
            ?.optJSONObject("browseEndpoint")
            ?.optString("browseId", "").orEmpty()
        val chUrl = if (chBrowseId.startsWith("UC")) "https://www.youtube.com/channel/$chBrowseId" else null
        val rawAvatar = extractBestThumbnail(
            obj.optJSONObject("channelThumbnailSupportedRenderers")
                ?.optJSONObject("channelThumbnailWithLinkRenderer")
                ?.optJSONObject("thumbnail")
        ) ?: extractBestThumbnail(obj.optJSONObject("channelThumbnail"))
        if (!rawAvatar.isNullOrBlank()) YouTubeAccountApi.rememberChannelAvatar(owner, chUrl, rawAvatar)
        val avatar = rawAvatar ?: YouTubeAccountApi.getCachedChannelAvatar(owner, chUrl)
        val isLive = lengthTxt.isBlank() && meta.lowercase(Locale.US).contains("эфир")
        val isShort = lengthTxt.startsWith("0:") || lengthTxt == "1:00"
        val url = if (isShort) "https://www.youtube.com/shorts/$vid" else "https://www.youtube.com/watch?v=$vid"
        return VideoCardItem(
            id = url,
            url = url,
            title = title,
            channel = owner,
            avatarUrl = avatar,
            thumbnailUrl = thumb,
            durationText = if (isLive) "ЭФИР" else lengthTxt,
            metaText = meta,
            isLive = isLive,
            channelUrl = chUrl,
            isShort = isShort
        )
    }

    private fun parseReelRenderer(obj: JSONObject): VideoCardItem? {
        val vid = obj.optString("videoId", "").trim()
        if (vid.length != 11) return null
        val title = extractText(obj.optJSONObject("headline")).ifBlank { "Shorts" }
        val views = extractText(obj.optJSONObject("viewCountText")).ifBlank { "SHORTS" }
        val thumb = extractBestThumbnail(obj.optJSONObject("thumbnail"))
            ?: "https://i.ytimg.com/vi/$vid/hqdefault.jpg"
        val url = "https://www.youtube.com/shorts/$vid"
        return VideoCardItem(
            id = url,
            url = url,
            title = title,
            channel = "YouTube Shorts",
            avatarUrl = null,
            thumbnailUrl = thumb,
            durationText = "",
            metaText = views,
            isLive = false,
            isShort = true
        )
    }

    private fun parseShortsLockup(obj: JSONObject): VideoCardItem? {
        val vid = obj.optJSONObject("onTap")
            ?.optJSONObject("innertubeCommand")
            ?.optJSONObject("reelWatchEndpoint")
            ?.optString("videoId", "").orEmpty().trim()
        if (vid.length != 11) return null
        val meta = obj.optJSONObject("overlayMetadata")
        val title = meta?.optJSONObject("primaryText")?.optString("content", "").orEmpty().ifBlank { "Shorts" }
        val views = meta?.optJSONObject("secondaryText")?.optString("content", "").orEmpty().ifBlank { "SHORTS" }
        val thumb = extractBestThumbnail(obj.optJSONObject("thumbnail"))
            ?: "https://i.ytimg.com/vi/$vid/hqdefault.jpg"
        val url = "https://www.youtube.com/shorts/$vid"
        return VideoCardItem(
            id = url,
            url = url,
            title = title,
            channel = "YouTube Shorts",
            avatarUrl = null,
            thumbnailUrl = thumb,
            durationText = "",
            metaText = views,
            isLive = false,
            isShort = true
        )
    }

    private fun extractText(obj: JSONObject?): String {
        if (obj == null) return ""
        val simple = obj.optString("simpleText", "")
        if (simple.isNotBlank()) return simple
        val runs = obj.optJSONArray("runs") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until runs.length()) {
            sb.append(runs.optJSONObject(i)?.optString("text", "").orEmpty())
        }
        return sb.toString()
    }

    private fun extractBestThumbnail(obj: JSONObject?): String? {
        if (obj == null) return null
        val arr = obj.optJSONArray("thumbnails") ?: obj.optJSONArray("sources") ?: return null
        var best: String? = null
        var bestW = -1
        for (i in 0 until arr.length()) {
            val t = arr.optJSONObject(i) ?: continue
            val u = t.optString("url", "").trim()
            if (u.isBlank()) continue
            val w = t.optInt("width", 0)
            if (w >= bestW) {
                bestW = w
                best = if (u.startsWith("//")) "https:$u" else u
            }
        }
        return best
    }
}
