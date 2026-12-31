package com.nothingtube.app.data

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder
import java.util.Locale

data class ParsedVpnProfile(
    val protocol: String,
    val server: String,
    val port: Int,
    val remark: String,
    val outboundJson: JSONObject,
    val requestedInsecure: Boolean = false
) {
    fun maskedSummary(): String {
        val maskedHost = maskHostName(server)
        val namePart = if (remark.isNotBlank()) " • \"${remark.take(22)}\"" else ""
        return "$protocol • $maskedHost:$port$namePart"
    }

    fun shortNodeLabel(index: Int): String {
        val title = remark.trim().take(24).ifBlank { maskHostName(server) }
        return "${index + 1}. [$protocol] $title"
    }
}

data class ParsedVpnBundle(
    val profiles: List<ParsedVpnProfile>,
    val totalCandidates: Int,
    val skippedUnsupported: Int,
    val firstError: String? = null
)

object VpnKeyParser {
    private const val MAX_URLTEST_NODES = 45
    private const val MAX_PARSED_NODES = 250
    private val allowedSsMethods = setOf(
        "2022-blake3-aes-128-gcm",
        "2022-blake3-aes-256-gcm",
        "2022-blake3-chacha20-poly1305",
        "aes-256-gcm",
        "aes-128-gcm",
        "chacha20-ietf-poly1305",
        "aes-192-gcm",
        "xchacha20-ietf-poly1305"
    )
    private val safeHexRegex = Regex("^[0-9a-fA-F]{0,16}$")
    private val supportedSchemeRegex = Regex("^(?i)(vless|vmess|hy2|hysteria2|ss|trojan|tuic|anytls)://")

    fun isSubscriptionUrl(raw: String): Boolean {
        val t = raw.trim()
        return t.startsWith("https://", ignoreCase = true) && !t.any { it.isWhitespace() }
    }

    fun parse(rawInput: String, allowInsecureTls: Boolean = false): Result<ParsedVpnProfile> {
        val clean = rawInput.trim()
        if (clean.isEmpty()) return Result.failure(IllegalArgumentException("Вставь VPN-ключ или https:// подписку"))
        if (clean.length > 8_192) return Result.failure(IllegalArgumentException("Слишком длинный ключ"))
        if (clean.startsWith("http://", true)) {
            return Result.failure(IllegalArgumentException("Подписки по незащищённому http:// запрещены — используй https://"))
        }
        val scheme = clean.substringBefore("://", "").lowercase(Locale.US)
        return when (scheme) {
            "vless" -> parseVless(clean, allowInsecureTls)
            "vmess" -> parseVmess(clean, allowInsecureTls)
            "hy2", "hysteria2" -> parseHysteria2(clean, allowInsecureTls)
            "ss" -> parseShadowsocks(clean)
            "trojan" -> parseTrojan(clean, allowInsecureTls)
            "tuic" -> parseTuic(clean, allowInsecureTls)
            "anytls" -> parseAnyTls(clean, allowInsecureTls)
            else -> Result.failure(IllegalArgumentException("Поддерживаются vless://, vmess://, hy2://, hysteria2://, ss://, trojan://, tuic://, anytls://"))
        }
    }

    fun parseBundle(rawBody: String, allowInsecureTls: Boolean = false): ParsedVpnBundle {
        val trimmed = rawBody.trim().removePrefix("\uFEFF")
        if (trimmed.isEmpty()) return ParsedVpnBundle(emptyList(), 0, 0, "Пустой список ключей")

        val text = if (supportedSchemeRegex.containsMatchIn(trimmed)) {
            trimmed
        } else {
            val compact = trimmed.replace(Regex("\\s+"), "")
            val decoded = decodeBase64Flexible(compact)
            if (supportedSchemeRegex.containsMatchIn(decoded)) decoded else trimmed
        }

        val lines = text.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") && !it.startsWith("//") }

        val parsed = ArrayList<ParsedVpnProfile>()
        var total = 0
        var skipped = 0
        var firstErr: String? = null

        for (line in lines) {
            if (!supportedSchemeRegex.containsMatchIn(line)) continue
            total++
            val res = parse(line, allowInsecureTls)
            res.onSuccess { p ->
                if (parsed.size < MAX_PARSED_NODES) parsed.add(p)
            }.onFailure { err ->
                skipped++
                if (firstErr == null) firstErr = err.message
            }
        }
        return ParsedVpnBundle(parsed, total, skipped, firstErr)
    }

