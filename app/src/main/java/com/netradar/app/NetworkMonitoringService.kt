package com.netradar.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.netradar.app.data.NetworkDiagnostics
import com.netradar.app.data.NetworkEventStore
import com.netradar.app.data.NetworkEventType
import com.netradar.app.data.NetworkSnapshot
import com.netradar.app.data.NetworkQualityAnalyzer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class NetworkMonitoringService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var monitorJob: kotlinx.coroutines.Job? = null
    private var qualityJob: kotlinx.coroutines.Job? = null
    @Volatile private var qualityWarning = false
    private val channelId = "netradar_live_monitor"
    private val alertChannelId = "netradar_event_alerts"
    private val notificationId = 4107

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val preferences = getSharedPreferences(PREFS, MODE_PRIVATE)
        if (intent?.action == ACTION_STOP) {
            preferences.edit().putBoolean(KEY_ENABLED, false).apply()
            monitorJob?.cancel()
            qualityJob?.cancel()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        // START_STICKY may restart a killed service with a null intent. Respect
        // the user's persisted opt-in instead of silently re-enabling monitoring.
        if (intent == null && !preferences.getBoolean(KEY_ENABLED, false)) {
            stopSelf()
            return START_NOT_STICKY
        }
        val initial = buildNotification("پایش اتصال و کیفیت شبکه در حال فعال‌سازی…")
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(notificationId, initial, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(notificationId, initial)
        }
        val monitor = (application as NetradarApplication).networkMonitor
        monitorJob?.cancel()
        monitorJob = serviceScope.launch {
            var previous: NetworkSnapshot? = null
            monitor.state.collect { current ->
                updateNotification(current)
                val old = previous
                if (old != null) {
                    val transition = when {
                        old.connected && !current.connected -> Triple(NetworkEventType.DISCONNECTED, "اتصال شبکه قطع شد", "دستگاه دیگر به شبکه متصل نیست.")
                        !old.connected && current.connected -> Triple(NetworkEventType.CONNECTED, "اتصال شبکه برقرار شد", "دستگاه دوباره به یک شبکه متصل شد.")
                        old.validated && !current.validated -> Triple(NetworkEventType.INTERNET_LOST, "دسترسی اینترنت از دست رفت", "شبکه متصل است، اما اینترنت دیگر تأیید نمی‌شود.")
                        !old.validated && current.validated -> Triple(NetworkEventType.INTERNET_RESTORED, "اینترنت دوباره برقرار شد", "اتصال اینترنت توسط اندروید تأیید شد.")
                        old.kind != current.kind -> Triple(NetworkEventType.NETWORK_CHANGED, "نوع اتصال تغییر کرد", "اتصال دستگاه اکنون از نوع ${current.label} است.")
                        else -> null
                    }
                    if (transition != null) {
                        // NetworkMonitor is the single source of persisted connectivity
                        // transitions. The service only emits optional user alerts here,
                        // preventing duplicate rows in the local event timeline.
                        sendEventAlert(transition.second, transition.third)
                    }
                }
                previous = current
            }
        }
        qualityJob?.cancel()
        qualityJob = serviceScope.launch {
            var previousDegraded: Boolean? = null
            while (isActive) {
                val snapshot = monitor.state.value
                if (snapshot.validated) {
                    val results = try { NetworkDiagnostics().run() } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
                    val assessment = results?.let { NetworkQualityAnalyzer.assess(it) }
                    if (assessment != null) {
                        val degraded = assessment.degraded
                        if (previousDegraded == null || previousDegraded != degraded) {
                            if (previousDegraded != null || degraded) {
                                val type = if (degraded) NetworkEventType.QUALITY_DEGRADED else NetworkEventType.QUALITY_RECOVERED
                                if (previousDegraded != null) {
                                    if (degraded) sendEventAlert("افت کیفیت اینترنت تشخیص داده شد", "پاسخ مقصدهای آزمایشی کند یا ناموفق شده است.")
                                    else sendEventAlert("کیفیت اینترنت بهبود یافت", "پاسخ مقصدهای آزمایشی به محدوده عادی برگشت.")
                                }
                                val detail = if (degraded) {
                                    "پایش دوره‌ای افت کیفیت را تشخیص داد: ${assessment.reachableCount} از ${assessment.reachableCount + assessment.failedCount} مقصد پاسخ دادند؛ میانه زمان پاسخ ${assessment.medianLatencyMs}ms."
                                } else {
                                    "کیفیت پاسخ‌گویی مقصدهای آزمایشی به محدوده عادی برگشت."
                                }
                                withContext(Dispatchers.IO) {
                                    NetworkEventStore(this@NetworkMonitoringService).use { it.record(type, snapshot, detail) }
                                }
                            }
                            previousDegraded = degraded
                        }
                        qualityWarning = degraded
                        updateNotification(snapshot)
                    }
                } else {
                    previousDegraded = null
                    qualityWarning = false
                    updateNotification(snapshot)
                }
                delay(120_000L)
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        qualityJob?.cancel()
        // Preserve the user opt-in when Android recreates or kills the service.
        // Explicit stop paths persist KEY_ENABLED=false before onDestroy is reached.
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun updateNotification(snapshot: NetworkSnapshot) {
        val message = when {
            !snapshot.connected -> "اتصال شبکه قطع شده است"
            !snapshot.validated -> "شبکه متصل است؛ اینترنت تأیید نشده"
            qualityWarning -> "اینترنت متصل است؛ کیفیت پاسخ‌گویی پایین است"
            else -> "اینترنت فعال است • ${snapshot.label}"
        }
        val manager = getSystemService(NotificationManager::class.java)
        runCatching { manager.notify(notificationId, buildNotification(message)) }
    }

    private fun buildNotification(message: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 1, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this, 2, Intent(this, NetworkMonitoringService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("NETRADAR • پایش زنده")
            .setContentText(message)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(R.drawable.ic_notification, "توقف پایش", stopIntent)
            .build()
    }

    private fun sendEventAlert(title: String, message: String) {
        val enabled = getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(KEY_ALERTS_ENABLED, true)
        if (!enabled) return
        val openIntent = PendingIntent.getActivity(
            this, 1, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, alertChannelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("NETRADAR • $title")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setContentIntent(openIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        runCatching { getSystemService(NotificationManager::class.java).notify((System.currentTimeMillis() % Int.MAX_VALUE).toInt(), notification) }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = getSystemService(NotificationManager::class.java)
            val statusChannel = NotificationChannel(
                channelId, "وضعیت پایش زنده", NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "اعلان دائمی وضعیت اتصال و بررسی دوره‌ای کیفیت شبکه"
                setShowBadge(false)
            }
            val alertsChannel = NotificationChannel(
                alertChannelId, "هشدارهای شبکه", NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "هشدار قطع و وصل اینترنت و افت یا بازیابی کیفیت"
                setShowBadge(true)
            }
            manager.createNotificationChannel(statusChannel)
            manager.createNotificationChannel(alertsChannel)
        }
    }

    companion object {
        const val ACTION_STOP = "com.netradar.app.action.STOP_MONITOR"
        const val PREFS = "netradar_monitor"
        const val KEY_ENABLED = "monitor_enabled"
        const val KEY_ALERTS_ENABLED = "monitor_alerts_enabled"
    }
}
