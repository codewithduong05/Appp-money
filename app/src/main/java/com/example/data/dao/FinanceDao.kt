package com.example.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.BudgetEntity
import com.example.data.model.CategoryEntity
import com.example.data.model.RecurringRuleEntity
import com.example.data.model.SavingsGoalEntity
import com.example.data.model.TransactionEntity
import com.example.data.model.TxTemplateEntity
import com.example.data.model.WalletEntity
import kotlinx.coroutines.flow.Flow

/** Sum of one category's transactions of one type in one month. */
data class MonthlyCategoryTotal(
    val yearMonth: String,
    val type: String,
    val categoryId: Long?,
    val total: Long,
    val txCount: Int
)

data class CategoryTotal(val type: String, val categoryId: Long?, val total: Long, val txCount: Int)

/** [day] counts days since 1970-01-01 in Vietnam time. */
data class DailyTotal(val day: Long, val type: String, val categoryId: Long?, val total: Long)

/** Net effect of every transaction on one wallet. */
data class WalletLedger(val walletId: Long, val openingBalance: Long, val balance: Long, val ledgerDelta: Long) {
    val expectedBalance: Long get() = openingBalance + ledgerDelta
}

/** The one definition of how a transaction changes a wallet. Also used verbatim by migration 2 -> 3. */
const val WALLET_LEDGER_DELTA_SQL = """(
    COALESCE((SELECT SUM(CASE t.type
        WHEN 'INCOME' THEN t.amount
        WHEN 'EXPENSE' THEN -t.amount
        WHEN 'TRANSFER' THEN CASE WHEN t.toWalletId IS NOT NULL AND t.toWalletId != t.walletId THEN -t.amount ELSE 0 END
        ELSE 0 END) FROM transactions t WHERE t.walletId = wallets.id), 0)
    + COALESCE((SELECT SUM(t.amount) FROM transactions t
        WHERE t.type = 'TRANSFER' AND t.toWalletId = wallets.id AND t.toWalletId != t.walletId), 0)
)"""

@Dao
interface FinanceDao {
    // Ledger
    @Query("UPDATE wallets SET balance = openingBalance + $WALLET_LEDGER_DELTA_SQL")
    suspend fun recomputeBalances()

    @Query("UPDATE wallets SET balance = openingBalance + $WALLET_LEDGER_DELTA_SQL WHERE id IN (:walletIds)")
    suspend fun recomputeBalances(walletIds: List<Long>)

    /** Inverse of [recomputeBalances]: trusts the stored balance and explains the remainder as opening balance. */
    @Query("UPDATE wallets SET openingBalance = balance - $WALLET_LEDGER_DELTA_SQL")
    suspend fun deriveOpeningBalances()

    @Query("SELECT id AS walletId, openingBalance, balance, $WALLET_LEDGER_DELTA_SQL AS ledgerDelta FROM wallets")
    suspend fun getWalletLedgers(): List<WalletLedger>

    @Query("UPDATE wallets SET openingBalance = openingBalance + :delta WHERE id = :walletId")
    suspend fun shiftOpeningBalance(walletId: Long, delta: Long)

    @Query("UPDATE wallets SET isDefault = 0 WHERE id != :walletId AND isDefault = 1")
    suspend fun clearOtherDefaultWallets(walletId: Long): Int

    // Aggregates
    @Query("SELECT yearMonth, type, categoryId, SUM(amount) AS total, COUNT(*) AS txCount FROM transactions WHERE type != 'TRANSFER' GROUP BY yearMonth, type, categoryId")
    fun observeMonthlyCategoryTotals(): Flow<List<MonthlyCategoryTotal>>

    @Query("SELECT type, categoryId, SUM(amount) AS total, COUNT(*) AS txCount FROM transactions WHERE type != 'TRANSFER' AND timestamp >= :from AND timestamp < :until GROUP BY type, categoryId")
    fun observeCategoryTotals(from: Long, until: Long): Flow<List<CategoryTotal>>

