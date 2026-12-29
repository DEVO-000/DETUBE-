package com.nothingtube.app.data

import com.nothingtube.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.comments.CommentsInfo
import org.schabi.newpipe.extractor.comments.CommentsInfoItem
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class CommentItem(
    val id: String,
    val author: String,
    val authorUrl: String?,
    val avatarUrl: String?,
    val text: String,
    val dateText: String,
    val likeCount: Int,
    val likeCountText: String,
    val isPinned: Boolean,
    val isHearted: Boolean,
    val replyCount: Int,
    val repliesPage: Page?,
    val isUploader: Boolean = false,
    val isVerified: Boolean = false,
    val isMember: Boolean = false,
    val memberBadgeText: String = "",
    val clientBadge: String = "",
    val likeToken: String? = null,
    val removeLikeToken: String? = null,
    val dislikeToken: String? = null,
    val removeDislikeToken: String? = null,
    val replyParams: String? = null,
    val myReaction: Int = 0
)

data class CommentsPageResult(
    val items: List<CommentItem>,
    val nextPage: Page?,
    val totalCount: Int,
    val isDisabled: Boolean
)

data class VideoRuMeta(
    val title: String = "",
    val author: String = "",
    val channelId: String = "",
    val viewCount: Long = -1L,
    val likeCount: Long = -1L,
    val uploadDate: String = "",
    val description: String = "",
    val availableHeights: List<Int> = emptyList(),
    val storyboardSpec: String = ""
)

data class VideoVotes(
    val likes: Long = -1L,
    val dislikes: Long = -1L
)

data class AuthenticatedVideoState(
    val userReaction: Int = 0,
    val isSubscribed: Boolean? = null,
    val channelId: String? = null,
    val channelName: String? = null,
    val likeCount: Long = -1L
)

private data class ClientBadgeRecord(
    val commentId: String,
    val authorKey: String,
    val textHash: String,
    val badge: String
)

object YouTubeInteractionsApi {
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    private const val WEB_CLIENT_VERSION = "2.20261201.00.00"
    private const val BADGES_DB_URL = "https://nothingtube-sync-default-rtdb.europe-west1.firebasedatabase.app/rooms/NT_BADGES"
    private const val INNERTUBE_COMMENTS_PREFIX = "innertube_comments:"
    private const val INNERTUBE_REPLY_PREFIX = "innertube_reply:"
    private val heatmapCache = android.util.LruCache<String, List<Float>>(48)
    private val createCommentParamsCache = ConcurrentHashMap<String, String>()
    private val commentsContCache = ConcurrentHashMap<String, String>()
    private val commentsNewestContCache = ConcurrentHashMap<String, String>()
    @Volatile private var latestVisitorData: String = ""

    fun clearSessionCaches() {
        createCommentParamsCache.clear()
        commentsContCache.clear()
        commentsNewestContCache.clear()
        latestVisitorData = ""
    }

    fun currentClientBadgeType(): String = when {
        DevModeManager.isUnlocked.value -> "dev"
        DevModeManager.isBetaAccessAllowed() && (AppUpdater.isBetaTag(BuildConfig.VERSION_NAME) || AppSettings.betaUpdatesEnabled.value) -> "beta"
        else -> "nt"
    }

    private fun buildWebContext(
        hl: String = AppSettings.appLanguage.value,
        gl: String = AppSettings.contentRegion.value.ifBlank { "RU" },
        originalUrl: String? = null
    ): JSONObject {
        return JSONObject().apply {
            put(
                "client",
                JSONObject().apply {
                    put("clientName", "WEB")
                    put("clientVersion", WEB_CLIENT_VERSION)
                    put("hl", hl)
                    put("gl", gl)
                    put("platform", "DESKTOP")
                    put("browserName", "Chrome")
                    put("browserVersion", "131.0.0.0")
                    put("osName", "Windows")
                    put("osVersion", "10.0")
                    put("utcOffsetMinutes", 180)
                    if (latestVisitorData.isNotBlank()) put("visitorData", latestVisitorData)
                    if (!originalUrl.isNullOrBlank()) put("originalUrl", originalUrl)
                }
            )
            put("user", JSONObject().put("lockedSafetyMode", false))
            put("request", JSONObject().put("useSsl", true))
        }
    }

    private fun captureVisitorData(root: JSONObject?) {
        val vd = root?.optJSONObject("responseContext")?.optString("visitorData", "")?.trim().orEmpty()
        if (vd.length >= 8) latestVisitorData = vd
    }