    fun buildSingBoxConfig(
        profile: ParsedVpnProfile,
        listenPort: Int,
        socksUser: String,
        socksPass: String
    ): String = buildSingBoxConfig(listOf(profile), -1, listenPort, socksUser, socksPass)

    fun buildSingBoxConfig(
        profiles: List<ParsedVpnProfile>,
        selectedIndex: Int,
        listenPort: Int,
        socksUser: String,
        socksPass: String
    ): String {
        require(profiles.isNotEmpty()) { "Нет валидных узлов VPN" }

        val outbounds = JSONArray()
        val finalTag: String

        if (profiles.size == 1 || selectedIndex in profiles.indices) {
            val chosen = if (selectedIndex in profiles.indices) profiles[selectedIndex] else profiles.first()
            val copy = JSONObject(chosen.outboundJson.toString()).put("tag", "proxy")
            outbounds.put(copy)
            finalTag = "proxy"
        } else {
            val urlTestProfiles = profiles.take(MAX_URLTEST_NODES)
            val nodeTags = JSONArray()
            urlTestProfiles.forEachIndexed { idx, p ->
                val tag = "node_$idx"
                nodeTags.put(tag)
                val copy = JSONObject(p.outboundJson.toString()).put("tag", tag)
                outbounds.put(copy)
            }
            outbounds.put(JSONObject().apply {
                put("type", "urltest")
                put("tag", "auto")
                put("outbounds", nodeTags)
                put("url", "https://www.youtube.com/generate_204")
                put("interval", "3m")
                put("tolerance", 150)
            })
            finalTag = "auto"
        }
        outbounds.put(JSONObject().put("type", "direct").put("tag", "direct"))

        val rules = JSONArray().apply {
            put(JSONObject().put("action", "sniff"))
            put(JSONObject().apply {
                put("ip_is_private", true)
                put("action", "reject")
            })
        }

        val dnsStrategy = when (CustomProxyEngine.ipStrategy.value) {
            "ipv6" -> "prefer_ipv6"
            "ipv4" -> "ipv4_only"
            else -> "prefer_ipv4"
        }

        val root = JSONObject().apply {
            put("log", JSONObject().put("level", "warn"))
            put("certificate", JSONObject().put("store", "mozilla"))
            put("dns", JSONObject().apply {
                put("servers", JSONArray().put(JSONObject().apply {
                    put("type", "udp")
                    put("tag", "dns-bootstrap")
                    put("server", "77.88.8.8")
                    put("server_port", 53)
                }))
                put("final", "dns-bootstrap")
                put("strategy", dnsStrategy)
            })
            put("inbounds", JSONArray().put(JSONObject().apply {
                put("type", "socks")
                put("tag", "socks-in")
                put("listen", "127.0.0.1")
                put("listen_port", listenPort)
                put("users", JSONArray().put(JSONObject().apply {
                    put("username", socksUser)
                    put("password", socksPass)
                }))
            }))
            put("outbounds", outbounds)
            put("route", JSONObject().apply {
                put("default_domain_resolver", "dns-bootstrap")
                put("final", finalTag)
                put("rules", rules)
            })
        }
        return root.toString()
    }

    private fun applyTlsFragment(tlsObj: JSONObject, q: Map<String, String>) {
        if (q["record_fragment"] != "0" && q["fragment"] != "0") {
            tlsObj.put("record_fragment", true)
        }
        if (q["fragment"] == "1" || q["tls_fragment"] == "1") {
            tlsObj.put("fragment", true)
        }
    }

    private data class SplitUriParts(
        val userInfo: String,
        val host: String,
        val port: Int,
        val portRangeRaw: String,
        val query: Map<String, String>,
        val remark: String
    )

