package com.nothingtube.app.ui.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.nothingtube.app.data.ContentFilterManager
import com.nothingtube.app.data.HeatmapPeak
import com.nothingtube.app.data.NothingHaptics
import com.nothingtube.app.data.SubtitleOption
import com.nothingtube.app.data.TranscriptCue
import com.nothingtube.app.data.TranscriptSearchHelper
import com.nothingtube.app.data.YouTubeRepository
import com.nothingtube.app.ui.components.bounceClickable
import com.nothingtube.app.ui.theme.NothingColors
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import kotlin.math.roundToInt

private data class LocalTranscriptLine(val startSec: Float, val text: String)

private suspend fun loadTranscriptWithFallback(
    videoId: String?,
    subtitles: List<SubtitleOption>
): List<LocalTranscriptLine> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
    val primary = try {
        TranscriptSearchHelper.loadCues(videoId, subtitles).map { LocalTranscriptLine(it.startSec, it.text) }
    } catch (_: Throwable) {
        emptyList()
    }
    if (primary.isNotEmpty()) return@withContext primary

    fun decodeEntities(s: String): String = s
        .replace(Regex("<[^>]+>"), " ")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&#x27;", "'")
        .replace("&nbsp;", " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    fun parseTimeToSec(raw: String): Float? {
        val t = raw.trim().replace(',', '.')
        if (t.isEmpty()) return null
        if (t.endsWith("ms", true)) return t.dropLast(2).toFloatOrNull()?.div(1000f)
        if (t.endsWith("s", true)) return t.dropLast(1).toFloatOrNull()
        val parts = t.split(":")
        return when (parts.size) {
            3 -> {
                val h = parts[0].toFloatOrNull() ?: return null
                val m = parts[1].toFloatOrNull() ?: return null
                val s = parts[2].toFloatOrNull() ?: return null
                h * 3600f + m * 60f + s
            }
            2 -> {
                val m = parts[0].toFloatOrNull() ?: return null
                val s = parts[1].toFloatOrNull() ?: return null
                m * 60f + s
            }
            else -> t.toFloatOrNull()
        }
    }

    fun dedupCues(src: List<LocalTranscriptLine>): List<LocalTranscriptLine> {
        if (src.size <= 1) return src
        val out = ArrayList<LocalTranscriptLine>(src.size)
        var prevTxt = ""
        for (line in src) {
            val t = line.text.trim()
            if (t.isBlank()) continue
            if (t.equals(prevTxt, ignoreCase = true)) continue
            out.add(LocalTranscriptLine(line.startSec, t))
            prevTxt = t
        }
        return out
    }

    fun parseBody(raw: String): List<LocalTranscriptLine> {
        val trimmed = raw.trim().removePrefix("\uFEFF")
        if (trimmed.isEmpty()) return emptyList()
        val out = ArrayList<LocalTranscriptLine>()
        if (trimmed.startsWith("{")) {
            try {
                val evs = org.json.JSONObject(trimmed).optJSONArray("events")
                if (evs != null) {
                    for (i in 0 until evs.length()) {
                        val e = evs.optJSONObject(i) ?: continue
                        val segs = e.optJSONArray("segs") ?: continue
                        val sb = StringBuilder()
                        for (j in 0 until segs.length()) {
                            sb.append(segs.optJSONObject(j)?.optString("utf8", "").orEmpty())
                        }
                        val txt = decodeEntities(sb.toString())
                        if (txt.isNotBlank()) {
                            out.add(LocalTranscriptLine(e.optLong("tStartMs", 0L) / 1000f, txt))
                        }
                    }
                }
            } catch (_: Throwable) {}
            if (out.isNotEmpty()) return dedupCues(out)
        }
        // WebVTT и SRT (00:01:23.450 --> 00:01:26.100)
        if (trimmed.contains("-->")) {
            val lines = trimmed.lines()
            var i = 0
            while (i < lines.size) {
                val l = lines[i].trim()
                if (l.contains("-->")) {
                    val startTok = l.substringBefore("-->").trim().substringAfterLast(' ')
                    val sec = parseTimeToSec(startTok)
                    val sb = StringBuilder()
                    i++
                    while (i < lines.size) {
                        val nextL = lines[i].trim()
                        if (nextL.isEmpty() || nextL.contains("-->")) break
                        if (sb.isNotEmpty()) sb.append(' ')
                        sb.append(nextL)
                        i++
                    }
                    val txt = decodeEntities(sb.toString())
                    if (sec != null && txt.isNotBlank()) {
                        out.add(LocalTranscriptLine(sec, txt))
                    }
                } else {
                    i++
                }
            }
            if (out.isNotEmpty()) return dedupCues(out)
        }
        // XML srv1 (<text start="...">)
        Regex("<text[^>]*start=[\"']([0-9.]+)[\"'][^>]*>([\\s\\S]*?)</text>", RegexOption.IGNORE_CASE)
            .findAll(trimmed).forEach { m ->
                val sec = m.groupValues[1].toFloatOrNull() ?: 0f
                val txt = decodeEntities(m.groupValues[2])
                if (txt.isNotBlank()) out.add(LocalTranscriptLine(sec, txt))
            }
        if (out.isNotEmpty()) return dedupCues(out)
        // XML srv3 (<p t="...">)
        Regex("<p[^>]*\\bt=[\"']([0-9]+)[\"'][^>]*>([\\s\\S]*?)</p>", RegexOption.IGNORE_CASE)
            .findAll(trimmed).forEach { m ->
                val ms = m.groupValues[1].toLongOrNull() ?: 0L
                val txt = decodeEntities(m.groupValues[2])
                if (txt.isNotBlank()) out.add(LocalTranscriptLine(ms / 1000f, txt))
            }
        if (out.isNotEmpty()) return dedupCues(out)
        // TTML (<p begin="00:00:12.340">)
        Regex("<p[^>]*\\bbegin=[\"']([^\"']+)[\"'][^>]*>([\\s\\S]*?)</p>", RegexOption.IGNORE_CASE)
            .findAll(trimmed).forEach { m ->
                val sec = parseTimeToSec(m.groupValues[1]) ?: 0f
                val txt = decodeEntities(m.groupValues[2])
                if (txt.isNotBlank()) out.add(LocalTranscriptLine(sec, txt))
            }
        return dedupCues(out)
    }

    fun replaceFmt(url: String, fmt: String): String {
        val fmtRegex = Regex("([?&])fmt=[^&]*", RegexOption.IGNORE_CASE)
        return if (fmtRegex.containsMatchIn(url)) {
            fmtRegex.replace(url, "$1fmt=$fmt")
        } else {
            val sep = if (url.contains("?")) "&" else "?"
            "${url}${sep}fmt=$fmt"
        }
    }

    val authCookie = com.nothingtube.app.data.YouTubeAuthManager.getCookieString()
    fun fetchUrl(url: String): List<LocalTranscriptLine> {
        val clean = url.trim()
        if (clean.isBlank()) return emptyList()
        val candidates = linkedSetOf(
            replaceFmt(clean, "json3"),
            clean,
            replaceFmt(clean, "vtt"),
            replaceFmt(clean, "srv3")
        )
        for (u in candidates) {
            try {
                val rb = okhttp3.Request.Builder()
                    .url(u)
                    .header("User-Agent", com.nothingtube.app.data.NetworkClient.USER_AGENT)
                    .header("Accept-Language", "ru-RU,ru;q=0.9,en;q=0.8")
                    .header("Referer", "https://www.youtube.com/")
                    .get()
                if (!authCookie.isNullOrBlank()) rb.header("Cookie", authCookie)
                com.nothingtube.app.data.NetworkClient.okHttpClient.newCall(rb.build()).execute().use { r ->
                    if (r.isSuccessful) {
                        val parsed = parseBody(r.body?.string().orEmpty())
                        if (parsed.isNotEmpty()) return parsed
                    }
                }
            } catch (_: Throwable) {}
        }
        return emptyList()
    }

    // 1. Пробуем переданные дорожки напрямую
    val sortedSubs = subtitles.sortedByDescending {
        val l = it.languageTag.lowercase()
        when { l.startsWith("ru") -> 3; l.startsWith("en") -> 2; else -> 1 }
    }
    for (s in sortedSubs) {
        val parsed = fetchUrl(s.url)
        if (parsed.isNotEmpty()) return@withContext parsed
    }

    val vid = videoId?.trim().orEmpty()
    if (vid.length != 11) return@withContext emptyList()

    // 2. Запрашиваем captionTracks через актуальные клиенты InnerTube (IOS -> ANDROID_VR -> WEB -> MWEB)
    data class CapClient(val name: String, val ver: String, val id: String, val ua: String, val endpoint: String, val withAuth: Boolean)
    val clients = listOf(
        CapClient("IOS", "20.14.2", "5", "com.google.ios.youtube/20.14.2 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)", "https://youtubei.googleapis.com/youtubei/v1/player?prettyPrint=false", false),
        CapClient("ANDROID_VR", "1.60.19", "28", "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip", "https://youtubei.googleapis.com/youtubei/v1/player?prettyPrint=false", false),
        CapClient("WEB", "2.20250311.03.00", "1", com.nothingtube.app.data.NetworkClient.USER_AGENT, "https://www.youtube.com/youtubei/v1/player?prettyPrint=false", true),
        CapClient("MWEB", "2.20250311.03.00", "2", "Mozilla/5.0 (iPhone; CPU iPhone OS 18_3_2 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.3.1 Mobile/15E148 Safari/604.1", "https://m.youtube.com/youtubei/v1/player?prettyPrint=false", true)
    )
    val jsonMedia = "application/json; charset=utf-8".toMediaType()
    for (cl in clients) {
        try {
            val bodyObj = org.json.JSONObject().apply {
                put("videoId", vid)
                put("context", org.json.JSONObject().put("client", org.json.JSONObject().apply {
                    put("clientName", cl.name)
                    put("clientVersion", cl.ver)
                    put("hl", "ru")
                    put("gl", "RU")
                }))
            }
            val rb = okhttp3.Request.Builder()
                .url(cl.endpoint)
                .post(bodyObj.toString().toRequestBody(jsonMedia))
                .header("User-Agent", cl.ua)
                .header("Content-Type", "application/json")
                .header("X-YouTube-Client-Name", cl.id)
                .header("X-YouTube-Client-Version", cl.ver)
            if (cl.withAuth && !authCookie.isNullOrBlank()) {
                val origin = if (cl.name == "MWEB") "https://m.youtube.com" else "https://www.youtube.com"
                rb.header("Origin", origin)
                rb.header("Cookie", authCookie)
                com.nothingtube.app.data.YouTubeAuthManager.buildSapisidHash(origin)?.let { h ->
                    rb.header("Authorization", h)
                    rb.header("X-Origin", origin)
                }
            }
            val raw = com.nothingtube.app.data.NetworkClient.okHttpClient.newCall(rb.build()).execute().use { r ->
                if (r.isSuccessful) r.body?.string().orEmpty() else ""
            }
            if (raw.startsWith("{")) {
                val tracks = org.json.JSONObject(raw)
                    .optJSONObject("captions")
                    ?.optJSONObject("playerCaptionsTracklistRenderer")
                    ?.optJSONArray("captionTracks")
                if (tracks != null && tracks.length() > 0) {
                    val ranked = ArrayList<Pair<Int, String>>()
                    for (i in 0 until tracks.length()) {
                        val t = tracks.optJSONObject(i) ?: continue
                        val u = t.optString("baseUrl", "").trim()
                        if (u.isBlank()) continue
                        val lang = t.optString("languageCode", "").lowercase()
                        val isAsr = t.optString("kind", "").equals("asr", true)
                        val score = when {
                            lang.startsWith("ru") && !isAsr -> 100
                            lang.startsWith("ru") -> 90
                            lang.startsWith("en") && !isAsr -> 70
                            lang.startsWith("en") -> 60
                            !isAsr -> 40
                            else -> 20
                        }
                        ranked.add(score to u)
                    }
                    for ((_, trackUrl) in ranked.sortedByDescending { it.first }) {
                        val parsed = fetchUrl(trackUrl)
                        if (parsed.isNotEmpty()) return@withContext parsed
                    }
                }
            }
        } catch (_: Throwable) {}
    }

    // 3. Резерв через timedtext
    for (u in listOf(
        "https://www.youtube.com/api/timedtext?v=$vid&lang=ru&fmt=json3",
        "https://www.youtube.com/api/timedtext?v=$vid&lang=ru&kind=asr&fmt=json3",
        "https://www.youtube.com/api/timedtext?v=$vid&lang=ru&fmt=vtt",
        "https://www.youtube.com/api/timedtext?v=$vid&lang=en&fmt=json3",
        "https://www.youtube.com/api/timedtext?v=$vid&lang=en&kind=asr&fmt=json3"
    )) {
        val parsed = fetchUrl(u)
        if (parsed.isNotEmpty()) return@withContext parsed
    }
    emptyList()
}