    private fun extractPopupOrErrorText(root: JSONObject?): String? {
        if (root == null) return null
        val topErr = root.optJSONObject("error")?.optString("message", "")?.trim().orEmpty()
        if (topErr.isNotBlank()) return topErr
        val actionResults = root.optJSONArray("actionResults")
        if (actionResults != null) {
            for (i in 0 until actionResults.length()) {
                val ar = actionResults.optJSONObject(i) ?: continue
                val st = ar.optString("status", "")
                if (st.equals("STATUS_FAILED", true) || (st.isNotBlank() && !st.equals("STATUS_SUCCEEDED", true))) {
                    val fb = extractJsonText(ar.optJSONObject("feedback")?.optJSONObject("feedbackText"))
                        .ifBlank { ar.optString("statusMessage", "") }
                    return fb.ifBlank { "YouTube отклонил отправку ($st)" }
                }
            }
        }
        var foundMsg: String? = null
        fun scanPopup(node: Any?, depth: Int) {
            if (foundMsg != null || node == null || depth > 14) return
            when (node) {
                is JSONObject -> {
                    node.optJSONObject("confirmDialogRenderer")?.let { dlg ->
                        val title = extractJsonText(dlg.optJSONObject("title"))
                        val msgs = dlg.optJSONArray("dialogMessages")
                        val body = if (msgs != null && msgs.length() > 0) extractJsonText(msgs.optJSONObject(0)) else ""
                        val combined = listOf(title, body).filter { it.isNotBlank() }.joinToString(": ")
                        if (combined.isNotBlank()) { foundMsg = combined; return }
                    }
                    node.optJSONObject("notificationActionRenderer")?.let { nr ->
                        val txt = extractJsonText(nr.optJSONObject("responseText"))
                        if (txt.isNotBlank() && !txt.contains("добавлен", true) && !txt.contains("added", true) && !txt.contains("posted", true)) {
                            foundMsg = txt
                            return
                        }
                    }
                    node.optJSONObject("modalWithTitleAndButtonRenderer")?.let { m ->
                        val title = extractJsonText(m.optJSONObject("title"))
                        val content = extractJsonText(m.optJSONObject("content"))
                        val combined = listOf(title, content).filter { it.isNotBlank() }.joinToString(": ")
                        if (combined.isNotBlank()) { foundMsg = combined; return }
                    }
                    node.optJSONObject("channelCreationDialogRenderer")?.let {
                        foundMsg = "Сначала создай YouTube-канал для этого Google-аккаунта на youtube.com"
                        return
                    }
                    node.optJSONObject("notificationTextRenderer")?.let { nt ->
                        val txt = extractJsonText(nt.optJSONObject("text"))
                            .ifBlank { extractJsonText(nt.optJSONObject("successResponseText")) }
                        if (txt.isNotBlank() && !txt.contains("добавлен", true) && !txt.contains("опубликован", true) && !txt.contains("added", true) && !txt.contains("posted", true)) {
                            foundMsg = txt
                            return
                        }
                    }
                    node.optJSONObject("dialogRenderer")?.let { dr ->
                        val title = extractJsonText(dr.optJSONObject("title"))
                        val msg = extractJsonText(dr.optJSONObject("message"))
                        val combined = listOf(title, msg).filter { it.isNotBlank() }.joinToString(": ")
                        if (combined.isNotBlank()) { foundMsg = combined; return }
                    }
                    node.optJSONObject("dismissableDialogRenderer")?.let { ddr ->
                        val title = extractJsonText(ddr.optJSONObject("title"))
                        val msgs = ddr.optJSONArray("dialogMessages")
                        val body = if (msgs != null && msgs.length() > 0) extractJsonText(msgs.optJSONObject(0)) else ""
                        val combined = listOf(title, body).filter { it.isNotBlank() }.joinToString(": ")
                        if (combined.isNotBlank()) { foundMsg = combined; return }
                    }
                    node.optJSONObject("alertRenderer")?.let { al ->
                        val txt = extractJsonText(al.optJSONObject("text"))
                        if (txt.isNotBlank()) { foundMsg = txt; return }
                    }
                    node.optJSONObject("errorMessage")?.let { em ->
                        val txt = extractJsonText(em)
                        if (txt.isNotBlank()) { foundMsg = txt; return }
                    }
                    val ks = node.keys()
                    while (ks.hasNext()) scanPopup(node.opt(ks.next()), depth + 1)
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) scanPopup(node.opt(i), depth + 1)
                }
            }
        }
        scanPopup(root.optJSONArray("actions"), 0)
        if (foundMsg == null) scanPopup(root.optJSONArray("onResponseReceivedEndpoints"), 0)
        return foundMsg
    }

    private val DESKTOP_CHROME_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"
    private val MOBILE_CHROME_UA = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36"

    private data class LiveYtCfg(
        val isMobile: Boolean,
        val origin: String,
        val ua: String,
        val clientNameId: String,
        val apiKey: String,
        val clientVersion: String,
        val visitorData: String,
        val delegatedSessionId: String,
        val sessionIndex: String,
        val idToken: String,
        val loggedIn: Boolean,
        val rawContextJson: String,
        val inlineCreateParams: String
    )

    private fun unescapeJsonStr(raw: String): String {
        if (!raw.contains('\\')) return raw
        return raw.replace("\\u003d", "=")
            .replace("\\u0026", "&")
            .replace("\\/", "/")
            .replace("\\\"", "\"")
    }

    private fun extractYtcfgString(html: String, key: String): String {
        val needle = "\"$key\""
        var pos = html.indexOf(needle)
        while (pos >= 0) {
            var i = pos + needle.length
            while (i < html.length && html[i].isWhitespace()) i++
            if (i < html.length && html[i] == ':') {
                i++
                while (i < html.length && html[i].isWhitespace()) i++
                if (i < html.length && html[i] == '"') {
                    val start = i + 1
                    var end = start
                    while (end < html.length) {
                        val c = html[end]
                        if (c == '\\') { end += 2; continue }
                        if (c == '"') break
                        end++
                    }
                    if (end > start && end < html.length) return unescapeJsonStr(html.substring(start, end))
                }
            }
            pos = html.indexOf(needle, pos + needle.length)
        }
        return ""
    }

    private fun extractJsonObjectAfterKey(html: String, key: String): String {
        val needle = "\"$key\""
        var pos = html.indexOf(needle)
        while (pos >= 0) {
            var i = pos + needle.length
            while (i < html.length && html[i].isWhitespace()) i++
            if (i < html.length && html[i] == ':') {
                i++
                while (i < html.length && html[i].isWhitespace()) i++
                if (i < html.length && html[i] == '{') {
                    val start = i
                    var depth = 0
                    var inStr = false
                    var esc = false
                    var j = start
                    val maxEnd = (start + 24_000).coerceAtMost(html.length)
                    while (j < maxEnd) {
                        val ch = html[j]
                        if (inStr) {
                            if (esc) esc = false
                            else if (ch == '\\') esc = true
                            else if (ch == '"') inStr = false
                        } else {
                            when (ch) {
                                '"' -> inStr = true
                                '{' -> depth++
                                '}' -> {
                                    depth--
                                    if (depth == 0) return html.substring(start, j + 1)
                                }
                            }
                        }
                        j++
                    }
                }
            }
            pos = html.indexOf(needle, pos + needle.length)
        }
        return ""
    }

    private fun extractYtcfgBool(html: String, key: String): Boolean? {
        val needle = "\"$key\""
        var pos = html.indexOf(needle)
        while (pos >= 0) {
            var i = pos + needle.length
            while (i < html.length && html[i].isWhitespace()) i++
            if (i < html.length && html[i] == ':') {
                i++
                while (i < html.length && html[i].isWhitespace()) i++
                val tail = html.substring(i, (i + 6).coerceAtMost(html.length))
                if (tail.startsWith("true")) return true
                if (tail.startsWith("false")) return false
            }
            pos = html.indexOf(needle, pos + needle.length)
        }
        return null
    }

    private fun fetchLiveWatchYtcfg(videoId: String, cookie: String, isMobile: Boolean): LiveYtCfg? {
        val origin = if (isMobile) "https://m.youtube.com" else "https://www.youtube.com"
        val ua = if (isMobile) MOBILE_CHROME_UA else DESKTOP_CHROME_UA
        val clientId = if (isMobile) "2" else "1"
        return try {
            val req = Request.Builder()
                .url("$origin/watch?v=$videoId&hl=ru")
                .get()
                .header("User-Agent", ua)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "ru-RU,ru;q=0.9,en-US;q=0.8")
                .header("Cookie", cookie)
                .build()
            val html = NetworkClient.okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                resp.body?.string().orEmpty()
            }
            if (html.length < 1000) return null
            val apiKey = extractYtcfgString(html, "INNERTUBE_API_KEY")
            val cVer = extractYtcfgString(html, "INNERTUBE_CLIENT_VERSION").ifBlank { WEB_CLIENT_VERSION }
            val vData = extractYtcfgString(html, "VISITOR_DATA").ifBlank { latestVisitorData }
            val delId = extractYtcfgString(html, "DELEGATED_SESSION_ID")
            val sessIdx = extractYtcfgString(html, "SESSION_INDEX").ifBlank { "0" }
            val idTok = extractYtcfgString(html, "ID_TOKEN")
            val logged = extractYtcfgBool(html, "LOGGED_IN") ?: true
            val rawCtx = extractJsonObjectAfterKey(html, "INNERTUBE_CONTEXT")
            val inlineParams = extractYtcfgString(html, "createCommentParams")
            if (vData.length >= 8) latestVisitorData = vData
            LiveYtCfg(isMobile, origin, ua, clientId, apiKey, cVer, vData, delId, sessIdx, idTok, logged, rawCtx, inlineParams)
        } catch (_: Throwable) {
            null
        }
    }

    private fun buildLiveCommentContext(cfg: LiveYtCfg?, watchUrl: String, isMobile: Boolean): JSONObject {
        if (!cfg?.rawContextJson.isNullOrBlank()) { 
            try {
                val obj = JSONObject(cfg!!.rawContextJson)
                val cl = obj.optJSONObject("client") ?: JSONObject().also { obj.put("client", it) }
                cl.put("originalUrl", watchUrl)
                if (cfg.visitorData.isNotBlank() && cl.optString("visitorData", "").isBlank()) { 
                    cl.put("visitorData", cfg.visitorData)
                }
                if (cfg.delegatedSessionId.isNotBlank()) {
                    val usr = obj.optJSONObject("user") ?: JSONObject().also { obj.put("user", it) }
                    if (usr.optString("onBehalfOfUser", "").isBlank()) usr.put("onBehalfOfUser", cfg.delegatedSessionId)
                }
                return obj
            } catch (_: Throwable) {
            }
        }
        val gl = AppSettings.contentRegion.value.ifBlank { "RU" }
        val cVer = cfg?.clientVersion?.ifBlank { WEB_CLIENT_VERSION } ?: WEB_CLIENT_VERSION
        val vData = cfg?.visitorData?.ifBlank { latestVisitorData } ?: latestVisitorData
        return JSONObject().apply {
            put(
                "client",
                JSONObject().apply {
                    put("hl", "ru")
                    put("gl", gl)
                    put("clientName", if (isMobile) "MWEB" else "WEB")
                    put("clientVersion", cVer)
                    put("userAgent", if (isMobile) MOBILE_CHROME_UA else DESKTOP_CHROME_UA)
                    put("platform", if (isMobile) "MOBILE" else "DESKTOP")
                    put("originalUrl", watchUrl)
                    put("utcOffsetMinutes", 180)
                    if (vData.isNotBlank()) put("visitorData", vData)
                }
            )
            val usr = JSONObject().put("lockedSafetyMode", false)
            val pageId = cfg?.delegatedSessionId?.ifBlank { null } ?: YouTubeAuthManager.getActivePageId()
            if (!pageId.isNullOrBlank()) usr.put("onBehalfOfUser", pageId)
            put("user", usr)
            put("request", JSONObject().put("useSsl", true).put("internalExperimentFlags", JSONArray()))
        }
    }

    private fun buildLiveCommentPostRequest(
        path: String,
        payload: JSONObject,
        watchUrl: String,
        cookie: String,
        cfg: LiveYtCfg?,
        isMobile: Boolean
    ): Request? {
        val origin = cfg?.origin ?: if (isMobile) "https://m.youtube.com" else "https://www.youtube.com"
        val ua = cfg?.ua ?: if (isMobile) MOBILE_CHROME_UA else DESKTOP_CHROME_UA
        val clientId = cfg?.clientNameId ?: if (isMobile) "2" else "1"
        val hash = buildFullSapisidAuthHeader(cookie, origin) ?: return null
        val baseUrl = "$origin$path"
        val finalUrl = if (!cfg?.apiKey.isNullOrBlank() && !baseUrl.contains("key=")) {
            val sep = if (baseUrl.contains("?")) "&" else "?"
            "$baseUrl${sep}key=${cfg!!.apiKey}"
        } else baseUrl
        val rb = Request.Builder()
            .url(finalUrl)
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .header("User-Agent", ua)
            .header("Accept", "*/*")
            .header("Accept-Language", "ru-RU,ru;q=0.9,en-US;q=0.8")
            .header("Content-Type", "application/json")
            .header("Origin", origin)
            .header("X-Origin", origin)
            .header("Referer", watchUrl)
            .header("Sec-Fetch-Site", "same-origin")
            .header("Sec-Fetch-Mode", "cors")
            .header("Sec-Fetch-Dest", "empty")
            .header("Cookie", cookie)
            .header("Authorization", hash)
            .header("X-Goog-AuthUser", cfg?.sessionIndex?.ifBlank { "0" } ?: "0")
            .header("X-YouTube-Client-Name", clientId)
            .header("X-YouTube-Client-Version", cfg?.clientVersion?.ifBlank { WEB_CLIENT_VERSION } ?: WEB_CLIENT_VERSION)
            .header("X-YouTube-Bootstrap-Logged-In", "true")
        val vData = cfg?.visitorData?.ifBlank { latestVisitorData }.orEmpty()
        if (vData.isNotBlank()) rb.header("X-Goog-Visitor-Id", vData)
        val pageId = cfg?.delegatedSessionId?.ifBlank { null } ?: YouTubeAuthManager.getActivePageId()
        if (!pageId.isNullOrBlank()) rb.header("X-Goog-PageId", pageId)
        if (!cfg?.idToken.isNullOrBlank()) rb.header("X-Youtube-Identity-Token", cfg!!.idToken)
        return rb.build()
    }

    private fun fetchFreshCreateCommentParams(videoId: String, watchUrl: String, cookie: String, cfg: LiveYtCfg?, isMobile: Boolean): String? {
        if (!cfg?.inlineCreateParams.isNullOrBlank()) return cfg!!.inlineCreateParams
        return try {
            val nextPayload = JSONObject().apply {
                put("context", buildLiveCommentContext(cfg, watchUrl, isMobile))
                put("videoId", videoId)
            }
            val nextReq = buildLiveCommentPostRequest(
                "/youtubei/v1/next?prettyPrint=false",
                nextPayload,
                watchUrl,
                cookie,
                cfg,
                isMobile
            ) ?: return null
            val nextBody = NetworkClient.okHttpClient.newCall(nextReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful || !body.startsWith("{")) return null
                body
            }
            val directParams = extractYtcfgString(nextBody, "createCommentParams")
            if (directParams.isNotBlank()) return directParams
            val nextRoot = JSONObject(nextBody)
            captureVisitorData(nextRoot)
            val cont = extractCommentsContinuationToken(nextRoot) ?: return null
            val contPayload = JSONObject().apply {
                put("context", buildLiveCommentContext(cfg, watchUrl, isMobile))
                put("continuation", cont)
            }
            val contReq = buildLiveCommentPostRequest(
                "/youtubei/v1/next?prettyPrint=false",
                contPayload,
                watchUrl,
                cookie,
                cfg,
                isMobile
            ) ?: return null
            NetworkClient.okHttpClient.newCall(contReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) return null
                extractYtcfgString(body, "createCommentParams").takeIf { it.isNotBlank() }
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun buildFullSapisidAuthHeader(cookie: String, origin: String = "https://www.youtube.com"): String? {
        val map = HashMap<String, String>()
        for (part in cookie.split(";")) {
            val eq = part.indexOf('=')
            if (eq > 0) {
                val k = part.substring(0, eq).trim()
                val v = part.substring(eq + 1).trim()
                if (k.isNotEmpty() && v.isNotEmpty()) map[k] = v
            }
        }
        val pBase = map["SAPISID"] ?: map["__Secure-3PAPISID"]
        val p1 = map["__Secure-1PAPISID"]
        val p3 = map["__Secure-3PAPISID"] ?: map["SAPISID"]
        if (pBase.isNullOrBlank() && p1.isNullOrBlank() && p3.isNullOrBlank()) return YouTubeAuthManager.buildSapisidHash(origin)
        val ts = System.currentTimeMillis() / 1000L
        fun sha1Hex(input: String): String {
            val md = java.security.MessageDigest.getInstance("SHA-1")
            return md.digest(input.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
        }
        val parts = ArrayList<String>(3)
        if (!pBase.isNullOrBlank()) parts.add("SAPISIDHASH ${ts}_${sha1Hex("$ts $pBase $origin")}")
        if (!p1.isNullOrBlank()) parts.add("SAPISID1PHASH ${ts}_${sha1Hex("$ts $p1 $origin")}")
        if (!p3.isNullOrBlank()) parts.add("SAPISID3PHASH ${ts}_${sha1Hex("$ts $p3 $origin")}")
        return if (parts.isNotEmpty()) parts.joinToString(" ") else YouTubeAuthManager.buildSapisidHash(origin)
    }

    private fun summarizeActionsDebug(root: JSONObject?): String {
        val actions = root?.optJSONArray("actions") ?: return ""
        val names = ArrayList<String>()
        val texts = ArrayList<String>()
        fun collect(node: Any?, depth: Int) {
            if (node == null || depth > 8 || texts.size >= 2) return
            when (node) {
                is JSONObject -> {
                    val st = node.optString("simpleText", "").trim()
                    if (st.length in 3..120) texts.add(st)
                    val content = node.optString("content", "").trim()
                    if (content.length in 3..120) texts.add(content)
                    val ks = node.keys()
                    while (ks.hasNext()) collect(node.opt(ks.next()), depth + 1)
                }
                is JSONArray -> for (i in 0 until node.length()) collect(node.opt(i), depth + 1)
            }
        }
        for (i in 0 until minOf(actions.length(), 4)) {
            val a = actions.optJSONObject(i) ?: continue
            val ks = a.keys()
            while (ks.hasNext()) {
                val k = ks.next()
                if (k != "clickTrackingParams") names.add(k)
            }
            collect(a, 0)
        }
        return listOf(names.distinct().take(3).joinToString(","), texts.distinct().take(2).joinToString(" / "))
            .filter { it.isNotBlank() }
            .joinToString(" · ")
    }

    private fun buildAuthedPostRequest(url: String, payload: JSONObject, referer: String? = null, requireAuth: Boolean = false): Request? {
        val rb = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .header("User-Agent", NetworkClient.USER_AGENT)
            .header("Accept-Language", "ru-RU,ru;q=0.9")
            .header("Content-Type", "application/json")
            .header("Origin", "https://www.youtube.com")
            .header("X-Origin", "https://www.youtube.com")
            .header("X-YouTube-Client-Name", "1")
            .header("X-YouTube-Client-Version", WEB_CLIENT_VERSION)
        if (latestVisitorData.isNotBlank()) rb.header("X-Goog-Visitor-Id", latestVisitorData)
        if (!referer.isNullOrBlank()) rb.header("Referer", referer)
        if (YouTubeAuthManager.isLoggedIn()) {
            val cookie = YouTubeAuthManager.getCookieString()
            val hash = if (!cookie.isNullOrBlank()) buildFullSapisidAuthHeader(cookie) else null
            if (cookie.isNullOrBlank() || hash.isNullOrBlank()) {
                if (requireAuth) return null
            } else {
                rb.header("Cookie", cookie)
                rb.header("Authorization", hash)
                rb.header("X-Goog-AuthUser", "0")
                rb.header("X-YouTube-Bootstrap-Logged-In", "true")
                YouTubeAuthManager.getActivePageId()?.let { rb.header("X-Goog-PageId", it) }
            }
        } else if (requireAuth) {
            return null
        }
        return rb.build()
    }

    suspend fun sendVideoReaction(videoId: String, reaction: Int): Boolean = withContext(Dispatchers.IO) {
        if (!YouTubeAuthManager.isLoggedIn() || videoId.length != 11) return@withContext false
        val endpoint = when (reaction) {
            1 -> "https://www.youtube.com/youtubei/v1/like/like?prettyPrint=false"
            -1 -> "https://www.youtube.com/youtubei/v1/like/dislike?prettyPrint=false"
            else -> "https://www.youtube.com/youtubei/v1/like/removelike?prettyPrint=false"
        }
        try {
            val payload = JSONObject().apply {
                put("context", buildWebContext())
                put("target", JSONObject().put("videoId", videoId))
            }
            val req = buildAuthedPostRequest(
                url = endpoint,
                payload = payload,
                referer = "https://www.youtube.com/watch?v=$videoId",
                requireAuth = true
            ) ?: return@withContext false
            NetworkClient.okHttpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val ok = resp.isSuccessful && !raw.contains("\"error\"", ignoreCase = true)
                NetworkClient.log("Реакция ($reaction) $videoId: HTTP ${resp.code} ok=$ok")
                ok
            }
        } catch (t: Throwable) {
            NetworkClient.log("Реакция сбой: ${t.javaClass.simpleName}")
            false
        }
    }

    suspend fun fetchAuthenticatedVideoState(videoId: String): AuthenticatedVideoState? = withContext(Dispatchers.IO) {
        if (!YouTubeAuthManager.isLoggedIn() || videoId.length != 11) return@withContext null
        try {
            withTimeout(10_000L) {
                val payload = JSONObject().apply {
                    put("context", buildWebContext())
                    put("videoId", videoId)
                }
                val req = buildAuthedPostRequest(
                    url = "https://www.youtube.com/youtubei/v1/next?prettyPrint=false",
                    payload = payload,
                    referer = "https://www.youtube.com/watch?v=$videoId",
                    requireAuth = true
                ) ?: return@withTimeout null
                NetworkClient.okHttpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful || !raw.startsWith("{")) return@use null
                    val root = JSONObject(raw)
                    extractCommentsContinuationToken(root)?.let { tok ->
                        if (commentsContCache.size > 60) commentsContCache.clear()
                        commentsContCache[videoId] = tok
                    }
                    var reaction = 0
                    val likeStatusMatch = Regex("\"likeStatus\"\\s*:\\s*\"(LIKE|DISLIKE|INDIFFERENT)\"").find(raw)
                    if (likeStatusMatch != null) {
                        reaction = when (likeStatusMatch.groupValues[1]) {
                            "LIKE" -> 1
                            "DISLIKE" -> -1
                            else -> 0
                        }
                    }
                    var subscribed: Boolean? = null
                    val subStateMatch = Regex("\"subscriptionStateEntity\"[^{]*\\{[^}]*\"subscribed\"\\s*:\\s*(true|false)").find(raw)
                        ?: Regex("\"subscribeButtonRenderer\"[^{]*\\{[^}]*\"subscribed\"\\s*:\\s*(true|false)").find(raw)
                    if (subStateMatch != null) {
                        subscribed = subStateMatch.groupValues[1] == "true"
                    }
                    val chId = Regex("\"channelId\"\\s*:\\s*\"(UC[a-zA-Z0-9_-]{18,})\"").find(raw)?.groupValues?.get(1)
                    val exactLikes = Regex("\"likeCount\"\\s*:\\s*\"?(\\d+)\"?").find(raw)?.groupValues?.get(1)?.toLongOrNull() ?: -1L
                    AuthenticatedVideoState(
                        userReaction = reaction,
                        isSubscribed = subscribed,
                        channelId = chId,
                        channelName = null,
                        likeCount = exactLikes
                    )
                }
            }
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun sendCommentReaction(item: CommentItem, reaction: Int): Boolean = withContext(Dispatchers.IO) {
        if (!YouTubeAuthManager.isLoggedIn()) return@withContext false
        val actionToken = when (reaction) {
            1 -> item.likeToken
            -1 -> item.dislikeToken
            else -> item.removeLikeToken ?: item.removeDislikeToken
        }?.takeIf { it.isNotBlank() } ?: return@withContext false
        try {
            val payload = JSONObject().apply {
                put("context", buildWebContext())
                put("actions", JSONArray().put(actionToken))
            }
            val req = buildAuthedPostRequest(
                url = "https://www.youtube.com/youtubei/v1/comment/perform_comment_action?prettyPrint=false",
                payload = payload,
                requireAuth = true
            ) ?: return@withContext false
            NetworkClient.okHttpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val ok = resp.isSuccessful && !raw.contains("STATUS_FAILED", true) && !raw.contains("\"error\"", true)
                NetworkClient.log("Реакция на коммент ($reaction): HTTP ${resp.code} ok=$ok")
                ok
            }
        } catch (_: Throwable) {
            false
        }
    }

    suspend fun postComment(
        videoUrl: String,
        text: String,
        replyTo: CommentItem? = null
    ): Result<CommentItem> = withContext(Dispatchers.IO) {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return@withContext Result.failure(IllegalArgumentException("Введите текст комментария"))
        if (!YouTubeAuthManager.isLoggedIn()) {
            return@withContext Result.failure(IllegalStateException("Войдите в аккаунт Google, чтобы писать комментарии"))
        }
        val videoId = InnerTubeFallback.extractVideoId(videoUrl)
            ?: return@withContext Result.failure(IllegalArgumentException("Не удалось определить ID видео"))
        try {
            val isReply = replyTo != null
            val cookie = YouTubeAuthManager.getCookieString()?.takeIf { it.isNotBlank() }
                ?: return@withContext Result.failure(IllegalStateException("Сессия Google не найдена — войдите заново"))
            var lastFailMsg = "YouTube не подтвердил публикацию"
            var confirmedRaw: String? = null
            var confirmedCid: String? = null
            val modes = listOf(false, true)
            for (isMobile in modes) {
                val origin = if (isMobile) "https://m.youtube.com" else "https://www.youtube.com"
                val watchUrl = "$origin/watch?v=$videoId"
                val liveCfg = fetchLiveWatchYtcfg(videoId, cookie, isMobile)
                if (liveCfg != null && !liveCfg.loggedIn) {
                    lastFailMsg = "Сессия YouTube истекла — перевойдите в аккаунт Google"
                    continue
                }
                if (!liveCfg?.delegatedSessionId.isNullOrBlank()) {
                    YouTubeAuthManager.updateActiveAccountProfile("", "", null, liveCfg!!.delegatedSessionId)
                }
                val path: String
                val payload = JSONObject().apply {
                    put("commentText", cleanText)
                }
                if (isReply) {
                    val rp = replyTo!!.replyParams?.takeIf { it.isNotBlank() }
                        ?: return@withContext Result.failure(IllegalStateException("Не удалось получить токен ответа — обновите комментарии"))
                    path = "/youtubei/v1/comment/create_comment_reply?prettyPrint=false"
                    payload.put("createCommentReplyParams", rp)
                } else {
                    var params = fetchFreshCreateCommentParams(videoId, watchUrl, cookie, liveCfg, isMobile)
                    if (params.isNullOrBlank() && !isMobile) {
                        params = createCommentParamsCache[videoId]
                        if (params.isNullOrBlank()) {
                            commentsContCache.remove(videoId)
                            loadCommentsViaInnerTube(videoId)
                            params = createCommentParamsCache[videoId]
                        }
                    } else if (!params.isNullOrBlank()) {
                        createCommentParamsCache[videoId] = params
                    }
                    if (params.isNullOrBlank()) {
                        lastFailMsg = "YouTube не выдал токен комментариев — убедись, что у Google-аккаунта создан канал YouTube"
                        continue
                    }
                    path = "/youtubei/v1/comment/create_comment?prettyPrint=false"
                    payload.put("createCommentParams", params)
                }
                payload.put("context", buildLiveCommentContext(liveCfg, watchUrl, isMobile))
                val req = buildLiveCommentPostRequest(
                    path = path,
                    payload = payload,
                    watchUrl = watchUrl,
                    cookie = cookie,
                    cfg = liveCfg,
                    isMobile = isMobile
                ) ?: continue

                NetworkClient.okHttpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    val modeTag = if (isMobile) "MWEB" else "WEB"
                    NetworkClient.log("Комментарий ($modeTag, reply=$isReply): HTTP ${resp.code} len=${raw.length}")
                    if (!resp.isSuccessful) {
                        lastFailMsg = "YouTube отклонил отправку ($modeTag HTTP ${resp.code})"
                        return@use
                    }
                    if (raw.contains("createChannelDialog", true) || raw.contains("channelCreationForm", true)) {
                        return@withContext Result.failure(IllegalStateException("У этого Google-аккаунта ещё не создан канал YouTube"))
                    }
                    val respObj = try { if (raw.startsWith("{")) JSONObject(raw) else null } catch (_: Throwable) { null }
                    captureVisitorData(respObj)
                    val ytErr = extractPopupOrErrorText(respObj)
                    if (!ytErr.isNullOrBlank()) {
                        NetworkClient.log("YT comment ERR ($modeTag): $ytErr")
                        lastFailMsg = ytErr
                        return@use
                    }
                    val realCid = Regex("\"commentId\"\\s*:\\s*\"([^\"]+)\"").find(raw)?.groupValues?.get(1)
                        ?.takeIf { it.isNotBlank() }
                    val hasPositiveToast = raw.contains("добавлен", true) || raw.contains("опубликован", true) || raw.contains("Comment added", true)
                    val hasSuccessStatus = raw.contains("STATUS_SUCCEEDED", true) ||
                        raw.contains("createCommentAction", true) ||
                        raw.contains("createCommentReplyAction", true) ||
                        raw.contains("commentEntityPayload", true) ||
                        raw.contains("commentThreadRenderer", true) ||
                        raw.contains("reloadContinuationItemsCommand", true) ||
                        hasPositiveToast
                    if (realCid != null || hasSuccessStatus) {
                        confirmedRaw = raw
                        confirmedCid = realCid
                    } else {
                        val actDebug = summarizeActionsDebug(respObj)
                        NetworkClient.log("YT comment отказ ($modeTag, $actDebug): ${raw.take(520)}")
                        createCommentParamsCache.remove(videoId)
                        lastFailMsg = if (actDebug.isNotBlank()) "YouTube ($modeTag): $actDebug" else "YouTube не подтвердил публикацию"
                    }
                }
                if (confirmedRaw != null) break
            }
            if (confirmedRaw == null) {
                val webRes = postCommentViaWebView(videoId, cleanText, replyTo?.replyParams, cookie)
                if (webRes != null) {
                    if (webRes.first) {
                        confirmedRaw = webRes.third
                        confirmedCid = webRes.second
                    } else if (webRes.third.isNotBlank()) {
                        lastFailMsg = webRes.third
                    }
                }
            }
            val raw = confirmedRaw ?: return@withContext Result.failure(IllegalStateException(lastFailMsg))
            val realCid = confirmedCid
            run {
                val finalCid = realCid ?: "nt_${System.currentTimeMillis()}"
                val postedReplyParams = Regex("\"createCommentReplyParams\"\\s*:\\s*\"([^\"]+)\"").find(raw)?.groupValues?.get(1)
                val respDisplayName = Regex("\"displayName\"\\s*:\\s*\"([^\"]+)\"").find(raw)?.groupValues?.get(1)?.takeIf { it.isNotBlank() }
                val respAvatar = Regex("\"avatarThumbnailUrl\"\\s*:\\s*\"(https://[^\"]+)\"").find(raw)?.groupValues?.get(1)
                val acc = YouTubeAuthManager.activeAccount.value
                val safeHandle = acc?.handle?.takeIf { it.isNotBlank() && !it.contains("@gmail.", true) && !it.contains("@mail.", true) }
                val authorName = respDisplayName ?: safeHandle ?: acc?.name?.takeIf { it.isNotBlank() } ?: "Вы"
                val stdBadge = currentClientBadgeType()
                val customBadge = DevModeManager.resolveCustomBadgeForAuthor(authorName)
                    ?: acc?.handle?.let { DevModeManager.resolveCustomBadgeForAuthor(it) }
                    ?: acc?.name?.let { DevModeManager.resolveCustomBadgeForAuthor(it) }
                val displayBadge = customBadge?.takeIf { it.isNotBlank() } ?: stdBadge
                commentsContCache.remove(videoId)
                commentsNewestContCache.remove(videoId)
                publishClientBadgeAsync(videoId, finalCid, authorName, cleanText, stdBadge)
                Result.success(
                    CommentItem(
                        id = finalCid,
                        author = authorName,
                        authorUrl = null,
                        avatarUrl = respAvatar ?: acc?.avatarUrl,
                        text = cleanText,
                        dateText = "только что",
                        likeCount = 0,
                        likeCountText = "",
                        isPinned = false,
                        isHearted = false,
                        replyCount = 0,
                        repliesPage = null,
                        clientBadge = displayBadge,
                        replyParams = postedReplyParams ?: replyTo?.replyParams
                    )
                )
            }
        } catch (t: Throwable) {
            Result.failure(IllegalStateException("Сбой отправки: ${t.message ?: t.javaClass.simpleName}"))
        }
    }

    @android.annotation.SuppressLint("SetJavaScriptEnabled")
    private suspend fun postCommentViaWebView(
        videoId: String,
        text: String,
        replyParams: String?,
        cookie: String
    ): Triple<Boolean, String?, String>? {
        val ctx = YouTubeAuthManager.getAppContext() ?: return null
        val authHeader = buildFullSapisidAuthHeader(cookie, "https://m.youtube.com") ?: return null
        val deferred = kotlinx.coroutines.CompletableDeferred<Triple<Boolean, String?, String>>()
        var wv: android.webkit.WebView? = null
        return try {
            withContext(Dispatchers.Main) {
                val cm = android.webkit.CookieManager.getInstance()
                val curMwebCk = cm.getCookie("https://m.youtube.com").orEmpty()
                if (!curMwebCk.contains("SAPISID=") && !curMwebCk.contains("__Secure-3PAPISID=")) {
                    YouTubeAuthManager.applyCookiesToWebView(cookie)
                }
                val webView = android.webkit.WebView(ctx)
                wv = webView
                cm.setAcceptCookie(true)
                cm.setAcceptThirdPartyCookies(webView, true)
                webView.settings.javaScriptEnabled = true
                webView.settings.domStorageEnabled = true
                webView.settings.blockNetworkImage = true
                webView.settings.loadsImagesAutomatically = false
                val jsText = JSONObject.quote(text)
                val jsReply = JSONObject.quote(replyParams.orEmpty())
                val jsAuth = JSONObject.quote(authHeader)
                val jsVid = JSONObject.quote(videoId)
                var injected = false
                webView.addJavascriptInterface(object {
                    @android.webkit.JavascriptInterface
                    fun onResult(ok: Boolean, cid: String?, msg: String?) {
                        if (!deferred.isCompleted) {
                            deferred.complete(Triple(ok, cid?.takeIf { it.isNotBlank() }, msg.orEmpty()))
                        }
                    }
                }, "NtCommentBridge")
                webView.webViewClient = object : android.webkit.WebViewClient() {
                    override fun onPageFinished(view: android.webkit.WebView?, url: String?) {
                        if (injected || view == null || url == null || !url.contains("youtube.com")) return
                        injected = true
                        val script = "(async function(){try{" +
                            "var cfg=(window.ytcfg&&window.ytcfg.data_)||{};" +
                            "var key=cfg.INNERTUBE_API_KEY||'';" +
                            "var ctxObj=cfg.INNERTUBE_CONTEXT;" +
                            "if(!ctxObj||!key){NtCommentBridge.onResult(false,'','WebView: ytcfg не найден');return;}" +
                            "if(cfg.LOGGED_IN===false){NtCommentBridge.onResult(false,'','Сессия YouTube истекла — перевойдите в Google');return;}" +
                            "var hdr={'Content-Type':'application/json','Authorization':" + jsAuth + ",'X-Origin':'https://m.youtube.com','X-Goog-AuthUser':String(cfg.SESSION_INDEX||'0'),'X-YouTube-Client-Name':String(cfg.INNERTUBE_CONTEXT_CLIENT_NAME||'2'),'X-YouTube-Client-Version':String(cfg.INNERTUBE_CLIENT_VERSION||'')};" +
                            "if(cfg.VISITOR_DATA)hdr['X-Goog-Visitor-Id']=cfg.VISITOR_DATA;" +
                            "if(cfg.DELEGATED_SESSION_ID)hdr['X-Goog-PageId']=cfg.DELEGATED_SESSION_ID;" +
                            "if(cfg.ID_TOKEN)hdr['X-Youtube-Identity-Token']=cfg.ID_TOKEN;" +
                            "var rp=" + jsReply + ";" +
                            "var ep=rp?'/youtubei/v1/comment/create_comment_reply?key='+key:'/youtubei/v1/comment/create_comment?key='+key;" +
                            "var body={context:ctxObj,commentText:" + jsText + "};" +
                            "if(rp){body.createCommentReplyParams=rp;}else{" +
                            "var cp='';" +
                            "try{var s=JSON.stringify(window.ytInitialData||{});var m=s.match(/\"createCommentParams\":\"([^\"]+)\"/);if(m)cp=m[1];}catch(e){}" +
                            "if(!cp){var nr=await fetch('/youtubei/v1/next?key='+key,{method:'POST',credentials:'include',headers:hdr,body:JSON.stringify({context:ctxObj,videoId:" + jsVid + "})});var nt=await nr.text();var m2=nt.match(/\"createCommentParams\":\"([^\"]+)\"/);if(m2)cp=m2[1];else{var ct=nt.match(/\"targetId\":\"comments-section\"[\\s\\S]{0,600}?\"token\":\"([^\"]+)\"/)||nt.match(/\"sectionIdentifier\":\"comment-item-section\"[\\s\\S]{0,600}?\"token\":\"([^\"]+)\"/);if(ct){var nr2=await fetch('/youtubei/v1/next?key='+key,{method:'POST',credentials:'include',headers:hdr,body:JSON.stringify({context:ctxObj,continuation:ct[1]})});var nt2=await nr2.text();var m3=nt2.match(/\"createCommentParams\":\"([^\"]+)\"/);if(m3)cp=m3[1];}}}" +
                            "if(!cp){NtCommentBridge.onResult(false,'','YouTube не выдал createCommentParams (проверь наличие канала YouTube)');return;}" +
                            "body.createCommentParams=cp;}" +
                            "var res=await fetch(ep,{method:'POST',credentials:'include',headers:hdr,body:JSON.stringify(body)});" +
                            "var raw=await res.text();" +
                            "var cidM=raw.match(/\"commentId\":\"([^\"]+)\"/);" +
                            "var ok=res.ok&&(!!cidM||raw.indexOf('STATUS_SUCCEEDED')>=0||raw.indexOf('commentEntityPayload')>=0||raw.indexOf('createCommentAction')>=0||raw.indexOf('createCommentReplyAction')>=0);" +
                            "if(ok){NtCommentBridge.onResult(true,cidM?cidM[1]:'',raw.slice(0,800));}else{NtCommentBridge.onResult(false,'','WebView HTTP '+res.status+': '+raw.slice(0,220));}" +
                            "}catch(e){NtCommentBridge.onResult(false,'','WebView JS: '+String(e));}})();"
                        view.evaluateJavascript(script, null)
                    }
                }
                val lang = AppSettings.appLanguage.value
                webView.loadUrl("https://m.youtube.com/watch?v=$videoId&hl=$lang")
            }
            val result = withTimeoutOrNull(18_000L) { deferred.await() }
            NetworkClient.log("Комментарий (WebView мост): ok=${result?.first} msg=${result?.third?.take(120)}")
            result
        } catch (_: Throwable) {
            null
        } finally {
            try {
                withContext(Dispatchers.Main) {
                    wv?.stopLoading()
                    wv?.loadUrl("about:blank")
                    wv?.destroy()
                }
            } catch (_: Throwable) {
            }
        }
    }

    private fun normalizeAuthorKey(author: String): String =
        author.trim().removePrefix("@").lowercase(Locale.US)

    private fun publishClientBadgeAsync(videoId: String, commentId: String, author: String, text: String, badge: String) {
        if (videoId.length != 11) return
        val ak = SecureStorage.sha256Hex(normalizeAuthorKey(author)).take(12)
        val th = SecureStorage.sha256Hex(text.trim().take(60)).take(12)
        val entryKey = SecureStorage.sha256Hex("$commentId:$ak:$th").take(16)
        Thread({
            try {
                val body = JSONObject().apply {
                    put("cid", commentId.take(80))
                    put("ak", ak)
                    put("th", th)
                    put("b", badge)
                    put("ts", System.currentTimeMillis())
                }
                val req = Request.Builder()
                    .url("$BADGES_DB_URL/$videoId/$entryKey.json")
                    .put(body.toString().toRequestBody(JSON_MEDIA))
                    .header("Accept", "application/json")
                    .header("Content-Type", "application/json")
                    .build()
                NetworkClient.probeHttpClient.newCall(req).execute().close()
            } catch (_: Throwable) {
            }
        }, "NtBadge-Put").apply { isDaemon = true; start() }
    }

    private suspend fun fetchClientBadges(videoId: String): List<ClientBadgeRecord> {
        if (videoId.length != 11) return emptyList()
        return withTimeoutOrNull(2_400L) {
            withContext(Dispatchers.IO) {
                try {
                    val req = Request.Builder()
                        .url("$BADGES_DB_URL/$videoId.json")
                        .header("Accept", "application/json")
                        .get()
                        .build()
                    NetworkClient.probeHttpClient.newCall(req).execute().use { resp ->
                        val raw = resp.body?.string()?.trim().orEmpty()
                        if (!resp.isSuccessful || !raw.startsWith("{")) return@use emptyList()
                        val root = JSONObject(raw)
                        val out = ArrayList<ClientBadgeRecord>()
                        val keys = root.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            val o = root.optJSONObject(k) ?: continue
                            val b = o.optString("b", "").trim()
                            if (b !in setOf("dev", "beta", "nt")) continue
                            out.add(
                                ClientBadgeRecord(
                                    commentId = o.optString("cid", ""),
                                    authorKey = o.optString("ak", ""),
                                    textHash = o.optString("th", ""),
                                    badge = b
                                )
                            )
                        }
                        out
                    }
                } catch (_: Throwable) {
                    emptyList()
                }
            }
        }.orEmpty()
    }

    private fun applyClientBadges(items: List<CommentItem>, badges: List<ClientBadgeRecord>): List<CommentItem> {
        if (items.isEmpty()) return items
        val byCid = badges.filter { it.commentId.isNotBlank() }.associateBy { it.commentId }
        return items.map { item ->
            val chId = item.authorUrl?.substringAfter("/channel/", "")?.substringBefore("/")?.trim().orEmpty()
            val customBadge = DevModeManager.resolveCustomBadgeForAuthor(item.author, chId)
            if (!customBadge.isNullOrBlank()) return@map item.copy(clientBadge = customBadge)
            if (item.clientBadge.isNotBlank()) return@map item
            if (badges.isEmpty()) return@map item
            val direct = byCid[item.id]?.badge
            if (!direct.isNullOrBlank()) return@map item.copy(clientBadge = direct)
            val ak = SecureStorage.sha256Hex(normalizeAuthorKey(item.author)).take(12)
            val th = SecureStorage.sha256Hex(item.text.trim().take(60)).take(12)
            val matched = badges.firstOrNull { it.authorKey == ak && it.textHash == th }?.badge
            if (!matched.isNullOrBlank()) item.copy(clientBadge = matched) else item
        }
    }

    suspend fun fetchVideoVotes(videoId: String): VideoVotes = withContext(Dispatchers.IO) {
        var rydLikes = -1L
        var rydDislikes = -1L
        try {
            withTimeout(4_500L) {
                val rydReq = Request.Builder()
                    .url("https://returnyoutubedislikeapi.com/votes?videoId=$videoId")
                    .header("User-Agent", NetworkClient.USER_AGENT)
                    .header("Accept", "application/json")
                    .get()
                    .build()
                NetworkClient.probeHttpClient.newCall(rydReq).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (resp.isSuccessful && raw.startsWith("{")) {
                        val obj = JSONObject(raw)
                        rydLikes = obj.optLong("likes", -1L)
                        rydDislikes = obj.optLong("dislikes", -1L)
                    }
                }
            }
        } catch (_: Throwable) {
        }
        if (rydLikes >= 0L) {
            return@withContext VideoVotes(likes = rydLikes, dislikes = rydDislikes)
        }
        val fallbackLikes = fetchVideoLikeCountFromNext(videoId)
        VideoVotes(likes = fallbackLikes, dislikes = rydDislikes)
    }

    suspend fun fetchVideoHeatmap(videoId: String): List<Float> = withContext(Dispatchers.IO) {
        if (videoId.length != 11) return@withContext emptyList()
        synchronized(heatmapCache) { heatmapCache.get(videoId) }?.let { return@withContext it }
        val result = try {
            withTimeout(7_000L) {
                val payload = JSONObject().apply {
                    put("context", buildWebContext("en", "US"))
                    put("videoId", videoId)
                }
                val req = Request.Builder()
                    .url("https://www.youtube.com/youtubei/v1/next?prettyPrint=false")
                    .post(payload.toString().toRequestBody(JSON_MEDIA))
                    .header("User-Agent", NetworkClient.USER_AGENT)
                    .header("Accept-Language", "en-US,en;q=0.9")
                    .header("Content-Type", "application/json")
                    .header("Origin", "https://www.youtube.com")
                    .header("X-YouTube-Client-Name", "1")
                    .header("X-YouTube-Client-Version", WEB_CLIENT_VERSION)
                    .build()
                NetworkClient.probeHttpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful || raw.isBlank()) return@use emptyList()
                    val m1 = Regex("\"heatMarkerIntensityScoreNormalized\"\\s*:\\s*([0-9]+(?:\\.[0-9]+)?)")
                        .findAll(raw)
                        .mapNotNull { it.groupValues[1].toFloatOrNull()?.coerceIn(0f, 1f) }
                        .toList()
                    if (m1.size >= 8) return@use m1.take(120)
                    val m2 = Regex("\"intensityScoreNormalized\"\\s*:\\s*([0-9]+(?:\\.[0-9]+)?)")
                        .findAll(raw)
                        .mapNotNull { it.groupValues[1].toFloatOrNull()?.coerceIn(0f, 1f) }
                        .toList()
                    if (m2.size >= 8) m2.take(120) else emptyList()
                }
            }
        } catch (_: Throwable) {
            emptyList()
        }
        synchronized(heatmapCache) { heatmapCache.put(videoId, result) }
        result
    }

    suspend fun fetchVideoLikeCount(videoId: String): Long = fetchVideoVotes(videoId).likes

    private suspend fun fetchVideoLikeCountFromNext(videoId: String): Long = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("context", buildWebContext("en", "US"))
                put("videoId", videoId)
            }
            val req = Request.Builder()
                .url("https://www.youtube.com/youtubei/v1/next?prettyPrint=false")
                .post(payload.toString().toRequestBody(JSON_MEDIA))
                .header("User-Agent", NetworkClient.USER_AGENT)
                .header("Accept-Language", "en-US,en;q=0.9")
                .header("Content-Type", "application/json")
                .header("Origin", "https://www.youtube.com")
                .header("X-YouTube-Client-Name", "1")
                .header("X-YouTube-Client-Version", WEB_CLIENT_VERSION)
                .build()
            NetworkClient.probeHttpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful || raw.isBlank()) return@use -1L
                val exact = Regex("\"likeCount\"\\s*:\\s*\"?(\\d+)\"?").find(raw)?.groupValues?.get(1)?.toLongOrNull()
                if (exact != null && exact >= 0L) return@use exact
                val alongWith = Regex("along with ([0-9,\\s]+) other").find(raw)?.groupValues?.get(1)
                    ?.replace(Regex("[^0-9]"), "")?.toLongOrNull()
                if (alongWith != null && alongWith >= 0L) return@use alongWith
                val factoid = Regex("\"accessibilityText\"\\s*:\\s*\"([0-9,\\s]+) likes\"").find(raw)?.groupValues?.get(1)
                    ?.replace(Regex("[^0-9]"), "")?.toLongOrNull()
                if (factoid != null && factoid >= 0L) return@use factoid
                val toggled = Regex("\"toggledTitle\"\\s*:\\s*\"([0-9.,]+\\s*[KMB]?)\"").find(raw)?.groupValues?.get(1)
                parseCompactCount(toggled)
            }
        } catch (_: Throwable) {
            -1L
        }
    }

    private fun parseCompactCount(raw: String?): Long {
        if (raw.isNullOrBlank()) return -1L
        val clean = raw.trim().uppercase(Locale.US).replace(",", ".")
        return try {
            when {
                clean.endsWith("B") -> (clean.dropLast(1).trim().toDouble() * 1_000_000_000.0).toLong()
                clean.endsWith("M") -> (clean.dropLast(1).trim().toDouble() * 1_000_000.0).toLong()
                clean.endsWith("K") -> (clean.dropLast(1).trim().toDouble() * 1_000.0).toLong()
                clean.contains("МЛРД") -> (clean.substringBefore("МЛРД").trim().toDouble() * 1_000_000_000.0).toLong()
                clean.contains("МЛН") -> (clean.substringBefore("МЛН").trim().toDouble() * 1_000_000.0).toLong()
                clean.contains("ТЫС") -> (clean.substringBefore("ТЫС").trim().toDouble() * 1_000.0).toLong()
                else -> clean.replace(Regex("[^0-9]"), "").toLongOrNull() ?: -1L
            }
        } catch (_: Throwable) {
            -1L
        }
    }

    suspend fun fetchVideoRuMeta(videoId: String): VideoRuMeta? = withContext(Dispatchers.IO) {
        try {
            withTimeout(8_000L) {
                val payload = JSONObject().apply {
                    put("context", buildWebContext())
                    put("videoId", videoId)
                }
                val req = Request.Builder()
                    .url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
                    .post(payload.toString().toRequestBody(JSON_MEDIA))
                    .header("User-Agent", NetworkClient.USER_AGENT)
                    .header("Accept-Language", "ru-RU,ru;q=0.9")
                    .header("Content-Type", "application/json")
                    .header("Cookie", "PREF=hl=ru&gl=RU")
                    .header("Origin", "https://www.youtube.com")
                    .header("X-YouTube-Client-Name", "1")
                    .header("X-YouTube-Client-Version", WEB_CLIENT_VERSION)
                    .build()
                NetworkClient.probeHttpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful || !raw.startsWith("{")) return@use null
                    val root = JSONObject(raw)
                    val vd = root.optJSONObject("videoDetails")
                    val mf = root.optJSONObject("microformat")?.optJSONObject("playerMicroformatRenderer")
                    val title = vd?.optString("title", "").orEmpty().trim()
                    val author = vd?.optString("author", "").orEmpty().trim()
                    val channelId = vd?.optString("channelId", "").orEmpty().trim()
                    val views = vd?.optString("viewCount", "")?.toLongOrNull() ?: -1L
                    val desc = vd?.optString("shortDescription", "").orEmpty().trim()
                    val rawDate = mf?.optString("publishDate", "").orEmpty()
                        .ifBlank { mf?.optString("uploadDate", "").orEmpty() }
                    val formattedDate = formatRuDate(rawDate)
                    val heightsSet = LinkedHashSet<Int>()
                    val sd = root.optJSONObject("streamingData")
                    if (sd != null) {
                        for (arrName in listOf("adaptiveFormats", "formats")) {
                            val arr = sd.optJSONArray(arrName) ?: continue
                            for (i in 0 until arr.length()) {
                                val f = arr.optJSONObject(i) ?: continue
                                val mime = f.optString("mimeType", "").lowercase(Locale.US)
                                if (mime.isNotBlank() && !mime.startsWith("video/")) continue
                                val qLabel = f.optString("qualityLabel", "")
                                val fromLabel = Regex("^(\\d{3,4})p").find(qLabel)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                                val rawW = f.optInt("width", 0)
                                val rawH = f.optInt("height", 0)
                                val eff = when {
                                    fromLabel >= 144 -> fromLabel
                                    rawW > 0 && rawH > 0 -> minOf(rawW, rawH)
                                    else -> rawH
                                }
                                val std = when {
                                    eff >= 2000 -> 2160
                                    eff >= 1350 -> 1440
                                    eff >= 1000 -> 1080
                                    eff >= 680 -> 720
                                    eff >= 440 -> 480
                                    eff >= 320 -> 360
                                    eff >= 210 -> 240
                                    eff >= 120 -> 144
                                    else -> 0
                                }
                                if (std > 0) heightsSet.add(std)
                            }
                        }
                    }
                    val sortedHeights = heightsSet.sortedDescending()
                    val sbSpec = root.optJSONObject("storyboards")
                        ?.optJSONObject("playerStoryboardSpecRenderer")
                        ?.optString("spec", "")
                        .orEmpty()
                        .trim()
                    if (title.isBlank() && author.isBlank() && desc.isBlank() && views < 0L && sortedHeights.isEmpty() && sbSpec.isBlank()) return@use null
                    VideoRuMeta(
                        title = title,
                        author = author,
                        channelId = channelId,
                        viewCount = views,
                        likeCount = -1L,
                        uploadDate = formattedDate,
                        description = desc,
                        availableHeights = sortedHeights,
                        storyboardSpec = sbSpec
                    )
                }
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun formatRuDate(raw: String): String {
        val clean = raw.trim().take(10)
        val parts = clean.split("-")
        if (parts.size != 3) return raw.trim()
        val year = parts[0]
        val month = when (parts[1]) {
            "01" -> "янв."
            "02" -> "февр."
            "03" -> "мар."
            "04" -> "апр."
            "05" -> "мая"
            "06" -> "июн."
            "07" -> "июл."
            "08" -> "авг."
            "09" -> "сент."
            "10" -> "окт."
            "11" -> "нояб."
            "12" -> "дек."
            else -> parts[1]
        }
        val day = parts[2].toIntOrNull()?.toString() ?: parts[2]
        return "$day $month $year г."
    }

    suspend fun loadComments(videoUrl: String): CommentsPageResult = withTimeout(22_000L) {
        withContext(Dispatchers.IO) {
            val videoId = InnerTubeFallback.extractVideoId(videoUrl)
            val badges = if (videoId != null) fetchClientBadges(videoId) else emptyList()
            if (videoId != null) {
                val innerRes = try { loadCommentsViaInnerTube(videoId) } catch (_: Throwable) { null }
                if (innerRes != null && (innerRes.isDisabled || innerRes.items.isNotEmpty())) {
                    return@withContext innerRes.copy(items = applyClientBadges(innerRes.items, badges))
                }
            }
            YouTubeRepository.ensureInitialized()
            val info = CommentsInfo.getInfo(ServiceList.YouTube, videoUrl)
                ?: return@withContext CommentsPageResult(emptyList(), null, 0, true)
            if (info.isCommentsDisabled) {
                return@withContext CommentsPageResult(emptyList(), null, 0, true)
            }
            CommentsPageResult(
                items = applyClientBadges(mapComments(info.relatedItems), badges),
                nextPage = info.nextPage,
                totalCount = info.commentsCount,
                isDisabled = false
            )
        }
    }

    suspend fun loadMoreComments(videoUrl: String, nextPage: Page): CommentsPageResult = withTimeout(20_000L) {
        withContext(Dispatchers.IO) {
            val videoId = InnerTubeFallback.extractVideoId(videoUrl)
            val badges = if (videoId != null) fetchClientBadges(videoId) else emptyList()
            val u = nextPage.url.orEmpty()
            if (u.startsWith(INNERTUBE_COMMENTS_PREFIX)) {
                val tok = u.removePrefix(INNERTUBE_COMMENTS_PREFIX)
                val res = fetchCommentsByContinuation(videoId.orEmpty(), tok, isReplies = false)
                return@withContext res.copy(items = applyClientBadges(res.items, badges))
            }
            YouTubeRepository.ensureInitialized()
            val page = CommentsInfo.getMoreItems(ServiceList.YouTube, videoUrl, nextPage)
            CommentsPageResult(
                items = applyClientBadges(mapComments(page.items), badges),
                nextPage = page.nextPage,
                totalCount = -1,
                isDisabled = false
            )
        }
    }

    suspend fun loadNewestComments(videoUrl: String): CommentsPageResult? = withTimeoutOrNull(18_000L) {
        withContext(Dispatchers.IO) {
            val videoId = InnerTubeFallback.extractVideoId(videoUrl) ?: return@withContext null
            var tok = commentsNewestContCache[videoId]
            if (tok.isNullOrBlank()) {
                loadCommentsViaInnerTube(videoId)
                tok = commentsNewestContCache[videoId]
            }
            if (tok.isNullOrBlank()) return@withContext null
            val badges = fetchClientBadges(videoId)
            val res = fetchCommentsByContinuation(videoId, tok, isReplies = false)
            res.copy(items = applyClientBadges(res.items, badges))
        }
    }

    suspend fun loadCommentReplies(videoUrl: String, repliesPage: Page): CommentsPageResult = withTimeout(20_000L) {
        withContext(Dispatchers.IO) {
            val videoId = InnerTubeFallback.extractVideoId(videoUrl)
            val badges = if (videoId != null) fetchClientBadges(videoId) else emptyList()
            val u = repliesPage.url.orEmpty()
            if (u.startsWith(INNERTUBE_REPLY_PREFIX)) {
                val tok = u.removePrefix(INNERTUBE_REPLY_PREFIX)
                val res = fetchCommentsByContinuation(videoId.orEmpty(), tok, isReplies = true)
                return@withContext res.copy(items = applyClientBadges(res.items, badges))
            }
            YouTubeRepository.ensureInitialized()
            val page = CommentsInfo.getMoreItems(ServiceList.YouTube, videoUrl, repliesPage)
            CommentsPageResult(
                items = applyClientBadges(mapComments(page.items), badges),
                nextPage = page.nextPage,
                totalCount = -1,
                isDisabled = false
            )
        }
    }

    private fun loadCommentsViaInnerTube(videoId: String): CommentsPageResult? {
        var cont = commentsContCache[videoId]
        if (cont.isNullOrBlank()) {
            val payload = JSONObject().apply {
                put("context", buildWebContext())
                put("videoId", videoId)
            }
            val req = buildAuthedPostRequest(
                url = "https://www.youtube.com/youtubei/v1/next?prettyPrint=false",
                payload = payload,
                referer = "https://www.youtube.com/watch?v=$videoId",
                requireAuth = false
            ) ?: return null
            val root = NetworkClient.okHttpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful || !raw.startsWith("{")) return null
                JSONObject(raw)
            }
            captureVisitorData(root)
            cont = extractCommentsContinuationToken(root)
            if (!cont.isNullOrBlank()) {
                if (commentsContCache.size > 60) commentsContCache.clear()
                commentsContCache[videoId] = cont
            }
        }
        if (cont.isNullOrBlank()) return null
        return fetchCommentsByContinuation(videoId, cont, isReplies = false)
    }

    private fun fetchCommentsByContinuation(videoId: String, continuation: String, isReplies: Boolean): CommentsPageResult {
        val payload = JSONObject().apply {
            put("context", buildWebContext())
            put("continuation", continuation)
        }
        val req = buildAuthedPostRequest(
            url = "https://www.youtube.com/youtubei/v1/next?prettyPrint=false",
            payload = payload,
            referer = if (videoId.length == 11) "https://www.youtube.com/watch?v=$videoId" else null,
            requireAuth = false
        ) ?: return CommentsPageResult(emptyList(), null, -1, false)

        val raw = NetworkClient.okHttpClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful || !body.startsWith("{")) return CommentsPageResult(emptyList(), null, -1, false)
            body
        }
        val root = JSONObject(raw)
        captureVisitorData(root)
        if (videoId.length == 11) {
            val createParams = Regex("\"createCommentParams\"\\s*:\\s*\"([^\"]+)\"").find(raw)?.groupValues?.get(1)
            if (!createParams.isNullOrBlank()) {
                if (createCommentParamsCache.size > 60) createCommentParamsCache.clear()
                createCommentParamsCache[videoId] = createParams
            }
        }
        val commentPayloads = HashMap<String, JSONObject>()
        val toolbarStates = HashMap<String, JSONObject>()
        val surfacePayloads = HashMap<String, JSONObject>()
        val mutations = root.optJSONObject("frameworkUpdates")
            ?.optJSONObject("entityBatchUpdate")
            ?.optJSONArray("mutations")
        if (mutations != null) {
            for (i in 0 until mutations.length()) {
                val m = mutations.optJSONObject(i) ?: continue
                val key = m.optString("entityKey", "")
                val pl = m.optJSONObject("payload") ?: continue
                pl.optJSONObject("commentEntityPayload")?.let { commentPayloads[key] = it }
                pl.optJSONObject("engagementToolbarStateEntityPayload")?.let { toolbarStates[key] = it }
                pl.optJSONObject("commentSurfaceEntityPayload")?.let { surfacePayloads[key] = it }
            }
        }

        val items = ArrayList<CommentItem>()
        val seenIds = HashSet<String>()
        var nextToken: String? = null
        var totalCount = -1

        val endpoints = root.optJSONArray("onResponseReceivedEndpoints") ?: JSONArray()
        for (i in 0 until endpoints.length()) {
            val ep = endpoints.optJSONObject(i) ?: continue
            val contItems = ep.optJSONObject("reloadContinuationItemsCommand")?.optJSONArray("continuationItems")
                ?: ep.optJSONObject("appendContinuationItemsAction")?.optJSONArray("continuationItems")
                ?: continue
            for (j in 0 until contItems.length()) {
                val ci = contItems.optJSONObject(j) ?: continue
                ci.optJSONObject("commentsHeaderRenderer")?.let { hdr ->
                    val cntTxt = extractJsonText(hdr.optJSONObject("countText"))
                    val parsedCnt = parseCompactCount(cntTxt).toInt()
                    if (parsedCnt >= 0) totalCount = parsedCnt
                    if (videoId.length == 11) {
                        val subItems = hdr.optJSONObject("sortMenu")
                            ?.optJSONObject("sortFilterSubMenuRenderer")
                            ?.optJSONArray("subMenuItems")
                        if (subItems != null && subItems.length() >= 2) {
                            val newestTok = subItems.optJSONObject(1)
                                ?.optJSONObject("serviceEndpoint")
                                ?.optJSONObject("continuationCommand")
                                ?.optString("token", "")
                                .orEmpty()
                            if (newestTok.isNotBlank()) {
                                if (commentsNewestContCache.size > 60) commentsNewestContCache.clear()
                                commentsNewestContCache[videoId] = newestTok
                            }
                        }
                    }
                }
                ci.optJSONObject("continuationItemRenderer")?.let { cir ->
                    val tok = cir.optJSONObject("continuationEndpoint")
                        ?.optJSONObject("continuationCommand")
                        ?.optString("token", "")
                        .orEmpty()
                    if (tok.isNotBlank() && nextToken == null) nextToken = tok
                }
                val thread = ci.optJSONObject("commentThreadRenderer")
                if (thread != null) {
                    parseThreadItem(thread, commentPayloads, toolbarStates, surfacePayloads)?.let { parsed ->
                        if (seenIds.add(parsed.id)) items.add(parsed)
                    }
                    continue
                }
                val vmWrap = ci.optJSONObject("commentViewModel")
                if (vmWrap != null) {
                    val vm = vmWrap.optJSONObject("commentViewModel") ?: vmWrap
                    parseModernComment(vm, null, commentPayloads, toolbarStates, surfacePayloads)?.let { parsed ->
                        if (seenIds.add(parsed.id)) items.add(parsed)
                    }
                    continue
                }
                ci.optJSONObject("commentRenderer")?.let { cr ->
                    parseClassicComment(cr, null)?.let { parsed ->
                        if (seenIds.add(parsed.id)) items.add(parsed)
                    }
                }
            }
        }

        val nextPageObj = nextToken?.let { tok ->
            Page((if (isReplies) INNERTUBE_REPLY_PREFIX else INNERTUBE_COMMENTS_PREFIX) + tok)
        }
        return CommentsPageResult(
            items = items,
            nextPage = nextPageObj,
            totalCount = totalCount,
            isDisabled = false
        )
    }

    private fun parseThreadItem(
        thread: JSONObject,
        commentPayloads: Map<String, JSONObject>,
        toolbarStates: Map<String, JSONObject>,
        surfacePayloads: Map<String, JSONObject>
    ): CommentItem? {
        var repliesToken: String? = null
        val repContents = thread.optJSONObject("replies")
            ?.optJSONObject("commentRepliesRenderer")
            ?.optJSONArray("contents")
        if (repContents != null) {
            for (k in 0 until repContents.length()) {
                val tok = repContents.optJSONObject(k)
                    ?.optJSONObject("continuationItemRenderer")
                    ?.optJSONObject("continuationEndpoint")
                    ?.optJSONObject("continuationCommand")
                    ?.optString("token", "")
                    .orEmpty()
                if (tok.isNotBlank()) {
                    repliesToken = tok
                    break
                }
            }
        }
        val vm = thread.optJSONObject("commentViewModel")?.optJSONObject("commentViewModel")
        if (vm != null) {
            return parseModernComment(vm, repliesToken, commentPayloads, toolbarStates, surfacePayloads)
        }
        val classic = thread.optJSONObject("comment")?.optJSONObject("commentRenderer")
        if (classic != null) {
            return parseClassicComment(classic, repliesToken)
        }
        return null
    }

    private fun parseModernComment(
        vm: JSONObject,
        repliesToken: String?,
        commentPayloads: Map<String, JSONObject>,
        toolbarStates: Map<String, JSONObject>,
        surfacePayloads: Map<String, JSONObject>
    ): CommentItem? {
        val commentKey = vm.optString("commentKey", "")
        val payload = commentPayloads[commentKey] ?: return null
        val props = payload.optJSONObject("properties")
        val authorObj = payload.optJSONObject("author")
        val toolbar = payload.optJSONObject("toolbar")
        val text = props?.optJSONObject("content")?.optString("content", "").orEmpty().trim()
        if (text.isBlank()) return null

        val cid = props?.optString("commentId", "").orEmpty().ifBlank { vm.optString("commentId", "c_${text.hashCode()}") }
        val author = authorObj?.optString("displayName", "").orEmpty().ifBlank { "Пользователь" }
        val rawChId = authorObj?.optString("channelId", "").orEmpty().trim()
        val authorUrl = if (rawChId.startsWith("UC")) "https://www.youtube.com/channel/$rawChId" else null
        val avatar = authorObj?.optString("avatarThumbnailUrl", "")?.trim()?.takeIf { it.startsWith("http") }
        val dateText = props?.optString("publishedTime", "").orEmpty()
        val isPinned = vm.optString("pinnedText", "").isNotBlank()
        val isUploader = authorObj?.optBoolean("isCreator", false) == true
        val isVerified = authorObj?.optBoolean("isVerified", false) == true || authorObj?.optBoolean("isArtist", false) == true
        val sponsorA11y = authorObj?.optString("sponsorBadgeA11y", "").orEmpty().trim()
        val isMember = sponsorA11y.isNotBlank() || authorObj?.optString("sponsorBadgeUrl", "").orEmpty().isNotBlank()

        val stateObj = toolbarStates[vm.optString("toolbarStateKey", "")]
        val likeState = stateObj?.optString("likeState", "").orEmpty()
        val heartState = stateObj?.optString("heartState", "").orEmpty()
        val myReaction = when (likeState) {
            "TOOLBAR_LIKE_STATE_LIKED" -> 1
            "TOOLBAR_LIKE_STATE_DISLIKED" -> -1
            else -> 0
        }
        val isHearted = heartState == "TOOLBAR_HEART_STATE_HEARTED" ||
            toolbar?.optString("heartActiveTooltip", "").orEmpty().isNotBlank()

        val likeCountText = toolbar?.optString("likeCountNotliked", "").orEmpty()
            .ifBlank { toolbar?.optString("likeCountLiked", "").orEmpty() }
            .trim()
        val likeCount = parseCompactCount(likeCountText).toInt().coerceAtLeast(0)
        val replyCount = parseCompactCount(toolbar?.optString("replyCount", "")).toInt().coerceAtLeast(0)

        val surface = surfacePayloads[vm.optString("commentSurfaceKey", "")]
        val surfaceStr = surface?.toString().orEmpty()
        val likeTok = extractActionToken(surface?.optJSONObject("likeCommand"))
        val unlikeTok = extractActionToken(surface?.optJSONObject("unlikeCommand"))
        val dislikeTok = extractActionToken(surface?.optJSONObject("dislikeCommand"))
        val undislikeTok = extractActionToken(surface?.optJSONObject("undislikeCommand"))
        val replyParams = Regex("\"createCommentReplyParams\"\\s*:\\s*\"([^\"]+)\"").find(surfaceStr)?.groupValues?.get(1)
            ?: Regex("\"createCommentReplyParams\"\\s*:\\s*\"([^\"]+)\"").find(vm.toString())?.groupValues?.get(1)

        return CommentItem(
            id = cid,
            author = author,
            authorUrl = authorUrl,
            avatarUrl = avatar,
            text = text,
            dateText = dateText,
            likeCount = likeCount,
            likeCountText = likeCountText,
            isPinned = isPinned,
            isHearted = isHearted,
            replyCount = replyCount,
            repliesPage = repliesToken?.let { Page(INNERTUBE_REPLY_PREFIX + it) },
            isUploader = isUploader,
            isVerified = isVerified,
            isMember = isMember,
            memberBadgeText = if (isMember) sponsorA11y.ifBlank { "Спонсор" } else "",
            likeToken = likeTok,
            removeLikeToken = unlikeTok,
            dislikeToken = dislikeTok,
            removeDislikeToken = undislikeTok,
            replyParams = replyParams,
            myReaction = myReaction
        )
    }

    private fun parseClassicComment(cr: JSONObject, repliesToken: String?): CommentItem? {
        val text = extractJsonText(cr.optJSONObject("contentText")).trim()
        if (text.isBlank()) return null
        val cid = cr.optString("commentId", "").ifBlank { "c_${text.hashCode()}" }
        val author = extractJsonText(cr.optJSONObject("authorText")).ifBlank { "Пользователь" }
        val chId = cr.optJSONObject("authorEndpoint")?.optJSONObject("browseEndpoint")?.optString("browseId", "").orEmpty()
        val authorUrl = if (chId.startsWith("UC")) "https://www.youtube.com/channel/$chId" else null
        val thumbs = cr.optJSONObject("authorThumbnail")?.optJSONArray("thumbnails")
        var avatar: String? = null
        if (thumbs != null && thumbs.length() > 0) {
            val u = thumbs.optJSONObject(thumbs.length() - 1)?.optString("url", "").orEmpty().trim()
            if (u.startsWith("http")) avatar = u else if (u.startsWith("//")) avatar = "https:$u"
        }
        val dateText = extractJsonText(cr.optJSONObject("publishedTimeText"))
        val isPinned = cr.optJSONObject("pinnedCommentBadge") != null
        val isUploader = cr.optBoolean("authorIsChannelOwner", false)
        val badgeStr = cr.optJSONObject("authorCommentBadge")?.toString().orEmpty()
        val isVerified = badgeStr.contains("CHECK", true) || badgeStr.contains("OFFICIAL_ARTIST", true)
        val isMember = cr.optJSONObject("sponsorCommentBadge") != null
        val likeTxt = extractJsonText(cr.optJSONObject("voteCount"))
        val likeCount = parseCompactCount(likeTxt).toInt().coerceAtLeast(0)
        val replyCount = cr.optInt("replyCount", 0).coerceAtLeast(0)
        val actionBar = cr.optJSONObject("actionButtons")?.optJSONObject("commentActionButtonsRenderer")
        val isHearted = actionBar?.optJSONObject("creatorHeart") != null
        val likeBtn = actionBar?.optJSONObject("likeButton")?.optJSONObject("toggleButtonRenderer")
        val dislikeBtn = actionBar?.optJSONObject("dislikeButton")?.optJSONObject("toggleButtonRenderer")
        val myReaction = when {
            likeBtn?.optBoolean("isToggled", false) == true -> 1
            dislikeBtn?.optBoolean("isToggled", false) == true -> -1
            else -> 0
        }
        val likeTok = extractActionToken(likeBtn?.optJSONObject("defaultServiceEndpoint"))
        val unlikeTok = extractActionToken(likeBtn?.optJSONObject("toggledServiceEndpoint"))
        val dislikeTok = extractActionToken(dislikeBtn?.optJSONObject("defaultServiceEndpoint"))
        val undislikeTok = extractActionToken(dislikeBtn?.optJSONObject("toggledServiceEndpoint"))
        val replyParams = Regex("\"createCommentReplyParams\"\\s*:\\s*\"([^\"]+)\"").find(actionBar?.toString().orEmpty())?.groupValues?.get(1)

        return CommentItem(
            id = cid,
            author = author,
            authorUrl = authorUrl,
            avatarUrl = avatar,
            text = text,
            dateText = dateText,
            likeCount = likeCount,
            likeCountText = likeTxt,
            isPinned = isPinned,
            isHearted = isHearted,
            replyCount = replyCount,
            repliesPage = repliesToken?.let { Page(INNERTUBE_REPLY_PREFIX + it) },
            isUploader = isUploader,
            isVerified = isVerified,
            isMember = isMember,
            memberBadgeText = if (isMember) "Спонсор" else "",
            likeToken = likeTok,
            removeLikeToken = unlikeTok,
            dislikeToken = dislikeTok,
            removeDislikeToken = undislikeTok,
            replyParams = replyParams,
            myReaction = myReaction
        )
    }

    private fun extractActionToken(node: JSONObject?): String? {
        if (node == null) return null
        return Regex("\"action\"\\s*:\\s*\"([^\"]+)\"").find(node.toString())?.groupValues?.get(1)
    }

    private fun extractCommentsContinuationToken(root: JSONObject): String? {
        var found: String? = null
        fun scan(node: Any?, inComments: Boolean, depth: Int) {
            if (found != null || node == null || depth > 22) return
            when (node) {
                is JSONObject -> {
                    val targetId = node.optString("targetId", "")
                    val secId = node.optString("sectionIdentifier", "")
                    val nowComments = inComments || targetId.contains("comment", true) || secId.contains("comment", true)
                    if (nowComments) {
                        val tok = node.optJSONObject("continuationCommand")?.optString("token", "").orEmpty()
                        if (tok.isNotBlank()) {
                            found = tok
                            return
                        }
                    }
                    val keys = node.keys()
                    while (keys.hasNext()) {
                        scan(node.opt(keys.next()), nowComments, depth + 1)
                    }
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) scan(node.opt(i), inComments, depth + 1)
                }
            }
        }
        scan(root, false, 0)
        return found
    }

    private fun extractJsonText(obj: JSONObject?): String {
        if (obj == null) return ""
        val simple = obj.optString("simpleText", "").trim()
        if (simple.isNotEmpty()) return simple
        val runs = obj.optJSONArray("runs") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until runs.length()) sb.append(runs.optJSONObject(i)?.optString("text", "").orEmpty())
        return sb.toString().trim()
    }

    private fun mapComments(items: List<CommentsInfoItem>?): List<CommentItem> {
        if (items == null) return emptyList()
        val list = ArrayList<CommentItem>(items.size)
        for (c in items) {
            val cleanText = cleanHtml(c.commentText?.content)
            if (cleanText.isBlank()) continue
            val avatar = c.uploaderAvatars.maxByOrNull { it.width }?.url
                ?: c.uploaderAvatars.lastOrNull()?.url
            val cid = c.commentId?.takeIf { it.isNotBlank() }
                ?: "${c.uploaderName}_${cleanText.hashCode()}"
            val likes = c.likeCount.coerceAtLeast(0)
            val likeTxt = c.textualLikeCount?.takeIf { it.isNotBlank() }
                ?: if (likes > 0) formatShortCount(likes.toLong()) else ""
            list.add(
                CommentItem(
                    id = cid,
                    author = c.uploaderName?.takeIf { it.isNotBlank() } ?: "Пользователь",
                    authorUrl = c.uploaderUrl?.takeIf { it.isNotBlank() },
                    avatarUrl = avatar,
                    text = cleanText,
                    dateText = c.textualUploadDate.orEmpty(),
                    likeCount = likes,
                    likeCountText = likeTxt,
                    isPinned = c.isPinned,
                    isHearted = c.isHeartedByUploader,
                    replyCount = c.replyCount.coerceAtLeast(0),
                    repliesPage = c.replies,
                    isVerified = c.isUploaderVerified
                )
            )
        }
        return list
    }

    private fun cleanHtml(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return raw
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)</p>"), "\n")
            .replace(Regex("<[^>]+>"), "")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&nbsp;", " ")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
    }

    fun formatShortCount(count: Long): String {
        if (count <= 0L) return ""
        return when {
            count >= 1_000_000_000L -> String.format(Locale.US, "%.1f млрд", count / 1_000_000_000.0)
            count >= 1_000_000L -> String.format(Locale.US, "%.1f млн", count / 1_000_000.0)
            count >= 1_000L -> String.format(Locale.US, "%.1f тыс.", count / 1_000.0)
            else -> count.toString()
        }
    }
}
