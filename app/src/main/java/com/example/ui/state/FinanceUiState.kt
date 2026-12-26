package com.example.ui.state

import com.example.data.model.BudgetAlertStatus
import com.example.data.model.BudgetEntity
import com.example.data.model.CategoryEntity
import com.example.data.model.TransactionEntity
import com.example.data.model.WalletEntity
import kotlin.math.roundToInt

enum class AppTab(val label: String) {
    HOME("Tổng quan"),
    TRANSACTIONS("Giao dịch"),
    BUDGETS("Ngân sách"),
    REPORTS("Báo cáo")
}

enum class TxFilter {
    ALL,
    EXPENSE,
    INCOME
}

enum class BudgetFilter {
    ALL,
    EXCEEDED,
    WARNING,
    SAFE
}

data class BudgetProgress(
    val budget: BudgetEntity,
    val category: CategoryEntity,
    val spentAmount: Long,
    val status: BudgetAlertStatus,
    val ratio: Float,
    val percent: Int,
    val remainingAmount: Long,
    val transactions: List<TransactionEntity>
) {
    val isExceeded: Boolean get() = status == BudgetAlertStatus.EXCEEDED
    val isWarning: Boolean get() = status == BudgetAlertStatus.WARNING
    val needsAlert: Boolean get() = budget.alertsEnabled && status != BudgetAlertStatus.SAFE
}

data class CategoryBreakdown(
    val category: CategoryEntity,
    val amount: Long,
    val share: Float,
    val budgetLimit: Long? = null,
    val budgetStatus: BudgetAlertStatus? = null
)

data class MonthlyTrendPoint(
    val yearMonth: String,
    val label: String,
    val income: Long,
    val expense: Long
)

data class DayTransactionGroup(
    val dayKey: String,
    val headerLabel: String,
    val dayNet: Long,
    val transactions: List<TransactionEntity>
)

data class BudgetAlertNotice(
    val id: Long = System.nanoTime(),
    val categoryName: String,
    val status: BudgetAlertStatus,
    val spentAmount: Long,
    val limitAmount: Long,
    val percent: Int
)

data class BudgetImpactPreview(
    val categoryName: String,
    val currentSpent: Long,
    val projectedSpent: Long,
    val limitAmount: Long,
    val thresholdPercent: Int,
    val projectedPercent: Int,
    val projectedStatus: BudgetAlertStatus,
    val remainingAfter: Long
)

data class FinanceUiState(
    val isLoading: Boolean = true,
    val selectedMonth: String = "",
    val selectedWalletId: Long? = null, // null = Tất cả ví
    val hideBalance: Boolean = false,
    val wallets: List<WalletEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val monthTransactions: List<TransactionEntity> = emptyList(),
    val filteredTransactions: List<TransactionEntity> = emptyList(),
    val groupedTransactions: List<DayTransactionGroup> = emptyList(),
    val recentTransactions: List<TransactionEntity> = emptyList(),
    val txFilter: TxFilter = TxFilter.ALL,
    val searchQuery: String = "",
    val budgetFilter: BudgetFilter = BudgetFilter.ALL,
    val budgetProgressList: List<BudgetProgress> = emptyList(),
    val alertBudgets: List<BudgetProgress> = emptyList(),
    val unbudgetedExpenseCategories: List<CategoryBreakdown> = emptyList(),
    val totalBalance: Long = 0L,
    val displayBalance: Long = 0L,
    val monthlyIncome: Long = 0L,
    val monthlyExpense: Long = 0L,
    val totalBudgetLimit: Long = 0L,
    val totalBudgetSpent: Long = 0L,
    val expenseBreakdown: List<CategoryBreakdown> = emptyList(),
    val incomeBreakdown: List<CategoryBreakdown> = emptyList(),
    val monthlyTrends: List<MonthlyTrendPoint> = emptyList()
) {
    val categoryMap: Map<Long, CategoryEntity>
        get() = categories.associateBy { it.id }

    val walletMap: Map<Long, WalletEntity>
        get() = wallets.associateBy { it.id }

    val exceededCount: Int
        get() = budgetProgressList.count { it.status == BudgetAlertStatus.EXCEEDED }

    val warningCount: Int
        get() = budgetProgressList.count { it.status == BudgetAlertStatus.WARNING }

    val safeCount: Int
        get() = budgetProgressList.count { it.status == BudgetAlertStatus.SAFE }

    val alertCount: Int
        get() = alertBudgets.size

    val overallBudgetRatio: Float
        get() = if (totalBudgetLimit > 0L) (totalBudgetSpent.toFloat() / totalBudgetLimit.toFloat()) else 0f

    val overallBudgetPercent: Int
        get() = if (totalBudgetLimit > 0L) (overallBudgetRatio * 100f).roundToInt() else 0

    val overallBudgetStatus: BudgetAlertStatus
        get() = computeBudgetStatus(totalBudgetSpent, totalBudgetLimit, 80)

    val filteredBudgets: List<BudgetProgress>
        get() = when (budgetFilter) {
            BudgetFilter.ALL -> budgetProgressList
            BudgetFilter.EXCEEDED -> budgetProgressList.filter { it.status == BudgetAlertStatus.EXCEEDED }
            BudgetFilter.WARNING -> budgetProgressList.filter { it.status == BudgetAlertStatus.WARNING }
            BudgetFilter.SAFE -> budgetProgressList.filter { it.status == BudgetAlertStatus.SAFE }
        }
}

fun computeBudgetStatus(
    spent: Long,
    limit: Long,
    thresholdPercent: Int
): BudgetAlertStatus {
    if (limit <= 0L) return BudgetAlertStatus.SAFE
    if (spent > limit) return BudgetAlertStatus.EXCEEDED
    // Exact integer threshold comparison avoids floating-point surprises
    if (spent * 100L >= limit * thresholdPercent.toLong()) return BudgetAlertStatus.WARNING
    return BudgetAlertStatus.SAFE
}

fun buildBudgetProgress(
    budget: BudgetEntity,
    category: CategoryEntity,
    monthExpenseTxs: List<TransactionEntity>
): BudgetProgress {
    val categoryTxs = monthExpenseTxs.filter { it.categoryId == budget.categoryId }
    val spent = categoryTxs.sumOf { it.amount }
    val ratio = if (budget.limitAmount > 0L) spent.toFloat() / budget.limitAmount.toFloat() else 0f
    val percent = if (budget.limitAmount > 0L) (ratio * 100f).roundToInt() else 0
    val status = computeBudgetStatus(spent, budget.limitAmount, budget.alertThresholdPercent)
    return BudgetProgress(
        budget = budget,
        category = category,
        spentAmount = spent,
        status = status,
        ratio = ratio,
        percent = percent,
        remainingAmount = budget.limitAmount - spent,
        transactions = categoryTxs.sortedByDescending { it.timestamp }
    )
}
