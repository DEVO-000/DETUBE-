package com.nothingtube.app.data

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.Socket
import java.net.URI
import java.util.concurrent.TimeUnit
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

data class PairedTvAccountPayload(
    val cookie: String,
    val name: String,
    val handle: String,
    val avatarUrl: String?
)

object TvAccountPairingManager {
    private const val DB_BASE_URL = "https://nothingtube-sync-default-rtdb.europe-west1.firebasedatabase.app"
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    private val ipv4Dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val all = Dns.SYSTEM.lookup(hostname)
            val v4 = all.filterIsInstance<Inet4Address>()
            val other = all.filter { it !is Inet4Address }
            return if (v4.isNotEmpty()) v4 + other else all
        }
    }

    private val directClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(ipv4Dns)
            .connectTimeout(7, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    fun generateCode(): String = (100_000..999_999).random().toString()

    private fun pairUrl(code: String): String = "$DB_BASE_URL/rooms/NT_TV_PAIR/${code.filter { it.isDigit() }}.json"

    private fun executeSmart(context: Context, method: String, url: String, jsonBody: String? = null): Pair<Int, String> {
        return try {
            val rb = Request.Builder().url(url).header("Accept", "application/json")
            when (method) {
                "PUT" -> rb.put((jsonBody ?: "{}").toRequestBody(JSON_MEDIA)).header("Content-Type", "application/json")
                "DELETE" -> rb.delete()
                else -> rb.get()
            }
            directClient.newCall(rb.build()).execute().use { resp ->
                resp.code to resp.body?.string().orEmpty()
            }
        } catch (err: Throwable) {
            val port = NativeByeDpiEngine.getRunningPort()
            if (port <= 0 || NothingDpiProxy.isVpnActive.value) throw err
            executeViaSocks5(port, method, url, jsonBody)
        }
    }

    private fun executeViaSocks5(port: Int, method: String, url: String, jsonBody: String?): Pair<Int, String> {
        var rawSock: Socket? = null
        var sslSock: SSLSocket? = null
        try {
            val uri = URI(url)
            val host = uri.host ?: throw IllegalArgumentException("Bad host")
            val path = uri.rawPath?.takeIf { it.isNotEmpty() } ?: "/"
            val ipv4 = try { InetAddress.getAllByName(host).firstOrNull { it is Inet4Address } } catch (_: Throwable) { null }
            rawSock = NativeByeDpiEngine.openSocks5Tunnel(port, host, 443, ipv4, 7_000)
            val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
            sslSock = factory.createSocket(rawSock, host, 443, true) as SSLSocket
            sslSock.soTimeout = 10_000
            val params = sslSock.sslParameters
            params.serverNames = listOf(SNIHostName(host))
            sslSock.sslParameters = params
            sslSock.startHandshake()
            val bodyBytes = jsonBody?.toByteArray(Charsets.UTF_8)
            val head = buildString {
                append("$method $path HTTP/1.1\r\n")
                append("Host: $host\r\n")
                append("Accept: application/json\r\n")
                append("Accept-Encoding: identity\r\n")
                if (bodyBytes != null) {
                    append("Content-Type: application/json; charset=utf-8\r\n")
                    append("Content-Length: ${bodyBytes.size}\r\n")
                }
                append("Connection: close\r\n\r\n")
            }
            sslSock.outputStream.write(head.toByteArray(Charsets.ISO_8859_1))
            if (bodyBytes != null) sslSock.outputStream.write(bodyBytes)
            sslSock.outputStream.flush()
            val bis = BufferedInputStream(sslSock.inputStream, 16_384)
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8_192)
            while (true) {
                val n = bis.read(buf)
                if (n <= 0) break
                out.write(buf, 0, n)
            }
            val text = String(out.toByteArray(), Charsets.UTF_8)
            val sep = text.indexOf("\r\n\r\n")
            if (sep < 0) return 0 to ""
            val statusLine = text.substring(0, sep).lineSequence().firstOrNull().orEmpty()
            val code = statusLine.split(" ").getOrNull(1)?.toIntOrNull() ?: 0
            return code to text.substring(sep + 4).trim()
        } finally {
            try { sslSock?.close() } catch (_: Throwable) {}
            try { rawSock?.close() } catch (_: Throwable) {}
        }
    }

    suspend fun registerTvWaitingCode(context: Context, code: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().apply {
                put("status", "waiting")
                put("ts", System.currentTimeMillis())
            }
            val (httpCode, _) = executeSmart(context, "PUT", pairUrl(code), body.toString())
            if (httpCode in 200..299) Result.success(Unit)
            else Result.failure(IllegalStateException("HTTP $httpCode"))
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun pollPairedAccount(context: Context, code: String): PairedTvAccountPayload? = withContext(Dispatchers.IO) {
        try {
            val (httpCode, raw) = executeSmart(context, "GET", pairUrl(code))
            if (httpCode !in 200..299 || !raw.startsWith("{")) return@withContext null
            val o = JSONObject(raw)
            if (o.optString("status") != "ready") return@withContext null
            val ckB64 = o.optString("cookie_b64", "").trim()
            if (ckB64.isBlank()) return@withContext null
            val cookie = String(Base64.decode(ckB64, Base64.DEFAULT), Charsets.UTF_8).trim()
            if (cookie.isBlank()) return@withContext null
            val payload = PairedTvAccountPayload(
                cookie = cookie,
                name = o.optString("name", "Аккаунт Google"),
                handle = o.optString("handle", ""),
                avatarUrl = o.optString("avatar", "").takeIf { it.isNotBlank() }
            )
            try { executeSmart(context, "DELETE", pairUrl(code)) } catch (_: Throwable) {}
            payload
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun sendActiveAccountToTv(context: Context, rawCode: String): Result<String> = withContext(Dispatchers.IO) {
        val code = rawCode.filter { it.isDigit() }
        if (code.length != 6) {
            return@withContext Result.failure(IllegalArgumentException("Введи ровно 6 цифр кода с телевизора"))
        }
        val cookie = YouTubeAuthManager.getCookieString()
        if (cookie.isNullOrBlank() || !YouTubeAuthManager.isLoggedIn()) {
            return@withContext Result.failure(IllegalStateException("Сначала войди в аккаунт Google на этом телефоне"))
        }
        try {
            val (checkCode, checkRaw) = executeSmart(context, "GET", pairUrl(code))
            if (checkCode !in 200..299 || checkRaw == "null" || !checkRaw.startsWith("{")) {
                return@withContext Result.failure(IllegalStateException("Код $code не найден — проверь цифры на экране ТВ"))
            }
            val active = YouTubeAuthManager.activeAccount.value
            val payload = JSONObject().apply {
                put("status", "ready")
                put("ts", System.currentTimeMillis())
                put("cookie_b64", Base64.encodeToString(cookie.toByteArray(Charsets.UTF_8), Base64.NO_WRAP))
                put("name", active?.name ?: "Аккаунт Google")
                put("handle", active?.handle ?: "")
                put("avatar", active?.avatarUrl ?: "")
            }
            val (putCode, _) = executeSmart(context, "PUT", pairUrl(code), payload.toString())
            if (putCode in 200..299) {
                Result.success("Аккаунт передан на телевизор! Вход выполнится через пару секунд.")
            } else {
                Result.failure(IllegalStateException("Ошибка передачи (HTTP $putCode)"))
            }
        } catch (t: Throwable) {
            Result.failure(IllegalStateException("Сбой сети: ${t.message ?: t.javaClass.simpleName}"))
        }
    }
}