@Composable
internal fun TranscriptSearchSheet(
    videoId: String?,
    subtitles: List<SubtitleOption>,
    isFullscreen: Boolean,
    onSeekTo: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val isYtMode = com.nothingtube.app.data.UiStyleManager.uiPreset.collectAsState().value == "youtube"
    val isLight = NothingColors.isLightTheme
    val accent = if (isYtMode) Color(0xFF3EA6FF) else NothingColors.Red
    val sheetFill = when {
        isYtMode && isLight -> Color.White
        isYtMode -> Color(0xFF212121)
        isLight -> NothingColors.Surface
        else -> Color(0xF5111118)
    }
    val sheetBorder = Brush.verticalGradient(listOf(accent.copy(alpha = 0.55f), if (isLight) NothingColors.Border else Color(0x22FFFFFF)))

    var query by remember(videoId) { mutableStateOf("") }
    var loading by remember(videoId) { mutableStateOf(true) }
    var cues by remember(videoId) { mutableStateOf<List<LocalTranscriptLine>>(emptyList()) }

    LaunchedEffect(videoId, subtitles) {
        loading = true
        cues = loadTranscriptWithFallback(videoId, subtitles)
        loading = false
    }

    val matches = remember(cues, query) {
        val q = query.trim()
        if (q.isBlank()) cues.take(80)
        else cues.filter { it.text.contains(q, ignoreCase = true) }.take(120)
    }
    val dismissThresholdPx = with(LocalDensity.current) { 86.dp.toPx() }
    var dragPx by remember { mutableFloatStateOf(0f) }
    var draggingHandle by remember { mutableStateOf(false) }
    val animDragY by animateFloatAsState(
        targetValue = dragPx,
        animationSpec = if (draggingHandle) tween(0) else spring(dampingRatio = 0.80f, stiffness = 420f),
        label = "trSheetDragY"
    )

    Box(
        contentAlignment = if (isFullscreen) Alignment.Center else Alignment.BottomCenter,
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x94000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)
            .statusBarsPadding()
            .then(if (isYtMode && !isFullscreen) Modifier else Modifier.navigationBarsPadding().padding(horizontal = 12.dp, vertical = 14.dp))
            .displayCutoutPadding()
    ) {
        Surface(
            shape = if (isYtMode && !isFullscreen) RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp) else RoundedCornerShape(24.dp),
            color = sheetFill,
            border = if (isYtMode || !isLight) null else BorderStroke(0.7.dp, NothingColors.BorderSubtle),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .heightIn(max = if (isFullscreen) 340.dp else 520.dp)
                .graphicsLayer { translationY = animDragY }
                .then(if (isYtMode && !isFullscreen) Modifier.navigationBarsPadding() else Modifier)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 14.dp)) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(dismissThresholdPx) {
                            detectVerticalDragGestures(
                                onDragStart = { draggingHandle = true },
                                onDragEnd = {
                                    draggingHandle = false
                                    if (dragPx >= dismissThresholdPx) {
                                        NothingHaptics.tick()
                                        onDismiss()
                                    } else dragPx = 0f
                                },
                                onDragCancel = { draggingHandle = false; dragPx = 0f }
                            ) { change, dragAmount ->
                                change.consume()
                                dragPx = (dragPx + dragAmount).coerceAtLeast(0f)
                            }
                        }
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                            NothingHaptics.tick()
                            onDismiss()
                        }
                        .padding(top = 2.dp, bottom = 8.dp)
                ) {
                    Box(modifier = Modifier.width(42.dp).height(4.dp).clip(CircleShape).background(if (isLight) Color(0xFFBEBECA) else Color(0x4DFFFFFF)))
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = accent, modifier = Modifier.size(19.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Поиск слов в видео",
                            color = NothingColors.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(30.dp).clip(CircleShape).background(NothingColors.SurfaceElevated).clickable(onClick = onDismiss)
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Закрыть", tint = NothingColors.White, modifier = Modifier.size(16.dp))
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it.take(80) },
                    placeholder = { Text("Введи слово или фразу из видео...", color = NothingColors.TextMuted, fontSize = 12.5.sp) },
                    singleLine = true,
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Очистить",
                                tint = NothingColors.TextSecondary,
                                modifier = Modifier.size(18.dp).clickable { query = "" }
                            )
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = NothingColors.SurfaceElevated,
                        unfocusedContainerColor = NothingColors.SurfaceElevated,
                        focusedBorderColor = accent,
                        unfocusedBorderColor = NothingColors.Border,
                        focusedTextColor = NothingColors.White,
                        unfocusedTextColor = NothingColors.White,
                        cursorColor = accent
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                when {
                    loading -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp)
                        ) {
                            CircularProgressIndicator(color = accent, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Загрузка субтитров...", color = NothingColors.TextSecondary, fontSize = 12.5.sp)
                        }
                    }
                    cues.isEmpty() -> {
                        Text(
                            text = "Для этого видео субтитры недоступны — поиск по словам невозможен.",
                            color = NothingColors.TextSecondary,
                            fontSize = 12.5.sp,
                            modifier = Modifier.padding(vertical = 20.dp)
                        )
                    }
                    matches.isEmpty() -> {
                        Text(
                            text = "По запросу «$query» совпадений в субтитрах не найдено.",
                            color = NothingColors.TextSecondary,
                            fontSize = 12.5.sp,
                            modifier = Modifier.padding(vertical = 20.dp)
                        )
                    }
                    else -> {
                        Text(
                            text = if (query.isBlank()) "Фрагменты субтитров (${cues.size})" else "Найдено совпадений: ${matches.size}",
                            color = NothingColors.TextMuted,
                            fontFamily = NothingColors.MonoFont,
                            fontSize = 10.sp,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp),
                            modifier = Modifier.weight(1f, fill = false)
                        ) {
                            items(matches, key = { "${it.startSec}_${it.text.hashCode()}" }) { cue ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(13.dp))
                                        .background(NothingColors.SurfaceElevated)
                                        .bounceClickable(scaleDown = 0.98f) {
                                            NothingHaptics.tick()
                                            onSeekTo(cue.startSec)
                                            onDismiss()
                                        }
                                        .padding(horizontal = 10.dp, vertical = 9.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(accent.copy(alpha = 0.18f))
                                            .padding(horizontal = 7.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = YouTubeRepository.formatDuration(cue.startSec.toLong()),
                                            color = accent,
                                            fontFamily = NothingColors.MonoFont,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp
                                        )
                                    }
                                    Text(
                                        text = cue.text,
                                        color = NothingColors.White,
                                        fontSize = 12.5.sp,
                                        lineHeight = 17.sp,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun HeatmapPeaksSheet(
    peaks: List<HeatmapPeak>,
    currentSec: Float,
    isDigestActive: Boolean,
    isFullscreen: Boolean,
    onSelectPeak: (HeatmapPeak) -> Unit,
    onToggleDigest: () -> Unit,
    onDismiss: () -> Unit
) {
    val isLight = NothingColors.isLightTheme
    val accent = NothingColors.Red
    val sheetFill = if (isLight) NothingColors.Surface else Color(0xF5111118)
    val sheetBorder = Brush.verticalGradient(listOf(accent.copy(alpha = 0.55f), if (isLight) NothingColors.Border else Color(0x22FFFFFF)))

    val hmThresholdPx = with(LocalDensity.current) { 86.dp.toPx() }
    var hmDragPx by remember { mutableFloatStateOf(0f) }
    var hmDragging by remember { mutableStateOf(false) }
    val hmAnimY by animateFloatAsState(
        targetValue = hmDragPx,
        animationSpec = if (hmDragging) tween(0) else spring(dampingRatio = 0.80f, stiffness = 420f),
        label = "hmSheetDragY"
    )
    Box(
        contentAlignment = if (isFullscreen) Alignment.Center else Alignment.BottomCenter,
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x94000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)
            .statusBarsPadding()
            .navigationBarsPadding()
            .displayCutoutPadding()
            .padding(horizontal = 12.dp, vertical = 14.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = sheetFill,
            border = if (!isLight) null else BorderStroke(0.7.dp, NothingColors.BorderSubtle),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .heightIn(max = if (isFullscreen) 330.dp else 460.dp)
                .graphicsLayer { translationY = hmAnimY }
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 14.dp)) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(hmThresholdPx) {
                            detectVerticalDragGestures(
                                onDragStart = { hmDragging = true },
                                onDragEnd = {
                                    hmDragging = false
                                    if (hmDragPx >= hmThresholdPx) {
                                        NothingHaptics.tick()
                                        onDismiss()
                                    } else hmDragPx = 0f
                                },
                                onDragCancel = { hmDragging = false; hmDragPx = 0f }
                            ) { change, dragAmount ->
                                change.consume()
                                hmDragPx = (hmDragPx + dragAmount).coerceAtLeast(0f)
                            }
                        }
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                            NothingHaptics.tick()
                            onDismiss()
                        }
                        .padding(top = 2.dp, bottom = 8.dp)
                ) {
                    Box(modifier = Modifier.width(42.dp).height(4.dp).clip(CircleShape).background(if (isLight) Color(0xFFBEBECA) else Color(0x4DFFFFFF)))
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Whatshot, contentDescription = null, tint = Color(0xFFFF6B35), modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Топ-моменты", color = NothingColors.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(30.dp).clip(CircleShape).background(NothingColors.SurfaceElevated).clickable(onClick = onDismiss)
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Закрыть", tint = NothingColors.White, modifier = Modifier.size(16.dp))
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isDigestActive) Color(0x28FF3B30) else accent)
                        .border(1.dp, if (isDigestActive) accent else Color.Transparent, RoundedCornerShape(14.dp))
                        .bounceClickable(scaleDown = 0.97f) {
                            NothingHaptics.confirm()
                            onToggleDigest()
                            onDismiss()
                        }
                        .padding(vertical = 11.dp, horizontal = 14.dp)
                ) {
                    Icon(
                        imageVector = if (isDigestActive) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = if (isDigestActive) accent else Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isDigestActive) "ОСТАНОВИТЬ ДАЙДЖЕСТ" else "РЕЖИМ ДАЙДЖЕСТ (ТОП-${peaks.size} СЦЕН ПО 18С)",
                        color = if (isDigestActive) accent else Color.White,
                        fontFamily = NothingColors.MonoFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(peaks, key = { "pk_${it.peakSec}" }) { pk ->
                        val isNear = kotlin.math.abs(currentSec - pk.peakSec) <= 12f
                        val pct = (pk.score * 100f).roundToInt().coerceIn(10, 100)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isNear) accent.copy(alpha = 0.16f) else NothingColors.SurfaceElevated)
                                .border(0.9.dp, if (isNear) accent else NothingColors.Border, RoundedCornerShape(14.dp))
                                .bounceClickable(scaleDown = 0.98f) {
                                    NothingHaptics.tick()
                                    onSelectPeak(pk)
                                    onDismiss()
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0x28FF6B35))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = YouTubeRepository.formatDuration(pk.startSec.toLong()),
                                    color = Color(0xFFFF6B35),
                                    fontFamily = NothingColors.MonoFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.5.sp
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Горячий момент #${pk.rank}",
                                    color = NothingColors.White,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(CircleShape)
                                        .background(Color(0x22FFFFFF))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(pk.score.coerceIn(0.15f, 1f))
                                            .height(4.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFFFF6B35))
                                    )
                                }
                            }
                            Text(
                                text = "$pct%",
                                color = Color(0xFFFF6B35),
                                fontFamily = NothingColors.MonoFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun DigestModeBanner(
    currentIdx: Int,
    total: Int,
    secondsLeft: Int,
    onNextPeak: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        modifier = modifier
            .clip(CircleShape)
            .background(Color(0xDC0A0A10))
            .border(1.dp, Color(0xFFFF6B35).copy(alpha = 0.85f), CircleShape)
            .padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp)
    ) {
        Icon(Icons.Rounded.Whatshot, contentDescription = null, tint = Color(0xFFFF6B35), modifier = Modifier.size(14.dp))
        Text(
            text = "ДАЙДЖЕСТ ${currentIdx + 1}/$total • ${secondsLeft}с",
            color = Color.White,
            fontFamily = NothingColors.MonoFont,
            fontWeight = FontWeight.Bold,
            fontSize = 9.5.sp
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(Color(0x28FFFFFF))
                .clickable(onClick = onNextPeak)
        ) {
            Icon(Icons.Rounded.SkipNext, contentDescription = "Дальше", tint = Color.White, modifier = Modifier.size(14.dp))
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(Color(0x33FF3B30))
                .clickable(onClick = onStop)
        ) {
            Icon(Icons.Rounded.Close, contentDescription = "Стоп", tint = Color.White, modifier = Modifier.size(13.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AntiSpoilerSettingsDialog(
    onDismiss: () -> Unit
) {
    val enabled by ContentFilterManager.enabled.collectAsState()
    val words by ContentFilterManager.blockedWords.collectAsState()
    val channels by ContentFilterManager.blockedChannels.collectAsState()
    var wordInput by remember { mutableStateOf("") }
    val accent = NothingColors.Red

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = if (NothingColors.isLightTheme) NothingColors.Surface else Color(0xF5111118),
            border = BorderStroke(1.dp, Brush.verticalGradient(listOf(accent.copy(alpha = 0.6f), NothingColors.Border))),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .heightIn(max = 560.dp)
                .padding(horizontal = 16.dp, vertical = 18.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Block, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Анти-спойлер", color = NothingColors.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(30.dp).clip(CircleShape).background(NothingColors.SurfaceElevated).clickable(onClick = onDismiss)
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Закрыть", tint = NothingColors.White, modifier = Modifier.size(16.dp))
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(NothingColors.SurfaceElevated)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text("Фильтровать ленту и похожие", color = NothingColors.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text("Скрывает видео со стоп-словами и заблокированные каналы", color = NothingColors.TextSecondary, fontSize = 11.sp)
                    }
                    Switch(
                        checked = enabled,
                        onCheckedChange = { ContentFilterManager.setEnabled(it) },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = accent)
                    )
                }

                Text("СТОП-СЛОВА (${words.size})", color = NothingColors.TextMuted, fontFamily = NothingColors.MonoFont, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = wordInput,
                        onValueChange = { wordInput = it.take(40) },
                        placeholder = { Text("Например: спойлер, финал...", color = NothingColors.TextMuted, fontSize = 12.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = NothingColors.SurfaceElevated,
                            unfocusedContainerColor = NothingColors.SurfaceElevated,
                            focusedBorderColor = accent,
                            unfocusedBorderColor = NothingColors.Border,
                            focusedTextColor = NothingColors.White,
                            unfocusedTextColor = NothingColors.White,
                            cursorColor = accent
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (wordInput.trim().length >= 2) accent else NothingColors.SurfaceElevated)
                            .clickable(enabled = wordInput.trim().length >= 2) {
                                if (ContentFilterManager.addBlockedWord(wordInput)) {
                                    NothingHaptics.confirm()
                                    wordInput = ""
                                }
                            }
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Добавить", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
                if (words.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        words.forEach { w ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(accent.copy(alpha = 0.16f))
                                    .border(0.8.dp, accent.copy(alpha = 0.55f), CircleShape)
                                    .clickable {
                                        NothingHaptics.tick()
                                        ContentFilterManager.removeBlockedWord(w)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(w, color = NothingColors.White, fontSize = 12.sp)
                                Spacer(modifier = Modifier.width(5.dp))
                                Icon(Icons.Rounded.Close, contentDescription = "Убрать", tint = accent, modifier = Modifier.size(13.dp))
                            }
                        }
                    }
                }

                Text("СКРЫТЫЕ КАНАЛЫ (${channels.size})", color = NothingColors.TextMuted, fontFamily = NothingColors.MonoFont, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                if (channels.isEmpty()) {
                    Text(
                        text = "Чтобы скрыть канал, нажми ⋮ или удержи любую карточку видео в ленте -> «Скрыть канал».",
                        color = NothingColors.TextSecondary,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp
                    )
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        channels.forEach { ch ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(NothingColors.SurfaceElevated)
                                    .border(0.8.dp, NothingColors.Border, CircleShape)
                                    .clickable {
                                        NothingHaptics.tick()
                                        ContentFilterManager.removeBlockedChannel(ch)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(ch, color = NothingColors.White, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Spacer(modifier = Modifier.width(5.dp))
                                Icon(Icons.Rounded.Close, contentDescription = "Вернуть", tint = NothingColors.TextSecondary, modifier = Modifier.size(13.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
