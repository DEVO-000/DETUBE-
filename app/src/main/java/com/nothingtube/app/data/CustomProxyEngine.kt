package com.nothingtube.app.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.net.URLDecoder
import java.util.Locale
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

enum class CustomProxyType { SOCKS5, HTTP, HTTPS }

data class CustomProxyConfig(
    val type: CustomProxyType,
    val host: String,
    val port: Int,
    val username: String = "",
    val password: String = ""
) {
    fun maskedSummary(): String {
        val proto = when (type) {
            CustomProxyType.SOCKS5 -> "SOCKS5"
            CustomProxyType.HTTP -> "HTTP"
            CustomProxyType.HTTPS -> "HTTPS"
        }
        val maskedHost = maskHostName(host)
        val authMark = if (username.isNotBlank()) " • auth" else ""
        return "$proto • $maskedHost:$port$authMark"
    }
}

fun maskHostName(host: String): String {
    val clean = host.trim()
    if (clean == "127.0.0.1" || clean == "localhost") return clean
    val parts = clean.split('.')
    return if (parts.size >= 2) {
        val tld = parts.last()
        val first = parts.first().take(2)
        "$first•••.$tld"
    } else {
        clean.take(2) + "•••"
    }
}

object CustomProxyEngine {
    private const val PREFS_SECRETS = "nothingtube_proxy_secrets_v1"
    private const val KEY_BYPASS_MODE = "bypass_mode_v2"
    private const val KEY_PROXY_URI_ENC = "custom_proxy_uri_enc"
    private const val KEY_PROXY_TYPE_DEF = "custom_proxy_type_def"
    private const val KEY_VPN_KEY_ENC = "custom_vpn_key_enc"
    private const val KEY_ROUTE_ALL = "custom_route_all_traffic"
    private const val KEY_OVER_SYS_VPN = "custom_over_system_vpn"
    private const val KEY_ALLOW_INSECURE = "custom_allow_insecure_tls"

    @Volatile private var prefs: SharedPreferences? = null
    @Volatile private var activeProxyConfig: CustomProxyConfig? = null
    @Volatile private var activeVpnKeyRaw: String = ""

    private val _bypassMode = MutableStateFlow("auto_free")
    val bypassMode: StateFlow<String> = _bypassMode.asStateFlow()

    private val _proxySummary = MutableStateFlow<String?>(null)
    val proxySummary: StateFlow<String?> = _proxySummary.asStateFlow()

    private val _vpnSummary = MutableStateFlow<String?>(null)
    val vpnSummary: StateFlow<String?> = _vpnSummary.asStateFlow()

    private val _routeAllTraffic = MutableStateFlow(false)
    val routeAllTraffic: StateFlow<Boolean> = _routeAllTraffic.asStateFlow()

    private val _useOverSystemVpn = MutableStateFlow(false)
    val useOverSystemVpn: StateFlow<Boolean> = _useOverSystemVpn.asStateFlow()

    private val _allowInsecureTls = MutableStateFlow(false)
    val allowInsecureTls: StateFlow<Boolean> = _allowInsecureTls.asStateFlow()

    fun init(context: Context) {
        if (prefs != null) return
        synchronized(this) {
            if (prefs != null) return
            val sp = context.applicationContext.getSharedPreferences(PREFS_SECRETS, Context.MODE_PRIVATE)
            prefs = sp
            val legacyMode = AppSettings.dpiBypassMode.value
            val savedMode = sp.getString(KEY_BYPASS_MODE, null)
            val normalizedMode = when (savedMode) {
                "off", "auto_free", "custom_proxy", "custom_vpn" -> savedMode
                "native_byedpi" -> "auto_free"
                else -> if (legacyMode == "off") "off" else "auto_free"
            }
            _bypassMode.value = normalizedMode
            _routeAllTraffic.value = sp.getBoolean(KEY_ROUTE_ALL, false)
            _useOverSystemVpn.value = sp.getBoolean(KEY_OVER_SYS_VPN, false)
            _allowInsecureTls.value = sp.getBoolean(KEY_ALLOW_INSECURE, false)

            val encProxy = sp.getString(KEY_PROXY_URI_ENC, null)
            if (!encProxy.isNullOrBlank()) {
                val dec = SecureStorage.decrypt(encProxy).trim()
                val defType = parseTypeOrDefault(sp.getString(KEY_PROXY_TYPE_DEF, null))
                val parsed = parseProxyInput(dec, defType).getOrNull()
                activeProxyConfig = parsed
                _proxySummary.value = parsed?.maskedSummary()
            }

            val encVpn = sp.getString(KEY_VPN_KEY_ENC, null)
            if (!encVpn.isNullOrBlank()) {
                val dec = SecureStorage.decrypt(encVpn).trim()
                val parsed = VpnKeyParser.parse(dec, _allowInsecureTls.value).getOrNull()
                if (parsed != null) {
                    activeVpnKeyRaw = dec
                    _vpnSummary.value = parsed.maskedSummary()
                }
            }
        }
    }

