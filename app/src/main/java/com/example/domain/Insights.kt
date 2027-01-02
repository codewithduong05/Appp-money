package com.example.domain

import com.example.data.dao.MonthlyCategoryTotal
import com.example.data.model.CategoryEntity
import com.example.data.model.TransactionEntity
import com.example.data.model.TransactionType

/** Facts about one month, computed only from recorded transactions. A null field means "not enough data". */
data class MonthInsights(
    val topCategory: CategoryEntity?,
    val topCategoryAmount: Long,
    /** yyyy-MM-dd */
    val busiestDay: String?,
    val busiestDayAmount: Long,
    val previousMonthExpense: Long?,
    val expenseChangePercent: Int?,
    val dailyAverage: Long?,
    /** What may still be spent per remaining day without exceeding the budgets; current month only. */
    val dailyAllowance: Long?
)

object InsightCalculator {
    fun calculate(
        yearMonth: String,
        monthTransactions: List<TransactionEntity>,
        totals: List<MonthlyCategoryTotal>,
        categories: Map<Long, CategoryEntity>,
        budgetRemaining: Long?,
        now: Long = System.currentTimeMillis()
    ): MonthInsights {
        val expenses = monthTransactions.filter { it.type == TransactionType.EXPENSE.name }
        val total = expenses.sumOf { it.amount }
        val top = expenses
            .groupBy { tx -> tx.categoryId?.let { categories[it] }?.let { it.parentId ?: it.id } }
            .filterKeys { it != null }
            .mapValues { (_, list) -> list.sumOf { it.amount } }
            .maxByOrNull { it.value }
        val day = expenses.groupBy { AppTime.dayKey(it.timestamp) }
            .mapValues { (_, list) -> list.sumOf { it.amount } }
            .maxByOrNull { it.value }
        val previousMonth = AppTime.addMonths(yearMonth, -1)
        val previous = totals
            .filter { it.yearMonth == previousMonth && it.type == TransactionType.EXPENSE.name }
            .sumOf { it.total }
            .takeIf { it > 0L }

        val currentMonth = AppTime.yearMonth(now)
        val daysInMonth = AppTime.daysInMonth(yearMonth)
        val today = AppTime.dayKey(now).takeLast(2).toInt()
        val elapsed = when {
            yearMonth == currentMonth -> today
            yearMonth < currentMonth -> daysInMonth
            else -> 0
        }
        return MonthInsights(
            topCategory = top?.key?.let { categories[it] },
            topCategoryAmount = top?.value ?: 0L,
            busiestDay = day?.key,
            busiestDayAmount = day?.value ?: 0L,
            previousMonthExpense = previous,
            expenseChangePercent = previous?.let { percentChange(it, total) },
            dailyAverage = if (elapsed > 0 && total > 0L) total / elapsed else null,
            dailyAllowance = budgetRemaining
                ?.takeIf { yearMonth == currentMonth }
                ?.let { it.coerceAtLeast(0L) / (daysInMonth - today + 1) }
        )
    }

    /** Change relative to a non-zero [before], rounded to the nearest whole percent. */
    fun percentChange(before: Long, after: Long): Int? {
        if (before == 0L) return null
        val scaled = Math.multiplyExact(after - before, 200L)
        return Math.floorDiv(scaled + before, 2L * before).coerceIn(-9999L, 9999L).toInt()
    }
}
