package com.nothingtube.app.ui.shorts

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.nothingtube.app.R
import com.nothingtube.app.data.AppSettings
import com.nothingtube.app.data.CommentItem
import com.nothingtube.app.data.GoogleSyncApi
import com.nothingtube.app.data.InnerTubeFallback
import com.nothingtube.app.data.VideoCardItem
import com.nothingtube.app.data.VideoDownloadManager
import com.nothingtube.app.data.VideoQualityOption
import com.nothingtube.app.data.VideoRuMeta
import com.nothingtube.app.data.WatchHistoryManager
import com.nothingtube.app.data.YouTubeAuthManager
import com.nothingtube.app.data.YouTubeInteractionsApi
import com.nothingtube.app.data.YouTubeRepository
import com.nothingtube.app.ui.components.NothingPillTag
import com.nothingtube.app.ui.components.YouTubeAvatar
import com.nothingtube.app.ui.player.YouTubeCommentsSheet
import com.nothingtube.app.ui.theme.NothingColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import org.schabi.newpipe.extractor.Page
import java.io.ByteArrayInputStream
import java.util.Locale

data class ShortPlaybackState(
    val isReady: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = true,
    val currentSec: Float = 0f,
    val durationSec: Float = 0f,
    val channelId: String = ""
)

private class ShortWebSlot(
    val videoId: String,
    val container: FrameLayout,
    val webView: WebView,
    val userAgent: String
) {
    var isActive: Boolean = false
    var extractedStreams: List<VideoQualityOption> = emptyList()
}

private class ShortsPreloadPool(
    private val context: Context,
    private val onState: (String, ShortPlaybackState) -> Unit,
    private val onMeta: (String, VideoRuMeta) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val slots = LinkedHashMap<String, ShortWebSlot>()
    private var activeId: String? = null
    private var globalMuted: Boolean = false

    private var pendingPreloadTask: Runnable? = null
    private val adHosts = listOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "pagead",
        "adservice.google",
        "/api/stats/ads",
        "/youtubei/v1/log_event",
        "/ptracking"
    )
    private val junkHosts = listOf(
        "i.ytimg.com",
        "yt3.ggpht.com",
        "yt3.googleusercontent.com",
        "fonts.gstatic.com",
        "fonts.googleapis.com",
        "/api/stats/qoe",
        "/api/stats/atr",
        "/api/stats/playback",
        "/youtubei/v1/guide",
        "/youtubei/v1/browse",
        "/youtubei/v1/feedback",
        "/pcs/activeview",
        "/generate_204",
        "/youtubei/v1/reel",
        "/youtubei/v1/account",
        "/youtubei/v1/notification",
        "/youtubei/v1/updated_metadata",
        "/youtubei/v1/att/",
        "/api/timedtext",
        "play.google.com/log",
        "gstatic.com/cv/"
    )

    private fun triggerPendingPreloadNow() {
        val task = pendingPreloadTask ?: return
        pendingPreloadTask = null
        mainHandler.removeCallbacks(task)
        task.run()
    }

    fun getOrCreateContainer(videoId: String): FrameLayout {
        val slot = ensureSlot(videoId, active = (videoId == activeId))
        return slot.container
    }

    fun getExtractedStreams(videoId: String): List<VideoQualityOption> {
        return slots[videoId]?.extractedStreams.orEmpty()
    }

    fun syncWindow(currentIndex: Int, items: List<VideoCardItem>) {
        val keepIds = LinkedHashSet<String>()
        val curId = items.getOrNull(currentIndex)?.let { InnerTubeFallback.extractVideoId(it.url) }
        activeId = curId

        pendingPreloadTask?.let { mainHandler.removeCallbacks(it) }
        pendingPreloadTask = null
        val prevId = items.getOrNull(currentIndex - 1)?.let { InnerTubeFallback.extractVideoId(it.url) }
        val nextId = items.getOrNull(currentIndex + 1)?.let { InnerTubeFallback.extractVideoId(it.url) }
        if (curId != null) {
            keepIds.add(curId)
            ensureSlot(curId, active = true)
        }
        if (prevId != null && slots.containsKey(prevId)) {
            keepIds.add(prevId)
        }
        if (nextId != null) {
            keepIds.add(nextId)
            if (!slots.containsKey(nextId)) {
                val expectedActive = curId
                val task = Runnable {
                    if (activeId == expectedActive && !slots.containsKey(nextId)) {
                        ensureSlot(nextId, active = false)
                    }
                }
                pendingPreloadTask = task
                mainHandler.postDelayed(task, 140L)
            }
        }

        for ((vid, slot) in slots) {
            val shouldBeActive = (vid == curId)
            if (slot.isActive != shouldBeActive) {
                slot.isActive = shouldBeActive
                evalJs(slot.webView, "if(window.__ntSetShortActive) window.__ntSetShortActive($shouldBeActive);")
            }
        }

        val toEvict = slots.keys.filter { it !in keepIds }
        for (vid in toEvict) {
            slots.remove(vid)?.let { destroySlot(it) }
        }
    }

    fun setScrolling(scrolling: Boolean) {
        for (slot in slots.values) {
            evalJs(slot.webView, "window.__ntShScrolling=$scrolling;")
        }
    }

    fun togglePlay(videoId: String) {
        val slot = slots[videoId] ?: return
        evalJs(slot.webView, "if(window.__ntShortTogglePlay) window.__ntShortTogglePlay();")
    }

    fun seekTo(videoId: String, sec: Float) {
        val slot = slots[videoId] ?: return
        evalJs(slot.webView, "if(window.__ntShortSeekTo) window.__ntShortSeekTo(${sec.coerceAtLeast(0f)});")
    }

    fun setRate(videoId: String, rate: Float) {
        val slot = slots[videoId] ?: return
        evalJs(slot.webView, "if(window.__ntShortSetRate) window.__ntShortSetRate($rate);")
    }

    fun setMuted(muted: Boolean) {
        globalMuted = muted
        for (slot in slots.values) {
            evalJs(slot.webView, "if(window.__ntShortSetMuted) window.__ntShortSetMuted($muted);")
        }
    }

    fun setAiEnhance(mode: String, strength: Float) {
        val safeMode = if (mode in listOf("off", "auto", "sharp", "vivid")) mode else "off"
        val safeStr = strength.coerceIn(0.2f, 1.0f)
        for (slot in slots.values) {
            evalJs(slot.webView, "window.__ntAiMode='$safeMode';window.__ntAiStrength=$safeStr;if(window.__ntShApplyAi) window.__ntShApplyAi('$safeMode',$safeStr);")
        }
    }

    fun pauseAll() {
        for (slot in slots.values) {
            slot.isActive = false
            evalJs(slot.webView, "if(window.__ntSetShortActive) window.__ntSetShortActive(false);")
        }
    }

    fun releaseAll() {
        pendingPreloadTask?.let { mainHandler.removeCallbacks(it) }
        pendingPreloadTask = null
        val all = slots.values.toList()
        slots.clear()
        for (s in all) destroySlot(s)
    }

    private fun evalJs(wv: WebView, js: String) {
        wv.post { wv.evaluateJavascript(js, null) }
    }

    private fun destroySlot(slot: ShortWebSlot) {
        try {
            (slot.container.parent as? ViewGroup)?.removeView(slot.container)
            slot.webView.stopLoading()
            slot.webView.loadUrl("about:blank")
            slot.webView.removeAllViews()
            slot.webView.destroy()
        } catch (_: Throwable) {
        }
    }

    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    private fun ensureSlot(videoId: String, active: Boolean): ShortWebSlot {
        slots[videoId]?.let { return it }

        val root = LayoutInflater.from(context)
            .inflate(R.layout.nothing_web_container, null, false) as FrameLayout
        root.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        val wv = root.findViewById<WebView>(R.id.nothing_web_view)
        wv.layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )

        val cleanUa = wv.settings.userAgentString
            .replace("; wv)", ")")
            .replace("Version/4.0 ", "")

        val slot = ShortWebSlot(videoId, root, wv, cleanUa).apply { isActive = active }
        slots[videoId] = slot

        wv.apply {
            setBackgroundColor(AndroidColor.BLACK)
            setInitialScale(0)
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            overScrollMode = WebView.OVER_SCROLL_NEVER
            setOnTouchListener { _, _ -> true }

            val cm = CookieManager.getInstance()
            cm.setAcceptCookie(true)
            cm.setAcceptThirdPartyCookies(this, true)
            val existingYtCookies = cm.getCookie("https://m.youtube.com") ?: ""
            if (!existingYtCookies.contains("SOCS=")) {
                cm.setCookie(
                    "https://.youtube.com",
                    "SOCS=CAESEwgDEgk2MTg5MjY3ODQaAnJ1IAEaBgiA_LyaBg; Path=/; Domain=.youtube.com; Secure"
                )
            }
            cm.setCookie(
                "https://.youtube.com",
                "PREF=hl=ru&gl=RU; Path=/; Domain=.youtube.com; Secure"
            )

            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            settings.mediaPlaybackRequiresUserGesture = false
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = false
            settings.textZoom = 100
            settings.setSupportZoom(false)
            settings.builtInZoomControls = false
            settings.blockNetworkImage = true
            settings.loadsImagesAutomatically = false
            settings.userAgentString = cleanUa

            addJavascriptInterface(object {
                @JavascriptInterface
                fun onState(jsonStr: String) {
                    try {
                        val j = JSONObject(jsonStr)
                        val st = ShortPlaybackState(
                            isReady = j.optBoolean("ready", false),
                            isPlaying = j.optBoolean("playing", false),
                            isBuffering = j.optBoolean("buffering", true),
                            currentSec = j.optDouble("cur", 0.0).toFloat(),
                            durationSec = j.optDouble("dur", 0.0).toFloat(),
                            channelId = j.optString("cid", "")
                        )
                        mainHandler.post {
                            if (st.isReady && videoId == activeId) {
                                triggerPendingPreloadNow()
                            }
                            onState(videoId, st)
                        }
                    } catch (_: Throwable) {
                    }
                }

                @JavascriptInterface
                fun onMeta(jsonStr: String) {
                    try {
                        val j = JSONObject(jsonStr)
                        val meta = VideoRuMeta(
                            title = j.optString("title", "").trim(),
                            author = j.optString("author", "").trim(),
                            channelId = j.optString("cid", "").trim(),
                            viewCount = j.optString("views", "").toLongOrNull() ?: -1L,
                            uploadDate = YouTubeInteractionsApi.formatRuDate(j.optString("date", "")),
                            description = j.optString("desc", "").trim()
                        )
                        mainHandler.post { onMeta(videoId, meta) }
                    } catch (_: Throwable) {
                    }
                }

                @JavascriptInterface
                fun onStreams(jsonStr: String) {
                    try {
                        val parsed = parseShortStreams(jsonStr, cleanUa)
                        if (parsed.isNotEmpty()) {
                            slot.extractedStreams = parsed
                        }
                    } catch (_: Throwable) {
                    }
                }
            }, "ShortBridge")

            webChromeClient = object : WebChromeClient() {
                override fun getDefaultVideoPoster(): Bitmap {
                    return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
                }
            }

            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?
                ): WebResourceResponse? {
                    val u = request?.url?.toString() ?: return null
                    if (u.contains("/youtubei/v1/next", ignoreCase = true)) {
                        return WebResourceResponse(
                            "application/json",
                            "utf-8",
                            ByteArrayInputStream("{}".toByteArray())
                        )
                    }
                    if (junkHosts.any { u.contains(it, ignoreCase = true) } ||
                        (AppSettings.autoSkipAds.value && adHosts.any { u.contains(it, ignoreCase = true) })
                    ) {
                        return WebResourceResponse(
                            "text/plain",
                            "utf-8",
                            ByteArrayInputStream(ByteArray(0))
                        )
                    }
                    return super.shouldInterceptRequest(view, request)
                }

                override fun onPageCommitVisible(view: WebView?, url: String?) {
                    super.onPageCommitVisible(view, url)
                    view?.evaluateJavascript(
                        "window.__ntShortActive=${slot.isActive};window.__ntShortMuted=$globalMuted;window.__ntAiMode='${AppSettings.aiEnhanceMode.value}';window.__ntAiStrength=${AppSettings.aiEnhanceStrength.value};$SHORTS_JS",
                        null
                    )
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    view?.evaluateJavascript(
                        "window.__ntShortActive=${slot.isActive};window.__ntShortMuted=$globalMuted;window.__ntAiMode='${AppSettings.aiEnhanceMode.value}';window.__ntAiStrength=${AppSettings.aiEnhanceStrength.value};$SHORTS_JS",
                        null
                    )
                }
            }

            loadUrl(
                "https://m.youtube.com/watch?v=$videoId&hl=ru&gl=RU",
                mapOf("Accept-Language" to "ru-RU,ru;q=0.9")
            )
        }
        return slot
    }
}

