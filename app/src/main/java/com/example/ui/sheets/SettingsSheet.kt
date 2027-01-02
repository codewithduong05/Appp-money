package com.example.ui.sheets

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.preferences.AppThemeMode
import com.example.data.preferences.DashboardWidget
import com.example.data.preferences.UserPreferences
import com.example.domain.TransactionValidator
import com.example.ui.components.ActionRow
import com.example.ui.components.AmountField
import com.example.ui.components.AppSheet
import com.example.ui.components.ConfirmDialog
import com.example.ui.components.OutlinedCard
import com.example.ui.components.SectionTitle
import com.example.ui.theme.AppTheme
import com.example.ui.util.formatDateTime
import com.example.ui.util.formatVnd
import com.example.ui.viewmodel.ExportFormat
import com.example.ui.viewmodel.ImportPreview
import java.io.File

/** Screens reachable from the settings. */
enum class SettingsDestination { ACCOUNT, WALLETS, CATEGORIES, RECURRING, GOALS, TEMPLATES, DASHBOARD, SAFETY_COPIES }

@Composable
fun SettingsSheet(
    themeMode: AppThemeMode,
    accountSummary: String,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    onOpen: (SettingsDestination) -> Unit,
    onExport: (ExportFormat) -> Unit,
    onImport: () -> Unit,
    onLoadSampleData: () -> Unit,
    onStartFresh: () -> Unit,
    onDismiss: () -> Unit
) {
    val finance = AppTheme.financeColors
    var confirmSample by remember { mutableStateOf(false) }
    var confirmFresh by remember { mutableStateOf(false) }

    AppSheet(title = "Cài đặt", onDismiss = onDismiss) {
        OutlinedCard {
            ActionRow(
                Icons.Rounded.Cloud, "Tài khoản & sao lưu", accountSummary,
                { onOpen(SettingsDestination.ACCOUNT) }, Modifier.testTag("settings_account")
            )
        }

        SectionTitle("Giao diện")
        Row(
            Modifier.fillMaxWidth().selectableGroup().clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            AppThemeMode.entries.forEach { mode ->
                val selected = themeMode == mode
                val tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                Surface(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                        .selectable(selected, role = Role.RadioButton) { onSelectThemeMode(mode) }
                        .testTag("theme_mode_${mode.storageValue}"),
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
                    shadowElevation = if (selected) 2.dp else 0.dp
                ) {
                    Column(
                        Modifier.heightIn(min = 48.dp).padding(vertical = 10.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            when (mode) {
                                AppThemeMode.SYSTEM -> Icons.Rounded.BrightnessAuto
                                AppThemeMode.LIGHT -> Icons.Rounded.LightMode
                                AppThemeMode.DARK -> Icons.Rounded.DarkMode
                            },
                            contentDescription = null, tint = tint, modifier = Modifier.size(20.dp)
                        )
                        Text(mode.label, style = MaterialTheme.typography.labelMedium, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, color = tint, textAlign = TextAlign.Center)
                    }
                }
            }
        }
        OutlinedCard {
            ActionRow(
                Icons.Rounded.Dashboard, "Trang tổng quan & nút nhập nhanh", "Chọn mục hiển thị, thứ tự và các số tiền gợi ý",
                { onOpen(SettingsDestination.DASHBOARD) }, Modifier.testTag("settings_dashboard")
            )
        }

        SectionTitle("Quản lý")
        OutlinedCard {
            val rows = listOf(
                Entry(SettingsDestination.WALLETS, Icons.Rounded.AccountBalanceWallet, "Ví tiền", "Thêm, sửa số dư, chọn ví mặc định"),
                Entry(SettingsDestination.CATEGORIES, Icons.Rounded.Category, "Danh mục cha & con", "Tên, biểu tượng, màu sắc"),
                Entry(SettingsDestination.RECURRING, Icons.Rounded.EventRepeat, "Giao dịch định kỳ", "Tiền nhà, lương, hóa đơn tự ghi khi đến hạn"),
                Entry(SettingsDestination.GOALS, Icons.Rounded.Savings, "Mục tiêu tiết kiệm", "Theo dõi số tiền cần để dành"),
                Entry(SettingsDestination.TEMPLATES, Icons.Rounded.FlashOn, "Mẫu giao dịch", "Các mẫu đã lưu để nhập nhanh")
            )
            rows.forEachIndexed { index, row ->
                if (index > 0) HorizontalDivider(color = finance.cardBorder)
                ActionRow(row.icon, row.title, row.subtitle, { onOpen(row.destination) }, Modifier.testTag("settings_${row.destination.name.lowercase()}"))
            }
        }

        SectionTitle("Tệp & dữ liệu")
        OutlinedCard {
            ExportFormat.entries.forEach { format ->
                ActionRow(
                    Icons.Rounded.FileUpload, "Xuất ${format.label}",
                    if (format == ExportFormat.JSON) "Toàn bộ dữ liệu, dùng để khôi phục" else "Danh sách giao dịch, UTF-8",
                    { onExport(format) }, Modifier.testTag("settings_export_${format.extension}")
                )
                HorizontalDivider(color = finance.cardBorder)
            }
            ActionRow(Icons.Rounded.FileDownload, "Nhập tệp JSON", "Xem trước rồi mới thay dữ liệu", onImport, Modifier.testTag("settings_import"))
            HorizontalDivider(color = finance.cardBorder)
            ActionRow(
                Icons.Rounded.History, "Bản dự phòng trên máy", "Lấy lại dữ liệu trước lần khôi phục gần đây",
                { onOpen(SettingsDestination.SAFETY_COPIES) }, Modifier.testTag("settings_safety_copies")
            )
            HorizontalDivider(color = finance.cardBorder)
            ActionRow(
                Icons.Rounded.Refresh, "Nạp dữ liệu mẫu", "Thay dữ liệu hiện tại bằng dữ liệu minh họa",
                { confirmSample = true }, Modifier.testTag("settings_reset_demo"), finance.warning
            )
            HorizontalDivider(color = finance.cardBorder)
            ActionRow(
                Icons.Rounded.DeleteForever, "Xóa hết & bắt đầu lại", "Chỉ giữ danh mục mặc định và một ví trống",
                { confirmFresh = true }, Modifier.testTag("settings_start_fresh"), finance.expense
            )
        }
    }

    val safety = " Dữ liệu hiện tại được giữ thành bản dự phòng trên máy, và đồng bộ (nếu đang bật) sẽ tắt để không ảnh hưởng thiết bị khác."
    if (confirmSample) {
        ConfirmDialog(
            "Thay bằng dữ liệu mẫu?", "Toàn bộ ví, giao dịch và ngân sách sẽ được thay bằng dữ liệu minh họa không có thật.$safety", "Thay thế",
            { confirmSample = false; onDismiss(); onLoadSampleData() }, { confirmSample = false }
        )
    }
    if (confirmFresh) {
        ConfirmDialog(
            "Xóa toàn bộ dữ liệu trên máy?", "Ví, giao dịch, ngân sách, mục tiêu và giao dịch định kỳ sẽ bị xóa khỏi máy này.$safety", "Xóa hết",
            { confirmFresh = false; onDismiss(); onStartFresh() }, { confirmFresh = false }
        )
    }
}

