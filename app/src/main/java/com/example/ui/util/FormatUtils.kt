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
import com.example.domain.AppTime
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

fun currentYearMonth(): String = AppTime.yearMonth(System.currentTimeMillis())

fun yearMonthFromTimestamp(timestamp: Long): String = AppTime.yearMonth(timestamp)

fun yearMonthOffset(yearMonth: String, offsetMonths: Int): String = AppTime.addMonths(yearMonth, offsetMonths)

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

/** Days left including today; 0 for past months, the whole month for future ones. */
fun remainingDaysInMonth(yearMonth: String, now: Long = System.currentTimeMillis()): Int {
    val current = AppTime.yearMonth(now)
    val total = AppTime.daysInMonth(yearMonth)
    return when {
        yearMonth == current -> total - AppTime.dayKey(now).takeLast(2).toInt() + 1
        yearMonth < current -> 0
        else -> total
    }
}

fun formatDayHeader(timestamp: Long, now: Long = System.currentTimeMillis()): String {
    val day = AppTime.startOfDay(timestamp)
    val today = AppTime.startOfDay(now)
    val prefix = when (day) {
        today -> "Hôm nay"
        today - AppTime.DAY_MS -> "Hôm qua"
        else -> when (val dayOfWeek = AppTime.calendar(timestamp).get(Calendar.DAY_OF_WEEK)) {
            Calendar.SUNDAY -> "Chủ nhật"
            else -> "Thứ $dayOfWeek" // Calendar.MONDAY = 2 = "Thứ 2"
        }
    }
    return "$prefix · ${formatShortDate(timestamp)}"
}

private fun formatDate(pattern: String, timestamp: Long): String =
    SimpleDateFormat(pattern, Locale.forLanguageTag("vi-VN")).apply { timeZone = AppTime.zone }.format(Date(timestamp))

fun formatShortDate(timestamp: Long): String = formatDate("dd/MM/yyyy", timestamp)

fun formatDateTime(timestamp: Long): String = formatDate("HH:mm · dd/MM/yyyy", timestamp)

fun dayKeyFromTimestamp(timestamp: Long): String = AppTime.dayKey(timestamp)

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

/** The icon chosen for a wallet doubles as its type. */
fun walletTypeLabel(iconKey: String): String = when (iconKey) {
    "cash" -> "Tiền mặt"
    "bank" -> "Ngân hàng"
    "card" -> "Thẻ"
    "ewallet" -> "Ví điện tử"
    "savings" -> "Tiết kiệm"
    else -> "Ví"
}
