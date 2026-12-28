package com.nothingtube.app.data

import android.content.Intent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.URI
import java.util.Locale

data class IncomingYouTubeLink(
    val video: VideoCardItem,
    val startSec: Float,
    val isShort: Boolean,
    val watchPartyCode: String? = null,
    val bypassChooser: Boolean = false,
    val nonce: Long = System.currentTimeMillis()
)

object IncomingLinkHandler {
    private val strictVideoIdRegex = Regex("^[a-zA-Z0-9_-]{11}$")
    private val _pendingLink = MutableStateFlow<IncomingYouTubeLink?>(null)
    val pendingLink: StateFlow<IncomingYouTubeLink?> = _pendingLink.asStateFlow()

    fun handleIntent(intent: Intent?): Boolean {
        if (intent == null) return false
        val rawText = when (intent.action) {
            Intent.ACTION_VIEW -> intent.dataString
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            else -> null
        }?.trim().orEmpty()
        if (rawText.isBlank()) return false
        val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)?.trim().orEmpty()
        return dispatchUrl(rawText, subject, bypassChooser = false)
    }

    fun openInternalUrl(rawUrl: String, titleHint: String = ""): Boolean {
        val clean = rawUrl.trim()
        if (clean.isBlank()) return false
        val normalized = if (clean.startsWith("www.", ignoreCase = true)) "https://$clean" else clean
        return dispatchUrl(normalized, titleHint, bypassChooser = true)
    }

    private fun dispatchUrl(rawText: String, subject: String, bypassChooser: Boolean): Boolean {
        val urlMatch = Regex("https?://[^\\s]+").find(rawText)?.value?.trimEnd('.', ',', ')', ']', ';', '!', '?') ?: return false
        val parsedUri = try { URI(urlMatch) } catch (_: Throwable) { return false }
        val scheme = parsedUri.scheme?.lowercase(Locale.US).orEmpty()
        val host = parsedUri.host?.lowercase(Locale.US).orEmpty()
        val isYtHost = (scheme == "https" || scheme == "http") && (
            host == "youtube.com" || host.endsWith(".youtube.com") ||
            host == "youtu.be" ||
            host == "youtube-nocookie.com" || host.endsWith(".youtube-nocookie.com")
        )
        if (!isYtHost) return false
        val videoId = InnerTubeFallback.extractVideoId(urlMatch)
            ?.takeIf { strictVideoIdRegex.matches(it) } ?: return false
        val isShort = urlMatch.contains("/shorts/", ignoreCase = true)
        val startSec = parseStartSeconds(urlMatch)
        val watchPartyCode = WatchPartyManager.extractRoomCode(
            Regex("[?&]nt_room=([a-zA-Z0-9_-]{6,16})", RegexOption.IGNORE_CASE)
                .find(urlMatch)?.groupValues?.get(1).orEmpty()
        )
        val canonicalUrl = if (isShort) {
            "https://www.youtube.com/shorts/$videoId"
        } else {
            "https://www.youtube.com/watch?v=$videoId"
        }
        val sharedTitle = subject.trim().ifBlank { "Видео YouTube" }
        val card = VideoCardItem(
            id = canonicalUrl,
            url = canonicalUrl,
            title = sharedTitle,
            channel = "YouTube",
            avatarUrl = null,
            thumbnailUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
            durationText = "",
            metaText = "YOUTUBE",
            isLive = false,
            isShort = isShort
        )
        _pendingLink.value = IncomingYouTubeLink(
            video = card,
            startSec = startSec,
            isShort = isShort,
            watchPartyCode = watchPartyCode,
            bypassChooser = bypassChooser
        )
        NetworkClient.log("Открыто видео (${if (bypassChooser) "внутри" else "извне"}): $videoId (${startSec.toInt()}с)")
        return true
    }

    fun consume() {
        _pendingLink.value = null
    }

    private fun parseStartSeconds(url: String): Float {
        val raw = Regex("[?&](?:t|start)=([0-9hmsHMS]+)").find(url)?.groupValues?.get(1)?.lowercase()
            ?: return 0f
        raw.toLongOrNull()?.let { return it.coerceAtLeast(0L).toFloat() }
        val cleanSec = raw.removeSuffix("s").toLongOrNull()
        if (cleanSec != null) return cleanSec.coerceAtLeast(0L).toFloat()
        var total = 0L
        Regex("(\\d+)([hms])").findAll(raw).forEach { m ->
            val v = m.groupValues[1].toLongOrNull() ?: 0L
            when (m.groupValues[2]) {
                "h" -> total += v * 3600L
                "m" -> total += v * 60L
                "s" -> total += v
            }
        }
        return total.coerceAtLeast(0L).toFloat()
    }
}
