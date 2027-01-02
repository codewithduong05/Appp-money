package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BudgetAlertStatus
import com.example.data.model.CategoryEntity
import androidx.compose.material.icons.rounded.ContentCopy
import com.example.ui.components.ActionRow
import com.example.ui.components.OutlinedCard
import com.example.ui.components.BudgetArcGauge
import com.example.ui.components.BudgetProgressBar
import com.example.ui.components.BudgetStatusBadge
import com.example.ui.components.CategoryIconBadge
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MonthNavigatorBar
import com.example.ui.state.BudgetFilter
import com.example.ui.state.BudgetProgress
import com.example.ui.state.FinanceUiState
import com.example.ui.theme.AppTheme
import com.example.ui.util.formatVnd
import com.example.ui.util.formatVndCompact
import com.example.ui.util.remainingDaysInMonth

@Composable
fun BudgetsScreen(
    uiState: FinanceUiState,
    onStepMonth: (Int) -> Unit,
    onFilterChange: (BudgetFilter) -> Unit,
    onAddBudgetClick: () -> Unit,
    onCopyPrevious: () -> Unit,
    onSetBudgetForCategory: (CategoryEntity) -> Unit,
    onBudgetCardClick: (BudgetProgress) -> Unit,
    modifier: Modifier = Modifier
) {
    val finance = AppTheme.financeColors
    val daysLeft = remainingDaysInMonth(uiState.selectedMonth)
    val totalRemaining = uiState.totalBudgetLimit - uiState.totalBudgetSpent
    val dailyAllowance = if (daysLeft > 0 && totalRemaining > 0L) totalRemaining / daysLeft else 0L

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Ngân sách",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Đặt hạn mức & cảnh báo chi tiêu theo danh mục",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = onAddBudgetClick,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier.testTag("add_budget_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Đặt hạn mức")
                }
            }
        }

        item {
            MonthNavigatorBar(
                yearMonth = uiState.selectedMonth,
                onPrevious = { onStepMonth(-1) },
                onNext = { onStepMonth(1) }
            )
        }

        if (uiState.canCopyBudgets) {
            item(key = "copy_previous") {
                OutlinedCard {
                    ActionRow(
                        Icons.Rounded.ContentCopy, "Sao chép từ tháng trước", "Chỉ thêm các hạn mức tháng này chưa có",
                        onCopyPrevious, Modifier.testTag("budget_copy_previous")
                    )
                }
            }
        }

        // Overall Budget Overview Card with Arc Gauge
        if (uiState.budgetProgressList.isNotEmpty()) {
            item {
                val overviewStatus = uiState.overallBudgetStatus
                val statusAccent = when (overviewStatus) {
                    BudgetAlertStatus.EXCEEDED -> finance.expense
                    BudgetAlertStatus.WARNING -> finance.warning
                    BudgetAlertStatus.SAFE -> finance.safe
                }
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        when (overviewStatus) {
                            BudgetAlertStatus.EXCEEDED -> finance.expenseBorder
                            BudgetAlertStatus.WARNING -> finance.warningBorder
                            BudgetAlertStatus.SAFE -> finance.cardBorder
                        }
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            BudgetArcGauge(
                                ratio = uiState.overallBudgetRatio,
                                percent = uiState.overallBudgetPercent,
                                status = overviewStatus,
                                size = 112.dp
                            )
                            Spacer(Modifier.width(18.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (totalRemaining >= 0L) "Còn có thể chi" else "Đã vượt tổng mức",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = formatVnd(kotlin.math.abs(totalRemaining)),
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = statusAccent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = "Đã chi: ${formatVndCompact(uiState.totalBudgetSpent)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Tổng hạn mức: ${formatVndCompact(uiState.totalBudgetLimit)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (daysLeft > 0) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = if (totalRemaining > 0L) {
                                            "Gợi ý: ${formatVndCompact(dailyAllowance)}/ngày ($daysLeft ngày còn lại)"
                                        } else {
                                            "Còn $daysLeft ngày trong tháng"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = statusAccent,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }

                        if (uiState.exceededCount > 0 || uiState.warningCount > 0) {
                            Spacer(Modifier.height(14.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (uiState.exceededCount > 0) finance.expenseSoft else finance.warningSoft
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (uiState.exceededCount > 0) Icons.Rounded.Error else Icons.Rounded.WarningAmber,
                                        contentDescription = null,
                                        tint = if (uiState.exceededCount > 0) finance.expense else finance.warning,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = buildString {
                                            if (uiState.exceededCount > 0) {
                                                append("${uiState.exceededCount} danh mục vượt mức")
                                            }
                                            if (uiState.exceededCount > 0 && uiState.warningCount > 0) {
                                                append(" và ")
                                            }
                                            if (uiState.warningCount > 0) {
                                                append("${uiState.warningCount} danh mục sắp vượt ngưỡng cảnh báo")
                                            }
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (uiState.exceededCount > 0) finance.expense else finance.warning
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Status Filter Chips
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        BudgetStatusFilterChip(
                            label = "Tất cả (${uiState.budgetProgressList.size})",
                            selected = uiState.budgetFilter == BudgetFilter.ALL,
                            dotColor = null,
                            onClick = { onFilterChange(BudgetFilter.ALL) },
                            tag = "budget_filter_all"
                        )
                    }
                    item {
                        BudgetStatusFilterChip(
                            label = "Vượt mức (${uiState.exceededCount})",
                            selected = uiState.budgetFilter == BudgetFilter.EXCEEDED,
                            dotColor = finance.expense,
                            onClick = { onFilterChange(BudgetFilter.EXCEEDED) },
                            tag = "budget_filter_exceeded"
                        )
                    }
                    item {
                        BudgetStatusFilterChip(
                            label = "Sắp vượt (${uiState.warningCount})",
                            selected = uiState.budgetFilter == BudgetFilter.WARNING,
                            dotColor = finance.warning,
                            onClick = { onFilterChange(BudgetFilter.WARNING) },
                            tag = "budget_filter_warning"
                        )
                    }
                    item {
                        BudgetStatusFilterChip(
                            label = "An toàn (${uiState.safeCount})",
                            selected = uiState.budgetFilter == BudgetFilter.SAFE,
                            dotColor = finance.safe,
                            onClick = { onFilterChange(BudgetFilter.SAFE) },
                            tag = "budget_filter_safe"
                        )
                    }
                }
            }
        }

        // Category Budget Cards
        if (uiState.filteredBudgets.isEmpty()) {
            item {
                EmptyStateCard(
                    title = if (uiState.budgetProgressList.isEmpty()) {
                        "Chưa có hạn mức ngân sách"
                    } else {
                        "Không có danh mục nào ở trạng thái này"
                    },
                    subtitle = if (uiState.budgetProgressList.isEmpty()) {
                        "Thiết lập hạn mức cho Ăn uống, Mua sắm, Di chuyển để nhận cảnh báo trực quan kịp thời."
                    } else {
                        "Chọn bộ lọc Tất cả để xem toàn bộ ngân sách tháng này."
                    },
                    actionLabel = if (uiState.budgetProgressList.isEmpty()) "Tạo ngân sách đầu tiên" else "Xem tất cả",
                    onAction = {
                        if (uiState.budgetProgressList.isEmpty()) onAddBudgetClick()
                        else onFilterChange(BudgetFilter.ALL)
                    }
                )
            }
        } else {
            items(uiState.filteredBudgets, key = { it.budget.id }) { bp ->
                CategoryBudgetCard(
                    progress = bp,
                    onClick = { onBudgetCardClick(bp) }
                )
            }
        }

        // Prompt for unbudgeted expense categories
        if (uiState.unbudgetedExpenseCategories.isNotEmpty()) {
            item {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Danh mục chưa đặt hạn mức",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, finance.cardBorder)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        uiState.unbudgetedExpenseCategories.take(4).forEachIndexed { idx, item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSetBudgetForCategory(item.category) }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CategoryIconBadge(
                                    iconKey = item.category.iconKey,
                                    colorHex = item.category.colorHex,
                                    size = 40.dp,
                                    iconSize = 20.dp
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.category.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (item.amount > 0L) {
                                            "Đã chi ${formatVnd(item.amount)} tháng này"
                                        } else {
                                            "Chưa phát sinh chi tiêu"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = "+ Đặt mức",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                            if (idx < uiState.unbudgetedExpenseCategories.take(4).lastIndex) {
                                androidx.compose.material3.HorizontalDivider(
                                    modifier = Modifier.padding(start = 66.dp, end = 14.dp),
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
private fun CategoryBudgetCard(
    progress: BudgetProgress,
    onClick: () -> Unit
) {
    val finance = AppTheme.financeColors
    val cardBg = when {
        progress.isExceeded && progress.budget.alertsEnabled -> finance.expenseSoft.copy(alpha = 0.45f)
        progress.isWarning && progress.budget.alertsEnabled -> finance.warningSoft.copy(alpha = 0.45f)
        else -> MaterialTheme.colorScheme.surface
    }
    val borderColor = when {
        progress.isExceeded && progress.budget.alertsEnabled -> finance.expenseBorder
        progress.isWarning && progress.budget.alertsEnabled -> finance.warningBorder
        else -> finance.cardBorder
    }
    val statusTextColor = when (progress.status) {
        BudgetAlertStatus.EXCEEDED -> finance.expense
        BudgetAlertStatus.WARNING -> finance.warning
        BudgetAlertStatus.SAFE -> finance.safe
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("budget_card_${progress.category.id}")
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = cardBg,
        border = BorderStroke(
            width = if (progress.needsAlert) 1.25.dp else 1.dp,
            color = borderColor
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CategoryIconBadge(
                    iconKey = progress.category.iconKey,
                    colorHex = progress.category.colorHex,
                    size = 44.dp,
                    iconSize = 22.dp
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = progress.category.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = if (progress.budget.alertsEnabled) {
                                Icons.Rounded.NotificationsActive
                            } else {
                                Icons.Rounded.NotificationsOff
                            },
                            contentDescription = null,
                            tint = if (progress.budget.alertsEnabled) {
                                statusTextColor
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                            },
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    val hierarchyHint = when {
                        progress.parentCategory != null -> "Thuộc ${progress.parentCategory.name}"
                        progress.childCount > 0 -> "Gồm ${progress.childCount} danh mục con"
                        else -> null
                    }
                    Text(
                        text = buildString {
                            if (hierarchyHint != null) append("$hierarchyHint · ")
                            append("Cảnh báo ${progress.budget.alertThresholdPercent}% · ${progress.transactions.size} GD")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                BudgetStatusBadge(status = progress.status, percent = progress.percent)
            }

            Spacer(Modifier.height(14.dp))
            BudgetProgressBar(
                ratio = progress.ratio,
                thresholdPercent = progress.budget.alertThresholdPercent,
                status = progress.status,
                height = 10.dp
            )
            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${formatVnd(progress.spentAmount)} / ${formatVnd(progress.budget.limitAmount)}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (progress.remainingAmount >= 0L) {
                        "Còn ${formatVndCompact(progress.remainingAmount)}"
                    } else {
                        "Vượt ${formatVndCompact(-progress.remainingAmount)}"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = statusTextColor
                )
            }
        }
    }
}

@Composable
private fun BudgetStatusFilterChip(
    label: String,
    selected: Boolean,
    dotColor: Color?,
    onClick: () -> Unit,
    tag: String
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        modifier = Modifier.testTag(tag),
        leadingIcon = if (dotColor != null) {
            {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
            }
        } else null,
        label = { Text(label) },
        shape = RoundedCornerShape(50),
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
    )
}
