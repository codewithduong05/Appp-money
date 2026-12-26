package com.example

import com.example.data.model.BudgetAlertStatus
import com.example.data.model.BudgetEntity
import com.example.data.model.CategoryEntity
import com.example.data.model.CategoryType
import com.example.data.model.TransactionEntity
import com.example.data.model.TransactionType
import com.example.ui.state.buildBudgetProgress
import com.example.ui.state.computeBudgetStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BudgetAlertLogicTest {

    @Test
    fun computeBudgetStatus_handlesSafeWarningAndExceededBoundaries() {
        assertEquals(BudgetAlertStatus.SAFE, computeBudgetStatus(0L, 1_000_000L, 80))
        assertEquals(BudgetAlertStatus.SAFE, computeBudgetStatus(799_999L, 1_000_000L, 80))
        assertEquals(BudgetAlertStatus.WARNING, computeBudgetStatus(800_000L, 1_000_000L, 80))
        assertEquals(BudgetAlertStatus.WARNING, computeBudgetStatus(1_000_000L, 1_000_000L, 80))
        assertEquals(BudgetAlertStatus.EXCEEDED, computeBudgetStatus(1_000_001L, 1_000_000L, 80))
    }

    @Test
    fun computeBudgetStatus_respectsCustomThreshold() {
        assertEquals(BudgetAlertStatus.SAFE, computeBudgetStatus(690_000L, 1_000_000L, 70))
        assertEquals(BudgetAlertStatus.WARNING, computeBudgetStatus(700_000L, 1_000_000L, 70))
    }

    @Test
    fun buildBudgetProgress_aggregatesOnlyMatchingCategory() {
        val food = CategoryEntity(id = 1L, name = "Ăn uống", type = CategoryType.EXPENSE.name, iconKey = "food", colorHex = 0xFFE86A33)
        val budget = BudgetEntity(id = 10L, categoryId = 1L, yearMonth = "2026-12", limitAmount = 4_000_000L, alertThresholdPercent = 80, alertsEnabled = true)
        val txs = listOf(
            TransactionEntity(id = 1L, walletId = 1L, categoryId = 1L, type = TransactionType.EXPENSE.name, amount = 2_500_000L, timestamp = 100L, yearMonth = "2026-12"),
            TransactionEntity(id = 2L, walletId = 1L, categoryId = 1L, type = TransactionType.EXPENSE.name, amount = 1_850_000L, timestamp = 200L, yearMonth = "2026-12"),
            TransactionEntity(id = 3L, walletId = 1L, categoryId = 2L, type = TransactionType.EXPENSE.name, amount = 900_000L, timestamp = 300L, yearMonth = "2026-12")
        )

        val progress = buildBudgetProgress(budget, food, txs)

        assertEquals(4_350_000L, progress.spentAmount)
        assertEquals(-350_000L, progress.remainingAmount)
        assertEquals(109, progress.percent)
        assertEquals(BudgetAlertStatus.EXCEEDED, progress.status)
        assertTrue(progress.needsAlert)
        assertEquals(2, progress.transactions.size)

        val muted = progress.copy(budget = budget.copy(alertsEnabled = false))
        assertFalse(muted.needsAlert)
    }
}
