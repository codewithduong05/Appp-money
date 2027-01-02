package com.example.ui.state

import com.example.data.model.BudgetAlertStatus
import com.example.data.model.BudgetEntity
import com.example.data.model.CategoryEntity
import com.example.data.model.TransactionEntity
import com.example.data.model.WalletEntity
import com.example.domain.MonthInsights

enum class AppTab(val label: String) {
    HOME("Tổng quan"),
    TRANSACTIONS("Giao dịch"),
    BUDGETS("Ngân sách"),
    REPORTS("Báo cáo")
}

enum class TxFilter {
    ALL,
    EXPENSE,
    INCOME,
    TRANSFER
}

/** [from] inclusive, [until] exclusive. */
data class DateRange(val from: Long, val until: Long)

enum class TxSortOrder(val label: String) {
    NEWEST("Mới nhất"),
    OLDEST("Cũ nhất"),
    AMOUNT_DESC("Tiền nhiều"),
    AMOUNT_ASC("Tiền ít")
}

enum class BudgetFilter {
    ALL,
    EXCEEDED,
    WARNING,
    SAFE
}

data class SubcategoryAmount(
    val category: CategoryEntity,
    val amount: Long
)

data class QuickTxTemplate(
    val label: String,
    val type: String,
    val amount: Long,
    val categoryId: Long?,
    val walletId: Long,
    val toWalletId: Long? = null,
    val iconKey: String,
    val colorHex: Long,
    val note: String,
    /** Saved by the user, as opposed to derived from recent transactions. */
    val isSaved: Boolean = false
)

data class BudgetProgress(
    val budget: BudgetEntity,
    val category: CategoryEntity,
    val spentAmount: Long,
    val status: BudgetAlertStatus,
    val ratio: Float,
    val percent: Int,
    val remainingAmount: Long,
    val transactions: List<TransactionEntity>,
    val parentCategory: CategoryEntity? = null,
    val childCount: Int = 0,
    val subcategoryTotals: List<SubcategoryAmount> = emptyList()
) {
    val isExceeded: Boolean get() = status == BudgetAlertStatus.EXCEEDED
    val isWarning: Boolean get() = status == BudgetAlertStatus.WARNING
    val needsAlert: Boolean get() = budget.alertsEnabled && status != BudgetAlertStatus.SAFE
}

data class BudgetMonth(val yearMonth: String, val limit: Long, val spent: Long) {
    val percent: Int get() = percentOf(spent, limit)
}

data class CategoryBreakdown(
    val category: CategoryEntity,
    val amount: Long,
    val share: Float,
    val subcategoryBreakdown: List<SubcategoryAmount> = emptyList(),
    val txCount: Int = 0
)

/** One group of a cash-flow chart; [title] names it in full, [label] fits below the axis. */
data class FlowPoint(val label: String, val title: String, val income: Long, val expense: Long)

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
    val remainingAfter: Long,
    val isParentRollup: Boolean = false
)

