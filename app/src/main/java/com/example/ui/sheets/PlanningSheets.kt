package com.example.ui.sheets

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.CategoryEntity
import com.example.data.model.RecurrenceUnit
import com.example.data.model.RecurringRuleEntity
import com.example.data.model.SavingsGoalEntity
import com.example.data.model.TransactionType
import com.example.data.model.TxTemplateEntity
import com.example.data.model.WalletEntity
import com.example.domain.AppTime
import com.example.domain.GoalProgress
import com.example.domain.Recurrence
import com.example.ui.components.AmountField
import com.example.ui.components.AppChip
import com.example.ui.components.AppSheet
import com.example.ui.components.ConfirmDialog
import com.example.ui.components.DateChip
import com.example.ui.components.OutlinedCard
import com.example.ui.components.SectionTitle
import com.example.ui.components.WalletChips
import com.example.ui.components.appFieldColors
import com.example.ui.state.categoryDisplayPath
import com.example.ui.theme.AppTheme
import com.example.ui.util.formatShortDate
import com.example.ui.util.formatVnd
import com.example.ui.util.iconForKey

private fun describeRepeat(unit: RecurrenceUnit, interval: Int) =
    if (interval == 1) "Hằng ${unit.label}" else "Mỗi $interval ${unit.label}"

@Composable
private fun PrimaryButton(label: String, enabled: Boolean, tag: String, onClick: () -> Unit) = Button(
    onClick = onClick, enabled = enabled,
    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag(tag), shape = RoundedCornerShape(16.dp)
) { Text(label, fontWeight = FontWeight.Bold) }

@Composable
private fun DeleteButton(description: String, title: String, text: String, onDelete: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    IconButton(onClick = { confirm = true }) {
        Icon(Icons.Rounded.DeleteOutline, description, tint = AppTheme.financeColors.expense)
    }
    if (confirm) ConfirmDialog(title, text, "Xóa", { confirm = false; onDelete() }, { confirm = false })
}

// region Recurring

