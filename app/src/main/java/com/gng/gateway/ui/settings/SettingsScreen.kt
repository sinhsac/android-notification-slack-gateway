package com.gng.gateway.ui.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gng.gateway.BuildConfig
import com.gng.gateway.domain.model.AppSettings
import com.gng.gateway.domain.model.FilterMode
import com.gng.gateway.ui.ConfirmDialog
import com.gng.gateway.ui.Guide
import com.gng.gateway.ui.InstalledApp
import com.gng.gateway.ui.MainViewModel
import com.gng.gateway.ui.SectionCard
import com.gng.gateway.ui.SwitchRow

@Composable
fun SettingsScreen(vm: MainViewModel) {
    val ctx = LocalContext.current
    val s by vm.settings.collectAsState()
    val test by vm.testStatus.collectAsState()
    val testBusy by vm.testBusy.collectAsState()
    val installedApps by vm.installedApps.collectAsState()
    val appsLoading by vm.appsLoading.collectAsState()

    var webhook by remember(s.webhookUrl) { mutableStateOf(s.webhookUrl) }
    var showWebhook by remember { mutableStateOf(false) }
    var channel by remember(s.channelLabel) { mutableStateOf(s.channelLabel) }
    var device by remember(s.deviceName) { mutableStateOf(s.deviceName) }
    var newPkg by remember { mutableStateOf("") }
    var showAck by remember { mutableStateOf(false) }
    var showAppPicker by remember { mutableStateOf(false) }
    var confirmQueue by remember { mutableStateOf(false) }
    var confirmHistory by remember { mutableStateOf(false) }
    val webhookOk = webhook.isBlank() || AppSettings.isValidWebhook(webhook)
    val hasUnsavedSlack = webhook != s.webhookUrl ||
        channel.trim() != s.channelLabel ||
        device.trim().ifBlank { "Android" } != s.deviceName

    val activeFilterSet = if (s.filterMode == FilterMode.BLACKLIST) s.blacklist else s.whitelist

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Cài đặt", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)

        SectionCard("Slack") {
            OutlinedTextField(
                value = webhook,
                onValueChange = { webhook = it.trim() },
                label = { Text("Incoming Webhook URL") },
                singleLine = true,
                visualTransformation = if (showWebhook) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    Row {
                        IconButton(onClick = { showWebhook = !showWebhook }) {
                            Icon(
                                imageVector = if (showWebhook) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (showWebhook) "Ẩn URL" else "Hiện URL",
                            )
                        }
                        if (webhook.isNotEmpty()) {
                            IconButton(onClick = { webhook = "" }) {
                                Icon(Icons.Filled.Clear, contentDescription = "Xóa URL")
                            }
                        }
                    }
                },
                isError = !webhookOk,
                modifier = Modifier.fillMaxWidth(),
                supportingText = {
                    if (!webhookOk) Text("Phải bắt đầu bằng https://hooks.slack.com/services/")
                    else if (hasUnsavedSlack) Text("Có thay đổi chưa lưu")
                },
            )
            OutlinedTextField(
                value = channel,
                onValueChange = { channel = it },
                label = { Text("Tên channel (chỉ hiển thị)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = device,
                onValueChange = { device = it },
                label = { Text("Tên thiết bị") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    enabled = webhookOk,
                    onClick = {
                        vm.update {
                            it.copy(
                                webhookUrl = webhook,
                                channelLabel = channel.trim().ifBlank { "#gsm-notifications" },
                                deviceName = device.trim().ifBlank { "Android" },
                            )
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) { Text("Lưu cấu hình") }
                OutlinedButton(
                    onClick = { vm.testConnection() },
                    enabled = s.hasWebhook && !testBusy,
                    modifier = Modifier.weight(1f),
                ) {
                    if (testBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(if (testBusy) "Đang gửi…" else "Test Slack")
                }
            }
            test?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            Text(
                "⚠️ Webhook được mã hóa bằng Android Keystore khi lưu, nhưng ai có quyền truy cập máy đã root/ADB hoặc có URL này đều gửi được tin vào channel. Không coi nó là bí mật tuyệt đối; nếu lộ, hãy thu hồi webhook trong Slack.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        SectionCard("Forwarding") {
            SwitchRow("Bật forwarding", s.forwardingEnabled, enabled = s.hasWebhook || s.forwardingEnabled) { on ->
                if (on && s.filterMode == FilterMode.BLACKLIST && !s.allAppsAcknowledged) {
                    showAck = true
                } else {
                    vm.update { it.copy(forwardingEnabled = on) }
                }
            }
            if (!s.hasWebhook) Text("Cần lưu Webhook hợp lệ trước khi bật.", style = MaterialTheme.typography.bodySmall)
            SwitchRow("Bỏ qua notification đang chạy nền (ongoing)", s.ignoreOngoing) { v ->
                vm.update { it.copy(ignoreOngoing = v) }
            }
            SwitchRow("Giữ app chạy nền (Foreground Service)", s.keepAliveEnabled) { v ->
                vm.update { it.copy(keepAliveEnabled = v) }
            }
            Text(
                "Hiện notification cố định để Samsung/OEM ít “ngủ” process. Tốn chút pin; nên bật nếu hay mất notification. Sau reboot service tự khởi động lại nếu vẫn bật.",
                style = MaterialTheme.typography.bodySmall,
            )
        }

        SectionCard("Quyền riêng tư") {
            SwitchRow("Chỉ gửi tên app + thời gian (ẩn nội dung)", s.hideContent) { v ->
                vm.update { it.copy(hideContent = v) }
            }
            SwitchRow("Ẩn OTP (số 4–8 chữ số khi có từ khóa OTP/mã/xác thực)", s.maskOtp) { v ->
                vm.update { it.copy(maskOtp = v) }
            }
            SwitchRow("Che số điện thoại và email", s.maskContact) { v ->
                vm.update { it.copy(maskContact = v) }
            }
            Text(
                "Việc lọc diễn ra trước khi lưu vào Room, nên dữ liệu gốc không nằm trong queue. Nhận diện theo pattern nên có thể sót hoặc che nhầm.",
                style = MaterialTheme.typography.bodySmall,
            )
        }

        SectionCard("Bộ lọc ứng dụng") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = s.filterMode == FilterMode.BLACKLIST,
                    onClick = { vm.update { it.copy(filterMode = FilterMode.BLACKLIST) } },
                    label = { Text("Blacklist (${s.blacklist.size})") },
                )
                FilterChip(
                    selected = s.filterMode == FilterMode.WHITELIST,
                    onClick = { vm.update { it.copy(filterMode = FilterMode.WHITELIST) } },
                    label = { Text("Whitelist (${s.whitelist.size})") },
                )
            }
            Text(
                if (s.filterMode == FilterMode.BLACKLIST) {
                    "Blacklist: chuyển tiếp mọi app TRỪ các package bên dưới."
                } else {
                    "Whitelist: CHỈ chuyển tiếp các app được chọn bên dưới."
                },
                style = MaterialTheme.typography.bodySmall,
            )
            if (s.filterMode == FilterMode.WHITELIST && s.whitelist.isEmpty()) {
                Text(
                    "⚠️ Whitelist đang trống — sẽ không có notification nào được chuyển tiếp cho đến khi bạn chọn ít nhất 1 app.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            OutlinedButton(
                onClick = {
                    vm.loadInstalledApps()
                    showAppPicker = true
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Chọn từ ứng dụng đã cài trên máy")
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = newPkg,
                    onValueChange = { newPkg = it.trim() },
                    label = { Text("Hoặc nhập package: vd com.zing.zalo") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    enabled = newPkg.isNotBlank(),
                    onClick = {
                        vm.update { cur ->
                            if (cur.filterMode == FilterMode.BLACKLIST) cur.copy(blacklist = cur.blacklist + newPkg)
                            else cur.copy(whitelist = cur.whitelist + newPkg)
                        }
                        newPkg = ""
                    },
                ) { Text("Thêm") }
            }
            if (activeFilterSet.isEmpty()) {
                Text(
                    if (s.filterMode == FilterMode.BLACKLIST) "Chưa chặn app nào (đang chuyển tiếp từ TẤT CẢ ứng dụng)."
                    else "Chưa chọn app nào trong whitelist.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            activeFilterSet.sorted().forEach { pkg ->
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(pkg, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    TextButton(onClick = {
                        vm.update { cur ->
                            if (cur.filterMode == FilterMode.BLACKLIST) cur.copy(blacklist = cur.blacklist - pkg)
                            else cur.copy(whitelist = cur.whitelist - pkg)
                        }
                    }) { Text("Bỏ") }
                }
            }
        }

        SectionCard("Lưu trữ cục bộ") {
            Text("Giữ event đã gửi thành công trong (ngày):")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1, 3, 7, 30).forEach { d ->
                    FilterChip(
                        selected = s.retentionDays == d,
                        onClick = { vm.update { it.copy(retentionDays = d) } },
                        label = { Text("$d") },
                    )
                }
            }
            OutlinedButton(onClick = { confirmQueue = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Xóa toàn bộ queue (chưa gửi)")
            }
            OutlinedButton(onClick = { confirmHistory = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Xóa lịch sử cục bộ (đã gửi + lỗi)")
            }
        }

        SectionCard("Giới thiệu") {
            Text("GSM Notification Gateway (GNG)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
                "Phiên bản ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "Biến điện thoại Android thành notification gateway: đọc notification qua NotificationListenerService và chuyển đến Slack Incoming Webhook. Không cần VPS hay backend.",
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                "Webhook được mã hóa bằng Android Keystore (AES-GCM). Không hardcode, không ghi log URL. Dữ liệu nhạy cảm không được backup.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Guide(
            "Hướng dẫn cấp Notification Access",
            "1. Bấm “Cấp Notification Access” ở Tổng quan.\n2. Chọn GSM Notification Gateway và bật công tắc.\n3. Android sẽ cảnh báo quyền nhạy cảm; chọn Cho phép.\n\nNếu mục bị mờ (app cài từ APK ngoài Play Store): Cài đặt → Ứng dụng → GSM Notification Gateway → ⋮ → Cho phép cài đặt bị hạn chế, rồi làm lại.",
        )
        Guide(
            "Hướng dẫn Samsung (One UI) chống bị ngủ",
            "• Cài đặt → Ứng dụng → GSM Notification Gateway → Pin → chọn “Không hạn chế”.\n• Cài đặt → Chăm sóc thiết bị → Pin → Giới hạn sử dụng nền: tắt “Đưa ứng dụng không dùng vào chế độ ngủ”; xóa app khỏi “Ứng dụng ngủ sâu” và “Ứng dụng ngủ”.\n• Dữ liệu di động → cho phép “Dữ liệu nền”, tắt “Tiết kiệm dữ liệu” cho app.\n• Không vuốt-đóng bằng “Buộc dừng”: Android sẽ ngắt service cho tới khi bạn mở lại app.",
        )
        OutlinedButton(
            onClick = {
                ctx.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Mở cài đặt ứng dụng") }
        OutlinedButton(
            onClick = {
                ctx.startActivity(
                    Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Mở cài đặt tối ưu pin") }
    }

    if (showAppPicker) {
        AppPickerDialog(
            mode = s.filterMode,
            apps = installedApps,
            loading = appsLoading,
            selectedPackages = activeFilterSet,
            onToggle = { pkg, checked ->
                vm.update { cur ->
                    if (cur.filterMode == FilterMode.BLACKLIST) {
                        cur.copy(blacklist = if (checked) cur.blacklist + pkg else cur.blacklist - pkg)
                    } else {
                        cur.copy(whitelist = if (checked) cur.whitelist + pkg else cur.whitelist - pkg)
                    }
                }
            },
            onDismiss = { showAppPicker = false },
        )
    }

    if (showAck) {
        ConfirmDialog(
            "Chuyển tiếp từ tất cả ứng dụng?",
            "Notification có thể chứa OTP, nội dung ngân hàng và tin nhắn riêng tư. Khi bật, mọi thông báo (trừ app trong blacklist) sẽ được gửi lên Slack channel của bạn. Hãy cân nhắc bật “Ẩn OTP”, “Che số điện thoại/email” hoặc chuyển sang Whitelist.",
            onConfirm = { vm.update { it.copy(allAppsAcknowledged = true, forwardingEnabled = true) } },
            onDismiss = { showAck = false },
        )
    }
    if (confirmQueue) ConfirmDialog("Xóa queue?", "Các event chưa gửi sẽ bị xóa vĩnh viễn và không được gửi lên Slack.", { vm.clearQueue() }, { confirmQueue = false })
    if (confirmHistory) ConfirmDialog("Xóa lịch sử?", "Event đã gửi và event lỗi sẽ bị xóa khỏi máy. Tin đã gửi trên Slack không bị ảnh hưởng.", { vm.clearHistory() }, { confirmHistory = false })
}

@Composable
private fun AppPickerDialog(
    mode: FilterMode,
    apps: List<InstalledApp>,
    loading: Boolean,
    selectedPackages: Set<String>,
    onToggle: (String, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var showSystem by remember { mutableStateOf(false) }

    val filtered = remember(apps, query, showSystem) {
        val q = query.trim()
        apps.filter { app ->
            (showSystem || !app.isSystem || app.packageName in selectedPackages) &&
                (q.isEmpty() || app.appName.contains(q, ignoreCase = true) || app.packageName.contains(q, ignoreCase = true))
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (mode == FilterMode.BLACKLIST) "Chọn app vào Blacklist"
                else "Chọn app vào Whitelist",
            )
        },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Tìm tên app hoặc package…") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                SwitchRow("Hiện app hệ thống", showSystem) { showSystem = it }
                if (loading) {
                    Row(
                        Modifier.fillMaxWidth().padding(24.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(12.dp))
                        Text("Đang tải danh sách ứng dụng…")
                    }
                } else {
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                        items(filtered, key = { it.packageName }) { app ->
                            val checked = app.packageName in selectedPackages
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { onToggle(app.packageName, !checked) }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { onToggle(app.packageName, it) },
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        app.appName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        app.packageName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Xong (${selectedPackages.size})") }
        },
    )
}
