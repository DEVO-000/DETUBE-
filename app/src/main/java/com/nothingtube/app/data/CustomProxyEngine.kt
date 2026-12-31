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
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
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
    val clean = host.trim().trim('[', ']')
    if (clean == "127.0.0.1" || clean == "localhost" || clean == "::1") return clean
    val parts = clean.split('.')
    return if (parts.size >= 2) {
        val tld = parts.last()
        val first = parts.first().take(2)
        "$first•••.$tld"
    } else {
        clean.take(4) + "•••"
    }
}

object CustomProxyEngine {
    private const val PREFS_SECRETS = "nothingtube_proxy_secrets_v1"
    private const val KEY_BYPASS_MODE = "bypass_mode_v2"
    private const val KEY_PROXY_URI_ENC = "custom_proxy_uri_enc"
    private const val KEY_PROXY_TYPE_DEF = "custom_proxy_type_def"
    private const val KEY_VPN_KEY_ENC = "custom_vpn_key_enc"
    private const val KEY_VPN_SUB_URL_ENC = "custom_vpn_sub_url_enc"
    private const val KEY_VPN_NODE_INDEX = "custom_vpn_node_index"
    private const val KEY_ROUTE_ALL = "custom_route_all_traffic"
    private const val KEY_OVER_SYS_VPN = "custom_over_system_vpn"
    private const val KEY_ALLOW_INSECURE = "custom_allow_insecure_tls"
    private const val KEY_HYBRID_MODE = "custom_hybrid_mode_v1"
    private const val KEY_IP_STRATEGY = "dpi_ip_strategy_v1"
    private const val KEY_CUSTOM_HWID = "vpn_custom_hwid_v1"
    private const val KEY_GEN_HWID = "vpn_generated_hwid_v1"
    private const val KEY_SEND_HWID = "vpn_send_hwid_v1"

    private val ipv4LiteralRegex = Regex("^\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}$")

    @Volatile private var prefs: SharedPreferences? = null
    @Volatile private var activeProxyConfig: CustomProxyConfig? = null
    @Volatile private var activeVpnPayloadRaw: String = ""
    @Volatile private var activeVpnSubUrl: String = ""
    @Volatile private var parsedVpnNodes: List<ParsedVpnProfile> = emptyList()

    private val _bypassMode = MutableStateFlow("auto_free")
    val bypassMode: StateFlow<String> = _bypassMode.asStateFlow()

    private val _proxySummary = MutableStateFlow<String?>(null)
    val proxySummary: StateFlow<String?> = _proxySummary.asStateFlow()

    private val _vpnSummary = MutableStateFlow<String?>(null)
    val vpnSummary: StateFlow<String?> = _vpnSummary.asStateFlow()

    private val _vpnNodeLabels = MutableStateFlow<List<String>>(emptyList())
    val vpnNodeLabels: StateFlow<List<String>> = _vpnNodeLabels.asStateFlow()

    private val _selectedVpnNodeIndex = MutableStateFlow(-1)
    val selectedVpnNodeIndex: StateFlow<Int> = _selectedVpnNodeIndex.asStateFlow()

    private val _hasSubscriptionUrl = MutableStateFlow(false)
    val hasSubscriptionUrl: StateFlow<Boolean> = _hasSubscriptionUrl.asStateFlow()

    private val _routeAllTraffic = MutableStateFlow(false)
    val routeAllTraffic: StateFlow<Boolean> = _routeAllTraffic.asStateFlow()

    private val _useOverSystemVpn = MutableStateFlow(false)
    val useOverSystemVpn: StateFlow<Boolean> = _useOverSystemVpn.asStateFlow()

    private val _allowInsecureTls = MutableStateFlow(false)
    val allowInsecureTls: StateFlow<Boolean> = _allowInsecureTls.asStateFlow()

    private val _hybridModeEnabled = MutableStateFlow(false)
    val hybridModeEnabled: StateFlow<Boolean> = _hybridModeEnabled.asStateFlow()

    private val _ipStrategy = MutableStateFlow("auto")
    val ipStrategy: StateFlow<String> = _ipStrategy.asStateFlow()

    private val _deviceHwid = MutableStateFlow("")
    val deviceHwid: StateFlow<String> = _deviceHwid.asStateFlow()

