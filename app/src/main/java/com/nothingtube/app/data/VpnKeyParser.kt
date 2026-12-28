package com.nothingtube.app.data

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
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
}

object VpnKeyParser {
    private val allowedSsMethods = setOf(
        "2022-blake3-aes-128-gcm",
        "2022-blake3-aes-256-gcm",
        "2022-blake3-chacha20-poly1305",
        "aes-256-gcm",
        "aes-128-gcm",
        "chacha20-ietf-poly1305"
    )
    private val safeHexRegex = Regex("^[0-9a-fA-F]{0,16}$")

    fun parse(rawInput: String, allowInsecureTls: Boolean = false): Result<ParsedVpnProfile> {
        val clean = rawInput.trim()
        if (clean.isEmpty()) return Result.failure(IllegalArgumentException("Вставь VPN-ключ"))
        if (clean.length > 4_096) return Result.failure(IllegalArgumentException("Слишком длинный ключ"))
        if (clean.startsWith("http://", true) || clean.startsWith("https://", true)) {
            return Result.failure(IllegalArgumentException("Вставь один ключ (vless://, hy2://, ss://, trojan://), а не ссылку-подписку"))
        }
        val scheme = clean.substringBefore("://", "").lowercase(Locale.US)
        return when (scheme) {
            "vless" -> parseVless(clean, allowInsecureTls)
            "hy2", "hysteria2" -> parseHysteria2(clean, allowInsecureTls)
            "ss" -> parseShadowsocks(clean)
            "trojan" -> parseTrojan(clean, allowInsecureTls)
            else -> Result.failure(IllegalArgumentException("Поддерживаются vless://, hy2://, hysteria2://, ss://, trojan://"))
        }
    }

    fun buildSingBoxConfig(
        profile: ParsedVpnProfile,
        listenPort: Int,
        socksUser: String,
        socksPass: String
    ): String {
        val root = JSONObject().apply {
            put("log", JSONObject().put("level", "error"))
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
            put("outbounds", JSONArray().apply {
                put(profile.outboundJson)
                put(JSONObject().put("type", "direct").put("tag", "direct"))
            })
            put("route", JSONObject().apply {
                put("final", "proxy")
                put("rules", JSONArray().put(JSONObject().apply {
                    put("ip_is_private", true)
                    put("action", "reject")
                }))
            })
        }
        return root.toString()
    }

    private fun parseVless(raw: String, allowInsecureTls: Boolean): Result<ParsedVpnProfile> {
        val uri = try { URI(raw) } catch (_: Throwable) { return Result.failure(IllegalArgumentException("Некорректный VLESS URI")) }
        val uuid = decodePart(uri.rawUserInfo.orEmpty()).trim()
        val host = uri.host?.trim()?.trim('[', ']').orEmpty()
        val port = uri.port
        if (uuid.length !in 8..64 || host.isBlank() || port !in 1..65535) {
            return Result.failure(IllegalArgumentException("VLESS: проверь UUID, хост и порт"))
        }
        val q = parseQuery(uri.rawQuery)
        val security = q["security"]?.lowercase(Locale.US).orEmpty().ifBlank { "none" }
        val transport = q["type"]?.lowercase(Locale.US).orEmpty().ifBlank { "tcp" }
        val sni = q["sni"]?.trim()?.ifBlank { host } ?: host
        val fp = q["fp"]?.trim().orEmpty().ifBlank { "chrome" }
        val flow = q["flow"]?.trim().orEmpty()
        val reqInsecure = q["allowinsecure"] == "1" || q["insecure"] == "1"
        val remark = decodePart(uri.rawFragment.orEmpty()).trim()

        val outbound = JSONObject().apply {
            put("type", "vless")
            put("tag", "proxy")
            put("server", host)
            put("server_port", port)
            put("uuid", uuid)
            if (flow.isNotBlank() && transport == "tcp") put("flow", flow)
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
                outbound.put("tls", JSONObject().apply {
                    put("enabled", true)
                    put("server_name", sni)
                    put("insecure", allowInsecureTls && reqInsecure)
                    put("utls", JSONObject().put("enabled", true).put("fingerprint", fp))
                })
            }
        }