    private fun splitGenericUri(raw: String, defaultPort: Int = -1): Result<SplitUriParts> {
        val withoutScheme = raw.substringAfter("://", "")
        if (withoutScheme.isBlank()) return Result.failure(IllegalArgumentException("Пустой URI"))
        val fragIdx = withoutScheme.indexOf('#')
        val beforeFrag = if (fragIdx >= 0) withoutScheme.substring(0, fragIdx) else withoutScheme
        val remark = if (fragIdx >= 0) decodePart(withoutScheme.substring(fragIdx + 1)).trim() else ""

        val qIdx = beforeFrag.indexOf('?')
        val authHostPath = if (qIdx >= 0) beforeFrag.substring(0, qIdx) else beforeFrag
        val rawQuery = if (qIdx >= 0) beforeFrag.substring(qIdx + 1) else ""

        val atIdx = authHostPath.lastIndexOf('@')
        val userInfo = if (atIdx >= 0) decodePart(authHostPath.substring(0, atIdx)).trim() else ""
        val hostPortAndPath = if (atIdx >= 0) authHostPath.substring(atIdx + 1) else authHostPath
        val hostPort = hostPortAndPath.substringBefore('/').trim()

        val host: String
        val portStr: String
        if (hostPort.startsWith("[")) {
            val closeIdx = hostPort.indexOf(']')
            if (closeIdx <= 1) return Result.failure(IllegalArgumentException("Некорректный IPv6 адрес"))
            host = hostPort.substring(1, closeIdx).trim()
            val afterBracket = hostPort.substring(closeIdx + 1)
            portStr = if (afterBracket.startsWith(":")) afterBracket.substring(1).trim() else ""
        } else {
            val colonIdx = hostPort.lastIndexOf(':')
            if (colonIdx > 0) {
                host = hostPort.substring(0, colonIdx).trim()
                portStr = hostPort.substring(colonIdx + 1).trim()
            } else {
                host = hostPort
                portStr = ""
            }
        }
        if (host.isBlank()) return Result.failure(IllegalArgumentException("Отсутствует хост сервера"))

        val firstPortToken = portStr.substringBefore(',').substringBefore('-').trim()
        val port = firstPortToken.toIntOrNull() ?: defaultPort
        if (port !in 1..65535) return Result.failure(IllegalArgumentException("Некорректный порт ($portStr)"))
        val rangeRaw = if (portStr.contains(',') || portStr.contains('-')) portStr else ""

        return Result.success(SplitUriParts(userInfo, host, port, rangeRaw, parseQuery(rawQuery), remark))
    }

    private fun parseVless(raw: String, allowInsecureTls: Boolean): Result<ParsedVpnProfile> {
        val parts = splitGenericUri(raw).getOrElse { return Result.failure(IllegalArgumentException("VLESS: ${it.message}")) }
        val uuid = parts.userInfo
        if (uuid.length !in 8..64) return Result.failure(IllegalArgumentException("VLESS: некорректный UUID"))
        val q = parts.query
        val security = q["security"]?.lowercase(Locale.US).orEmpty().ifBlank { "none" }
        val transport = q["type"]?.lowercase(Locale.US).orEmpty().ifBlank { "tcp" }
        if (transport == "xhttp" || transport == "splithttp") {
            return Result.failure(IllegalArgumentException("Транспорт $transport не поддерживается sing-box"))
        }
        val sni = q["sni"]?.trim()?.ifBlank { parts.host } ?: parts.host
        val fp = q["fp"]?.trim().orEmpty().ifBlank { "chrome" }
        val flow = q["flow"]?.trim().orEmpty()
        val reqInsecure = q["allowinsecure"] == "1" || q["insecure"] == "1"

        val outbound = JSONObject().apply {
            put("type", "vless")
            put("tag", "proxy")
            put("server", parts.host)
            put("server_port", parts.port)
            put("uuid", uuid)
            if (flow.isNotBlank() && (transport == "tcp" || transport == "raw")) put("flow", flow)
        }

        when (security) {
            "reality" -> {
                val pbk = q["pbk"]?.trim().orEmpty()
                val sid = q["sid"]?.trim().orEmpty()
                if (pbk.length < 20) return Result.failure(IllegalArgumentException("VLESS Reality: отсутствует pbk"))
                if (!safeHexRegex.matches(sid)) return Result.failure(IllegalArgumentException("VLESS Reality: некорректный sid"))
                outbound.put("tls", JSONObject().apply {
                    put("enabled", true)
                    put("server_name", sni)
                    put("utls", JSONObject().put("enabled", true).put("fingerprint", fp))
                    put("reality", JSONObject().apply {
                        put("enabled", true)
                        put("public_key", pbk)
                        if (sid.isNotEmpty()) put("short_id", sid)
                    })
                })
            }
            "tls" -> {
                val alpnArr = parseAlpnArray(q["alpn"])
                val tlsObj = JSONObject().apply {
                    put("enabled", true)
                    put("server_name", sni)
                    put("insecure", allowInsecureTls)
                    if (alpnArr != null) put("alpn", alpnArr)
                    put("utls", JSONObject().put("enabled", true).put("fingerprint", fp))
                }
                applyTlsFragment(tlsObj, q)
                outbound.put("tls", tlsObj)
            }
        }

        applyTransport(outbound, transport, q, sni)
        val protoLabel = when (security) {
            "reality" -> "VLESS Reality"
            "tls" -> "VLESS TLS"
            else -> "VLESS"
        }
        return Result.success(ParsedVpnProfile(protoLabel, parts.host, parts.port, parts.remark, outbound, reqInsecure))
    }

