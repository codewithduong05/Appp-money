package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.db.AppDatabase
import com.example.data.db.SeedDataProvider
import com.example.data.model.BudgetEntity
import com.example.data.model.CategoryEntity
import com.example.data.model.TransactionEntity
import com.example.data.model.TransactionType
import com.example.data.model.WalletEntity
import kotlinx.coroutines.flow.Flow

class FinanceRepository(private val database: AppDatabase) {
    private val dao = database.financeDao()

    val wallets: Flow<List<WalletEntity>> = dao.observeWallets()
    val categories: Flow<List<CategoryEntity>> = dao.observeCategories()
    val allTransactions: Flow<List<TransactionEntity>> = dao.observeAllTransactions()
    val allBudgets: Flow<List<BudgetEntity>> = dao.observeAllBudgets()

    fun observeTransactionsByMonth(yearMonth: String): Flow<List<TransactionEntity>> =
        dao.observeTransactionsByMonth(yearMonth)

    fun observeBudgetsByMonth(yearMonth: String): Flow<List<BudgetEntity>> =
        dao.observeBudgetsByMonth(yearMonth)

    suspend fun ensureSeeded() {
        SeedDataProvider.seedIfEmpty(dao)
    }

    suspend fun resetDemoData() {
        database.withTransaction {
            SeedDataProvider.resetAndSeed(dao)
        }
    }

    suspend fun saveWallet(wallet: WalletEntity) {
        if (wallet.id == 0L) {
            dao.insertWallet(wallet)
        } else {
            dao.updateWallet(wallet)
        }
    }

    suspend fun deleteWallet(wallet: WalletEntity) {
        database.withTransaction {
            dao.deleteTransactionsForWallet(wallet.id)
            dao.deleteWallet(wallet)
        }
    }

    suspend fun getAllWalletsList(): List<WalletEntity> = dao.getAllWalletsList()
    suspend fun getAllCategoriesList(): List<CategoryEntity> = dao.getAllCategoriesList()
    suspend fun getAllTransactionsList(): List<TransactionEntity> = dao.getAllTransactionsList()
    suspend fun getAllBudgetsList(): List<BudgetEntity> = dao.getAllBudgetsList()

    suspend fun replaceAllData(
        wallets: List<WalletEntity>,
        categories: List<CategoryEntity>,
        transactions: List<TransactionEntity>,
        budgets: List<BudgetEntity>
    ) {
        database.withTransaction {
            dao.clearTransactions()
            dao.clearBudgets()
            dao.clearWallets()
            dao.clearCategories()
            if (wallets.isNotEmpty()) dao.insertWallets(wallets)
            if (categories.isNotEmpty()) dao.insertCategories(categories)
            if (transactions.isNotEmpty()) dao.insertTransactions(transactions)
            if (budgets.isNotEmpty()) dao.insertBudgets(budgets)
        }
    }

    suspend fun addCategory(category: CategoryEntity): Long {
        return dao.insertCategory(category)
    }

    suspend fun updateCategory(category: CategoryEntity, applyColorToChildren: Boolean = false) {
        database.withTransaction {
            dao.updateCategory(category)
            if (category.isParent && applyColorToChildren) {
                dao.updateChildCategoryColors(category.id, category.colorHex)
            }
        }
    }

    suspend fun deleteCategory(category: CategoryEntity) {
        database.withTransaction {
            if (category.isParent) {
                val children = dao.getAllCategoriesList().filter { it.parentId == category.id }
                children.forEach { child ->
                    dao.reassignTransactionsCategory(child.id, null)
                    dao.deleteBudgetsByCategory(child.id)
                }
                dao.deleteChildCategories(category.id)
                dao.reassignTransactionsCategory(category.id, null)
            } else {
                // Reassign subcategory transactions up to its parent category so history stays intact
                dao.reassignTransactionsCategory(category.id, category.parentId)
            }
            dao.deleteBudgetsByCategory(category.id)
            dao.deleteCategory(category)
        }
    }

    suspend fun saveTransaction(tx: TransactionEntity): Long {
        return database.withTransaction {
            if (tx.id != 0L) {
                val previous = dao.getTransactionById(tx.id)
                if (previous != null) {
                    applyBalanceDelta(previous, reverse = true)
                }
                dao.updateTransaction(tx)
                applyBalanceDelta(tx, reverse = false)
                tx.id
            } else {
                val newId = dao.insertTransaction(tx)
                applyBalanceDelta(tx, reverse = false)
                newId
            }
        }
    }

    suspend fun deleteTransaction(tx: TransactionEntity) {
        database.withTransaction {
            val existing = dao.getTransactionById(tx.id) ?: return@withTransaction
            applyBalanceDelta(existing, reverse = true)
            dao.deleteTransactionById(existing.id)
        }
    }

    suspend fun upsertBudget(budget: BudgetEntity) {
        val existing = dao.getBudget(budget.categoryId, budget.yearMonth)
        val target = if (existing != null && budget.id == 0L) {
            budget.copy(id = existing.id)
        } else {
            budget
        }
        dao.upsertBudget(target)
    }

    suspend fun deleteBudget(budgetId: Long) {
        dao.deleteBudgetById(budgetId)
    }

    private suspend fun applyBalanceDelta(tx: TransactionEntity, reverse: Boolean) {
        val sign = if (reverse) -1L else 1L
        when (tx.type) {
            TransactionType.EXPENSE.name -> {
                val wallet = dao.getWalletById(tx.walletId) ?: return
                dao.updateWallet(wallet.copy(balance = wallet.balance - sign * tx.amount))
            }
            TransactionType.INCOME.name -> {
                val wallet = dao.getWalletById(tx.walletId) ?: return
                dao.updateWallet(wallet.copy(balance = wallet.balance + sign * tx.amount))
            }
            TransactionType.TRANSFER.name -> {
                val from = dao.getWalletById(tx.walletId)
                val to = tx.toWalletId?.let { dao.getWalletById(it) }
                if (from != null && to != null && from.id != to.id) {
                    dao.updateWallet(from.copy(balance = from.balance - sign * tx.amount))
                    dao.updateWallet(to.copy(balance = to.balance + sign * tx.amount))
                }
            }
        }
    }
}