    private val _sendHwidEnabled = MutableStateFlow(true)
    val sendHwidEnabled: StateFlow<Boolean> = _sendHwidEnabled.asStateFlow()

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
            _hybridModeEnabled.value = sp.getBoolean(KEY_HYBRID_MODE, false)
            val savedIp = sp.getString(KEY_IP_STRATEGY, "auto") ?: "auto"
            _ipStrategy.value = if (savedIp in listOf("auto", "ipv4", "ipv6")) savedIp else "auto"
            _selectedVpnNodeIndex.value = sp.getInt(KEY_VPN_NODE_INDEX, -1)
            _sendHwidEnabled.value = sp.getBoolean(KEY_SEND_HWID, true)
            val customHwid = sp.getString(KEY_CUSTOM_HWID, "").orEmpty().trim()
            _deviceHwid.value = customHwid.ifBlank { computeOrLoadDefaultHwid(context.applicationContext, sp) }

            val encProxy = sp.getString(KEY_PROXY_URI_ENC, null)
            if (!encProxy.isNullOrBlank()) {
                val dec = SecureStorage.decrypt(encProxy).trim()
                val defType = parseTypeOrDefault(sp.getString(KEY_PROXY_TYPE_DEF, null))
                val parsed = parseProxyInput(dec, defType).getOrNull()
                activeProxyConfig = parsed
                _proxySummary.value = parsed?.maskedSummary()
            }

            val encSub = sp.getString(KEY_VPN_SUB_URL_ENC, null)
            if (!encSub.isNullOrBlank()) {
                activeVpnSubUrl = SecureStorage.decrypt(encSub).trim()
                _hasSubscriptionUrl.value = activeVpnSubUrl.startsWith("https://", true)
            }

