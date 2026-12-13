package com.gng.gateway.worker

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.gng.gateway.GngApp
import com.gng.gateway.MainActivity
import com.gng.gateway.R
import com.gng.gateway.domain.model.EventStatus
import com.gng.gateway.notification.ListenerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Foreground service giữ process sống để [NotificationListener] ít bị Samsung/OEM kill.
 * Không thay thế Notification Access — chỉ bổ sung độ bền process.
 *
 * Type: dataSync (đồng bộ notification → Slack). Android 14+ yêu cầu quyền
 * FOREGROUND_SERVICE_DATA_SYNC và khai báo foregroundServiceType.
 */
class KeepAliveService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var statusJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        ensureChannel()
        startAsForeground(initialText())
        statusJob = scope.launch { observeAndRefresh() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                // Đồng bộ setting để không tự bật lại sau reboot / mở app.
                (application as? GngApp)?.container?.settings?.update {
                    it.copy(keepAliveEnabled = false)
                }
                stopSelfSafely()
                return START_NOT_STICKY
            }
            ACTION_REFRESH -> updateNotification(currentText())
            else -> startAsForeground(currentText())
        }
        return START_STICKY
    }

    override fun onDestroy() {
        isRunning = false
        statusJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    private fun startAsForeground(text: String) {
        val notification = buildNotification(text)
        if (Build.VERSION.SDK_INT >= 34) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun stopSelfSafely() {
        if (Build.VERSION.SDK_INT >= 24) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    private suspend fun observeAndRefresh() {
        val app = application as? GngApp ?: return
        val repo = app.container.repository
        // Cập nhật notification theo thay đổi realtime + nhịp 30s dự phòng.
        combine(
            ListenerState.connected,
            app.container.settings.flow,
            repo.count(EventStatus.PENDING),
            repo.count(EventStatus.FAILED),
        ) { connected, settings, pending, failed ->
            StatusSnapshot(
                listenerConnected = connected,
                forwarding = settings.forwardingEnabled,
                pending = pending,
                failed = failed,
            )
        }.collect { snap ->
            updateNotification(format(snap))
        }
    }

    private fun initialText(): String = getString(R.string.keepalive_running)

    private fun currentText(): String {
        val app = application as? GngApp ?: return initialText()
        val s = app.container.settings.current
        val connected = ListenerState.connected.value
        return format(
            StatusSnapshot(
                listenerConnected = connected,
                forwarding = s.forwardingEnabled,
                pending = -1,
                failed = -1,
            ),
        )
    }

    private fun format(s: StatusSnapshot): String {
        val parts = mutableListOf<String>()
        parts += if (s.listenerConnected) getString(R.string.keepalive_listener_on)
        else getString(R.string.keepalive_listener_off)
        parts += if (s.forwarding) getString(R.string.keepalive_forwarding_on)
        else getString(R.string.keepalive_forwarding_off)
        if (s.pending >= 0) {
            if (s.pending > 0) parts += getString(R.string.keepalive_pending, s.pending)
            if (s.failed > 0) parts += getString(R.string.keepalive_failed, s.failed)
        }
        return parts.joinToString(" · ")
    }

    private fun updateNotification(text: String) {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.notify(NOTIFICATION_ID, buildNotification(text))
    }

    private fun buildNotification(text: String): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this,
            1,
            Intent(this, KeepAliveService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_gng)
            .setContentTitle(getString(R.string.keepalive_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(open)
            .addAction(0, getString(R.string.keepalive_stop), stop)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val ch = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.keepalive_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.keepalive_channel_desc)
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }
        nm.createNotificationChannel(ch)
    }

    private data class StatusSnapshot(
        val listenerConnected: Boolean,
        val forwarding: Boolean,
        val pending: Int,
        val failed: Int,
    )

    companion object {
        const val CHANNEL_ID = "gng_keepalive"
        const val NOTIFICATION_ID = 1001
        const val ACTION_STOP = "com.gng.gateway.action.KEEPALIVE_STOP"
        const val ACTION_REFRESH = "com.gng.gateway.action.KEEPALIVE_REFRESH"

        @Volatile
        var isRunning: Boolean = false
            private set

        fun start(ctx: Context): Boolean = runCatching {
            val i = Intent(ctx, KeepAliveService::class.java)
            if (Build.VERSION.SDK_INT >= 26) {
                ctx.startForegroundService(i)
            } else {
                ctx.startService(i)
            }
        }.isSuccess

        fun stop(ctx: Context) {
            runCatching {
                ctx.stopService(Intent(ctx, KeepAliveService::class.java))
            }
        }

        fun refresh(ctx: Context) {
            if (!isRunning) return
            runCatching {
                ctx.startService(
                    Intent(ctx, KeepAliveService::class.java).setAction(ACTION_REFRESH),
                )
            }
        }

        /** Bật/tắt theo setting; gọi từ UI hoặc Application. */
        fun syncWithSettings(ctx: Context, enabled: Boolean) {
            if (enabled) start(ctx) else stop(ctx)
        }
    }
}
