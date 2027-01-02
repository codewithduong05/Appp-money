package com.example.ui.sheets

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.TransactionEntity
import com.example.data.model.TransactionType
import com.example.data.model.WalletEntity
import com.example.ui.components.AppSheet
import com.example.ui.components.OutlinedCard
import com.example.ui.components.SectionTitle
import com.example.ui.components.TransactionRow
import com.example.ui.state.FinanceUiState
import com.example.ui.state.percentOf
import com.example.ui.theme.AppTheme
import com.example.ui.util.formatVnd
import com.example.ui.util.formatYearMonthDisplay
import com.example.ui.util.walletTypeLabel

@Composable
fun WalletDetailSheet(
    wallet: WalletEntity,
    state: FinanceUiState,
    onEdit: () -> Unit,
    onTransactionClick: (TransactionEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val assets = state.wallets.sumOf { it.balance.coerceAtLeast(0L) }
    val month = state.monthTransactions.filter { it.walletId == wallet.id || it.toWalletId == wallet.id }
    fun sumOf(type: TransactionType, incoming: Boolean? = null) = month.filter {
        it.type == type.name && (incoming == null || (if (incoming) it.toWalletId == wallet.id else it.walletId == wallet.id))
    }.sumOf { it.amount }

    AppSheet(
        title = wallet.name, onDismiss = onDismiss,
        subtitle = "${walletTypeLabel(wallet.iconKey)} · ${percentOf(wallet.balance.coerceAtLeast(0L), assets)}% tổng tài sản",
        actions = { TextButton(onClick = onEdit, modifier = Modifier.testTag("wallet_detail_edit")) { Text("Sửa ví") } }
    ) {
        Text(
            if (state.hideBalance) "•••••••• ₫" else formatVnd(wallet.balance),
            style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold
        )
        SectionTitle(formatYearMonthDisplay(state.selectedMonth))
        OutlinedCard {
            listOf(
                "Thu nhập" to sumOf(TransactionType.INCOME), "Chi tiêu" to -sumOf(TransactionType.EXPENSE),
                "Nhận từ ví khác" to sumOf(TransactionType.TRANSFER, incoming = true),
                "Chuyển sang ví khác" to -sumOf(TransactionType.TRANSFER, incoming = false)
            ).forEachIndexed { index, (label, amount) ->
                if (index > 0) HorizontalDivider(color = AppTheme.financeColors.cardBorder)
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(if (state.hideBalance) "•••••" else formatVnd(amount, showPlus = true), fontWeight = FontWeight.SemiBold)
                }
            }
        }
        val recent = state.recentTransactions.filter { it.walletId == wallet.id || it.toWalletId == wallet.id }
        if (recent.isNotEmpty()) {
            SectionTitle("Giao dịch gần đây")
            OutlinedCard {
                recent.forEach { tx ->
                    val category = tx.categoryId?.let { state.categoryMap[it] }
                    TransactionRow(
                        transaction = tx, category = category, parentCategory = category?.parentId?.let { state.categoryMap[it] },
                        wallet = state.walletMap[tx.walletId], toWallet = tx.toWalletId?.let { state.walletMap[it] },
                        showDate = true, onClick = { onTransactionClick(tx) }
                    )
                }
            }
        }
    }
}
