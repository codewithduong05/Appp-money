package com.example.ui.sheets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.BudgetAlertStatus
import com.example.data.model.BudgetEntity
import com.example.data.model.CategoryEntity
import com.example.data.model.CategoryType
import com.example.data.model.TransactionEntity
import com.example.data.model.WalletEntity
import com.example.ui.components.BudgetArcGauge
import com.example.ui.components.BudgetProgressBar
import com.example.ui.components.BudgetStatusBadge
import com.example.ui.components.CategoryIconBadge
import com.example.ui.components.ConfirmDialog
import com.example.ui.components.OutlinedCard
import com.example.ui.components.SectionTitle
import com.example.ui.state.BudgetMonth
import com.example.ui.components.TransactionRow
import com.example.ui.state.BudgetProgress
import com.example.ui.theme.AppTheme
import com.example.ui.util.formatVnd
import com.example.ui.util.formatVndCompact
import com.example.ui.util.formatYearMonthDisplay
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BudgetEditorSheet(
    yearMonth: String,
    categories: List<CategoryEntity>,
    existingBudget: BudgetEntity?,
    preselectedCategoryId: Long?,
    onSave: (
        id: Long,
        categoryId: Long,
        yearMonth: String,
        limitAmount: Long,
        alertThresholdPercent: Int,
        alertsEnabled: Boolean
    ) -> Unit,
    onDelete: ((Long) -> Unit)?,
    onDismiss: () -> Unit
) {
    val finance = AppTheme.financeColors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val expenseCategories = remember(categories) {
        categories.filter { it.type == CategoryType.EXPENSE.name }
    }

    var selectedCategoryId by remember {
        mutableStateOf(
            existingBudget?.categoryId
                ?: preselectedCategoryId
                ?: expenseCategories.firstOrNull()?.id
        )
    }
    var limitDigits by remember {
        mutableStateOf(existingBudget?.limitAmount?.toString().orEmpty())
    }
    var thresholdFloat by remember {
        mutableFloatStateOf((existingBudget?.alertThresholdPercent ?: 80).toFloat())
    }
    var alertsEnabled by remember {
        mutableStateOf(existingBudget?.alertsEnabled ?: true)
    }

    var confirmDelete by remember { mutableStateOf(false) }
    if (confirmDelete && existingBudget != null && onDelete != null) {
        DeleteBudgetDialog({ confirmDelete = false; onDelete(existingBudget.id); onDismiss() }, { confirmDelete = false })
    }
    val limitAmount = limitDigits.toLongOrNull() ?: 0L
    val thresholdPercent = ((thresholdFloat / 5f).roundToInt() * 5).coerceIn(50, 100)
    val warningAmount = if (limitAmount > 0L) (limitAmount * thresholdPercent) / 100L else 0L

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (existingBudget == null) "Đặt hạn mức ngân sách" else "Chỉnh sửa ngân sách",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = formatYearMonthDisplay(yearMonth),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (existingBudget != null && onDelete != null) {
                    IconButton(
                        onClick = { confirmDelete = true },
                        modifier = Modifier.testTag("delete_budget_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Xóa ngân sách",
                            tint = finance.expense
                        )
                    }
                }
            }

            val parentCats = remember(expenseCategories) { expenseCategories.filter { it.isParent } }
            val selectedCatObj = expenseCategories.firstOrNull { it.id == selectedCategoryId }
            val activeParentId = selectedCatObj?.parentId ?: selectedCatObj?.id ?: parentCats.firstOrNull()?.id
            val childCats = remember(expenseCategories, activeParentId) {
                expenseCategories.filter { it.parentId == activeParentId }
            }

            Text(
                text = "Danh mục chi tiêu (cha hoặc con)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                parentCats.forEach { cat ->
                    val isSelected = activeParentId == cat.id
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(enabled = existingBudget == null) {
                                selectedCategoryId = cat.id
                            },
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
                                size = 26.dp,
                                iconSize = 14.dp,
                                cornerRadius = 8.dp
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = cat.name,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            if (childCats.isNotEmpty() && existingBudget == null) {
                val parentName = parentCats.firstOrNull { it.id == activeParentId }?.name.orEmpty()
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, finance.cardBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Áp dụng cho cả nhóm hoặc chọn riêng 1 danh mục con:",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            androidx.compose.material3.FilterChip(
                                selected = selectedCategoryId == activeParentId,
                                onClick = { selectedCategoryId = activeParentId },
                                label = { Text("Cả nhóm $parentName") },
                                shape = RoundedCornerShape(50)
                            )
                            childCats.forEach { child ->
                                androidx.compose.material3.FilterChip(
                                    selected = selectedCategoryId == child.id,
                                    onClick = { selectedCategoryId = child.id },
                                    label = { Text(child.name) },
                                    shape = RoundedCornerShape(50)
                                )
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = limitDigits,
                onValueChange = { raw ->
                    limitDigits = raw.filter { it.isDigit() }.take(12)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("budget_limit_input"),
                label = { Text("Hạn mức tối đa (VND)") },
                placeholder = { Text("Ví dụ: 3000000") },
                supportingText = {
                    if (limitAmount > 0L) {
                        Text(
                            text = formatVnd(limitAmount),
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

            // Preset amounts
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    500_000L to "500k",
                    1_000_000L to "1tr",
                    2_000_000L to "2tr",
                    3_000_000L to "3tr",
                    5_000_000L to "5tr"
                ).forEach { (preset, label) ->
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { limitDigits = preset.toString() },
                        shape = RoundedCornerShape(10.dp),
                        color = if (limitAmount == preset) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (limitAmount == preset) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // Visual Alert Settings Card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, finance.cardBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = finance.warning,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "Cảnh báo trực quan",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Hiện nhãn màu cam/đỏ khi sắp hoặc đã vượt",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = alertsEnabled,
                            onCheckedChange = { alertsEnabled = it },
                            modifier = Modifier.testTag("budget_alert_switch")
                        )
                    }

                    if (alertsEnabled) {
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Ngưỡng cảnh báo sớm",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = if (warningAmount > 0L) {
                                    "$thresholdPercent% (${formatVndCompact(warningAmount)})"
                                } else {
                                    "$thresholdPercent%"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = finance.warning
                            )
                        }
                        Slider(
                            value = thresholdFloat,
                            onValueChange = { thresholdFloat = it },
                            valueRange = 50f..100f,
                            steps = 9,
                            colors = SliderDefaults.colors(
                                thumbColor = finance.warning,
                                activeTrackColor = finance.warning
                            ),
                            modifier = Modifier.testTag("budget_threshold_slider")
                        )
                    }
                }
            }

            Button(
                onClick = {
                    val catId = selectedCategoryId ?: return@Button
                    onSave(
                        existingBudget?.id ?: 0L,
                        catId,
                        yearMonth,
                        limitAmount,
                        thresholdPercent,
                        alertsEnabled
                    )
                    onDismiss()
                },
                enabled = selectedCategoryId != null && limitAmount > 0L,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("budget_save_button"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text(
                    text = if (existingBudget == null) "Lưu hạn mức" else "Cập nhật hạn mức",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BudgetDetailSheet(
    progress: BudgetProgress,
    wallets: Map<Long, WalletEntity>,
    /** Limits and spending of the same category in earlier months, newest first. */
    history: List<BudgetMonth>,
    onEditBudget: () -> Unit,
    onDeleteBudget: () -> Unit,
    onTransactionClick: (TransactionEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val finance = AppTheme.financeColors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var confirmDelete by remember { mutableStateOf(false) }
    if (confirmDelete) DeleteBudgetDialog({ confirmDelete = false; onDeleteBudget(); onDismiss() }, { confirmDelete = false })
    val statusColor = when (progress.status) {
        BudgetAlertStatus.EXCEEDED -> finance.expense
        BudgetAlertStatus.WARNING -> finance.warning
        BudgetAlertStatus.SAFE -> finance.safe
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CategoryIconBadge(
                    iconKey = progress.category.iconKey,
                    colorHex = progress.category.colorHex,
                    size = 48.dp,
                    iconSize = 24.dp
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = progress.category.name,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = formatYearMonthDisplay(progress.budget.yearMonth),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                BudgetStatusBadge(status = progress.status, percent = progress.percent)
            }

            // Gauge + Metrics
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BudgetArcGauge(
                        ratio = progress.ratio,
                        percent = progress.percent,
                        status = progress.status,
                        size = 104.dp
                    )
                    Spacer(Modifier.width(16.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Đã chi: ${formatVnd(progress.spentAmount)}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Hạn mức: ${formatVnd(progress.budget.limitAmount)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (progress.remainingAmount >= 0L) {
                                "Còn lại: ${formatVnd(progress.remainingAmount)}"
                            } else {
                                "Vượt mức: ${formatVnd(-progress.remainingAmount)}"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = statusColor
                        )
                        Text(
                            text = "Cảnh báo từ ${progress.budget.alertThresholdPercent}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            BudgetProgressBar(
                ratio = progress.ratio,
                thresholdPercent = progress.budget.alertThresholdPercent,
                status = progress.status,
                height = 10.dp
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { confirmDelete = true },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = finance.expense,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Xóa mức", color = finance.expense)
                }
                Button(
                    onClick = {
                        onDismiss()
                        onEditBudget()
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Chỉnh sửa")
                }
            }

            if (history.isNotEmpty()) {
                SectionTitle("Các tháng trước")
                OutlinedCard {
                    history.forEachIndexed { index, month ->
                        if (index > 0) HorizontalDivider(color = finance.cardBorder)
                        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Text(formatYearMonthDisplay(month.yearMonth), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                            Text(
                                "${formatVnd(month.spent)} / ${formatVnd(month.limit)} (${month.percent}%)",
                                style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold,
                                color = if (month.spent > month.limit) finance.expense else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            if (progress.subcategoryTotals.isNotEmpty()) {
                Text(
                    text = "Phân bổ theo danh mục con",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    border = BorderStroke(1.dp, finance.cardBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        progress.subcategoryTotals.forEach { sub ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CategoryIconBadge(
                                    iconKey = sub.category.iconKey,
                                    colorHex = sub.category.colorHex,
                                    size = 30.dp,
                                    iconSize = 15.dp,
                                    cornerRadius = 9.dp
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = sub.category.name,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = formatVnd(sub.amount),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            Text(
                text = "Giao dịch thuộc danh mục (${progress.transactions.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (progress.transactions.isEmpty()) {
                Text(
                    text = "Chưa có giao dịch chi tiêu nào cho danh mục này trong tháng.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, finance.cardBorder)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        progress.transactions.forEachIndexed { idx, tx ->
                            val txCat = progress.subcategoryTotals.firstOrNull { it.category.id == tx.categoryId }?.category
                                ?: progress.category
                            val txParent = if (txCat.id != progress.category.id && progress.category.isParent) {
                                progress.category
                            } else {
                                progress.parentCategory
                            }
                            TransactionRow(
                                transaction = tx,
                                category = txCat,
                                parentCategory = txParent,
                                wallet = wallets[tx.walletId],
                                toWallet = null,
                                showDate = true,
                                onClick = {
                                    onDismiss()
                                    onTransactionClick(tx)
                                }
                            )
                            if (idx < progress.transactions.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 72.dp, end = 16.dp),
                                    color = finance.cardBorder
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeleteBudgetDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) = ConfirmDialog(
    "Xóa ngân sách này?", "Chỉ hạn mức của tháng này bị xóa. Giao dịch không bị ảnh hưởng.", "Xóa", onConfirm, onDismiss
)