@OptIn(ExperimentalFoundationApi::class)
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun ShortsPlayerScreen(
    items: List<VideoCardItem>,
    initialIndex: Int = 0,
    isLoading: Boolean = false,
    errorText: String? = null,
    showBackButton: Boolean = true,
    showRefreshButton: Boolean = false,
    hasBottomNavBar: Boolean = false,
    onBack: () -> Unit = {},
    onRefresh: () -> Unit = {},
    onNeedMore: () -> Unit = {},
    onOpenChannel: (channelUrl: String?, channelName: String, avatarUrl: String?, sourceVideoUrl: String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val videoReactions by WatchHistoryManager.videoReactions.collectAsState()
    val commentReactions by WatchHistoryManager.commentReactions.collectAsState()
    val subscriptions by WatchHistoryManager.subscriptions.collectAsState()
    val aiEnhanceMode by AppSettings.aiEnhanceMode.collectAsState()
    val aiEnhanceStrength by AppSettings.aiEnhanceStrength.collectAsState()
    val isYtShorts = com.nothingtube.app.data.UiStyleManager.uiPreset.collectAsState().value == "youtube"
    val adaptiveShorts = com.nothingtube.app.ui.theme.rememberAdaptiveLayout()
    val watchLaterKeys by com.nothingtube.app.data.UserLibraryManager.watchLaterKeys.collectAsState()

    val statesMap = remember { mutableStateMapOf<String, ShortPlaybackState>() }
    val ruMetaMap = remember { mutableStateMapOf<String, VideoRuMeta>() }
    val likeCountsMap = remember { mutableStateMapOf<String, Long>() }
    var isMuted by remember { mutableStateOf(false) }
    var statusToast by remember { mutableStateOf<String?>(null) }

    var descSheetVideoId by remember { mutableStateOf<String?>(null) }
    var descSheetItem by remember { mutableStateOf<VideoCardItem?>(null) }

    var commentsVideoUrl by remember { mutableStateOf<String?>(null) }
    var comments by remember { mutableStateOf(emptyList<CommentItem>()) }
    var commentsNextPage by remember { mutableStateOf<Page?>(null) }
    var commentsTotalCount by remember { mutableStateOf(-1) }
    var commentsDisabled by remember { mutableStateOf(false) }
    var commentsLoading by remember { mutableStateOf(false) }
    var commentsLoadingMore by remember { mutableStateOf(false) }
    var commentsError by remember { mutableStateOf<String?>(null) }
    val webFallbackIds = remember { mutableStateMapOf<String, Boolean>() }
    val forceWebShorts by com.nothingtube.app.data.DevModeManager.forceWebPlayer.collectAsState()
    var activeExoVideoId by remember { mutableStateOf<String?>(null) }
    var activeExoResizeMode by remember { mutableStateOf(AspectRatioFrameLayout.RESIZE_MODE_ZOOM) }

    val shortsExoPlayer = remember {
        val audioAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(6_000, 18_000, 200, 800)
            .setBackBuffer(4_000, true)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
        ExoPlayer.Builder(context)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttrs, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
            .apply {
                repeatMode = Player.REPEAT_MODE_ONE
                playWhenReady = true
            }
    }

    DisposableEffect(shortsExoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                val vid = activeExoVideoId ?: return
                val prev = statesMap[vid] ?: ShortPlaybackState()
                statesMap[vid] = prev.copy(
                    isReady = prev.isReady || playbackState == Player.STATE_READY,
                    isBuffering = playbackState == Player.STATE_BUFFERING,
                    isPlaying = shortsExoPlayer.isPlaying
                )
            }

            override fun onRenderedFirstFrame() {
                val vid = activeExoVideoId ?: return
                val prev = statesMap[vid] ?: ShortPlaybackState()
                statesMap[vid] = prev.copy(
                    isReady = true,
                    isBuffering = false,
                    isPlaying = shortsExoPlayer.isPlaying
                )
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                val vid = activeExoVideoId ?: return
                val prev = statesMap[vid] ?: ShortPlaybackState()
                statesMap[vid] = prev.copy(isPlaying = isPlaying)
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    activeExoResizeMode = if (videoSize.height >= videoSize.width) {
                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    } else {
                        AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val vid = activeExoVideoId ?: return
                com.nothingtube.app.data.NetworkClient.log("Shorts EXO ERR ($vid): ${error.errorCodeName} -> WebView")
                try { shortsExoPlayer.stop() } catch (_: Throwable) {}
                webFallbackIds[vid] = true
            }
        }
        shortsExoPlayer.addListener(listener)
        onDispose { shortsExoPlayer.removeListener(listener) }
    }

    LaunchedEffect(isMuted) {
        shortsExoPlayer.volume = if (isMuted) 0f else 1f
    }

    LaunchedEffect(activeExoVideoId, webFallbackIds[activeExoVideoId], forceWebShorts) {
        val vid = activeExoVideoId ?: return@LaunchedEffect
        if (forceWebShorts || webFallbackIds[vid] == true) return@LaunchedEffect
        while (activeExoVideoId == vid && !forceWebShorts && webFallbackIds[vid] != true) {
            val durMs = shortsExoPlayer.duration
            val posMs = shortsExoPlayer.currentPosition.coerceAtLeast(0L)
            val durSec = if (durMs > 0L && durMs != C.TIME_UNSET) durMs / 1000f else 0f
            val curSec = posMs / 1000f
            val ready = shortsExoPlayer.playbackState == Player.STATE_READY || curSec > 0.05f
            val buf = shortsExoPlayer.playbackState == Player.STATE_BUFFERING
            val playing = shortsExoPlayer.isPlaying
            val prev = statesMap[vid]
            if (prev == null ||
                prev.isReady != ready ||
                prev.isPlaying != playing ||
                prev.isBuffering != buf ||
                kotlin.math.abs(prev.durationSec - durSec) >= 0.4f ||
                kotlin.math.abs(prev.currentSec - curSec) >= 0.18f
            ) {
                statesMap[vid] = (prev ?: ShortPlaybackState()).copy(
                    isReady = ready || (prev?.isReady == true && durSec > 0f),
                    isPlaying = playing,
                    isBuffering = buf,
                    currentSec = curSec,
                    durationSec = durSec
                )
            }
            delay(200L)
        }
    }

    val pool = remember {
        ShortsPreloadPool(
            context = context,
            onState = { vid, st ->
                val prev = statesMap[vid]
                if (prev == null ||
                    prev.isReady != st.isReady ||
                    prev.isPlaying != st.isPlaying ||
                    prev.isBuffering != st.isBuffering ||
                    prev.channelId != st.channelId ||
                    kotlin.math.abs(prev.durationSec - st.durationSec) >= 0.5f ||
                    kotlin.math.abs(prev.currentSec - st.currentSec) >= 0.2f
                ) {
                    statesMap[vid] = st
                }
            },
            onMeta = { vid, meta ->
                val old = ruMetaMap[vid]
                ruMetaMap[vid] = VideoRuMeta(
                    title = meta.title.ifBlank { old?.title.orEmpty() },
                    author = meta.author.ifBlank { old?.author.orEmpty() },
                    channelId = meta.channelId.ifBlank { old?.channelId.orEmpty() },
                    viewCount = if (meta.viewCount >= 0L) meta.viewCount else (old?.viewCount ?: -1L),
                    likeCount = if (meta.likeCount >= 0L) meta.likeCount else (old?.likeCount ?: -1L),
                    uploadDate = meta.uploadDate.ifBlank { old?.uploadDate.orEmpty() },
                    description = meta.description.ifBlank { old?.description.orEmpty() }
                )
            }
        )
    }

    LaunchedEffect(aiEnhanceMode, aiEnhanceStrength) {
        pool.setAiEnhance(aiEnhanceMode, aiEnhanceStrength)
    }

    DisposableEffect(Unit) {
        onDispose {
            try { shortsExoPlayer.release() } catch (_: Throwable) {}
            pool.releaseAll()
        }
    }

    LaunchedEffect(statusToast) {
        if (statusToast != null) {
            delay(2000L)
            statusToast = null
        }
    }

    BackHandler(enabled = showBackButton || commentsVideoUrl != null || descSheetVideoId != null) {
        when {
            descSheetVideoId != null -> descSheetVideoId = null
            commentsVideoUrl != null -> commentsVideoUrl = null
            showBackButton -> onBack()
        }
    }

    fun openCommentsFor(videoUrl: String) {
        descSheetVideoId = null
        commentsVideoUrl = videoUrl
        comments = emptyList()
        commentsNextPage = null
        commentsTotalCount = -1
        commentsDisabled = false
        commentsError = null
        commentsLoading = true
        scope.launch {
            try {
                val res = YouTubeInteractionsApi.loadComments(videoUrl)
                comments = res.items
                commentsNextPage = res.nextPage
                commentsTotalCount = res.totalCount
                commentsDisabled = res.isDisabled
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                commentsError = t.message ?: "Не удалось загрузить комментарии"
            } finally {
                commentsLoading = false
            }
        }
    }

    fun startShortDownload(item: VideoCardItem, videoId: String, resolvedTitle: String) {
        statusToast = "Поиск потока для скачивания..."
        scope.launch {
            try {
                val cachedQs = YouTubeRepository.getCachedStream(item.url)?.qualities.orEmpty()
                val webQs = pool.getExtractedStreams(videoId)
                val allQs = cachedQs.ifEmpty { webQs }.ifEmpty { YouTubeRepository.loadStreamDetails(item.url).qualities }
                val chosen = allQs.firstOrNull { it.height in 480..1080 }
                    ?: allQs.firstOrNull { it.height >= 144 }
                    ?: allQs.firstOrNull()
                if (chosen != null) {
                    VideoDownloadManager.startDownload(
                        context = context,
                        title = resolvedTitle,
                        quality = chosen,
                        userAgent = chosen.userAgent,
                        videoId = videoId
                    )
                    statusToast = "Загрузка ${chosen.label} запущена"
                } else {
                    statusToast = "Не удалось получить поток"
                }
            } catch (_: Throwable) {
                statusToast = "Не удалось скачать Short"
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (items.isEmpty()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize().padding(24.dp)
            ) {
                if (isLoading) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(
                            color = NothingColors.Red,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(34.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "ЗАГРУЗКА SHORTS...",
                            color = Color.White,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            letterSpacing = 1.4.sp
                        )
                    }
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = errorText ?: "Shorts пока не загружены",
                            color = Color(0xFFB0B0BA),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        NothingPillTag(text = "ОБНОВИТЬ", accent = true, onClick = onRefresh)
                    }
                }
            }
        } else {
            val safeStart = initialIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
            val pagerState = rememberPagerState(initialPage = safeStart, pageCount = { items.size })

            LaunchedEffect(pagerState.isScrollInProgress) {
                pool.setScrolling(pagerState.isScrollInProgress)
            }

            val activeShortItemNow = items.getOrNull(pagerState.currentPage)
            val activeShortVidNow = activeShortItemNow?.let { InnerTubeFallback.extractVideoId(it.url) ?: it.id }
            val activeUsesWebNow = activeShortVidNow != null && (forceWebShorts || webFallbackIds[activeShortVidNow] == true)
            LaunchedEffect(activeShortVidNow, activeUsesWebNow, items.size) {
                if (activeUsesWebNow) {
                    try { shortsExoPlayer.stop() } catch (_: Throwable) {}
                    pool.syncWindow(pagerState.currentPage, items)
                }
            }

            LaunchedEffect(pagerState.currentPage, items.size, forceWebShorts) {
                val cur = pagerState.currentPage
                val curItem = items.getOrNull(cur)
                val curVid = curItem?.let { InnerTubeFallback.extractVideoId(it.url) ?: it.id }
                activeExoVideoId = curVid
                if (!forceWebShorts) {
                    for (off in 1..2) {
                        items.getOrNull(cur + off)?.url?.let { YouTubeRepository.prefetchStreamAsync(it) }
                    }
                }
                if (curItem != null && curVid != null) {
                    if (forceWebShorts || webFallbackIds[curVid] == true) {
                        try { shortsExoPlayer.stop() } catch (_: Throwable) {}
                        pool.syncWindow(cur, items)
                    } else {
                        pool.pauseAll()
                        try {
                            shortsExoPlayer.stop()
                            shortsExoPlayer.clearMediaItems()
                            shortsExoPlayer.setPlaybackSpeed(1f)
                            shortsExoPlayer.volume = if (isMuted) 0f else 1f
                        } catch (_: Throwable) {
                        }
                        statesMap[curVid] = ShortPlaybackState(isReady = false, isPlaying = false, isBuffering = true)
                        val details = try {
                            YouTubeRepository.getCachedStream(curItem.url)
                                ?: withTimeoutOrNull(6_500L) { YouTubeRepository.loadStreamDetails(curItem.url) }
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (_: Throwable) {
                            null
                        }
                        if (details != null) {
                            val oldM = ruMetaMap[curVid]
                            ruMetaMap[curVid] = VideoRuMeta(
                                title = details.title.ifBlank { oldM?.title.orEmpty() },
                                author = details.channel.ifBlank { oldM?.author.orEmpty() },
                                channelId = details.channelUrl?.substringAfterLast('/')?.takeIf { it.startsWith("UC") } ?: oldM?.channelId.orEmpty(),
                                viewCount = oldM?.viewCount ?: -1L,
                                likeCount = if (details.likeCount >= 0L) details.likeCount else (oldM?.likeCount ?: -1L),
                                uploadDate = oldM?.uploadDate.orEmpty(),
                                description = details.description.ifBlank { oldM?.description.orEmpty() }
                            )
                            val playable = details.qualities.filter { it.height >= 144 && (!it.isVideoOnly || !it.audioUrl.isNullOrBlank()) }
                            val chosen = playable.firstOrNull { !it.isHls && it.height in 480..1080 }
                                ?: playable.firstOrNull { !it.isHls }
                                ?: playable.firstOrNull()
                            val hlsFallback = details.hlsUrl?.takeIf { it.isNotBlank() }
                            if (chosen != null || hlsFallback != null) {
                                try {
                                    val ua = chosen?.userAgent ?: details.streamUserAgent
                                    val dsFactory = OkHttpDataSource.Factory(com.nothingtube.app.data.NetworkClient.streamingHttpClient)
                                        .setUserAgent(ua)
                                    val src = when {
                                        chosen != null && !chosen.isHls && chosen.isVideoOnly && !chosen.audioUrl.isNullOrBlank() -> {
                                            val vSrc = ProgressiveMediaSource.Factory(dsFactory).createMediaSource(MediaItem.fromUri(chosen.videoUrl))
                                            val aSrc = ProgressiveMediaSource.Factory(dsFactory).createMediaSource(MediaItem.fromUri(chosen.audioUrl))
                                            MergingMediaSource(vSrc, aSrc)
                                        }
                                        chosen != null && !chosen.isHls -> {
                                            ProgressiveMediaSource.Factory(dsFactory).createMediaSource(MediaItem.fromUri(chosen.videoUrl))
                                        }
                                        else -> {
                                            val u = chosen?.videoUrl ?: hlsFallback!!
                                            HlsMediaSource.Factory(dsFactory).createMediaSource(MediaItem.fromUri(u))
                                        }
                                    }
                                    shortsExoPlayer.setMediaSource(src)
                                    shortsExoPlayer.prepare()
                                    shortsExoPlayer.playWhenReady = true
                                } catch (_: Throwable) {
                                    webFallbackIds[curVid] = true
                                }
                            } else {
                                webFallbackIds[curVid] = true
                            }
                        } else {
                            webFallbackIds[curVid] = true
                        }
                    }
                }
                if (cur >= items.size - 6) {
                    onNeedMore()
                }
                val nextThumbs = listOfNotNull(
                    items.getOrNull(cur + 1)?.thumbnailUrl,
                    items.getOrNull(cur + 2)?.thumbnailUrl
                )
                if (nextThumbs.isNotEmpty()) {
                    com.nothingtube.app.ui.components.NothingImageLoader.prefetchThumbnails(
                        context = context,
                        urls = nextThumbs,
                        portrait = true
                    )
                }
                for (off in listOf(0, 1)) {
                    val targetItem = items.getOrNull(cur + off) ?: continue
                    val vid = InnerTubeFallback.extractVideoId(targetItem.url) ?: continue
                    if (!likeCountsMap.containsKey(vid)) {
                        launch {
                            val cnt = YouTubeInteractionsApi.fetchVideoLikeCount(vid)
                            if (cnt >= 0L) likeCountsMap[vid] = cnt
                        }
                    }
                    if (ruMetaMap[vid]?.description.isNullOrBlank() || ruMetaMap[vid]?.author.isNullOrBlank()) {
                        launch {
                            delay(if (off == 0) 900L else 1400L)
                            if (!ruMetaMap[vid]?.description.isNullOrBlank() && !ruMetaMap[vid]?.author.isNullOrBlank()) {
                                return@launch
                            }
                            val meta = YouTubeInteractionsApi.fetchVideoRuMeta(vid)
                            if (meta != null) {
                                val old = ruMetaMap[vid]
                                ruMetaMap[vid] = VideoRuMeta(
                                    title = meta.title.ifBlank { old?.title.orEmpty() },
                                    author = meta.author.ifBlank { old?.author.orEmpty() },
                                    channelId = meta.channelId.ifBlank { old?.channelId.orEmpty() },
                                    viewCount = if (meta.viewCount >= 0L) meta.viewCount else (old?.viewCount ?: -1L),
                                    likeCount = if (meta.likeCount >= 0L) meta.likeCount else (old?.likeCount ?: -1L),
                                    uploadDate = meta.uploadDate.ifBlank { old?.uploadDate.orEmpty() },
                                    description = meta.description.ifBlank { old?.description.orEmpty() }
                                )
                            }
                        }
                    }
                }
            }

            LaunchedEffect(pagerState.currentPage, items.size) {
                val item = items.getOrNull(pagerState.currentPage) ?: return@LaunchedEffect
                val vid = InnerTubeFallback.extractVideoId(item.url) ?: return@LaunchedEffect
                delay(3_000L)
                val st = statesMap[vid]
                if (st != null && st.currentSec >= 2f) {
                    val m = ruMetaMap[vid]
                    val enriched = item.copy(
                        title = m?.title?.takeIf { it.isNotBlank() } ?: item.title,
                        channel = m?.author?.takeIf { it.isNotBlank() } ?: item.channel,
                        isShort = true
                    )
                    WatchHistoryManager.saveProgress(enriched, st.currentSec, st.durationSec)
                }
            }

            VerticalPager(
                state = pagerState,
                key = { idx -> items[idx].id },
                modifier = Modifier.fillMaxSize()
            ) { pageIndex ->
                val item = items[pageIndex]
                val videoId = remember(item.url) { InnerTubeFallback.extractVideoId(item.url) ?: item.id }
                val st = statesMap[videoId] ?: ShortPlaybackState()
                val ruMeta = ruMetaMap[videoId]
                val reaction = videoReactions[videoId] ?: 0
                val baseLikes = likeCountsMap[videoId] ?: ruMeta?.likeCount ?: -1L

                val resolvedTitle = ruMeta?.title?.takeIf { it.isNotBlank() } ?: item.title
                val resolvedAuthor = ruMeta?.author?.takeIf { it.isNotBlank() }
                    ?: item.channel.takeIf { it.isNotBlank() && !it.equals("YouTube Shorts", ignoreCase = true) }
                    ?: "Канал"
                val resolvedChUrl = item.channelUrl?.takeIf { it.isNotBlank() }
                    ?: ruMeta?.channelId?.takeIf { it.isNotBlank() }?.let { "https://www.youtube.com/channel/$it" }
                    ?: st.channelId.takeIf { it.isNotBlank() }?.let { "https://www.youtube.com/channel/$it" }
                val resolvedViews = ruMeta?.viewCount?.takeIf { it >= 0L } ?: item.viewCount
                val viewsLine = YouTubeRepository.formatShortGridViews(resolvedViews, item.metaText)
                val isSub = remember(subscriptions, resolvedChUrl, resolvedAuthor) {
                    WatchHistoryManager.isSubscribed(resolvedChUrl, resolvedAuthor)
                }

                var centerPulseIcon by remember(videoId) { mutableStateOf<ImageVector?>(null) }
                var centerPulseTint by remember(videoId) { mutableStateOf(Color.White) }
                var isSpeedBoost by remember(videoId) { mutableStateOf(false) }
                var isDragging by remember(videoId) { mutableStateOf(false) }
                var dragSec by remember(videoId) { mutableStateOf(0f) }

                LaunchedEffect(centerPulseIcon) {
                    if (centerPulseIcon != null) {
                        delay(520L)
                        centerPulseIcon = null
                    }
                }

                val scrubberBottomPad = if (hasBottomNavBar && !adaptiveShorts.useSideNavRail) (if (isYtShorts) 56.dp else 74.dp) else 10.dp
                val overlayBottomPad = if (hasBottomNavBar && !adaptiveShorts.useSideNavRail) (if (isYtShorts) 76.dp else 96.dp) else 26.dp

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize().background(if (isYtShorts) Color.Black else Color(0xFF0E0F11))
                ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .then(if (adaptiveShorts.isFoldOrTablet) Modifier.widthIn(max = 460.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)) else Modifier.fillMaxWidth())
                        .background(Color.Black)
                ) {
                    val useWebForPage = forceWebShorts || webFallbackIds[videoId] == true
                    val isCurrentPage = pagerState.currentPage == pageIndex
                    if (!useWebForPage) {
                        if (isCurrentPage) {
                            AndroidView(
                                factory = { ctx ->
                                    PlayerView(ctx).apply {
                                        layoutParams = ViewGroup.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT
                                        )
                                        useController = false
                                        setShutterBackgroundColor(AndroidColor.BLACK)
                                        resizeMode = activeExoResizeMode
                                        player = shortsExoPlayer
                                    }
                                },
                                update = { pv ->
                                    if (pv.player !== shortsExoPlayer) pv.player = shortsExoPlayer
                                    if (pv.resizeMode != activeExoResizeMode) pv.resizeMode = activeExoResizeMode
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    } else {
                        AndroidView(
                            factory = { ctx ->
                                FrameLayout(ctx).apply {
                                    layoutParams = ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                }
                            },
                            update = { host ->
                                val child = pool.getOrCreateContainer(videoId)
                                if (child.parent !== host) {
                                    (child.parent as? ViewGroup)?.removeView(child)
                                    host.removeAllViews()
                                    host.addView(
                                        child,
                                        FrameLayout.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT
                                        )
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = !st.isReady || (!useWebForPage && !isCurrentPage),
                        enter = fadeIn(tween(120)),
                        exit = fadeOut(tween(160)),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.fillMaxSize().background(Color.Black)
                        ) {
                            if (!item.thumbnailUrl.isNullOrBlank()) {
                                val coverReq = remember(item.thumbnailUrl) {
                                    coil.request.ImageRequest.Builder(context)
                                        .data(item.thumbnailUrl)
                                        .size(720, 1280)
                                        .precision(coil.size.Precision.INEXACT)
                                        .allowHardware(true)
                                        .build()
                                }
                                AsyncImage(
                                    model = coverReq,
                                    contentDescription = resolvedTitle,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            if (isCurrentPage) {
                                CircularProgressIndicator(
                                    color = if (isYtShorts) Color(0xFFFF0033) else Color.White,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                    }

                    // Слой жестов: тап = пауза, двойной тап = лайк, удержание = 2X
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = overlayBottomPad)
                            .pointerInput(videoId, useWebForPage) {
                                detectTapGestures(
                                    onPress = {
                                        var boosted = false
                                        val boostJob = scope.launch {
                                            delay(360L)
                                            boosted = true
                                            isSpeedBoost = true
                                            if (useWebForPage) pool.setRate(videoId, 2f) else shortsExoPlayer.setPlaybackSpeed(2f)
                                        }
                                        tryAwaitRelease()
                                        boostJob.cancel()
                                        if (boosted) {
                                            isSpeedBoost = false
                                            if (useWebForPage) pool.setRate(videoId, 1f) else shortsExoPlayer.setPlaybackSpeed(1f)
                                        }
                                    },
                                    onTap = {
                                        if (useWebForPage) {
                                            pool.togglePlay(videoId)
                                            centerPulseIcon = if (st.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow
                                        } else {
                                            val nextPlay = !shortsExoPlayer.playWhenReady
                                            shortsExoPlayer.playWhenReady = nextPlay
                                            centerPulseIcon = if (nextPlay) Icons.Rounded.PlayArrow else Icons.Rounded.Pause
                                        }
                                        centerPulseTint = Color.White
                                    },
                                    onDoubleTap = {
                                        if (reaction != 1) {
                                            WatchHistoryManager.setVideoReaction(videoId, 1)
                                            com.nothingtube.app.data.UserLibraryManager.setLikedVideo(
                                                item.copy(title = resolvedTitle, channel = resolvedAuthor, channelUrl = resolvedChUrl, isShort = true),
                                                true
                                            )
                                            scope.launch { YouTubeInteractionsApi.sendVideoReaction(videoId, 1) }
                                        }
                                        centerPulseIcon = Icons.Rounded.Favorite
                                        centerPulseTint = NothingColors.Red
                                    }
                                )
                            }
                    )

                    // Лёгкий верхний и нижний градиент — не затемняет видео
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .height(84.dp)
                            .background(
                                Brush.verticalGradient(listOf(Color(0x66000000), Color.Transparent))
                            )
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(190.dp)
                            .background(
                                Brush.verticalGradient(listOf(Color.Transparent, Color(0xBB000000)))
                            )
                    )

                    if (isSpeedBoost) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .statusBarsPadding()
                                .padding(top = 54.dp)
                                .clip(CircleShape)
                                .background(Color(0xCC0A0A0D))
                                .border(1.dp, NothingColors.Red, CircleShape)
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "2X УСКОРЕНИЕ",
                                color = Color.White,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                letterSpacing = 1.sp
                            )
                        }
                    }

                    if (st.isReady && st.isBuffering && pagerState.currentPage == pageIndex && !pagerState.isScrollInProgress) {
                        CircularProgressIndicator(
                            color = NothingColors.Red,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.align(Alignment.Center).size(34.dp)
                        )
                    } else if (centerPulseIcon != null) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(Color(0x88000000))
                        ) {
                            Icon(
                                imageVector = centerPulseIcon!!,
                                contentDescription = null,
                                tint = centerPulseTint,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }

                    // Чистая компактная правая колонка как в оригинальном YouTube Shorts (не закрывает видео)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .navigationBarsPadding()
                            .padding(end = 10.dp, bottom = overlayBottomPad)
                    ) {
                        val displayLikes = when {
                            baseLikes > 0L -> YouTubeInteractionsApi.formatShortCount(baseLikes + if (reaction == 1) 1L else 0L)
                            reaction == 1 -> "1"
                            else -> "Лайк"
                        }
                        ShortCleanAction(
                            icon = if (isYtShorts) (if (reaction == 1) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder) else Icons.Rounded.ThumbUp,
                            label = displayLikes,
                            active = reaction == 1,
                            onClick = {
                                val next = if (reaction == 1) 0 else 1
                                WatchHistoryManager.setVideoReaction(videoId, next)
                                com.nothingtube.app.data.UserLibraryManager.setLikedVideo(
                                    item.copy(title = resolvedTitle, channel = resolvedAuthor, channelUrl = resolvedChUrl, isShort = true),
                                    next == 1
                                )
                                scope.launch { YouTubeInteractionsApi.sendVideoReaction(videoId, next) }
                            }
                        )
                        if (!isYtShorts) {
                            ShortCleanAction(
                                icon = Icons.Rounded.ThumbDown,
                                label = "Дизлайк",
                                active = reaction == -1,
                                onClick = {
                                    val next = if (reaction == -1) 0 else -1
                                    WatchHistoryManager.setVideoReaction(videoId, next)
                                    scope.launch { YouTubeInteractionsApi.sendVideoReaction(videoId, next) }
                                }
                            )
                        }
                        ShortCleanAction(
                            icon = Icons.Rounded.ChatBubbleOutline,
                            label = "Комм.",
                            active = false,
                            onClick = { openCommentsFor(item.url) }
                        )
                        if (isYtShorts) {
                            val isSavedShort = WatchHistoryManager.canonicalKey(item.url) in watchLaterKeys
                            ShortCleanAction(
                                icon = if (isSavedShort) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                label = if (isSavedShort) "Сохранено" else "Сохр.",
                                active = isSavedShort,
                                onClick = {
                                    val added = com.nothingtube.app.data.UserLibraryManager.toggleWatchLater(
                                        item.copy(title = resolvedTitle, channel = resolvedAuthor, channelUrl = resolvedChUrl, isShort = true)
                                    )
                                    statusToast = if (added) "Сохранено в «Смотреть позже»" else "Убрано из «Смотреть позже»"
                                }
                            )
                        }
                        ShortCleanAction(
                            icon = Icons.Rounded.Share,
                            label = "Подел.",
                            active = false,
                            onClick = {
                                try {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, "https://youtube.com/shorts/$videoId")
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Поделиться Shorts"))
                                } catch (_: Throwable) {
                                }
                            }
                        )
                        ShortCleanAction(
                            icon = Icons.Rounded.MoreVert,
                            label = "",
                            active = false,
                            onClick = {
                                descSheetItem = item.copy(
                                    title = resolvedTitle,
                                    channel = resolvedAuthor,
                                    channelUrl = resolvedChUrl,
                                    viewCount = resolvedViews
                                )
                                descSheetVideoId = videoId
                            }
                        )
                    }

                    // Компактный нижний левый блок: Аватар + Канал + Подписаться + Название
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .navigationBarsPadding()
                            .padding(start = 12.dp, end = 66.dp, bottom = overlayBottomPad)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            YouTubeAvatar(
                                name = resolvedAuthor,
                                avatarUrl = item.avatarUrl,
                                size = 32.dp,
                                fontSize = 14.sp,
                                borderColor = Color(0x55FFFFFF),
                                modifier = Modifier.clickable {
                                    shortsExoPlayer.playWhenReady = false
                                    pool.pauseAll()
                                    onOpenChannel(resolvedChUrl, resolvedAuthor, item.avatarUrl, item.url)
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "@${resolvedAuthor.replace(" ", "")}",
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = TextStyle(shadow = Shadow(Color(0xAA000000), blurRadius = 6f)),
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .clickable {
                                        shortsExoPlayer.playWhenReady = false
                                        pool.pauseAll()
                                        onOpenChannel(resolvedChUrl, resolvedAuthor, item.avatarUrl, item.url)
                                    }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (isSub) Color(0x55222228) else Color.White)
                                    .border(
                                        1.dp,
                                        if (isSub) Color(0x55FFFFFF) else Color.White,
                                        CircleShape
                                    )
                                    .clickable {
                                        val nowSub = WatchHistoryManager.toggleSubscription(
                                            channelUrl = resolvedChUrl,
                                            channelName = resolvedAuthor,
                                            avatarUrl = item.avatarUrl
                                        )
                                        if (YouTubeAuthManager.isLoggedIn()) {
                                            scope.launch { GoogleSyncApi.sendSubscriptionAction(resolvedChUrl, nowSub) }
                                        }
                                    }
                                    .padding(horizontal = 11.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = if (isSub) "Подписаны" else "Подписаться",
                                    color = if (isSub) Color.White else Color.Black,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.sp
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = resolvedTitle,
                            color = Color.White,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(shadow = Shadow(Color(0xAA000000), blurRadius = 6f)),
                            modifier = Modifier.clickable {
                                descSheetItem = item.copy(
                                    title = resolvedTitle,
                                    channel = resolvedAuthor,
                                    channelUrl = resolvedChUrl,
                                    viewCount = resolvedViews
                                )
                                descSheetVideoId = videoId
                            }
                        )
                        if (viewsLine.isNotBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "$viewsLine  •  Ещё",
                                color = Color(0xFFD8D8E0),
                                fontSize = 11.sp,
                                style = TextStyle(shadow = Shadow(Color(0xAA000000), blurRadius = 5f)),
                                modifier = Modifier.clickable {
                                    descSheetItem = item.copy(
                                        title = resolvedTitle,
                                        channel = resolvedAuthor,
                                        channelUrl = resolvedChUrl,
                                        viewCount = resolvedViews
                                    )
                                    descSheetVideoId = videoId
                                }
                            )
                        }
                    }

                    // Тонкая красная полоса перемотки
                    val safeMax = st.durationSec.coerceAtLeast(1f)
                    val displaySec = if (isDragging) dragSec else st.currentSec
                    val fraction = (displaySec / safeMax).coerceIn(0f, 1f)
                    ShortScrubberBar(
                        fraction = fraction,
                        isDragging = isDragging,
                        onDragStart = { frac ->
                            isDragging = true
                            dragSec = frac * safeMax
                        },
                        onDrag = { frac ->
                            dragSec = frac * safeMax
                        },
                        onDragEnd = {
                            if (useWebForPage) pool.seekTo(videoId, dragSec) else shortsExoPlayer.seekTo((dragSec * 1000f).toLong())
                            isDragging = false
                        },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(start = 10.dp, end = 10.dp, bottom = scrubberBottomPad)
                    )
                }
                }
            }
        }

        // Чистая верхняя панель Shorts (всегда белые иконки поверх видео)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (showBackButton && !(isYtShorts && hasBottomNavBar)) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(if (isYtShorts) Color.Transparent else Color(0x55000000))
                            .clickable(onClick = onBack)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowBack,
                            contentDescription = "Назад",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                }
                if (!isYtShorts) {
                    Text(
                        text = "Shorts",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 19.sp,
                        style = TextStyle(shadow = Shadow(Color(0x99000000), blurRadius = 6f))
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(if (isYtShorts) Color.Transparent else Color(0xB31C1D20))
                        .clickable {
                            isMuted = !isMuted
                            pool.setMuted(isMuted)
                        }
                ) {
                    Icon(
                        imageVector = if (isMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                        contentDescription = "Звук",
                        tint = if (isMuted) Color(0xFFFF0033) else Color.White,
                        modifier = Modifier.size(if (isYtShorts) 22.dp else 18.dp)
                    )
                }
                if (showRefreshButton) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(if (isYtShorts) Color.Transparent else Color(0x55000000))
                            .clickable(onClick = onRefresh)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Обновить",
                            tint = Color.White,
                            modifier = Modifier.size(if (isYtShorts) 22.dp else 18.dp)
                        )
                    }
                }
            }
        }

        if (statusToast != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 52.dp)
                    .clip(CircleShape)
                    .background(Color(0xE00A0A0D))
                    .border(1.dp, NothingColors.Red, CircleShape)
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            ) {
                Text(
                    text = statusToast ?: "",
                    color = Color.White,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp
                )
            }
        }

        // Шторка описания + скачивание Short (в модальном окне поверх нижнего меню)
        if (descSheetVideoId != null && descSheetItem != null) {
            val vid = descSheetVideoId!!
            val itm = descSheetItem!!
            val m = ruMetaMap[vid]
            val likesVal = likeCountsMap[vid] ?: m?.likeCount ?: -1L
            val viewsVal = m?.viewCount?.takeIf { it >= 0L } ?: itm.viewCount
            val resTitle = m?.title?.takeIf { it.isNotBlank() } ?: itm.title
            Dialog(
                onDismissRequest = { descSheetVideoId = null },
                properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
            ) {
                ShortDescriptionSheet(
                    title = resTitle,
                    author = m?.author?.takeIf { it.isNotBlank() } ?: itm.channel,
                    avatarUrl = itm.avatarUrl,
                    likesText = if (likesVal > 0L) YouTubeInteractionsApi.formatShortCount(likesVal) else "—",
                    viewsText = if (viewsVal >= 0L) YouTubeInteractionsApi.formatShortCount(viewsVal) else "—",
                    dateText = m?.uploadDate?.ifBlank { "—" } ?: "—",
                    description = m?.description.orEmpty(),
                    onDownload = {
                        descSheetVideoId = null
                        startShortDownload(itm, vid, resTitle)
                    },
                    onOpenAuthor = {
                        descSheetVideoId = null
                        shortsExoPlayer.playWhenReady = false
                        pool.pauseAll()
                        onOpenChannel(itm.channelUrl, itm.channel, itm.avatarUrl, itm.url)
                    },
                    onDismiss = { descSheetVideoId = null }
                )
            }
        }

        if (commentsVideoUrl != null) {
            val targetUrl = commentsVideoUrl!!
            val activeShort = items.firstOrNull { it.url == targetUrl }
            Dialog(
                onDismissRequest = { commentsVideoUrl = null },
                properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
            ) {
                val shDlgView = androidx.compose.ui.platform.LocalView.current
                androidx.compose.runtime.SideEffect {
                    val w = (shDlgView.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
                    if (w != null) {
                        @Suppress("DEPRECATION")
                        run {
                            w.statusBarColor = android.graphics.Color.TRANSPARENT
                            w.navigationBarColor = android.graphics.Color.TRANSPARENT
                        }
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                            w.isStatusBarContrastEnforced = false
                            w.isNavigationBarContrastEnforced = false
                        }
                    }
                }
                YouTubeCommentsSheet(
                    isFullscreen = false,
                    belowVideoPortrait = false,
                    videoAuthorAvatarUrl = activeShort?.avatarUrl,
                    videoAuthorName = activeShort?.channel.orEmpty(),
                    videoUrl = targetUrl,
                    comments = comments,
                    totalCount = commentsTotalCount,
                    isDisabled = commentsDisabled,
                    isLoading = commentsLoading,
                    isLoadingMore = commentsLoadingMore,
                    hasMore = commentsNextPage != null,
                    errorText = commentsError,
                    commentReactions = commentReactions,
                    onReactComment = { cid, r -> WatchHistoryManager.setCommentReaction(cid, r) },
                    onLoadMore = {
                        val np = commentsNextPage
                        if (np != null && !commentsLoadingMore && targetUrl.isNotBlank()) {
                            scope.launch {
                                commentsLoadingMore = true
                                try {
                                    val more = YouTubeInteractionsApi.loadMoreComments(targetUrl, np)
                                    val seen = comments.map { it.id }.toHashSet()
                                    comments = comments + more.items.filter { seen.add(it.id) }
                                    commentsNextPage = more.nextPage
                                } catch (ce: CancellationException) {
                                    throw ce
                                } catch (_: Throwable) {
                                    commentsNextPage = null
                                } finally {
                                    commentsLoadingMore = false
                                }
                            }
                        }
                    },
                    onRetry = { if (targetUrl.isNotBlank()) openCommentsFor(targetUrl) },
                    onOpenAuthorChannel = { chUrl, chName, chAvatar ->
                        commentsVideoUrl = null
                        shortsExoPlayer.playWhenReady = false
                        pool.pauseAll()
                        onOpenChannel(chUrl, chName, chAvatar, targetUrl)
                    },
                    onDismiss = { commentsVideoUrl = null }
                )
            }
        }
    }
}

