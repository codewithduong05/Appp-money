package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.BudgetAlertStatus
import com.example.data.model.CategoryEntity
import com.example.data.model.TransactionEntity
import com.example.data.model.TransactionType
import com.example.data.model.WalletEntity
import com.example.ui.state.BudgetProgress
import com.example.ui.theme.AppTheme
import com.example.ui.util.colorFromHexLong
import com.example.ui.util.formatShortDate
import com.example.ui.util.formatVnd
import com.example.ui.util.formatYearMonthDisplay
import com.example.ui.util.iconForKey

@Composable
fun MonthNavigatorBar(yearMonth: String, onPrevious: () -> Unit, onNext: () -> Unit, modifier: Modifier = Modifier) =
    PeriodNavigatorBar(
        formatYearMonthDisplay(yearMonth), onPrevious, onNext,
        stringResource(R.string.cd_prev_month), stringResource(R.string.cd_next_month), modifier
    )

@Composable
fun PeriodNavigatorBar(
    label: String,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    previousDescription: String,
    nextDescription: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, AppTheme.financeColors.cardBorder)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onPrevious, modifier = Modifier.testTag("month_prev_button")) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, previousDescription, tint = MaterialTheme.colorScheme.onSurface)
            }
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onNext, modifier = Modifier.testTag("month_next_button")) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, nextDescription, tint = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
fun CategoryIconBadge(
    iconKey: String,
    colorHex: Long,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
    cornerRadius: Dp = 14.dp
) {
    val tint = colorFromHexLong(colorHex)
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = iconForKey(iconKey),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun BudgetStatusBadge(
    status: BudgetAlertStatus,
    percent: Int,
    modifier: Modifier = Modifier
) {
    val finance = AppTheme.financeColors
    val (bg, fg, label, icon) = when (status) {
        BudgetAlertStatus.EXCEEDED -> Quad(
            finance.expenseSoft,
            finance.expense,
            "Vượt mức · $percent%",
            Icons.Rounded.Error
        )
        BudgetAlertStatus.WARNING -> Quad(
            finance.warningSoft,
            finance.warning,
            "Sắp vượt · $percent%",
            Icons.Rounded.WarningAmber
        )
        BudgetAlertStatus.SAFE -> Quad(
            finance.safeSoft,
            finance.safe,
            "An toàn · $percent%",
            Icons.Rounded.CheckCircle
        )
    }

    val pulseAlpha = if (status == BudgetAlertStatus.EXCEEDED) {
        val transition = rememberInfiniteTransition(label = "exceeded_pulse")
        val a by transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.55f,
            animationSpec = infiniteRepeatable(
                animation = tween(850, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "alpha"
        )
        a
    } else {
        1f
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = bg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier
                    .size(14.dp)
                    .alpha(pulseAlpha)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
fun BudgetProgressBar(
    ratio: Float,
    thresholdPercent: Int,
    status: BudgetAlertStatus,
    modifier: Modifier = Modifier,
    height: Dp = 10.dp
) {
    val finance = AppTheme.financeColors
    val animatedFill by animateFloatAsState(
        targetValue = ratio.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 500, easing = FastOutSlowInEasing),
        label = "budget_fill"
    )
    val fillColor = when (status) {
        BudgetAlertStatus.EXCEEDED -> finance.expense
        BudgetAlertStatus.WARNING -> finance.warning
        BudgetAlertStatus.SAFE -> finance.safe
    }
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val markerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
    val thresholdFraction = (thresholdPercent.coerceIn(50, 100)) / 100f

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        val r = size.height / 2f
        drawRoundRect(
            color = trackColor,
            size = Size(size.width, size.height),
            cornerRadius = CornerRadius(r, r)
        )
        if (animatedFill > 0f) {
            val fillWidth = (size.width * animatedFill).coerceAtLeast(size.height)
            drawRoundRect(
                color = fillColor,
                size = Size(fillWidth.coerceAtMost(size.width), size.height),
                cornerRadius = CornerRadius(r, r)
            )
        }
        // Dashed threshold tick showing when visual warning activates
        val markerX = size.width * thresholdFraction
        drawLine(
            color = markerColor,
            start = Offset(markerX, 0f),
            end = Offset(markerX, size.height),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f))
        )
    }
}

