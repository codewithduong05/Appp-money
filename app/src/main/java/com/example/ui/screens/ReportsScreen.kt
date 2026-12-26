package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.example.ui.components.CategoryIconBadge
import com.example.ui.components.DonutCategoryChart
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MonthNavigatorBar
import com.example.ui.components.MonthlyTrendBarChart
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
    onOpenManageSheet: () -> Unit,
    onRequestResetDemo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val finance = AppTheme.financeColors
    var showExpense by remember { mutableStateOf(true) }
    val breakdown = if (showExpense) uiState.expenseBreakdown else uiState.incomeBreakdown
    val totalAmount = if (showExpense) uiState.monthlyExpense else uiState.monthlyIncome
    val net = uiState.monthlyIncome - uiState.monthlyExpense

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
                Text(
                    text = "Báo cáo",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Row {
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

        item {
            MonthNavigatorBar(
                yearMonth = uiState.selectedMonth,
                onPrevious = { onStepMonth(-1) },
                onNext = { onStepMonth(1) }
            )
        }

        // Net balance highlight
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricTile(
                    label = "Tổng thu",
                    value = formatVndCompact(uiState.monthlyIncome),
                    valueColor = finance.income,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Tổng chi",
                    value = formatVndCompact(uiState.monthlyExpense),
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

        // Donut Breakdown Card
        item {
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
                            text = "Cơ cấu theo danh mục",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = showExpense,
                                onClick = { showExpense = true },
                                label = { Text("Chi") },
                                shape = RoundedCornerShape(50),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = finance.expenseSoft,
                                    selectedLabelColor = finance.expense
                                )
                            )
                            FilterChip(
                                selected = !showExpense,
                                onClick = { showExpense = false },
                                label = { Text("Thu") },
                                shape = RoundedCornerShape(50),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = finance.incomeSoft,
                                    selectedLabelColor = finance.income
                                )
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    if (breakdown.isEmpty()) {
                        EmptyStateCard(
                            title = "Chưa có số liệu tháng này",
                            subtitle = "Thêm giao dịch để xem biểu đồ phân tích trực quan."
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
                                    .padding(vertical = 8.dp),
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
                                    val statusText = when (item.budgetStatus) {
                                        BudgetAlertStatus.EXCEEDED -> "$percent% · Vượt ngân sách"
                                        BudgetAlertStatus.WARNING -> "$percent% · Sắp vượt hạn mức"
                                        else -> "$percent% tổng cộng"
                                    }
                                    Text(
                                        text = statusText,
                                        style = MaterialTheme.typography.labelSmall,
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

        // 6-Month Trend Bar Chart
        item {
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
                        text = "Xu hướng thu chi 6 tháng",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "So sánh dòng tiền vào và ra theo từng tháng",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(16.dp))
                    MonthlyTrendBarChart(points = uiState.monthlyTrends)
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
                color = MaterialTheme.colorScheme.onSurfaceVariant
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
