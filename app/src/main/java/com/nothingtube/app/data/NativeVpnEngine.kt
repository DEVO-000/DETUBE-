package com.nothingtube.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

object NativeVpnEngine {
    private const val CRED_ALPHABET = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
    private const val RUN_CONFIG_NAME = "sb_run.json"
    private const val MAX_SUB_BYTES = 512 * 1024
    private val secureRandom = SecureRandom()
    private val portCursor = AtomicInteger(31_100 + (System.currentTimeMillis() % 4_000L).toInt())
    private val spawnedProcesses = ConcurrentHashMap.newKeySet<Process>()
    private val recentLogs = ArrayDeque<String>()

    @Volatile private var process: Process? = null
    @Volatile private var activeConfigFile: File? = null
    @Volatile private var activeKeySnapshot: String = ""
    @Volatile private var activeInsecureSnapshot: Boolean = false
    @Volatile private var activeNodeIdxSnapshot: Int = -1
    @Volatile var activePort: Int = 0
        private set
    @Volatile var sessionUser: String = ""
        private set
    @Volatile var sessionPass: String = ""
        private set
    @Volatile var lastError: String? = null
        private set

    private val subHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .proxy(java.net.Proxy.NO_PROXY)
            .connectTimeout(9, TimeUnit.SECONDS)
            .readTimeout(14, TimeUnit.SECONDS)
            .callTimeout(18, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private fun sanitizeHeaderAscii(raw: String, fallback: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            val code = ch.code
            if (code in 0x20..0x7E) sb.append(ch)
        }
        return sb.toString().trim().take(64).ifBlank { fallback }
    }

    private fun buildHwidHeaders(context: Context): Map<String, String> {
        if (!CustomProxyEngine.sendHwidEnabled.value) return emptyMap()
        val hwid = sanitizeHeaderAscii(CustomProxyEngine.getEffectiveHwid(context), "0000000000000000")
        val osVer = sanitizeHeaderAscii(android.os.Build.VERSION.RELEASE.orEmpty(), "14")
        val model = sanitizeHeaderAscii("${android.os.Build.MANUFACTURER.orEmpty()} ${android.os.Build.MODEL.orEmpty()}", "Android")
        return mapOf(
            "x-hwid" to hwid,
            "x-device-os" to "Android",
            "x-ver-os" to osVer,
            "x-device-model" to model,
            "x-app-version" to "2.5.1"
        )
    }

    private fun buildSubRequest(context: Context, url: String, ua: String): Request {
        val rb = Request.Builder()
            .url(url)
            .header("User-Agent", ua)
            .header("Accept", "text/plain, application/json, */*")
            .get()
        for ((k, v) in buildHwidHeaders(context)) {
            rb.header(k, v)
        }
        return rb.build()
    }

    fun resolveBinary(context: Context): File? {
        return try {
            val dir = context.applicationContext.applicationInfo.nativeLibraryDir ?: return null
            val f = File(dir, "libsingbox.so")
            if (f.exists() && f.isFile && f.length() > 64_000L && f.canExecute()) f else null
        } catch (_: Throwable) {
            null
        }
    }

    fun isBinaryAvailable(context: Context): Boolean = resolveBinary(context) != null

    fun cleanupStaleConfig(context: Context) {
        try {
            val f = File(context.applicationContext.noBackupFilesDir, RUN_CONFIG_NAME)
            if (f.exists()) f.delete()
        } catch (_: Throwable) {
        }
    }

    fun getRunningPort(): Int {
        val cur = process
        return if (cur != null && cur.isAlive) activePort else 0
    }

    fun getRecentCoreLogs(): List<String> = synchronized(recentLogs) { recentLogs.toList() }

    private val ansiEscapeRegex = Regex("\u001B\\[[0-9;]*[a-zA-Z]")

    private fun stripAnsi(raw: String): String = ansiEscapeRegex.replace(raw, "").trim()

    private fun recordCoreLog(rawLine: String) {
        val clean = SecureStorage.redactSensitive(stripAnsi(rawLine)).take(180)
        if (clean.isBlank()) return
        synchronized(recentLogs) {
            recentLogs.addLast(clean)
            while (recentLogs.size > 20) recentLogs.removeFirst()
        }
    }

