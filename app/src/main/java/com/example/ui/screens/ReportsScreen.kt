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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.BudgetAlertStatus
import com.example.data.model.CategoryType
import com.example.data.model.TransactionEntity
import com.example.ui.components.CategoryHierarchyFilterBar
import com.example.ui.components.CategoryIconBadge
import com.example.ui.components.DonutCategoryChart
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MonthNavigatorBar
import com.example.ui.components.MonthlyTrendBarChart
import com.example.ui.components.TransactionRow
import com.example.ui.state.FinanceUiState
import com.example.ui.theme.AppTheme
import com.example.ui.util.colorFromHexLong
import com.example.ui.util.formatVnd
import com.example.ui.util.formatVndCompact
import kotlin.math.roundToInt

@Composable
fun ReportsScreen(
    uiState: FinanceUiState,
    onStepMonth: (Int) -> Unit,
    onShowExpenseChange: (Boolean) -> Unit,
    onSelectParentCategory: (Long?) -> Unit,
    onSelectSubcategory: (Long?) -> Unit,
    onClearCategoryFilter: () -> Unit,
    onTransactionClick: (TransactionEntity) -> Unit,
    onOpenManageSheet: () -> Unit,
    onRequestResetDemo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val finance = AppTheme.financeColors
    val showExpense = uiState.reportShowExpense
    val breakdown = if (showExpense) uiState.expenseBreakdown else uiState.incomeBreakdown
    val displayIncome = if (uiState.hasActiveReportFilter) uiState.reportIncomeSum else uiState.monthlyIncome
    val displayExpense = if (uiState.hasActiveReportFilter) uiState.reportExpenseSum else uiState.monthlyExpense
    val totalAmount = if (showExpense) displayExpense else displayIncome
    val net = displayIncome - displayExpense

    val selectedParentCat = uiState.reportParentCategoryId?.let { uiState.categoryMap[it] }
    val selectedSubCat = uiState.reportSubcategoryId?.let { uiState.categoryMap[it] }
    val filterTitleSuffix = when {
        selectedSubCat != null -> " · ${selectedSubCat.name}"
        selectedParentCat != null -> " · ${selectedParentCat.name}"
        else -> ""
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "header", contentType = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Báo cáo",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (uiState.hasActiveReportFilter) {
                        Text(
                            text = "Đang lọc${filterTitleSuffix}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                Row {
                    if (uiState.hasActiveReportFilter) {
                        TextButton(
                            onClick = onClearCategoryFilter,
                            modifier = Modifier.testTag("reports_clear_filter_button")
                        ) {
                            Text("Xóa lọc")
                        }
                    }
                    IconButton(
                        onClick = onOpenManageSheet,
                        modifier = Modifier.testTag("reports_manage_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = stringResource(R.string.cd_manage)
                        )
                    }
                    IconButton(
                        onClick = onRequestResetDemo,
                        modifier = Modifier.testTag("reports_reset_demo_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Khôi phục dữ liệu mẫu"
                        )
                    }
                }
            }
        }

        item(key = "month_nav", contentType = "month_nav") {
            MonthNavigatorBar(
                yearMonth = uiState.selectedMonth,
                onPrevious = { onStepMonth(-1) },
                onNext = { onStepMonth(1) }
            )
        }

        // Report Category Filter Bar (filters totals, donut chart, breakdown, trend, and transactions!)
        item(key = "category_filter", contentType = "filters") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = showExpense,
                        onClick = { onShowExpenseChange(true) },
                        label = { Text("Chi tiêu") },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.testTag("reports_type_expense"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = finance.expenseSoft,
                            selectedLabelColor = finance.expense
                        )
                    )
                    FilterChip(
                        selected = !showExpense,
                        onClick = { onShowExpenseChange(false) },
                        label = { Text("Thu nhập") },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.testTag("reports_type_income"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = finance.incomeSoft,
                            selectedLabelColor = finance.income
                        )
                    )
                }

                CategoryHierarchyFilterBar(
                    categories = uiState.categories,
                    typeFilter = if (showExpense) CategoryType.EXPENSE.name else CategoryType.INCOME.name,
                    selectedParentId = uiState.reportParentCategoryId,
                    selectedSubcategoryId = uiState.reportSubcategoryId,
                    onSelectParent = onSelectParentCategory,
                    onSelectSubcategory = onSelectSubcategory,
                    testTagPrefix = "reports_cat_filter"
                )
            }
        }

        // Dynamic metric tiles reflecting active category filter
        item(key = "metrics", contentType = "metrics") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricTile(
                    label = if (uiState.hasActiveReportFilter) "Thu (đã lọc)" else "Tổng thu",
                    value = formatVndCompact(displayIncome),
                    valueColor = finance.income,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = if (uiState.hasActiveReportFilter) "Chi (đã lọc)" else "Tổng chi",
                    value = formatVndCompact(displayExpense),
                    valueColor = finance.expense,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Chênh lệch",
                    value = formatVndCompact(net),
                    valueColor = if (net >= 0L) MaterialTheme.colorScheme.primary else finance.expense,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Donut Breakdown Card (drills into subcategories when a parent is selected!)
        item(key = "donut", contentType = "donut") {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, finance.cardBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = when {
                                selectedSubCat != null -> "Chi tiết: ${selectedSubCat.name}"
                                selectedParentCat != null -> "Phân bổ trong ${selectedParentCat.name}"
                                else -> "Cơ cấu theo danh mục cha"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Spacer(Modifier.height(14.dp))
                    if (breakdown.isEmpty()) {
                        EmptyStateCard(
                            title = "Chưa có số liệu phù hợp",
                            subtitle = "Thử chọn danh mục khác hoặc thêm giao dịch mới trong tháng."
                        )
                    } else {
                        DonutCategoryChart(
                            items = breakdown,
                            totalAmount = totalAmount,
                            centerLabel = if (showExpense) "Tổng chi" else "Tổng thu"
                        )
                        Spacer(Modifier.height(18.dp))
                        breakdown.forEachIndexed { idx, item ->
                            val percent = (item.share * 100f).roundToInt()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        if (item.category.isParent) {
                                            onSelectParentCategory(item.category.id)
                                        } else {
                                            onSelectParentCategory(item.category.parentId)
                                            onSelectSubcategory(item.category.id)
                                        }
                                    }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(colorFromHexLong(item.category.colorHex))
                                )
                                Spacer(Modifier.width(10.dp))
                                CategoryIconBadge(
                                    iconKey = item.category.iconKey,
                                    colorHex = item.category.colorHex,
                                    size = 34.dp,
                                    iconSize = 17.dp,
                                    cornerRadius = 10.dp
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.category.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val childNames = item.subcategoryBreakdown
                                        .filter { it.category.id != item.category.id }
                                        .joinToString(", ") { it.category.name }
                                    val statusText = when (item.budgetStatus) {
                                        BudgetAlertStatus.EXCEEDED -> "$percent% · Vượt ngân sách"
                                        BudgetAlertStatus.WARNING -> "$percent% · Sắp vượt hạn mức"
                                        else -> "$percent% · ${item.txCount} GD"
                                    }
                                    Text(
                                        text = if (childNames.isNotEmpty()) "$statusText · $childNames" else statusText,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = when (item.budgetStatus) {
                                            BudgetAlertStatus.EXCEEDED -> finance.expense
                                            BudgetAlertStatus.WARNING -> finance.warning
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                                Text(
                                    text = formatVnd(item.amount),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (idx < breakdown.lastIndex) {
                                HorizontalDivider(color = finance.cardBorder)
                            }
                        }
                    }
                }
            }
        }

        // 6-Month Trend Bar Chart (filtered by active category!)
        item(key = "trend_chart", contentType = "trend") {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, finance.cardBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp)
                ) {
                    Text(
                        text = "Xu hướng 6 tháng${filterTitleSuffix}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (uiState.hasActiveReportFilter) {
                            "Biến động thu chi 6 tháng riêng cho danh mục đã chọn"
                        } else {
                            "So sánh dòng tiền vào và ra theo từng tháng"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(16.dp))
                    MonthlyTrendBarChart(points = uiState.reportTrendPoints)
                }
            }
        }

        // Matching transactions list right in Reports when a category filter is active!
        if (uiState.hasActiveReportFilter && uiState.reportFilteredTransactions.isNotEmpty()) {
            item(key = "report_tx_list", contentType = "tx_list") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, finance.cardBorder)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Giao dịch thuộc${filterTitleSuffix}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${uiState.reportFilteredTransactions.size} GD",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        HorizontalDivider(color = finance.cardBorder)
                        uiState.reportFilteredTransactions.forEachIndexed { idx, tx ->
                            val cat = tx.categoryId?.let { uiState.categoryMap[it] }
                            val parentCat = cat?.parentId?.let { uiState.categoryMap[it] }
                            TransactionRow(
                                transaction = tx,
                                category = cat,
                                parentCategory = parentCat,
                                wallet = uiState.walletMap[tx.walletId],
                                toWallet = tx.toWalletId?.let { uiState.walletMap[it] },
                                showDate = true,
                                onClick = { onTransactionClick(tx) }
                            )
                            if (idx < uiState.reportFilteredTransactions.lastIndex) {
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
private fun MetricTile(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, AppTheme.financeColors.cardBorder)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = valueColor,
                maxLines = 1
            )
        }
    }
}
