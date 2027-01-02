package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.dao.MonthlyCategoryTotal
import com.example.data.model.BudgetAlertStatus
import com.example.data.model.BudgetEntity
import com.example.data.model.CategoryEntity
import com.example.data.model.CategoryType
import com.example.data.model.TransactionEntity
import com.example.data.model.TransactionType
import com.example.data.model.WalletEntity
import com.example.data.model.TxTemplateEntity
import com.example.data.preferences.EntryDefaults
import com.example.data.preferences.UserPreferences
import com.example.data.repository.FinanceRepository
import com.example.domain.AppTime
import com.example.domain.InsightCalculator
import com.example.domain.ValidationException
import com.example.ui.state.BudgetAlertNotice
import com.example.ui.state.BudgetFilter
import com.example.ui.state.BudgetImpactPreview
import com.example.ui.state.BudgetMonth
import com.example.ui.state.BudgetProgress
import com.example.ui.state.CategoryBreakdown
import com.example.ui.state.DayTransactionGroup
import com.example.ui.state.FinanceUiState
import com.example.ui.state.QuickTxTemplate
import com.example.ui.state.DateRange
import com.example.ui.state.TxFilter
import com.example.ui.state.TxSortOrder
import com.example.ui.state.buildBudgetProgress
import com.example.ui.state.computeBudgetStatus
import com.example.ui.state.matchesCategoryHierarchyFilter
import com.example.ui.state.percentOf
import com.example.ui.util.currentYearMonth
import com.example.ui.util.dayKeyFromTimestamp
import com.example.ui.util.formatDayHeader
import com.example.ui.util.yearMonthFromTimestamp
import com.example.ui.util.yearMonthOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class FinanceViewModel(
    private val repository: FinanceRepository,
    private val preferences: UserPreferences,
    /** Called after every successful change to the user's data. */
    private val onDataChanged: () -> Unit = {}
) : ViewModel() {

    private val _selectedMonth = MutableStateFlow(currentYearMonth())
    private val _selectedWalletId = MutableStateFlow<Long?>(null)

    // Transactions filter & sort
    private val _txFilter = MutableStateFlow(TxFilter.ALL)
    private val _txSortOrder = MutableStateFlow(TxSortOrder.NEWEST)
    private val _txParentCategoryId = MutableStateFlow<Long?>(null)
    private val _txSubcategoryId = MutableStateFlow<Long?>(null)
    private val _searchQuery = MutableStateFlow("")
    private val _txRange = MutableStateFlow<DateRange?>(null)

    private val _budgetFilter = MutableStateFlow(BudgetFilter.ALL)

    private val _budgetAlerts = MutableSharedFlow<BudgetAlertNotice>(extraBufferCapacity = 4)
    val budgetAlerts: SharedFlow<BudgetAlertNotice> = _budgetAlerts.asSharedFlow()

    private val _statusMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val statusMessages: SharedFlow<String> = _statusMessages.asSharedFlow()

    private val _undoDeleteEvent = MutableSharedFlow<TransactionEntity>(extraBufferCapacity = 2)
    val undoDeleteEvent: SharedFlow<TransactionEntity> = _undoDeleteEvent.asSharedFlow()

    private data class TxControls(
        val filter: TxFilter,
        val sortOrder: TxSortOrder,
        val parentCategoryId: Long?,
        val subcategoryId: Long?,
        val searchQuery: String
    )

    private data class AllUiControls(
        val selectedWalletId: Long?,
        val hideBalance: Boolean,
        val budgetFilter: BudgetFilter,
        val defaults: EntryDefaults,
        val tx: TxControls
    )

    /** A month together with its transactions, so the two can never be shown out of step. */
    private data class MonthData(val yearMonth: String, val transactions: List<TransactionEntity>)
    private data class ListData(val range: DateRange?, val transactions: List<TransactionEntity>)
    private data class HistoryData(
        val recent: List<TransactionEntity>,
        val latestEntries: List<TransactionEntity>,
        val templates: List<TxTemplateEntity>
    )
    private data class LedgerData(
        val wallets: List<WalletEntity>,
        val categories: List<CategoryEntity>,
        val totals: List<MonthlyCategoryTotal>,
        val budgets: List<BudgetEntity>
    )

    init {
        viewModelScope.launch {
            repository.ensureSeeded()
            repository.reconcileBalances()
            if (repository.generateDueRecurring() > 0) onDataChanged()
        }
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

    private val controlsFlow = combine(
        _selectedWalletId, preferences.hideBalance, _budgetFilter, preferences.entryDefaults, txControlsFlow, ::AllUiControls
    )

    private val monthFlow = _selectedMonth.flatMapLatest { month ->
        repository.observeTransactionsByMonth(month).map { MonthData(month, it) }
    }

    private val listFlow = combine(_selectedMonth, _txRange, ::Pair).flatMapLatest { (month, range) ->
        val source = if (range == null) repository.observeTransactionsByMonth(month)
        else repository.observeTransactions(range.from, range.until)
        source.map { ListData(range, it) }
    }

    private val historyFlow = combine(
        _selectedWalletId.flatMapLatest { repository.observeRecentTransactions(it, 6) },
        repository.observeRecentTransactions(null, 100),
        repository.templates,
        ::HistoryData
    )

    private val ledgerFlow = combine(
        repository.wallets, repository.categories, repository.monthlyCategoryTotals, repository.allBudgets, ::LedgerData
    )

    /** Latest loaded ledger for synchronous questions from the entry form, such as the budget preview. */
    private val _ledger = MutableStateFlow(LedgerData(emptyList(), emptyList(), emptyList(), emptyList()))

    val uiState: StateFlow<FinanceUiState> = combine(
        ledgerFlow, monthFlow, listFlow, historyFlow, controlsFlow
    ) { ledger, month, list, history, controls ->
        _ledger.value = ledger
        val (wallets, categories, totals, allBudgets) = ledger

        val categoryMap = categories.associateBy { it.id }
        val totalBalance = wallets.sumOf { it.balance }
        val activeWalletId = controls.selectedWalletId?.takeIf { id -> wallets.any { it.id == id } }
        val displayBalance = if (activeWalletId == null) {
            totalBalance
        } else {
            wallets.firstOrNull { it.id == activeWalletId }?.balance ?: 0L
        }

        fun List<TransactionEntity>.ofActiveWallet() = if (activeWalletId == null) this
        else filter { it.walletId == activeWalletId || it.toWalletId == activeWalletId }

        val monthTxsAllWallets = month.transactions
        val monthTxs = monthTxsAllWallets.ofActiveWallet()

        val monthlyIncome = monthTxs
            .filter { it.type == TransactionType.INCOME.name }
            .sumOf { it.amount }
        val monthlyExpense = monthTxs
            .filter { it.type == TransactionType.EXPENSE.name }
            .sumOf { it.amount }

        val monthExpensesAllWallets = monthTxsAllWallets.filter { it.type == TransactionType.EXPENSE.name }
        val monthBudgets = allBudgets.filter { it.yearMonth == month.yearMonth }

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
        val filteredUnsorted = list.transactions.ofActiveWallet().filter { tx ->
            val matchesType = when (controls.tx.filter) {
                TxFilter.ALL -> true
                TxFilter.EXPENSE -> tx.type == TransactionType.EXPENSE.name
                TxFilter.INCOME -> tx.type == TransactionType.INCOME.name
                TxFilter.TRANSFER -> tx.type == TransactionType.TRANSFER.name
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
                tx.note.lowercase().contains(query) || catName.contains(query) || parentName.contains(query) ||
                    (query.all { it.isDigit() } && tx.amount.toString().contains(query))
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

        // Saved templates first, then the most recent distinct expenses.
        val savedTemplates = history.templates.map { template ->
            val category = template.categoryId?.let { categoryMap[it] }
            QuickTxTemplate(
                label = template.name,
                type = template.type,
                amount = template.amount,
                categoryId = template.categoryId,
                walletId = template.walletId,
                toWalletId = template.toWalletId,
                iconKey = category?.iconKey ?: "wallet",
                colorHex = category?.colorHex ?: 0xFF2563EB,
                note = template.note,
                isSaved = true
            )
        }
        val recentTemplates = history.latestEntries
            .asSequence()
            .filter { it.type == TransactionType.EXPENSE.name && it.categoryId != null }
            .distinctBy { it.categoryId to it.amount }
            .filter { tx -> savedTemplates.none { it.categoryId == tx.categoryId && it.amount == tx.amount } }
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
            .take(5)

        val totalBudgetLimit = topLevelBudgets.sumOf { it.budget.limitAmount }
        val totalBudgetSpent = topLevelBudgets.sumOf { it.spentAmount }

        FinanceUiState(
            isLoading = false,
            selectedMonth = month.yearMonth,
            selectedWalletId = activeWalletId,
            hideBalance = controls.hideBalance,
            wallets = wallets,
            categories = categories,
            monthTransactions = monthTxs,
            filteredTransactions = filteredTxs,
            groupedTransactions = grouped,
            recentTransactions = history.recent,
            quickTemplates = savedTemplates + recentTemplates,
            lastUsedWalletId = controls.defaults.walletId,
            lastUsedExpenseCategoryId = controls.defaults.expenseCategoryId,
            lastUsedIncomeCategoryId = controls.defaults.incomeCategoryId,
            txFilter = controls.tx.filter,
            txSortOrder = controls.tx.sortOrder,
            txParentCategoryId = controls.tx.parentCategoryId,
            txSubcategoryId = controls.tx.subcategoryId,
            txRange = list.range,
            filteredIncomeSum = filteredIncomeSum,
            filteredExpenseSum = filteredExpenseSum,
            searchQuery = controls.tx.searchQuery,
            budgetFilter = controls.budgetFilter,
            budgetProgressList = progressList,
            alertBudgets = alertBudgets,
            unbudgetedExpenseCategories = unbudgetedCategories,
            canCopyBudgets = AppTime.addMonths(month.yearMonth, -1).let { previous ->
                allBudgets.any { it.yearMonth == previous && it.categoryId !in budgetedCategoryIds }
            },
            totalBalance = totalBalance,
            displayBalance = displayBalance,
            monthlyIncome = monthlyIncome,
            monthlyExpense = monthlyExpense,
            totalBudgetLimit = totalBudgetLimit,
            totalBudgetSpent = totalBudgetSpent,
            insights = InsightCalculator.calculate(
                yearMonth = month.yearMonth,
                monthTransactions = monthTxsAllWallets,
                totals = totals,
                categories = categoryMap,
                budgetRemaining = (totalBudgetLimit - totalBudgetSpent).takeIf { topLevelBudgets.isNotEmpty() }
            )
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

    fun toggleHideBalance() = preferences.setHideBalance(!preferences.hideBalance.value)

    fun setTxRange(range: DateRange?) {
        _txRange.value = range
    }

    fun setTxFilter(filter: TxFilter) {
        _txFilter.value = filter
        // Clear incompatible category filter when switching between expense and income
        val currentParentId = _txParentCategoryId.value
        if (currentParentId != null && filter != TxFilter.ALL) {
            val cat = _ledger.value.categories.firstOrNull { it.id == currentParentId }
            val expectedType = if (filter == TxFilter.EXPENSE) CategoryType.EXPENSE.name else CategoryType.INCOME.name
            if (filter == TxFilter.TRANSFER || (cat != null && cat.type != expectedType)) {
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
        _txRange.value = null
        _selectedWalletId.value = null
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    /** Earlier months in which [categoryId] had a budget, newest first. A parent includes its children. */
    fun budgetHistory(categoryId: Long, before: String): List<BudgetMonth> {
        val (_, categories, totals, budgets) = _ledger.value
        val ids = categories.filter { it.id == categoryId || it.parentId == categoryId }.mapTo(HashSet()) { it.id }
        return budgets.filter { it.categoryId == categoryId && it.yearMonth < before }
            .sortedByDescending { it.yearMonth }.take(6)
            .map { budget ->
                val spent = totals.filter {
                    it.yearMonth == budget.yearMonth && it.type == TransactionType.EXPENSE.name && it.categoryId in ids
                }.sumOf { it.total }
                BudgetMonth(budget.yearMonth, budget.limitAmount, spent)
            }
    }

    fun setBudgetFilter(filter: BudgetFilter) {
        _budgetFilter.value = filter
    }

    fun previewBudgetImpact(
        categoryId: Long?,
        amount: Long,
        timestamp: Long,
        editing: TransactionEntity? = null
    ): BudgetImpactPreview? {
        if (categoryId == null || amount <= 0L) return null
        val ym = yearMonthFromTimestamp(timestamp)
        val (_, allCats, totals, budgets) = _ledger.value
        val category = allCats.firstOrNull { it.id == categoryId } ?: return null
        val candidateIds = buildList {
            add(category.id)
            category.parentId?.let { add(it) }
        }

        val previews = candidateIds.mapNotNull { candidateId ->
            val budget = budgets.firstOrNull {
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

            val recorded = totals
                .filter { it.yearMonth == ym && it.type == TransactionType.EXPENSE.name && it.categoryId in matchingIds }
                .sumOf { it.total }
            // The edited transaction is already part of the total; count only its new amount.
            val replaced = editing?.takeIf {
                it.type == TransactionType.EXPENSE.name && it.yearMonth == ym && it.categoryId in matchingIds
            }?.amount ?: 0L
            val currentSpent = recorded - replaced

            val projected = currentSpent + amount
            val projectedPercent = percentOf(projected, budget.limitAmount)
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

    /** Runs a change, reports it to the sync scheduler, and turns a broken rule into a message. */
    private fun change(successMessage: String? = null, block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
                onDataChanged()
                successMessage?.let { _statusMessages.tryEmit(it) }
            } catch (e: ValidationException) {
                _statusMessages.tryEmit(e.message)
            }
        }
    }

    fun saveTransaction(
        editing: TransactionEntity?,
        type: TransactionType,
        amount: Long,
        walletId: Long,
        toWalletId: Long?,
        categoryId: Long?,
        note: String,
        timestamp: Long
    ) = change {
        val ym = yearMonthFromTimestamp(timestamp)
        val tx = TransactionEntity(
            id = editing?.id ?: 0L,
            walletId = walletId,
            toWalletId = if (type == TransactionType.TRANSFER) toWalletId else null,
            categoryId = if (type == TransactionType.TRANSFER) null else categoryId,
            type = type.name,
            amount = amount,
            note = note.trim(),
            timestamp = timestamp,
            yearMonth = ym
        )
        val preview = if (type == TransactionType.EXPENSE) previewBudgetImpact(categoryId, amount, timestamp, editing) else null
        repository.saveTransaction(tx)
        rememberChoices(type, walletId, categoryId)
        if (_txRange.value == null) _selectedMonth.value = ym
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
            _statusMessages.tryEmit(if (editing == null) "Đã thêm giao dịch thành công" else "Đã cập nhật giao dịch")
        }
    }

    private fun rememberChoices(type: TransactionType, walletId: Long, categoryId: Long?) {
        val defaults = preferences.entryDefaults.value.copy(walletId = walletId)
        preferences.setEntryDefaults(
            when (type) {
                TransactionType.EXPENSE -> defaults.copy(expenseCategoryId = categoryId)
                TransactionType.INCOME -> defaults.copy(incomeCategoryId = categoryId)
                TransactionType.TRANSFER -> defaults
            }
        )
    }

    fun deleteTransaction(tx: TransactionEntity) = change {
        repository.deleteTransaction(tx)
        _undoDeleteEvent.tryEmit(tx)
    }

    fun undoDeleteTransaction(tx: TransactionEntity) = change { repository.restoreTransaction(tx) }

    fun saveAsTemplate(tx: TransactionEntity, name: String) = change("Đã lưu mẫu $name") {
        repository.saveTemplate(
            TxTemplateEntity(
                name = name.trim(), type = tx.type, amount = tx.amount, walletId = tx.walletId,
                toWalletId = tx.toWalletId, categoryId = tx.categoryId, note = tx.note
            )
        )
    }

    fun saveBudget(
        id: Long = 0L,
        categoryId: Long,
        yearMonth: String,
        limitAmount: Long,
        alertThresholdPercent: Int,
        alertsEnabled: Boolean
    ) = change("Đã lưu hạn mức ngân sách") {
        repository.upsertBudget(
            BudgetEntity(
                id = id,
                categoryId = categoryId,
                yearMonth = yearMonth,
                limitAmount = limitAmount,
                alertThresholdPercent = alertThresholdPercent.coerceIn(50, 100),
                alertsEnabled = alertsEnabled
            )
        )
    }

    fun copyBudgetsFromPreviousMonth() = change {
        val copied = repository.copyBudgetsFromPreviousMonth(_selectedMonth.value)
        _statusMessages.tryEmit("Đã sao chép $copied ngân sách từ tháng trước")
    }

    fun deleteBudget(budgetId: Long) = change("Đã xóa ngân sách danh mục") { repository.deleteBudget(budgetId) }

    /** [before] is the wallet as it was when the form opened. */
    fun saveWallet(wallet: WalletEntity, before: WalletEntity?) =
        change(if (wallet.id == 0L) "Đã thêm ví ${wallet.name}" else "Đã cập nhật ví ${wallet.name}") {
            repository.saveWallet(wallet, before?.balance)
        }

    fun deleteWallet(wallet: WalletEntity) = change("Đã xóa ví ${wallet.name}") {
        repository.deleteWallet(wallet)
        if (_selectedWalletId.value == wallet.id) _selectedWalletId.value = null
    }

    fun addCategory(
        name: String,
        type: CategoryType,
        iconKey: String,
        colorHex: Long,
        parentId: Long? = null
    ) = change("Đã thêm ${if (parentId == null) "danh mục cha" else "danh mục con"} ${name.trim()}") {
        repository.addCategory(
            CategoryEntity(name = name.trim(), type = type.name, iconKey = iconKey, colorHex = colorHex, parentId = parentId)
        )
    }

    fun updateCategory(category: CategoryEntity, applyColorToChildren: Boolean = false) =
        change("Đã cập nhật ${if (category.isParent) "danh mục cha" else "danh mục con"} ${category.name.trim()}") {
            repository.updateCategory(category.copy(name = category.name.trim()), applyColorToChildren)
        }

    fun deleteCategory(category: CategoryEntity) = change("Đã xóa danh mục ${category.name}") {
        repository.deleteCategory(category)
        if (_txParentCategoryId.value == category.id || _txSubcategoryId.value == category.id) {
            _txParentCategoryId.value = null
            _txSubcategoryId.value = null
        }
    }

    /** After a restore, import or reset the remembered ids belong to records that no longer exist. */
    fun onLedgerReplaced() {
        clearTxFilters()
        preferences.setEntryDefaults(EntryDefaults())
        _selectedMonth.value = currentYearMonth()
    }

    class Factory(
        private val repository: FinanceRepository,
        private val preferences: UserPreferences,
        private val onDataChanged: () -> Unit
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            FinanceViewModel(repository, preferences, onDataChanged) as T
    }
}
