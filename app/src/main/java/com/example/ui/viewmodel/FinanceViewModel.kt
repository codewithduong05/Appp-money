package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.BudgetAlertStatus
import com.example.data.model.BudgetEntity
import com.example.data.model.CategoryEntity
import com.example.data.model.CategoryType
import com.example.data.model.TransactionEntity
import com.example.data.model.TransactionType
import com.example.data.model.WalletEntity
import com.example.data.repository.FinanceRepository
import com.example.ui.state.BudgetAlertNotice
import com.example.ui.state.BudgetFilter
import com.example.ui.state.BudgetImpactPreview
import com.example.ui.state.BudgetProgress
import com.example.ui.state.CategoryBreakdown
import com.example.ui.state.DayTransactionGroup
import com.example.ui.state.FinanceUiState
import com.example.ui.state.MonthlyTrendPoint
import com.example.ui.state.QuickTxTemplate
import com.example.ui.state.SubcategoryAmount
import com.example.ui.state.TxFilter
import com.example.ui.state.TxSortOrder
import com.example.ui.state.buildBudgetProgress
import com.example.ui.state.computeBudgetStatus
import com.example.ui.state.matchesCategoryHierarchyFilter
import com.example.ui.util.currentYearMonth
import com.example.ui.util.dayKeyFromTimestamp
import com.example.ui.util.formatDayHeader
import com.example.ui.util.formatMonthShort
import com.example.ui.util.yearMonthFromTimestamp
import com.example.ui.util.yearMonthOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class FinanceViewModel(private val repository: FinanceRepository) : ViewModel() {

    private val _selectedMonth = MutableStateFlow(currentYearMonth())
    private val _selectedWalletId = MutableStateFlow<Long?>(null)
    private val _hideBalance = MutableStateFlow(false)

    // Transactions filter & sort
    private val _txFilter = MutableStateFlow(TxFilter.ALL)
    private val _txSortOrder = MutableStateFlow(TxSortOrder.NEWEST)
    private val _txParentCategoryId = MutableStateFlow<Long?>(null)
    private val _txSubcategoryId = MutableStateFlow<Long?>(null)
    private val _searchQuery = MutableStateFlow("")

    // Reports filter
    private val _reportShowExpense = MutableStateFlow(true)
    private val _reportParentCategoryId = MutableStateFlow<Long?>(null)
    private val _reportSubcategoryId = MutableStateFlow<Long?>(null)

    private val _budgetFilter = MutableStateFlow(BudgetFilter.ALL)

    // Fast entry remembered defaults
    private val _lastUsedWalletId = MutableStateFlow<Long?>(null)
    private val _lastUsedExpenseCategoryId = MutableStateFlow<Long?>(null)
    private val _lastUsedIncomeCategoryId = MutableStateFlow<Long?>(null)

    private val _budgetAlerts = MutableSharedFlow<BudgetAlertNotice>(extraBufferCapacity = 4)
    val budgetAlerts: SharedFlow<BudgetAlertNotice> = _budgetAlerts.asSharedFlow()

    private val _statusMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val statusMessages: SharedFlow<String> = _statusMessages.asSharedFlow()

    private val _undoDeleteEvent = MutableSharedFlow<TransactionEntity>(extraBufferCapacity = 2)
    val undoDeleteEvent: SharedFlow<TransactionEntity> = _undoDeleteEvent.asSharedFlow()

    private val _dataChangedEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
    val dataChangedEvent: SharedFlow<Unit> = _dataChangedEvent.asSharedFlow()

    private val _currentAllTransactions = MutableStateFlow<List<TransactionEntity>>(emptyList())
    private val _currentAllBudgets = MutableStateFlow<List<BudgetEntity>>(emptyList())
    private val _currentCategories = MutableStateFlow<List<CategoryEntity>>(emptyList())

    init {
        viewModelScope.launch {
            repository.ensureSeeded()
        }
    }

    private data class TxControls(
        val filter: TxFilter,
        val sortOrder: TxSortOrder,
        val parentCategoryId: Long?,
        val subcategoryId: Long?,
        val searchQuery: String
    )

    private data class ReportControls(
        val showExpense: Boolean,
        val parentCategoryId: Long?,
        val subcategoryId: Long?
    )

    private data class RememberedDefaults(
        val walletId: Long?,
        val expenseCategoryId: Long?,
        val incomeCategoryId: Long?
    )

    private data class AllUiControls(
        val selectedMonth: String,
        val selectedWalletId: Long?,
        val hideBalance: Boolean,
        val budgetFilter: BudgetFilter,
        val tx: TxControls,
        val report: ReportControls,
        val defaults: RememberedDefaults
    )

    private data class HeaderControls(
        val selectedMonth: String,
        val selectedWalletId: Long?,
        val hideBalance: Boolean,
        val budgetFilter: BudgetFilter
    )

    private val headerControlsFlow = combine(
        _selectedMonth,
        _selectedWalletId,
        _hideBalance,
        _budgetFilter
    ) { month, walletId, hide, budgetFilter ->
        HeaderControls(month, walletId, hide, budgetFilter)
    }

    private val txControlsFlow = combine(
        _txFilter,
        _txSortOrder,
        _txParentCategoryId,
        _txSubcategoryId,
        _searchQuery
    ) { filter, sort, parentId, subId, query ->
        TxControls(filter, sort, parentId, subId, query)
    }

    private val reportControlsFlow = combine(
        _reportShowExpense,
        _reportParentCategoryId,
        _reportSubcategoryId
    ) { showExpense, parentId, subId ->
        ReportControls(showExpense, parentId, subId)
    }

    private val defaultsFlow = combine(
        _lastUsedWalletId,
        _lastUsedExpenseCategoryId,
        _lastUsedIncomeCategoryId
    ) { wId, eCatId, iCatId ->
        RememberedDefaults(wId, eCatId, iCatId)
    }

    private val allControlsFlow = combine(
        headerControlsFlow,
        txControlsFlow,
        reportControlsFlow,
        defaultsFlow
    ) { header, tx, report, defaults ->
        AllUiControls(
            selectedMonth = header.selectedMonth,
            selectedWalletId = header.selectedWalletId,
            hideBalance = header.hideBalance,
            budgetFilter = header.budgetFilter,
            tx = tx,
            report = report,
            defaults = defaults
        )
    }

    val uiState: StateFlow<FinanceUiState> = combine(
        repository.wallets,
        repository.categories,
        repository.allTransactions,
        repository.allBudgets,
        allControlsFlow
    ) { wallets, categories, allTxs, allBudgets, controls ->
        _currentAllTransactions.value = allTxs
        _currentAllBudgets.value = allBudgets
        _currentCategories.value = categories

        val categoryMap = categories.associateBy { it.id }
        val totalBalance = wallets.sumOf { it.balance }
        val activeWalletId = controls.selectedWalletId?.takeIf { id -> wallets.any { it.id == id } }
        val displayBalance = if (activeWalletId == null) {
            totalBalance
        } else {
            wallets.firstOrNull { it.id == activeWalletId }?.balance ?: 0L
        }

        val monthTxsAllWallets = allTxs.filter { it.yearMonth == controls.selectedMonth }
        val monthTxs = if (activeWalletId == null) {
            monthTxsAllWallets
        } else {
            monthTxsAllWallets.filter { it.walletId == activeWalletId || it.toWalletId == activeWalletId }
        }

        val monthlyIncome = monthTxs
            .filter { it.type == TransactionType.INCOME.name }
            .sumOf { it.amount }
        val monthlyExpense = monthTxs
            .filter { it.type == TransactionType.EXPENSE.name }
            .sumOf { it.amount }

        val monthExpensesAllWallets = monthTxsAllWallets.filter { it.type == TransactionType.EXPENSE.name }
        val monthIncomesAllWallets = monthTxsAllWallets.filter { it.type == TransactionType.INCOME.name }
        val monthBudgets = allBudgets.filter { it.yearMonth == controls.selectedMonth }

        // Parent category budgets automatically include spending from all subcategories
        val progressList = monthBudgets.mapNotNull { budget ->
            val category = categoryMap[budget.categoryId] ?: return@mapNotNull null
            buildBudgetProgress(budget, category, monthExpensesAllWallets, categories)
        }.sortedWith(
            compareByDescending<BudgetProgress> {
                when (it.status) {
                    BudgetAlertStatus.EXCEEDED -> 3
                    BudgetAlertStatus.WARNING -> 2
                    BudgetAlertStatus.SAFE -> 1
                }
            }.thenByDescending { it.ratio }
        )

        val alertBudgets = progressList.filter { it.needsAlert }
        val budgetedCategoryIds = monthBudgets.map { it.categoryId }.toSet()
        val budgetProgressByCat = progressList.associateBy { it.category.id }

        // Dynamic breakdown builder: rolls up to parent categories when unfiltered,
        // or drills into subcategories when a parent category filter is active!
        fun buildBreakdown(
            txs: List<TransactionEntity>,
            parentFilterId: Long?,
            subFilterId: Long?
        ): List<CategoryBreakdown> {
            val filtered = txs.filter { tx ->
                matchesCategoryHierarchyFilter(tx.categoryId, parentFilterId, subFilterId, categoryMap)
            }
            val total = filtered.sumOf { it.amount }
            return if (parentFilterId != null && subFilterId == null) {
                filtered
                    .groupBy { it.categoryId }
                    .mapNotNull { (catId, list) ->
                        val cat = catId?.let { categoryMap[it] } ?: return@mapNotNull null
                        val sum = list.sumOf { it.amount }
                        val bp = budgetProgressByCat[cat.id]
                        CategoryBreakdown(
                            category = cat,
                            amount = sum,
                            share = if (total > 0L) sum.toFloat() / total.toFloat() else 0f,
                            budgetLimit = bp?.budget?.limitAmount,
                            budgetStatus = bp?.status,
                            txCount = list.size
                        )
                    }
                    .sortedByDescending { it.amount }
            } else {
                filtered
                    .groupBy { tx ->
                        val cat = tx.categoryId?.let { categoryMap[it] } ?: return@groupBy null
                        if (subFilterId != null) cat.id else (cat.parentId ?: cat.id)
                    }
                    .mapNotNull { (keyId, list) ->
                        val cat = keyId?.let { categoryMap[it] } ?: return@mapNotNull null
                        val sum = list.sumOf { it.amount }
                        val subBreakdown = list
                            .groupBy { it.categoryId }
                            .mapNotNull { (cid, subList) ->
                                val c = cid?.let { categoryMap[it] } ?: return@mapNotNull null
                                SubcategoryAmount(c, subList.sumOf { it.amount })
                            }
                            .sortedByDescending { it.amount }
                        val bp = budgetProgressByCat[cat.id]
                        CategoryBreakdown(
                            category = cat,
                            amount = sum,
                            share = if (total > 0L) sum.toFloat() / total.toFloat() else 0f,
                            budgetLimit = bp?.budget?.limitAmount,
                            budgetStatus = bp?.status,
                            subcategoryBreakdown = subBreakdown,
                            txCount = list.size
                        )
                    }
                    .sortedByDescending { it.amount }
            }
        }

        val expenseBreakdown = buildBreakdown(
            monthExpensesAllWallets,
            if (controls.report.showExpense) controls.report.parentCategoryId else null,
            if (controls.report.showExpense) controls.report.subcategoryId else null
        )
        val incomeBreakdown = buildBreakdown(
            monthIncomesAllWallets,
            if (!controls.report.showExpense) controls.report.parentCategoryId else null,
            if (!controls.report.showExpense) controls.report.subcategoryId else null
        )

        // Reports filtered totals, transactions & 6-month trend specifically for selected category filter
        val reportFilteredAllType = monthTxsAllWallets.filter { tx ->
            matchesCategoryHierarchyFilter(
                tx.categoryId,
                controls.report.parentCategoryId,
                controls.report.subcategoryId,
                categoryMap
            )
        }
        val reportIncomeSum = reportFilteredAllType
            .filter { it.type == TransactionType.INCOME.name }
            .sumOf { it.amount }
        val reportExpenseSum = reportFilteredAllType
            .filter { it.type == TransactionType.EXPENSE.name }
            .sumOf { it.amount }
        val reportFilteredTransactions = reportFilteredAllType
            .filter { tx ->
                if (controls.report.showExpense) tx.type == TransactionType.EXPENSE.name
                else tx.type == TransactionType.INCOME.name
            }
            .sortedWith(compareByDescending<TransactionEntity> { it.timestamp }.thenByDescending { it.id })

        val totalExpenseAllWallets = monthExpensesAllWallets.sumOf { it.amount }
        val unbudgetedCategories = categories
            .filter { it.type == CategoryType.EXPENSE.name && it.isParent && it.id !in budgetedCategoryIds }
            .map { parent ->
                val childIds = categories.filter { it.parentId == parent.id }.map { it.id }.toSet()
                val spent = monthExpensesAllWallets
                    .filter { it.categoryId == parent.id || it.categoryId in childIds }
                    .sumOf { it.amount }
                CategoryBreakdown(
                    category = parent,
                    amount = spent,
                    share = if (totalExpenseAllWallets > 0L) spent.toFloat() / totalExpenseAllWallets.toFloat() else 0f
                )
            }
            .sortedByDescending { it.amount }

        val topLevelBudgets = progressList.filter { bp ->
            bp.parentCategory == null || bp.parentCategory.id !in budgetedCategoryIds
        }

        // Transactions tab: filter by type + parent/subcategory + search query, then sort cleanly!
        val query = controls.tx.searchQuery.trim().lowercase()
        val filteredUnsorted = monthTxs.filter { tx ->
            val matchesType = when (controls.tx.filter) {
                TxFilter.ALL -> true
                TxFilter.EXPENSE -> tx.type == TransactionType.EXPENSE.name
                TxFilter.INCOME -> tx.type == TransactionType.INCOME.name
            }
            val matchesCategory = matchesCategoryHierarchyFilter(
                tx.categoryId,
                controls.tx.parentCategoryId,
                controls.tx.subcategoryId,
                categoryMap
            )
            val matchesQuery = if (query.isEmpty()) {
                true
            } else {
                val cat = tx.categoryId?.let { categoryMap[it] }
                val catName = cat?.name?.lowercase().orEmpty()
                val parentName = cat?.parentId?.let { categoryMap[it]?.name }?.lowercase().orEmpty()
                tx.note.lowercase().contains(query) || catName.contains(query) || parentName.contains(query)
            }
            matchesType && matchesCategory && matchesQuery
        }

        val filteredTxs = when (controls.tx.sortOrder) {
            TxSortOrder.NEWEST -> filteredUnsorted.sortedWith(compareByDescending<TransactionEntity> { it.timestamp }.thenByDescending { it.id })
            TxSortOrder.OLDEST -> filteredUnsorted.sortedWith(compareBy<TransactionEntity> { it.timestamp }.thenBy { it.id })
            TxSortOrder.AMOUNT_DESC -> filteredUnsorted.sortedWith(compareByDescending<TransactionEntity> { it.amount }.thenByDescending { it.timestamp })
            TxSortOrder.AMOUNT_ASC -> filteredUnsorted.sortedWith(compareBy<TransactionEntity> { it.amount }.thenByDescending { it.timestamp })
        }

        val filteredIncomeSum = filteredTxs
            .filter { it.type == TransactionType.INCOME.name }
            .sumOf { it.amount }
        val filteredExpenseSum = filteredTxs
            .filter { it.type == TransactionType.EXPENSE.name }
            .sumOf { it.amount }

        val grouped = filteredTxs
            .groupBy { dayKeyFromTimestamp(it.timestamp) }
            .entries
            .let { entries ->
                if (controls.tx.sortOrder == TxSortOrder.OLDEST) entries.sortedBy { it.key }
                else entries.sortedByDescending { it.key }
            }
            .map { (dayKey, items) ->
                val net = items.sumOf { tx ->
                    when (tx.type) {
                        TransactionType.INCOME.name -> tx.amount
                        TransactionType.EXPENSE.name -> -tx.amount
                        else -> 0L
                    }
                }
                DayTransactionGroup(
                    dayKey = dayKey,
                    headerLabel = formatDayHeader(items.first().timestamp),
                    dayNet = net,
                    transactions = items
                )
            }

        // 6-month overall trend + category-filtered trend
        val trends = (-5..0).map { offset ->
            val ym = yearMonthOffset(controls.selectedMonth, offset)
            val txsInYm = allTxs.filter { it.yearMonth == ym }
            MonthlyTrendPoint(
                yearMonth = ym,
                label = formatMonthShort(ym),
                income = txsInYm.filter { it.type == TransactionType.INCOME.name }.sumOf { it.amount },
                expense = txsInYm.filter { it.type == TransactionType.EXPENSE.name }.sumOf { it.amount }
            )
        }

        val reportTrends = if (controls.report.parentCategoryId == null && controls.report.subcategoryId == null) {
            trends
        } else {
            (-5..0).map { offset ->
                val ym = yearMonthOffset(controls.selectedMonth, offset)
                val txsInYm = allTxs.filter {
                    it.yearMonth == ym && matchesCategoryHierarchyFilter(
                        it.categoryId,
                        controls.report.parentCategoryId,
                        controls.report.subcategoryId,
                        categoryMap
                    )
                }
                MonthlyTrendPoint(
                    yearMonth = ym,
                    label = formatMonthShort(ym),
                    income = txsInYm.filter { it.type == TransactionType.INCOME.name }.sumOf { it.amount },
                    expense = txsInYm.filter { it.type == TransactionType.EXPENSE.name }.sumOf { it.amount }
                )
            }
        }

        // Build 1-tap quick templates from user's most recent unique expense entries
        val quickTemplates = allTxs
            .asSequence()
            .filter { it.type == TransactionType.EXPENSE.name && it.categoryId != null }
            .sortedByDescending { it.timestamp }
            .distinctBy { "${it.categoryId}_${it.amount}" }
            .take(5)
            .mapNotNull { tx ->
                val cat = categoryMap[tx.categoryId] ?: return@mapNotNull null
                QuickTxTemplate(
                    label = tx.note.takeIf { it.isNotBlank() && it.length <= 18 } ?: cat.name,
                    type = tx.type,
                    amount = tx.amount,
                    categoryId = cat.id,
                    walletId = tx.walletId,
                    iconKey = cat.iconKey,
                    colorHex = cat.colorHex,
                    note = tx.note
                )
            }
            .toList()

        val recentTxs = allTxs
            .filter { activeWalletId == null || it.walletId == activeWalletId || it.toWalletId == activeWalletId }
            .sortedWith(compareByDescending<TransactionEntity> { it.timestamp }.thenByDescending { it.id })
            .take(6)

        FinanceUiState(
            isLoading = false,
            selectedMonth = controls.selectedMonth,
            selectedWalletId = activeWalletId,
            hideBalance = controls.hideBalance,
            wallets = wallets,
            categories = categories,
            monthTransactions = monthTxs,
            filteredTransactions = filteredTxs,
            groupedTransactions = grouped,
            recentTransactions = recentTxs,
            quickTemplates = quickTemplates,
            lastUsedWalletId = controls.defaults.walletId,
            lastUsedExpenseCategoryId = controls.defaults.expenseCategoryId,
            lastUsedIncomeCategoryId = controls.defaults.incomeCategoryId,
            txFilter = controls.tx.filter,
            txSortOrder = controls.tx.sortOrder,
            txParentCategoryId = controls.tx.parentCategoryId,
            txSubcategoryId = controls.tx.subcategoryId,
            filteredIncomeSum = filteredIncomeSum,
            filteredExpenseSum = filteredExpenseSum,
            searchQuery = controls.tx.searchQuery,
            reportShowExpense = controls.report.showExpense,
            reportParentCategoryId = controls.report.parentCategoryId,
            reportSubcategoryId = controls.report.subcategoryId,
            reportIncomeSum = reportIncomeSum,
            reportExpenseSum = reportExpenseSum,
            reportFilteredTransactions = reportFilteredTransactions,
            reportTrendPoints = reportTrends,
            budgetFilter = controls.budgetFilter,
            budgetProgressList = progressList,
            alertBudgets = alertBudgets,
            unbudgetedExpenseCategories = unbudgetedCategories,
            totalBalance = totalBalance,
            displayBalance = displayBalance,
            monthlyIncome = monthlyIncome,
            monthlyExpense = monthlyExpense,
            totalBudgetLimit = topLevelBudgets.sumOf { it.budget.limitAmount },
            totalBudgetSpent = topLevelBudgets.sumOf { it.spentAmount },
            expenseBreakdown = expenseBreakdown,
            incomeBreakdown = incomeBreakdown,
            monthlyTrends = trends
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = FinanceUiState(selectedMonth = currentYearMonth())
        )

    fun selectMonth(yearMonth: String) {
        _selectedMonth.value = yearMonth
    }

    fun stepMonth(delta: Int) {
        _selectedMonth.value = yearMonthOffset(_selectedMonth.value, delta)
    }

    fun selectWallet(walletId: Long?) {
        _selectedWalletId.value = walletId
    }

    fun toggleHideBalance() {
        _hideBalance.value = !_hideBalance.value
    }

    fun setTxFilter(filter: TxFilter) {
        _txFilter.value = filter
        // Clear incompatible category filter when switching between expense and income
        val currentParentId = _txParentCategoryId.value
        if (currentParentId != null && filter != TxFilter.ALL) {
            val cat = _currentCategories.value.firstOrNull { it.id == currentParentId }
            val expectedType = if (filter == TxFilter.EXPENSE) CategoryType.EXPENSE.name else CategoryType.INCOME.name
            if (cat != null && cat.type != expectedType) {
                _txParentCategoryId.value = null
                _txSubcategoryId.value = null
            }
        }
    }

    fun setTxSortOrder(order: TxSortOrder) {
        _txSortOrder.value = order
    }

    fun setTxParentCategory(parentId: Long?) {
        _txParentCategoryId.value = parentId
        _txSubcategoryId.value = null
    }

    fun setTxSubcategory(subId: Long?) {
        _txSubcategoryId.value = subId
    }

    fun clearTxFilters() {
        _txFilter.value = TxFilter.ALL
        _txParentCategoryId.value = null
        _txSubcategoryId.value = null
        _searchQuery.value = ""
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setReportShowExpense(showExpense: Boolean) {
        _reportShowExpense.value = showExpense
        _reportParentCategoryId.value = null
        _reportSubcategoryId.value = null
    }

    fun setReportParentCategory(parentId: Long?) {
        _reportParentCategoryId.value = parentId
        _reportSubcategoryId.value = null
    }

    fun setReportSubcategory(subId: Long?) {
        _reportSubcategoryId.value = subId
    }

    fun clearReportCategoryFilter() {
        _reportParentCategoryId.value = null
        _reportSubcategoryId.value = null
    }

    fun setBudgetFilter(filter: BudgetFilter) {
        _budgetFilter.value = filter
    }

    fun previewBudgetImpact(
        categoryId: Long?,
        amount: Long,
        timestamp: Long,
        editingTxId: Long? = null
    ): BudgetImpactPreview? {
        if (categoryId == null || amount <= 0L) return null
        val ym = yearMonthFromTimestamp(timestamp)
        val allCats = _currentCategories.value
        val category = allCats.firstOrNull { it.id == categoryId } ?: return null
        val candidateIds = buildList {
            add(category.id)
            category.parentId?.let { add(it) }
        }

        val previews = candidateIds.mapNotNull { candidateId ->
            val budget = _currentAllBudgets.value.firstOrNull {
                it.categoryId == candidateId && it.yearMonth == ym
            } ?: return@mapNotNull null
            if (!budget.alertsEnabled || budget.limitAmount <= 0L) return@mapNotNull null
            val targetCat = allCats.firstOrNull { it.id == candidateId } ?: return@mapNotNull null

            val matchingIds = if (targetCat.isParent) {
                buildSet {
                    add(targetCat.id)
                    allCats.filter { it.parentId == targetCat.id }.forEach { add(it.id) }
                }
            } else {
                setOf(targetCat.id)
            }

            val currentSpent = _currentAllTransactions.value
                .filter {
                    it.type == TransactionType.EXPENSE.name &&
                        it.categoryId in matchingIds &&
                        it.yearMonth == ym &&
                        it.id != editingTxId
                }
                .sumOf { it.amount }

            val projected = currentSpent + amount
            val projectedPercent = ((projected.toFloat() / budget.limitAmount.toFloat()) * 100f).roundToInt()
            val projectedStatus = computeBudgetStatus(projected, budget.limitAmount, budget.alertThresholdPercent)

            BudgetImpactPreview(
                categoryName = targetCat.name,
                currentSpent = currentSpent,
                projectedSpent = projected,
                limitAmount = budget.limitAmount,
                thresholdPercent = budget.alertThresholdPercent,
                projectedPercent = projectedPercent,
                projectedStatus = projectedStatus,
                remainingAfter = budget.limitAmount - projected,
                isParentRollup = targetCat.id != category.id
            )
        }

        return previews.maxWithOrNull(
            compareBy<BudgetImpactPreview> {
                when (it.projectedStatus) {
                    BudgetAlertStatus.EXCEEDED -> 3
                    BudgetAlertStatus.WARNING -> 2
                    BudgetAlertStatus.SAFE -> 1
                }
            }.thenBy { it.projectedPercent }
        )
    }

    fun saveTransaction(
        existingId: Long = 0L,
        type: TransactionType,
        amount: Long,
        walletId: Long,
        toWalletId: Long?,
        categoryId: Long?,
        note: String,
        timestamp: Long
    ) {
        if (amount <= 0L) return
        val ym = yearMonthFromTimestamp(timestamp)
        _lastUsedWalletId.value = walletId
        if (type == TransactionType.EXPENSE && categoryId != null) {
            _lastUsedExpenseCategoryId.value = categoryId
        } else if (type == TransactionType.INCOME && categoryId != null) {
            _lastUsedIncomeCategoryId.value = categoryId
        }

        val tx = TransactionEntity(
            id = existingId,
            walletId = walletId,
            toWalletId = if (type == TransactionType.TRANSFER) toWalletId else null,
            categoryId = if (type == TransactionType.TRANSFER) null else categoryId,
            type = type.name,
            amount = amount,
            note = note.trim(),
            timestamp = timestamp,
            yearMonth = ym
        )
        viewModelScope.launch {
            val preview = if (type == TransactionType.EXPENSE) {
                previewBudgetImpact(categoryId, amount, timestamp, existingId.takeIf { it != 0L })
            } else {
                null
            }
            repository.saveTransaction(tx)
            _selectedMonth.value = ym
            _dataChangedEvent.tryEmit(Unit)
            if (preview != null && preview.projectedStatus != BudgetAlertStatus.SAFE) {
                _budgetAlerts.tryEmit(
                    BudgetAlertNotice(
                        categoryName = preview.categoryName,
                        status = preview.projectedStatus,
                        spentAmount = preview.projectedSpent,
                        limitAmount = preview.limitAmount,
                        percent = preview.projectedPercent
                    )
                )
            } else {
                _statusMessages.tryEmit(
                    if (existingId == 0L) "Đã thêm giao dịch thành công" else "Đã cập nhật giao dịch"
                )
            }
        }
    }

    fun deleteTransaction(tx: TransactionEntity) {
        viewModelScope.launch {
            repository.deleteTransaction(tx)
            _dataChangedEvent.tryEmit(Unit)
            _undoDeleteEvent.tryEmit(tx)
        }
    }

    fun undoDeleteTransaction(tx: TransactionEntity) {
        viewModelScope.launch {
            repository.saveTransaction(tx.copy(id = 0L))
            _dataChangedEvent.tryEmit(Unit)
        }
    }

    fun saveBudget(
        id: Long = 0L,
        categoryId: Long,
        yearMonth: String,
        limitAmount: Long,
        alertThresholdPercent: Int,
        alertsEnabled: Boolean
    ) {
        if (limitAmount <= 0L) return
        viewModelScope.launch {
            repository.upsertBudget(
                BudgetEntity(
                    id = id,
                    categoryId = categoryId,
                    yearMonth = yearMonth,
                    limitAmount = limitAmount,
                    alertThresholdPercent = alertThresholdPercent.coerceIn(50, 95),
                    alertsEnabled = alertsEnabled
                )
            )
            _dataChangedEvent.tryEmit(Unit)
            _statusMessages.tryEmit("Đã lưu hạn mức ngân sách")
        }
    }

    fun deleteBudget(budgetId: Long) {
        viewModelScope.launch {
            repository.deleteBudget(budgetId)
            _dataChangedEvent.tryEmit(Unit)
            _statusMessages.tryEmit("Đã xóa ngân sách danh mục")
        }
    }

    fun saveWallet(wallet: WalletEntity) {
        viewModelScope.launch {
            repository.saveWallet(wallet)
            _dataChangedEvent.tryEmit(Unit)
            _statusMessages.tryEmit(
                if (wallet.id == 0L) "Đã thêm ví ${wallet.name}" else "Đã cập nhật ví ${wallet.name}"
            )
        }
    }

    fun deleteWallet(wallet: WalletEntity) {
        viewModelScope.launch {
            if (_selectedWalletId.value == wallet.id) {
                _selectedWalletId.value = null
            }
            repository.deleteWallet(wallet)
            _dataChangedEvent.tryEmit(Unit)
            _statusMessages.tryEmit("Đã xóa ví ${wallet.name}")
        }
    }

    fun addCategory(
        name: String,
        type: CategoryType,
        iconKey: String,
        colorHex: Long,
        parentId: Long? = null
    ) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.addCategory(
                CategoryEntity(
                    name = name.trim(),
                    type = type.name,
                    iconKey = iconKey,
                    colorHex = colorHex,
                    parentId = parentId
                )
            )
            _dataChangedEvent.tryEmit(Unit)
            val label = if (parentId == null) "danh mục cha" else "danh mục con"
            _statusMessages.tryEmit("Đã thêm $label ${name.trim()}")
        }
    }

    fun updateCategory(
        category: CategoryEntity,
        applyColorToChildren: Boolean = false
    ) {
        if (category.name.isBlank()) return
        viewModelScope.launch {
            repository.updateCategory(
                category = category.copy(name = category.name.trim()),
                applyColorToChildren = applyColorToChildren
            )
            _dataChangedEvent.tryEmit(Unit)
            val label = if (category.isParent) "danh mục cha" else "danh mục con"
            _statusMessages.tryEmit("Đã cập nhật $label ${category.name.trim()}")
        }
    }

    fun deleteCategory(category: CategoryEntity) {
        viewModelScope.launch {
            repository.deleteCategory(category)
            if (_txParentCategoryId.value == category.id || _txSubcategoryId.value == category.id) {
                _txParentCategoryId.value = null
                _txSubcategoryId.value = null
            }
            if (_reportParentCategoryId.value == category.id || _reportSubcategoryId.value == category.id) {
                _reportParentCategoryId.value = null
                _reportSubcategoryId.value = null
            }
            _dataChangedEvent.tryEmit(Unit)
            _statusMessages.tryEmit("Đã xóa danh mục ${category.name}")
        }
    }

    fun resetDemoData() {
        viewModelScope.launch {
            repository.resetDemoData()
            _selectedWalletId.value = null
            _txParentCategoryId.value = null
            _txSubcategoryId.value = null
            _reportParentCategoryId.value = null
            _reportSubcategoryId.value = null
            _selectedMonth.value = currentYearMonth()
            _dataChangedEvent.tryEmit(Unit)
            _statusMessages.tryEmit("Đã khôi phục dữ liệu mẫu")
        }
    }

    class Factory(private val repository: FinanceRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return FinanceViewModel(repository) as T
        }
    }
}