    private fun parseTypeOrDefault(raw: String?): CustomProxyType = when (raw?.uppercase(Locale.US)) {
        "HTTP" -> CustomProxyType.HTTP
        "HTTPS" -> CustomProxyType.HTTPS
        else -> CustomProxyType.SOCKS5
    }

    fun getSavedBypassMode(): String = _bypassMode.value

    fun persistBypassMode(mode: String) {
        val norm = when (mode) {
            "off" -> "off"
            "custom_proxy" -> "custom_proxy"
            "custom_vpn" -> "custom_vpn"
            else -> "auto_free"
        }
        _bypassMode.value = norm
        prefs?.edit()?.putString(KEY_BYPASS_MODE, norm)?.apply()
    }

    fun setRouteAllTraffic(enabled: Boolean) {
        _routeAllTraffic.value = enabled
        prefs?.edit()?.putBoolean(KEY_ROUTE_ALL, enabled)?.apply()
    }

    fun setUseOverSystemVpn(enabled: Boolean) {
        _useOverSystemVpn.value = enabled
        prefs?.edit()?.putBoolean(KEY_OVER_SYS_VPN, enabled)?.apply()
    }

    fun setAllowInsecureTls(enabled: Boolean) {
        _allowInsecureTls.value = enabled
        prefs?.edit()?.putBoolean(KEY_ALLOW_INSECURE, enabled)?.apply()
    }

    fun getSavedProxyConfig(): CustomProxyConfig? = activeProxyConfig

    fun getSavedVpnKeyRaw(): String = activeVpnKeyRaw

    fun saveProxy(context: Context, rawInput: String, defaultType: CustomProxyType = CustomProxyType.SOCKS5): Result<CustomProxyConfig> {
        init(context)
        val parsed = parseProxyInput(rawInput, defaultType).getOrElse { return Result.failure(it) }
        val canonical = buildCanonicalUri(parsed)
        val enc = SecureStorage.encryptStrict(canonical).getOrElse { return Result.failure(it) }
        prefs?.edit()
            ?.putString(KEY_PROXY_URI_ENC, enc)
            ?.putString(KEY_PROXY_TYPE_DEF, parsed.type.name)
            ?.apply()
        activeProxyConfig = parsed
        _proxySummary.value = parsed.maskedSummary()
        return Result.success(parsed)
    }

    fun clearProxy(context: Context) {
        init(context)
        activeProxyConfig = null
        _proxySummary.value = null
        prefs?.edit()?.remove(KEY_PROXY_URI_ENC)?.remove(KEY_PROXY_TYPE_DEF)?.apply()
    }

    fun saveVpnKey(context: Context, rawKey: String): Result<ParsedVpnProfile> {
        init(context)
        val clean = rawKey.trim()
        val parsed = VpnKeyParser.parse(clean, _allowInsecureTls.value).getOrElse { return Result.failure(it) }
        val enc = SecureStorage.encryptStrict(clean).getOrElse { return Result.failure(it) }
        prefs?.edit()?.putString(KEY_VPN_KEY_ENC, enc)?.apply()
        activeVpnKeyRaw = clean
        _vpnSummary.value = parsed.maskedSummary()
        return Result.success(parsed)
    }

    fun clearVpnKey(context: Context) {
        init(context)
        activeVpnKeyRaw = ""
        _vpnSummary.value = null
        prefs?.edit()?.remove(KEY_VPN_KEY_ENC)?.apply()
    }

    private fun buildCanonicalUri(cfg: CustomProxyConfig): String {
        val scheme = cfg.type.name.lowercase(Locale.US)
        val creds = if (cfg.username.isNotBlank()) "${cfg.username}:${cfg.password}@" else ""
        return "$scheme://$creds${cfg.host}:${cfg.port}"
    }

