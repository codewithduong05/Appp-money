package com.example.ui.components

import androidx.compose.foundation.layout.padding
import kotlin.math.ceil
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import com.example.ui.util.formatVnd
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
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
import com.example.ui.state.FlowPoint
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

/**
 * Income next to expense over time. Tapping a group shows its exact numbers; without a selection the
 * line above the plot explains that. Income is always the left bar, so colour is not the only cue.
 */
@Composable
fun FlowBarChart(points: List<FlowPoint>, description: String, modifier: Modifier = Modifier) {
    val finance = AppTheme.financeColors
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val highlight = MaterialTheme.colorScheme.surfaceVariant
    var selected by remember(points) { mutableStateOf<Int?>(null) }
    val maxVal = max(1L, points.maxOfOrNull { max(it.income, it.expense) } ?: 1L)

    Column(modifier = modifier.fillMaxWidth()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            LegendDot(color = finance.chartIncome, label = "Thu nhập (trái)")
            LegendDot(color = finance.chartExpense, label = "Chi tiêu (phải)")
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = selected?.let { points.getOrNull(it) }
                ?.let { "${it.title}: thu ${formatVnd(it.income)} · chi ${formatVnd(it.expense)}" }
                ?: "Cao nhất ${formatVndCompact(maxVal)} · chạm vào cột để xem số liệu",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (selected == null) FontWeight.Normal else FontWeight.SemiBold,
            color = if (selected == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        )
        Spacer(Modifier.height(10.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .pointerInput(points) {
                    detectTapGestures { tap ->
                        val index = (tap.x / size.width * points.size).toInt().coerceIn(0, points.lastIndex.coerceAtLeast(0))
                        selected = if (selected == index || points.isEmpty()) null else index
                    }
                }
                .semantics {
                    contentDescription = description + points.filter { it.income > 0L || it.expense > 0L }.take(12)
                        .joinToString(". ", prefix = ". ") { "${it.title}: thu ${formatVnd(it.income)}, chi ${formatVnd(it.expense)}" }
                }
        ) {
            if (points.isEmpty()) return@Canvas
            val groupWidth = size.width / points.size
            selected?.let { drawRect(highlight, Offset(groupWidth * it, 0f), Size(groupWidth, size.height)) }
            for (i in 0..2) {
                val y = size.height * i / 2f
                drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
            }
            val gap = (groupWidth * 0.08f).coerceAtMost(2.dp.toPx())
            val barWidth = (groupWidth * 0.36f).coerceAtMost(14.dp.toPx())
            fun bar(value: Long, left: Float, color: Color) {
                if (value <= 0L) return
                val height = (value.toFloat() / maxVal * size.height).coerceAtLeast(1.5.dp.toPx())
                val radius = CornerRadius(minOf(4.dp.toPx(), barWidth / 2f))
                // Rounded only at the data end; the base sits flat on the axis.
                drawPath(
                    Path().apply {
                        addRoundRect(
                            RoundRect(left, size.height - height, left + barWidth, size.height, topLeftCornerRadius = radius, topRightCornerRadius = radius)
                        )
                    },
                    color
                )
            }
            points.forEachIndexed { index, point ->
                val center = groupWidth * index + groupWidth / 2f
                bar(point.income, center - gap / 2f - barWidth, finance.chartIncome)
                bar(point.expense, center + gap / 2f, finance.chartExpense)
            }
        }
        val measurer = rememberTextMeasurer()
        val labelStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
        val labelHeight = with(LocalDensity.current) { (labelStyle.fontSize * 1.6f).toDp() }
        Canvas(Modifier.fillMaxWidth().padding(top = 8.dp).height(labelHeight)) {
            if (points.isEmpty()) return@Canvas
            val labels = points.map { measurer.measure(it.label, labelStyle, maxLines = 1, softWrap = false) }
            val groupWidth = size.width / points.size
            // Show as many labels as fit without touching; the others are found by tapping their bar.
            val needed = labels.maxOf { it.size.width } + 8.dp.toPx()
            val every = ceil(needed / groupWidth).toInt().coerceAtLeast(1)
            for (index in points.indices step every) {
                val width = labels[index].size.width
                val left = (groupWidth * (index + 0.5f) - width / 2f).coerceIn(0f, max(0f, size.width - width))
                drawText(labels[index], topLeft = Offset(left, 0f))
            }
        }
    }
}

/** One hue per wallet would say nothing its name does not already say, so length alone carries the value. */
@Composable
fun ShareBar(label: String, valueText: String, percent: Int, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.width(8.dp))
            Text("$valueText · $percent%", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        }
        LinearProgressIndicator(
            progress = { percent.coerceIn(0, 100) / 100f }, modifier = Modifier.fillMaxWidth(), gapSize = 0.dp, drawStopIndicator = {}
        )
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
