package com.example.domain

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * The single place where an instant becomes a calendar date.
 *
 * Every day, month and year boundary in the app uses Vietnam time (UTC+7, no daylight saving), so a
 * transaction never moves to a different month because the phone travelled or a device in another
 * timezone synchronized it.
 */
object AppTime {
    val zone: TimeZone = TimeZone.getTimeZone("Asia/Ho_Chi_Minh")
    const val DAY_MS = 86_400_000L
    private const val OFFSET_MS = 7L * 3_600_000L

    fun calendar(timestamp: Long = System.currentTimeMillis()): Calendar =
        Calendar.getInstance(zone, Locale.US).apply {
            firstDayOfWeek = Calendar.MONDAY
            timeInMillis = timestamp
        }

    fun yearMonth(timestamp: Long): String {
        val cal = calendar(timestamp)
        return String.format(Locale.US, "%04d-%02d", cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
    }

    /** yyyy-MM-dd */
    fun dayKey(timestamp: Long): String {
        val cal = calendar(timestamp)
        return String.format(
            Locale.US, "%04d-%02d-%02d",
            cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun startOfDay(timestamp: Long): Long = Math.floorDiv(timestamp + OFFSET_MS, DAY_MS) * DAY_MS - OFFSET_MS

    /** Noon keeps a date-only value safely inside its day. Month is 1-based. */
    fun noonOf(year: Int, month: Int, day: Int): Long = calendar(0L).apply {
        clear()
        set(year, month - 1, day, 12, 0, 0)
    }.timeInMillis

    fun startOfMonth(yearMonth: String): Long {
        val (y, m) = yearMonth.split("-").map { it.toInt() }
        return startOfDay(noonOf(y, m, 1))
    }

    fun daysInMonth(yearMonth: String): Int =
        calendar(startOfMonth(yearMonth)).getActualMaximum(Calendar.DAY_OF_MONTH)

    fun addMonths(yearMonth: String, months: Int): String {
        val (y, m) = yearMonth.split("-").map { it.toInt() }
        val index = y * 12 + (m - 1) + months
        return String.format(Locale.US, "%04d-%02d", Math.floorDiv(index, 12), Math.floorMod(index, 12) + 1)
    }
}
