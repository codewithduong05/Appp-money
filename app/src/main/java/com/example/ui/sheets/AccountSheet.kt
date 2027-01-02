package com.example.ui.sheets

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.auth.AuthState
import com.example.data.sync.LinkMode
import com.example.ui.components.AppSheet
import com.example.ui.components.ConfirmDialog
import com.example.ui.components.OutlinedCard
import com.example.ui.components.SectionTitle
import com.example.ui.components.StatusBanner
import com.example.ui.theme.AppTheme
import com.example.ui.util.formatDateTime
import com.example.ui.viewmodel.AccountUiState
import com.example.ui.viewmodel.CloudTask

interface AccountActions {
    fun signIn()
    fun signOut()
    fun dismissAuthError()
    fun backupNow(replaceForeign: Boolean)
    fun cancelReplace()
    fun prepareRestore()
    fun confirmRestore()
    fun cancelRestore()
    fun setAutoBackup(enabled: Boolean)
    fun enableSync()
    fun linkWith(mode: LinkMode)
    fun cancelLink()
    fun disableSync()
    fun syncNow()
    fun retry(task: CloudTask)
    fun restoreConflict(id: Long)
    fun acceptConflict(id: Long)
    fun refreshBackupInfo()
}

@Composable
fun AccountSheet(state: AccountUiState, actions: AccountActions, onDismiss: () -> Unit) {
    AppSheet(title = "Tài khoản & sao lưu", onDismiss = onDismiss) { AccountContent(state, actions) }
    AccountDialogs(state, actions)
}

@Composable
fun ColumnScope.AccountContent(state: AccountUiState, actions: AccountActions) {
    if (state.user == null) SignedOutCard(state, actions) else {
        IdentityCard(state, actions)
        ProgressAndNotice(state, actions)
        BackupCard(state, actions)
        SyncCard(state, actions)
        ConflictList(state, actions)
    }
}