@Composable
fun BudgetAlertSummaryBanner(
    alertBudgets: List<BudgetProgress>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (alertBudgets.isEmpty()) return
    val finance = AppTheme.financeColors
    val exceeded = alertBudgets.filter { it.isExceeded }
    val warnings = alertBudgets.filter { it.isWarning }
    val hasExceeded = exceeded.isNotEmpty()
    val containerColor = if (hasExceeded) finance.expenseSoft else finance.warningSoft
    val borderColor = if (hasExceeded) finance.expenseBorder else finance.warningBorder
    val accentColor = if (hasExceeded) finance.expense else finance.warning
    val topItem = alertBudgets.first()

    val headline = when {
        exceeded.isNotEmpty() && warnings.isNotEmpty() ->
            "${exceeded.size} danh mục vượt mức · ${warnings.size} sắp vượt"
        exceeded.isNotEmpty() ->
            "${exceeded.size} danh mục đã vượt hạn mức!"
        else ->
            "${warnings.size} danh mục sắp vượt ngân sách"
    }

    val subtitle = if (topItem.isExceeded) {
        "${topItem.category.name}: vượt ${formatVnd(-topItem.remainingAmount)} (${topItem.percent}%)"
    } else {
        "${topItem.category.name}: đã dùng ${topItem.percent}% · còn ${formatVnd(topItem.remainingAmount)}"
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_budget_alert_banner")
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (hasExceeded) Icons.Rounded.Error else Icons.Rounded.WarningAmber,
                    contentDescription = stringResource(R.string.budget_alerts_title),
                    tint = accentColor,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = headline,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(8.dp))
                BudgetProgressBar(
                    ratio = topItem.ratio,
                    thresholdPercent = topItem.budget.alertThresholdPercent,
                    status = topItem.status,
                    height = 6.dp
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun TransactionRow(
    transaction: TransactionEntity,
    category: CategoryEntity?,
    wallet: WalletEntity?,
    toWallet: WalletEntity?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    parentCategory: CategoryEntity? = null,
    showDate: Boolean = false
) {
    val finance = AppTheme.financeColors
    val isTransfer = transaction.type == TransactionType.TRANSFER.name
    val isIncome = transaction.type == TransactionType.INCOME.name

    val title = when {
        isTransfer -> "Chuyển đến ${toWallet?.name ?: "ví khác"}"
        parentCategory != null && category != null -> "${parentCategory.name} · ${category.name}"
        else -> category?.name ?: "Khác"
    }
    val subtitleParts = buildList {
        if (transaction.note.isNotBlank()) add(transaction.note)
        wallet?.name?.let { add(it) }
        if (showDate) add(formatShortDate(transaction.timestamp))
    }
    val subtitle = subtitleParts.joinToString(" · ")

    val amountText = when {
        isTransfer -> formatVnd(transaction.amount)
        isIncome -> formatVnd(transaction.amount, showPlus = true)
        else -> "-${formatVnd(transaction.amount)}"
    }
    val amountColor = when {
        isTransfer -> finance.transfer
        isIncome -> finance.income
        else -> finance.expense
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .testTag("tx_row_${transaction.id}")
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isTransfer) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(finance.transferSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.SwapHoriz,
                    contentDescription = null,
                    tint = finance.transfer,
                    modifier = Modifier.size(22.dp)
                )
            }
        } else {
            CategoryIconBadge(
                iconKey = category?.iconKey ?: "other",
                colorHex = category?.colorHex ?: 0xFF64748B
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = amountText,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = amountColor,
            maxLines = 1
        )
    }
}

