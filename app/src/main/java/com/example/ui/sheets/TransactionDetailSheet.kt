package com.example.ui.sheets

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.CategoryEntity
import com.example.data.model.TransactionEntity
import com.example.data.model.TransactionType
import com.example.data.model.WalletEntity
import com.example.ui.components.AppSheet
import com.example.ui.components.ConfirmDialog
import com.example.ui.components.OutlinedCard
import com.example.ui.state.categoryDisplayPath
import com.example.ui.theme.AppTheme
import com.example.ui.util.formatDateTime
import com.example.ui.util.formatVnd

@Composable
fun TransactionDetailSheet(
    tx: TransactionEntity,
    categories: Map<Long, CategoryEntity>,
    wallets: Map<Long, WalletEntity>,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onSaveTemplate: (String) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    var confirmDelete by remember { mutableStateOf(false) }
    var templateName by remember { mutableStateOf<String?>(null) }
    AppSheet(title = TransactionType.valueOf(tx.type).label, subtitle = formatDateTime(tx.timestamp), onDismiss = onDismiss) {
        TransactionDetailContent(
            tx, categories, wallets, onEdit, onDuplicate,
            onTemplate = { templateName = tx.note.ifBlank { categories[tx.categoryId]?.name ?: "Chuyển ví" }.take(40) },
            onDelete = { confirmDelete = true }
        )
    }
    if (confirmDelete) {
        ConfirmDialog(
            "Xóa giao dịch ${formatVnd(tx.amount)}?", "Số dư ví sẽ được tính lại. Bạn có thể hoàn tác ngay sau khi xóa.", "Xóa",
            { confirmDelete = false; onDelete() }, { confirmDelete = false }
        )
    }
    templateName?.let { name ->
        AlertDialog(
            onDismissRequest = { templateName = null },
            title = { Text("Lưu thành mẫu") },
            text = { OutlinedTextField(name, { templateName = it.take(40) }, label = { Text("Tên mẫu") }, singleLine = true) },
            confirmButton = { TextButton(onClick = { templateName = null; onSaveTemplate(name) }, enabled = name.isNotBlank()) { Text("Lưu") } },
            dismissButton = { TextButton(onClick = { templateName = null }) { Text("Hủy") } }
        )
    }
}

@Composable
fun ColumnScope.TransactionDetailContent(
    tx: TransactionEntity,
    categories: Map<Long, CategoryEntity>,
    wallets: Map<Long, WalletEntity>,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onTemplate: () -> Unit,
    onDelete: () -> Unit
) {
    val isTransfer = tx.type == TransactionType.TRANSFER.name
    val sign = when (tx.type) {
        TransactionType.EXPENSE.name -> "-"
        TransactionType.INCOME.name -> "+"
        else -> ""
    }
    Text(sign + formatVnd(tx.amount), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = colorOf(tx.type))
    OutlinedCard {
        if (!isTransfer) DetailRow("Danh mục", categoryDisplayPath(categories[tx.categoryId], categories))
        DetailRow(if (isTransfer) "Từ ví" else "Ví", wallets[tx.walletId]?.name ?: "Không rõ")
        if (isTransfer) DetailRow("Đến ví", wallets[tx.toWalletId]?.name ?: "Không rõ")
        DetailRow("Ghi chú", tx.note.ifBlank { "Không có" }, last = true)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        DetailButton(Icons.Rounded.ContentCopy, "Nhân bản", "tx_duplicate", Modifier.weight(1f), onDuplicate)
        DetailButton(Icons.Rounded.FlashOn, "Lưu mẫu", "tx_save_template", Modifier.weight(1f), onTemplate)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(onClick = onDelete, modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("delete_transaction_button"), shape = RoundedCornerShape(14.dp)) {
            Icon(Icons.Rounded.DeleteOutline, null, Modifier.size(18.dp), tint = AppTheme.financeColors.expense)
            Spacer(Modifier.width(6.dp))
            Text("Xóa", color = AppTheme.financeColors.expense)
        }
        Button(onClick = onEdit, modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("tx_edit"), shape = RoundedCornerShape(14.dp)) {
            Icon(Icons.Rounded.Edit, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Sửa")
        }
    }
}

@Composable
private fun DetailButton(icon: ImageVector, label: String, tag: String, modifier: Modifier, onClick: () -> Unit) =
    OutlinedButton(onClick = onClick, modifier = modifier.heightIn(min = 48.dp).testTag(tag), shape = RoundedCornerShape(14.dp)) {
        Icon(icon, null, Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label)
    }

@Composable
private fun DetailRow(label: String, value: String, last: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.width(16.dp))
        Text(value, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End)
    }
    if (!last) HorizontalDivider(color = AppTheme.financeColors.cardBorder)
}
