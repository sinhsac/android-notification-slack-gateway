package com.gng.gateway.notification

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.gng.gateway.GngApp
import com.gng.gateway.domain.model.RawNotification
import com.gng.gateway.worker.UploadScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

object ListenerState {
    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> get() = _connected
    fun set(v: Boolean) { _connected.value = v }
}

class NotificationListener : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onListenerConnected() {
        super.onListenerConnected()
        ListenerState.set(true)
        UploadScheduler.enqueueNow(this) // gửi nốt các event còn tồn trong Room
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        ListenerState.set(false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            requestRebind(ComponentName(this, NotificationListener::class.java))
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val raw = runCatching { extract(this, sbn) }.getOrNull() ?: return
        val container = (applicationContext as GngApp).container
        scope.launch {
            val saved = runCatching { container.enqueue(raw) }.getOrDefault(false)
            if (saved) UploadScheduler.enqueueNow(applicationContext)
        }
    }

    override fun onDestroy() {
        ListenerState.set(false)
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        fun requestRebind(ctx: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                runCatching {
                    NotificationListenerService.requestRebind(ComponentName(ctx, NotificationListener::class.java))
                }
            }
        }

        fun extract(ctx: Context, sbn: StatusBarNotification): RawNotification {
            val n = sbn.notification
            val e = n.extras
            fun cs(k: String): String? = runCatching { e?.getCharSequence(k)?.toString() }.getOrNull()
            val lines = runCatching {
                e?.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.map { it.toString() }
            }.getOrNull().orEmpty()
            val pkg = sbn.packageName ?: ""
            val appName = runCatching {
                val pm = ctx.packageManager
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            }.getOrDefault(pkg)
            return RawNotification(
                packageName = pkg,
                appName = appName,
                key = sbn.key,
                notificationId = sbn.id,
                title = cs(Notification.EXTRA_TITLE),
                text = cs(Notification.EXTRA_TEXT),
                bigText = cs(Notification.EXTRA_BIG_TEXT),
                subText = cs(Notification.EXTRA_SUB_TEXT),
                textLines = lines,
                category = n.category,
                groupKey = sbn.groupKey,
                isOngoing = sbn.isOngoing,
                isClearable = sbn.isClearable,
                isGroupSummary = (n.flags and Notification.FLAG_GROUP_SUMMARY) != 0,
                postTime = sbn.postTime,
            )
        }
    }
}
