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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.text.style.TextAlign
import com.example.ui.components.AmountText
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CategoryType
import com.example.data.model.TransactionEntity
import com.example.domain.AppTime
import com.example.domain.InsightCalculator
import com.example.domain.PeriodKind
import com.example.ui.components.AppChip
import com.example.ui.components.CategoryHierarchyFilterBar
import com.example.ui.components.CategoryIconBadge
import com.example.ui.components.DateChip
import com.example.ui.components.DonutCategoryChart
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FlowBarChart
import com.example.ui.components.OutlinedCard
import com.example.ui.components.PeriodNavigatorBar
import com.example.ui.components.ShareBar
import com.example.ui.components.TransactionRow
import com.example.ui.state.percentOf
import com.example.ui.theme.AppTheme
import com.example.ui.util.colorFromHexLong
import com.example.ui.util.formatVnd
import com.example.ui.util.formatVndCompact
import com.example.ui.viewmodel.CashFlow
import com.example.ui.viewmodel.ReportsUiState

class ReportsActions(
    val onKind: (PeriodKind) -> Unit,
    val onCustom: (Long, Long) -> Unit,
    val onStep: (Int) -> Unit,
    val onShowExpense: (Boolean) -> Unit,
    val onSelectParent: (Long?) -> Unit,
    val onSelectSubcategory: (Long?) -> Unit,
    val onClearCategory: () -> Unit,
    val onTrendMonths: (Int) -> Unit,
    val onTransactionClick: (TransactionEntity) -> Unit
)

