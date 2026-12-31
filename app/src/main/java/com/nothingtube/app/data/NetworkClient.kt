package com.nothingtube.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.Inet4Address
import java.net.InetAddress
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

object NetworkClient {
    const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    private val logBuffer = ArrayDeque<String>()
    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.US)
    private val totalRequests = AtomicLong(0L)
    private val failedRequests = AtomicLong(0L)
    private val totalLatencyMs = AtomicLong(0L)
    private val timedRequests = AtomicLong(0L)

    private val dnsResultCache = java.util.concurrent.ConcurrentHashMap<String, Pair<List<InetAddress>, Long>>()
    private const val DNS_CACHE_TTL_MS = 600_000L

    private fun matchesDomain(host: String, domain: String): Boolean {
        return host == domain || host.endsWith(".$domain")
    }

    private val ipv4FirstDns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val now = System.currentTimeMillis()
            val cached = dnsResultCache[hostname]
            if (cached != null && now - cached.second < DNS_CACHE_TTL_MS && cached.first.isNotEmpty()) {
                return cached.first
            }
            val addresses = try {
                Dns.SYSTEM.lookup(hostname)
            } catch (e: java.net.UnknownHostException) {
                val dohIp = NothingDpiProxy.resolveViaDohPublic(hostname)
                when {
                    dohIp != null -> listOf(dohIp)
                    cached != null && cached.first.isNotEmpty() -> cached.first
                    else -> throw e
                }
            }
            val v4 = addresses.filterIsInstance<Inet4Address>()
            val other = addresses.filter { it !is Inet4Address }
            val ordered = when (CustomProxyEngine.ipStrategy.value) {
                "ipv6" -> if (other.isNotEmpty()) other + v4 else addresses
                else -> if (v4.isNotEmpty()) v4 + other else addresses
            }
            if (ordered.isNotEmpty()) {
                if (dnsResultCache.size > 160) dnsResultCache.clear()
                dnsResultCache[hostname] = ordered to now
            }
            return ordered
        }
    }

    val okHttpClient: OkHttpClient by lazy {
        val dispatcher = Dispatcher().apply {
            maxRequests = 128
            maxRequestsPerHost = 36
        }
        OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .dns(ipv4FirstDns)
            .proxySelector(NothingDpiProxy.dynamicProxySelector)
            .connectionPool(ConnectionPool(48, 5, TimeUnit.MINUTES))
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(16, TimeUnit.SECONDS)
            .writeTimeout(14, TimeUnit.SECONDS)
            .callTimeout(22, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor { chain ->
                val original = chain.request()
                val isInternalProbe = original.header(DpiAutoReconnect.INTERNAL_PROBE_HEADER) != null
                val host = original.url.host.lowercase(Locale.US)
                val isYtHost = matchesDomain(host, "youtube.com") || matchesDomain(host, "youtubei.googleapis.com")
                val isBypassHost = isYtHost ||
                    matchesDomain(host, "ytimg.com") ||
                    matchesDomain(host, "ggpht.com") ||
                    matchesDomain(host, "googlevideo.com")
                val rb = original.newBuilder()
                if (isInternalProbe) rb.removeHeader(DpiAutoReconnect.INTERNAL_PROBE_HEADER)
                if (original.header("User-Agent") == null) {
                    rb.header("User-Agent", USER_AGENT)
                }
                if (isYtHost) {
                    rb.header("Accept-Language", "ru-RU,ru;q=0.9")
                    val reg = AppSettings.contentRegion.value.trim().uppercase(Locale.US)
                        .takeIf { it.length == 2 && it.all { ch -> ch in 'A'..'Z' } } ?: "RU"
                    val curCookie = original.header("Cookie")
                    if (curCookie.isNullOrBlank()) {
                        rb.header("Cookie", "PREF=hl=ru&gl=$reg&f6=400")
                    } else if (!curCookie.contains("PREF=", ignoreCase = true)) {
                        rb.header("Cookie", "$curCookie; PREF=hl=ru&gl=$reg&f6=400")
                    }
                }
                val req = rb.build()
                totalRequests.incrementAndGet()
                val started = System.nanoTime()
                try {
                    val resp = chain.proceed(req)
                    val ms = (System.nanoTime() - started) / 1_000_000L
                    totalLatencyMs.addAndGet(ms)
                    timedRequests.incrementAndGet()
                    if (isYtHost && YouTubeAuthManager.isLoggedIn()) {
                        val setCookies = resp.headers("Set-Cookie")
                        if (setCookies.isNotEmpty()) {
                            YouTubeAuthManager.mergeResponseCookies(setCookies)
                        }
                    }
                    if (resp.isSuccessful && !isInternalProbe && isBypassHost) {
                        DpiAutoReconnect.onYouTubeSuccess()
                    } else if (!resp.isSuccessful && resp.code != 404) {
                        failedRequests.incrementAndGet()
                    }
                    resp
                } catch (t: Throwable) {
                    val isCanceled = chain.call().isCanceled() ||
                        (t is java.io.IOException && t.message?.contains("canceled", ignoreCase = true) == true)
                    if (isCanceled) throw t
                    val reqPath = req.url.encodedPath
                    val isSafeYoutubeiPost = req.method.equals("POST", ignoreCase = true) &&
                        req.body?.isOneShot() == false &&
                        (reqPath.startsWith("/youtubei/v1/player") ||
                            reqPath.startsWith("/youtubei/v1/browse") ||
                            reqPath.startsWith("/youtubei/v1/next") ||
                            reqPath.startsWith("/youtubei/v1/search") ||
                            reqPath.startsWith("/youtubei/v1/reel/"))
                    val canRetryNet = !isInternalProbe &&
                        isBypassHost &&
                        !chain.call().isCanceled() &&
                        NothingDpiProxy.isByeDpiOnlyActive() &&
                        (req.method.equals("GET", ignoreCase = true) || isSafeYoutubeiPost) &&
                        (t is javax.net.ssl.SSLException || t is java.net.SocketException || t is java.io.EOFException || t is java.net.SocketTimeoutException)
                    if (canRetryNet) {
                        try {
                            val retryResp = chain.proceed(req)
                            val ms = (System.nanoTime() - started) / 1_000_000L
                            totalLatencyMs.addAndGet(ms)
                            timedRequests.incrementAndGet()
                            if (retryResp.isSuccessful) DpiAutoReconnect.onYouTubeSuccess()
                            return@addInterceptor retryResp
                        } catch (t2: Throwable) {
                            failedRequests.incrementAndGet()
                            DpiAutoReconnect.onYouTubeNetworkFailure(t2)
                            throw t2
                        }
                    }
                    failedRequests.incrementAndGet()
                    if (!isInternalProbe && isBypassHost) {
                        DpiAutoReconnect.onYouTubeNetworkFailure(t)
                    }
                    throw t
                }
            }
            .build()
    }

    val streamingHttpClient: OkHttpClient by lazy {
        val streamDispatcher = Dispatcher().apply {
            maxRequests = 48
            maxRequestsPerHost = 20
        }
        okHttpClient.newBuilder()
            .dispatcher(streamDispatcher)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(24, TimeUnit.SECONDS)
            .callTimeout(0, TimeUnit.SECONDS)
            .build()
    }

    val probeHttpClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(9, TimeUnit.SECONDS)
            .callTimeout(11, TimeUnit.SECONDS)
            .build()
    }

    fun log(message: String) {
        val safe = SecureStorage.redactSensitive(message).take(500)
        val ts = Instant.now().atZone(ZoneId.systemDefault()).format(timeFormatter)
        synchronized(logBuffer) {
            logBuffer.addFirst("[$ts] $safe")
            while (logBuffer.size > 150) {
                logBuffer.removeLast()
            }
        }
    }

    fun getLogs(): List<String> = synchronized(logBuffer) { logBuffer.toList() }

    fun clearLogs() {
        synchronized(logBuffer) { logBuffer.clear() }
    }

    fun getNetStats(): Triple<Long, Long, Long> {
        val tot = totalRequests.get()
        val err = failedRequests.get()
        val cnt = timedRequests.get()
        val avg = if (cnt > 0L) totalLatencyMs.get() / cnt else 0L
        return Triple(tot, err, avg)
    }

    fun getPoolStats(): Pair<Int, Int> {
        return try {
            val p = okHttpClient.connectionPool
            p.connectionCount() to p.idleConnectionCount()
        } catch (_: Throwable) {
            0 to 0
        }
    }

    @Volatile private var prewarmStarted = false
    @Volatile private var lastPrewarmMs = 0L

    fun evictAllConnections(prewarm: Boolean = true) {
        dnsResultCache.clear()
        try {
            okHttpClient.connectionPool.evictAll()
        } catch (_: Throwable) {
        }
        try {
            probeHttpClient.connectionPool.evictAll()
        } catch (_: Throwable) {
        }
        try {
            streamingHttpClient.connectionPool.evictAll()
        } catch (_: Throwable) {
        }
        if (prewarm) {
            prewarmStarted = false
            prewarmConnectionsAsync()
        }
    }

    suspend fun executeCancellable(client: OkHttpClient, request: Request): okhttp3.Response =
        kotlinx.coroutines.suspendCancellableCoroutine { cont ->
            val call = client.newCall(request)
            cont.invokeOnCancellation {
                try {
                    call.cancel()
                } catch (_: Throwable) {
                }
            }
            call.enqueue(object : okhttp3.Callback {
                override fun onFailure(call: okhttp3.Call, e: java.io.IOException) {
                    if (cont.isActive) {
                        cont.resumeWith(Result.failure(e))
                    }
                }

                override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                    if (cont.isActive) {
                        try {
                            cont.resumeWith(Result.success(response))
                        } catch (_: Throwable) {
                            try {
                                response.close()
                            } catch (_: Throwable) {
                            }
                        }
                    } else {
                        try {
                            response.close()
                        } catch (_: Throwable) {
                        }
                    }
                }
            })
        }

    fun prewarmConnectionsAsync() {
        val now = System.currentTimeMillis()
        if (prewarmStarted && now - lastPrewarmMs < 15_000L) return
        if (now - lastPrewarmMs < 1_500L) return
        prewarmStarted = true
        lastPrewarmMs = now
        val targets = listOf(
            "https://www.youtube.com/generate_204",
            "https://youtubei.googleapis.com/generate_204",
            "https://i.ytimg.com/generate_204",
            "https://manifest.googlevideo.com/generate_204"
        )
        targets.forEach { target ->
            try {
                okHttpClient.dispatcher.executorService.execute {
                    try {
                        val req = Request.Builder()
                            .url(target)
                            .header("User-Agent", USER_AGENT)
                            .header(DpiAutoReconnect.INTERNAL_PROBE_HEADER, "1")
                            .get()
                            .build()
                        okHttpClient.newCall(req).execute().close()
                    } catch (_: Throwable) {
                    }
                }
            } catch (_: Throwable) {
            }
        }
    }

    suspend fun runDiagnostics(): List<String> = withContext(Dispatchers.IO) {
        val targets = listOf(
            "youtube.com" to "https://www.youtube.com/generate_204",
            "youtubei API" to "https://youtubei.googleapis.com/generate_204",
            "обложки ytimg" to "https://i.ytimg.com/generate_204",
            "SponsorBlock" to "https://sponsor.ajay.app/api/status"
        )
        coroutineScope {
            targets.map { (label, url) ->
                async {
                    val start = System.currentTimeMillis()
                    try {
                        val req = Request.Builder().url(url).get().build()
                        okHttpClient.newCall(req).execute().use { resp ->
                            val ms = System.currentTimeMillis() - start
                            val line = "$label: OK (${resp.code}, ${ms} мс)"
                            log(line)
                            line
                        }
                    } catch (t: Throwable) {
                        val ms = System.currentTimeMillis() - start
                        val reason = t.javaClass.simpleName + ": " + (t.message ?: "нет ответа")
                        val line = "$label: ОШИБКА (${ms} мс) — $reason"
                        log(line)
                        line
                    }
                }
            }.awaitAll()
        }
    }
}
