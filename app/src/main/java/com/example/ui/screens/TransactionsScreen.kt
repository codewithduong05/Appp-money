package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.TransactionEntity
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MonthNavigatorBar
import com.example.ui.components.TransactionRow
import com.example.ui.state.FinanceUiState
import com.example.ui.state.TxFilter
import com.example.ui.theme.AppTheme
import com.example.ui.util.formatVnd
import com.example.ui.util.formatVndCompact

@Composable
fun TransactionsScreen(
    uiState: FinanceUiState,
    onStepMonth: (Int) -> Unit,
    onFilterChange: (TxFilter) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onTransactionClick: (TransactionEntity) -> Unit,
    onAddTransactionClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val finance = AppTheme.financeColors
    val netFlow = uiState.monthlyIncome - uiState.monthlyExpense

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Sổ giao dịch",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        item {
            MonthNavigatorBar(
                yearMonth = uiState.selectedMonth,
                onPrevious = { onStepMonth(-1) },
                onNext = { onStepMonth(1) }
            )
        }

        // Monthly Summary Strip
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, finance.cardBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 14.dp, horizontal = 12.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    SummaryColumn(
                        label = "Tiền vào",
                        value = formatVndCompact(uiState.monthlyIncome),
                        color = finance.income,
                        modifier = Modifier.weight(1f)
                    )
                    SummaryColumn(
                        label = "Tiền ra",
                        value = formatVndCompact(uiState.monthlyExpense),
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
            }
        }

        // Search input
        item {
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = onSearchQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tx_search_input"),
                placeholder = {
                    Text(
                        text = "Tìm theo danh mục hoặc ghi chú...",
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

        // Type Filter Chips
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    TxFilter.ALL to "Tất cả",
                    TxFilter.EXPENSE to "Chi tiêu",
                    TxFilter.INCOME to "Thu nhập"
                ).forEach { (filter, label) ->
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

        if (uiState.groupedTransactions.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "Không tìm thấy giao dịch",
                    subtitle = "Thử đổi bộ lọc, chuyển sang tháng khác hoặc thêm giao dịch mới.",
                    actionLabel = "Thêm giao dịch",
                    onAction = onAddTransactionClick
                )
            }
        } else {
            items(uiState.groupedTransactions, key = { it.dayKey }) { group ->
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
                            TransactionRow(
                                transaction = tx,
                                category = tx.categoryId?.let { uiState.categoryMap[it] },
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