@Composable
private fun ShortCleanAction(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    val isYtAct = com.nothingtube.app.data.UiStyleManager.uiPreset.collectAsState().value == "youtube"
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 2.dp)
    ) {
        if (isYtAct) {
            Icon(
                imageVector = icon,
                contentDescription = label.ifBlank { "Меню" },
                tint = if (active) Color(0xFFFF0033) else Color.White,
                modifier = Modifier.size(26.dp)
            )
        } else {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(if (active) Color.White else Color(0xB31C1D20))
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label.ifBlank { "Меню" },
                    tint = if (active) Color(0xFF121316) else Color.White,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
        if (label.isNotBlank()) {
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = label,
                color = if (active && isYtAct) Color(0xFFFF0033) else Color.White,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp,
                maxLines = 1,
                style = TextStyle(shadow = Shadow(Color(0xBB000000), blurRadius = 6f))
            )
        }
    }
}

@Composable
private fun ShortScrubberBar(
    fraction: Float,
    isDragging: Boolean,
    onDragStart: (Float) -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    var widthPx by remember { mutableStateOf(1f) }
    val barHeight by animateDpAsState(targetValue = if (isDragging) 5.dp else 2.5.dp, label = "scrubberH")

    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = modifier
            .fillMaxWidth()
            .height(20.dp)
            .onSizeChanged { if (it.width > 0) widthPx = it.width.toFloat() }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val f = (offset.x / widthPx).coerceIn(0f, 1f)
                    onDragStart(f)
                    onDragEnd()
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset -> onDragStart((offset.x / widthPx).coerceIn(0f, 1f)) },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        onDrag((change.position.x / widthPx).coerceIn(0f, 1f))
                    },
                    onDragEnd = onDragEnd,
                    onDragCancel = onDragEnd
                )
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(barHeight)
                .clip(CircleShape)
                .background(Color(0x4DFFFFFF))
        ) {
            val isYtBar = com.nothingtube.app.data.UiStyleManager.uiPreset.collectAsState().value == "youtube"
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(fraction.coerceIn(0f, 1f))
                    .background(if (isYtBar) Color(0xFFFF0033) else Color.White)
            )
        }
    }
}

