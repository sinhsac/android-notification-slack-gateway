package com.gng.gateway.ui.history

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gng.gateway.data.local.NotificationEventEntity
import com.gng.gateway.domain.model.EventStatus
import com.gng.gateway.ui.MainViewModel
import com.gng.gateway.ui.StatusBadge
import com.gng.gateway.ui.formatTime
import com.gng.gateway.ui.statusLabel

@Composable
fun HistoryScreen(vm: MainViewModel) {
    val ctx = LocalContext.current
    val events by vm.events.collectAsState()
    val filter by vm.filter.collectAsState()
    val query by vm.searchQuery.collectAsState()
    val pending by vm.pending.collectAsState()
    val failed by vm.failed.collectAsState()
    var selected by remember { mutableStateOf<NotificationEventEntity?>(null) }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Lịch sử event",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 16.dp),
        )

        OutlinedTextField(
            value = query,
            onValueChange = { vm.searchQuery.value = it },
            placeholder = { Text("Tìm theo tên app, package, tiêu đề, nội dung…") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { vm.searchQuery.value = "" }) {
                        Icon(Icons.Filled.Clear, contentDescription = "Xóa tìm kiếm")
                    }
                }
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = filter == null, onClick = { vm.filter.value = null }, label = { Text("Tất cả") })
            EventStatus.entries.forEach { st ->
                FilterChip(selected = filter == st, onClick = { vm.filter.value = st }, label = { Text(statusLabel(st)) })
            }
        }

        if (failed > 0 || pending > 0) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (failed > 0) {
                    OutlinedButton(onClick = { vm.retryAllFailed() }) { Text("Retry $failed lỗi") }
                }
                if (pending > 0) {
                    OutlinedButton(onClick = { vm.flushQueueNow() }) { Text("Gửi ngay ($pending)") }
                }
            }
        }

        if (events.isEmpty()) {
            Text(
                if (query.isNotBlank()) "Không tìm thấy event khớp \"$query\"." else "Chưa có event nào.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(events, key = { it.id }) { e ->
                Card(Modifier.fillMaxWidth().clickable { selected = e }) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(e.appName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            StatusBadge(e.status)
                        }
                        if (!e.title.isNullOrBlank()) {
                            Text(e.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                        }
                        val preview = e.bigText ?: e.content
                        if (!preview.isNullOrBlank()) {
                            Text(preview, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                        }
                        if (e.status == EventStatus.FAILED && !e.lastError.isNullOrBlank()) {
                            Text(
                                e.lastError,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "${formatTime(e.occurredAt)} · retry ${e.retryCount}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (e.status == EventStatus.FAILED) {
                                TextButton(onClick = { vm.retry(e.id) }) { Text("Retry") }
                            }
                        }
                    }
                }
            }
        }
    }

    selected?.let { e ->
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(e.appName) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Package: ${e.packageName}")
                    Text("Trạng thái: ${statusLabel(e.status)} (retry ${e.retryCount})")
                    Text("Thời gian: ${formatTime(e.occurredAt)}")
                    e.title?.let { Text("Title: $it") }
                    e.content?.let { Text("Text: $it") }
                    e.bigText?.let { Text("Big text: $it") }
                    e.subText?.let { Text("Sub text: $it") }
                    e.category?.let { Text("Category: $it") }
                    Text("Key: ${e.notificationKey}")
                    e.groupKey?.let { Text("Group: $it") }
                    Text("Ongoing: ${e.isOngoing} · Clearable: ${e.isClearable}")
                    Text("Đã gửi lúc: ${formatTime(e.sentAt)}")
                    e.lastError?.let { Text("Lỗi: $it", color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                Row {
                    TextButton(onClick = {
                        val summary = buildString {
                            appendLine("App: ${e.appName} (${e.packageName})")
                            appendLine("Status: ${e.status} (retry ${e.retryCount})")
                            appendLine("Time: ${formatTime(e.occurredAt)}")
                            e.title?.let { appendLine("Title: $it") }
                            (e.bigText ?: e.content)?.let { appendLine("Content: $it") }
                            e.lastError?.let { appendLine("Error: $it") }
                        }
                        val cm = ctx.getSystemService(ClipboardManager::class.java)
                        cm?.setPrimaryClip(ClipData.newPlainText("GNG Event", summary))
                        Toast.makeText(ctx, "Đã sao chép chi tiết event", Toast.LENGTH_SHORT).show()
                    }) { Text("Copy") }
                    if (e.status == EventStatus.FAILED) {
                        TextButton(onClick = { vm.retry(e.id); selected = null }) { Text("Retry") }
                    }
                    TextButton(onClick = { vm.delete(e.id); selected = null }) { Text("Xóa") }
                    TextButton(onClick = { selected = null }) { Text("Đóng") }
                }
            },
        )
    }
}
