package com.nothingtube.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
    private val secureRandom = SecureRandom()
    private val portCursor = AtomicInteger(31_100 + (System.currentTimeMillis() % 4_000L).toInt())
    private val spawnedProcesses = ConcurrentHashMap.newKeySet<Process>()

    @Volatile private var process: Process? = null
    @Volatile private var activeConfigFile: File? = null
    @Volatile var activePort: Int = 0
        private set
    @Volatile var sessionUser: String = ""
        private set
    @Volatile var sessionPass: String = ""
        private set
    @Volatile var lastError: String? = null
        private set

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

    @Synchronized
    fun start(context: Context, rawKey: String, allowInsecureTls: Boolean): Int {
        val appCtx = context.applicationContext
        stop()
        lastError = null
        val bin = resolveBinary(appCtx) ?: run {
            lastError = "Модуль sing-box (libsingbox.so) недоступен в этой сборке"
            return 0
        }
        val profile = VpnKeyParser.parse(rawKey, allowInsecureTls).getOrElse {
            lastError = it.message ?: "Некорректный VPN-ключ"
            return 0
        }
        val port = allocateFreePort()
        if (port <= 0) {
            lastError = "Не удалось выделить локальный порт"
            return 0
        }
        val user = randomSecret(24)
        val pass = randomSecret(24)
        val cfgJson = VpnKeyParser.buildSingBoxConfig(profile, port, user, pass)
        val cfgFile = writePrivateConfig(appCtx, RUN_CONFIG_NAME, cfgJson) ?: run {
            lastError = "Ошибка записи конфига"
            return 0
        }
        val proc = launchSingBox(bin, cfgFile) ?: run {
            cfgFile.delete()
            return 0
        }
        if (!waitForSocksReady(proc, port, 3_200L)) {
            killProcess(proc)
            cfgFile.delete()
            lastError = "sing-box не смог запуститься (проверь формат ключа)"
            NetworkClient.log("sing-box: ошибка старта локального туннеля")
            return 0
        }
        process = proc
        activeConfigFile = cfgFile
        activePort = port
        sessionUser = user
        sessionPass = pass
        NetworkClient.log("VPN-ключ запущен (${profile.protocol}, :$port)")
        return port
    }

    @Synchronized
    fun stop() {
        val cur = process
        process = null
        activePort = 0
        sessionUser = ""
        sessionPass = ""
        if (cur != null) killProcess(cur)
        try { activeConfigFile?.delete() } catch (_: Throwable) {}
        activeConfigFile = null
        for (p in spawnedProcesses.toList()) {
            killProcess(p)
        }
    }

    suspend fun testVpnKey(context: Context, rawKey: String, allowInsecureTls: Boolean): String = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val bin = resolveBinary(appCtx)
            ?: return@withContext "Модуль VPN-ключей (libsingbox.so) недоступен в этой локальной сборке"
        val profile = VpnKeyParser.parse(rawKey, allowInsecureTls).getOrElse {
            return@withContext "Ошибка ключа: ${it.message ?: "неверный формат"}"
        }
        val testPort = allocateFreePort()
        if (testPort <= 0) return@withContext "Не удалось выделить порт для теста"
        val u = randomSecret(24)
        val pw = randomSecret(24)
        val cfgJson = VpnKeyParser.buildSingBoxConfig(profile, testPort, u, pw)
        val testCfg = writePrivateConfig(appCtx, "sb_test_${System.currentTimeMillis()}.json", cfgJson)
            ?: return@withContext "Ошибка подготовки тестового конфига"
        var testProc: Process? = null
        try {
            testProc = launchSingBox(bin, testCfg)
                ?: return@withContext "Не удалось запустить sing-box"
            if (!waitForSocksReady(testProc, testPort, 3_500L)) {
                return@withContext "Ядро sing-box не запустилось — проверь параметры ключа"
            }
            val (ytOk, ytMs) = CustomProxyEngine.probeHttpsOverTunnel(
                { h, p -> CustomProxyEngine.openSocks5Tunnel("127.0.0.1", testPort, u, pw, h, p, 8_000) },
                "www.youtube.com"
            )
            if (!ytOk) return@withContext "Туннель поднят, но YouTube не ответил"
            val (gvOk, gvMs) = try {
                CustomProxyEngine.probeHttpsOverTunnel(
                    { h, p -> CustomProxyEngine.openSocks5Tunnel("127.0.0.1", testPort, u, pw, h, p, 8_000) },
                    "manifest.googlevideo.com"
                )
            } catch (_: Throwable) {
                false to 0L
            }
            if (gvOk) "YouTube ${ytMs} мс • Видео OK (${gvMs} мс)" else "YouTube ${ytMs} мс • Видео ограничено"
        } catch (t: Throwable) {
            "Ошибка теста VPN: ${SecureStorage.redactSensitive(t.message ?: t.javaClass.simpleName).take(80)}"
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

    private fun launchSingBox(bin: File, configFile: File): Process? {
        return try {
            val proc = ProcessBuilder(bin.absolutePath, "run", "-c", configFile.absolutePath)
                .redirectErrorStream(true)
                .start()
            spawnedProcesses.add(proc)
            Thread({
                try {
                    BufferedReader(InputStreamReader(proc.inputStream)).use { br ->
                        while (br.readLine() != null) {
                            // Дренаж stdout/stderr без записи секретов в лог
                        }
                    }
                } catch (_: Throwable) {
                }
            }, "SingBox-Drain").apply {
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