            val encVpn = sp.getString(KEY_VPN_KEY_ENC, null)
            if (!encVpn.isNullOrBlank()) {
                val dec = SecureStorage.decrypt(encVpn).trim()
                reloadParsedVpnNodes(dec)
            }
        }
    }

    private fun reloadParsedVpnNodes(rawPayload: String) {
        val bundle = VpnKeyParser.parseBundle(rawPayload, _allowInsecureTls.value)
        if (bundle.profiles.isNotEmpty()) {
            activeVpnPayloadRaw = rawPayload
            parsedVpnNodes = bundle.profiles
            _vpnNodeLabels.value = bundle.profiles.mapIndexed { i, p -> p.shortNodeLabel(i) }
            if (_selectedVpnNodeIndex.value !in bundle.profiles.indices) {
                _selectedVpnNodeIndex.value = -1
            }
            updateVpnSummary()
        }
    }

    private fun updateVpnSummary() {
        val nodes = parsedVpnNodes
        val idx = _selectedVpnNodeIndex.value
        _vpnSummary.value = when {
            nodes.isEmpty() -> null
            nodes.size == 1 -> nodes.first().maskedSummary()
            idx in nodes.indices -> "${nodes[idx].maskedSummary()} (${idx + 1}/${nodes.size})"
            else -> "Авто (urltest) • ${nodes.size} узлов"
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
        if (activeVpnPayloadRaw.isNotBlank()) reloadParsedVpnNodes(activeVpnPayloadRaw)
    }

    fun setHybridModeEnabled(enabled: Boolean) {
        _hybridModeEnabled.value = enabled
        prefs?.edit()?.putBoolean(KEY_HYBRID_MODE, enabled)?.apply()
    }

    fun setIpStrategy(strategy: String) {
        val safe = if (strategy in listOf("auto", "ipv4", "ipv6")) strategy else "auto"
        _ipStrategy.value = safe
        prefs?.edit()?.putString(KEY_IP_STRATEGY, safe)?.apply()
    }

    private fun computeOrLoadDefaultHwid(appCtx: Context, sp: SharedPreferences): String {
        val stored = sp.getString(KEY_GEN_HWID, "").orEmpty().trim()
        if (stored.length >= 12) return stored
        val aid = try {
            android.provider.Settings.Secure.getString(appCtx.contentResolver, android.provider.Settings.Secure.ANDROID_ID).orEmpty().trim()
        } catch (_: Throwable) {
            ""
        }
        val generated = if (aid.length >= 8 && !aid.equals("9774d56d682e549c", ignoreCase = true)) {
            val digest = java.security.MessageDigest.getInstance("SHA-256")
                .digest("nt_hwid_v1:$aid".toByteArray(Charsets.UTF_8))
            digest.take(8).joinToString("") { "%02x".format(it) }
        } else {
            val bytes = ByteArray(8)
            java.security.SecureRandom().nextBytes(bytes)
            bytes.joinToString("") { "%02x".format(it) }
        }
        sp.edit().putString(KEY_GEN_HWID, generated).apply()
        return generated
    }

    fun getEffectiveHwid(context: Context): String {
        init(context)
        val cur = _deviceHwid.value.trim()
        if (cur.isNotBlank()) return cur
        val sp = prefs ?: context.applicationContext.getSharedPreferences(PREFS_SECRETS, Context.MODE_PRIVATE)
        val fallback = computeOrLoadDefaultHwid(context.applicationContext, sp)
        _deviceHwid.value = fallback
        return fallback
    }

    fun setCustomHwid(context: Context, raw: String) {
        init(context)
        val clean = raw.trim().replace(Regex("[^a-zA-Z0-9_-]"), "").take(64)
        val sp = prefs ?: return
        if (clean.isBlank()) {
            sp.edit().remove(KEY_CUSTOM_HWID).apply()
            _deviceHwid.value = computeOrLoadDefaultHwid(context.applicationContext, sp)
        } else {
            sp.edit().putString(KEY_CUSTOM_HWID, clean).apply()
            _deviceHwid.value = clean
        }
    }

    fun setSendHwidEnabled(enabled: Boolean) {
        _sendHwidEnabled.value = enabled
        prefs?.edit()?.putBoolean(KEY_SEND_HWID, enabled)?.apply()
    }

    fun unwrapSubscriptionInput(raw: String): String {
        val clean = raw.trimStart { it == '\uFEFF' || it.isWhitespace() }.trim()
        if (clean.isEmpty()) return ""
        val low = clean.lowercase(Locale.US)
        if (low.startsWith("sub://")) {
            val b64 = clean.substring(6).trim().substringBefore('#')
            val decoded = try {
                val normalized = b64.replace('-', '+').replace('_', '/').let {
                    val rem = it.length % 4
                    if (rem == 0) it else it + "=".repeat(4 - rem)
                }
                String(Base64.decode(normalized, Base64.DEFAULT), Charsets.UTF_8).trim()
            } catch (_: Throwable) {
                ""
            }
            if (decoded.startsWith("https://", true)) return decoded
        }
        val deepPrefixes = listOf("v2raytun://", "happ://", "hiddify://", "streisand://", "foxray://", "shadowrocket://", "clash://", "sing-box://", "v2box://")
        if (deepPrefixes.any { low.startsWith(it) }) {
            val urlParamIdx = low.indexOf("url=")
            if (urlParamIdx > 0) {
                val enc = clean.substring(urlParamIdx + 4).substringBefore('&').substringBefore('#')
                val dec = decodeUrlPart(enc).trim()
                if (dec.startsWith("https://", true)) return dec
            }
            val directHttps = low.indexOf("https://")
            if (directHttps > 0) {
                return clean.substring(directHttps).trim()
            }
            val encHttps = low.indexOf("https%3a%2f%2f")
            if (encHttps > 0) {
                val dec = decodeUrlPart(clean.substring(encHttps).substringBefore('&')).trim()
                if (dec.startsWith("https://", true)) return dec
            }
        }
        return clean
    }

    fun setSelectedVpnNodeIndex(index: Int) {
        val safe = if (index in parsedVpnNodes.indices) index else -1
        _selectedVpnNodeIndex.value = safe
        prefs?.edit()?.putInt(KEY_VPN_NODE_INDEX, safe)?.apply()
        updateVpnSummary()
    }

    fun getSavedProxyConfig(): CustomProxyConfig? = activeProxyConfig

    fun getSavedVpnKeyRaw(): String = activeVpnPayloadRaw

    fun getSavedSubscriptionUrl(): String = activeVpnSubUrl

    fun getSavedVpnProfiles(): List<ParsedVpnProfile> = parsedVpnNodes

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

    fun saveVpnKey(context: Context, rawKey: String, sourceSubUrl: String? = null): Result<ParsedVpnBundle> {
        init(context)
        val clean = rawKey.trim()
        val bundle = VpnKeyParser.parseBundle(clean, _allowInsecureTls.value)
        if (bundle.profiles.isEmpty()) {
            return Result.failure(IllegalArgumentException(bundle.firstError ?: "Не найдено ни одного рабочего VPN-ключа"))
        }
        val prevSelected = parsedVpnNodes.getOrNull(_selectedVpnNodeIndex.value)
        val preservedIdx = if (prevSelected != null) {
            bundle.profiles.indexOfFirst {
                it.server == prevSelected.server && it.port == prevSelected.port && it.remark == prevSelected.remark
            }.takeIf { it >= 0 }
                ?: bundle.profiles.indexOfFirst { it.server == prevSelected.server && it.port == prevSelected.port }.takeIf { it >= 0 }
                ?: -1
        } else {
            -1
        }
        val encPayload = SecureStorage.encryptStrict(clean).getOrElse { return Result.failure(it) }
        val ed = prefs?.edit()?.putString(KEY_VPN_KEY_ENC, encPayload)?.putInt(KEY_VPN_NODE_INDEX, preservedIdx)
        if (!sourceSubUrl.isNullOrBlank() && sourceSubUrl.startsWith("https://", true)) {
            val encSub = SecureStorage.encryptStrict(sourceSubUrl.trim()).getOrElse { return Result.failure(it) }
            ed?.putString(KEY_VPN_SUB_URL_ENC, encSub)
            activeVpnSubUrl = sourceSubUrl.trim()
            _hasSubscriptionUrl.value = true
        } else if (sourceSubUrl == null) {
            ed?.remove(KEY_VPN_SUB_URL_ENC)
            activeVpnSubUrl = ""
            _hasSubscriptionUrl.value = false
        }
        ed?.apply()
        _selectedVpnNodeIndex.value = preservedIdx
        reloadParsedVpnNodes(clean)
        return Result.success(bundle)
    }

    fun clearVpnKey(context: Context) {
        init(context)
        activeVpnPayloadRaw = ""
        activeVpnSubUrl = ""
        parsedVpnNodes = emptyList()
        _vpnSummary.value = null
        _vpnNodeLabels.value = emptyList()
        _selectedVpnNodeIndex.value = -1
        _hasSubscriptionUrl.value = false
        prefs?.edit()
            ?.remove(KEY_VPN_KEY_ENC)
            ?.remove(KEY_VPN_SUB_URL_ENC)
            ?.remove(KEY_VPN_NODE_INDEX)
            ?.apply()
    }

    private fun buildCanonicalUri(cfg: CustomProxyConfig): String {
        val scheme = cfg.type.name.lowercase(Locale.US)
        val hostPart = if (cfg.host.contains(':')) "[${cfg.host}]" else cfg.host
        val creds = if (cfg.username.isNotBlank() || cfg.password.isNotBlank()) {
            val u = java.net.URLEncoder.encode(cfg.username, "UTF-8").replace("+", "%20")
            val p = java.net.URLEncoder.encode(cfg.password, "UTF-8").replace("+", "%20")
            "$u:$p@"
        } else ""
        return "$scheme://$creds$hostPart:${cfg.port}"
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
            } else if (clean.startsWith("[")) {
                val closeIdx = clean.indexOf(']')
                if (closeIdx <= 1 || closeIdx + 2 > clean.length || clean[closeIdx + 1] != ':') {
                    return Result.failure(IllegalArgumentException("Формат IPv6: [host]:port или [host]:port:user:pass"))
                }
                val host = clean.substring(1, closeIdx).trim()
                val restParts = clean.substring(closeIdx + 2).split(":")
                val port = restParts.getOrNull(0)?.trim()?.toIntOrNull() ?: -1
                if (host.isBlank() || port !in 1..65535) {
                    return Result.failure(IllegalArgumentException("Некорректный IPv6 или порт"))
                }
                when (restParts.size) {
                    1 -> Result.success(CustomProxyConfig(defaultType, host, port))
                    3 -> Result.success(CustomProxyConfig(defaultType, host, port, restParts[1], restParts[2]))
                    else -> Result.failure(IllegalArgumentException("Формат IPv6: [host]:port или [host]:port:user:pass"))
                }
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
            sock.connect(InetSocketAddress(proxyHost, proxyPort), minOf(timeoutMs, 5_500))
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

            val cleanTarget = targetHost.trim().trim('[', ']')
            val req = buildSocks5ConnectPacket(cleanTarget, targetPort)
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

    private fun buildSocks5ConnectPacket(targetHost: String, targetPort: Int): ByteArray {
        val portHi = ((targetPort ushr 8) and 0xFF).toByte()
        val portLo = (targetPort and 0xFF).toByte()
        if (ipv4LiteralRegex.matches(targetHost)) {
            val parsed = try { InetAddress.getByName(targetHost) as? Inet4Address } catch (_: Throwable) { null }
            if (parsed != null) {
                val ip = parsed.address
                return byteArrayOf(0x05, 0x01, 0x00, 0x01, ip[0], ip[1], ip[2], ip[3], portHi, portLo)
            }
        }
        if (targetHost.contains(':')) {
            val parsed = try { InetAddress.getByName(targetHost) as? Inet6Address } catch (_: Throwable) { null }
            if (parsed != null) {
                val ip = parsed.address
                return ByteArray(4 + 16 + 2).apply {
                    this[0] = 0x05; this[1] = 0x01; this[2] = 0x00; this[3] = 0x04
                    System.arraycopy(ip, 0, this, 4, 16)
                    this[20] = portHi; this[21] = portLo
                }
            }
        }
        val hostBytes = targetHost.toByteArray(Charsets.UTF_8)
        if (hostBytes.isEmpty() || hostBytes.size > 255) throw IOException("Некорректный целевой хост")
        return ByteArray(7 + hostBytes.size).apply {
            this[0] = 0x05; this[1] = 0x01; this[2] = 0x00; this[3] = 0x03
            this[4] = hostBytes.size.toByte()
            System.arraycopy(hostBytes, 0, this, 5, hostBytes.size)
            this[5 + hostBytes.size] = portHi
            this[6 + hostBytes.size] = portLo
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
                connect(InetSocketAddress(cfg.host, cfg.port), minOf(timeoutMs, 5_500))
                soTimeout = timeoutMs
            }
            activeSock = if (useTlsToProxy) {
                val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
                (factory.createSocket(rawSock, cfg.host, cfg.port, true) as SSLSocket).apply {
                    soTimeout = timeoutMs
                    val params = sslParameters
                    if (!ipv4LiteralRegex.matches(cfg.host) && !cfg.host.contains(':')) {
                        params.serverNames = listOf(SNIHostName(cfg.host))
                    }
                    params.endpointIdentificationAlgorithm = "HTTPS"
                    sslParameters = params
                    startHandshake()
                }
            } else {
                rawSock
            }
            val targetFmt = if (targetHost.contains(':')) "[$targetHost]:$targetPort" else "$targetHost:$targetPort"
            val outs = activeSock.getOutputStream()
            val req = buildString {
                append("CONNECT $targetFmt HTTP/1.1\r\n")
                append("Host: $targetFmt\r\n")
                if (cfg.username.isNotEmpty() || cfg.password.isNotEmpty()) {
                    val token = Base64.encodeToString("${cfg.username}:${cfg.password}".toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
                    append("Proxy-Authorization: Basic $token\r\n")
                }
                append("Proxy-Connection: Keep-Alive\r\n\r\n")
            }
            outs.write(req.toByteArray(Charsets.ISO_8859_1))
            outs.flush()

            val ins = activeSock.getInputStream()
            val statusLine = readHeaderBlockExact(ins).lineSequence().firstOrNull().orEmpty().trim()
            val code = Regex("^HTTP/1\\.[01]\\s+(\\d{3})", RegexOption.IGNORE_CASE)
                .find(statusLine)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            if (code == 407) throw IOException("Неверный логин или пароль HTTP-прокси (407)")
            if (code != 200) throw IOException("Прокси отклонил CONNECT (HTTP $code)")
            return activeSock
        } catch (t: Throwable) {
            try { activeSock?.close() } catch (_: Throwable) {}
            try { rawSock?.close() } catch (_: Throwable) {}
            throw t
        }
    }

    private fun readHeaderBlockExact(ins: InputStream): String {
        val sb = StringBuilder(256)
        var state = 0
        while (sb.length < 16_384) {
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

    internal fun probeHttpsOverTunnel(openTunnel: (String, Int) -> Socket, host: String, path: String = "/generate_204", timeoutMs: Int = 6_500): Pair<Boolean, Long> {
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
            val code = Regex("^HTTP/\\d\\.\\d\\s+(\\d{3})", RegexOption.IGNORE_CASE)
                .find(lineBuf.toString().trim())?.groupValues?.get(1)?.toIntOrNull() ?: 0
            (code in 200..499) to (System.currentTimeMillis() - started)
        } finally {
            try { ssl?.close() } catch (_: Throwable) {}
            try { raw?.close() } catch (_: Throwable) {}
        }
    }

    internal fun probeYouTubeIpBanOverTunnel(openTunnel: (String, Int) -> Socket, timeoutMs: Int = 7_000): String? {
        var raw: Socket? = null
        var ssl: SSLSocket? = null
        return try {
            val host = "youtubei.googleapis.com"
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
            val body = "{\"videoId\":\"dQw4w9WgXcQ\",\"context\":{\"client\":{\"clientName\":\"IOS\",\"clientVersion\":\"20.14.2\",\"deviceMake\":\"Apple\",\"deviceModel\":\"iPhone16,2\",\"osName\":\"iPhone\",\"osVersion\":\"18.3.2.22D82\",\"hl\":\"ru\",\"gl\":\"US\"}}}"
            val bodyBytes = body.toByteArray(Charsets.UTF_8)
            val req = "POST /youtubei/v1/player?prettyPrint=false HTTP/1.1\r\n" +
                "Host: $host\r\n" +
                "Content-Type: application/json\r\n" +
                "Content-Length: ${bodyBytes.size}\r\n" +
                "User-Agent: com.google.ios.youtube/20.14.2 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)\r\n" +
                "X-YouTube-Client-Name: 5\r\n" +
                "X-YouTube-Client-Version: 20.14.2\r\n" +
                "Accept-Encoding: identity\r\n" +
                "Connection: close\r\n\r\n"
            ssl.outputStream.write(req.toByteArray(Charsets.ISO_8859_1))
            ssl.outputStream.write(bodyBytes)
            ssl.outputStream.flush()
            val bis = BufferedInputStream(ssl.inputStream, 8_192)
            val buf = ByteArray(12_288)
            var total = 0
            while (total < buf.size) {
                val n = bis.read(buf, total, buf.size - total)
                if (n <= 0) break
                total += n
            }
            val text = String(buf, 0, total, Charsets.UTF_8)
            val statusLine = text.lineSequence().firstOrNull().orEmpty()
            val code = Regex("^HTTP/\\d\\.\\d\\s+(\\d{3})", RegexOption.IGNORE_CASE)
                .find(statusLine)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val lower = text.lowercase(Locale.US)
            when {
                code == 403 || code == 429 -> "Сервер работает, но его IP ограничен YouTube (HTTP $code) — выберите другой узел"
                lower.contains("login_required") || lower.contains("not a bot") || lower.contains("не бот") ->
                    "Сервер работает, но его IP ограничен YouTube (бот-проверка) — выберите другой узел"
                else -> null
            }
        } catch (_: Throwable) {
            null
        } finally {
            try { ssl?.close() } catch (_: Throwable) {}
            try { raw?.close() } catch (_: Throwable) {}
        }
    }

    suspend fun testConnection(cfg: CustomProxyConfig? = activeProxyConfig): String = withContext(Dispatchers.IO) {
        val target = cfg ?: return@withContext "Сначала сохрани адрес прокси"
        try {
            val opener: (String, Int) -> Socket = { h, p -> openProxyTunnel(target, h, p, 7_500) }
            val (ytOk, ytMs) = probeHttpsOverTunnel(opener, "www.youtube.com")
            if (!ytOk) return@withContext "Прокси отвечает, но YouTube недоступен"
            val (gvOk, gvMs) = try {
                probeHttpsOverTunnel(opener, "manifest.googlevideo.com")
            } catch (_: Throwable) {
                false to 0L
            }
            val banWarn = probeYouTubeIpBanOverTunnel(opener)
            when {
                banWarn != null -> banWarn
                gvOk -> "YouTube ${ytMs} мс • Видео OK (${gvMs} мс)"
                else -> "YouTube ${ytMs} мс • Видео ограничено"
            }
        } catch (t: Throwable) {
            "Ошибка прокси: ${SecureStorage.redactSensitive(t.message ?: t.javaClass.simpleName).take(85)}"
        }
    }
}
