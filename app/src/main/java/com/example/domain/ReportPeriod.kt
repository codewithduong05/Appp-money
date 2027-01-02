package com.example.domain

import java.util.Calendar
import java.util.Locale

enum class PeriodKind(val label: String) {
    DAY("Ngày"), WEEK("Tuần"), MONTH("Tháng"), YEAR("Năm"), CUSTOM("Tùy chọn")
}

/** [from] inclusive, [until] exclusive; both are midnight in Vietnam. */
data class ReportPeriod(val kind: PeriodKind, val from: Long, val until: Long) {
    val days: Int get() = ((until - from) / AppTime.DAY_MS).toInt()

    fun step(by: Int): ReportPeriod = when (kind) {
        PeriodKind.CUSTOM -> ReportPeriod(kind, from + by * (until - from), until + by * (until - from))
        else -> of(kind, shift(from, if (kind == PeriodKind.DAY || kind == PeriodKind.WEEK) Calendar.DAY_OF_YEAR else fieldOf(kind),
            if (kind == PeriodKind.WEEK) by * 7 else by))
    }

    fun previous(): ReportPeriod = step(-1)

    /** The same calendar dates one year earlier; for weeks, the same weekday range 52 weeks earlier. */
    fun lastYear(): ReportPeriod = when (kind) {
        PeriodKind.WEEK -> step(-52)
        PeriodKind.CUSTOM -> ReportPeriod(kind, shift(from, Calendar.YEAR, -1), shift(until, Calendar.YEAR, -1))
        else -> of(kind, shift(from, Calendar.YEAR, -1))
    }

    fun describe(): String {
        val start = AppTime.calendar(from)
        fun date(at: Long) = AppTime.calendar(at).let {
            String.format(Locale.US, "%02d/%02d/%04d", it.get(Calendar.DAY_OF_MONTH), it.get(Calendar.MONTH) + 1, it.get(Calendar.YEAR))
        }
        return when (kind) {
            PeriodKind.DAY -> date(from)
            PeriodKind.MONTH -> "Tháng ${start.get(Calendar.MONTH) + 1} / ${start.get(Calendar.YEAR)}"
            PeriodKind.YEAR -> "Năm ${start.get(Calendar.YEAR)}"
            PeriodKind.WEEK, PeriodKind.CUSTOM -> "${date(from)} – ${date(until - 1)}"
        }
    }

    companion object {
        /** The calendar period of [kind] that contains [at]. Weeks start on Monday. */
        fun of(kind: PeriodKind, at: Long): ReportPeriod {
            val start = AppTime.calendar(AppTime.startOfDay(at))
            when (kind) {
                PeriodKind.WEEK -> start.add(Calendar.DAY_OF_YEAR, -Math.floorMod(start.get(Calendar.DAY_OF_WEEK) - Calendar.MONDAY, 7))
                PeriodKind.MONTH -> start.set(Calendar.DAY_OF_MONTH, 1)
                PeriodKind.YEAR -> start.set(Calendar.DAY_OF_YEAR, 1)
                PeriodKind.DAY, PeriodKind.CUSTOM -> Unit
            }
            val from = start.timeInMillis
            val until = if (kind == PeriodKind.WEEK) from + 7 * AppTime.DAY_MS else shift(from, fieldOf(kind), 1)
            return ReportPeriod(kind, from, until)
        }

        /** Both days included, in either order. */
        fun custom(first: Long, last: Long) = ReportPeriod(
            PeriodKind.CUSTOM, AppTime.startOfDay(minOf(first, last)), AppTime.startOfDay(maxOf(first, last)) + AppTime.DAY_MS
        )

        private fun fieldOf(kind: PeriodKind) = when (kind) {
            PeriodKind.MONTH -> Calendar.MONTH
            PeriodKind.YEAR -> Calendar.YEAR
            else -> Calendar.DAY_OF_YEAR
        }

        private fun shift(at: Long, field: Int, by: Int) = AppTime.calendar(at).apply { add(field, by) }.timeInMillis
    }
}
