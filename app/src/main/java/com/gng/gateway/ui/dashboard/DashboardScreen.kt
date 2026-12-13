package com.gng.gateway.ui.dashboard

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.gng.gateway.domain.model.FilterMode
import com.gng.gateway.ui.ConfirmDialog
import com.gng.gateway.ui.MainViewModel
import com.gng.gateway.ui.SectionCard
import com.gng.gateway.ui.StatusRow
import com.gng.gateway.ui.formatTime

@Composable
fun DashboardScreen(vm: MainViewModel) {
    val ctx = LocalContext.current
    val s by vm.settings.collectAsState()
    val access by vm.listenerEnabled.collectAsState()
    val connected by vm.serviceConnected.collectAsState()
    val batteryExempt by vm.batteryExempt.collectAsState()
    val pending by vm.pending.collectAsState()
    val failed by vm.failed.collectAsState()
    val sent by vm.sent.collectAsState()
    val lastSent by vm.lastSent.collectAsState()
    val lastError by vm.lastError.collectAsState()
    val test by vm.testStatus.collectAsState()
    val testBusy by vm.testBusy.collectAsState()
    var showAck by remember { mutableStateOf(false) }

    val notifPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* user may deny; FGS still starts */ }

    LaunchedEffect(s.keepAliveEnabled) {
        if (s.keepAliveEnabled && Build.VERSION.SDK_INT >= 33) {
            val granted = ContextCompat.checkSelfPermission(
                ctx, Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val ready = access && connected && s.hasWebhook && s.forwardingEnabled
    val bannerColors = when {
        ready -> CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        !access || !s.hasWebhook -> CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        )
        else -> CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("GSM Notification Gateway", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)

        Card(Modifier.fillMaxWidth(), colors = bannerColors) {
            Row(
                Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    Modifier.weight(1f).padding(end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = when {
                            ready -> Icons.Filled.CheckCircle
                            !access || !s.hasWebhook -> Icons.Filled.Warning
                            else -> Icons.Filled.PauseCircle
                        },
                        contentDescription = null,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = when {
                                ready -> "Gateway đang hoạt động"
                                !access -> "Cần cấp Notification Access"
                                !s.hasWebhook -> "Chưa cấu hình Slack Webhook"
                                !connected -> "Service đang chờ kết nối"
                                else -> "Forwarding đang tạm dừng"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        val modeLabel = if (s.filterMode == FilterMode.BLACKLIST) {
                            "Blacklist (${s.blacklist.size} app bị chặn)"
                        } else {
                            "Whitelist (${s.whitelist.size} app được chọn)"
                        }
                        Text(
                            text = if (s.hasWebhook) "${s.channelLabel} · $modeLabel" else "Mở tab Cài đặt để dán Webhook URL",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                Switch(
                    checked = s.forwardingEnabled,
                    enabled = s.hasWebhook || s.forwardingEnabled,
                    onCheckedChange = { on ->
                        if (on && s.filterMode == FilterMode.BLACKLIST && !s.allAppsAcknowledged) {
                            showAck = true
                        } else {
                            vm.update { it.copy(forwardingEnabled = on) }
                        }
                    },
                )
            }
        }

        SectionCard("Kiểm tra hệ thống") {
            StatusRow("Notification Access", if (access) "Đã cấp" else "Chưa cấp", access)
            StatusRow("Listener Service", if (connected) "Đang kết nối" else "Chưa kết nối", connected)
            StatusRow("Slack Webhook", if (s.hasWebhook) "Đã cấu hình (${s.channelLabel})" else "Chưa cấu hình", s.hasWebhook)
            StatusRow(
                "Keep-alive (FGS)",
                if (s.keepAliveEnabled) "Đang bật — notification cố định" else "Tắt",
                s.keepAliveEnabled,
            )
            StatusRow(
                "Tối ưu pin (Battery)",
                if (batteryExempt) "Không hạn chế (Tốt)" else "Có thể bị ngủ nền",
                batteryExempt,
            )
            StatusRow("Kiểm tra Slack", test ?: "Chưa kiểm tra", test?.startsWith("✅"))

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!access) {
                    Button(
                        onClick = {
                            ctx.startActivity(
                                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Cấp Notification Access")
                    }
                } else if (!connected) {
                    OutlinedButton(
                        onClick = { vm.rebindListener() },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Kết nối lại Service")
                    }
                }
                OutlinedButton(
                    onClick = { vm.testConnection() },
                    enabled = s.hasWebhook && !testBusy,
                    modifier = Modifier.weight(1f),
                ) {
                    if (testBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(if (testBusy) "Đang gửi…" else "Gửi tin thử Slack")
                }
            }

            if (!s.keepAliveEnabled) {
                OutlinedButton(
                    onClick = { vm.update { it.copy(keepAliveEnabled = true) } },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Bật Keep-alive (khuyên dùng trên Samsung)")
                }
            }
            if (!batteryExempt) {
                OutlinedButton(
                    onClick = {
                        ctx.startActivity(
                            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Tắt tối ưu pin cho GNG")
                }
            }
        }

        SectionCard("Hàng đợi & Thống kê") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("Chờ gửi", pending.toString(), Modifier.weight(1f), highlightError = false)
                StatTile("Đã gửi", sent.toString(), Modifier.weight(1f), highlightError = false)
                StatTile("Lỗi", failed.toString(), Modifier.weight(1f), highlightError = failed > 0)
            }
            StatusRow("Lần gửi thành công cuối", formatTime(lastSent))
            StatusRow("Lỗi gần nhất", lastError ?: "—", if (lastError == null) true else false)

            if (pending > 0 || failed > 0) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (pending > 0) {
                        OutlinedButton(
                            onClick = { vm.flushQueueNow() },
                            enabled = s.hasWebhook && s.forwardingEnabled,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Xả hàng đợi ngay")
                        }
                    }
                    if (failed > 0) {
                        OutlinedButton(
                            onClick = { vm.retryAllFailed() },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Retry tất cả lỗi")
                        }
                    }
                }
            }
        }
    }

    if (showAck) {
        ConfirmDialog(
            "Chuyển tiếp từ tất cả ứng dụng?",
            "Notification có thể chứa OTP, nội dung ngân hàng và tin nhắn riêng tư. Khi bật, mọi thông báo (trừ app trong blacklist) sẽ được gửi lên Slack channel của bạn. Bạn cũng có thể chuyển sang chế độ Whitelist trong Cài đặt.",
            onConfirm = { vm.update { it.copy(allAppsAcknowledged = true, forwardingEnabled = true) } },
            onDismiss = { showAck = false },
        )
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier, highlightError: Boolean) {
    val colors = if (highlightError) {
        CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        )
    } else {
        CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Card(modifier = modifier, colors = colors) {
        Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall)
        }
    }
}
