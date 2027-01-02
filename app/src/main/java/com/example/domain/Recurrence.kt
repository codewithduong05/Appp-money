package com.example.domain

import com.example.data.model.RecurrenceUnit
import com.example.data.model.RecurringRuleEntity
import java.util.Calendar

object Recurrence {
    /**
     * The n-th occurrence counted from the start date. Always computed from the start, never from the
     * previous occurrence, so a rule for the 31st gives 31/1, 28/2, 31/3 instead of drifting to the 28th.
     */
    fun occurrence(startAt: Long, unit: RecurrenceUnit, interval: Int, n: Int): Long {
        val field = when (unit) {
            RecurrenceUnit.DAY -> Calendar.DAY_OF_YEAR
            RecurrenceUnit.WEEK -> Calendar.WEEK_OF_YEAR
            RecurrenceUnit.MONTH -> Calendar.MONTH
            RecurrenceUnit.YEAR -> Calendar.YEAR
        }
        return AppTime.calendar(startAt).apply { add(field, interval.coerceAtLeast(1) * n) }.timeInMillis
    }

    fun nextAfter(rule: RecurringRuleEntity, after: Long): Long {
        val unit = RecurrenceUnit.valueOf(rule.unit)
        var n = 0
        while (true) {
            val at = occurrence(rule.startAt, unit, rule.interval, n++)
            if (at > after) return at
        }
    }

    /** Due dates from the rule's nextDueAt up to [now], oldest first, at most [limit]. */
    fun dueDates(rule: RecurringRuleEntity, now: Long, limit: Int = 400): List<Long> {
        if (!rule.isActive) return emptyList()
        val last = minOf(now, rule.endAt ?: Long.MAX_VALUE)
        return generateSequence(rule.nextDueAt) { nextAfter(rule, it) }
            .takeWhile { it <= last }
            .take(limit)
            .toList()
    }

    /**
     * Where an edited rule continues. A new rule, or one whose start moved, begins at its start date;
     * otherwise the occurrences that were already recorded must not be recorded again.
     */
    fun firstDueAfterEdit(edited: RecurringRuleEntity, before: RecurringRuleEntity?, now: Long): Long {
        if (before == null) return edited.startAt
        val sameSchedule = before.startAt == edited.startAt && before.unit == edited.unit && before.interval == edited.interval
        // Resuming a paused rule must not fill in everything that was deliberately skipped.
        val resumed = !before.isActive && edited.isActive
        return when {
            resumed -> nextAfter(edited, AppTime.startOfDay(now) - 1)
            sameSchedule -> before.nextDueAt
            else -> maxOf(edited.startAt, nextAfter(edited, maxOf(AppTime.startOfDay(now) - 1, lastRecorded(before))))
        }
    }

    private fun lastRecorded(rule: RecurringRuleEntity): Long {
        val unit = RecurrenceUnit.valueOf(rule.unit)
        var last = Long.MIN_VALUE
        var n = 0
        while (true) {
            val at = occurrence(rule.startAt, unit, rule.interval, n++)
            if (at >= rule.nextDueAt) return last
            last = at
        }
    }
}
