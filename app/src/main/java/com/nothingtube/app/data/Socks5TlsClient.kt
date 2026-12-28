package com.nothingtube.app.data

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.Socket
import java.net.URI
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

object Socks5TlsClient {
    private const val DEFAULT_MAX_BYTES = 2 * 1024 * 1024

    fun execute(
        proxyPort: Int,
        method: String,
        url: String,
        jsonBody: String? = null,
        accept: String = "application/json",
        userAgent: String = "NothingTube/2.5",
        connectTimeoutMs: Int = 8_000,
        readTimeoutMs: Int = 12_000,
        maxResponseBytes: Int = DEFAULT_MAX_BYTES
    ): Pair<Int, String> {
        val uri = URI(url)
        if (!uri.scheme.equals("https", ignoreCase = true)) {
            throw IllegalArgumentException("Разрешён только HTTPS")
        }
        val host = uri.host?.takeIf { it.isNotBlank() } ?: throw IllegalArgumentException("Некорректный хост")
        val port = if (uri.port > 0) uri.port else 443
        val path = buildString {
            append(uri.rawPath?.takeIf { it.isNotEmpty() } ?: "/")
            if (!uri.rawQuery.isNullOrBlank()) append("?").append(uri.rawQuery)
        }
        val ipv4 = try {
            InetAddress.getAllByName(host).firstOrNull { it is Inet4Address }
        } catch (_: Throwable) {
            null
        }
        var rawSock: Socket? = null
        var sslSock: SSLSocket? = null
        try {
            rawSock = NativeByeDpiEngine.openSocks5Tunnel(proxyPort, host, port, ipv4, connectTimeoutMs)
            val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
            sslSock = factory.createSocket(rawSock, host, port, true) as SSLSocket
            sslSock.soTimeout = readTimeoutMs
            val params = sslSock.sslParameters
            params.serverNames = listOf(SNIHostName(host))
            params.endpointIdentificationAlgorithm = "HTTPS"
            sslSock.sslParameters = params
            sslSock.startHandshake()

            val bodyBytes = jsonBody?.toByteArray(Charsets.UTF_8)
            val head = buildString {
                append("$method $path HTTP/1.1\r\n")
                append("Host: $host\r\n")
                append("User-Agent: $userAgent\r\n")
                append("Accept: $accept\r\n")
                append("Accept-Encoding: identity\r\n")
                if (bodyBytes != null) {
                    append("Content-Type: application/json; charset=utf-8\r\n")
                    append("Content-Length: ${bodyBytes.size}\r\n")
                }
                append("Connection: close\r\n\r\n")
            }
            val out = sslSock.outputStream
            out.write(head.toByteArray(Charsets.ISO_8859_1))
            if (bodyBytes != null) out.write(bodyBytes)
            out.flush()

            val bis = BufferedInputStream(sslSock.inputStream, 16_384)
            val allOut = ByteArrayOutputStream()
            val buf = ByteArray(8_192)
            var total = 0
            while (true) {
                val n = bis.read(buf)
                if (n <= 0) break
                total += n
                if (total > maxResponseBytes) {
                    throw IOException("Превышен лимит ответа ($maxResponseBytes байт)")
                }
                allOut.write(buf, 0, n)
            }
            val rawBytes = allOut.toByteArray()
            val sepIdx = findHeaderEnd(rawBytes)
            if (sepIdx < 0) throw IOException("Пустой HTTP-ответ от $host")
            val headerStr = String(rawBytes, 0, sepIdx, Charsets.ISO_8859_1)
            val statusLine = headerStr.lineSequence().firstOrNull().orEmpty()
            val code = Regex("^HTTP/\\d\\.\\d\\s+(\\d{3})").find(statusLine)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val isChunked = headerStr.contains("transfer-encoding: chunked", ignoreCase = true)
            val bodySlice = rawBytes.copyOfRange(sepIdx + 4, rawBytes.size)
            val decoded = if (isChunked) dechunkBytes(bodySlice) else bodySlice
            return code to String(decoded, Charsets.UTF_8)
        } finally {
            try { sslSock?.close() } catch (_: Throwable) {}
            try { rawSock?.close() } catch (_: Throwable) {}
        }
    }

    private fun findHeaderEnd(bytes: ByteArray): Int {
        for (i in 0..(bytes.size - 4)) {
            if (bytes[i] == 13.toByte() && bytes[i + 1] == 10.toByte() && bytes[i + 2] == 13.toByte() && bytes[i + 3] == 10.toByte()) {
                return i
            }
        }
        return -1
    }

    private fun dechunkBytes(src: ByteArray): ByteArray {
        return try {
            val out = ByteArrayOutputStream()
            var pos = 0
            while (pos < src.size) {
                var crlf = pos
                while (crlf + 1 < src.size && !(src[crlf] == 13.toByte() && src[crlf + 1] == 10.toByte())) crlf++
                if (crlf + 1 >= src.size) break
                val sizeLine = String(src, pos, crlf - pos, Charsets.ISO_8859_1).substringBefore(';').trim()
                val chunkLen = sizeLine.toIntOrNull(16) ?: break
                pos = crlf + 2
                if (chunkLen <= 0) break
                val avail = minOf(chunkLen, (src.size - pos).coerceAtLeast(0))
                if (avail > 0) out.write(src, pos, avail)
                pos += avail + 2
            }
            val res = out.toByteArray()
            if (res.isNotEmpty()) res else src
        } catch (_: Throwable) {
            src
        }
    }
}
