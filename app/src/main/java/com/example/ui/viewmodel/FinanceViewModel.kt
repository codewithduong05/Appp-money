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
import com.example.ui.state.CategoryBreakdown
import com.example.ui.state.DayTransactionGroup
import com.example.ui.state.FinanceUiState
import com.example.ui.state.MonthlyTrendPoint
import com.example.ui.state.TxFilter
import com.example.ui.state.buildBudgetProgress
import com.example.ui.state.computeBudgetStatus
import com.example.ui.util.currentYearMonth
import com.example.ui.util.dayKeyFromTimestamp
import com.example.ui.util.formatDayHeader
import com.example.ui.util.formatMonthShort
import com.example.ui.util.yearMonthFromTimestamp
import com.example.ui.util.yearMonthOffset
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class FinanceViewModel(private val repository: FinanceRepository) : ViewModel() {

    private val _selectedMonth = MutableStateFlow(currentYearMonth())
    private val _selectedWalletId = MutableStateFlow<Long?>(null)
    private val _hideBalance = MutableStateFlow(false)
    private val _txFilter = MutableStateFlow(TxFilter.ALL)
    private val _searchQuery = MutableStateFlow("")
    private val _budgetFilter = MutableStateFlow(BudgetFilter.ALL)

    private val _budgetAlerts = MutableSharedFlow<BudgetAlertNotice>(extraBufferCapacity = 4)
    val budgetAlerts: SharedFlow<BudgetAlertNotice> = _budgetAlerts.asSharedFlow()

    private val _statusMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val statusMessages: SharedFlow<String> = _statusMessages.asSharedFlow()

    private val _undoDeleteEvent = MutableSharedFlow<TransactionEntity>(extraBufferCapacity = 2)
    val undoDeleteEvent: SharedFlow<TransactionEntity> = _undoDeleteEvent.asSharedFlow()

    private val _currentAllTransactions = MutableStateFlow<List<TransactionEntity>>(emptyList())
    private val _currentAllBudgets = MutableStateFlow<List<BudgetEntity>>(emptyList())
    private val _currentCategories = MutableStateFlow<List<CategoryEntity>>(emptyList())

    init {
        viewModelScope.launch {
            repository.ensureSeeded()
        }
    }

    private data class UiControls(
        val selectedMonth: String,
        val selectedWalletId: Long?,
        val hideBalance: Boolean,
        val txFilter: TxFilter,
        val searchQuery: String,
        val budgetFilter: BudgetFilter
    )

    private val primaryControlsFlow = combine(
        _selectedMonth,
        _selectedWalletId,
        _hideBalance
    ) { month, walletId, hide ->
        Triple(month, walletId, hide)
    }

    private val filterControlsFlow = combine(
        _txFilter,
        _searchQuery,
        _budgetFilter
    ) { txFilter, searchQuery, budgetFilter ->
        Triple(txFilter, searchQuery, budgetFilter)
    }

    private val controlsFlow = combine(
        primaryControlsFlow,
        filterControlsFlow
    ) { (month, walletId, hide), (txFilter, searchQuery, budgetFilter) ->
        UiControls(
            selectedMonth = month,
            selectedWalletId = walletId,
            hideBalance = hide,
            txFilter = txFilter,
            searchQuery = searchQuery,
            budgetFilter = budgetFilter
        )
    }

    val uiState: StateFlow<FinanceUiState> = combine(
        repository.wallets,
        repository.categories,
        repository.allTransactions,
        repository.allBudgets,
        controlsFlow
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

        // Budgets always evaluate total category spending across all wallets in the selected month
        val monthExpensesAllWallets = monthTxsAllWallets.filter { it.type == TransactionType.EXPENSE.name }
        val monthBudgets = allBudgets.filter { it.yearMonth == controls.selectedMonth }

        val progressList = monthBudgets.mapNotNull { budget ->
            val category = categoryMap[budget.categoryId] ?: return@mapNotNull null
            buildBudgetProgress(budget, category, monthExpensesAllWallets)
        }.sortedWith(
            compareByDescending<com.example.ui.state.BudgetProgress> {
                when (it.status) {
                    BudgetAlertStatus.EXCEEDED -> 3
                    BudgetAlertStatus.WARNING -> 2
                    BudgetAlertStatus.SAFE -> 1
                }
            }.thenByDescending { it.ratio }
        )

        val alertBudgets = progressList.filter { it.needsAlert }
        val budgetedCategoryIds = monthBudgets.map { it.categoryId }.toSet()

        val expenseByCategory = monthExpensesAllWallets
            .groupBy { it.categoryId }
            .mapNotNull { (catId, list) ->
                val cat = catId?.let { categoryMap[it] } ?: return@mapNotNull null
                cat to list.sumOf { it.amount }
            }
            .sortedByDescending { it.second }

        val totalExpenseAllWallets = expenseByCategory.sumOf { it.second }
        val budgetProgressByCat = progressList.associateBy { it.category.id }

        val expenseBreakdown = expenseByCategory.map { (cat, amount) ->
            val bp = budgetProgressByCat[cat.id]
            CategoryBreakdown(
                category = cat,
                amount = amount,
                share = if (totalExpenseAllWallets > 0L) amount.toFloat() / totalExpenseAllWallets.toFloat() else 0f,
                budgetLimit = bp?.budget?.limitAmount,
                budgetStatus = bp?.status
            )
        }

        val incomeByCategory = monthTxsAllWallets
            .filter { it.type == TransactionType.INCOME.name }
            .groupBy { it.categoryId }
            .mapNotNull { (catId, list) ->
                val cat = catId?.let { categoryMap[it] } ?: return@mapNotNull null
                cat to list.sumOf { it.amount }
            }
            .sortedByDescending { it.second }
        val totalIncomeAllWallets = incomeByCategory.sumOf { it.second }
        val incomeBreakdown = incomeByCategory.map { (cat, amount) ->
            CategoryBreakdown(
                category = cat,
                amount = amount,
                share = if (totalIncomeAllWallets > 0L) amount.toFloat() / totalIncomeAllWallets.toFloat() else 0f
            )
        }

        val unbudgetedCategories = categories
            .filter { it.type == CategoryType.EXPENSE.name && it.id !in budgetedCategoryIds }
            .map { cat ->
                val spent = expenseByCategory.firstOrNull { it.first.id == cat.id }?.second ?: 0L
                CategoryBreakdown(
                    category = cat,
                    amount = spent,
                    share = if (totalExpenseAllWallets > 0L) spent.toFloat() / totalExpenseAllWallets.toFloat() else 0f
                )
            }
            .sortedByDescending { it.amount }

        // Filtered transaction list for Transactions tab
        val query = controls.searchQuery.trim().lowercase()
        val filteredTxs = monthTxs.filter { tx ->
            val matchesType = when (controls.txFilter) {
                TxFilter.ALL -> true
                TxFilter.EXPENSE -> tx.type == TransactionType.EXPENSE.name
                TxFilter.INCOME -> tx.type == TransactionType.INCOME.name
            }
            val matchesQuery = if (query.isEmpty()) {
                true
            } else {
                val catName = tx.categoryId?.let { categoryMap[it]?.name }?.lowercase().orEmpty()
                tx.note.lowercase().contains(query) || catName.contains(query)
            }
            matchesType && matchesQuery
        }.sortedWith(compareByDescending<TransactionEntity> { it.timestamp }.thenByDescending { it.id })

        val grouped = filteredTxs
            .groupBy { dayKeyFromTimestamp(it.timestamp) }
            .entries
            .sortedByDescending { it.key }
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

        // 6-month trend points ending at selectedMonth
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
            txFilter = controls.txFilter,
            searchQuery = controls.searchQuery,
            budgetFilter = controls.budgetFilter,
            budgetProgressList = progressList,
            alertBudgets = alertBudgets,
            unbudgetedExpenseCategories = unbudgetedCategories,
            totalBalance = totalBalance,
            displayBalance = displayBalance,
            monthlyIncome = monthlyIncome,
            monthlyExpense = monthlyExpense,
            totalBudgetLimit = progressList.sumOf { it.budget.limitAmount },
            totalBudgetSpent = progressList.sumOf { it.spentAmount },
            expenseBreakdown = expenseBreakdown,
            incomeBreakdown = incomeBreakdown,
            monthlyTrends = trends
        )
    }.stateIn(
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
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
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
        val budget = _currentAllBudgets.value.firstOrNull {
            it.categoryId == categoryId && it.yearMonth == ym
        } ?: return null
        if (!budget.alertsEnabled || budget.limitAmount <= 0L) return null
        val category = _currentCategories.value.firstOrNull { it.id == categoryId } ?: return null

        val currentSpent = _currentAllTransactions.value
            .filter {
                it.type == TransactionType.EXPENSE.name &&
                    it.categoryId == categoryId &&
                    it.yearMonth == ym &&
                    it.id != editingTxId
            }
            .sumOf { it.amount }

        val projected = currentSpent + amount
        val projectedPercent = ((projected.toFloat() / budget.limitAmount.toFloat()) * 100f).roundToInt()
        val projectedStatus = computeBudgetStatus(projected, budget.limitAmount, budget.alertThresholdPercent)

        return BudgetImpactPreview(
            categoryName = category.name,
            currentSpent = currentSpent,
            projectedSpent = projected,
            limitAmount = budget.limitAmount,
            thresholdPercent = budget.alertThresholdPercent,
            projectedPercent = projectedPercent,
            projectedStatus = projectedStatus,
            remainingAfter = budget.limitAmount - projected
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
            _undoDeleteEvent.tryEmit(tx)
        }
    }

    fun undoDeleteTransaction(tx: TransactionEntity) {
        viewModelScope.launch {
            repository.saveTransaction(tx.copy(id = 0L))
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
            _statusMessages.tryEmit("Đã lưu hạn mức ngân sách")
        }
    }

    fun deleteBudget(budgetId: Long) {
        viewModelScope.launch {
            repository.deleteBudget(budgetId)
            _statusMessages.tryEmit("Đã xóa ngân sách danh mục")
        }
    }

    fun saveWallet(wallet: WalletEntity) {
        viewModelScope.launch {
            repository.saveWallet(wallet)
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
            _statusMessages.tryEmit("Đã xóa ví ${wallet.name}")
        }
    }

    fun addCategory(name: String, type: CategoryType, iconKey: String, colorHex: Long) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.addCategory(
                CategoryEntity(
                    name = name.trim(),
                    type = type.name,
                    iconKey = iconKey,
                    colorHex = colorHex
                )
            )
            _statusMessages.tryEmit("Đã thêm danh mục ${name.trim()}")
        }
    }

    fun resetDemoData() {
        viewModelScope.launch {
            repository.resetDemoData()
            _selectedWalletId.value = null
            _selectedMonth.value = currentYearMonth()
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