    private fun parseVmess(raw: String, allowInsecureTls: Boolean): Result<ParsedVpnProfile> {
        val b64 = raw.removePrefix("vmess://").removePrefix("VMESS://").trim()
        val jsonStr = decodeBase64Flexible(b64).trim()
        if (!jsonStr.startsWith("{")) return Result.failure(IllegalArgumentException("VMess: некорректный Base64 JSON"))
        return try {
            val o = JSONObject(jsonStr)
            val host = o.optString("add", "").trim()
            val port = o.optString("port", "").toIntOrNull() ?: o.optInt("port", -1)
            val uuid = o.optString("id", "").trim()
            val aid = o.optString("aid", "0").toIntOrNull() ?: o.optInt("aid", 0)
            val sec = o.optString("scy", "auto").trim().ifBlank { "auto" }
            val net = o.optString("net", "tcp").trim().lowercase(Locale.US)
            if (net == "xhttp" || net == "splithttp") {
                return Result.failure(IllegalArgumentException("VMess транспорт $net не поддерживается"))
            }
            val tls = o.optString("tls", "").trim().lowercase(Locale.US)
            val sni = o.optString("sni", "").trim().ifBlank { o.optString("host", "").trim() }.ifBlank { host }
            val fp = o.optString("fp", "").trim().ifBlank { "chrome" }
            val remark = o.optString("ps", "").trim()
            val reqInsecure = o.optString("allowInsecure", "0") == "1" || o.optBoolean("allowInsecure", false)
            if (host.isBlank() || port !in 1..65535 || uuid.length !in 8..64) {
                return Result.failure(IllegalArgumentException("VMess: проверь хост, порт и UUID"))
            }
            val outbound = JSONObject().apply {
                put("type", "vmess")
                put("tag", "proxy")
                put("server", host)
                put("server_port", port)
                put("uuid", uuid)
                put("security", sec)
                put("alter_id", aid.coerceAtLeast(0))
                if (tls == "tls") {
                    val alpnArr = parseAlpnArray(o.optString("alpn", ""))
                    val tlsObj = JSONObject().apply {
                        put("enabled", true)
                        put("server_name", sni)
                        put("insecure", allowInsecureTls)
                        if (alpnArr != null) put("alpn", alpnArr)
                        put("utls", JSONObject().put("enabled", true).put("fingerprint", fp))
                    }
                    applyTlsFragment(tlsObj, emptyMap())
                    put("tls", tlsObj)
                }
            }
            val qMap = mapOf(
                "path" to o.optString("path", "/"),
                "host" to o.optString("host", host),
                "servicename" to o.optString("path", "grpc")
            )
            applyTransport(outbound, net, qMap, sni)
            Result.success(ParsedVpnProfile("VMess", host, port, remark, outbound, reqInsecure))
        } catch (_: Throwable) {
            Result.failure(IllegalArgumentException("VMess: ошибка разбора JSON"))
        }
    }