    fun parseProxyInput(raw: String, defaultType: CustomProxyType = CustomProxyType.SOCKS5): Result<CustomProxyConfig> {
        val clean = raw.trim()
        if (clean.isEmpty()) return Result.failure(IllegalArgumentException("Введи адрес прокси"))
        if (clean.length > 512) return Result.failure(IllegalArgumentException("Слишком длинная строка прокси"))
        if (clean.any { it == '\r' || it == '\n' || it.isWhitespace() }) {
            return Result.failure(IllegalArgumentException("Убери пробелы и переносы строк"))
        }
        return try {
            if (clean.contains("://")) {
                val uri = URI(clean)
                val type = when (uri.scheme?.lowercase(Locale.US)) {
                    "socks5", "socks5h", "socks" -> CustomProxyType.SOCKS5
                    "http" -> CustomProxyType.HTTP
                    "https" -> CustomProxyType.HTTPS
                    else -> return Result.failure(IllegalArgumentException("Поддерживаются только socks5://, http://, https://"))
                }
                val host = uri.host?.trim()?.trim('[', ']').orEmpty()
                val port = uri.port
                if (host.isBlank() || port !in 1..65535) {
                    return Result.failure(IllegalArgumentException("Укажи корректные host и port (1–65535)"))
                }
                val userInfo = uri.rawUserInfo.orEmpty()
                val (user, pass) = if (userInfo.isNotEmpty()) {
                    val idx = userInfo.indexOf(':')
                    if (idx >= 0) {
                        decodeUrlPart(userInfo.substring(0, idx)) to decodeUrlPart(userInfo.substring(idx + 1))
                    } else {
                        decodeUrlPart(userInfo) to ""
                    }
                } else "" to ""
                Result.success(CustomProxyConfig(type, host, port, user, pass))
            } else {
                val parts = clean.split(":")
                when (parts.size) {
                    2 -> {
                        val host = parts[0].trim()
                        val port = parts[1].trim().toIntOrNull() ?: -1
                        if (host.isBlank() || port !in 1..65535) {
                            return Result.failure(IllegalArgumentException("Формат: host:port"))
                        }
                        Result.success(CustomProxyConfig(defaultType, host, port))
                    }
                    4 -> {
                        val host = parts[0].trim()
                        val port = parts[1].trim().toIntOrNull() ?: -1
                        if (host.isBlank() || port !in 1..65535) {
                            return Result.failure(IllegalArgumentException("Формат: host:port:user:pass"))
                        }
                        Result.success(CustomProxyConfig(defaultType, host, port, parts[2], parts[3]))
                    }
                    else -> Result.failure(IllegalArgumentException("Укажи socks5://host:port, host:port или host:port:user:pass"))
                }
            }
        } catch (_: Throwable) {
            Result.failure(IllegalArgumentException("Некорректный формат прокси"))
        }
    }

    private fun decodeUrlPart(raw: String): String = try {
        URLDecoder.decode(raw, "UTF-8")
    } catch (_: Throwable) {
        raw
    }

    fun openSavedProxyTunnel(targetHost: String, targetPort: Int, timeoutMs: Int = 8_000): Socket? {
        val cfg = activeProxyConfig ?: return null
        return try {
            openProxyTunnel(cfg, targetHost, targetPort, timeoutMs)
        } catch (_: Throwable) {
            null
        }
    }

    fun openProxyTunnel(cfg: CustomProxyConfig, targetHost: String, targetPort: Int, timeoutMs: Int = 8_000): Socket {
        return when (cfg.type) {
            CustomProxyType.SOCKS5 -> openSocks5Tunnel(cfg.host, cfg.port, cfg.username, cfg.password, targetHost, targetPort, timeoutMs)
            CustomProxyType.HTTP -> openHttpConnectTunnel(cfg, targetHost, targetPort, useTlsToProxy = false, timeoutMs = timeoutMs)
            CustomProxyType.HTTPS -> openHttpConnectTunnel(cfg, targetHost, targetPort, useTlsToProxy = true, timeoutMs = timeoutMs)
        }
    }