    @Query("SELECT (timestamp + 25200000) / 86400000 AS day, type, categoryId, SUM(amount) AS total FROM transactions WHERE type != 'TRANSFER' AND timestamp >= :from AND timestamp < :until GROUP BY day, type, categoryId ORDER BY day")
    fun observeDailyTotals(from: Long, until: Long): Flow<List<DailyTotal>>

    // Wallets
    @Query("SELECT * FROM wallets ORDER BY isDefault DESC, id ASC")
    fun observeWallets(): Flow<List<WalletEntity>>

    @Query("SELECT * FROM wallets ORDER BY isDefault DESC, id ASC")
    suspend fun getAllWalletsList(): List<WalletEntity>

    @Query("SELECT * FROM wallets WHERE id = :id LIMIT 1")
    suspend fun getWalletById(id: Long): WalletEntity?

    @Query("SELECT COUNT(*) FROM wallets")
    suspend fun countWallets(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWallet(wallet: WalletEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWallets(wallets: List<WalletEntity>): List<Long>

    @Update
    suspend fun updateWallet(wallet: WalletEntity)

    @Delete
    suspend fun deleteWallet(wallet: WalletEntity)

    // Categories (parent + subcategories)
    @Query("SELECT * FROM categories ORDER BY type ASC, CASE WHEN parentId IS NULL THEN 0 ELSE 1 END, id ASC")
    fun observeCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories")
    suspend fun getAllCategoriesList(): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE id = :id LIMIT 1")
    suspend fun getCategoryById(id: Long): CategoryEntity?

    @Query("SELECT * FROM categories WHERE parentId = :parentId")
    suspend fun getChildCategories(parentId: Long): List<CategoryEntity>

    @Query("SELECT COUNT(*) FROM categories")
    suspend fun countCategories(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategory(category: CategoryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategories(categories: List<CategoryEntity>): List<Long>

    @Update
    suspend fun updateCategory(category: CategoryEntity)

    @Delete
    suspend fun deleteCategory(category: CategoryEntity)

    @Query("DELETE FROM categories WHERE parentId = :parentId")
    suspend fun deleteChildCategories(parentId: Long)

    @Query("SELECT id FROM transactions WHERE categoryId = :categoryId")
    suspend fun getTransactionIdsForCategory(categoryId: Long): List<Long>

    @Query("UPDATE transactions SET categoryId = :newCategoryId WHERE categoryId = :oldCategoryId")
    suspend fun reassignTransactionsCategory(oldCategoryId: Long, newCategoryId: Long?)

    @Query("UPDATE categories SET colorHex = :colorHex WHERE parentId = :parentId")
    suspend fun updateChildCategoryColors(parentId: Long, colorHex: Long)

    // Transactions
    @Query("SELECT * FROM transactions ORDER BY timestamp DESC, id DESC")
    suspend fun getAllTransactionsList(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE timestamp >= :from AND timestamp < :until ORDER BY timestamp DESC, id DESC")
    fun observeTransactionsInRange(from: Long, until: Long): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE :walletId IS NULL OR walletId = :walletId OR toWalletId = :walletId ORDER BY timestamp DESC, id DESC LIMIT :limit")
    fun observeRecentTransactions(walletId: Long?, limit: Int): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE walletId = :walletId OR toWalletId = :walletId")
    suspend fun getTransactionsForWallet(walletId: Long): List<TransactionEntity>

    @Query("SELECT COUNT(*) FROM transactions")
    suspend fun countTransactions(): Int

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getTransactionById(id: Long): TransactionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransaction(transaction: TransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransactions(transactions: List<TransactionEntity>)

    @Update
    suspend fun updateTransaction(transaction: TransactionEntity)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteTransactionById(id: Long)

    @Query("DELETE FROM transactions WHERE walletId = :walletId OR toWalletId = :walletId")
    suspend fun deleteTransactionsForWallet(walletId: Long)

    // Budgets
    @Query("SELECT * FROM budgets ORDER BY yearMonth DESC, id ASC")
    fun observeAllBudgets(): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets ORDER BY yearMonth DESC, id ASC")
    suspend fun getAllBudgetsList(): List<BudgetEntity>

    @Query("SELECT * FROM budgets WHERE categoryId = :categoryId AND yearMonth = :yearMonth LIMIT 1")
    suspend fun getBudget(categoryId: Long, yearMonth: String): BudgetEntity?

    @Query("SELECT * FROM budgets WHERE id = :id LIMIT 1")
    suspend fun getBudgetById(id: Long): BudgetEntity?

    @Query("SELECT id FROM budgets WHERE categoryId = :categoryId")
    suspend fun getBudgetIdsForCategory(categoryId: Long): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBudget(budget: BudgetEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBudgets(budgets: List<BudgetEntity>)

    @Query("DELETE FROM budgets WHERE id = :id")
    suspend fun deleteBudgetById(id: Long)

    @Query("DELETE FROM budgets WHERE categoryId = :categoryId")
    suspend fun deleteBudgetsByCategory(categoryId: Long)

    // Recurring rules, goals, templates
    @Query("SELECT * FROM recurring_rules ORDER BY isActive DESC, nextDueAt ASC")
    fun observeRecurringRules(): Flow<List<RecurringRuleEntity>>

    @Query("SELECT * FROM recurring_rules")
    suspend fun getAllRecurringRules(): List<RecurringRuleEntity>

    @Query("SELECT * FROM recurring_rules WHERE id = :id LIMIT 1")
    suspend fun getRecurringRuleById(id: Long): RecurringRuleEntity?

    @Query("SELECT * FROM recurring_rules WHERE isActive = 1 AND nextDueAt <= :now")
    suspend fun getDueRecurringRules(now: Long): List<RecurringRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecurringRule(rule: RecurringRuleEntity): Long

    @Query("DELETE FROM recurring_rules WHERE id = :id")
    suspend fun deleteRecurringRuleById(id: Long)

    @Query("SELECT * FROM savings_goals ORDER BY CASE WHEN deadline IS NULL THEN 1 ELSE 0 END, deadline ASC, id ASC")
    fun observeGoals(): Flow<List<SavingsGoalEntity>>

    @Query("SELECT * FROM savings_goals")
    suspend fun getAllGoals(): List<SavingsGoalEntity>

    @Query("SELECT * FROM savings_goals WHERE id = :id LIMIT 1")
    suspend fun getGoalById(id: Long): SavingsGoalEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGoal(goal: SavingsGoalEntity): Long

    @Query("DELETE FROM savings_goals WHERE id = :id")
    suspend fun deleteGoalById(id: Long)

    @Query("SELECT * FROM tx_templates ORDER BY name COLLATE NOCASE ASC")
    fun observeTemplates(): Flow<List<TxTemplateEntity>>

    @Query("SELECT * FROM tx_templates")
    suspend fun getAllTemplates(): List<TxTemplateEntity>

    @Query("SELECT * FROM tx_templates WHERE id = :id LIMIT 1")
    suspend fun getTemplateById(id: Long): TxTemplateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTemplate(template: TxTemplateEntity): Long

    @Query("DELETE FROM tx_templates WHERE id = :id")
    suspend fun deleteTemplateById(id: Long)

    // Reset helpers
    @Query("DELETE FROM recurring_rules")
    suspend fun clearRecurringRules()

    @Query("DELETE FROM savings_goals")
    suspend fun clearGoals()

    @Query("DELETE FROM tx_templates")
    suspend fun clearTemplates()

    @Query("DELETE FROM transactions")
    suspend fun clearTransactions()

    @Query("DELETE FROM budgets")
    suspend fun clearBudgets()

    @Query("DELETE FROM wallets")
    suspend fun clearWallets()

    @Query("DELETE FROM categories")
    suspend fun clearCategories()
}