@Composable
fun RecurringSheet(
    rules: List<RecurringRuleEntity>,
    categories: Map<Long, CategoryEntity>,
    wallets: Map<Long, WalletEntity>,
    onAdd: () -> Unit,
    onEdit: (RecurringRuleEntity) -> Unit,
    onDismiss: () -> Unit
) = AppSheet(
    title = "Giao dịch định kỳ", onDismiss = onDismiss,
    subtitle = "Đến hạn, ứng dụng tự ghi một giao dịch thật. Mỗi kỳ chỉ ghi một lần."
) {
    if (rules.isEmpty()) Text("Chưa có giao dịch định kỳ nào.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    else OutlinedCard {
        rules.forEachIndexed { index, rule ->
            if (index > 0) HorizontalDivider(color = AppTheme.financeColors.cardBorder)
            val isTransfer = rule.type == TransactionType.TRANSFER.name
            val name = rule.note.ifBlank {
                if (isTransfer) "Chuyển đến ${wallets[rule.toWalletId]?.name.orEmpty()}" else categoryDisplayPath(categories[rule.categoryId], categories)
            }
            Row(
                Modifier.fillMaxWidth().clickable { onEdit(rule) }.heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    val next = if (rule.isActive) "kế tiếp ${formatShortDate(rule.nextDueAt)}" else "đã dừng"
                    Text(
                        "${describeRepeat(RecurrenceUnit.valueOf(rule.unit), rule.interval)} · $next · ${wallets[rule.walletId]?.name.orEmpty()}",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(formatVnd(rule.amount), fontWeight = FontWeight.Bold, color = colorOf(rule.type))
            }
        }
    }
    PrimaryButton("Thêm giao dịch định kỳ", wallets.isNotEmpty(), "recurring_add", onAdd)
}

@Composable
internal fun colorOf(type: String) = when (type) {
    TransactionType.INCOME.name -> AppTheme.financeColors.income
    TransactionType.EXPENSE.name -> AppTheme.financeColors.expense
    else -> AppTheme.financeColors.transfer
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecurringEditorSheet(
    editing: RecurringRuleEntity?,
    wallets: List<WalletEntity>,
    categories: List<CategoryEntity>,
    onSave: (RecurringRuleEntity) -> Unit,
    onDelete: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    var type by remember { mutableStateOf(editing?.let { TransactionType.valueOf(it.type) } ?: TransactionType.EXPENSE) }
    var digits by remember { mutableStateOf(editing?.amount?.toString().orEmpty()) }
    var walletId by remember { mutableStateOf(editing?.walletId ?: wallets.firstOrNull()?.id) }
    var toWalletId by remember { mutableStateOf(editing?.toWalletId ?: wallets.getOrNull(1)?.id) }
    var categoryId by remember { mutableStateOf(editing?.categoryId) }
    var note by remember { mutableStateOf(editing?.note.orEmpty()) }
    var unit by remember { mutableStateOf(editing?.let { RecurrenceUnit.valueOf(it.unit) } ?: RecurrenceUnit.MONTH) }
    var interval by remember { mutableStateOf((editing?.interval ?: 1).toString()) }
    val today = remember { AppTime.startOfDay(System.currentTimeMillis()) + AppTime.DAY_MS / 2 }
    var startAt by remember { mutableStateOf(editing?.startAt ?: today) }
    var endAt by remember { mutableStateOf(editing?.endAt) }
    var active by remember { mutableStateOf(editing?.isActive ?: true) }

    val amount = digits.toLongOrNull() ?: 0L
    val every = interval.toIntOrNull() ?: 0
    val isTransfer = type == TransactionType.TRANSFER
    val valid = amount > 0L && every in 1..365 && walletId != null &&
        if (isTransfer) toWalletId != null && toWalletId != walletId else categoryId != null

    AppSheet(
        title = if (editing == null) "Thêm định kỳ" else "Sửa định kỳ", onDismiss = onDismiss,
        actions = {
            if (editing != null) {
                DeleteButton("Xóa giao dịch định kỳ", "Xóa giao dịch định kỳ?", "Các giao dịch đã ghi trước đó vẫn được giữ.") {
                    onDelete(editing.id); onDismiss()
                }
            }
        }
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TransactionType.entries.forEach { entry ->
                AppChip(entry.label, type == entry, { if (type != entry) { type = entry; categoryId = null } })
            }
        }
        AmountField(digits, { digits = it }, "Số tiền mỗi kỳ (VND)", Modifier.testTag("recurring_amount"))
        if (!isTransfer) {
            SectionTitle("Danh mục")
            CategoryPicker(categories.filter { it.type == type.name }, categoryId) { categoryId = it }
        }
        SectionTitle(if (isTransfer) "Từ ví" else "Ví")
        WalletChips(wallets, walletId, { walletId = it })
        if (isTransfer) {
            SectionTitle("Đến ví")
            WalletChips(wallets.filter { it.id != walletId }, toWalletId, { toWalletId = it })
        }
        SectionTitle("Lặp lại")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RecurrenceUnit.entries.forEach { AppChip("Theo ${it.label}", unit == it, { unit = it }) }
        }
        OutlinedTextField(
            value = interval, onValueChange = { raw -> interval = raw.filter(Char::isDigit).take(3) },
            label = { Text("Cách nhau (số ${unit.label})") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), shape = RoundedCornerShape(16.dp), colors = appFieldColors()
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DateChip("Bắt đầu", startAt, { startAt = it })
            DateChip("Kết thúc", endAt, { endAt = it })
            if (endAt != null) TextButton(onClick = { endAt = null }) { Text("Bỏ ngày kết thúc") }
        }
        OutlinedTextField(
            value = note, onValueChange = { note = it }, label = { Text("Ghi chú") }, singleLine = true,
            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = appFieldColors()
        )
        SwitchRow("Đang hoạt động", "Tắt để tạm dừng mà không xóa", active, { active = it }, "recurring_active")
        if (startAt < today) {
            Text(
                if (editing == null) "Ngày bắt đầu ở quá khứ: các kỳ đã qua sẽ được ghi ngay khi lưu." else "Các kỳ đã ghi sẽ không bị ghi lại.",
                style = MaterialTheme.typography.bodySmall, color = AppTheme.financeColors.warning
            )
        }
        PrimaryButton("Lưu", valid, "recurring_save") {
            val draft = RecurringRuleEntity(
                id = editing?.id ?: 0L, type = type.name, walletId = walletId!!, toWalletId = toWalletId.takeIf { isTransfer },
                categoryId = categoryId.takeIf { !isTransfer }, amount = amount, note = note.trim(), unit = unit.name,
                interval = every, startAt = startAt, nextDueAt = startAt, endAt = endAt, isActive = active
            )
            onSave(draft.copy(nextDueAt = Recurrence.firstDueAfterEdit(draft, editing, System.currentTimeMillis())))
            onDismiss()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryPicker(categories: List<CategoryEntity>, selectedId: Long?, onSelect: (Long) -> Unit) {
    val selected = categories.firstOrNull { it.id == selectedId }
    val parentId = selected?.parentId ?: selected?.id
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        categories.filter { it.isParent }.forEach {
            AppChip(it.name, parentId == it.id, { onSelect(it.id) }, icon = iconForKey(it.iconKey))
        }
    }
    val children = categories.filter { it.parentId != null && it.parentId == parentId }
    if (children.isNotEmpty()) {
        SectionTitle("Danh mục con (tùy chọn)")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            children.forEach { AppChip(it.name, selectedId == it.id, { onSelect(if (selectedId == it.id) parentId!! else it.id) }) }
        }
    }
}

// endregion
// region Goals

@Composable
fun GoalsSheet(
    goals: List<SavingsGoalEntity>,
    wallets: Map<Long, WalletEntity>,
    onAdd: () -> Unit,
    onEdit: (SavingsGoalEntity) -> Unit,
    onDismiss: () -> Unit
) = AppSheet(title = "Mục tiêu tiết kiệm", onDismiss = onDismiss) {
    if (goals.isEmpty()) Text("Đặt mục tiêu đầu tiên, ví dụ quỹ dự phòng hoặc chuyến đi.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    goals.forEach { goal -> OutlinedCard { GoalRow(goal, wallets, onClick = { onEdit(goal) }) } }
    PrimaryButton("Thêm mục tiêu", true, "goal_add", onAdd)
}

@Composable
fun GoalRow(goal: SavingsGoalEntity, wallets: Map<Long, WalletEntity>, hideAmounts: Boolean = false, onClick: () -> Unit) {
    val progress = GoalProgress.of(goal, goal.walletId?.let { wallets[it]?.balance }, System.currentTimeMillis())
    fun money(value: Long) = if (hideAmounts) "•••••" else formatVnd(value)
    Column(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(goal.name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(8.dp))
            Text("${progress.percent}%", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        }
        LinearProgressIndicator(progress = { progress.percent.coerceAtMost(100) / 100f }, modifier = Modifier.fillMaxWidth())
        Text("${money(progress.saved)} / ${money(goal.targetAmount)}", style = MaterialTheme.typography.bodySmall)
        val detail = when {
            progress.remaining == 0L -> "Đã đạt mục tiêu"
            progress.isOverdue -> "Quá hạn ${formatShortDate(goal.deadline!!)} · còn thiếu ${money(progress.remaining)}"
            progress.perMonth != null -> "Cần để dành ${money(progress.perMonth)}/tháng đến ${formatShortDate(goal.deadline!!)}"
            else -> "Còn thiếu ${money(progress.remaining)}"
        }
        val source = goal.walletId?.let { wallets[it]?.name }?.let { " · theo số dư ví $it" }.orEmpty()
        Text(detail + source, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun GoalEditorSheet(
    editing: SavingsGoalEntity?,
    wallets: List<WalletEntity>,
    onSave: (SavingsGoalEntity) -> Unit,
    onDelete: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(editing?.name.orEmpty()) }
    var target by remember { mutableStateOf(editing?.targetAmount?.toString().orEmpty()) }
    var saved by remember { mutableStateOf(editing?.savedAmount?.takeIf { it > 0L }?.toString().orEmpty()) }
    var walletId by remember { mutableStateOf(editing?.walletId) }
    var deadline by remember { mutableStateOf(editing?.deadline) }
    AppSheet(
        title = if (editing == null) "Thêm mục tiêu" else "Sửa mục tiêu", onDismiss = onDismiss,
        actions = {
            if (editing != null) DeleteButton("Xóa mục tiêu", "Xóa mục tiêu này?", "Ví và giao dịch không bị ảnh hưởng.") { onDelete(editing.id); onDismiss() }
        }
    ) {
        OutlinedTextField(
            value = name, onValueChange = { name = it.take(60) }, label = { Text("Tên mục tiêu") }, singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("goal_name"), shape = RoundedCornerShape(16.dp), colors = appFieldColors()
        )
        AmountField(target, { target = it }, "Số tiền cần đạt", Modifier.testTag("goal_target"))
        SectionTitle("Theo dõi số tiền đã có bằng")
        WalletChips(wallets, walletId, { walletId = it }, noneLabel = "Tự nhập")
        if (walletId == null) AmountField(saved, { saved = it }, "Đã tiết kiệm được")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DateChip("Hạn", deadline, { deadline = it })
            if (deadline != null) TextButton(onClick = { deadline = null }) { Text("Bỏ hạn") }
        }
        PrimaryButton("Lưu", name.isNotBlank() && (target.toLongOrNull() ?: 0L) > 0L, "goal_save") {
            onSave(
                SavingsGoalEntity(
                    id = editing?.id ?: 0L, name = name.trim(), targetAmount = target.toLong(), savedAmount = saved.toLongOrNull() ?: 0L,
                    startAt = editing?.startAt ?: System.currentTimeMillis(), deadline = deadline, walletId = walletId, note = editing?.note.orEmpty()
                )
            )
            onDismiss()
        }
    }
}

// endregion

@Composable
fun TemplatesSheet(templates: List<TxTemplateEntity>, onDelete: (Long) -> Unit, onDismiss: () -> Unit) = AppSheet(
    title = "Mẫu giao dịch", onDismiss = onDismiss,
    subtitle = "Mở một giao dịch và chọn \"Lưu mẫu\" để thêm. Mẫu xuất hiện đầu màn hình nhập."
) {
    if (templates.isEmpty()) Text("Chưa có mẫu nào.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    else OutlinedCard {
        templates.forEachIndexed { index, template ->
            if (index > 0) HorizontalDivider(color = AppTheme.financeColors.cardBorder)
            Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(template.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(formatVnd(template.amount), style = MaterialTheme.typography.bodySmall, color = colorOf(template.type))
                }
                DeleteButton("Xóa mẫu ${template.name}", "Xóa mẫu ${template.name}?", "Các giao dịch đã ghi không bị ảnh hưởng.") { onDelete(template.id) }
            }
        }
    }
}