data class FinanceUiState(
    val isLoading: Boolean = true,
    val selectedMonth: String = "",
    val selectedWalletId: Long? = null,
    val hideBalance: Boolean = false,
    val wallets: List<WalletEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val monthTransactions: List<TransactionEntity> = emptyList(),
    val filteredTransactions: List<TransactionEntity> = emptyList(),
    val groupedTransactions: List<DayTransactionGroup> = emptyList(),
    val recentTransactions: List<TransactionEntity> = emptyList(),
    val quickTemplates: List<QuickTxTemplate> = emptyList(),
    val lastUsedWalletId: Long? = null,
    val lastUsedExpenseCategoryId: Long? = null,
    val lastUsedIncomeCategoryId: Long? = null,
    val txFilter: TxFilter = TxFilter.ALL,
    val txSortOrder: TxSortOrder = TxSortOrder.NEWEST,
    val txParentCategoryId: Long? = null,
    val txSubcategoryId: Long? = null,
    val filteredIncomeSum: Long = 0L,
    val filteredExpenseSum: Long = 0L,
    val searchQuery: String = "",
    val txRange: DateRange? = null,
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
    val canCopyBudgets: Boolean = false,
    val insights: MonthInsights? = null
) {
    val categoryMap: Map<Long, CategoryEntity> by lazy(LazyThreadSafetyMode.PUBLICATION) { categories.associateBy { it.id } }

    val parentCategories: List<CategoryEntity>
        get() = categories.filter { it.parentId == null }

    val childrenByParent: Map<Long, List<CategoryEntity>>
        get() = categories.filter { it.parentId != null }.groupBy { it.parentId!! }

    val walletMap: Map<Long, WalletEntity> by lazy(LazyThreadSafetyMode.PUBLICATION) { wallets.associateBy { it.id } }

    val hasActiveTxFilter: Boolean
        get() = txFilter != TxFilter.ALL ||
            txParentCategoryId != null ||
            txSubcategoryId != null ||
            searchQuery.isNotBlank() ||
            txRange != null ||
            selectedWalletId != null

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
        get() = percentOf(totalBudgetSpent, totalBudgetLimit)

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

fun categoryDisplayPath(category: CategoryEntity?, categoryMap: Map<Long, CategoryEntity>): String {
    if (category == null) return "Khác"
    val parent = category.parentId?.let { categoryMap[it] }
    return if (parent != null) "${parent.name} · ${category.name}" else category.name
}

fun matchesCategoryHierarchyFilter(
    categoryId: Long?,
    parentFilterId: Long?,
    subFilterId: Long?,
    categoryMap: Map<Long, CategoryEntity>
): Boolean {
    if (subFilterId != null) {
        return categoryId == subFilterId
    }
    if (parentFilterId != null) {
        if (categoryId == parentFilterId) return true
        val cat = categoryId?.let { categoryMap[it] } ?: return false
        return cat.parentId == parentFilterId
    }
    return true
}

/** Whole percent, rounded half up with integer arithmetic so that large amounts stay exact. */
fun percentOf(part: Long, whole: Long): Int =
    if (whole <= 0L) 0 else ((part * 200L + whole) / (2L * whole)).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

fun computeBudgetStatus(
    spent: Long,
    limit: Long,
    thresholdPercent: Int
): BudgetAlertStatus {
    if (limit <= 0L) return BudgetAlertStatus.SAFE
    if (spent > limit) return BudgetAlertStatus.EXCEEDED
    if (spent * 100L >= limit * thresholdPercent.toLong()) return BudgetAlertStatus.WARNING
    return BudgetAlertStatus.SAFE
}

fun buildBudgetProgress(
    budget: BudgetEntity,
    category: CategoryEntity,
    monthExpenseTxs: List<TransactionEntity>,
    allCategories: List<CategoryEntity> = emptyList()
): BudgetProgress {
    val categoryMap = allCategories.associateBy { it.id }
    val children = if (category.isParent) {
        allCategories.filter { it.parentId == category.id }
    } else {
        emptyList()
    }
    val matchingIds = buildSet {
        add(budget.categoryId)
        children.forEach { add(it.id) }
    }

    val matchingTxs = monthExpenseTxs.filter { it.categoryId in matchingIds }
    val spent = matchingTxs.sumOf { it.amount }
    val ratio = if (budget.limitAmount > 0L) spent.toFloat() / budget.limitAmount.toFloat() else 0f
    val percent = percentOf(spent, budget.limitAmount)
    val status = computeBudgetStatus(spent, budget.limitAmount, budget.alertThresholdPercent)

    val subTotals = if (children.isNotEmpty()) {
        matchingTxs
            .groupBy { it.categoryId }
            .mapNotNull { (catId, list) ->
                val cat = catId?.let { categoryMap[it] } ?: return@mapNotNull null
                SubcategoryAmount(category = cat, amount = list.sumOf { it.amount })
            }
            .sortedByDescending { it.amount }
    } else {
        emptyList()
    }

    return BudgetProgress(
        budget = budget,
        category = category,
        spentAmount = spent,
        status = status,
        ratio = ratio,
        percent = percent,
        remainingAmount = budget.limitAmount - spent,
        transactions = matchingTxs.sortedByDescending { it.timestamp },
        parentCategory = category.parentId?.let { categoryMap[it] },
        childCount = children.size,
        subcategoryTotals = subTotals
    )
}