    private fun diagnoseCoreFailure(lines: List<String>): String {
        val cleanLines = lines.map { stripAnsi(it) }.filter { it.isNotBlank() }
        val joined = cleanLines.joinToString(" ").lowercase(java.util.Locale.US)
        return when {
            joined.contains("decode config") || joined.contains("unknown field") || joined.contains("parse") ->
                "Ошибка конфига ядра (несовместимый параметр ключа)"
            joined.contains("permission denied") ->
                "Отказ прав запуска ядра (выключи системный VPN или проверь режим)"
            joined.contains("x509") || joined.contains("certificate") || joined.contains("tls") ->
                "Отклонён TLS-сертификат сервера"
            joined.contains("timeout") || joined.contains("deadline") ->
                "Таймаут handshake — сервер не отвечает"
            joined.contains("bind") || joined.contains("address already in use") ->
                "Локальный порт занят — попробуй ещё раз"
            cleanLines.isNotEmpty() -> "Ядро sing-box: ${cleanLines.last().take(90)}"
            else -> "sing-box не смог запуститься — проверь формат ключа"
        }
    }

    fun openTunnel(targetHost: String, targetPort: Int, timeoutMs: Int = 8_000): Socket? {
        val p = getRunningPort()
        val u = sessionUser
        val pw = sessionPass
        if (p <= 0 || u.isEmpty() || pw.isEmpty()) return null
        return try {
            CustomProxyEngine.openSocks5Tunnel("127.0.0.1", p, u, pw, targetHost, targetPort, timeoutMs)
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun fetchSubscription(context: Context, rawUrl: String): Result<String> = withContext(Dispatchers.IO) {
        val url = CustomProxyEngine.unwrapSubscriptionInput(rawUrl)
        if (!url.startsWith("https://", ignoreCase = true)) {
            return@withContext Result.failure(IllegalArgumentException("Разрешены только https:// подписки"))
        }
        val uas = listOf("Happ/2.5.0/android", "v2rayNG/1.9.30", "HiddifyNext/2.5.7", "sing-box/1.12.14")
        var lastErr: Throwable? = null

        for (ua in uas) {
            val directBody = try {
                fetchSubWithClient(subHttpClient, context, url, ua)
            } catch (t: Throwable) {
                lastErr = t
                null
            }
            if (!directBody.isNullOrBlank() && !looksLikeHtml(directBody)) {
                return@withContext Result.success(directBody)
            }
            if (getRunningPort() > 0) {
                val vpnBody = try {
                    fetchSubViaActiveVpn(context, url, ua)
                } catch (t: Throwable) {
                    lastErr = t
                    null
                }
                if (!vpnBody.isNullOrBlank() && !looksLikeHtml(vpnBody)) {
                    return@withContext Result.success(vpnBody)
                }
            }
            if (!NothingDpiProxy.isVpnActive.value) {
                val dpiBody = try {
                    fetchSubViaByeDpi(context, url, ua)
                } catch (t: Throwable) {
                    lastErr = t
                    null
                }
                if (!dpiBody.isNullOrBlank() && !looksLikeHtml(dpiBody)) {
                    return@withContext Result.success(dpiBody)
                }
            }
        }
        Result.failure(IllegalStateException(lastErr?.message ?: "Сервер подписки вернул пустой ответ или HTML-страницу"))
    }

    private fun fetchSubViaActiveVpn(context: Context, url: String, ua: String): String {
        val port = getRunningPort()
        val u = sessionUser
        val pw = sessionPass
        if (port <= 0 || u.isEmpty() || pw.isEmpty()) throw IllegalStateException("Встроенный VPN не запущен")
        val (code, body) = Socks5TlsClient.executeOverTunnel(
            tunnelOpener = { h, p, t -> CustomProxyEngine.openSocks5Tunnel("127.0.0.1", port, u, pw, h, p, t) },
            method = "GET",
            url = url,
            accept = "text/plain, application/json, */*",
            userAgent = ua,
            maxResponseBytes = MAX_SUB_BYTES,
            extraHeaders = buildHwidHeaders(context)
        )
        if (code !in 200..299) throw IllegalStateException("HTTP $code (VPN)")
        return body.trimStart { it == '\uFEFF' || it.isWhitespace() }.trim()
    }

    private fun looksLikeHtml(raw: String): Boolean {
        val head = raw.trimStart { it == '\uFEFF' || it.isWhitespace() }.take(120).lowercase(java.util.Locale.US)
        return head.startsWith("<!doctype") || head.startsWith("<html") || head.startsWith("<head")
    }

    private fun fetchSubWithClient(client: OkHttpClient, context: Context, url: String, ua: String): String {
        val req = buildSubRequest(context, url, ua)
        client.newCall(req).execute().use { resp ->
            val ins = resp.body?.byteStream()
            if (!resp.isSuccessful) {
                val errText = try {
                    val rawErr = resp.body?.string().orEmpty().trim()
                    if (rawErr.isNotBlank() && !looksLikeHtml(rawErr)) SecureStorage.redactSensitive(rawErr).take(110) else ""
                } catch (_: Throwable) {
                    ""
                }
                val suffix = if (errText.isNotBlank()) ": $errText" else ""
                throw IllegalStateException("HTTP ${resp.code}$suffix")
            }
            if (ins == null) throw IllegalStateException("Пустой ответ")
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(8_192)
            var total = 0
            while (true) {
                val n = ins.read(buf)
                if (n <= 0) break
                total += n
                if (total > MAX_SUB_BYTES) throw IllegalStateException("Подписка превышает лимит 512 КБ")
                out.write(buf, 0, n)
            }
            return String(out.toByteArray(), Charsets.UTF_8).trimStart { it == '\uFEFF' || it.isWhitespace() }.trim()
        }
    }

    private fun fetchSubViaByeDpi(context: Context, url: String, ua: String): String {
        var port = NativeByeDpiEngine.getRunningPort()
        var startedTemp = false
        if (port <= 0 && NativeByeDpiEngine.isBinaryAvailable(context)) {
            val preset = AppSettings.getPresetForNetwork(NothingDpiProxy.currentNetType())
            port = NativeByeDpiEngine.hotSwap(context.applicationContext, preset)
            startedTemp = port > 0
        }
        if (port <= 0) throw IllegalStateException("ByeDPI недоступен для загрузки подписки")
        try {
            val socksClient = subHttpClient.newBuilder()
                .proxy(java.net.Proxy(java.net.Proxy.Type.SOCKS, InetSocketAddress("127.0.0.1", port)))
                .build()
            return try {
                fetchSubWithClient(socksClient, context, url, ua)
            } catch (_: Throwable) {
                val (code, body) = Socks5TlsClient.execute(
                    proxyPort = port,
                    method = "GET",
                    url = url,
                    accept = "text/plain, application/json, */*",
                    userAgent = ua,
                    maxResponseBytes = MAX_SUB_BYTES,
                    extraHeaders = buildHwidHeaders(context)
                )
                if (code !in 200..299) throw IllegalStateException("HTTP $code (ByeDPI)")
                body.trimStart { it == '\uFEFF' || it.isWhitespace() }.trim()
            }
        } finally {
            if (startedTemp && CustomProxyEngine.getSavedBypassMode() == "custom_vpn" && !CustomProxyEngine.hybridModeEnabled.value) {
                NativeByeDpiEngine.stop()
            }
        }
    }

    @Synchronized
    fun start(context: Context, rawKeyOrBundle: String, allowInsecureTls: Boolean, selectedIndex: Int = CustomProxyEngine.selectedVpnNodeIndex.value): Int {
        val appCtx = context.applicationContext
        val curProc = process
        if (curProc != null && curProc.isAlive && activePort > 0 &&
            activeKeySnapshot == rawKeyOrBundle &&
            activeInsecureSnapshot == allowInsecureTls &&
            activeNodeIdxSnapshot == selectedIndex
        ) {
            return activePort
        }
        val bin = resolveBinary(appCtx) ?: run {
            lastError = "Модуль sing-box (libsingbox.so) недоступен в этой сборке"
            return 0
        }
        val bundle = VpnKeyParser.parseBundle(rawKeyOrBundle, allowInsecureTls)
        if (bundle.profiles.isEmpty()) {
            lastError = bundle.firstError ?: "Некорректный VPN-ключ"
            return 0
        }
        stop()
        lastError = null
        synchronized(recentLogs) { recentLogs.clear() }
        val port = allocateFreePort()
        if (port <= 0) {
            lastError = "Не удалось выделить локальный порт"
            return 0
        }
        val user = randomSecret(24)
        val pass = randomSecret(24)
        val cfgJson = VpnKeyParser.buildSingBoxConfig(bundle.profiles, selectedIndex, port, user, pass)
        val cfgFile = writePrivateConfig(appCtx, RUN_CONFIG_NAME, cfgJson) ?: run {
            lastError = "Ошибка записи конфига"
            return 0
        }
        val errCapture = ArrayList<String>()
        val proc = launchSingBox(bin, cfgFile, errCapture) ?: run {
            cfgFile.delete()
            return 0
        }
        if (!waitForSocksReady(proc, port, 3_600L)) {
            killProcess(proc)
            cfgFile.delete()
            val diag = diagnoseCoreFailure(synchronized(errCapture) { errCapture.toList() })
            lastError = diag
            NetworkClient.log("sing-box: $diag")
            return 0
        }
        process = proc
        activeConfigFile = cfgFile
        activeKeySnapshot = rawKeyOrBundle
        activeInsecureSnapshot = allowInsecureTls
        activeNodeIdxSnapshot = selectedIndex
        activePort = port
        sessionUser = user
        sessionPass = pass
        val modeTag = if (bundle.profiles.size > 1 && selectedIndex !in bundle.profiles.indices) {
            "urltest (${bundle.profiles.size} узлов)"
        } else {
            val p = bundle.profiles.getOrElse(selectedIndex) { bundle.profiles.first() }
            p.protocol
        }
        NetworkClient.log("VPN запущен: $modeTag (:$port)")
        return port
    }

    @Synchronized
    fun stop() {
        val cur = process
        process = null
        activePort = 0
        activeKeySnapshot = ""
        sessionUser = ""
        sessionPass = ""
        if (cur != null) killProcess(cur)
        try { activeConfigFile?.delete() } catch (_: Throwable) {}
        activeConfigFile = null
        for (p in spawnedProcesses.toList()) {
            killProcess(p)
        }
    }

    suspend fun testVpnKey(context: Context, rawKeyOrBundle: String, allowInsecureTls: Boolean, selectedIndex: Int = CustomProxyEngine.selectedVpnNodeIndex.value): String = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val bin = resolveBinary(appCtx)
            ?: return@withContext "Модуль VPN-ключей (libsingbox.so) недоступен в этой локальной сборке"
        val unwrapped = CustomProxyEngine.unwrapSubscriptionInput(rawKeyOrBundle)
        val effectivePayload = if (VpnKeyParser.isSubscriptionUrl(unwrapped)) {
            fetchSubscription(appCtx, unwrapped).getOrElse { err ->
                return@withContext "Ошибка подписки: ${err.message ?: "нет ответа"}"
            }
        } else {
            unwrapped
        }
        val bundle = VpnKeyParser.parseBundle(effectivePayload, allowInsecureTls)
        if (bundle.profiles.isEmpty()) {
            return@withContext "Ошибка ключа: ${bundle.firstError ?: "неверный формат"}"
        }
        val testPort = allocateFreePort()
        if (testPort <= 0) return@withContext "Не удалось выделить порт для теста"
        val u = randomSecret(24)
        val pw = randomSecret(24)
        val cfgJson = VpnKeyParser.buildSingBoxConfig(bundle.profiles, selectedIndex, testPort, u, pw)
        val testCfg = writePrivateConfig(appCtx, "sb_test_${System.currentTimeMillis()}.json", cfgJson)
            ?: return@withContext "Ошибка подготовки тестового конфига"
        var testProc: Process? = null
        val errCapture = ArrayList<String>()
        try {
            testProc = launchSingBox(bin, testCfg, errCapture)
                ?: return@withContext "Не удалось запустить sing-box"
            if (!waitForSocksReady(testProc, testPort, 3_800L)) {
                return@withContext diagnoseCoreFailure(synchronized(errCapture) { errCapture.toList() })
            }
            val opener: (String, Int) -> Socket = { h, p ->
                CustomProxyEngine.openSocks5Tunnel("127.0.0.1", testPort, u, pw, h, p, 8_500)
            }
            val (ytOk, ytMs) = CustomProxyEngine.probeHttpsOverTunnel(opener, "www.youtube.com")
            if (!ytOk) return@withContext "Туннель поднят, но YouTube не ответил (${diagnoseCoreFailure(synchronized(errCapture) { errCapture.toList() })})"
            val (gvOk, gvMs) = try {
                CustomProxyEngine.probeHttpsOverTunnel(opener, "manifest.googlevideo.com")
            } catch (_: Throwable) {
                false to 0L
            }
            val banWarn = CustomProxyEngine.probeYouTubeIpBanOverTunnel(opener)
            when {
                banWarn != null -> banWarn
                gvOk -> "YouTube ${ytMs} мс • Видео OK (${gvMs} мс)"
                else -> "YouTube ${ytMs} мс • Видео ограничено"
            }
        } catch (t: Throwable) {
            "Ошибка теста VPN: ${SecureStorage.redactSensitive(t.message ?: t.javaClass.simpleName).take(85)}"
        } finally {
            if (testProc != null) killProcess(testProc)
            try { testCfg.delete() } catch (_: Throwable) {}
        }
    }

    private fun writePrivateConfig(context: Context, name: String, content: String): File? {
        return try {
            val f = File(context.noBackupFilesDir, name)
            if (f.exists()) f.delete()
            f.writeText(content, Charsets.UTF_8)
            f.setReadable(false, false)
            f.setReadable(true, true)
            f.setWritable(false, false)
            f.setWritable(true, true)
            f
        } catch (_: Throwable) {
            null
        }
    }

    private fun launchSingBox(bin: File, configFile: File, errCapture: MutableList<String>): Process? {
        return try {
            val workDir = configFile.parentFile
            val pb = ProcessBuilder(bin.absolutePath, "run", "-c", configFile.absolutePath)
                .redirectErrorStream(true)
            if (workDir != null && workDir.exists()) {
                pb.directory(workDir)
                val env = pb.environment()
                env["HOME"] = workDir.absolutePath
                env["TMPDIR"] = workDir.absolutePath
                env["XDG_CONFIG_HOME"] = workDir.absolutePath
                env["XDG_CACHE_HOME"] = workDir.absolutePath
            }
            val proc = pb.start()
            spawnedProcesses.add(proc)
            Thread({
                try {
                    BufferedReader(InputStreamReader(proc.inputStream)).use { br ->
                        while (true) {
                            val line = br.readLine() ?: break
                            val safe = SecureStorage.redactSensitive(stripAnsi(line)).take(180)
                            if (safe.isNotBlank()) {
                                recordCoreLog(safe)
                                synchronized(errCapture) {
                                    if (errCapture.size < 20) errCapture.add(safe)
                                }
                            }
                        }
                    }
                } catch (_: Throwable) {
                }
            }, "SingBox-Log").apply {
                isDaemon = true
                start()
            }
            proc
        } catch (t: Throwable) {
            lastError = "Не удалось запустить sing-box: ${t.javaClass.simpleName}"
            null
        }
    }

    private fun waitForSocksReady(proc: Process, port: Int, maxWaitMs: Long): Boolean {
        val deadline = System.currentTimeMillis() + maxWaitMs
        try { Thread.sleep(80L) } catch (_: InterruptedException) { return false }
        while (System.currentTimeMillis() < deadline) {
            if (!proc.isAlive) return false
            val ok = try {
                Socket().use { s ->
                    s.soTimeout = 250
                    s.connect(InetSocketAddress("127.0.0.1", port), 150)
                    val outs = s.getOutputStream()
                    val ins = s.getInputStream()
                    outs.write(byteArrayOf(0x05, 0x01, 0x02))
                    outs.flush()
                    ins.read() == 0x05 && ins.read() == 0x02
                }
            } catch (_: Throwable) {
                false
            }
            if (ok) return proc.isAlive
            try { Thread.sleep(60L) } catch (_: InterruptedException) { return false }
        }
        return false
    }

    @Synchronized
    private fun allocateFreePort(): Int {
        for (i in 0 until 60) {
            val cand = 31_100 + ((portCursor.getAndIncrement() and 0x7FFFFFFF) % 6_000)
            val free = try {
                ServerSocket().use { ss ->
                    ss.reuseAddress = false
                    ss.bind(InetSocketAddress("127.0.0.1", cand), 1)
                    true
                }
            } catch (_: Throwable) {
                false
            }
            if (free) return cand
        }
        return 0
    }

    private fun randomSecret(len: Int): String {
        val sb = StringBuilder(len)
        for (i in 0 until len) sb.append(CRED_ALPHABET[secureRandom.nextInt(CRED_ALPHABET.length)])
        return sb.toString()
    }

    private fun killProcess(proc: Process) {
        spawnedProcesses.remove(proc)
        try {
            proc.destroy()
            if (!proc.waitFor(200L, TimeUnit.MILLISECONDS)) proc.destroyForcibly()
        } catch (_: Throwable) {
            try { proc.destroyForcibly() } catch (_: Throwable) {}
        }
    }
}
