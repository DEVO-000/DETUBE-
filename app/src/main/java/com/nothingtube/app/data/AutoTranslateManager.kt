package com.nothingtube.app.data

import android.util.LruCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Request
import org.json.JSONArray
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

object AutoTranslateManager {
    private val cache = LruCache<String, String>(360)
    private val inFlight = ConcurrentHashMap<String, kotlinx.coroutines.Deferred<String?>>()
    private val cyrillicRegex = Regex("[А-Яа-яЁё]")
    private val latinRegex = Regex("[A-Za-z]")
    private val nonAsciiForeignRegex = Regex("[\u3040-\u30FF\u3400-\u9FFF\uAC00-\uD7AF\u0600-\u06FF\u0900-\u097F\u0E00-\u0E7F]")
    private val urlRegex = Regex("https?://\\S+")

    fun uiText(ru: String, en: String): String = if (AppSettings.appLanguage.value == "en") en else ru

    fun needsTranslation(raw: String, targetLang: String = AppSettings.appLanguage.value): Boolean {
        val stripped = urlRegex.replace(raw, "").trim()
        if (stripped.length < 3) return false
        val cyrCount = cyrillicRegex.findAll(stripped).count()
        val latCount = latinRegex.findAll(stripped).count()
        val foreignCount = nonAsciiForeignRegex.findAll(stripped).count()
        val totalLetters = cyrCount + latCount + foreignCount
        if (totalLetters < 2) return false
        return if (targetLang == "en") {
            (cyrCount >= 2 || foreignCount >= 2) && (latCount < totalLetters * 0.72)
        } else {
            (foreignCount >= 2 || latCount >= 4) && (cyrCount < totalLetters * 0.35)
        }
    }

    fun getCached(raw: String, targetLang: String = AppSettings.appLanguage.value): String? {
        val clean = raw.trim()
        if (clean.isEmpty()) return null
        val key = "${targetLang}_${clean.hashCode()}_${clean.length}"
        return synchronized(cache) { cache.get(key) }
    }

    suspend fun translate(raw: String, targetLang: String = AppSettings.appLanguage.value): String? {
        val clean = raw.trim()
        if (clean.isEmpty() || !needsTranslation(clean, targetLang)) return null
        val safeLang = if (targetLang == "en") "en" else "ru"
        val key = "${safeLang}_${clean.hashCode()}_${clean.length}"
        synchronized(cache) { cache.get(key) }?.let { return it }
        return withTimeoutOrNull(6_500L) {
            withContext(Dispatchers.IO) {
                try {
                    val chunks = splitForTranslate(clean, 1400)
                    val sb = StringBuilder()
                    for ((idx, chunk) in chunks.withIndex()) {
                        val translatedChunk = fetchTranslateChunk(chunk, safeLang) ?: return@withContext null
                        if (idx > 0) sb.append("\n")
                        sb.append(translatedChunk)
                    }
                    val result = sb.toString().trim()
                    if (result.isNotBlank() && !result.equals(clean, ignoreCase = true)) {
                        synchronized(cache) { cache.put(key, result) }
                        result
                    } else null
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    null
                }
            }
        }
    }

    private fun splitForTranslate(text: String, maxLen: Int): List<String> {
        if (text.length <= maxLen) return listOf(text)
        val out = ArrayList<String>()
        val cur = StringBuilder()
        for (line in text.lines()) {
            if (cur.length + line.length + 1 > maxLen && cur.isNotEmpty()) {
                out.add(cur.toString())
                cur.setLength(0)
            }
            if (cur.isNotEmpty()) cur.append("\n")
            cur.append(line.take(maxLen))
            if (out.size >= 4) break
        }
        if (cur.isNotEmpty() && out.size < 4) out.add(cur.toString())
        return out
    }

    private fun fetchTranslateChunk(chunk: String, targetLang: String): String? {
        val encoded = URLEncoder.encode(chunk, "UTF-8")
        val url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=$targetLang&dt=t&q=$encoded"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", NetworkClient.USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build()
        return NetworkClient.probeHttpClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty().trim()
            if (!resp.isSuccessful || !body.startsWith("[")) return@use null
            val root = JSONArray(body)
            val sentences = root.optJSONArray(0) ?: return@use null
            val out = StringBuilder()
            for (i in 0 until sentences.length()) {
                val seg = sentences.optJSONArray(i)?.optString(0, "").orEmpty()
                out.append(seg)
            }
            out.toString().trim().takeIf { it.isNotBlank() }
        }
    }
}