@Composable
private fun ShortDescriptionSheet(
    title: String,
    author: String,
    avatarUrl: String?,
    likesText: String,
    viewsText: String,
    dateText: String,
    description: String,
    onDownload: () -> Unit,
    onOpenAuthor: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val annotated = remember(description) {
        val regex = Regex("((?:https?://|www\\.)[^\\s<>()]+)")
        buildAnnotatedString {
            var lastIdx = 0
            for (match in regex.findAll(description)) {
                val start = match.range.first
                val end = match.range.last + 1
                if (start > lastIdx) append(description.substring(lastIdx, start))
                var cleanUrl: String = match.value
                var trailing = ""
                while (cleanUrl.isNotEmpty() && cleanUrl.last() in listOf('.', ',', ')', ']', '!', '?', ';')) {
                    trailing = cleanUrl.last() + trailing
                    cleanUrl = cleanUrl.dropLast(1)
                }
                val target = if (cleanUrl.startsWith("www.", ignoreCase = true)) "https://$cleanUrl" else cleanUrl
                val linkStart = length
                append(cleanUrl)
                addStyle(
                    style = SpanStyle(color = Color(0xFF3EA6FF), textDecoration = TextDecoration.Underline),
                    start = linkStart,
                    end = length
                )
                addStringAnnotation(tag = "URL", annotation = target, start = linkStart, end = length)
                if (trailing.isNotEmpty()) append(trailing)
                lastIdx = end
            }
            if (lastIdx < description.length) append(description.substring(lastIdx))
        }
    }

    Box(
        contentAlignment = Alignment.BottomCenter,
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x99000000))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .displayCutoutPadding()
            .padding(top = 56.dp, start = 10.dp, end = 10.dp, bottom = 18.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = if (NothingColors.isLightTheme) Color.White else Color(0xFF1C1D20),
            border = if (NothingColors.isLightTheme) BorderStroke(0.6.dp, Color(0xFFE6E6E2)) else null,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .heightIn(max = 520.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            Column(modifier = Modifier.padding(16.dp).verticalScroll(rememberScrollState())) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(36.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(NothingColors.Border)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Описание",
                        color = NothingColors.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                    )
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Закрыть",
                        tint = NothingColors.TextSecondary,
                        modifier = Modifier.size(22.dp).clickable(onClick = onDismiss)
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = title,
                    color = NothingColors.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                    lineHeight = 22.sp
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onOpenAuthor)
                            .padding(vertical = 4.dp)
                    ) {
                        YouTubeAvatar(
                            name = author,
                            avatarUrl = avatarUrl,
                            size = 28.dp,
                            fontSize = 12.sp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = author,
                            color = NothingColors.White,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (NothingColors.isLightTheme) Color(0xFF141518) else Color.White)
                            .clickable(onClick = onDownload)
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = "Скачать",
                            tint = if (NothingColors.isLightTheme) Color.White else Color(0xFF121316),
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Скачать",
                            color = if (NothingColors.isLightTheme) Color.White else Color(0xFF121316),
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ShortStatPill(value = likesText, label = "ЛАЙКИ", modifier = Modifier.weight(1f))
                    ShortStatPill(value = viewsText, label = "ПРОСМОТРЫ", modifier = Modifier.weight(1f))
                    ShortStatPill(value = dateText, label = "ДАТА", modifier = Modifier.weight(1f))
                }
                Spacer(modifier = Modifier.height(14.dp))
                if (description.isBlank()) {
                    Text(
                        text = "Автор не добавил описание к этому ролику.",
                        color = NothingColors.TextMuted,
                        fontSize = 12.sp
                    )
                } else {
                    ClickableText(
                        text = annotated,
                        style = TextStyle(
                            color = NothingColors.TextSecondary,
                            fontSize = 13.sp,
                            lineHeight = 19.sp
                        ),
                        onClick = { offset ->
                            val ann = annotated.getStringAnnotations(tag = "URL", start = offset, end = offset).firstOrNull()
                            if (ann != null) {
                                try {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(ann.item)).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    context.startActivity(intent)
                                } catch (_: Throwable) {
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ShortStatPill(value: String, label: String, modifier: Modifier = Modifier) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (NothingColors.isLightTheme) Color(0xFFE9E9E6) else Color(0xFF2B2D31))
            .padding(vertical = 10.dp, horizontal = 6.dp)
    ) {
        Text(
            text = value,
            color = NothingColors.White,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            color = NothingColors.TextMuted,
            fontFamily = FontFamily.Monospace,
            fontSize = 8.sp,
            letterSpacing = 0.8.sp
        )
    }
}

private fun parseShortStreams(jsonStr: String, ua: String): List<VideoQualityOption> {
    val root = JSONObject(jsonStr)
    val formats = root.optJSONArray("formats") ?: JSONArray()
    val adaptive = root.optJSONArray("adaptive") ?: JSONArray()
    var bestAudioUrl: String? = null
    var bestAudioScore = -1L
    val videoCands = ArrayList<Triple<Int, Int, String>>()

    for (i in 0 until adaptive.length()) {
        val item = adaptive.optJSONObject(i) ?: continue
        val url = item.optString("url", "")
        if (url.isBlank()) continue
        val mime = item.optString("mime", "").lowercase(Locale.US)
        if (mime.startsWith("audio/")) {
            val br = item.optLong("br", 0L)
            val bonus = if (mime.contains("mp4") || mime.contains("mp4a")) 100_000_000L else 0L
            if (br + bonus > bestAudioScore) {
                bestAudioScore = br + bonus
                bestAudioUrl = url
            }
        } else if (mime.startsWith("video/")) {
            val h = item.optInt("h", 0)
            if (h > 0) {
                videoCands.add(Triple(h, if (mime.contains("mp4")) 2 else 1, url))
            }
        }
    }

    val map = LinkedHashMap<Int, VideoQualityOption>()
    if (!bestAudioUrl.isNullOrBlank()) {
        videoCands.sortedWith(compareByDescending<Triple<Int, Int, String>> { it.first }.thenByDescending { it.second })
            .forEach { (h, score, url) ->
                if (!map.containsKey(h)) {
                    map[h] = VideoQualityOption("${h}P", h, url, bestAudioUrl, true, score >= 2, false, ua)
                }
            }
    }
    for (i in 0 until formats.length()) {
        val item = formats.optJSONObject(i) ?: continue
        val url = item.optString("url", "")
        val h = item.optInt("h", 360)
        if (url.isNotBlank() && h > 0 && !map.containsKey(h)) {
            map[h] = VideoQualityOption("${h}P", h, url, null, false, true, false, ua)
        }
    }
    return map.values.sortedByDescending { it.height }
}

private const val SHORTS_CSS =
    "html,body,ytm-app{background:#000!important;overflow:hidden!important;margin:0!important;padding:0!important;width:100vw!important;height:100vh!important;}" +
    "header,ytm-mobile-topbar-renderer,.mobile-topbar-header,#header-bar,#progress,yt-page-navigation-progress,.ytm-header-bar,ytm-topbar-menu-button-renderer,[role=\"banner\"],.ytm-progress-bar,ytm-watch-below-the-player,ytm-single-column-watch-next-results-renderer,ytm-item-section-renderer,ytm-pivot-bar-renderer,.watch-below-the-player,ytm-slim-video-metadata-section-renderer,.slim-video-information-renderer,ytm-companion-slot-renderer,.player-controls-top,.player-controls-bottom,.player-controls-middle,.player-controls-content,.player-controls-background,.player-controls-background-container,#player-control-overlay,.player-control-overlay,.ytm-player-controls-overlay,.ytp-chrome-top,.ytp-chrome-bottom,.ytp-gradient-top,.ytp-gradient-bottom,.ytp-unmute,.ytp-cued-thumbnail-overlay,.ytp-bezel,.ytp-spinner,.ytp-watermark,.ytp-youtube-button,.ytp-title,.ytp-title-channel,.ytp-pause-overlay,.ytp-pause-overlay-container,.ytp-ce-element,.ytp-endscreen-content,.ytp-ad-overlay-container,.ytp-ad-module,.ytp-ad-message-container,.ytp-large-play-button,.ytp-progress-bar-container,.ytp-time-display,.ytm-autonav-overlay,ytm-custom-control,ytm-progress-bar,.page-load-progress-bar,.ytm-bottom-sheet-overlay,.ytm-mealbar-promo-renderer,.ytp-caption-window-container,.caption-window{display:none!important;opacity:0!important;visibility:hidden!important;pointer-events:none!important;}" +
    "#player-container-id,.player-container,#player,#movie_player,.html5-video-player,.html5-video-container{position:fixed!important;top:0!important;left:0!important;right:0!important;bottom:0!important;width:100vw!important;height:100vh!important;max-width:none!important;max-height:none!important;margin:0!important;padding:0!important;background:#000!important;transform:none!important;}" +
    "video,video.html5-main-video{position:fixed!important;top:0!important;left:0!important;width:100vw!important;height:100vh!important;max-width:none!important;max-height:none!important;object-fit:contain!important;background:#000!important;transform:none!important;}"

private const val SHORTS_JS =
    "(function(){try{" +
    "if(!window.__ntShPausePatched){window.__ntShPausePatched=true;var op=HTMLMediaElement.prototype.pause;window.__ntShOrigPause=op;HTMLMediaElement.prototype.pause=function(){if(window.__ntShortActive&&!window.__ntShortUserPaused&&!document.hidden&&!this.ended){return;}return op.apply(this,arguments);};}" +
    "function injectShCss(){if(!document.getElementById('nt-sh-css')){var s=document.createElement('style');s.id='nt-sh-css';s.textContent='$SHORTS_CSS';(document.head||document.documentElement).appendChild(s);}}" +
    "injectShCss();" +
    "window.__ntShApplyAi=function(mode,str){try{var s=Math.max(0.2,Math.min(1,Number(str)||0.75));var st=document.getElementById('nt-sh-ai-css');if(!st){st=document.createElement('style');st.id='nt-sh-ai-css';(document.head||document.documentElement).appendChild(st);}if(mode==='vivid'){var br=(1+0.06*s).toFixed(3);var con=(1+0.05*s).toFixed(3);var sat=(1+0.16*s).toFixed(3);st.textContent='video,video.html5-main-video{filter:brightness('+br+') contrast('+con+') saturate('+sat+')!important;}';}else{st.textContent='video,video.html5-main-video{filter:none!important;}';}var p=document.getElementById('movie_player');if(p&&mode&&mode!=='off'&&p.getAvailableQualityLevels){var lvls=p.getAvailableQualityLevels()||[];var pref=['hd1080','hd720','large'];for(var i=0;i<pref.length;i++){if(lvls.indexOf(pref[i])>=0){if(p.setPlaybackQualityRange)p.setPlaybackQualityRange(pref[i],pref[i]);if(p.setPlaybackQuality)p.setPlaybackQuality(pref[i]);break;}}}}catch(e){}};" +
    "window.__ntShApplyAi(window.__ntAiMode||'off',window.__ntAiStrength||0.75);" +
    "if(window.__ntShInit){if(window.__ntShTick)window.__ntShTick();return;}" +
    "window.__ntShInit=true;window.__ntShortUserPaused=false;window.__ntShPrewarmed=false;window.__ntShStreamsSent=false;window.__ntShMetaSent=false;window.__ntShChanId='';window.__ntShScrolling=false;" +
    "function getP(){return document.getElementById('movie_player');}function getV(){return document.querySelector('video');}" +
    "function styleV(v){if(!v)return;var fit=(v.videoHeight>0&&v.videoWidth>0&&v.videoHeight>v.videoWidth*1.05)?'cover':'contain';if(v.__ntLastFit===fit&&v.__ntShStyled)return;v.__ntShStyled=true;v.__ntLastFit=fit;v.loop=true;v.playsInline=true;v.preload='auto';v.style.setProperty('position','fixed','important');v.style.setProperty('top','0px','important');v.style.setProperty('left','0px','important');v.style.setProperty('width','100vw','important');v.style.setProperty('height','100vh','important');v.style.setProperty('object-fit',fit,'important');}" +
    "function playActive(v){if(!v)return;v.muted=!!window.__ntShortMuted;if(!window.__ntShortMuted)v.volume=1;var pr=v.play();if(pr&&pr.catch){pr.catch(function(){try{v.muted=true;var pr2=v.play();if(pr2&&pr2.then){pr2.then(function(){setTimeout(function(){if(window.__ntShortActive&&!window.__ntShortMuted&&v&&!v.paused){v.muted=false;v.volume=1;}},140);}).catch(function(){});}}catch(e){}});}}" +
    "function pauseHard(v){if(!v)return;v.muted=true;if(window.__ntShOrigPause){window.__ntShOrigPause.call(v);}else{v.pause();}}" +
    "window.__ntSetShortActive=function(act){window.__ntShortActive=!!act;var v=getV();if(act){window.__ntShortUserPaused=false;if(v){styleV(v);playActive(v);}window.__ntShTick();}else{if(v){pauseHard(v);}}};" +
    "window.__ntShortTogglePlay=function(){var v=getV();if(!v)return;if(v.paused){window.__ntShortUserPaused=false;playActive(v);}else{window.__ntShortUserPaused=true;if(window.__ntShOrigPause){window.__ntShOrigPause.call(v);}else{v.pause();}}};" +
    "window.__ntShortSeekTo=function(sec){var v=getV();if(v&&isFinite(sec))v.currentTime=sec;};" +
    "window.__ntShortSetRate=function(r){var v=getV();if(v)v.playbackRate=r;};" +
    "window.__ntShortSetMuted=function(m){window.__ntShortMuted=!!m;var v=getV();if(v&&window.__ntShortActive){v.muted=!!m;if(!m)v.volume=1;}};" +
    "function extractShMeta(p){var pr=null;try{if(p&&p.getPlayerResponse)pr=p.getPlayerResponse();}catch(e){}if(!pr&&window.ytInitialPlayerResponse)pr=window.ytInitialPlayerResponse;if(!pr)return;if(!window.__ntShMetaSent&&pr.videoDetails){var vd=pr.videoDetails;var mf=(pr.microformat&&pr.microformat.playerMicroformatRenderer)||{};window.__ntShChanId=String(vd.channelId||'');window.__ntShMetaSent=true;if(window.ShortBridge&&window.ShortBridge.onMeta){window.ShortBridge.onMeta(JSON.stringify({title:String(vd.title||''),author:String(vd.author||''),cid:window.__ntShChanId,views:String(vd.viewCount||''),date:String(mf.publishDate||mf.uploadDate||''),desc:String(vd.shortDescription||'')}));}}if(!window.__ntShStreamsSent&&pr.streamingData){var sd=pr.streamingData;var out={formats:[],adaptive:[]};if(Array.isArray(sd.formats)){for(var i=0;i<sd.formats.length;i++){var f=sd.formats[i];if(f&&f.url)out.formats.push({h:f.height||360,mime:f.mimeType||'',url:f.url});}}if(Array.isArray(sd.adaptiveFormats)){for(var j=0;j<sd.adaptiveFormats.length;j++){var af=sd.adaptiveFormats[j];if(af&&af.url)out.adaptive.push({h:af.height||0,mime:af.mimeType||'',br:af.bitrate||0,url:af.url});}}if(out.formats.length>0||out.adaptive.length>0){window.__ntShStreamsSent=true;if(window.ShortBridge&&window.ShortBridge.onStreams)window.ShortBridge.onStreams(JSON.stringify(out));}}}" +
    "window.__ntShTick=function(){if(window.__ntShScrolling)return;var p=getP(),v=getV();extractShMeta(p);if(!v)return;styleV(v);var isAd=!!document.querySelector('.ad-showing,.ad-interrupting');if(isAd&&isFinite(v.duration)&&v.duration>0){v.muted=true;v.currentTime=v.duration;}" +
    "if(window.__ntShortActive){if(!isAd&&!window.__ntShortUserPaused&&v.paused&&!document.hidden){playActive(v);}if(!isAd&&!window.__ntShortMuted&&v.muted&&!v.paused){v.muted=false;v.volume=1;}}else{if(!window.__ntShPrewarmed){if(v.readyState>=2){window.__ntShPrewarmed=true;pauseHard(v);try{v.currentTime=0;}catch(e){}}else if(v.paused){v.muted=true;v.play().catch(function(){});}}else if(!v.paused){pauseHard(v);}}" +
    "var cur=isFinite(v.currentTime)?v.currentTime:0;var dur=isFinite(v.duration)?v.duration:0;var ready=!isAd&&(v.readyState>=2||cur>0.05);var buf=!ready||(v.seeking||(!v.paused&&v.readyState<3));var playing=!v.paused&&!v.ended&&!buf;if(window.ShortBridge&&window.ShortBridge.onState){window.ShortBridge.onState(JSON.stringify({ready:ready,playing:playing,buffering:buf,cur:cur,dur:dur,cid:window.__ntShChanId||''}));}};" +
    "function loop(){try{window.__ntShTick();}catch(e){}var delay=window.__ntShortActive?180:(window.__ntShPrewarmed?1400:260);setTimeout(loop,delay);}" +
    "loop();}catch(e){}})();"
