package com.nothingtube.app.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.Inet4Address
import java.net.InetAddress
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.TimeUnit

data class ReleaseDownloadStat(
    val tagName: String,
    val downloads: Long,
    val publishedAt: String
)

data class ClientAudienceStats(
    val totalDownloads: Long = 0L,
    val latestTag: String = "",
    val latestDownloads: Long = 0L,
    val releasesCount: Int = 0,
    val stars: Int = 0,
    val forks: Int = 0,
    val recentReleases: List<ReleaseDownloadStat> = emptyList(),
    val fetchedAtMs: Long = 0L
)

data class UpdateReleaseInfo(
    val tagName: String,
    val title: String,
    val changelog: String,
    val apkUrl: String?,
    val apkName: String?,
    val apkSizeBytes: Long,
    val htmlUrl: String,
    val publishedAt: String,
    val isPrerelease: Boolean = false
)

data class UpdaterUiState(
    val isChecking: Boolean = false,
    val availableRelease: UpdateReleaseInfo? = null,
    val showDialog: Boolean = false,
    val isDownloading: Boolean = false,
    val downloadProgress: Float = 0f,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val downloadedApkPath: String? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val needsInstallPermission: Boolean = false
)

object AppUpdater {
    // Канал обновлений DETUBE+ (публичный репозиторий GitHub Releases — бесплатно, без токена в приложении).
    private const val REPO_OWNER = "DEVO-000"
    private const val REPO_NAME = "DETUBE-"
    private const val RELEASES_API_URL = "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases?per_page=60"
    private const val PREFS_NAME = "nothingtube_updater_v1"
    private const val KEY_LAST_CHECK_MS = "last_check_ms"
    private const val KEY_SKIPPED_TAG = "skipped_tag"
    private const val KEY_NOTIFIED_TAG = "notified_tag"
    private const val AUTO_CHECK_INTERVAL_MS = 30L * 60L * 1000L
    private const val NOTIF_CHANNEL_ID = "detube_updates"
    private const val BETA_CHECK_INTERVAL_MS = 30L * 60L * 1000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var activeCall: Call? = null
    @Volatile private var downloadJob: Job? = null

