package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.BudgetAlertStatus
import com.example.ui.state.CategoryBreakdown
import com.example.ui.state.MonthlyTrendPoint
import com.example.ui.theme.AppTheme
import com.example.ui.util.colorFromHexLong
import com.example.ui.util.formatVndCompact
import kotlin.math.max

@Composable
fun BudgetArcGauge(
    ratio: Float,
    percent: Int,
    status: BudgetAlertStatus,
    modifier: Modifier = Modifier,
    size: Dp = 116.dp
) {
    val finance = AppTheme.financeColors
    val animatedSweep by animateFloatAsState(
        targetValue = ratio.coerceIn(0f, 1f) * 260f,
        animationSpec = tween(700, easing = FastOutSlowInEasing),
        label = "arc_sweep"
    )
    val arcColor = when (status) {
        BudgetAlertStatus.EXCEEDED -> finance.expense
        BudgetAlertStatus.WARNING -> finance.warning
        BudgetAlertStatus.SAFE -> finance.safe
    }
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 11.dp.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
            drawArc(
                color = trackColor,
                startAngle = 140f,
                sweepAngle = 260f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            if (animatedSweep > 0f) {
                drawArc(
                    color = arcColor,
                    startAngle = 140f,
                    sweepAngle = animatedSweep,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$percent%",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = arcColor
            )
            Text(
                text = "đã dùng",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun DonutCategoryChart(
    items: List<CategoryBreakdown>,
    totalAmount: Long,
    centerLabel: String,
    modifier: Modifier = Modifier,
    size: Dp = 186.dp
) {
    val progress by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(700, easing = FastOutSlowInEasing),
        label = "donut_progress"
    )
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 26.dp.toPx()
            val inset = strokeWidth / 2f
            val arcSize = Size(this.size.width - strokeWidth, this.size.height - strokeWidth)

            if (items.isEmpty() || totalAmount <= 0L) {
                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokeWidth)
                )
            } else {
                var startAngle = -90f
                val gapDegrees = if (items.size > 1) 2.5f else 0f
                items.forEach { item ->
                    val rawSweep = (item.share * 360f * progress)
                    val sweep = (rawSweep - gapDegrees).coerceAtLeast(1f)
                    drawArc(
                        color = colorFromHexLong(item.category.colorHex),
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                    )
                    startAngle += rawSweep
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = centerLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = formatVndCompact(totalAmount),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun MonthlyTrendBarChart(
    points: List<MonthlyTrendPoint>,
    modifier: Modifier = Modifier
) {
    val finance = AppTheme.financeColors
    val incomeColor = finance.income
    val expenseColor = finance.expense
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val animFactor by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(650, easing = FastOutSlowInEasing),
        label = "bar_anim"
    )

    val maxVal = max(
        1L,
        points.maxOfOrNull { max(it.income, it.expense) } ?: 1L
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LegendDot(color = incomeColor, label = "Thu nhập")
            LegendDot(color = expenseColor, label = "Chi tiêu")
        }
        Spacer(Modifier.height(14.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
        ) {
            val h = size.height
            val w = size.width
            // Horizontal guide lines
            for (i in 0..2) {
                val y = h * (i / 2f)
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.dp.toPx()
                )
            }
            if (points.isEmpty()) return@Canvas
            val groupWidth = w / points.size
            val barWidth = (groupWidth * 0.24f).coerceAtMost(14.dp.toPx())
            val gap = 4.dp.toPx()

            points.forEachIndexed { index, pt ->
                val centerX = groupWidth * index + groupWidth / 2f
                val incHeight = (pt.income.toFloat() / maxVal.toFloat()) * h * animFactor
                val expHeight = (pt.expense.toFloat() / maxVal.toFloat()) * h * animFactor
                val corner = CornerRadius(4.dp.toPx(), 4.dp.toPx())

                if (incHeight > 0f) {
                    drawRoundRect(
                        color = incomeColor,
                        topLeft = Offset(centerX - barWidth - gap / 2f, h - incHeight),
                        size = Size(barWidth, incHeight),
                        cornerRadius = corner
                    )
                }
                if (expHeight > 0f) {
                    drawRoundRect(
                        color = expenseColor,
                        topLeft = Offset(centerX + gap / 2f, h - expHeight),
                        size = Size(barWidth, expHeight),
                        cornerRadius = corner
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            points.forEach { pt ->
                Text(
                    text = pt.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(
            modifier = Modifier.size(10.dp),
            shape = CircleShape,
            color = color
        ) {}
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
