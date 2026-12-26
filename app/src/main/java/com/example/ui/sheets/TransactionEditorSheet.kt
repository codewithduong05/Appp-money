package com.example.ui.sheets

import android.app.DatePickerDialog
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BudgetAlertStatus
import com.example.data.model.CategoryEntity
import com.example.data.model.CategoryType
import com.example.data.model.TransactionEntity
import com.example.data.model.TransactionType
import com.example.data.model.WalletEntity
import com.example.ui.components.CategoryIconBadge
import com.example.ui.state.BudgetImpactPreview
import com.example.ui.theme.AppTheme
import com.example.ui.util.formatShortDate
import com.example.ui.util.formatVnd
import com.example.ui.util.formatVndCompact
import com.example.ui.util.iconForKey
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TransactionEditorSheet(
    editingTransaction: TransactionEntity?,
    wallets: List<WalletEntity>,
    categories: List<CategoryEntity>,
    defaultWalletId: Long?,
    onPreviewBudgetImpact: (categoryId: Long?, amount: Long, timestamp: Long, editingTxId: Long?) -> BudgetImpactPreview?,
    onSave: (
        existingId: Long,
        type: TransactionType,
        amount: Long,
        walletId: Long,
        toWalletId: Long?,
        categoryId: Long?,
        note: String,
        timestamp: Long
    ) -> Unit,
    onDelete: ((TransactionEntity) -> Unit)?,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val finance = AppTheme.financeColors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var type by remember {
        mutableStateOf(
            editingTransaction?.let { TransactionType.valueOf(it.type) } ?: TransactionType.EXPENSE
        )
    }
    var amountDigits by remember {
        mutableStateOf(editingTransaction?.amount?.takeIf { it > 0L }?.toString().orEmpty())
    }
    val parsedAmount = amountDigits.toLongOrNull() ?: 0L

    var selectedWalletId by remember {
        mutableLongStateOf(
            editingTransaction?.walletId
                ?: defaultWalletId
                ?: wallets.firstOrNull()?.id
                ?: 0L
        )
    }
    var selectedToWalletId by remember {
        mutableLongStateOf(
            editingTransaction?.toWalletId
                ?: wallets.firstOrNull { it.id != selectedWalletId }?.id
                ?: wallets.firstOrNull()?.id
                ?: 0L
        )
    }

    val filteredCategories = remember(categories, type) {
        when (type) {
            TransactionType.EXPENSE -> categories.filter { it.type == CategoryType.EXPENSE.name }
            TransactionType.INCOME -> categories.filter { it.type == CategoryType.INCOME.name }
            TransactionType.TRANSFER -> emptyList()
        }
    }

    var selectedCategoryId by remember(type) {
        mutableStateOf(
            editingTransaction?.categoryId?.takeIf { id -> filteredCategories.any { it.id == id } }
                ?: filteredCategories.firstOrNull()?.id
        )
    }

    var note by remember { mutableStateOf(editingTransaction?.note.orEmpty()) }
    var timestamp by remember { mutableLongStateOf(editingTransaction?.timestamp ?: System.currentTimeMillis()) }

    val budgetImpact = remember(type, selectedCategoryId, parsedAmount, timestamp) {
        if (type == TransactionType.EXPENSE) {
            onPreviewBudgetImpact(selectedCategoryId, parsedAmount, timestamp, editingTransaction?.id)
        } else {
            null
        }
    }

    val canSave = parsedAmount > 0L && selectedWalletId != 0L && when (type) {
        TransactionType.TRANSFER -> selectedToWalletId != 0L && selectedToWalletId != selectedWalletId
        else -> selectedCategoryId != null
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (editingTransaction == null) "Thêm giao dịch" else "Sửa giao dịch",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (editingTransaction != null && onDelete != null) {
                    IconButton(
                        onClick = {
                            onDelete(editingTransaction)
                            onDismiss()
                        },
                        modifier = Modifier.testTag("delete_transaction_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Xóa giao dịch",
                            tint = finance.expense
                        )
                    }
                }
            }

            // Segmented Type Switcher
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TransactionType.entries.forEach { entry ->
                    val selected = type == entry
                    val chipColor = when {
                        !selected -> Color.Transparent
                        entry == TransactionType.EXPENSE -> finance.expense
                        entry == TransactionType.INCOME -> finance.income
                        else -> finance.transfer
                    }
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .testTag("tx_type_${entry.name.lowercase()}")
                            .clickable { type = entry },
                        shape = RoundedCornerShape(10.dp),
                        color = chipColor
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = entry.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Amount Input
            OutlinedTextField(
                value = amountDigits,
                onValueChange = { raw ->
                    amountDigits = raw.filter { it.isDigit() }.take(12)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tx_amount_input"),
                label = { Text("Số tiền (VND)") },
                placeholder = { Text("0") },
                supportingText = {
                    if (parsedAmount > 0L) {
                        Text(
                            text = formatVnd(parsedAmount),
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                },
                suffix = { Text("₫", fontWeight = FontWeight.Bold) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = finance.cardBorder
                )
            )

            // Quick amount add chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(20_000L to "+20k", 50_000L to "+50k", 100_000L to "+100k", 500_000L to "+500k").forEach { (inc, label) ->
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                amountDigits = ((parsedAmount + inc).coerceAtMost(999_999_999_999L)).toString()
                            },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // LIVE BUDGET IMPACT ALERT BANNER (appears immediately while typing!)
            AnimatedVisibility(
                visible = budgetImpact != null,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                budgetImpact?.let { impact ->
                    val (bg, border, accent, icon, text) = when (impact.projectedStatus) {
                        BudgetAlertStatus.EXCEEDED -> Quint(
                            finance.expenseSoft,
                            finance.expenseBorder,
                            finance.expense,
                            Icons.Rounded.Error,
                            "Cảnh báo: vượt hạn mức ${impact.categoryName} ${formatVnd(-impact.remainingAfter)} (${impact.projectedPercent}%)"
                        )
                        BudgetAlertStatus.WARNING -> Quint(
                            finance.warningSoft,
                            finance.warningBorder,
                            finance.warning,
                            Icons.Rounded.WarningAmber,
                            "Sắp vượt ngân sách ${impact.categoryName}: đạt ${impact.projectedPercent}% · còn ${formatVnd(impact.remainingAfter)}"
                        )
                        BudgetAlertStatus.SAFE -> Quint(
                            finance.safeSoft,
                            finance.safe.copy(alpha = 0.35f),
                            finance.safe,
                            Icons.Rounded.CheckCircle,
                            "An toàn · ${impact.categoryName} sẽ dùng ${impact.projectedPercent}% · còn ${formatVnd(impact.remainingAfter)}"
                        )
                    }
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tx_budget_impact_alert"),
                        shape = RoundedCornerShape(14.dp),
                        color = bg,
                        border = BorderStroke(1.dp, border)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = text,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = accent
                            )
                        }
                    }
                }
            }

            // Category picker (hidden for transfers)
            if (type != TransactionType.TRANSFER) {
                Text(
                    text = "Danh mục",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    filteredCategories.forEach { cat ->
                        val isSelected = selectedCategoryId == cat.id
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { selectedCategoryId = cat.id },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CategoryIconBadge(
                                    iconKey = cat.iconKey,
                                    colorHex = cat.colorHex,
                                    size = 28.dp,
                                    iconSize = 15.dp,
                                    cornerRadius = 8.dp
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = cat.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Wallet picker
            Text(
                text = if (type == TransactionType.TRANSFER) "Từ ví" else "Ví",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(wallets, key = { it.id }) { wallet ->
                    FilterChip(
                        selected = selectedWalletId == wallet.id,
                        onClick = { selectedWalletId = wallet.id },
                        leadingIcon = {
                            Icon(
                                imageVector = iconForKey(wallet.iconKey),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = {
                            Text("${wallet.name} (${formatVndCompact(wallet.balance)})")
                        },
                        shape = RoundedCornerShape(50),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )
                }
            }

            if (type == TransactionType.TRANSFER) {
                Text(
                    text = "Đến ví",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(wallets.filter { it.id != selectedWalletId }, key = { it.id }) { wallet ->
                        FilterChip(
                            selected = selectedToWalletId == wallet.id,
                            onClick = { selectedToWalletId = wallet.id },
                            leadingIcon = {
                                Icon(
                                    imageVector = iconForKey(wallet.iconKey),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(wallet.name) },
                            shape = RoundedCornerShape(50)
                        )
                    }
                }
            }

            // Date selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = false,
                    onClick = { timestamp = System.currentTimeMillis() },
                    label = { Text("Hôm nay") },
                    shape = RoundedCornerShape(50)
                )
                FilterChip(
                    selected = false,
                    onClick = {
                        val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
                        timestamp = cal.timeInMillis
                    },
                    label = { Text("Hôm qua") },
                    shape = RoundedCornerShape(50)
                )
                FilterChip(
                    selected = true,
                    onClick = {
                        val cal = Calendar.getInstance().apply { timeInMillis = timestamp }
                        DatePickerDialog(
                            context,
                            { _, y, m, d ->
                                val picked = Calendar.getInstance().apply {
                                    set(y, m, d, 12, 0, 0)
                                    set(Calendar.MILLISECOND, 0)
                                }
                                timestamp = picked.timeInMillis
                            },
                            cal.get(Calendar.YEAR),
                            cal.get(Calendar.MONTH),
                            cal.get(Calendar.DAY_OF_MONTH)
                        ).show()
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.CalendarToday,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                    },
                    label = { Text(formatShortDate(timestamp)) },
                    shape = RoundedCornerShape(50)
                )
            }

            // Note input
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tx_note_input"),
                label = { Text("Ghi chú (không bắt buộc)") },
                placeholder = { Text("Ví dụ: Cơm trưa, Đổ xăng...") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = finance.cardBorder
                )
            )

            // Save Button
            Button(
                onClick = {
                    onSave(
                        editingTransaction?.id ?: 0L,
                        type,
                        parsedAmount,
                        selectedWalletId,
                        if (type == TransactionType.TRANSFER) selectedToWalletId else null,
                        if (type == TransactionType.TRANSFER) null else selectedCategoryId,
                        note,
                        timestamp
                    )
                    onDismiss()
                },
                enabled = canSave,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("tx_save_button"),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary
                ),
                contentPadding = PaddingValues(vertical = 12.dp)
            ) {
                Text(
                    text = if (editingTransaction == null) "Lưu giao dịch" else "Cập nhật giao dịch",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

private data class Quint<A, B, C, D, E>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
    val fifth: E
)