        applyTransport(outbound, transport, q, sni)
        val protoLabel = if (security == "reality") "VLESS Reality" else if (security == "tls") "VLESS TLS" else "VLESS"
        return Result.success(ParsedVpnProfile(protoLabel, host, port, remark, outbound, reqInsecure))
    }

    private fun parseHysteria2(raw: String, allowInsecureTls: Boolean): Result<ParsedVpnProfile> {
        val uri = try { URI(raw) } catch (_: Throwable) { return Result.failure(IllegalArgumentException("Некорректный Hysteria2 URI")) }
        val password = decodePart(uri.rawUserInfo.orEmpty()).trim()
        val host = uri.host?.trim()?.trim('[', ']').orEmpty()
        val port = uri.port.takeIf { it in 1..65535 } ?: 443
        if (password.isBlank() || host.isBlank()) {
            return Result.failure(IllegalArgumentException("Hysteria2: проверь пароль и хост"))
        }
        val q = parseQuery(uri.rawQuery)
        val sni = q["sni"]?.trim()?.ifBlank { host } ?: host
        val obfsType = q["obfs"]?.trim()?.lowercase(Locale.US).orEmpty()
        val obfsPass = q["obfs-password"]?.trim().orEmpty()
        val reqInsecure = q["insecure"] == "1" || q["allowinsecure"] == "1"
        val remark = decodePart(uri.rawFragment.orEmpty()).trim()

        val outbound = JSONObject().apply {
            put("type", "hysteria2")
            put("tag", "proxy")
            put("server", host)
            put("server_port", port)
            put("password", password)
            if (obfsType == "salamander" && obfsPass.isNotBlank()) {
                put("obfs", JSONObject().put("type", "salamander").put("password", obfsPass))
            }
            put("tls", JSONObject().apply {
                put("enabled", true)
                put("server_name", sni)
                put("insecure", allowInsecureTls && reqInsecure)
            })
        }
        return Result.success(ParsedVpnProfile("Hysteria2", host, port, remark, outbound, reqInsecure))
    }

    private fun parseTrojan(raw: String, allowInsecureTls: Boolean): Result<ParsedVpnProfile> {
        val uri = try { URI(raw) } catch (_: Throwable) { return Result.failure(IllegalArgumentException("Некорректный Trojan URI")) }
        val password = decodePart(uri.rawUserInfo.orEmpty()).trim()
        val host = uri.host?.trim()?.trim('[', ']').orEmpty()
        val port = uri.port.takeIf { it in 1..65535 } ?: 443
        if (password.isBlank() || host.isBlank()) {
            return Result.failure(IllegalArgumentException("Trojan: проверь пароль и хост"))
        }
        val q = parseQuery(uri.rawQuery)
        val sni = q["sni"]?.trim()?.ifBlank { host } ?: host
        val transport = q["type"]?.lowercase(Locale.US).orEmpty().ifBlank { "tcp" }
        val reqInsecure = q["allowinsecure"] == "1" || q["insecure"] == "1"
        val remark = decodePart(uri.rawFragment.orEmpty()).trim()

        val outbound = JSONObject().apply {
            put("type", "trojan")
            put("tag", "proxy")
            put("server", host)
            put("server_port", port)
            put("password", password)
            put("tls", JSONObject().apply {
                put("enabled", true)
                put("server_name", sni)
                put("insecure", allowInsecureTls && reqInsecure)
            })
        }
        applyTransport(outbound, transport, q, sni)
        return Result.success(ParsedVpnProfile("Trojan", host, port, remark, outbound, reqInsecure))
    }

    private fun parseShadowsocks(raw: String): Result<ParsedVpnProfile> {
        val bodyWithFrag = raw.removePrefix("ss://")
        val fragIdx = bodyWithFrag.indexOf('#')
        val mainPart = if (fragIdx >= 0) bodyWithFrag.substring(0, fragIdx) else bodyWithFrag
        val remark = if (fragIdx >= 0) decodePart(bodyWithFrag.substring(fragIdx + 1)).trim() else ""
        val beforeQuery = mainPart.substringBefore('?')

        val method: String
        val password: String
        val host: String
        val port: Int

        if (beforeQuery.contains('@')) {
            val atIdx = beforeQuery.lastIndexOf('@')
            val userInfoRaw = beforeQuery.substring(0, atIdx)
            val hostPort = beforeQuery.substring(atIdx + 1)
            val decodedUserInfo = if (userInfoRaw.contains(':')) decodePart(userInfoRaw) else decodeBase64Flexible(userInfoRaw)
            val colon = decodedUserInfo.indexOf(':')
            if (colon <= 0) return Result.failure(IllegalArgumentException("Shadowsocks: неверный метод/пароль"))
            method = decodedUserInfo.substring(0, colon).trim().lowercase(Locale.US)
            password = decodedUserInfo.substring(colon + 1)
            val hpColon = hostPort.lastIndexOf(':')
            if (hpColon <= 0) return Result.failure(IllegalArgumentException("Shadowsocks: неверный host:port"))
            host = hostPort.substring(0, hpColon).trim('[', ']')
            port = hostPort.substring(hpColon + 1).toIntOrNull() ?: -1
        } else {
            val decoded = decodeBase64Flexible(beforeQuery)
            val atIdx = decoded.lastIndexOf('@')
            if (atIdx <= 0) return Result.failure(IllegalArgumentException("Shadowsocks: некорректный Base64"))
            val left = decoded.substring(0, atIdx)
            val right = decoded.substring(atIdx + 1)
            val colon = left.indexOf(':')
            val hpColon = right.lastIndexOf(':')
            if (colon <= 0 || hpColon <= 0) return Result.failure(IllegalArgumentException("Shadowsocks: некорректный формат"))
            method = left.substring(0, colon).trim().lowercase(Locale.US)
            password = left.substring(colon + 1)
            host = right.substring(0, hpColon).trim('[', ']')
            port = right.substring(hpColon + 1).toIntOrNull() ?: -1
        }

        if (method !in allowedSsMethods) {
            return Result.failure(IllegalArgumentException("Shadowsocks: устаревший или неподдерживаемый шифр ($method)"))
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
        }
        return Result.success(ParsedVpnProfile("Shadowsocks", host, port, remark, outbound, false))
    }

    private fun applyTransport(outbound: JSONObject, transport: String, q: Map<String, String>, defaultHost: String) {
        when (transport) {
            "ws" -> {
                val path = q["path"]?.ifBlank { "/" } ?: "/"
                val wsHost = q["host"]?.ifBlank { defaultHost } ?: defaultHost
                outbound.put("transport", JSONObject().apply {
                    put("type", "ws")
                    put("path", path)
                    if (wsHost.isNotBlank()) put("headers", JSONObject().put("Host", wsHost))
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
            "grpc" -> {
                val svc = q["servicename"]?.ifBlank { "grpc" } ?: "grpc"
                outbound.put("transport", JSONObject().apply {
                    put("type", "grpc")
                    put("service_name", svc)
                })
            }
        }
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
