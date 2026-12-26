package com.example.ui.util

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AttachMoney
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Work
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private val vnSymbols = DecimalFormatSymbols(Locale.forLanguageTag("vi-VN")).apply {
    groupingSeparator = '.'
    decimalSeparator = ','
}
private val vndFormatter = DecimalFormat("#,###", vnSymbols)

fun formatVnd(amount: Long, showPlus: Boolean = false): String {
    val absFormatted = vndFormatter.format(abs(amount))
    return when {
        amount < 0L -> "-$absFormatted ₫"
        showPlus && amount > 0L -> "+$absFormatted ₫"
        else -> "$absFormatted ₫"
    }
}

fun formatVndCompact(amount: Long): String {
    val absVal = abs(amount)
    val prefix = if (amount < 0L) "-" else ""
    return when {
        absVal >= 1_000_000_000L -> {
            val v = absVal / 1_000_000_000.0
            "${prefix}${String.format(Locale.forLanguageTag("vi-VN"), "%.1f", v)}tỷ"
        }
        absVal >= 1_000_000L -> {
            val v = absVal / 1_000_000.0
            val formatted = if (v % 1.0 == 0.0) {
                v.toInt().toString()
            } else {
                String.format(Locale.forLanguageTag("vi-VN"), "%.1f", v)
            }
            "${prefix}${formatted}tr"
        }
        absVal >= 1_000L -> {
            val k = absVal / 1_000L
            "${prefix}${k}k"
        }
        else -> "${prefix}${absVal}₫"
    }
}

fun formatPlainNumber(amount: Long): String = if (amount == 0L) "" else vndFormatter.format(abs(amount))

fun currentYearMonth(): String = yearMonthFromCalendar(Calendar.getInstance())

fun yearMonthFromCalendar(calendar: Calendar): String {
    val year = calendar.get(Calendar.YEAR)
    val month = calendar.get(Calendar.MONTH) + 1
    return String.format(Locale.US, "%04d-%02d", year, month)
}

fun yearMonthFromTimestamp(timestamp: Long): String {
    val cal = Calendar.getInstance().apply { timeInMillis = timestamp }
    return yearMonthFromCalendar(cal)
}

fun yearMonthOffset(yearMonth: String, offsetMonths: Int): String {
    val parts = yearMonth.split("-")
    val year = parts.getOrNull(0)?.toIntOrNull() ?: return currentYearMonth()
    val month = (parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1
    val cal = Calendar.getInstance().apply {
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.YEAR, year)
        set(Calendar.MONTH, month)
        add(Calendar.MONTH, offsetMonths)
    }
    return yearMonthFromCalendar(cal)
}

fun formatYearMonthDisplay(yearMonth: String): String {
    val parts = yearMonth.split("-")
    val year = parts.getOrNull(0)?.toIntOrNull() ?: return yearMonth
    val month = parts.getOrNull(1)?.toIntOrNull() ?: return yearMonth
    return "Tháng $month / $year"
}

fun formatMonthShort(yearMonth: String): String {
    val month = yearMonth.split("-").getOrNull(1)?.toIntOrNull() ?: return yearMonth
    return "T$month"
}

fun remainingDaysInMonth(yearMonth: String): Int {
    val parts = yearMonth.split("-")
    val year = parts.getOrNull(0)?.toIntOrNull() ?: return 1
    val month = (parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1
    val now = Calendar.getInstance()
    val currentYm = yearMonthFromCalendar(now)
    return if (yearMonth == currentYm) {
        val totalDays = now.getActualMaximum(Calendar.DAY_OF_MONTH)
        val today = now.get(Calendar.DAY_OF_MONTH)
        (totalDays - today + 1).coerceAtLeast(1)
    } else {
        val cal = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
        }
        if (cal.before(now)) 0 else cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    }
}

fun formatDayHeader(timestamp: Long): String {
    val target = Calendar.getInstance().apply { timeInMillis = timestamp }
    val today = Calendar.getInstance()
    val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    val dateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.forLanguageTag("vi-VN"))

    return when {
        isSameDay(target, today) -> "Hôm nay · ${dateFormat.format(Date(timestamp))}"
        isSameDay(target, yesterday) -> "Hôm qua · ${dateFormat.format(Date(timestamp))}"
        else -> {
            val dayOfWeek = when (target.get(Calendar.DAY_OF_WEEK)) {
                Calendar.MONDAY -> "Thứ 2"
                Calendar.TUESDAY -> "Thứ 3"
                Calendar.WEDNESDAY -> "Thứ 4"
                Calendar.THURSDAY -> "Thứ 5"
                Calendar.FRIDAY -> "Thứ 6"
                Calendar.SATURDAY -> "Thứ 7"
                else -> "Chủ nhật"
            }
            "$dayOfWeek · ${dateFormat.format(Date(timestamp))}"
        }
    }
}

fun formatShortDate(timestamp: Long): String {
    val dateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.forLanguageTag("vi-VN"))
    return dateFormat.format(Date(timestamp))
}

fun dayKeyFromTimestamp(timestamp: Long): String {
    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    return fmt.format(Date(timestamp))
}

private fun isSameDay(a: Calendar, b: Calendar): Boolean {
    return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
        a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
}

fun iconForKey(key: String): ImageVector = when (key) {
    "food" -> Icons.Rounded.Restaurant
    "coffee" -> Icons.Rounded.LocalCafe
    "transport" -> Icons.Rounded.DirectionsCar
    "shopping" -> Icons.Rounded.ShoppingBag
    "bills" -> Icons.Rounded.ReceiptLong
    "entertainment" -> Icons.Rounded.Movie
    "health" -> Icons.Rounded.LocalHospital
    "education" -> Icons.Rounded.School
    "home" -> Icons.Rounded.Home
    "salary" -> Icons.Rounded.Work
    "bonus" -> Icons.Rounded.CardGiftcard
    "business" -> Icons.Rounded.Storefront
    "other_income" -> Icons.Rounded.AttachMoney
    "savings" -> Icons.Rounded.Savings
    "cash" -> Icons.Rounded.Payments
    "bank" -> Icons.Rounded.AccountBalance
    "ewallet" -> Icons.Rounded.Smartphone
    "card" -> Icons.Rounded.CreditCard
    "wallet" -> Icons.Rounded.AccountBalanceWallet
    else -> Icons.Rounded.Category
}

fun colorFromHexLong(hex: Long): Color = Color(hex)

val availableCategoryIcons = listOf(
    "food", "coffee", "transport", "shopping", "bills",
    "entertainment", "health", "education", "home", "savings",
    "salary", "bonus", "business", "other_income"
)

val availableWalletIcons = listOf("cash", "bank", "ewallet", "card", "savings")

val availablePaletteHex = listOf(
    0xFF0D7A5F,
    0xFF1D68A8,
    0xFFE86A33,
    0xFFD9468F,
    0xFF6B4EFF,
    0xFF0EA5A4,
    0xFFD99416,
    0xFFDC2626
)