@Composable
private fun SignedOutCard(state: AccountUiState, actions: AccountActions) {
    val signingIn = state.auth == AuthState.Authenticating
    OutlinedCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            StatusLine(Icons.Rounded.CloudOff, "Chưa đăng nhập", ok = false)
            Text(
                "Mọi dữ liệu đang được lưu trên máy này. Đăng nhập Google để tạo bản sao lưu trên đám mây và " +
                    "đồng bộ nhiều thiết bị. Việc đăng nhập không tải lên, xóa hay thay đổi dữ liệu nào.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            (state.auth as? AuthState.Error)?.let { StatusBanner(it.message, isError = true, modifier = Modifier.testTag("auth_error")) }
            if (state.auth == AuthState.NotConfigured) {
                StatusBanner("Bản cài đặt này chưa có cấu hình Firebase nên chỉ dùng được ngoại tuyến.", isError = true)
            } else {
                Button(
                    onClick = actions::signIn, enabled = !signingIn,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("google_sign_in_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (signingIn) {
                        ButtonSpinner()
                        Text("Đang kết nối Google...")
                    } else {
                        Icon(Icons.Rounded.AccountCircle, null, Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (state.auth is AuthState.Error) "Thử đăng nhập lại" else "Đăng nhập bằng Google", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun IdentityCard(state: AccountUiState, actions: AccountActions) {
    var confirmSignOut by remember { mutableStateOf(false) }
    val user = state.user ?: return
    OutlinedCard {
        Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.AccountCircle, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    user.displayName ?: "Tài khoản Google", style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                user.email?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                StatusLine(
                    if (state.isOnline) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                    if (state.isOnline) "Firebase: đã đăng nhập" else "Ngoại tuyến",
                    ok = state.isOnline
                )
            }
            TextButton(onClick = { confirmSignOut = true }, enabled = !state.isBusy, modifier = Modifier.testTag("google_sign_out_button")) {
                Text("Đăng xuất", color = AppTheme.financeColors.expense)
            }
        }
    }
    if (confirmSignOut) {
        ConfirmDialog(
            title = "Đăng xuất?",
            text = "Dữ liệu trên máy và bản sao lưu trên đám mây đều được giữ nguyên." +
                if (state.syncEnabled) " Đồng bộ sẽ tạm dừng cho đến khi bạn đăng nhập lại." else "",
            confirmLabel = "Đăng xuất",
            onConfirm = { confirmSignOut = false; actions.signOut() },
            onDismiss = { confirmSignOut = false }
        )
    }
}

@Composable
private fun ProgressAndNotice(state: AccountUiState, actions: AccountActions) {
    state.task?.let { task ->
        Column(
            Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }.testTag("cloud_progress"),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val progress = state.progress
            val label = progress?.step ?: task.label
            val counter = if (progress != null && progress.total > 0) " (${progress.done}/${progress.total})" else "..."
            Text(label + counter, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            if (progress != null && progress.total > 0) {
                LinearProgressIndicator(progress = { (progress.done.toFloat() / progress.total).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
            } else {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
    }
    state.notice?.let { notice ->
        StatusBanner(notice.message, notice.isError, Modifier.testTag("cloud_notice")) {
            notice.retry?.let { task ->
                TextButton(onClick = { actions.retry(task) }, enabled = !state.isBusy, modifier = Modifier.testTag("cloud_retry")) { Text("Thử lại") }
            }
        }
    }
}

@Composable
private fun BackupCard(state: AccountUiState, actions: AccountActions) {
    SectionTitle("Sao lưu")
    OutlinedCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val backup = state.backup
            when {
                !state.backupKnown -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Chưa kiểm tra được bản sao lưu trên máy chủ.", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = actions::refreshBackupInfo) { Text("Kiểm tra") }
                }
                backup == null -> Text("Tài khoản này chưa có bản sao lưu nào.", style = MaterialTheme.typography.bodyMedium)
                else -> Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Bản sao lưu gần nhất: ${formatDateTime(backup.completedAt)}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text("Từ ${backup.deviceName}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(backup.counts.describe(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (backup != null && state.backupIsForeign) {
                StatusBanner(
                    "Bản này được tạo từ thiết bị hoặc lần cài đặt khác. Hãy khôi phục trước nếu bạn vừa đổi máy.",
                    isError = false, isWarning = true, modifier = Modifier.testTag("restore_required")
                )
            }
            // The safe next step is the prominent one: restoring when this device has not seen the backup yet.
            val restoreFirst = backup != null && state.backupIsForeign
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CloudButton(
                    "Sao lưu", Icons.Rounded.CloudUpload, prominent = !restoreFirst, enabled = !state.isBusy,
                    busy = state.task == CloudTask.BACKUP, onClick = { actions.backupNow(false) },
                    modifier = Modifier.weight(1f).testTag("cloud_backup_now_button")
                )
                CloudButton(
                    "Khôi phục", Icons.Rounded.CloudDownload, prominent = restoreFirst, enabled = !state.isBusy && backup != null,
                    busy = state.task == CloudTask.RESTORE, onClick = actions::prepareRestore,
                    modifier = Modifier.weight(1f).testTag("cloud_restore_button")
                )
            }
            SwitchRow(
                "Tự động sao lưu hằng ngày", "Chỉ cập nhật bản do máy này tạo, không bao giờ ghi đè bản của máy khác",
                state.autoBackup, actions::setAutoBackup, "cloud_auto_backup_switch"
            )
        }
    }
}

@Composable
private fun CloudButton(
    label: String, icon: ImageVector, prominent: Boolean, enabled: Boolean, busy: Boolean, onClick: () -> Unit, modifier: Modifier
) {
    val content: @Composable RowScope.() -> Unit = {
        if (busy) ButtonSpinner() else Icon(icon, null, Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label)
    }
    val sized = modifier.heightIn(min = 48.dp)
    val shape = RoundedCornerShape(14.dp)
    if (prominent) Button(onClick, sized, enabled, shape, content = content)
    else OutlinedButton(onClick, sized, enabled, shape, content = content)
}

@Composable
private fun SyncCard(state: AccountUiState, actions: AccountActions) {
    var confirmOff by remember { mutableStateOf(false) }
    SectionTitle("Đồng bộ nhiều thiết bị")
    OutlinedCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (state.linkedToOtherAccount) {
                StatusBanner(
                    "Dữ liệu trên máy đang liên kết với một tài khoản khác. Bật đồng bộ ở đây sẽ chuyển liên kết sang tài khoản hiện tại.",
                    isError = true
                )
            }
            if (!state.syncEnabled) {
                Text(
                    "Giữ cùng một sổ trên nhiều máy. Thay đổi khi ngoại tuyến được gửi khi có mạng.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = actions::enableSync, enabled = !state.isBusy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("sync_enable_button"), shape = RoundedCornerShape(14.dp)
                ) { Text("Bật đồng bộ") }
            } else {
                StatusLine(
                    Icons.Rounded.Sync,
                    when {
                        state.failedChanges > 0 -> "${state.failedChanges} thay đổi chưa gửi được"
                        state.pendingChanges > 0 -> "${state.pendingChanges} thay đổi chờ gửi"
                        state.lastSyncAt == 0L -> "Chưa đồng bộ lần nào"
                        else -> "Đã đồng bộ"
                    },
                    ok = state.pendingChanges == 0 && state.lastSyncAt > 0L
                )
                if (state.lastSyncAt > 0L) {
                    Text("Lần gần nhất: ${formatDateTime(state.lastSyncAt)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = actions::syncNow, enabled = !state.isBusy,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("sync_now_button"), shape = RoundedCornerShape(14.dp)
                    ) { Text("Đồng bộ ngay") }
                    TextButton(
                        onClick = { confirmOff = true }, enabled = !state.isBusy,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("sync_disable_button")
                    ) { Text("Ngắt kết nối", color = AppTheme.financeColors.expense) }
                }
            }
        }
    }
    if (confirmOff) {
        ConfirmDialog(
            title = "Ngắt đồng bộ trên máy này?",
            text = "Dữ liệu trên máy và trên đám mây đều được giữ nguyên, nhưng các thay đổi sau đó không còn được chia sẻ.",
            confirmLabel = "Ngắt kết nối",
            onConfirm = { confirmOff = false; actions.disableSync() },
            onDismiss = { confirmOff = false }
        )
    }
}

@Composable
private fun ConflictList(state: AccountUiState, actions: AccountActions) {
    if (state.conflicts.isEmpty()) return
    SectionTitle("Xung đột đã tự xử lý (${state.conflicts.size})")
    OutlinedCard(Modifier.testTag("conflict_list")) {
        state.conflicts.take(20).forEachIndexed { index, conflict ->
            if (index > 0) HorizontalDivider(color = AppTheme.financeColors.cardBorder)
            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                Text(conflict.summary, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    "${conflict.resolution} · ${formatDateTime(conflict.createdAt)}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row {
                    TextButton(onClick = { actions.acceptConflict(conflict.id) }) { Text("Đồng ý") }
                    if (conflict.discardedJson != null) {
                        TextButton(onClick = { actions.restoreConflict(conflict.id) }) { Text("Dùng bản còn lại") }
                    }
                }
            }
        }
    }
}

@Composable
fun AccountDialogs(state: AccountUiState, actions: AccountActions) {
    state.confirmReplace?.let { existing ->
        ConfirmDialog(
            title = "Thay bản sao lưu trên đám mây?",
            text = "Đám mây đang có bản sao lưu từ ${existing.deviceName} lúc ${formatDateTime(existing.completedAt)} " +
                "(${existing.counts.describe()}) mà máy này chưa khôi phục. Nếu tiếp tục, bản đó sẽ bị thay bằng dữ liệu " +
                "hiện tại trên máy và không lấy lại được.",
            confirmLabel = "Thay thế",
            onConfirm = { actions.backupNow(true) },
            onDismiss = actions::cancelReplace
        )
    }
    state.restorePreview?.let { candidate ->
        ConfirmDialog(
            title = "Khôi phục bản sao lưu này?",
            text = buildString {
                append("Bản sao lưu: ${formatDateTime(candidate.meta.completedAt)} từ ${candidate.meta.deviceName}\n")
                append(candidate.snapshot.counts.describe())
                append("\n\nSẽ thay thế dữ liệu trên máy: ${candidate.localCounts.describe()}")
                if (candidate.warnings.isNotEmpty()) {
                    append("\n\nLưu ý:")
                    candidate.warnings.forEach { append("\n• $it") }
                }
                append("\n\nDữ liệu hiện tại được giữ thành bản dự phòng trên máy.")
                if (state.syncEnabled) append(" Đồng bộ sẽ tắt; bạn có thể bật lại sau khi kiểm tra.")
            },
            confirmLabel = "Khôi phục",
            onConfirm = actions::confirmRestore,
            onDismiss = actions::cancelRestore
        )
    }
    if (state.askLinkMode) LinkModeDialog(actions)
}

@Composable
private fun LinkModeDialog(actions: AccountActions) = AlertDialog(
    onDismissRequest = actions::cancelLink,
    title = { Text("Cả hai nơi đều có dữ liệu") },
    text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Chọn cách kết hợp dữ liệu trên máy với dữ liệu đồng bộ trên tài khoản. Trạng thái hiện tại của máy luôn được giữ thành bản dự phòng.")
            LinkOption("Gộp cả hai (khuyên dùng)", "Giữ mọi giao dịch của hai bên, không tạo bản trùng", "link_merge") { actions.linkWith(LinkMode.MERGE) }
            LinkOption("Dùng dữ liệu trên đám mây", "Thay dữ liệu trên máy này", "link_cloud") { actions.linkWith(LinkMode.USE_CLOUD) }
            LinkOption("Dùng dữ liệu trên máy này", "Xóa dữ liệu khác khỏi đám mây và các máy đã liên kết", "link_device") { actions.linkWith(LinkMode.USE_DEVICE) }
        }
    },
    confirmButton = {},
    dismissButton = { TextButton(onClick = actions::cancelLink) { Text("Hủy") } }
)

@Composable
private fun LinkOption(title: String, detail: String, tag: String, onClick: () -> Unit) = OutlinedButton(
    onClick = onClick, modifier = Modifier.fillMaxWidth().testTag(tag), shape = RoundedCornerShape(14.dp)
) {
    Column(Modifier.fillMaxWidth()) {
        Text(title, fontWeight = FontWeight.SemiBold)
        Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun StatusLine(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, ok: Boolean) {
    val tint = if (ok) AppTheme.financeColors.safe else MaterialTheme.colorScheme.onSurfaceVariant
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(icon, null, Modifier.size(16.dp), tint = tint)
        Text(text, style = MaterialTheme.typography.labelMedium, color = tint)
    }
}

@Composable
private fun ButtonSpinner() {
    CircularProgressIndicator(Modifier.size(18.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, strokeWidth = 2.dp)
    Spacer(Modifier.width(8.dp))
}

@Composable
fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit, tag: String) =
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onChange, modifier = Modifier.testTag(tag))
    }
