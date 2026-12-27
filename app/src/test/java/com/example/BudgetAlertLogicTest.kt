package com.example

import com.example.data.model.BudgetAlertStatus
import com.example.data.model.BudgetEntity
import com.example.data.model.CategoryEntity
import com.example.data.model.CategoryType
import com.example.data.model.TransactionEntity
import com.example.data.model.TransactionType
import com.example.ui.state.buildBudgetProgress
import com.example.ui.state.categoryDisplayPath
import com.example.ui.state.computeBudgetStatus
import com.example.ui.state.matchesCategoryHierarchyFilter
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
    fun buildBudgetProgress_rollsUpSubcategoriesIntoParentBudget() {
        val foodParent = CategoryEntity(id = 1L, name = "Ăn uống", type = CategoryType.EXPENSE.name, iconKey = "food", colorHex = 0xFFE86A33, parentId = null)
        val grocerySub = CategoryEntity(id = 11L, name = "Đi chợ", type = CategoryType.EXPENSE.name, iconKey = "shopping", colorHex = 0xFFE86A33, parentId = 1L)
        val lunchSub = CategoryEntity(id = 12L, name = "Cơm trưa", type = CategoryType.EXPENSE.name, iconKey = "food", colorHex = 0xFFE86A33, parentId = 1L)
        val shoppingParent = CategoryEntity(id = 2L, name = "Mua sắm", type = CategoryType.EXPENSE.name, iconKey = "shopping", colorHex = 0xFFD9468F, parentId = null)
        val allCats = listOf(foodParent, grocerySub, lunchSub, shoppingParent)

        val budget = BudgetEntity(id = 10L, categoryId = 1L, yearMonth = "2026-12", limitAmount = 4_000_000L, alertThresholdPercent = 80, alertsEnabled = true)
        val txs = listOf(
            TransactionEntity(id = 1L, walletId = 1L, categoryId = 11L, type = TransactionType.EXPENSE.name, amount = 2_500_000L, timestamp = 100L, yearMonth = "2026-12"),
            TransactionEntity(id = 2L, walletId = 1L, categoryId = 12L, type = TransactionType.EXPENSE.name, amount = 1_850_000L, timestamp = 200L, yearMonth = "2026-12"),
            TransactionEntity(id = 3L, walletId = 1L, categoryId = 2L, type = TransactionType.EXPENSE.name, amount = 900_000L, timestamp = 300L, yearMonth = "2026-12")
        )

        val progress = buildBudgetProgress(budget, foodParent, txs, allCats)

        assertEquals(4_350_000L, progress.spentAmount)
        assertEquals(-350_000L, progress.remainingAmount)
        assertEquals(109, progress.percent)
        assertEquals(BudgetAlertStatus.EXCEEDED, progress.status)
        assertTrue(progress.needsAlert)
        assertEquals(2, progress.childCount)
        assertEquals(2, progress.subcategoryTotals.size)
        assertEquals("Ăn uống · Đi chợ", categoryDisplayPath(grocerySub, allCats.associateBy { it.id }))

        val muted = progress.copy(budget = budget.copy(alertsEnabled = false))
        assertFalse(muted.needsAlert)
    }

    @Test
    fun matchesCategoryHierarchyFilter_handlesAllParentAndSubcategory() {
        val food = CategoryEntity(id = 1L, name = "Ăn uống", type = CategoryType.EXPENSE.name, iconKey = "food", colorHex = 0xFFE86A33, parentId = null)
        val lunch = CategoryEntity(id = 11L, name = "Cơm trưa", type = CategoryType.EXPENSE.name, iconKey = "food", colorHex = 0xFFE86A33, parentId = 1L)
        val coffee = CategoryEntity(id = 12L, name = "Cà phê", type = CategoryType.EXPENSE.name, iconKey = "coffee", colorHex = 0xFFE86A33, parentId = 1L)
        val move = CategoryEntity(id = 2L, name = "Di chuyển", type = CategoryType.EXPENSE.name, iconKey = "transport", colorHex = 0xFF3B82F6, parentId = null)
        val map = listOf(food, lunch, coffee, move).associateBy { it.id }

        // No filter matches everything including null (transfer)
        assertTrue(matchesCategoryHierarchyFilter(null, null, null, map))
        assertTrue(matchesCategoryHierarchyFilter(11L, null, null, map))
        assertTrue(matchesCategoryHierarchyFilter(2L, null, null, map))

        // Parent filter matches parent itself and its subcategories, excludes others
        assertTrue(matchesCategoryHierarchyFilter(1L, 1L, null, map))
        assertTrue(matchesCategoryHierarchyFilter(11L, 1L, null, map))
        assertTrue(matchesCategoryHierarchyFilter(12L, 1L, null, map))
        assertFalse(matchesCategoryHierarchyFilter(2L, 1L, null, map))
        assertFalse(matchesCategoryHierarchyFilter(null, 1L, null, map))

        // Subcategory filter matches only that specific subcategory
        assertTrue(matchesCategoryHierarchyFilter(11L, 1L, 11L, map))
        assertFalse(matchesCategoryHierarchyFilter(12L, 1L, 11L, map))
        assertFalse(matchesCategoryHierarchyFilter(1L, 1L, 11L, map))
    }
}