    fun openSocks5Tunnel(
        proxyHost: String,
        proxyPort: Int,
        username: String,
        password: String,
        targetHost: String,
        targetPort: Int,
        timeoutMs: Int = 8_000
    ): Socket {
        val sock = Socket()
        try {
            sock.tcpNoDelay = true
            sock.keepAlive = true
            sock.connect(InetSocketAddress(proxyHost, proxyPort), minOf(timeoutMs, 5_000))
            sock.soTimeout = timeoutMs
            val ins = sock.getInputStream()
            val outs = sock.getOutputStream()

            val hasAuth = username.isNotEmpty() || password.isNotEmpty()
            val methods = if (hasAuth) byteArrayOf(0x05, 0x02, 0x00, 0x02) else byteArrayOf(0x05, 0x01, 0x00)
            outs.write(methods)
            outs.flush()

            val greet = readExact(ins, 2)
            if (greet[0].toInt() != 0x05) throw IOException("Некорректный ответ SOCKS5")
            when (greet[1].toInt() and 0xFF) {
                0x00 -> {}
                0x02 -> {
                    if (!hasAuth) throw IOException("Прокси требует логин и пароль")
                    val uBytes = username.toByteArray(Charsets.UTF_8)
                    val pBytes = password.toByteArray(Charsets.UTF_8)
                    if (uBytes.size > 255 || pBytes.size > 255) throw IOException("Слишком длинный логин/пароль")
                    val authReq = ByteArray(3 + uBytes.size + pBytes.size)
                    authReq[0] = 0x01
                    authReq[1] = uBytes.size.toByte()
                    System.arraycopy(uBytes, 0, authReq, 2, uBytes.size)
                    authReq[2 + uBytes.size] = pBytes.size.toByte()
                    System.arraycopy(pBytes, 0, authReq, 3 + uBytes.size, pBytes.size)
                    outs.write(authReq)
                    outs.flush()
                    val authResp = readExact(ins, 2)
                    if (authResp[1].toInt() != 0x00) throw IOException("Неверный логин или пароль прокси")
                }
                0xFF -> throw IOException("Прокси отклонил метод авторизации")
                else -> throw IOException("Неподдерживаемый метод SOCKS5 (${greet[1].toInt() and 0xFF})")
            }

            val hostBytes = targetHost.toByteArray(Charsets.UTF_8)
            if (hostBytes.isEmpty() || hostBytes.size > 255) throw IOException("Некорректный целевой хост")
            val req = ByteArray(7 + hostBytes.size).apply {
                this[0] = 0x05
                this[1] = 0x01
                this[2] = 0x00
                this[3] = 0x03
                this[4] = hostBytes.size.toByte()
                System.arraycopy(hostBytes, 0, this, 5, hostBytes.size)
                this[5 + hostBytes.size] = ((targetPort ushr 8) and 0xFF).toByte()
                this[6 + hostBytes.size] = (targetPort and 0xFF).toByte()
            }
            outs.write(req)
            outs.flush()

            val hdr = readExact(ins, 4)
            if (hdr[0].toInt() != 0x05) throw IOException("SOCKS5 bad version")
            val rep = hdr[1].toInt() and 0xFF
            if (rep != 0) throw IOException("SOCKS5 отказ соединения (REP=$rep)")
            when (hdr[3].toInt() and 0xFF) {
                0x01 -> readExact(ins, 6)
                0x03 -> {
                    val len = readExact(ins, 1)[0].toInt() and 0xFF
                    readExact(ins, len + 2)
                }
                0x04 -> readExact(ins, 18)
            }
            return sock
        } catch (t: Throwable) {
            try { sock.close() } catch (_: Throwable) {}
            throw t
        }
    }

