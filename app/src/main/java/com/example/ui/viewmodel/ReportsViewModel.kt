package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.dao.CategoryTotal
import com.example.data.dao.DailyTotal
import com.example.data.dao.MonthlyCategoryTotal
import com.example.data.model.CategoryEntity
import com.example.data.model.TransactionEntity
import com.example.data.model.TransactionType
import com.example.data.model.WalletEntity
import com.example.data.repository.FinanceRepository
import com.example.domain.AppTime
import com.example.domain.PeriodKind
import com.example.domain.ReportPeriod
import com.example.ui.state.CategoryBreakdown
import com.example.ui.state.FlowPoint
import com.example.ui.state.SubcategoryAmount
import com.example.ui.state.matchesCategoryHierarchyFilter
import com.example.ui.util.formatMonthShort
import com.example.ui.util.formatShortDate
import com.example.ui.util.formatYearMonthDisplay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

data class ReportControls(
    val period: ReportPeriod,
    val showExpense: Boolean = true,
    val parentId: Long? = null,
    val subcategoryId: Long? = null,
    val trendMonths: Int = 6
) {
    val hasCategoryFilter: Boolean get() = parentId != null || subcategoryId != null
}

data class CashFlow(val income: Long = 0L, val expense: Long = 0L) { val net: Long get() = income - expense }

data class ReportsUiState(
    val isLoading: Boolean = true,
    val controls: ReportControls,
    val categories: List<CategoryEntity> = emptyList(),
    val wallets: List<WalletEntity> = emptyList(),
    val current: CashFlow = CashFlow(),
    val previous: CashFlow = CashFlow(),
    val lastYear: CashFlow = CashFlow(),
    val breakdown: List<CategoryBreakdown> = emptyList(),
    /** Days of the period, or its months when it is longer than two months. Empty for a single day. */
    val periodTrend: List<FlowPoint> = emptyList(),
    val monthTrend: List<FlowPoint> = emptyList(),
    /** Only loaded for a selected category. */
    val transactions: List<TransactionEntity> = emptyList()
) {
    val categoryMap: Map<Long, CategoryEntity> by lazy(LazyThreadSafetyMode.PUBLICATION) { categories.associateBy { it.id } }
    val walletMap: Map<Long, WalletEntity> by lazy(LazyThreadSafetyMode.PUBLICATION) { wallets.associateBy { it.id } }
}

/** All sums come from SQL aggregates; single transactions are only loaded for a selected category. */
@OptIn(ExperimentalCoroutinesApi::class)
class ReportsViewModel(private val finance: FinanceRepository, now: () -> Long = System::currentTimeMillis) : ViewModel() {
    private val controls = MutableStateFlow(ReportControls(ReportPeriod.of(PeriodKind.MONTH, now())))

    private data class Totals(
        val controls: ReportControls, val current: List<CategoryTotal>, val previous: List<CategoryTotal>,
        val lastYear: List<CategoryTotal>, val daily: List<DailyTotal>, val transactions: List<TransactionEntity>
    )

    private val totals = controls.flatMapLatest { c ->
        fun totalsOf(p: ReportPeriod) = finance.observeCategoryTotals(p.from, p.until)
        combine(
            totalsOf(c.period), totalsOf(c.period.previous()), totalsOf(c.period.lastYear()),
            finance.observeDailyTotals(c.period.from, c.period.until),
            if (c.hasCategoryFilter) finance.observeTransactions(c.period.from, c.period.until) else flowOf(emptyList())
        ) { current, previous, lastYear, daily, transactions -> Totals(c, current, previous, lastYear, daily, transactions) }
    }

