package com.nothingtube.app.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.nothingtube.app.MainActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class DownloadForegroundService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var observerJob: Job? = null
    private val notifiedFinishedIds = HashSet<String>()
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannels()
        acquireLocks()
    }

    private fun acquireLocks() {
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (pm != null && wakeLock == null) {
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "NothingTube:DownloadLock").apply {
                    setReferenceCounted(false)
                    acquire(6L * 3600L * 1000L)
                }
            }
        } catch (_: Throwable) {
        }
        try {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            if (wm != null && wifiLock == null) {
                @Suppress("DEPRECATION")
                val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) WifiManager.WIFI_MODE_FULL_HIGH_PERF else WifiManager.WIFI_MODE_FULL
                wifiLock = wm.createWifiLock(mode, "NothingTube:DownloadWifi").apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }
        } catch (_: Throwable) {
        }
    }

    private fun releaseLocks() {
        try { if (wakeLock?.isHeld == true) wakeLock?.release() } catch (_: Throwable) {}
        wakeLock = null
        try { if (wifiLock?.isHeld == true) wifiLock?.release() } catch (_: Throwable) {}
        wifiLock = null
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannels()
        val currentActive = VideoDownloadManager.tasks.value.firstOrNull { !it.isError && it.progress < 100 }
        val initial = buildProgressNotification(
            title = currentActive?.let { "${it.title} [${it.quality}]" } ?: "NothingTube • Загрузка",
            text = currentActive?.status ?: "Подготовка фоновой загрузки...",
            progress = currentActive?.progress?.coerceIn(0, 100) ?: 0,
            indeterminate = (currentActive?.progress ?: 0) <= 1
        )
        startForegroundCompat(initial)

        if (observerJob?.isActive != true) {
            observerJob = serviceScope.launch {
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                try {
                    VideoDownloadManager.tasks.collect { tasks ->
                        val active = tasks.filter { !it.isError && it.progress < 100 }
                        val finished = tasks.filter { it.progress >= 100 || it.isError }

                        if (notifiedFinishedIds.size > 120) notifiedFinishedIds.clear()
                        for (doneTask in finished) {
                            if (notifiedFinishedIds.add(doneTask.id)) {
                                postResultNotification(nm, doneTask)
                            }
                        }

                        if (active.isEmpty()) {
                            throw CancellationException("No active downloads")
                        }

                        val primary = active.first()
                        val title = if (active.size > 1) {
                            "${primary.title} (+${active.size - 1})"
                        } else {
                            "${primary.title} [${primary.quality}]"
                        }
                        val text = buildString {
                            append(primary.status)
                            if (primary.etaText.isNotBlank()) {
                                append(" • ")
                                append(primary.etaText)
                            }
                        }
                        val notif = buildProgressNotification(
                            title = title,
                            text = text,
                            progress = primary.progress.coerceIn(0, 100),
                            indeterminate = primary.progress <= 1
                        )
                        nm.notify(PROGRESS_NOTIF_ID, notif)
                    }
                } catch (_: CancellationException) {
                } catch (t: Throwable) {
                    NetworkClient.log("Сервис загрузки сбой: ${t.javaClass.simpleName}")
                } finally {
                    observerJob = null
                    stopForegroundCompat()
                    stopSelf()
                }
            }
        }
        acquireLocks()
        return START_REDELIVER_INTENT
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        NetworkClient.log("Сервис загрузки: системный лимит dataSync — остановка")
        observerJob?.cancel()
        observerJob = null
        stopForegroundCompat()
        stopSelf(startId)
    }

    override fun onDestroy() {
        observerJob?.cancel()
        observerJob = null
        releaseLocks()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                PROGRESS_NOTIF_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(PROGRESS_NOTIF_ID, notification)
        }
    }

    private fun stopForegroundCompat() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        } catch (_: Throwable) {
        }
    }

    private fun openAppIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getActivity(this, 0, intent, flags)
    }

    private fun buildProgressNotification(
        title: String,
        text: String,
        progress: Int,
        indeterminate: Boolean
    ): Notification {
        return NotificationCompat.Builder(this, CHANNEL_PROGRESS)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setProgress(100, progress, indeterminate)
            .setContentIntent(openAppIntent())
            .build()
    }

    private fun postResultNotification(nm: NotificationManager, task: ActiveDownloadTask) {
        val title = if (task.isError) "Ошибка загрузки" else "Видео скачано"
        val text = if (task.isError) {
            "${task.title}: ${task.status}"
        } else {
            "${task.title} [${task.quality}] • ${task.status}"
        }
        val notif = NotificationCompat.Builder(this, CHANNEL_DONE)
            .setSmallIcon(
                if (task.isError) android.R.drawable.stat_notify_error
                else android.R.drawable.stat_sys_download_done
            )
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(openAppIntent())
            .build()
        val notifId = (task.id.hashCode() and 0x7FFFFFFF).coerceAtLeast(2000)
        nm.notify(notifId, notif)
    }

    private fun ensureChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_PROGRESS) == null) {
                val ch = NotificationChannel(
                    CHANNEL_PROGRESS,
                    "Фоновые загрузки",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Прогресс и остаток времени скачивания видео"
                    setSound(null, null)
                    enableVibration(false)
                    setShowBadge(false)
                }
                nm.createNotificationChannel(ch)
            }
            if (nm.getNotificationChannel(CHANNEL_DONE) == null) {
                val ch = NotificationChannel(
                    CHANNEL_DONE,
                    "Завершённые загрузки",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Уведомления о скачанных видео"
                }
                nm.createNotificationChannel(ch)
            }
        }
    }

    companion object {
        private const val CHANNEL_PROGRESS = "nothingtube_dl_progress_v2"
        private const val CHANNEL_DONE = "nothingtube_dl_done"
        private const val PROGRESS_NOTIF_ID = 1042

        fun start(context: Context) {
            try {
                val intent = Intent(context.applicationContext, DownloadForegroundService::class.java)
                ContextCompat.startForegroundService(context.applicationContext, intent)
            } catch (t: Throwable) {
                NetworkClient.log("Сервис загрузки: ${t.javaClass.simpleName}")
            }
        }
    }
}
