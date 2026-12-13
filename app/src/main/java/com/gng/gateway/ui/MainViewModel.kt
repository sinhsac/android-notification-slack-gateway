package com.gng.gateway.ui

import android.app.Application
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gng.gateway.GngApp
import com.gng.gateway.data.local.NotificationEventEntity
import com.gng.gateway.domain.model.AppSettings
import com.gng.gateway.domain.model.EventStatus
import com.gng.gateway.domain.model.SendResult
import com.gng.gateway.notification.ListenerState
import com.gng.gateway.notification.NotificationListener
import com.gng.gateway.worker.KeepAliveService
import com.gng.gateway.worker.UploadScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

data class InstalledApp(
    val packageName: String,
    val appName: String,
    val isSystem: Boolean,
)

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val c = (app as GngApp).container
    private val repo = c.repository
    private fun <T> kotlinx.coroutines.flow.Flow<T>.hot(init: T): StateFlow<T> =
        stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), init)

    val settings: StateFlow<AppSettings> = c.settings.flow
    val serviceConnected: StateFlow<Boolean> = ListenerState.connected
    val pending = repo.count(EventStatus.PENDING).hot(0)
    val sending = repo.count(EventStatus.SENDING).hot(0)
    val failed = repo.count(EventStatus.FAILED).hot(0)
    val sent = repo.count(EventStatus.SENT).hot(0)
    val lastSent = repo.lastSent().hot(null)
    val lastError = repo.lastError().hot(null)

    private val _listenerEnabled = MutableStateFlow(false)
    val listenerEnabled: StateFlow<Boolean> = _listenerEnabled.asStateFlow()

    private val _batteryExempt = MutableStateFlow(false)
    val batteryExempt: StateFlow<Boolean> = _batteryExempt.asStateFlow()

    val filter = MutableStateFlow<EventStatus?>(null)
    val searchQuery = MutableStateFlow("")

    val events: StateFlow<List<NotificationEventEntity>> = combine(
        filter.flatMapLatest { repo.observe(it) },
        searchQuery,
    ) { list, query ->
        val q = query.trim()
        if (q.isEmpty()) list
        else list.filter { e ->
            e.appName.contains(q, ignoreCase = true) ||
                e.packageName.contains(q, ignoreCase = true) ||
                (e.title?.contains(q, ignoreCase = true) == true) ||
                (e.content?.contains(q, ignoreCase = true) == true) ||
                (e.bigText?.contains(q, ignoreCase = true) == true)
        }
    }.hot(emptyList())

    private val _test = MutableStateFlow<String?>(null)
    val testStatus: StateFlow<String?> = _test.asStateFlow()

    private val _testBusy = MutableStateFlow(false)
    val testBusy: StateFlow<Boolean> = _testBusy.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledApp>>(emptyList())
    val installedApps: StateFlow<List<InstalledApp>> = _installedApps.asStateFlow()

    private val _appsLoading = MutableStateFlow(false)
    val appsLoading: StateFlow<Boolean> = _appsLoading.asStateFlow()

    fun refreshPermission() {
        val app = getApplication<Application>()
        _listenerEnabled.value = NotificationManagerCompat.getEnabledListenerPackages(app).contains(app.packageName)
        val pm = app.getSystemService(PowerManager::class.java)
        _batteryExempt.value = pm?.isIgnoringBatteryOptimizations(app.packageName) == true
    }

    fun rebindListener() {
        NotificationListener.requestRebind(getApplication())
    }

    fun flushQueueNow() {
        UploadScheduler.enqueueNow(getApplication())
    }

    fun loadInstalledApps(force: Boolean = false) {
        if (!force && _installedApps.value.isNotEmpty()) return
        if (_appsLoading.value) return
        viewModelScope.launch {
            _appsLoading.value = true
            val app = getApplication<Application>()
            val list = withContext(Dispatchers.IO) {
                val pm = app.packageManager
                val apps = if (Build.VERSION.SDK_INT >= 33) {
                    pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0L))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getInstalledApplications(0)
                }
                apps.asSequence()
                    .filter { it.packageName != app.packageName }
                    .map { info ->
                        val label = runCatching { pm.getApplicationLabel(info).toString() }
                            .getOrDefault(info.packageName)
                            .ifBlank { info.packageName }
                        val isSys = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                            (info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
                        InstalledApp(
                            packageName = info.packageName,
                            appName = label,
                            isSystem = isSys,
                        )
                    }
                    .sortedWith(compareBy<InstalledApp> { it.isSystem }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.appName })
                    .toList()
            }
            _installedApps.value = list
            _appsLoading.value = false
        }
    }

    fun update(block: (AppSettings) -> AppSettings) {
        val before = c.settings.current.keepAliveEnabled
        c.settings.update(block)
        val after = c.settings.current
        if (after.forwardingEnabled) UploadScheduler.enqueueNow(getApplication())
        if (before != after.keepAliveEnabled) {
            KeepAliveService.syncWithSettings(getApplication(), after.keepAliveEnabled)
        } else if (after.keepAliveEnabled) {
            KeepAliveService.refresh(getApplication())
        }
    }

    /** Dùng cùng SlackClient + SlackMessageFormatter như luồng gửi thật. */
    fun testConnection() {
        if (_testBusy.value) return
        viewModelScope.launch {
            val s = c.settings.current
            if (!s.hasWebhook) {
                _test.value = "❌ Webhook URL chưa hợp lệ"
                return@launch
            }
            _testBusy.value = true
            _test.value = "Đang gửi…"
            val now = System.currentTimeMillis()
            val e = NotificationEventEntity(
                id = UUID.randomUUID().toString(),
                notificationKey = "gng-test",
                notificationId = 0,
                packageName = getApplication<Application>().packageName,
                appName = "GNG",
                title = "Test từ GSM Notification Gateway",
                content = "Xin chào từ ${s.deviceName} 👋 (tiếng Việt có dấu)",
                bigText = null,
                subText = null,
                category = "test",
                groupKey = null,
                isOngoing = false,
                isClearable = true,
                contentHash = "",
                occurredAt = now,
                createdAt = now,
                status = EventStatus.PENDING,
                retryCount = 0,
                lastError = null,
                nextRetryAt = 0,
                sentAt = null,
            )
            val r = withContext(Dispatchers.IO) { c.slack.post(s.webhookUrl, c.formatter.format(e, s.deviceName)) }
            _test.value = when (r) {
                SendResult.Success -> "✅ Gửi thành công (Slack trả về ok)"
                is SendResult.Retryable -> "⚠️ Lỗi tạm thời: ${r.reason}"
                is SendResult.Permanent -> "❌ Lỗi: ${r.reason}"
            }
            _testBusy.value = false
        }
    }

    fun retry(id: String) = viewModelScope.launch { repo.retry(id); UploadScheduler.enqueueNow(getApplication()) }
    fun retryAllFailed() = viewModelScope.launch { repo.retryAllFailed(); UploadScheduler.enqueueNow(getApplication()) }
    fun delete(id: String) = viewModelScope.launch { repo.delete(id) }
    fun clearQueue() = viewModelScope.launch { repo.clearQueue() }
    fun clearHistory() = viewModelScope.launch { repo.clearHistory() }
}