    val uiState: StateFlow<ReportsUiState> = combine(
        totals, finance.monthlyCategoryTotals, finance.categories, finance.wallets, ::build
    ).flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReportsUiState(controls = controls.value))

    private fun build(
        totals: Totals, monthly: List<MonthlyCategoryTotal>, categories: List<CategoryEntity>, wallets: List<WalletEntity>
    ): ReportsUiState {
        val c = totals.controls
        val byId = categories.associateBy { it.id }
        fun matches(categoryId: Long?) = matchesCategoryHierarchyFilter(categoryId, c.parentId, c.subcategoryId, byId)
        fun List<CategoryTotal>.flow() = filter { matches(it.categoryId) }.let { rows ->
            CashFlow(rows.filter { it.type == INCOME }.sumOf { it.total }, rows.filter { it.type == EXPENSE }.sumOf { it.total })
        }
        val type = if (c.showExpense) EXPENSE else INCOME
        val anchorMonth = AppTime.yearMonth(c.period.until - 1)
        return ReportsUiState(
            isLoading = false,
            controls = c,
            categories = categories,
            wallets = wallets,
            current = totals.current.flow(),
            previous = totals.previous.flow(),
            lastYear = totals.lastYear.flow(),
            breakdown = breakdown(totals.current.filter { it.type == type && matches(it.categoryId) }, byId, c),
            periodTrend = periodTrend(c.period, totals.daily.filter { matches(it.categoryId) }),
            monthTrend = (c.trendMonths - 1 downTo 0).map { back ->
                val month = AppTime.addMonths(anchorMonth, -back)
                val rows = monthly.filter { it.yearMonth == month && matches(it.categoryId) }
                FlowPoint(
                    formatMonthShort(month), formatYearMonthDisplay(month),
                    rows.filter { it.type == INCOME }.sumOf { it.total }, rows.filter { it.type == EXPENSE }.sumOf { it.total }
                )
            },
            transactions = totals.transactions.filter { it.type == type && matches(it.categoryId) }
                .sortedWith(compareByDescending<TransactionEntity> { it.timestamp }.thenByDescending { it.id })
        )
    }

    private fun breakdown(rows: List<CategoryTotal>, byId: Map<Long, CategoryEntity>, c: ReportControls): List<CategoryBreakdown> {
        val sum = rows.sumOf { it.total }
        // Whole groups by default; inside a selected group its own subcategories.
        val groups = rows.groupBy { row ->
            val category = row.categoryId?.let { byId[it] }
            if (c.hasCategoryFilter) category?.id else category?.parentId ?: category?.id
        }
        return groups.map { (id, list) ->
            val amount = list.sumOf { it.total }
            CategoryBreakdown(
                category = id?.let { byId[it] } ?: UNCATEGORIZED,
                amount = amount,
                share = if (sum > 0L) amount.toFloat() / sum else 0f,
                subcategoryBreakdown = list.mapNotNull { row ->
                    byId[row.categoryId]?.takeIf { it.parentId != null }?.let { SubcategoryAmount(it, row.total) }
                }.sortedByDescending { it.amount },
                txCount = list.sumOf { it.txCount }
            )
        }.sortedByDescending { it.amount }
    }

    private fun periodTrend(period: ReportPeriod, daily: List<DailyTotal>): List<FlowPoint> {
        if (period.days <= 1) return emptyList()
        fun sum(rows: List<DailyTotal>, type: String) = rows.filter { it.type == type }.sumOf { it.total }
        // DailyTotal.day counts from 1970-01-01 in Vietnam time; its noon is an instant safely inside that day.
        fun instantOf(day: Long) = day * AppTime.DAY_MS + 5L * 3_600_000L
        if (period.days <= 62) {
            val byDay = daily.groupBy { AppTime.dayKey(instantOf(it.day)) }
            return (0 until period.days).map { index ->
                val at = period.from + index * AppTime.DAY_MS
                val rows = byDay[AppTime.dayKey(at)].orEmpty()
                FlowPoint(AppTime.dayKey(at).takeLast(2).toInt().toString(), formatShortDate(at), sum(rows, INCOME), sum(rows, EXPENSE))
            }
        }
        val byMonth = daily.groupBy { AppTime.yearMonth(instantOf(it.day)) }
        val last = AppTime.yearMonth(period.until - 1)
        return generateSequence(AppTime.yearMonth(period.from)) { AppTime.addMonths(it, 1) }.takeWhile { it <= last }.take(60).map { month ->
            val rows = byMonth[month].orEmpty()
            FlowPoint(formatMonthShort(month), formatYearMonthDisplay(month), sum(rows, INCOME), sum(rows, EXPENSE))
        }.toList()
    }

    fun setKind(kind: PeriodKind) = controls.update {
        // Stay at the dates on screen, but prefer today when they contain it.
        val now = System.currentTimeMillis()
        val anchor = if (now in it.period.from until it.period.until) now else it.period.from
        it.copy(period = if (kind == PeriodKind.CUSTOM) ReportPeriod(kind, it.period.from, it.period.until) else ReportPeriod.of(kind, anchor))
    }
    fun setCustom(first: Long, last: Long) = controls.update { it.copy(period = ReportPeriod.custom(first, last)) }
    fun step(by: Int) = controls.update { it.copy(period = it.period.step(by)) }
    fun setShowExpense(show: Boolean) = controls.update { it.copy(showExpense = show, parentId = null, subcategoryId = null) }
    fun setParent(id: Long?) = controls.update { it.copy(parentId = id, subcategoryId = null) }
    fun setSubcategory(id: Long?) = controls.update { it.copy(subcategoryId = id) }
    fun setTrendMonths(months: Int) = controls.update { it.copy(trendMonths = months) }
    fun clearCategory() = setParent(null)

    class Factory(private val finance: FinanceRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = ReportsViewModel(finance) as T
    }

    companion object {
        private val INCOME = TransactionType.INCOME.name
        private val EXPENSE = TransactionType.EXPENSE.name
        /** Shown for transactions whose category was deleted. Id 0 never exists in the database. */
        val UNCATEGORIZED = CategoryEntity(id = 0L, name = "Khác", type = EXPENSE, iconKey = "other", colorHex = 0xFF64748B)
    }
}
