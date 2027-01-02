package com.example.domain

import com.example.data.model.SavingsGoalEntity

data class GoalProgress(
    val saved: Long,
    val remaining: Long,
    val percent: Int,
    val isOverdue: Boolean,
    /** Needed per month to finish on time, rounded up; null without a future deadline. */
    val perMonth: Long?
) {
    companion object {
        /** A goal linked to a wallet follows its balance; otherwise the user maintains the amount. */
        fun of(goal: SavingsGoalEntity, walletBalance: Long?, now: Long): GoalProgress {
            val saved = (if (goal.walletId != null && walletBalance != null) walletBalance else goal.savedAmount).coerceAtLeast(0L)
            val remaining = (goal.targetAmount - saved).coerceAtLeast(0L)
            // Rounded down, so that 100% is only ever shown for a reached goal.
            val percent = (saved * 100L / goal.targetAmount.coerceAtLeast(1L)).coerceAtMost(999L).toInt()
            val daysLeft = goal.deadline?.let { (AppTime.startOfDay(it) - AppTime.startOfDay(now)) / AppTime.DAY_MS }
            val months = daysLeft?.takeIf { it >= 0L }?.let { (it / 30L).coerceAtLeast(1L) }
            return GoalProgress(
                saved = saved,
                remaining = remaining,
                percent = percent,
                isOverdue = remaining > 0L && daysLeft != null && daysLeft < 0L,
                perMonth = months?.takeIf { remaining > 0L }?.let { (remaining + it - 1L) / it }
            )
        }
    }
}
