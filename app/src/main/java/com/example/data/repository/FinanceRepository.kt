package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.dao.CategoryTotal
import com.example.data.dao.DailyTotal
import com.example.data.dao.MonthlyCategoryTotal
import com.example.data.dao.WalletLedger
import com.example.data.db.AppDatabase
import com.example.data.db.SeedDataProvider
import com.example.data.model.BudgetEntity
import com.example.data.model.CategoryEntity
import com.example.data.model.RecordKind
import com.example.data.model.RecurringRuleEntity
import com.example.data.model.SavingsGoalEntity
import com.example.data.model.SyncRecordEntity
import com.example.data.model.SyncState
import com.example.data.model.TransactionEntity
import com.example.data.model.TransactionType
import com.example.data.model.TxTemplateEntity
import com.example.data.model.WalletEntity
import com.example.domain.AppTime
import com.example.domain.Recurrence
import com.example.domain.TransactionValidator
import com.example.domain.ValidationException
import kotlinx.coroutines.flow.Flow
import java.util.UUID

/**
 * The only writer of financial data.
 *
 * Every public write runs in one database transaction that changes the record, marks it for
 * synchronization and recomputes the affected wallet balances from the ledger. Balances are never
 * adjusted incrementally, so applying the same operation twice cannot make them drift.
 */
