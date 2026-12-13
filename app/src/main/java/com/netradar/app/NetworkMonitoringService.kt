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
import com.netradar.app.data.ProbeState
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
    private val notificationId = 4107

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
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
            monitor.state.collect { updateNotification(it) }
        }
        qualityJob?.cancel()
        qualityJob = serviceScope.launch {
            var previousDegraded: Boolean? = null
            while (isActive) {
                val snapshot = monitor.state.value
                if (snapshot.validated) {
                    val results = try { NetworkDiagnostics().run() } catch (_: Exception) { null }
                    if (!results.isNullOrEmpty()) {
                        val reachable = results.count { it.state != ProbeState.UNREACHABLE }
                        val failed = results.size - reachable
                        val slow = results.count { it.state == ProbeState.SLOW }
                        val latencies = results.mapNotNull { it.latencyMs }.sorted()
                        val medianLatency = if (latencies.isEmpty()) 0L else latencies[latencies.size / 2]
                        val degraded = failed >= 2 || slow >= 2 || medianLatency >= 1_800L
                        if (previousDegraded == null || previousDegraded != degraded) {
                            if (previousDegraded != null || degraded) {
                                val type = if (degraded) NetworkEventType.QUALITY_DEGRADED else NetworkEventType.QUALITY_RECOVERED
                                val detail = if (degraded) {
                                    "پایش دوره‌ای افت کیفیت را تشخیص داد: $reachable از ${results.size} مقصد پاسخ دادند؛ میانه زمان پاسخ ${medianLatency}ms."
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
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, false).apply()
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

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(
                channelId, "پایش زنده شبکه", NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "اعلان وضعیت اتصال و بررسی دوره‌ای کیفیت شبکه"
                setShowBadge(false)
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    companion object {
        const val ACTION_STOP = "com.netradar.app.action.STOP_MONITOR"
        const val PREFS = "netradar_monitor"
        const val KEY_ENABLED = "monitor_enabled"
    }
}