@Composable
fun ReportsScreen(state: ReportsUiState, hideBalance: Boolean, actions: ReportsActions, modifier: Modifier = Modifier) {
    val finance = AppTheme.financeColors
    val controls = state.controls
    val showExpense = controls.showExpense
    val breakdown = state.breakdown
    val totalAmount = if (showExpense) state.current.expense else state.current.income
    val selectedParentCat = controls.parentId?.let { state.categoryMap[it] }
    val selectedSubCat = controls.subcategoryId?.let { state.categoryMap[it] }
    val filterTitleSuffix = (selectedSubCat ?: selectedParentCat)?.let { " · ${it.name}" }.orEmpty()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "header") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Báo cáo", Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
                if (controls.hasCategoryFilter) {
                    TextButton(onClick = actions.onClearCategory, modifier = Modifier.testTag("reports_clear_filter_button")) { Text("Xóa lọc") }
                }
            }
        }

        item(key = "period") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(PeriodKind.entries, key = { it.name }) { kind ->
                        AppChip(kind.label, controls.period.kind == kind, { actions.onKind(kind) }, Modifier.testTag("reports_period_${kind.name.lowercase()}"))
                    }
                }
                if (controls.period.kind == PeriodKind.CUSTOM) {
                    val last = controls.period.until - AppTime.DAY_MS
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DateChip("Từ", controls.period.from, { actions.onCustom(it, maxOf(it, last)) })
                        DateChip("Đến", last, { actions.onCustom(minOf(it, controls.period.from), it) })
                    }
                }
                PeriodNavigatorBar(controls.period.describe(), { actions.onStep(-1) }, { actions.onStep(1) }, "Kỳ trước", "Kỳ sau")
            }
        }

        if (state.isLoading) {
            // Zeros before the first result would look like real figures.
            item(key = "loading") {
                Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            return@LazyColumn
        }

        item(key = "category_filter") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppChip("Chi tiêu", showExpense, { actions.onShowExpense(true) }, Modifier.testTag("reports_type_expense"))
                    AppChip("Thu nhập", !showExpense, { actions.onShowExpense(false) }, Modifier.testTag("reports_type_income"))
                }
                CategoryHierarchyFilterBar(
                    categories = state.categories,
                    typeFilter = if (showExpense) CategoryType.EXPENSE.name else CategoryType.INCOME.name,
                    selectedParentId = controls.parentId,
                    selectedSubcategoryId = controls.subcategoryId,
                    onSelectParent = actions.onSelectParent,
                    onSelectSubcategory = actions.onSelectSubcategory,
                    testTagPrefix = "reports_cat_filter"
                )
            }
        }

        item(key = "metrics") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile("Tổng thu", formatVndCompact(state.current.income), finance.income, Modifier.weight(1f))
                MetricTile("Tổng chi", formatVndCompact(state.current.expense), finance.expense, Modifier.weight(1f))
                MetricTile(
                    "Chênh lệch", formatVndCompact(state.current.net),
                    if (state.current.net >= 0L) MaterialTheme.colorScheme.primary else finance.expense, Modifier.weight(1f)
                )
            }
        }

        item(key = "comparison") {
            OutlinedCard {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("So sánh ${if (showExpense) "chi tiêu" else "thu nhập"}$filterTitleSuffix", style = MaterialTheme.typography.titleMedium)
                    fun pick(flow: CashFlow) = if (showExpense) flow.expense else flow.income
                    ComparisonRow("Kỳ trước", controls.period.previous().describe(), pick(state.previous), pick(state.current), showExpense)
                    if (controls.period.kind != PeriodKind.YEAR) {
                        HorizontalDivider(color = finance.cardBorder)
                        ComparisonRow("Cùng kỳ năm trước", controls.period.lastYear().describe(), pick(state.lastYear), pick(state.current), showExpense)
                    }
                    if (System.currentTimeMillis() < controls.period.until) {
                        Text(
                            "Kỳ này chưa kết thúc nên mức giảm có thể chỉ là tạm thời.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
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
                            subtitle = "Không có khoản ${if (showExpense) "chi" else "thu"} nào trong ${controls.period.describe()}. Thử kỳ khác hoặc ghi giao dịch mới."
                        )
                    } else {
                        DonutCategoryChart(
                            items = breakdown,
                            totalAmount = totalAmount,
                            centerLabel = if (showExpense) "Tổng chi" else "Tổng thu"
                        )
                        Spacer(Modifier.height(18.dp))
                        breakdown.forEachIndexed { idx, item ->
                            val percent = percentOf(item.amount, totalAmount)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = item.category.id != 0L) {
                                        if (item.category.isParent) {
                                            actions.onSelectParent(item.category.id)
                                        } else {
                                            actions.onSelectParent(item.category.parentId)
                                            actions.onSelectSubcategory(item.category.id)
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
                                    val statusText = "$percent% · ${item.txCount} GD"
                                    Text(
                                        text = if (childNames.isNotEmpty()) "$statusText · $childNames" else statusText,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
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

        if (state.periodTrend.isNotEmpty()) {
            item(key = "period_trend") {
                OutlinedCard {
                    Column(Modifier.padding(18.dp)) {
                        Text(
                            (if (controls.period.days <= 62) "Diễn biến theo ngày" else "Diễn biến theo tháng") + filterTitleSuffix,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(Modifier.height(12.dp))
                        if (state.periodTrend.all { it.income == 0L && it.expense == 0L }) EmptyPlotText()
                        else FlowBarChart(state.periodTrend, "Biểu đồ thu chi trong ${controls.period.describe()}")
                    }
                }
            }
        }

        item(key = "month_trend") {
            OutlinedCard {
                Column(Modifier.padding(18.dp)) {
                    Text("Dòng tiền theo tháng$filterTitleSuffix", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(6, 12).forEach { months ->
                            AppChip("$months tháng", controls.trendMonths == months, { actions.onTrendMonths(months) }, Modifier.testTag("reports_trend_$months"))
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    if (state.monthTrend.all { it.income == 0L && it.expense == 0L }) EmptyPlotText()
                    else FlowBarChart(state.monthTrend, "Biểu đồ thu chi ${controls.trendMonths} tháng")
                }
            }
        }

        if (!controls.hasCategoryFilter && state.wallets.isNotEmpty()) {
            item(key = "wallets") {
                // A share only makes sense among positive amounts; debts are listed but not counted in.
                val assets = state.wallets.sumOf { it.balance.coerceAtLeast(0L) }
                OutlinedCard {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Phân bổ tài sản theo ví hiện tại", style = MaterialTheme.typography.titleMedium)
                        state.wallets.sortedByDescending { it.balance }.forEach { wallet ->
                            ShareBar(
                                wallet.name, if (hideBalance) "•••••" else formatVnd(wallet.balance),
                                percentOf(wallet.balance.coerceAtLeast(0L), assets)
                            )
                        }
                    }
                }
            }
        }

        if (controls.hasCategoryFilter && state.transactions.isNotEmpty()) {
            item(key = "transactions_title") {
                Text("Giao dịch thuộc$filterTitleSuffix (${state.transactions.size})", style = MaterialTheme.typography.titleMedium)
            }
            items(state.transactions, key = { "tx_${it.id}" }, contentType = { "tx" }) { tx ->
                val category = tx.categoryId?.let { state.categoryMap[it] }
                OutlinedCard {
                    TransactionRow(
                        transaction = tx, category = category, parentCategory = category?.parentId?.let { state.categoryMap[it] },
                        wallet = state.walletMap[tx.walletId], toWallet = null, showDate = true, onClick = { actions.onTransactionClick(tx) }
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyPlotText() = Text(
    "Chưa có khoản thu chi nào trong khoảng thời gian này.",
    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
)

@Composable
private fun ComparisonRow(title: String, period: String, before: Long, now: Long, isExpense: Boolean) {
    val finance = AppTheme.financeColors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(
                "$period: ${if (before == 0L) "không có dữ liệu" else formatVnd(before)}",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        val change = InsightCalculator.percentChange(before, now)
        val worse = change != null && change != 0 && (change > 0) == isExpense
        Text(
            when {
                change == null -> "–"
                change == 0 -> "Không đổi"
                change > 0 -> "▲ Tăng $change%"
                else -> "▼ Giảm ${-change}%"
            },
            fontWeight = FontWeight.Bold,
            color = when {
                change == null || change == 0 -> MaterialTheme.colorScheme.onSurfaceVariant
                worse -> finance.expense
                else -> finance.income
            }
        )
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
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            AmountText(value, MaterialTheme.typography.titleMedium, valueColor)
        }
    }
}
