package com.example.ui.components

import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.text.TextAutoSize
import android.app.DatePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.WalletEntity
import com.example.domain.AppTime
import com.example.ui.theme.AppTheme
import com.example.ui.util.formatShortDate
import com.example.ui.util.formatVnd
import com.example.ui.util.iconForKey
import java.util.Calendar

/** The one bottom sheet frame of the app: title, scrolling content, keyboard and navigation insets. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSheet(
    title: String,
    onDismiss: () -> Unit,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        SheetContent(title, subtitle, actions, content)
    }
}

@Composable
fun SheetContent(
    title: String,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() }
                )
                if (subtitle != null) {
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            actions()
        }
        content()
    }
}

/** An amount must never lose digits: on narrow screens or with large fonts it shrinks instead. */
@Composable
fun AmountText(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) = Text(
    text = text, modifier = modifier, style = style, fontWeight = FontWeight.Bold, color = color, maxLines = 1, softWrap = false,
    autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = style.fontSize, stepSize = 0.5.sp)
)

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) = Text(
    text = text,
    style = MaterialTheme.typography.titleSmall,
    fontWeight = FontWeight.SemiBold,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = modifier.semantics { heading() }
)

@Composable
fun OutlinedCard(modifier: Modifier = Modifier, borderColor: Color? = null, content: @Composable ColumnScope.() -> Unit) = Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, borderColor ?: AppTheme.financeColors.cardBorder)
) { Column(Modifier.fillMaxWidth(), content = content) }

@Composable
fun ActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.primary,
    trailing: @Composable () -> Unit = {
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp)) }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        trailing()
    }
}

@Composable
fun StatusBanner(
    message: String, isError: Boolean, modifier: Modifier = Modifier, isWarning: Boolean = false, action: @Composable (() -> Unit)? = null
) {
    val finance = AppTheme.financeColors
    val (accent, background, border) = when {
        isError -> Triple(finance.expense, finance.expenseSoft, finance.expenseBorder)
        isWarning -> Triple(finance.warning, finance.warningSoft, finance.warningBorder)
        else -> Triple(finance.safe, finance.safeSoft, finance.safe.copy(alpha = 0.35f))
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = background,
        border = BorderStroke(1.dp, border),
        modifier = modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                if (isError || isWarning) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
                contentDescription = if (isError) "Lỗi" else if (isWarning) "Lưu ý" else null, tint = accent, modifier = Modifier.size(18.dp)
            )
            Text(
                message, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f)
            )
            action?.invoke()
        }
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = true
) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = { Text(text, modifier = Modifier.verticalScroll(rememberScrollState())) },
    confirmButton = {
        TextButton(onClick = onConfirm, modifier = Modifier.testTag("dialog_confirm")) {
            Text(
                confirmLabel, fontWeight = FontWeight.Bold,
                color = if (destructive) AppTheme.financeColors.expense else MaterialTheme.colorScheme.primary
            )
        }
    },
    dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.testTag("dialog_cancel")) { Text("Hủy") } }
)

/** Digits only; shows the formatted amount below so that zeros are easy to check. */
@Composable
fun AmountField(digits: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier) {
    val amount = digits.toLongOrNull() ?: 0L
    OutlinedTextField(
        value = digits,
        onValueChange = { raw -> onChange(raw.filter(Char::isDigit).take(12)) },
        modifier = modifier.fillMaxWidth(),
        label = { Text(label) },
        supportingText = if (amount > 0L) {
            { Text(formatVnd(amount), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold) }
        } else {
            null
        },
        suffix = { Text("₫", fontWeight = FontWeight.Bold) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        shape = RoundedCornerShape(16.dp),
        colors = appFieldColors()
    )
}

@Composable
fun appFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = AppTheme.financeColors.cardBorder
)

@Composable
fun AppChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true
) = FilterChip(
    selected = selected,
    onClick = onClick,
    enabled = enabled,
    label = { Text(label) },
    leadingIcon = icon?.let { { Icon(it, contentDescription = null, modifier = Modifier.size(16.dp)) } },
    shape = RoundedCornerShape(50),
    modifier = modifier,
    colors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
    )
)

@Composable
fun WalletChips(
    wallets: List<WalletEntity>,
    selectedId: Long?,
    onSelect: (Long?) -> Unit,
    modifier: Modifier = Modifier,
    noneLabel: String? = null
) = LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = modifier) {
    if (noneLabel != null) {
        item(key = "none") { AppChip(noneLabel, selectedId == null, { onSelect(null) }) }
    }
    items(wallets, key = { it.id }) { wallet ->
        AppChip(wallet.name, selectedId == wallet.id, { onSelect(wallet.id) }, icon = iconForKey(wallet.iconKey))
    }
}

@Composable
fun DateChip(label: String, timestamp: Long?, onPick: (Long) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val text = timestamp?.let { "$label: ${formatShortDate(it)}" } ?: label
    AppChip(
        label = text,
        selected = timestamp != null,
        onClick = {
            val current = AppTime.calendar(timestamp ?: System.currentTimeMillis())
            // The dialog only exchanges numbers, so the device's own timezone has no influence.
            DatePickerDialog(
                context,
                { _, year, month, day -> onPick(AppTime.noonOf(year, month + 1, day)) },
                current.get(Calendar.YEAR), current.get(Calendar.MONTH), current.get(Calendar.DAY_OF_MONTH)
            ).show()
        },
        icon = Icons.Rounded.CalendarToday,
        modifier = modifier
    )
}