class FinanceRepository(
    private val database: AppDatabase,
    private val now: () -> Long = System::currentTimeMillis,
    /**
     * Called before local data is replaced wholesale (restore, import, sample data). Synchronization
     * must be unlinked then, otherwise the replacement would reach the other devices as deletions.
     */
    private val onLedgerReplaced: () -> Unit = {}
) {
    private val dao = database.financeDao()
    private val syncDao = database.syncDao()

    val wallets: Flow<List<WalletEntity>> = dao.observeWallets()
    val categories: Flow<List<CategoryEntity>> = dao.observeCategories()
    val allBudgets: Flow<List<BudgetEntity>> = dao.observeAllBudgets()
    val monthlyCategoryTotals: Flow<List<MonthlyCategoryTotal>> = dao.observeMonthlyCategoryTotals()
    val recurringRules: Flow<List<RecurringRuleEntity>> = dao.observeRecurringRules()
    val goals: Flow<List<SavingsGoalEntity>> = dao.observeGoals()
    val templates: Flow<List<TxTemplateEntity>> = dao.observeTemplates()

    /** [from] inclusive, [until] exclusive. */
    fun observeTransactions(from: Long, until: Long): Flow<List<TransactionEntity>> =
        dao.observeTransactionsInRange(from, until)

    fun observeTransactionsByMonth(yearMonth: String): Flow<List<TransactionEntity>> =
        observeTransactions(AppTime.startOfMonth(yearMonth), AppTime.startOfMonth(AppTime.addMonths(yearMonth, 1)))

    fun observeRecentTransactions(walletId: Long?, limit: Int): Flow<List<TransactionEntity>> =
        dao.observeRecentTransactions(walletId, limit)

    fun observeCategoryTotals(from: Long, until: Long): Flow<List<CategoryTotal>> = dao.observeCategoryTotals(from, until)
    fun observeDailyTotals(from: Long, until: Long): Flow<List<DailyTotal>> = dao.observeDailyTotals(from, until)

    suspend fun countTransactions(): Int = dao.countTransactions()

    // region Set-up

    suspend fun ensureSeeded() = database.withTransaction {
        if (dao.countCategories() == 0 && dao.countWallets() == 0) {
            SeedDataProvider.seedIfEmpty(dao)
            trackEverything()
        }
    }

    suspend fun loadSampleData() = database.withTransaction {
        onLedgerReplaced()
        clearAll()
        SeedDataProvider.seedSampleData(dao)
        trackEverything()
    }

    /** Erases everything and returns to the state of a new install. */
    suspend fun startFresh() = database.withTransaction {
        onLedgerReplaced()
        clearAll()
        SeedDataProvider.seedIfEmpty(dao)
        trackEverything()
    }

    // endregion
    // region Wallets

    /**
     * Saves a wallet. [balanceShownToUser] is the balance the edit started from: only the difference
     * the user typed is applied, so a transaction arriving while the form is open is not overwritten.
     */
    suspend fun saveWallet(wallet: WalletEntity, balanceShownToUser: Long? = null): Long = database.withTransaction {
        if (wallet.name.isBlank()) throw ValidationException("Vui lòng nhập tên ví.")
        val current = if (wallet.id == 0L) null else dao.getWalletById(wallet.id)
            ?: throw ValidationException("Ví không còn tồn tại.")
        val id = if (current == null) {
            dao.insertWallet(wallet.copy(openingBalance = wallet.balance))
        } else {
            val adjustment = wallet.balance - (balanceShownToUser ?: current.balance)
            dao.updateWallet(
                wallet.copy(openingBalance = current.openingBalance + adjustment, balance = current.balance + adjustment)
            )
            wallet.id
        }
        if (wallet.isDefault && dao.clearOtherDefaultWallets(id) > 0) {
            dao.getAllWalletsList().forEach { touch(RecordKind.WALLET, it.id) }
        }
        touch(RecordKind.WALLET, id)
        dao.recomputeBalances(listOf(id))
        id
    }

    /**
     * Deletes a wallet and its transactions. Money it exchanged with other wallets has really moved,
     * so those wallets keep their balance: the vanished transfers move into their opening balance.
     */
    suspend fun deleteWallet(wallet: WalletEntity) = database.withTransaction {
        if (dao.getWalletById(wallet.id) == null) return@withTransaction
        if (dao.countWallets() <= 1) throw ValidationException("Cần giữ lại ít nhất một ví.")
        val transactions = dao.getTransactionsForWallet(wallet.id)
        transactions.forEach { tx ->
            val to = tx.toWalletId
            if (tx.type == TransactionType.TRANSFER.name && to != null && to != tx.walletId) {
                val (other, effect) = if (tx.walletId == wallet.id) to to tx.amount else tx.walletId to -tx.amount
                dao.shiftOpeningBalance(other, effect)
                touch(RecordKind.WALLET, other)
            }
            bury(RecordKind.TRANSACTION, tx.id)
        }
        dao.deleteTransactionsForWallet(wallet.id)
        dao.getAllRecurringRules().filter { it.walletId == wallet.id || it.toWalletId == wallet.id }.forEach {
            dao.deleteRecurringRuleById(it.id)
            bury(RecordKind.RECURRING, it.id)
        }
        dao.getAllTemplates().filter { it.walletId == wallet.id || it.toWalletId == wallet.id }.forEach {
            dao.deleteTemplateById(it.id)
            bury(RecordKind.TEMPLATE, it.id)
        }
        dao.getAllGoals().filter { it.walletId == wallet.id }.forEach {
            dao.upsertGoal(it.copy(walletId = null, savedAmount = wallet.balance.coerceAtLeast(0L)))
            touch(RecordKind.GOAL, it.id)
        }
        dao.deleteWallet(wallet)
        bury(RecordKind.WALLET, wallet.id)
        dao.recomputeBalances()
    }

    // endregion
    // region Categories

    suspend fun addCategory(category: CategoryEntity): Long = database.withTransaction {
        if (category.name.isBlank()) throw ValidationException("Vui lòng nhập tên danh mục.")
        category.parentId?.let { parentId ->
            val parent = dao.getCategoryById(parentId) ?: throw ValidationException("Danh mục cha không còn tồn tại.")
            if (!parent.isParent || parent.type != category.type) {
                throw ValidationException("Danh mục cha không hợp lệ.")
            }
        }
        dao.insertCategory(category).also { touch(RecordKind.CATEGORY, it) }
    }

    suspend fun updateCategory(category: CategoryEntity, applyColorToChildren: Boolean = false) =
        database.withTransaction {
            if (category.name.isBlank()) throw ValidationException("Vui lòng nhập tên danh mục.")
            dao.updateCategory(category)
            touch(RecordKind.CATEGORY, category.id)
            if (category.isParent && applyColorToChildren) {
                dao.updateChildCategoryColors(category.id, category.colorHex)
                dao.getChildCategories(category.id).forEach { touch(RecordKind.CATEGORY, it.id) }
            }
        }

    suspend fun deleteCategory(category: CategoryEntity) = database.withTransaction {
        if (category.isParent) {
            dao.getChildCategories(category.id).forEach { removeCategory(it, moveTransactionsTo = null) }
            removeCategory(category, moveTransactionsTo = null)
        } else {
            // Reassign subcategory transactions up to its parent category so history stays intact
            removeCategory(category, moveTransactionsTo = category.parentId)
        }
    }

    private suspend fun removeCategory(category: CategoryEntity, moveTransactionsTo: Long?) {
        val affected = dao.getTransactionIdsForCategory(category.id)
        dao.reassignTransactionsCategory(category.id, moveTransactionsTo)
        affected.forEach { touch(RecordKind.TRANSACTION, it) }
        dao.getBudgetIdsForCategory(category.id).forEach { bury(RecordKind.BUDGET, it) }
        dao.deleteBudgetsByCategory(category.id)
        dao.getAllRecurringRules().filter { it.categoryId == category.id }.forEach {
            dao.upsertRecurringRule(it.copy(categoryId = moveTransactionsTo))
            touch(RecordKind.RECURRING, it.id)
        }
        dao.getAllTemplates().filter { it.categoryId == category.id }.forEach {
            dao.upsertTemplate(it.copy(categoryId = moveTransactionsTo))
            touch(RecordKind.TEMPLATE, it.id)
        }
        dao.deleteCategory(category)
        bury(RecordKind.CATEGORY, category.id)
    }

    // endregion
    // region Transactions

    /** Creates ([TransactionEntity.id] = 0) or edits a transaction. Throws [ValidationException]. */
    suspend fun saveTransaction(tx: TransactionEntity): Long = database.withTransaction {
        val record = tx.copy(yearMonth = AppTime.yearMonth(tx.timestamp))
        requireValid(record)
        val previous = if (tx.id == 0L) null else dao.getTransactionById(tx.id)
            ?: throw ValidationException("Giao dịch không còn tồn tại.")
        val id = if (previous == null) {
            dao.insertTransaction(record)
        } else {
            dao.updateTransaction(record)
            record.id
        }
        touch(RecordKind.TRANSACTION, id)
        dao.recomputeBalances(
            listOfNotNull(record.walletId, record.toWalletId, previous?.walletId, previous?.toWalletId).distinct()
        )
        id
    }

    suspend fun deleteTransaction(tx: TransactionEntity) = database.withTransaction {
        val existing = dao.getTransactionById(tx.id) ?: return@withTransaction
        dao.deleteTransactionById(existing.id)
        bury(RecordKind.TRANSACTION, existing.id)
        dao.recomputeBalances(listOfNotNull(existing.walletId, existing.toWalletId))
    }

    /** Undoes [deleteTransaction]. Keeps the original id, so other devices see it as the same record. */
    suspend fun restoreTransaction(tx: TransactionEntity) = database.withTransaction {
        if (dao.getTransactionById(tx.id) != null) return@withTransaction
        val category = tx.categoryId?.takeIf { dao.getCategoryById(it) != null }
        val record = tx.copy(categoryId = category, yearMonth = AppTime.yearMonth(tx.timestamp))
        requireValid(record)
        dao.insertTransaction(record)
        touch(RecordKind.TRANSACTION, record.id)
        dao.recomputeBalances(listOfNotNull(record.walletId, record.toWalletId))
    }

    private suspend fun requireValid(tx: TransactionEntity) {
        val wallets = listOfNotNull(tx.walletId, tx.toWalletId).filter { dao.getWalletById(it) != null }
        val category = tx.categoryId?.let { dao.getCategoryById(it) }
        TransactionValidator.validate(tx, { it in wallets }, { category })?.let { throw ValidationException(it) }
    }

    // endregion
    // region Budgets

    suspend fun upsertBudget(budget: BudgetEntity) = database.withTransaction {
        if (budget.limitAmount !in 1L..TransactionValidator.MAX_AMOUNT) {
            throw ValidationException("Hạn mức phải lớn hơn 0.")
        }
        val category = dao.getCategoryById(budget.categoryId) ?: throw ValidationException("Danh mục không còn tồn tại.")
        if (category.type != TransactionType.EXPENSE.name) {
            throw ValidationException("Chỉ đặt ngân sách cho danh mục chi tiêu.")
        }
        val sameSlot = dao.getBudget(budget.categoryId, budget.yearMonth)
        if (sameSlot != null && budget.id != 0L && sameSlot.id != budget.id) {
            // REPLACE would silently delete the other budget.
            throw ValidationException("${category.name} đã có ngân sách trong tháng này.")
        }
        val id = dao.upsertBudget(budget.copy(id = sameSlot?.id ?: budget.id))
        touch(RecordKind.BUDGET, id)
    }

    suspend fun deleteBudget(budgetId: Long) = database.withTransaction {
        dao.deleteBudgetById(budgetId)
        bury(RecordKind.BUDGET, budgetId)
    }

    /** Copies last month's budgets into [yearMonth]; categories that already have one are left alone. */
    suspend fun copyBudgetsFromPreviousMonth(yearMonth: String): Int = database.withTransaction {
        val previous = AppTime.addMonths(yearMonth, -1)
        dao.getAllBudgetsList()
            .filter { it.yearMonth == previous && dao.getBudget(it.categoryId, yearMonth) == null }
            .onEach { touch(RecordKind.BUDGET, dao.upsertBudget(it.copy(id = 0L, yearMonth = yearMonth))) }
            .size
    }

    // endregion
    // region Recurring rules, goals, templates

    suspend fun saveRecurringRule(rule: RecurringRuleEntity): Long = database.withTransaction {
        if (rule.interval !in 1..365) throw ValidationException("Chu kỳ lặp không hợp lệ.")
        if (rule.endAt != null && rule.endAt < rule.startAt) throw ValidationException("Ngày kết thúc phải sau ngày bắt đầu.")
        requireValid(rule.toTransaction(rule.startAt))
        dao.upsertRecurringRule(rule).let { if (rule.id != 0L) rule.id else it }.also { touch(RecordKind.RECURRING, it) }
    }

    suspend fun deleteRecurringRule(id: Long) = database.withTransaction {
        dao.deleteRecurringRuleById(id)
        bury(RecordKind.RECURRING, id)
    }

    /**
     * Records every occurrence that has come due and returns how many were created.
     *
     * An occurrence's sync id is derived from the rule and the date. Running this twice, or on two
     * devices, therefore yields one transaction per due date, and deleting one keeps it deleted.
     */
    suspend fun generateDueRecurring(): Int = database.withTransaction {
        val current = now()
        var created = 0
        dao.getDueRecurringRules(current).forEach { rule ->
            val ruleSyncId = touch(RecordKind.RECURRING, rule.id)
            val dates = Recurrence.dueDates(rule, current)
            var stillValid = true
            dates.forEach { dueAt ->
                val syncId = "r_${ruleSyncId}_${AppTime.dayKey(dueAt)}"
                if (stillValid && syncDao.findBySyncId(syncId) == null) {
                    val tx = rule.toTransaction(dueAt)
                    stillValid = runCatching { requireValid(tx) }.isSuccess
                    if (stillValid) {
                        val id = dao.insertTransaction(tx)
                        syncDao.upsert(SyncRecordEntity(RecordKind.TRANSACTION.name, id, syncId, updatedAt = current))
                        dao.recomputeBalances(listOfNotNull(tx.walletId, tx.toWalletId))
                        created++
                    }
                }
            }
            val next = Recurrence.nextAfter(rule, dates.lastOrNull() ?: rule.nextDueAt)
            val finished = rule.endAt != null && next > rule.endAt
            dao.upsertRecurringRule(rule.copy(nextDueAt = next, isActive = stillValid && !finished))
        }
        created
    }

    private fun RecurringRuleEntity.toTransaction(at: Long) = TransactionEntity(
        walletId = walletId, toWalletId = toWalletId, categoryId = categoryId, type = type,
        amount = amount, note = note, timestamp = at, yearMonth = AppTime.yearMonth(at)
    )

    suspend fun saveGoal(goal: SavingsGoalEntity): Long = database.withTransaction {
        if (goal.name.isBlank()) throw ValidationException("Vui lòng nhập tên mục tiêu.")
        if (goal.targetAmount !in 1L..TransactionValidator.MAX_AMOUNT) throw ValidationException("Số tiền mục tiêu phải lớn hơn 0.")
        if (goal.savedAmount < 0L) throw ValidationException("Số tiền đã tiết kiệm không được âm.")
        dao.upsertGoal(goal).let { if (goal.id != 0L) goal.id else it }.also { touch(RecordKind.GOAL, it) }
    }

    suspend fun deleteGoal(id: Long) = database.withTransaction {
        dao.deleteGoalById(id)
        bury(RecordKind.GOAL, id)
    }

    suspend fun saveTemplate(template: TxTemplateEntity): Long = database.withTransaction {
        if (template.name.isBlank()) throw ValidationException("Vui lòng nhập tên mẫu.")
        if (template.amount <= 0L) throw ValidationException("Số tiền phải lớn hơn 0.")
        dao.upsertTemplate(template).let { if (template.id != 0L) template.id else it }
            .also { touch(RecordKind.TEMPLATE, it) }
    }

    suspend fun deleteTemplate(id: Long) = database.withTransaction {
        dao.deleteTemplateById(id)
        bury(RecordKind.TEMPLATE, id)
    }

    // endregion
    // region Reconciliation

    /** Wallets whose stored balance differs from opening balance + ledger. Empty means consistent. */
    suspend fun findBalanceMismatches(): List<WalletLedger> =
        dao.getWalletLedgers().filter { it.balance != it.expectedBalance }

    /** Rebuilds stored balances from the ledger and returns what had to be corrected. */
    suspend fun reconcileBalances(): List<WalletLedger> = database.withTransaction {
        findBalanceMismatches().also { if (it.isNotEmpty()) dao.recomputeBalances() }
    }

    // endregion
    // region Snapshots

    suspend fun readSnapshot(): LedgerSnapshot = database.withTransaction {
        LedgerSnapshot(
            wallets = dao.getAllWalletsList(),
            categories = dao.getAllCategoriesList(),
            transactions = dao.getAllTransactionsList(),
            budgets = dao.getAllBudgetsList(),
            recurring = dao.getAllRecurringRules(),
            goals = dao.getAllGoals(),
            templates = dao.getAllTemplates(),
            syncIds = syncDao.getAll().filterNot { it.deleted }
                .groupBy { RecordKind.valueOf(it.kind) }
                .mapValues { (_, rows) -> rows.associate { it.localId to it.syncId } }
        )
    }

    /**
     * Replaces all local data with a validated snapshot, or changes nothing at all: if the restored
     * ledger does not reproduce the balances in the snapshot, the whole transaction is rolled back.
     */
    suspend fun replaceWithSnapshot(snapshot: LedgerSnapshot) = database.withTransaction {
        onLedgerReplaced()
        clearAll()
        dao.insertWallets(snapshot.wallets)
        dao.insertCategories(snapshot.categories)
        dao.insertTransactions(snapshot.transactions.map { it.copy(yearMonth = AppTime.yearMonth(it.timestamp)) })
        dao.insertBudgets(snapshot.budgets)
        snapshot.recurring.forEach { dao.upsertRecurringRule(it) }
        snapshot.goals.forEach { dao.upsertGoal(it) }
        snapshot.templates.forEach { dao.upsertTemplate(it) }
        if (!snapshot.hasOpeningBalances) dao.deriveOpeningBalances()
        // Edit time 0: if a newer version of a record is met while merging with the cloud, that one wins.
        trackEverything(snapshot.syncIds, editedAt = 0L)
        val broken = findBalanceMismatches()
        if (broken.isNotEmpty()) {
            throw ValidationException("Bản sao lưu không nhất quán: số dư ${broken.size} ví không khớp với giao dịch.")
        }
    }

    internal suspend fun clearAll() {
        dao.clearTransactions()
        dao.clearBudgets()
        dao.clearWallets()
        dao.clearCategories()
        dao.clearRecurringRules()
        dao.clearGoals()
        dao.clearTemplates()
        syncDao.clear()
    }

    private suspend fun trackEverything(
        knownIds: Map<RecordKind, Map<Long, String>> = emptyMap(),
        editedAt: Long = now()
    ) {
        fun rows(kind: RecordKind, ids: List<Long>) = ids.map {
            SyncRecordEntity(kind.name, it, knownIds[kind]?.get(it) ?: newSyncId(), updatedAt = editedAt)
        }
        syncDao.upsertAll(
            rows(RecordKind.WALLET, dao.getAllWalletsList().map { it.id }) +
                rows(RecordKind.CATEGORY, dao.getAllCategoriesList().map { it.id }) +
                rows(RecordKind.TRANSACTION, dao.getAllTransactionsList().map { it.id }) +
                rows(RecordKind.BUDGET, dao.getAllBudgetsList().map { it.id }) +
                rows(RecordKind.RECURRING, dao.getAllRecurringRules().map { it.id }) +
                rows(RecordKind.GOAL, dao.getAllGoals().map { it.id }) +
                rows(RecordKind.TEMPLATE, dao.getAllTemplates().map { it.id })
        )
    }

    // endregion
    // region Sync bookkeeping

    /** Marks a record as locally changed and returns its sync id. */
    private suspend fun touch(kind: RecordKind, localId: Long): String {
        val current = syncDao.find(kind.name, localId)
        val next = current?.copy(
            state = SyncState.PENDING.name, deleted = false, lastError = null,
            updatedAt = maxOf(now(), current.updatedAt + 1)
        ) ?: SyncRecordEntity(kind.name, localId, newSyncId(), updatedAt = now())
        syncDao.upsert(next)
        return next.syncId
    }

    /** Leaves a tombstone so that the deletion reaches other devices instead of being undone by them. */
    private suspend fun bury(kind: RecordKind, localId: Long) {
        val current = syncDao.find(kind.name, localId) ?: return
        syncDao.upsert(
            current.copy(
                state = SyncState.PENDING.name, deleted = true, lastError = null,
                updatedAt = maxOf(now(), current.updatedAt + 1)
            )
        )
    }

    private fun newSyncId(): String = UUID.randomUUID().toString().replace("-", "")

    // endregion
}