    private val ipv4FirstDns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val all = try {
                Dns.SYSTEM.lookup(hostname)
            } catch (e: java.net.UnknownHostException) {
                val dohIp = NothingDpiProxy.resolveViaDohPublic(hostname)
                if (dohIp != null) listOf(dohIp) else throw e
            }
            val v4 = all.filterIsInstance<Inet4Address>()
            val other = all.filter { it !is Inet4Address }
            return if (v4.isNotEmpty()) v4 + other else all
        }
    }

    private val directApiClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(ipv4FirstDns)
            .connectTimeout(9, TimeUnit.SECONDS)
            .readTimeout(16, TimeUnit.SECONDS)
            .writeTimeout(12, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    private val updaterApiClient: OkHttpClient by lazy {
        NetworkClient.okHttpClient.newBuilder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    private fun executeApiRequest(req: Request): okhttp3.Response {
        return try {
            directApiClient.newCall(req).execute()
        } catch (directErr: Throwable) {
            if (NothingDpiProxy.isVpnActive.value) throw directErr
            try {
                updaterApiClient.newCall(req).execute()
            } catch (_: Throwable) {
                throw directErr
            }
        }
    }

    private val updaterDownloadClient: OkHttpClient by lazy {
        NetworkClient.streamingHttpClient.newBuilder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(35, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .callTimeout(0, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    private val _state = MutableStateFlow(UpdaterUiState())
    val state: StateFlow<UpdaterUiState> = _state.asStateFlow()

    fun getCurrentVersionName(context: Context): String {
        return try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "2.1.0"
        } catch (_: Throwable) {
            "2.1.0"
        }
    }

    fun openUpdateDialog() {
        if (_state.value.availableRelease != null) {
            _state.value = _state.value.copy(showDialog = true, errorMessage = null)
        }
    }

    fun dismissDialog() {
        _state.value = _state.value.copy(showDialog = false, needsInstallPermission = false)
    }

    fun cleanupOldApks(context: Context) {
        val appCtx = context.applicationContext
        scope.launch {
            try {
                val currentVer = getCurrentVersionName(appCtx)
                val dir = File(appCtx.cacheDir, "updates")
                if (!dir.exists() || !dir.isDirectory) return@launch
                dir.listFiles()?.forEach { f ->
                    if (!f.isFile) return@forEach
                    if (f.name.endsWith(".part") && !_state.value.isDownloading) {
                        f.delete()
                    } else if (f.name.startsWith("DETUBE_") && f.name.endsWith(".apk")) {
                        val tag = f.name.removePrefix("DETUBE_TV_").removePrefix("DETUBE_").removeSuffix(".apk")
                        if (compareVersions(tag, currentVer) <= 0) {
                            f.delete()
                        }
                    }
                }
            } catch (_: Throwable) {
            }
        }
    }

    fun onAppResumed(context: Context) {
        val st = _state.value
        if (st.needsInstallPermission && !st.downloadedApkPath.isNullOrBlank()) {
            try {
                if (context.packageManager.canRequestPackageInstalls()) {
                    installDownloadedApk(context)
                }
            } catch (_: Throwable) {
            }
        }
        // При возвращении в приложение тоже проверяем (не чаще раза в 30 минут — см. checkForUpdates).
        if (!st.isDownloading && !st.isChecking && st.availableRelease == null) {
            checkForUpdates(context, manual = false)
        }
    }

    /** Системное уведомление «Доступна новая версия» (один раз на каждый тег). */
    private fun notifyUpdateAvailable(context: Context, release: UpdateReleaseInfo) {
        try {
            val appCtx = context.applicationContext
            val sp = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (sp.getString(KEY_NOTIFIED_TAG, null) == release.tagName) return
            sp.edit().putString(KEY_NOTIFIED_TAG, release.tagName).apply()
            if (android.os.Build.VERSION.SDK_INT >= 33 &&
                appCtx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                return
            }
            val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager ?: return
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                val channel = android.app.NotificationChannel(
                    NOTIF_CHANNEL_ID,
                    "Обновления DETUBE+",
                    android.app.NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Новые версии DETUBE+"
                }
                nm.createNotificationChannel(channel)
            }
            val smallIcon = appCtx.applicationInfo.icon
            val openIntent = appCtx.packageManager.getLaunchIntentForPackage(appCtx.packageName)
            val pending = if (openIntent != null) {
                android.app.PendingIntent.getActivity(
                    appCtx, 1001, openIntent,
                    android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
                )
            } else null
            val nb = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                android.app.Notification.Builder(appCtx, NOTIF_CHANNEL_ID)
            } else {
                @Suppress("DEPRECATION")
                android.app.Notification.Builder(appCtx)
            }
                .setSmallIcon(smallIcon)
                .setContentTitle("Доступна DETUBE+ ${release.tagName.removePrefix("v")}")
                .setContentText("Нажмите, чтобы обновить")
                .setAutoCancel(true)
                .setContentIntent(pending)
            nm.notify(1001, nb.build())
        } catch (_: Throwable) {
        }
    }

    fun skipCurrentRelease(context: Context) {
        val tag = _state.value.availableRelease?.tagName ?: return
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SKIPPED_TAG, tag)
            .apply()
        _state.value = _state.value.copy(showDialog = false)
    }

    fun clearSkippedRelease(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_SKIPPED_TAG)
            .remove(KEY_LAST_CHECK_MS)
            .remove(KEY_NOTIFIED_TAG)
            .apply()
        NetworkClient.log("Пропуск обновлений сброшен")
    }

    fun onBetaChannelToggled(context: Context, enabled: Boolean) {
        clearSkippedRelease(context)
        if (!enabled && _state.value.availableRelease?.isPrerelease == true) {
            _state.value = _state.value.copy(availableRelease = null, showDialog = false, statusMessage = null)
        }
        checkForUpdates(context, manual = enabled)
    }

    fun isBetaTag(tag: String): Boolean {
        val low = tag.trim().lowercase(Locale.US)
        return low.contains("-beta") ||
            low.contains("-test") ||
            low.contains("-rc") ||
            low.contains("-alpha") ||
            low.contains("-dev") ||
            Regex("\\d+[a-z]$").containsMatchIn(low)
    }

    fun cancelDownload() {
        try {
            activeCall?.cancel()
        } catch (_: Throwable) {
        }
        activeCall = null
        downloadJob?.cancel()
        downloadJob = null
        _state.value = _state.value.copy(
            isDownloading = false,
            downloadProgress = 0f,
            downloadedBytes = 0L,
            statusMessage = "Загрузка отменена"
        )
    }

    fun checkForUpdates(context: Context, manual: Boolean) {
        if (_state.value.isDownloading) {
            if (manual) openUpdateDialog()
            return
        }
        if (_state.value.isChecking) {
            if (manual) com.nothingtube.app.ui.components.GlassToastManager.show("Проверка обновлений уже идёт...")
            return
        }
        val appCtx = context.applicationContext
        val sp = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val currentVerPre = getCurrentVersionName(appCtx)
        val betaAllowedPre = DevModeManager.isBetaAccessAllowed() || isBetaTag(currentVerPre)
        val includeBetaPre = betaAllowedPre && (DevModeManager.isUserInBetaWhitelist() || AppSettings.betaUpdatesEnabled.value || DevModeManager.betaChannelEnabled.value || isBetaTag(currentVerPre))
        val intervalMs = if (includeBetaPre) BETA_CHECK_INTERVAL_MS else AUTO_CHECK_INTERVAL_MS
        if (!manual) {
            val last = sp.getLong(KEY_LAST_CHECK_MS, 0L)
            if (now - last < intervalMs && _state.value.availableRelease == null) {
                return
            }
        } else {
            sp.edit().remove(KEY_SKIPPED_TAG).apply()
            com.nothingtube.app.ui.components.GlassToastManager.show("Проверяю обновления...")
        }

        _state.value = _state.value.copy(
            isChecking = true,
            errorMessage = null,
            statusMessage = if (manual) "Проверка обновлений на GitHub..." else _state.value.statusMessage
        )

        scope.launch {
            try {
                DevModeManager.syncUserAclBlocking()
                val currentVer = getCurrentVersionName(appCtx)
                val betaAllowed = DevModeManager.isBetaAccessAllowed() || isBetaTag(currentVer)
                val includeBeta = betaAllowed && (DevModeManager.isUserInBetaWhitelist() || AppSettings.betaUpdatesEnabled.value || DevModeManager.betaChannelEnabled.value || isBetaTag(currentVer))
                val release = fetchLatestRelease(includeBeta)
                if (release != null) {
                    sp.edit().putLong(KEY_LAST_CHECK_MS, System.currentTimeMillis()).apply()
                }

                if (release == null) {
                    NetworkClient.log("OTA: опубликованных релизов не найдено (beta=$includeBeta)")
                    _state.value = _state.value.copy(
                        isChecking = false,
                        availableRelease = null,
                        statusMessage = if (manual) "На GitHub нет опубликованных релизов" else null
                    )
                    if (manual) com.nothingtube.app.ui.components.GlassToastManager.show("Новых релизов не найдено")
                    return@launch
                }

                val cmp = compareVersions(release.tagName, currentVer)
                NetworkClient.log("OTA: канал=${if (includeBeta) "BETA" else "STABLE"}, текущая=v$currentVer, GitHub=${release.tagName}, cmp=$cmp")
                if (cmp > 0) {
                    val skippedTag = sp.getString(KEY_SKIPPED_TAG, null)
                    val cachedApk = findCachedApk(appCtx, release.tagName)
                    val shouldOpen = manual || skippedTag != release.tagName
                    _state.value = _state.value.copy(
                        isChecking = false,
                        availableRelease = release,
                        showDialog = shouldOpen,
                        downloadedApkPath = cachedApk?.absolutePath,
                        statusMessage = "Доступна ${release.tagName}",
                        errorMessage = null
                    )
                    notifyUpdateAvailable(appCtx, release)
                    if (manual) com.nothingtube.app.ui.components.GlassToastManager.show("Доступна ${release.tagName}")
                } else {
                    _state.value = _state.value.copy(
                        isChecking = false,
                        availableRelease = null,
                        showDialog = false,
                        statusMessage = if (manual) "Актуально (GitHub: ${release.tagName})" else null,
                        errorMessage = null
                    )
                    if (manual) com.nothingtube.app.ui.components.GlassToastManager.show("Установлена последняя версия (${release.tagName})")
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                NetworkClient.log("Проверка обновлений: ${t.javaClass.simpleName}: ${t.message}")
                val msg = "Ошибка проверки: ${t.message ?: t.javaClass.simpleName}"
                _state.value = _state.value.copy(
                    isChecking = false,
                    errorMessage = if (manual) msg else null,
                    statusMessage = if (manual) null else _state.value.statusMessage
                )
                if (manual) com.nothingtube.app.ui.components.GlassToastManager.show(msg, isError = true)
            }
        }
    }

    fun startDownloadAndInstall(context: Context) {
        val release = _state.value.availableRelease ?: return
        val apkUrl = release.apkUrl
        if (apkUrl.isNullOrBlank() || !isTrustedApkUrl(apkUrl)) {
            openReleasePage(context, release.htmlUrl)
            return
        }
        if (_state.value.isDownloading) return

        val appCtx = context.applicationContext
        val existing = findCachedApk(appCtx, release.tagName)
        if (existing != null && (release.apkSizeBytes <= 0L || existing.length() == release.apkSizeBytes)) {
            _state.value = _state.value.copy(downloadedApkPath = existing.absolutePath)
            triggerInstall(context, existing)
            return
        }

        _state.value = _state.value.copy(
            isDownloading = true,
            downloadProgress = 0f,
            downloadedBytes = 0L,
            totalBytes = release.apkSizeBytes,
            errorMessage = null,
            needsInstallPermission = false,
            statusMessage = "Скачивание ${release.tagName}..."
        )

        downloadJob = scope.launch {
            val dir = File(appCtx.cacheDir, "updates").apply { if (!exists()) mkdirs() }
            dir.listFiles()?.forEach { old ->
                if (old.isFile) old.delete()
            }
            val safeTag = release.tagName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val prefix = if (com.nothingtube.app.BuildConfig.IS_TV_BUILD) "DETUBE_TV_" else "DETUBE_"
            val partFile = File(dir, "${prefix}$safeTag.apk.part")
            val finalFile = File(dir, "${prefix}$safeTag.apk")

            try {
                var lastErr: Throwable? = null
                var completed = false
                for (attempt in 1..3) {
                    try {
                        var existingBytes = if (partFile.exists()) partFile.length() else 0L
                        val rb = Request.Builder()
                            .url(apkUrl)
                            .header("User-Agent", NetworkClient.USER_AGENT)
                            .header("Accept", "application/octet-stream, */*")
                            .get()
                        if (existingBytes > 0L) {
                            rb.header("Range", "bytes=$existingBytes-")
                        }
                        val call = updaterDownloadClient.newCall(rb.build())
                        activeCall = call

                        call.execute().use { resp ->
                            if (resp.code == 416) {
                                partFile.delete()
                                throw IllegalStateException("Повтор с начала (HTTP 416)")
                            }
                            if (!resp.isSuccessful) {
                                throw IllegalStateException("HTTP ${resp.code}")
                            }
                            val body = resp.body ?: throw IllegalStateException("Пустой ответ сервера")
                            val isPartial = resp.code == 206 && existingBytes > 0L
                            if (!isPartial) {
                                existingBytes = 0L
                            }
                            val cRangeTotal = resp.header("Content-Range")?.substringAfterLast('/')?.trim()?.toLongOrNull()
                            val contentLen = body.contentLength()
                            val total = when {
                                cRangeTotal != null && cRangeTotal > 0L -> cRangeTotal
                                isPartial && contentLen > 0L -> existingBytes + contentLen
                                contentLen > 0L -> contentLen
                                else -> release.apkSizeBytes
                            }
                            val buf = ByteArray(64 * 1024)
                            var done = existingBytes
                            var lastEmitMs = 0L

                            body.byteStream().use { input ->
                                FileOutputStream(partFile, isPartial).use { output ->
                                    while (true) {
                                        val n = input.read(buf)
                                        if (n <= 0) break
                                        output.write(buf, 0, n)
                                        done += n
                                        val now = System.currentTimeMillis()
                                        if (now - lastEmitMs >= 100L || (total > 0L && done >= total)) {
                                            lastEmitMs = now
                                            val prog = if (total > 0L) (done.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                                            _state.value = _state.value.copy(
                                                downloadProgress = prog,
                                                downloadedBytes = done,
                                                totalBytes = total
                                            )
                                        }
                                    }
                                    output.flush()
                                }
                            }
                            if (total > 0L && done < total) {
                                throw IllegalStateException("Загрузка оборвалась (${done / 1024} / ${total / 1024} КБ)")
                            }
                        }
                        completed = true
                        break
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (t: Throwable) {
                        lastErr = t
                        activeCall = null
                        NetworkClient.log("OTA попытка $attempt/3 сбой: ${t.message ?: t.javaClass.simpleName}")
                        if (attempt < 3) {
                            _state.value = _state.value.copy(statusMessage = "Докачка ${release.tagName} (попытка ${attempt + 1}/3)...")
                            delay(900L)
                        }
                    }
                }
                activeCall = null
                if (!completed) {
                    throw (lastErr ?: IllegalStateException("Не удалось скачать файл"))
                }
                if (partFile.length() < 100_000L) {
                    partFile.delete()
                    throw IllegalStateException("Файл обновления повреждён")
                }
                if (!partFile.renameTo(finalFile)) {
                    partFile.copyTo(finalFile, overwrite = true)
                    partFile.delete()
                }
                _state.value = _state.value.copy(
                    isDownloading = false,
                    downloadProgress = 1f,
                    downloadedApkPath = finalFile.absolutePath,
                    statusMessage = "Обновление скачано"
                )
                NetworkClient.log("APK обновления скачан: ${finalFile.name}")
                withContext(Dispatchers.Main) {
                    triggerInstall(appCtx, finalFile)
                }
            } catch (ce: CancellationException) {
                partFile.delete()
                throw ce
            } catch (t: Throwable) {
                partFile.delete()
                activeCall = null
                NetworkClient.log("Ошибка скачивания обновления: ${t.message}")
                _state.value = _state.value.copy(
                    isDownloading = false,
                    errorMessage = "Ошибка загрузки: ${t.message ?: t.javaClass.simpleName}"
                )
            }
        }
    }

    fun installDownloadedApk(context: Context) {
        val path = _state.value.downloadedApkPath ?: return
        val file = File(path)
        if (file.exists()) {
            triggerInstall(context, file)
        } else {
            _state.value = _state.value.copy(downloadedApkPath = null)
            startDownloadAndInstall(context)
        }
    }

    fun openReleasePage(context: Context, url: String) {
        val safeUrl = if (url.startsWith("https://github.com/$REPO_OWNER/$REPO_NAME/", ignoreCase = true)) {
            url
        } else {
            "https://github.com/$REPO_OWNER/$REPO_NAME/releases"
        }
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Throwable) {
        }
    }

    private fun queryArchiveInfo(pm: PackageManager, apkPath: String, flags: Long): android.content.pm.PackageInfo? {
        return try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(apkPath, PackageManager.PackageInfoFlags.of(flags))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(apkPath, flags.toInt())
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun queryInstalledInfo(pm: PackageManager, pkgName: String, flags: Long): android.content.pm.PackageInfo? {
        return try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(pkgName, PackageManager.PackageInfoFlags.of(flags))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(pkgName, flags.toInt())
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun triggerInstall(context: Context, apkFile: File) {
        try {
            val pm = context.packageManager
            @Suppress("DEPRECATION")
            val legacyFlag = PackageManager.GET_SIGNATURES.toLong()
            val modernFlag = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                PackageManager.GET_SIGNING_CERTIFICATES.toLong()
            } else {
                legacyFlag
            }
            val pkgInfoModern = queryArchiveInfo(pm, apkFile.absolutePath, modernFlag)
            val pkgInfoLegacy = if (modernFlag != legacyFlag) queryArchiveInfo(pm, apkFile.absolutePath, legacyFlag) else null
            val pkgInfo = pkgInfoModern ?: pkgInfoLegacy ?: queryArchiveInfo(pm, apkFile.absolutePath, 0L)

            val curInfoModern = queryInstalledInfo(pm, context.packageName, modernFlag)
            val curInfoLegacy = if (modernFlag != legacyFlag) queryInstalledInfo(pm, context.packageName, legacyFlag) else null
            val curInfo = curInfoModern ?: curInfoLegacy ?: queryInstalledInfo(pm, context.packageName, 0L)

            if (pkgInfo == null || curInfo == null) {
                apkFile.delete()
                _state.value = _state.value.copy(
                    downloadedApkPath = null,
                    errorMessage = "Скачанный файл APK повреждён — попробуй загрузить ещё раз"
                )
                return
            }
            if (pkgInfo.packageName != context.packageName) {
                apkFile.delete()
                _state.value = _state.value.copy(
                    downloadedApkPath = null,
                    errorMessage = "Скачан APK другой версии (${pkgInfo.packageName}), установка отменена"
                )
                return
            }
            val apkDigests = LinkedHashSet<String>().apply {
                pkgInfoModern?.let { addAll(extractSigningDigests(it)) }
                pkgInfoLegacy?.let { addAll(extractSigningDigests(it)) }
            }
            val curDigests = LinkedHashSet<String>().apply {
                curInfoModern?.let { addAll(extractSigningDigests(it)) }
                curInfoLegacy?.let { addAll(extractSigningDigests(it)) }
            }
            if (apkDigests.isNotEmpty() && curDigests.isNotEmpty() && apkDigests.intersect(curDigests).isEmpty()) {
                apkFile.delete()
                _state.value = _state.value.copy(
                    downloadedApkPath = null,
                    errorMessage = "Подпись новой сборки отличается от установленной. Сохрани «Бэкап JSON», удали старую версию и установи APK с GitHub."
                )
                return
            }
            if (apkDigests.isEmpty() || curDigests.isEmpty()) {
                NetworkClient.log("OTA: прошивка не отдала подпись архива — проверку выполнит системный установщик Android")
            }
            val apkCode = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) pkgInfo.longVersionCode else @Suppress("DEPRECATION") pkgInfo.versionCode.toLong()
            val curCode = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) curInfo.longVersionCode else @Suppress("DEPRECATION") curInfo.versionCode.toLong()
            if (apkCode < curCode) {
                apkFile.delete()
                _state.value = _state.value.copy(
                    downloadedApkPath = null,
                    errorMessage = "Установлена более новая сборка (code $curCode > $apkCode)"
                )
                return
            }
            if (!context.packageManager.canRequestPackageInstalls()) {
                _state.value = _state.value.copy(
                    needsInstallPermission = true,
                    statusMessage = "Разреши установку для DETUBE+ и вернись обратно"
                )
                val permIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(permIntent)
                return
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            _state.value = _state.value.copy(needsInstallPermission = false)
            context.startActivity(installIntent)
        } catch (t: Throwable) {
            _state.value = _state.value.copy(
                errorMessage = "Не удалось открыть установщик: ${t.message ?: t.javaClass.simpleName}"
            )
        }
    }

    private fun findCachedApk(context: Context, tagName: String): File? {
        val safeTag = tagName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val prefix = if (com.nothingtube.app.BuildConfig.IS_TV_BUILD) "DETUBE_TV_" else "DETUBE_"
        val f = File(File(context.cacheDir, "updates"), "${prefix}$safeTag.apk")
        return if (f.exists() && f.length() > 100_000L) f else null
    }

    private fun isTrustedApkUrl(url: String?): Boolean {
        if (url.isNullOrBlank() || !url.startsWith("https://", ignoreCase = true)) return false
        return try {
            val host = java.net.URI(url).host?.lowercase(Locale.US).orEmpty()
            host == "github.com" ||
                host.endsWith(".github.com") ||
                host == "objects.githubusercontent.com" ||
                host == "release-assets.githubusercontent.com" ||
                host == "github-releases.githubusercontent.com"
        } catch (_: Throwable) {
            false
        }
    }

    private fun extractSigningDigests(info: android.content.pm.PackageInfo): Set<String> {
        val collected = ArrayList<android.content.pm.Signature>()
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            info.signingInfo?.let { si ->
                si.apkContentsSigners?.let { collected.addAll(it) }
                si.signingCertificateHistory?.let { collected.addAll(it) }
            }
        }
        @Suppress("DEPRECATION")
        info.signatures?.let { collected.addAll(it) }
        return collected.mapNotNull { sig ->
            try { SecureStorage.sha256Hex(sig.toByteArray()) } catch (_: Throwable) { null }
        }.toSet()
    }

    private fun isTvApkName(fileName: String): Boolean {
        val low = fileName.trim().lowercase(Locale.US)
        return Regex("(^|[^a-z0-9])tv([^a-z0-9]|$)|nothingtubetv").containsMatchIn(low)
    }

    private fun parseReleaseJson(json: JSONObject): UpdateReleaseInfo? {
        if (json.optBoolean("draft", false)) return null
        val tag = json.optString("tag_name", "").trim()
        if (tag.isBlank()) return null
        val name = json.optString("name", "").trim().ifBlank { "DETUBE+ $tag" }
        val body = json.optString("body", "").trim()
        val htmlUrl = json.optString("html_url", "https://github.com/$REPO_OWNER/$REPO_NAME/releases").trim()
        val publishedAt = json.optString("published_at", "").take(10)
        val isPre = json.optBoolean("prerelease", false) || isBetaTag(tag)

        val isTvBuild = com.nothingtube.app.BuildConfig.IS_TV_BUILD
        var apkUrl: String? = null
        var apkName: String? = null
        var apkSize = 0L
        val assets = json.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val a = assets.optJSONObject(i) ?: continue
                val aName = a.optString("name", "").trim()
                val dlUrl = a.optString("browser_download_url", "").trim()
                if (aName.endsWith(".apk", ignoreCase = true) && isTrustedApkUrl(dlUrl)) {
                    if (isTvBuild == isTvApkName(aName)) {
                        apkUrl = dlUrl
                        apkName = aName
                        apkSize = a.optLong("size", 0L)
                        break
                    }
                }
            }
        }
        return UpdateReleaseInfo(
            tagName = tag,
            title = name,
            changelog = body,
            apkUrl = apkUrl,
            apkName = apkName,
            apkSizeBytes = apkSize,
            htmlUrl = htmlUrl,
            publishedAt = publishedAt,
            isPrerelease = isPre
        )
    }

    private fun pickBestRelease(list: List<UpdateReleaseInfo>): UpdateReleaseInfo? {
        if (list.isEmpty()) return null
        val withApk = list.filter { !it.apkUrl.isNullOrBlank() }
        return withApk.maxWithOrNull { a, b -> compareVersions(a.tagName, b.tagName) }
    }

    private fun fetchLatestRelease(includeBeta: Boolean): UpdateReleaseInfo? {
        var apiError: Throwable? = null
        try {
            val req = Request.Builder()
                .url(RELEASES_API_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "NothingTube-Android")
                .header("Cache-Control", "no-cache")
                .get()
                .build()
            executeApiRequest(req).use { resp ->
                if (resp.code == 404) return null
                val raw = resp.body?.string().orEmpty()
                if (resp.isSuccessful && raw.startsWith("[")) {
                    val arr = JSONArray(raw)
                    val candidates = ArrayList<UpdateReleaseInfo>()
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val info = parseReleaseJson(obj) ?: continue
                        if (includeBeta || !info.isPrerelease) {
                            candidates.add(info)
                        }
                    }
                    val best = pickBestRelease(candidates)
                    if (best != null) return best
                    return null
                }
                apiError = IllegalStateException("GitHub API HTTP ${resp.code}")
                NetworkClient.log("Обновления: GitHub API HTTP ${resp.code} -> Atom/Web фолбэк")
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            apiError = t
            NetworkClient.log("Обновления: GitHub API сбой (${t.javaClass.simpleName}) -> Atom/Web фолбэк")
        }

        try {
            val fromAtom = fetchLatestReleaseViaAtom(includeBeta)
            if (fromAtom != null) return fromAtom
        } catch (ce: CancellationException) {
            throw ce
        } catch (atomErr: Throwable) {
            NetworkClient.log("Обновления: Atom сбой (${atomErr.javaClass.simpleName}) -> Web фолбэк")
        }

        return try {
            fetchLatestReleaseViaWeb(includeBeta)
        } catch (ce: CancellationException) {
            throw ce
        } catch (webErr: Throwable) {
            throw (apiError ?: webErr)
        }
    }

    private fun fetchLatestReleaseViaAtom(includeBeta: Boolean): UpdateReleaseInfo? {
        val atomUrl = "https://github.com/$REPO_OWNER/$REPO_NAME/releases.atom"
        val req = Request.Builder()
            .url(atomUrl)
            .header("User-Agent", NetworkClient.USER_AGENT)
            .header("Accept", "application/atom+xml, application/xml, text/xml")
            .header("Cache-Control", "no-cache")
            .get()
            .build()
        val xml = executeApiRequest(req).use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("GitHub Atom HTTP ${resp.code}")
            resp.body?.string().orEmpty()
        }
        if (xml.isBlank()) return null
        val tags = Regex("/releases/tag/([^\\s/?#<>'\\x22]+)")
            .findAll(xml)
            .map { m ->
                val raw = m.groupValues[1]
                try {
                    java.net.URLDecoder.decode(raw, "UTF-8").trim()
                } catch (_: Throwable) {
                    raw.trim()
                }
            }
            .filter { it.isNotBlank() && (includeBeta || !isBetaTag(it)) }
            .distinct()
            .sortedWith { a, b -> compareVersions(b, a) }
            .take(6)
        for (candTag in tags) {
            val info = try { fetchReleaseDetailsViaWebTag(candTag, includeBeta) } catch (_: Throwable) { null }
            if (info != null && !info.apkUrl.isNullOrBlank()) return info
        }
        return null
    }

    private fun fetchLatestReleaseViaWeb(includeBeta: Boolean = false): UpdateReleaseInfo? {
        if (includeBeta) {
            val listReq = Request.Builder()
                .url("https://github.com/$REPO_OWNER/$REPO_NAME/releases")
                .header("User-Agent", NetworkClient.USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml")
                .header("Cache-Control", "no-cache")
                .get()
                .build()
            val html = executeApiRequest(listReq).use { r ->
                if (!r.isSuccessful) throw IllegalStateException("GitHub Web HTTP ${r.code}")
                r.body?.string().orEmpty()
            }
            val tags = Regex("/releases/tag/([^\\s/?#<>'\\x22]+)")
                .findAll(html)
                .map { m ->
                    val raw = m.groupValues[1]
                    try {
                        java.net.URLDecoder.decode(raw, "UTF-8").trim()
                    } catch (_: Throwable) {
                        raw.trim()
                    }
                }
                .filter { it.isNotBlank() }
                .distinct()
                .sortedWith { a, b -> compareVersions(b, a) }
                .take(6)
            for (candTag in tags) {
                val info = try { fetchReleaseDetailsViaWebTag(candTag, true) } catch (_: Throwable) { null }
                if (info != null && !info.apkUrl.isNullOrBlank()) return info
            }
            return null
        }
        return fetchReleaseDetailsViaWebTag(null, false)
    }

    private fun fetchReleaseDetailsViaWebTag(explicitTag: String?, includeBeta: Boolean): UpdateReleaseInfo? {
        val targetUrl = if (!explicitTag.isNullOrBlank()) {
            val enc = try {
                java.net.URLEncoder.encode(explicitTag, "UTF-8").replace("+", "%20")
            } catch (_: Throwable) {
                explicitTag
            }
            "https://github.com/$REPO_OWNER/$REPO_NAME/releases/tag/$enc"
        } else {
            "https://github.com/$REPO_OWNER/$REPO_NAME/releases/latest"
        }
        val req = Request.Builder()
            .url(targetUrl)
            .header("User-Agent", NetworkClient.USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml")
            .header("Cache-Control", "no-cache")
            .get()
            .build()

        var tag = explicitTag.orEmpty()
        var finalUrl = targetUrl
        var pageHtml = ""
        executeApiRequest(req).use { resp ->
            if (resp.code == 404) return null
            if (!resp.isSuccessful) {
                throw IllegalStateException("GitHub Web HTTP ${resp.code}")
            }
            finalUrl = resp.request.url.toString()
            pageHtml = resp.body?.string().orEmpty()
            if (tag.isBlank()) {
                val rawTag = Regex("/releases/tag/([^/?#]+)").find(finalUrl)?.groupValues?.get(1).orEmpty()
                tag = if (rawTag.isNotBlank()) {
                    try {
                        java.net.URLDecoder.decode(rawTag, "UTF-8").trim()
                    } catch (_: Throwable) {
                        rawTag.trim()
                    }
                } else {
                    ""
                }
            }
        }
        if (tag.isBlank()) return null

        val publishedAt = Regex("datetime=\\x22(\\d{4}-\\d{2}-\\d{2})").find(pageHtml)?.groupValues?.get(1).orEmpty()
        val rawBody = Regex("<div[^>]*class=\\x22[^\\x22]*markdown-body[^\\x22]*\\x22[^>]*>([\\s\\S]*?)</div>", RegexOption.IGNORE_CASE)
            .find(pageHtml)?.groupValues?.get(1).orEmpty()
        val changelog = rawBody
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)</p>|</li>|</h[1-6]>"), "\n")
            .replace(Regex("<[^>]+>"), "")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&nbsp;", " ")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()

        val isTvBuild = com.nothingtube.app.BuildConfig.IS_TV_BUILD
        val apkRegex = Regex("href=\\x22(/[^\\x22]+/releases/download/[^\\x22]+\\.apk)\\x22", RegexOption.IGNORE_CASE)
        fun pickFlavorApk(htmlStr: String): String? {
            val expectedPrefix = "/$REPO_OWNER/$REPO_NAME/releases/download/"
            val all = apkRegex.findAll(htmlStr)
                .map { it.groupValues[1] }
                .filter { it.startsWith(expectedPrefix, ignoreCase = true) }
                .toList()
            if (all.isEmpty()) return null
            return all.firstOrNull { p ->
                val nm = p.substringAfterLast('/')
                isTvApkName(nm) == isTvBuild
            }
        }
        var apkPath = pickFlavorApk(pageHtml)

        if (apkPath.isNullOrBlank()) {
            val encTag = try {
                java.net.URLEncoder.encode(tag, "UTF-8").replace("+", "%20")
            } catch (_: Throwable) {
                tag
            }
            val assetsUrl = "https://github.com/$REPO_OWNER/$REPO_NAME/releases/expanded_assets/$encTag"
            val aReq = Request.Builder()
                .url(assetsUrl)
                .header("User-Agent", NetworkClient.USER_AGENT)
                .header("Accept", "text/html")
                .header("X-Requested-With", "XMLHttpRequest")
                .header("Cache-Control", "no-cache")
                .get()
                .build()
            try {
                executeApiRequest(aReq).use { aResp ->
                    if (aResp.isSuccessful) {
                        val aHtml = aResp.body?.string().orEmpty()
                        apkPath = pickFlavorApk(aHtml)
                    }
                }
            } catch (_: Throwable) {
            }
        }

        val apkUrl = apkPath?.let { "https://github.com$it" }
        val apkName = apkPath?.substringAfterLast('/')
        NetworkClient.log("Обновления (Atom/Web): $tag${if (apkUrl != null) " • APK найден" else ""}")
        val isPre = isBetaTag(tag)
        if (!includeBeta && isPre) return null
        return UpdateReleaseInfo(
            tagName = tag,
            title = "DETUBE+ $tag",
            changelog = changelog,
            apkUrl = apkUrl,
            apkName = apkName,
            apkSizeBytes = 0L,
            htmlUrl = finalUrl,
            publishedAt = publishedAt,
            isPrerelease = isPre
        )
    }

    private data class PreVersion(val stage: Int, val label: String, val num: Int, val suffix: String)

    private fun parsePrerelease(raw: String): PreVersion {
        val clean = raw.trim().lowercase(Locale.US)
        val m = Regex("^([a-z]+)[._-]*(\\d*)([a-z0-9._-]*)$").matchEntire(clean)
        val label = m?.groupValues?.getOrNull(1).orEmpty().ifBlank { clean }
        val num = m?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 0
        val suffix = m?.groupValues?.getOrNull(3).orEmpty()
        val stage = when (label) {
            "dev" -> 1
            "alpha", "a" -> 2
            "test" -> 3
            "beta", "b" -> 4
            "rc" -> 5
            else -> 3
        }
        return PreVersion(stage, label, num, suffix)
    }

    fun compareVersions(remoteTag: String, currentVersion: String): Int {
        val rParts = parseVersionParts(remoteTag)
        val cParts = parseVersionParts(currentVersion)
        val len = maxOf(rParts.size, cParts.size)
        for (i in 0 until len) {
            val rv = rParts.getOrElse(i) { 0 }
            val cv = cParts.getOrElse(i) { 0 }
            if (rv != cv) return rv.compareTo(cv)
        }
        val rPre = remoteTag.trim().substringAfter('-', "").lowercase(Locale.US)
        val cPre = currentVersion.trim().substringAfter('-', "").lowercase(Locale.US)
        if (rPre.isNotEmpty() || cPre.isNotEmpty()) {
            if (rPre == cPre) return 0
            if (rPre.isEmpty()) return 1
            if (cPre.isEmpty()) return -1
            val rp = parsePrerelease(rPre)
            val cp = parsePrerelease(cPre)
            if (rp.stage != cp.stage) return rp.stage.compareTo(cp.stage)
            if (rp.num != cp.num) return rp.num.compareTo(cp.num)
            if (rp.suffix != cp.suffix) return rp.suffix.compareTo(cp.suffix)
            return rp.label.compareTo(cp.label)
        }
        val rSuffix = extractVersionSuffix(remoteTag)
        val cSuffix = extractVersionSuffix(currentVersion)
        if (rSuffix == cSuffix) return 0
        if (rSuffix.isEmpty()) return -1
        if (cSuffix.isEmpty()) return 1
        return rSuffix.compareTo(cSuffix, ignoreCase = true)
    }

    private fun parseVersionParts(raw: String): List<Int> {
        val clean = raw.trim().removePrefix("v").removePrefix("V").substringBefore("-")
        return clean.split(".").mapNotNull { seg ->
            seg.takeWhile { it.isDigit() }.toIntOrNull()
        }
    }

    private fun extractVersionSuffix(raw: String): String {
        val clean = raw.trim().removePrefix("v").removePrefix("V").substringBefore("-")
        val last = clean.substringAfterLast('.')
        return last.dropWhile { it.isDigit() }.lowercase(Locale.US)
    }

    suspend fun fetchAudienceStats(): Result<ClientAudienceStats> = withContext(Dispatchers.IO) {
        try {
            val relReq = Request.Builder()
                .url("https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases?per_page=100")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "NothingTube-Android")
                .get()
                .build()
            var totalDl = 0L
            var latestTag = ""
            var latestDl = 0L
            var relCount = 0
            val recent = ArrayList<ReleaseDownloadStat>()

            executeApiRequest(relReq).use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (resp.code == 403 || resp.code == 429) {
                    throw IllegalStateException("Лимит GitHub API (60/час на IP VPN) — повтори позже или смени сервер")
                }
                if (!resp.isSuccessful || !raw.startsWith("[")) {
                    throw IllegalStateException("GitHub API HTTP ${resp.code}")
                }
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    if (obj.optBoolean("draft", false)) continue
                    val tag = obj.optString("tag_name", "").trim()
                    val pub = obj.optString("published_at", "").take(10)
                    var relDl = 0L
                    val assets = obj.optJSONArray("assets")
                    if (assets != null) {
                        for (j in 0 until assets.length()) {
                            val a = assets.optJSONObject(j) ?: continue
                            val aName = a.optString("name", "")
                            if (aName.endsWith(".apk", ignoreCase = true)) {
                                relDl += a.optLong("download_count", 0L)
                            }
                        }
                    }
                    totalDl += relDl
                    relCount++
                    if (relCount == 1) {
                        latestTag = tag
                        latestDl = relDl
                    }
                    if (recent.size < 12) {
                        recent.add(ReleaseDownloadStat(tag.ifBlank { "release" }, relDl, pub))
                    }
                }
            }

            var stars = 0
            var forks = 0
            try {
                val repoReq = Request.Builder()
                    .url("https://api.github.com/repos/$REPO_OWNER/$REPO_NAME")
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "NothingTube-Android")
                    .get()
                    .build()
                executeApiRequest(repoReq).use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (resp.isSuccessful && raw.startsWith("{")) {
                        val j = JSONObject(raw)
                        stars = j.optInt("stargazers_count", 0)
                        forks = j.optInt("forks_count", 0)
                    }
                }
            } catch (_: Throwable) {
            }

            Result.success(
                ClientAudienceStats(
                    totalDownloads = totalDl,
                    latestTag = latestTag,
                    latestDownloads = latestDl,
                    releasesCount = relCount,
                    stars = stars,
                    forks = forks,
                    recentReleases = recent,
                    fetchedAtMs = System.currentTimeMillis()
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    fun formatMb(bytes: Long): String {
        if (bytes <= 0L) return ""
        return String.format(Locale.US, "%.1f МБ", bytes / (1024.0 * 1024.0))
    }
}
