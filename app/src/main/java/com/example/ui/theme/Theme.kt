package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class FinanceColors(
    val income: Color,
    /** Chart fills: same hues, checked for contrast and for red-green colour blindness on each surface. */
    val chartIncome: Color,
    val chartExpense: Color,
    val incomeSoft: Color,
    val expense: Color,
    val expenseSoft: Color,
    val expenseBorder: Color,
    val warning: Color,
    val warningSoft: Color,
    val warningBorder: Color,
    val safe: Color,
    val safeSoft: Color,
    val transfer: Color,
    val transferSoft: Color,
    val cardBorder: Color,
    val heroStart: Color,
    val heroEnd: Color
)

private val LightFinanceColors = FinanceColors(
    income = IncomeGreen,
    chartIncome = IncomeGreen,
    chartExpense = ExpenseCoral,
    incomeSoft = IncomeGreenSoft,
    expense = ExpenseCoral,
    expenseSoft = ExpenseCoralSoft,
    expenseBorder = BudgetOverBorder,
    warning = BudgetWarningAmber,
    warningSoft = BudgetWarningSoft,
    warningBorder = BudgetWarningBorder,
    safe = EmeraldPrimary,
    safeSoft = EmeraldSoftContainer,
    transfer = TransferBlue,
    transferSoft = TransferBlueSoft,
    cardBorder = LightOutlineVariant,
    heroStart = EmeraldPrimary,
    heroEnd = EmeraldPrimaryDark
)

private val DarkFinanceColors = FinanceColors(
    income = IncomeGreenDark,
    chartIncome = ChartIncomeDark,
    chartExpense = ChartExpenseDark,
    incomeSoft = IncomeGreenSoftDark,
    expense = ExpenseCoralDark,
    expenseSoft = ExpenseCoralSoftDark,
    expenseBorder = BudgetOverBorderDark,
    warning = BudgetWarningDark,
    warningSoft = BudgetWarningSoftDark,
    warningBorder = BudgetWarningBorderDark,
    safe = EmeraldLight,
    safeSoft = Color(0xFF123B2F),
    transfer = TransferBlueDark,
    transferSoft = TransferBlueSoftDark,
    cardBorder = DarkOutlineVariant,
    heroStart = Color(0xFF0E6852),
    heroEnd = Color(0xFF063B2E)
)

val LocalFinanceColors = staticCompositionLocalOf { LightFinanceColors }

private val LightColorScheme = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color.White,
    primaryContainer = EmeraldSoftContainer,
    onPrimaryContainer = EmeraldOnSoftContainer,
    secondary = MintSecondary,
    onSecondary = Color.White,
    secondaryContainer = MintSecondaryContainer,
    onSecondaryContainer = MintOnSecondaryContainer,
    tertiary = GoldTertiary,
    onTertiary = Color.White,
    tertiaryContainer = GoldContainer,
    onTertiaryContainer = GoldOnContainer,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    // Without these, dialogs, menus and date pickers fall back to Material's default lavender.
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightSurface,
    surfaceContainer = LightSurface,
    surfaceContainerHigh = LightSurface,
    surfaceContainerHighest = LightSurfaceVariant,
    surfaceTint = EmeraldPrimary,
    inverseSurface = LightOnSurface,
    inverseOnSurface = LightSurface,
    inversePrimary = EmeraldLight,
    outlineVariant = LightOutlineVariant,
    error = ExpenseCoral,
    onError = Color.White,
    errorContainer = ExpenseCoralSoft,
    onErrorContainer = Color(0xFF7A1414)
)

private val DarkColorScheme = darkColorScheme(
    primary = EmeraldLight,
    onPrimary = Color(0xFF003829),
    primaryContainer = Color(0xFF0B513E),
    onPrimaryContainer = Color(0xFF9DF7D6),
    secondary = Color(0xFFB3CCC2),
    onSecondary = Color(0xFF1F352E),
    secondaryContainer = Color(0xFF283D35),
    onSecondaryContainer = Color(0xFFCFE6DC),
    tertiary = Color(0xFFF6C453),
    onTertiary = Color(0xFF422C00),
    tertiaryContainer = Color(0xFF5D4000),
    onTertiaryContainer = Color(0xFFFFDF9B),
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    surfaceContainerLowest = DarkBackground,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurface,
    surfaceContainerHigh = DarkSurface,
    surfaceContainerHighest = DarkSurfaceVariant,
    surfaceTint = EmeraldLight,
    inverseSurface = DarkOnSurface,
    inverseOnSurface = DarkSurface,
    inversePrimary = EmeraldPrimary,
    outlineVariant = DarkOutlineVariant,
    error = ExpenseCoralDark,
    onError = Color(0xFF540D0D),
    errorContainer = ExpenseCoralSoftDark,
    onErrorContainer = Color(0xFFFFCACA)
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

object AppTheme {
    val financeColors: FinanceColors
        @Composable
        get() = LocalFinanceColors.current
}

@Composable
fun SoThuChiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val financeColors = if (darkTheme) DarkFinanceColors else LightFinanceColors

    CompositionLocalProvider(LocalFinanceColors provides financeColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
