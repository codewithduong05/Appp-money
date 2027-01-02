package com.example.domain

import com.example.at
import com.example.data.dao.MonthlyCategoryTotal
import com.example.data.model.CategoryEntity
import com.example.data.model.RecurrenceUnit
import com.example.data.model.RecurringRuleEntity
import com.example.data.model.SavingsGoalEntity
import com.example.data.model.TransactionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.TimeZone

class DomainTest {
    private fun rule(start: Long, unit: RecurrenceUnit, interval: Int = 1, next: Long = start, end: Long? = null, active: Boolean = true) =
        RecurringRuleEntity(type = "EXPENSE", walletId = 1, amount = 1, unit = unit.name, interval = interval, startAt = start, nextDueAt = next, endAt = end, isActive = active)

    @Test
    fun `dates follow Vietnam whatever the phone is set to`() {
        val original = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"))
            val instant = at(2026, 6, 1, 0)
            assertEquals("2026-06", AppTime.yearMonth(instant))
            assertEquals("2026-05-31", AppTime.dayKey(instant - 1))
            assertEquals(instant, AppTime.startOfMonth("2026-06"))
        } finally {
            TimeZone.setDefault(original)
        }
        assertEquals("2025-12", AppTime.addMonths("2026-02", -2))
        assertEquals(29, AppTime.daysInMonth("2028-02"))
    }

    @Test
    fun `report periods align to the calendar`() {
        val wednesday = at(2026, 7, 1)
        val week = ReportPeriod.of(PeriodKind.WEEK, wednesday)
        assertEquals(at(2026, 6, 29, 0) to at(2026, 7, 6, 0), week.from to week.until)
        assertEquals(week, ReportPeriod.of(PeriodKind.WEEK, at(2026, 7, 5, 23)))
        val march = ReportPeriod.of(PeriodKind.MONTH, at(2028, 3, 31))
        assertEquals(29, march.previous().days)
        assertEquals("Tháng 3 / 2027", march.lastYear().describe())
        assertEquals(366, ReportPeriod.of(PeriodKind.YEAR, at(2028, 5, 5)).days)
        val custom = ReportPeriod.custom(at(2026, 6, 10), at(2026, 6, 1))
        assertEquals(10, custom.days)
        assertEquals("22/05/2026 – 31/05/2026", custom.previous().describe())
        assertEquals(custom, custom.step(3).step(-3))
    }

    @Test
    fun `monthly rule on the 31st does not drift`() {
        val rule = rule(at(2026, 1, 31), RecurrenceUnit.MONTH)
        assertEquals(
            listOf(at(2026, 1, 31), at(2026, 2, 28), at(2026, 3, 31), at(2026, 4, 30)),
            Recurrence.dueDates(rule, at(2026, 5, 1))
        )
        assertEquals(2, Recurrence.dueDates(rule.copy(endAt = at(2026, 3, 1)), at(2026, 5, 1)).size)
        assertEquals(emptyList<Long>(), Recurrence.dueDates(rule.copy(isActive = false), at(2026, 5, 1)))
        val leap = rule(at(2028, 2, 29), RecurrenceUnit.YEAR)
        assertEquals(at(2029, 2, 28), Recurrence.nextAfter(leap, at(2028, 2, 29)))
    }

    @Test
    fun `editing a rule never repeats or back-fills`() {
        val now = at(2026, 6, 15)
        val before = rule(at(2026, 6, 1), RecurrenceUnit.DAY, next = at(2026, 6, 16))
        assertEquals(at(2026, 6, 16), Recurrence.firstDueAfterEdit(before.copy(amount = 9), before, now))
        val paused = before.copy(isActive = false, nextDueAt = at(2026, 6, 5))
        assertEquals(at(2026, 6, 15), Recurrence.firstDueAfterEdit(paused.copy(isActive = true), paused, now))
        val weekly = before.copy(unit = RecurrenceUnit.WEEK.name)
        assertEquals(at(2026, 6, 22), Recurrence.firstDueAfterEdit(weekly, before, now))
        assertEquals(at(2026, 1, 1), Recurrence.firstDueAfterEdit(rule(at(2026, 1, 1), RecurrenceUnit.DAY), null, now))
    }

    @Test
    fun `goal progress`() {
        val goal = SavingsGoalEntity(name = "x", targetAmount = 1_000, savedAmount = 999, startAt = 0, deadline = at(2026, 9, 15))
        val now = at(2026, 6, 15)
        assertEquals(99, GoalProgress.of(goal, null, now).percent)
        assertEquals(334L, GoalProgress.of(goal.copy(savedAmount = 0), null, now).perMonth)
        assertEquals(1_500L, GoalProgress.of(goal.copy(walletId = 1), 1_500L, now).saved)
        assertEquals(true, GoalProgress.of(goal, null, at(2026, 9, 16)).isOverdue)
        assertEquals(false, GoalProgress.of(goal, null, at(2026, 9, 15)).isOverdue)
        assertEquals(0L, GoalProgress.of(goal.copy(walletId = 1), -50L, now).saved)
    }

    @Test
    fun `insights come from real transactions only`() {
        val food = CategoryEntity(1, "Food", "EXPENSE", "food", 1)
        val lunch = CategoryEntity(2, "Lunch", "EXPENSE", "food", 1, parentId = 1)
        val play = CategoryEntity(3, "Fun", "EXPENSE", "food", 1)
        val categories = listOf(food, lunch, play).associateBy { it.id }
        fun spend(category: Long, amount: Long, day: Int, type: String = "EXPENSE") =
            TransactionEntity(walletId = 1, categoryId = category, type = type, amount = amount, timestamp = at(2026, 6, day), yearMonth = "2026-06")
        val list = listOf(spend(1, 60, 1), spend(2, 60, 2), spend(3, 100, 3), spend(1, 9_999, 3, "TRANSFER"))
        val insights = InsightCalculator.calculate(
            "2026-06", list, listOf(MonthlyCategoryTotal("2026-05", "EXPENSE", 1, 200, 1)), categories, budgetRemaining = 1_600, now = at(2026, 6, 15)
        )
        assertEquals("Food" to 120L, insights.topCategory!!.name to insights.topCategoryAmount)
        assertEquals("2026-06-03" to 100L, insights.busiestDay to insights.busiestDayAmount)
        assertEquals(10, insights.expenseChangePercent)
        assertEquals(220L / 15, insights.dailyAverage)
        assertEquals(100L, insights.dailyAllowance)
        val empty = InsightCalculator.calculate("2026-06", emptyList(), emptyList(), categories, null, at(2026, 6, 15))
        assertNull(empty.topCategory); assertNull(empty.dailyAverage); assertNull(empty.expenseChangePercent)
    }

    @Test
    fun `percent change rounds to nearest`() {
        assertNull(InsightCalculator.percentChange(0, 5))
        assertEquals(-50, InsightCalculator.percentChange(200, 100))
        assertEquals(33, InsightCalculator.percentChange(3, 4))
        assertEquals(67, InsightCalculator.percentChange(3, 5))
        assertEquals(-100, InsightCalculator.percentChange(999_999_999_999, 0))
    }

    @Test
    fun `validator explains every rejection`() {
        val expense = CategoryEntity(1, "Food", "EXPENSE", "food", 1)
        fun check(tx: TransactionEntity) = TransactionValidator.validate(tx, { it in 1L..2L }, { id -> expense.takeIf { it.id == id } })
        val ok = TransactionEntity(walletId = 1, categoryId = 1, type = "EXPENSE", amount = 1, timestamp = at(2026, 1, 1), yearMonth = "")
        assertNull(check(ok))
        listOf(
            ok.copy(amount = 0), ok.copy(walletId = 9), ok.copy(categoryId = 9), ok.copy(type = "INCOME"), ok.copy(type = "?"),
            ok.copy(toWalletId = 2), ok.copy(timestamp = 0), ok.copy(note = "x".repeat(501)),
            ok.copy(type = "TRANSFER", toWalletId = 2), ok.copy(type = "TRANSFER", categoryId = null),
            ok.copy(type = "TRANSFER", categoryId = null, toWalletId = 1)
        ).forEach { assertNotNull(it.toString(), check(it)) }
        assertNull(check(ok.copy(type = "TRANSFER", categoryId = null, toWalletId = 2)))
    }
}
