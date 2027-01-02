package com.example.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.TestDevice
import com.example.at
import com.example.data.model.BudgetEntity
import com.example.data.model.RecurringRuleEntity
import com.example.data.model.SavingsGoalEntity
import com.example.data.model.TransactionType
import com.example.domain.TransactionValidator
import com.example.domain.ValidationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FinanceRepositoryTest {
    private val device = TestDevice("phone")
    private val repo = device.finance

    private suspend fun assertRejected(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: ValidationException) {
            return
        }
        fail("Expected a ValidationException")
    }

    private suspend fun assertConsistent() = assertEquals(emptyList<Any>(), repo.findBalanceMismatches())

    @Test
    fun `create, edit and delete keep balances exact`() = runBlocking {
        val cash = device.wallet("Cash", 1_000_000L)
        val id = device.spend(cash, 120_000L)
        device.earn(cash, 50_000L)
        assertEquals(930_000L, device.balance("Cash"))

        val tx = device.dao.getTransactionById(id)!!
        repo.saveTransaction(tx.copy(amount = 20_000L))
        assertEquals(1_030_000L, device.balance("Cash"))
        repo.saveTransaction(tx.copy(amount = 20_000L, type = TransactionType.INCOME.name))
        assertEquals(1_070_000L, device.balance("Cash"))

        repo.deleteTransaction(tx)
        repo.deleteTransaction(tx) // a double tap must not change the balance twice
        assertEquals(1_050_000L, device.balance("Cash"))
        assertConsistent()
    }

    @Test
    fun `transfers move money between wallets without creating any`() = runBlocking {
        val cash = device.wallet("Cash", 500_000L)
        val bank = device.wallet("Bank", 100_000L)
        val card = device.wallet("Card")
        val id = device.transfer(cash, bank, 200_000L)
        assertEquals(listOf(300_000L, 300_000L), listOf(device.balance("Cash"), device.balance("Bank")))

        // Redirect it to a third wallet: all three must be recomputed.
        repo.saveTransaction(device.dao.getTransactionById(id)!!.copy(toWalletId = card.id, amount = 50_000L))
        assertEquals(listOf(450_000L, 100_000L, 50_000L), listOf(device.balance("Cash"), device.balance("Bank"), device.balance("Card")))

        // Transfers are neither income nor expense.
        assertTrue(repo.observeCategoryTotals(0L, Long.MAX_VALUE).first().isEmpty())
        assertRejected { device.transfer(cash, cash, 1_000L) }
        assertConsistent()
    }

    @Test
    fun `identical transactions, same day, different months and large amounts`() = runBlocking {
        val cash = device.wallet("Cash")
        device.earn(cash, TransactionValidator.MAX_AMOUNT)
        device.earn(cash, TransactionValidator.MAX_AMOUNT)
        repeat(3) { device.spend(cash, 35_000L, at = at(2026, 5, 31), note = "Cà phê") }
        device.spend(cash, 35_000L, at = at(2026, 6, 1), note = "Cà phê")
        assertEquals(2 * TransactionValidator.MAX_AMOUNT - 4 * 35_000L, device.balance("Cash"))
        assertEquals(3, repo.observeTransactionsByMonth("2026-05").first().size)
        assertEquals(6, device.transactions().size)
        assertRejected { device.spend(cash, 0L) }
        assertRejected { device.spend(cash, -5L) }
        assertRejected { device.spend(cash, TransactionValidator.MAX_AMOUNT + 1) }
        assertConsistent()
    }

    @Test
    fun `month boundary follows Vietnam time`() = runBlocking {
        val cash = device.wallet("Cash")
        val midnight = at(2026, 7, 1, hour = 0)
        device.spend(cash, 1_000L, at = midnight - 1)
        device.spend(cash, 2_000L, at = midnight)
        assertEquals(listOf(1_000L), repo.observeTransactionsByMonth("2026-06").first().map { it.amount })
        assertEquals(listOf(2_000L), repo.observeTransactionsByMonth("2026-07").first().map { it.amount })
        assertEquals(2, repo.observeDailyTotals(midnight - 1_000, midnight + 1_000).first().map { it.day }.distinct().size)
    }

    @Test
    fun `editing a transaction that was deleted meanwhile changes nothing`() = runBlocking {
        val cash = device.wallet("Cash", 100L)
        val tx = device.dao.getTransactionById(device.spend(cash, 10L))!!
        repo.deleteTransaction(tx)
        assertRejected { repo.saveTransaction(tx.copy(amount = 99L)) }
        assertEquals(100L, device.balance("Cash"))
    }

    @Test
    fun `undo restores the same record`() = runBlocking {
        val cash = device.wallet("Cash", 100L)
        val tx = device.dao.getTransactionById(device.spend(cash, 10L))!!
        val syncId = device.syncDao.find("TRANSACTION", tx.id)!!.syncId
        repo.deleteTransaction(tx)
        repo.restoreTransaction(tx)
        repo.restoreTransaction(tx)
        assertEquals(listOf(tx), device.transactions())
        assertEquals(syncId, device.syncDao.find("TRANSACTION", tx.id)!!.syncId)
        assertEquals(90L, device.balance("Cash"))
    }

    @Test
    fun `deleting a wallet keeps the money other wallets received`() = runBlocking {
        val cash = device.wallet("Cash", 500L)
        val bank = device.wallet("Bank", 100L)
        device.transfer(cash, bank, 200L)
        device.transfer(bank, cash, 50L)
        device.spend(cash, 30L)
        repo.deleteWallet(device.dao.getWalletById(cash.id)!!)
        assertEquals(250L, device.balance("Bank"))
        assertTrue(device.transactions().isEmpty())
        assertConsistent()
        assertRejected { repo.deleteWallet(device.dao.getWalletById(bank.id)!!) }
    }

    @Test
    fun `editing a wallet balance keeps a transaction that arrived meanwhile`() = runBlocking {
        val shown = device.wallet("Cash", 1_000L)
        device.spend(shown, 100L)
        repo.saveWallet(shown.copy(balance = 1_500L), balanceShownToUser = 1_000L)
        assertEquals(1_400L, device.balance("Cash"))
        assertConsistent()
    }

    @Test
    fun `only one wallet is default`() = runBlocking {
        val a = device.wallet("A")
        val b = device.wallet("B")
        repo.saveWallet(a.copy(isDefault = true))
        repo.saveWallet(b.copy(isDefault = true))
        assertEquals(listOf("B"), device.dao.getAllWalletsList().filter { it.isDefault }.map { it.name })
    }

    @Test
    fun `budgets never replace each other silently`() = runBlocking {
        val food = device.category("Food")
        val fun1 = device.category("Fun")
        repo.upsertBudget(BudgetEntity(categoryId = food.id, yearMonth = "2026-06", limitAmount = 100L))
        repo.upsertBudget(BudgetEntity(categoryId = fun1.id, yearMonth = "2026-06", limitAmount = 200L))
        val foodBudget = device.dao.getBudget(food.id, "2026-06")!!
        assertRejected { repo.upsertBudget(foodBudget.copy(categoryId = fun1.id)) }
        assertEquals(2, device.dao.getAllBudgetsList().size)
        assertEquals(2, repo.copyBudgetsFromPreviousMonth("2026-07"))
        assertEquals(0, repo.copyBudgetsFromPreviousMonth("2026-07"))
        val salary = device.category("Salary", TransactionType.INCOME)
        assertRejected { repo.upsertBudget(BudgetEntity(categoryId = salary.id, yearMonth = "2026-06", limitAmount = 1L)) }
    }

    @Test
    fun `deleting a category keeps its transactions`() = runBlocking {
        val cash = device.wallet("Cash")
        val food = device.category("Food")
        val lunch = device.category("Lunch", parentId = food.id)
        val id = device.spend(cash, 10L, lunch)
        repo.deleteCategory(lunch)
        assertEquals(food.id, device.dao.getTransactionById(id)!!.categoryId)
        repo.deleteCategory(food)
        assertNull(device.dao.getTransactionById(id)!!.categoryId)
        assertEquals(-10L, device.balance("Cash"))
    }

    @Test
    fun `recurring rules catch up once and never duplicate`() = runBlocking {
        val cash = device.wallet("Cash")
        val start = at(2026, 1, 31)
        val ruleId = repo.saveRecurringRule(
            RecurringRuleEntity(type = "EXPENSE", walletId = cash.id, amount = 100L, unit = "MONTH", interval = 1, startAt = start, nextDueAt = start)
        )
        device.time = at(2026, 4, 1)
        assertEquals(3, repo.generateDueRecurring())
        assertEquals(0, repo.generateDueRecurring())
        assertEquals(listOf(at(2026, 1, 31), at(2026, 2, 28), at(2026, 3, 31)), device.transactions().map { it.timestamp }.sorted())

        // A deleted occurrence stays deleted even if the schedule is rewound, e.g. by an old device.
        repo.deleteTransaction(device.transactions().first())
        device.dao.upsertRecurringRule(device.dao.getAllRecurringRules().single { it.id == ruleId }.copy(nextDueAt = start))
        assertEquals(0, repo.generateDueRecurring())
        assertEquals(-200L, device.balance("Cash"))
    }

    @Test
    fun `a new install has no invented money and sample data is consistent`() = runBlocking {
        repo.ensureSeeded()
        repo.ensureSeeded()
        assertEquals(0, device.transactions().size)
        assertEquals(listOf(0L), device.dao.getAllWalletsList().map { it.balance })
        repo.loadSampleData()
        assertTrue(device.transactions().isNotEmpty())
        assertConsistent()
    }

    @Test
    fun `a goal linked to a deleted wallet keeps its amount`() = runBlocking {
        device.wallet("Cash")
        val savings = device.wallet("Savings", 700L)
        repo.saveGoal(SavingsGoalEntity(name = "Trip", targetAmount = 1_000L, startAt = device.time, walletId = savings.id))
        repo.deleteWallet(savings)
        assertEquals(700L to null, device.dao.getAllGoals().single().let { it.savedAmount to it.walletId })
    }
}