    private fun parseHysteria2(raw: String, allowInsecureTls: Boolean): Result<ParsedVpnProfile> {
        val parts = splitGenericUri(raw, defaultPort = 443).getOrElse {
            return Result.failure(IllegalArgumentException("Hysteria2: ${it.message}"))
        }
        if (parts.userInfo.isBlank()) return Result.failure(IllegalArgumentException("Hysteria2: отсутствует пароль"))
        val q = parts.query
        val sni = q["sni"]?.trim()?.ifBlank { parts.host } ?: parts.host
        val obfsType = q["obfs"]?.trim()?.lowercase(Locale.US).orEmpty()
        val obfsPass = q["obfs-password"]?.trim().orEmpty()
        val reqInsecure = q["insecure"] == "1" || q["allowinsecure"] == "1"
        val mportRaw = q["mport"]?.trim().orEmpty().ifBlank { parts.portRangeRaw }

        val outbound = JSONObject().apply {
            put("type", "hysteria2")
            put("tag", "proxy")
            put("server", parts.host)
            if (mportRaw.contains('-') || mportRaw.contains(',')) {
                val portsArr = JSONArray()
                mportRaw.split(',').forEach { seg ->
                    val s = seg.trim().replace('-', ':')
                    when {
                        Regex("^\\d{1,5}:\\d{1,5}$").matches(s) -> portsArr.put(s)
                        Regex("^\\d{1,5}$").matches(s) -> portsArr.put("$s:$s")
                    }
                }
                if (portsArr.length() > 0) put("server_ports", portsArr) else put("server_port", parts.port)
            } else {
                put("server_port", parts.port)
            }
            put("password", parts.userInfo)
            if (obfsType == "salamander" && obfsPass.isNotBlank()) {
                put("obfs", JSONObject().put("type", "salamander").put("password", obfsPass))
            }
            val alpnArr = parseAlpnArray(q["alpn"])
            put("tls", JSONObject().apply {
                put("enabled", true)
                put("server_name", sni)
                put("insecure", allowInsecureTls)
                if (alpnArr != null) put("alpn", alpnArr)
            })
        }
        return Result.success(ParsedVpnProfile("Hysteria2", parts.host, parts.port, parts.remark, outbound, reqInsecure))
    }

    private fun parseTuic(raw: String, allowInsecureTls: Boolean): Result<ParsedVpnProfile> {
        val parts = splitGenericUri(raw, defaultPort = 443).getOrElse {
            return Result.failure(IllegalArgumentException("TUIC: ${it.message}"))
        }
        val colon = parts.userInfo.indexOf(':')
        val uuid = (if (colon >= 0) parts.userInfo.substring(0, colon) else parts.userInfo).trim()
        val password = if (colon >= 0) parts.userInfo.substring(colon + 1) else ""
        if (uuid.length !in 8..64) return Result.failure(IllegalArgumentException("TUIC: некорректный UUID"))
        val q = parts.query
        val sni = q["sni"]?.trim()?.ifBlank { parts.host } ?: parts.host
        val cc = q["congestion_control"]?.trim()?.lowercase(Locale.US)
            ?.takeIf { it in setOf("cubic", "new_reno", "bbr") } ?: "bbr"
        val udpMode = q["udp_relay_mode"]?.trim()?.lowercase(Locale.US)
            ?.takeIf { it in setOf("native", "quic") } ?: "native"
        val zeroRtt = q["reduce_rtt"] == "1" || q["zero_rtt_handshake"] == "1" || q["zero_rtt"] == "1"
        val reqInsecure = q["allow_insecure"] == "1" || q["allowinsecure"] == "1" || q["insecure"] == "1"
        val alpnArr = parseAlpnArray(q["alpn"]) ?: JSONArray().put("h3")

        val outbound = JSONObject().apply {
            put("type", "tuic")
            put("tag", "proxy")
            put("server", parts.host)
            put("server_port", parts.port)
            put("uuid", uuid)
            put("password", password)
            put("congestion_control", cc)
            put("udp_relay_mode", udpMode)
            put("zero_rtt_handshake", zeroRtt)
            put("heartbeat", "10s")
            put("tls", JSONObject().apply {
                put("enabled", true)
                put("server_name", sni)
                put("insecure", allowInsecureTls)
                put("alpn", alpnArr)
            })
        }
        return Result.success(ParsedVpnProfile("TUIC", parts.host, parts.port, parts.remark, outbound, reqInsecure))
    }