    private fun openHttpConnectTunnel(
        cfg: CustomProxyConfig,
        targetHost: String,
        targetPort: Int,
        useTlsToProxy: Boolean,
        timeoutMs: Int
    ): Socket {
        var rawSock: Socket? = null
        var activeSock: Socket? = null
        try {
            rawSock = Socket().apply {
                tcpNoDelay = true
                keepAlive = true
                connect(InetSocketAddress(cfg.host, cfg.port), minOf(timeoutMs, 5_000))
                soTimeout = timeoutMs
            }
            activeSock = if (useTlsToProxy) {
                val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
                (factory.createSocket(rawSock, cfg.host, cfg.port, true) as SSLSocket).apply {
                    soTimeout = timeoutMs
                    val params = sslParameters
                    params.serverNames = listOf(SNIHostName(cfg.host))
                    params.endpointIdentificationAlgorithm = "HTTPS"
                    sslParameters = params
                    startHandshake()
                }
            } else {
                rawSock
            }
            val outs = activeSock.getOutputStream()
            val req = buildString {
                append("CONNECT $targetHost:$targetPort HTTP/1.1\r\n")
                append("Host: $targetHost:$targetPort\r\n")
                if (cfg.username.isNotEmpty() || cfg.password.isNotEmpty()) {
                    val token = Base64.encodeToString("${cfg.username}:${cfg.password}".toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
                    append("Proxy-Authorization: Basic $token\r\n")
                }
                append("Proxy-Connection: Keep-Alive\r\n\r\n")
            }
            outs.write(req.toByteArray(Charsets.ISO_8859_1))
            outs.flush()

            val ins = activeSock.getInputStream()
            val statusLine = readHeaderBlock(ins).lineSequence().firstOrNull().orEmpty().trim()
            val code = Regex("^HTTP/\\d\\.\\d\\s+(\\d{3})").find(statusLine)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            if (code == 407) throw IOException("Неверный логин или пароль HTTP-прокси (407)")
            if (code !in 200..299) throw IOException("Прокси отклонил CONNECT (HTTP $code)")
            return activeSock
        } catch (t: Throwable) {
            try { activeSock?.close() } catch (_: Throwable) {}
            try { rawSock?.close() } catch (_: Throwable) {}
            throw t
        }
    }

    private fun readHeaderBlock(ins: InputStream): String {
        val sb = StringBuilder(256)
        var state = 0
        while (sb.length < 8_192) {
            val b = ins.read()
            if (b < 0) throw EOFException("Прокси закрыл соединение")
            sb.append(b.toChar())
            state = when {
                state == 0 && b == '\r'.code -> 1
                state == 1 && b == '\n'.code -> 2
                state == 2 && b == '\r'.code -> 3
                state == 3 && b == '\n'.code -> return sb.toString()
                b == '\r'.code -> 1
                else -> 0
            }
        }
        throw IOException("Слишком длинный ответ прокси")
    }

    private fun readExact(ins: InputStream, count: Int): ByteArray {
        val buf = ByteArray(count)
        var read = 0
        while (read < count) {
            val n = ins.read(buf, read, count - read)
            if (n < 0) throw EOFException("SOCKS5 EOF")
            read += n
        }
        return buf
    }

    internal fun probeHttpsOverTunnel(openTunnel: (String, Int) -> Socket, host: String, path: String = "/generate_204", timeoutMs: Int = 6_000): Pair<Boolean, Long> {
        val started = System.currentTimeMillis()
        var raw: Socket? = null
        var ssl: SSLSocket? = null
        return try {
            raw = openTunnel(host, 443)
            val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
            ssl = (factory.createSocket(raw, host, 443, true) as SSLSocket).apply {
                soTimeout = timeoutMs
                val params = sslParameters
                params.serverNames = listOf(SNIHostName(host))
                params.endpointIdentificationAlgorithm = "HTTPS"
                sslParameters = params
                startHandshake()
            }
            val req = "GET $path HTTP/1.1\r\nHost: $host\r\nUser-Agent: ${NetworkClient.USER_AGENT}\r\nConnection: close\r\n\r\n"
            ssl.outputStream.write(req.toByteArray(Charsets.ISO_8859_1))
            ssl.outputStream.flush()
            val bis = BufferedInputStream(ssl.inputStream, 4_096)
            val lineBuf = StringBuilder(64)
            while (lineBuf.length < 256) {
                val b = bis.read()
                if (b == -1 || b == '\n'.code) break
                if (b != '\r'.code) lineBuf.append(b.toChar())
            }
            val code = Regex("^HTTP/\\d\\.\\d\\s+(\\d{3})").find(lineBuf.toString().trim())?.groupValues?.get(1)?.toIntOrNull() ?: 0
            (code in 200..499) to (System.currentTimeMillis() - started)
        } finally {
            try { ssl?.close() } catch (_: Throwable) {}
            try { raw?.close() } catch (_: Throwable) {}
        }
    }

    suspend fun testConnection(cfg: CustomProxyConfig? = activeProxyConfig): String = withContext(Dispatchers.IO) {
        val target = cfg ?: return@withContext "Сначала сохрани адрес прокси"
        try {
            val (ytOk, ytMs) = probeHttpsOverTunnel({ h, p -> openProxyTunnel(target, h, p, 7_000) }, "www.youtube.com")
            if (!ytOk) return@withContext "Прокси отвечает, но YouTube недоступен"
            val (gvOk, gvMs) = try {
                probeHttpsOverTunnel({ h, p -> openProxyTunnel(target, h, p, 7_000) }, "manifest.googlevideo.com")
            } catch (_: Throwable) {
                false to 0L
            }
            if (gvOk) "YouTube ${ytMs} мс • Видео OK (${gvMs} мс)" else "YouTube ${ytMs} мс • Видео ограничено"
        } catch (t: Throwable) {
            "Ошибка прокси: ${SecureStorage.redactSensitive(t.message ?: t.javaClass.simpleName).take(80)}"
        }
    }
}