@Composable
fun EmptyStateCard(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_empty_budget_1798214517004)
    } else {
        null
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, AppTheme.financeColors.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AsyncImage(
                model = R.drawable.img_empty_budget_1798214517004,
                contentDescription = stringResource(R.string.cd_empty_state),
                placeholder = previewPainter,
                error = previewPainter,
                modifier = Modifier
                    .width(180.dp)
                    .aspectRatio(4f / 3f)
                    .clip(RoundedCornerShape(16.dp)),
                contentScale = ContentScale.Crop
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(16.dp))
                androidx.compose.material3.Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
fun CategoryHierarchyFilterBar(
    categories: List<com.example.data.model.CategoryEntity>,
    typeFilter: String?, // "EXPENSE", "INCOME", or null for all
    selectedParentId: Long?,
    selectedSubcategoryId: Long?,
    onSelectParent: (Long?) -> Unit,
    onSelectSubcategory: (Long?) -> Unit,
    modifier: Modifier = Modifier,
    allLabel: String = "Tất cả danh mục",
    testTagPrefix: String = "cat_filter"
) {
    val parents = androidx.compose.runtime.remember(categories, typeFilter) {
        categories.filter { cat ->
            cat.isParent && (typeFilter == null || cat.type == typeFilter)
        }
    }
    val subCategories = androidx.compose.runtime.remember(categories, selectedParentId) {
        if (selectedParentId == null) emptyList()
        else categories.filter { it.parentId == selectedParentId }
    }
    val selectedParent = androidx.compose.runtime.remember(parents, selectedParentId) {
        parents.firstOrNull { it.id == selectedParentId }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        androidx.compose.foundation.lazy.LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "all_parents") {
                androidx.compose.material3.FilterChip(
                    selected = selectedParentId == null,
                    onClick = { onSelectParent(null) },
                    label = { Text(allLabel) },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.testTag("${testTagPrefix}_all"),
                    colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                )
            }
            items(
                count = parents.size,
                key = { parents[it].id }
            ) { idx ->
                val parent = parents[idx]
                val isSelected = selectedParentId == parent.id
                val tint = colorFromHexLong(parent.colorHex)
                androidx.compose.material3.FilterChip(
                    selected = isSelected,
                    onClick = {
                        onSelectParent(if (isSelected) null else parent.id)
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = iconForKey(parent.iconKey),
                            contentDescription = null,
                            tint = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else tint,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text(parent.name, maxLines = 1) },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.testTag("${testTagPrefix}_parent_${parent.id}"),
                    colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                )
            }
        }

        androidx.compose.animation.AnimatedVisibility(
            visible = subCategories.isNotEmpty() && selectedParent != null
        ) {
            androidx.compose.foundation.lazy.LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item(key = "all_subs") {
                    androidx.compose.material3.FilterChip(
                        selected = selectedSubcategoryId == null,
                        onClick = { onSelectSubcategory(null) },
                        label = {
                            Text(
                                text = "Tất cả ${selectedParent?.name.orEmpty()}",
                                style = MaterialTheme.typography.labelSmall
                            )
                        },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.testTag("${testTagPrefix}_sub_all"),
                        colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    )
                }
                items(
                    count = subCategories.size,
                    key = { subCategories[it].id }
                ) { idx ->
                    val sub = subCategories[idx]
                    val isSubSelected = selectedSubcategoryId == sub.id
                    androidx.compose.material3.FilterChip(
                        selected = isSubSelected,
                        onClick = {
                            onSelectSubcategory(if (isSubSelected) null else sub.id)
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = iconForKey(sub.iconKey),
                                contentDescription = null,
                                tint = if (isSubSelected) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    colorFromHexLong(sub.colorHex)
                                },
                                modifier = Modifier.size(14.dp)
                            )
                        },
                        label = {
                            Text(
                                text = sub.name,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                        },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.testTag("${testTagPrefix}_sub_${sub.id}"),
                        colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    )
                }
            }
        }
    }
}