    private fun parseAnyTls(raw: String, allowInsecureTls: Boolean): Result<ParsedVpnProfile> {
        val parts = splitGenericUri(raw, defaultPort = 443).getOrElse {
            return Result.failure(IllegalArgumentException("AnyTLS: ${it.message}"))
        }
        if (parts.userInfo.isBlank()) return Result.failure(IllegalArgumentException("AnyTLS: отсутствует пароль"))
        val q = parts.query
        val sni = q["sni"]?.trim()?.ifBlank { parts.host } ?: parts.host
        val fp = q["fp"]?.trim().orEmpty().ifBlank { "chrome" }
        val reqInsecure = q["insecure"] == "1" || q["allowinsecure"] == "1"
        val alpnArr = parseAlpnArray(q["alpn"])
        val tlsObj = JSONObject().apply {
            put("enabled", true)
            put("server_name", sni)
            put("insecure", allowInsecureTls)
            if (alpnArr != null) put("alpn", alpnArr)
            put("utls", JSONObject().put("enabled", true).put("fingerprint", fp))
        }
        applyTlsFragment(tlsObj, q)

        val outbound = JSONObject().apply {
            put("type", "anytls")
            put("tag", "proxy")
            put("server", parts.host)
            put("server_port", parts.port)
            put("password", parts.userInfo)
            put("idle_session_check_interval", "30s")
            put("idle_session_timeout", "30s")
            put("min_idle_session", 0)
            put("tls", tlsObj)
        }
        return Result.success(ParsedVpnProfile("AnyTLS", parts.host, parts.port, parts.remark, outbound, reqInsecure))
    }

    private fun parseTrojan(raw: String, allowInsecureTls: Boolean): Result<ParsedVpnProfile> {
        val parts = splitGenericUri(raw, defaultPort = 443).getOrElse {
            return Result.failure(IllegalArgumentException("Trojan: ${it.message}"))
        }
        if (parts.userInfo.isBlank()) return Result.failure(IllegalArgumentException("Trojan: отсутствует пароль"))
        val q = parts.query
        val sni = q["sni"]?.trim()?.ifBlank { parts.host } ?: parts.host
        val fp = q["fp"]?.trim().orEmpty().ifBlank { "chrome" }
        val transport = q["type"]?.lowercase(Locale.US).orEmpty().ifBlank { "tcp" }
        if (transport == "xhttp" || transport == "splithttp") {
            return Result.failure(IllegalArgumentException("Trojan транспорт $transport не поддерживается"))
        }
        val reqInsecure = q["allowinsecure"] == "1" || q["insecure"] == "1"
        val alpnArr = parseAlpnArray(q["alpn"])
        val tlsObj = JSONObject().apply {
            put("enabled", true)
            put("server_name", sni)
            put("insecure", allowInsecureTls)
            if (alpnArr != null) put("alpn", alpnArr)
            put("utls", JSONObject().put("enabled", true).put("fingerprint", fp))
        }
        applyTlsFragment(tlsObj, q)

        val outbound = JSONObject().apply {
            put("type", "trojan")
            put("tag", "proxy")
            put("server", parts.host)
            put("server_port", parts.port)
            put("password", parts.userInfo)
            put("tls", tlsObj)
        }
        applyTransport(outbound, transport, q, sni)
        return Result.success(ParsedVpnProfile("Trojan", parts.host, parts.port, parts.remark, outbound, reqInsecure))
    }