private data class Entry(
    val destination: SettingsDestination, val icon: androidx.compose.ui.graphics.vector.ImageVector, val title: String, val subtitle: String
)

@Composable
fun DashboardSettingsSheet(
    visible: List<DashboardWidget>,
    quickAmounts: List<Long>,
    onSaveWidgets: (List<DashboardWidget>) -> Unit,
    onSaveAmounts: (List<Long>) -> Unit,
    onDismiss: () -> Unit
) {
    var newAmount by remember { mutableStateOf("") }
    AppSheet(title = "Trang tổng quan", subtitle = "Số dư và cảnh báo ngân sách luôn hiển thị ở trên cùng", onDismiss = onDismiss) {
        SectionTitle("Mục hiển thị")
        OutlinedCard {
            (visible + (DashboardWidget.entries - visible.toSet())).forEachIndexed { index, widget ->
                val shown = widget in visible
                if (index > 0) HorizontalDivider(color = AppTheme.financeColors.cardBorder)
                Row(Modifier.padding(start = 16.dp, end = 12.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(widget.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    fun move(by: Int) {
                        val list = visible.toMutableList()
                        val from = list.indexOf(widget)
                        list.add(from + by, list.removeAt(from))
                        onSaveWidgets(list)
                    }
                    IconButton(onClick = { move(-1) }, enabled = shown && index > 0) {
                        Icon(Icons.Rounded.ArrowUpward, "Chuyển ${widget.label} lên")
                    }
                    IconButton(onClick = { move(1) }, enabled = shown && index < visible.lastIndex) {
                        Icon(Icons.Rounded.ArrowDownward, "Chuyển ${widget.label} xuống")
                    }
                    Switch(
                        checked = shown,
                        onCheckedChange = { on -> onSaveWidgets(if (on) visible + widget else visible - widget) },
                        modifier = Modifier.testTag("widget_${widget.name.lowercase()}")
                    )
                }
            }
        }
        SectionTitle("Nút cộng nhanh số tiền (tối đa 4)")
        OutlinedCard {
            quickAmounts.forEachIndexed { index, amount ->
                if (index > 0) HorizontalDivider(color = AppTheme.financeColors.cardBorder)
                Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("+ ${formatVnd(amount)}", Modifier.weight(1f))
                    TextButton(onClick = { onSaveAmounts(quickAmounts - amount) }, enabled = quickAmounts.size > 1) { Text("Xóa") }
                }
            }
        }
        if (quickAmounts.size < 4) {
            val value = newAmount.toLongOrNull() ?: 0L
            AmountField(newAmount, { newAmount = it }, "Thêm số tiền")
            Button(
                onClick = { onSaveAmounts((quickAmounts + value).sorted()); newAmount = "" },
                enabled = value in 1L..TransactionValidator.MAX_AMOUNT && value !in quickAmounts,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(14.dp)
            ) { Text("Thêm") }
        }
        TextButton(onClick = {
            onSaveWidgets(DashboardWidget.entries)
            onSaveAmounts(UserPreferences.DEFAULT_QUICK_AMOUNTS)
        }) { Text("Đặt lại mặc định") }
    }
}

@Composable
fun SafetyCopiesSheet(copies: List<File>, onRestore: (File) -> Unit, onDismiss: () -> Unit) =
    AppSheet(
        title = "Bản dự phòng trên máy", onDismiss = onDismiss,
        subtitle = "Tự tạo trước mỗi lần khôi phục, nhập tệp, đặt lại hoặc bật đồng bộ. Giữ 5 bản gần nhất."
    ) {
        if (copies.isEmpty()) Text("Chưa có bản dự phòng nào.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        else OutlinedCard {
            copies.forEachIndexed { index, file ->
                if (index > 0) HorizontalDivider(color = AppTheme.financeColors.cardBorder)
                val at = file.nameWithoutExtension.toLongOrNull() ?: 0L
                ActionRow(Icons.Rounded.History, formatDateTime(at), "${file.length() / 1024 + 1} KB · chạm để xem trước", { onRestore(file) })
            }
        }
    }

@Composable
fun ImportPreviewDialog(preview: ImportPreview, onConfirm: () -> Unit, onDismiss: () -> Unit) = ConfirmDialog(
    title = "Khôi phục từ ${preview.source}?",
    text = buildString {
        append("Nội dung: ${preview.result.snapshot.counts.describe()}")
        append("\n\nSẽ thay thế dữ liệu trên máy: ${preview.localCounts.describe()}")
        if (preview.result.warnings.isNotEmpty()) append("\n\nLưu ý:" + preview.result.warnings.joinToString("") { "\n• $it" })
        append("\n\nDữ liệu hiện tại được giữ thành bản dự phòng trên máy. Đồng bộ (nếu đang bật) sẽ tắt.")
    },
    confirmLabel = "Khôi phục",
    onConfirm = onConfirm,
    onDismiss = onDismiss
)
