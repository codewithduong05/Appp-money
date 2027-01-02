package com.example.ui.screens

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.BorderStroke
import com.example.ui.state.DateRange
import com.example.ui.components.WalletChips
import com.example.ui.components.OutlinedCard
import com.example.ui.components.DateChip
import com.example.ui.components.AppChip
import com.example.domain.ReportPeriod
import com.example.domain.AppTime
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.CategoryType
import com.example.data.model.TransactionEntity
import com.example.ui.components.CategoryHierarchyFilterBar
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MonthNavigatorBar
import com.example.ui.components.TransactionRow
import com.example.ui.state.FinanceUiState
import com.example.ui.state.TxFilter
import com.example.ui.state.TxSortOrder
import com.example.ui.theme.AppTheme
import com.example.ui.util.formatVnd
import com.example.ui.util.formatVndCompact

@Composable
fun TransactionsScreen(
    uiState: FinanceUiState,
    onStepMonth: (Int) -> Unit,
    onFilterChange: (TxFilter) -> Unit,
    onSortOrderChange: (TxSortOrder) -> Unit,
    onSelectParentCategory: (Long?) -> Unit,
    onSelectSubcategory: (Long?) -> Unit,
    onClearFilters: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onRangeChange: (DateRange?) -> Unit,
    onSelectWallet: (Long?) -> Unit,
    onTransactionClick: (TransactionEntity) -> Unit,
    onAddTransactionClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val finance = AppTheme.financeColors
    val displayIncome = if (uiState.hasActiveTxFilter) uiState.filteredIncomeSum else uiState.monthlyIncome
    val displayExpense = if (uiState.hasActiveTxFilter) uiState.filteredExpenseSum else uiState.monthlyExpense
    val netFlow = displayIncome - displayExpense

    val categoryTypeFilter = when (uiState.txFilter) {
        TxFilter.EXPENSE -> CategoryType.EXPENSE.name
        TxFilter.INCOME -> CategoryType.INCOME.name
        TxFilter.ALL, TxFilter.TRANSFER -> null
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "header", contentType = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Sổ giao dịch",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (uiState.hasActiveTxFilter) {
                    TextButton(
                        onClick = onClearFilters,
                        modifier = Modifier.testTag("tx_clear_filters_button")
                    ) {
                        Text("Xóa lọc")
                    }
                }
            }
        }

        item(key = "month_nav", contentType = "month_nav") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val range = uiState.txRange
                if (range == null) {
                    MonthNavigatorBar(
                        yearMonth = uiState.selectedMonth,
                        onPrevious = { onStepMonth(-1) },
                        onNext = { onStepMonth(1) }
                    )
                    AppChip(
                        "Chọn khoảng ngày", false,
                        {
                            val month = AppTime.startOfMonth(uiState.selectedMonth)
                            onRangeChange(DateRange(month, AppTime.startOfMonth(AppTime.addMonths(uiState.selectedMonth, 1))))
                        },
                        Modifier.testTag("tx_range_button"), Icons.Rounded.DateRange
                    )
                } else {
                    val last = range.until - AppTime.DAY_MS
                    fun set(first: Long, until: Long) = ReportPeriod.custom(first, until).let { onRangeChange(DateRange(it.from, it.until)) }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item { DateChip("Từ", range.from, { set(it, maxOf(it, last)) }) }
                        item { DateChip("Đến", last, { set(minOf(it, range.from), it) }) }
                        item { AppChip("Theo tháng", false, { onRangeChange(null) }, Modifier.testTag("tx_range_clear")) }
                    }
                }
            }
        }

        // Dynamic Summary Strip (updates immediately with active category/search filter!)
        item(key = "summary_strip", contentType = "summary") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, finance.cardBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp, horizontal = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        SummaryColumn(
                            label = "Tiền vào",
                            value = formatVndCompact(displayIncome),
                            color = finance.income,
                            modifier = Modifier.weight(1f)
                        )
                        SummaryColumn(
                            label = "Tiền ra",
                            value = formatVndCompact(displayExpense),
                            color = finance.expense,
                            modifier = Modifier.weight(1f)
                        )
                        SummaryColumn(
                            label = "Còn lại",
                            value = formatVndCompact(netFlow),
                            color = if (netFlow >= 0L) MaterialTheme.colorScheme.primary else finance.expense,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (uiState.hasActiveTxFilter) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Đang lọc: ${uiState.filteredTransactions.size} giao dịch khớp",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        )
                    }
                }
            }
        }

        // Search input
        item(key = "search", contentType = "search") {
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = onSearchQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tx_search_input"),
                placeholder = {
                    Text(
                        text = "Tìm ghi chú, danh mục, số tiền",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = stringResource(R.string.cd_search),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                trailingIcon = {
                    if (uiState.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.cd_clear_search)
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = finance.cardBorder
                )
            )
        }

        // Type Filter Chips + Sort Order selector
        item(key = "type_sort_filters", contentType = "filters") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        TxFilter.ALL to "Tất cả",
                        TxFilter.EXPENSE to "Chi tiêu",
                        TxFilter.INCOME to "Thu nhập",
                        TxFilter.TRANSFER to "Chuyển ví"
                    ).forEach { (filter, label) ->
                        item(key = "type_${filter.name}") {
                            val selected = uiState.txFilter == filter
                            FilterChip(
                                selected = selected,
                                onClick = { onFilterChange(filter) },
                                label = { Text(label) },
                                modifier = Modifier.testTag("tx_filter_${filter.name.lowercase()}"),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                shape = RoundedCornerShape(50)
                            )
                        }
                    }
                }

                if (uiState.wallets.size > 1) {
                    WalletChips(uiState.wallets, uiState.selectedWalletId, onSelectWallet, Modifier.testTag("tx_wallet_filter"), noneLabel = "Mọi ví")
                }

                // Parent -> Subcategory hierarchy filter bar!
                if (uiState.txFilter != TxFilter.TRANSFER) CategoryHierarchyFilterBar(
                    categories = uiState.categories,
                    typeFilter = categoryTypeFilter,
                    selectedParentId = uiState.txParentCategoryId,
                    selectedSubcategoryId = uiState.txSubcategoryId,
                    onSelectParent = onSelectParentCategory,
                    onSelectSubcategory = onSelectSubcategory,
                    testTagPrefix = "tx_cat_filter"
                )

                // Neat sequential sort selector
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SwapVert,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(TxSortOrder.entries, key = { it.name }) { order ->
                            val selected = uiState.txSortOrder == order
                            FilterChip(
                                selected = selected,
                                onClick = { onSortOrderChange(order) },
                                label = {
                                    Text(
                                        text = order.label,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                modifier = Modifier.testTag("tx_sort_${order.name.lowercase()}"),
                                shape = RoundedCornerShape(50),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    selectedLabelColor = MaterialTheme.colorScheme.onSurface
                                )
                            )
                        }
                    }
                }
            }
        }

        val isAmountSorted = uiState.txSortOrder == TxSortOrder.AMOUNT_DESC ||
            uiState.txSortOrder == TxSortOrder.AMOUNT_ASC

        if (uiState.filteredTransactions.isEmpty()) {
            item(key = "empty", contentType = "empty") {
                EmptyStateCard(
                    title = "Không tìm thấy giao dịch",
                    subtitle = "Thử đổi bộ lọc danh mục cha/con, chuyển tháng hoặc thêm giao dịch mới.",
                    actionLabel = if (uiState.hasActiveTxFilter) "Xóa bộ lọc" else "Thêm giao dịch",
                    onAction = if (uiState.hasActiveTxFilter) onClearFilters else onAddTransactionClick
                )
            }
        } else if (isAmountSorted) {
            item(key = "amount_sorted_title", contentType = "title") {
                Text(
                    "Sắp xếp: ${uiState.txSortOrder.label} · ${uiState.filteredTransactions.size} giao dịch",
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            // One lazy item per row: a custom range can hold thousands of transactions.
            items(uiState.filteredTransactions, key = { "tx_${it.id}" }, contentType = { "tx" }) { tx ->
                val cat = tx.categoryId?.let { uiState.categoryMap[it] }
                OutlinedCard {
                    TransactionRow(
                        transaction = tx,
                        category = cat,
                        parentCategory = cat?.parentId?.let { uiState.categoryMap[it] },
                        wallet = uiState.walletMap[tx.walletId],
                        toWallet = tx.toWalletId?.let { uiState.walletMap[it] },
                        showDate = true,
                        onClick = { onTransactionClick(tx) }
                    )
                }
            }
        } else {
            // Neat chronological day-grouped view (newest or oldest)
            items(
                items = uiState.groupedTransactions,
                key = { it.dayKey },
                contentType = { "day_group" }
            ) { group ->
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
                                text = group.headerLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (group.dayNet > 0L) formatVnd(group.dayNet, showPlus = true)
                                else formatVnd(group.dayNet),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = when {
                                    group.dayNet > 0L -> finance.income
                                    group.dayNet < 0L -> finance.expense
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        HorizontalDivider(color = finance.cardBorder)
                        group.transactions.forEachIndexed { idx, tx ->
                            val cat = tx.categoryId?.let { uiState.categoryMap[it] }
                            val parentCat = cat?.parentId?.let { uiState.categoryMap[it] }
                            TransactionRow(
                                transaction = tx,
                                category = cat,
                                parentCategory = parentCat,
                                wallet = uiState.walletMap[tx.walletId],
                                toWallet = tx.toWalletId?.let { uiState.walletMap[it] },
                                onClick = { onTransactionClick(tx) }
                            )
                            if (idx < group.transactions.lastIndex) {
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
private fun SummaryColumn(
    label: String,
    value: String,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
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
            color = color,
            maxLines = 1
        )
    }
}