    private fun parseShadowsocks(raw: String): Result<ParsedVpnProfile> {
        val bodyWithFrag = raw.substringAfter("://", "")
        val fragIdx = bodyWithFrag.indexOf('#')
        val mainPart = if (fragIdx >= 0) bodyWithFrag.substring(0, fragIdx) else bodyWithFrag
        val remark = if (fragIdx >= 0) decodePart(bodyWithFrag.substring(fragIdx + 1)).trim() else ""
        val qIdx = mainPart.indexOf('?')
        val beforeQuery = if (qIdx >= 0) mainPart.substring(0, qIdx) else mainPart
        val queryMap = if (qIdx >= 0) parseQuery(mainPart.substring(qIdx + 1)) else emptyMap()

        val method: String
        val password: String
        val host: String
        val port: Int

        if (beforeQuery.contains('@')) {
            val atIdx = beforeQuery.lastIndexOf('@')
            val userInfoRaw = beforeQuery.substring(0, atIdx)
            val hostPort = beforeQuery.substring(atIdx + 1).substringBefore('/').trim()
            val urlDecodedUser = decodePart(userInfoRaw)
            val decodedUserInfo = if (urlDecodedUser.contains(':')) urlDecodedUser else decodeBase64Flexible(urlDecodedUser)
            val colon = decodedUserInfo.indexOf(':')
            if (colon <= 0) return Result.failure(IllegalArgumentException("Shadowsocks: неверный метод/пароль"))
            method = decodedUserInfo.substring(0, colon).trim().lowercase(Locale.US)
            password = decodedUserInfo.substring(colon + 1)
            val hp = splitHostPort(hostPort) ?: return Result.failure(IllegalArgumentException("Shadowsocks: неверный host:port"))
            host = hp.first
            port = hp.second
        } else {
            val decoded = decodeBase64Flexible(decodePart(beforeQuery))
            val atIdx = decoded.lastIndexOf('@')
            if (atIdx <= 0) return Result.failure(IllegalArgumentException("Shadowsocks: некорректный Base64"))
            val left = decoded.substring(0, atIdx)
            val right = decoded.substring(atIdx + 1).substringBefore('/').trim()
            val colon = left.indexOf(':')
            val hp = splitHostPort(right) ?: return Result.failure(IllegalArgumentException("Shadowsocks: неверный host:port"))
            if (colon <= 0) return Result.failure(IllegalArgumentException("Shadowsocks: некорректный формат"))
            method = left.substring(0, colon).trim().lowercase(Locale.US)
            password = left.substring(colon + 1)
            host = hp.first
            port = hp.second
        }

        if (method !in allowedSsMethods) {
            return Result.failure(IllegalArgumentException("Shadowsocks: устаревший шифр ($method)"))
        }
        if (host.isBlank() || port !in 1..65535 || password.isBlank()) {
            return Result.failure(IllegalArgumentException("Shadowsocks: проверь хост, порт и пароль"))
        }
        val outbound = JSONObject().apply {
            put("type", "shadowsocks")
            put("tag", "proxy")
            put("server", host)
            put("server_port", port)
            put("method", method)
            put("password", password)
            val pluginRaw = queryMap["plugin"]?.trim().orEmpty()
            if (pluginRaw.isNotBlank()) {
                val pName = pluginRaw.substringBefore(';').trim()
                val pOpts = pluginRaw.substringAfter(';', "").trim()
                if (pName in setOf("obfs-local", "v2ray-plugin")) {
                    put("plugin", pName)
                    if (pOpts.isNotBlank()) put("plugin_opts", pOpts)
                }
            }
        }
        return Result.success(ParsedVpnProfile("Shadowsocks", host, port, remark, outbound, false))
    }

    private fun splitHostPort(raw: String): Pair<String, Int>? {
        val clean = raw.trim()
        return if (clean.startsWith("[")) {
            val close = clean.indexOf(']')
            if (close <= 1 || close + 2 > clean.length || clean[close + 1] != ':') return null
            val h = clean.substring(1, close).trim()
            val p = clean.substring(close + 2).trim().toIntOrNull() ?: return null
            if (h.isBlank() || p !in 1..65535) null else h to p
        } else {
            val colon = clean.lastIndexOf(':')
            if (colon <= 0) return null
            val h = clean.substring(0, colon).trim()
            val p = clean.substring(colon + 1).trim().toIntOrNull() ?: return null
            if (h.isBlank() || p !in 1..65535) null else h to p
        }
    }

    private fun applyTransport(outbound: JSONObject, transport: String, q: Map<String, String>, defaultHost: String) {
        when (transport) {
            "ws" -> {
                val rawPath = q["path"]?.ifBlank { "/" } ?: "/"
                val qMark = rawPath.indexOf('?')
                var maxEarlyData = 0
                val cleanPath = if (qMark >= 0) {
                    val basePath = rawPath.substring(0, qMark).ifBlank { "/" }
                    val kept = rawPath.substring(qMark + 1).split('&').filter { part ->
                        val eq = part.indexOf('=')
                        val k = (if (eq > 0) part.substring(0, eq) else part).lowercase(Locale.US)
                        if (k == "ed" && eq > 0) {
                            maxEarlyData = part.substring(eq + 1).toIntOrNull() ?: 0
                            false
                        } else {
                            part.isNotBlank()
                        }
                    }
                    if (kept.isEmpty()) basePath else "$basePath?${kept.joinToString("&")}"
                } else {
                    rawPath
                }
                val wsHost = q["host"]?.ifBlank { defaultHost } ?: defaultHost
                outbound.put("transport", JSONObject().apply {
                    put("type", "ws")
                    put("path", cleanPath)
                    if (wsHost.isNotBlank()) put("headers", JSONObject().put("Host", wsHost))
                    if (maxEarlyData > 0) {
                        put("max_early_data", maxEarlyData.coerceAtMost(4096))
                        put("early_data_header_name", "Sec-WebSocket-Protocol")
                    }
                })
            }
            "httpupgrade" -> {
                val path = q["path"]?.ifBlank { "/" } ?: "/"
                val h = q["host"]?.ifBlank { defaultHost } ?: defaultHost
                outbound.put("transport", JSONObject().apply {
                    put("type", "httpupgrade")
                    put("path", path)
                    if (h.isNotBlank()) put("host", h)
                })
            }
            "http", "h2" -> {
                val path = q["path"]?.ifBlank { "/" } ?: "/"
                val h = q["host"]?.ifBlank { defaultHost } ?: defaultHost
                outbound.put("transport", JSONObject().apply {
                    put("type", "http")
                    put("path", path)
                    if (h.isNotBlank()) put("host", JSONArray().put(h))
                })
            }
            "grpc" -> {
                val svc = q["servicename"]?.ifBlank { "grpc" } ?: "grpc"
                outbound.put("transport", JSONObject().apply {
                    put("type", "grpc")
                    put("service_name", svc)
                })
            }
        }
    }

    private fun parseAlpnArray(raw: String?): JSONArray? {
        if (raw.isNullOrBlank()) return null
        val items = raw.split(',').map { it.trim() }.filter { it.isNotEmpty() && it.length <= 24 }
        if (items.isEmpty()) return null
        val arr = JSONArray()
        items.forEach { arr.put(it) }
        return arr
    }

    private fun parseQuery(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        val map = LinkedHashMap<String, String>()
        for (pair in rawQuery.split('&')) {
            val eq = pair.indexOf('=')
            if (eq > 0) {
                val k = decodePart(pair.substring(0, eq)).lowercase(Locale.US)
                val v = decodePart(pair.substring(eq + 1))
                map[k] = v
            }
        }
        return map
    }

    private fun decodePart(raw: String): String = try {
        URLDecoder.decode(raw, "UTF-8")
    } catch (_: Throwable) {
        raw
    }

    private fun decodeBase64Flexible(raw: String): String {
        val norm = raw.trim().replace('-', '+').replace('_', '/')
        val padded = norm + "=".repeat((4 - norm.length % 4) % 4)
        return try {
            String(Base64.decode(padded, Base64.DEFAULT), Charsets.UTF_8)
        } catch (_: Throwable) {
            ""
        }
    }
}
