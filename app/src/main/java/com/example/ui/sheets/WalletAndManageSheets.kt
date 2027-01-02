package com.example.ui.sheets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.CategoryEntity
import com.example.data.model.CategoryType
import com.example.data.model.WalletEntity
import com.example.ui.components.CategoryIconBadge
import com.example.ui.components.ConfirmDialog
import com.example.ui.theme.AppTheme
import com.example.ui.util.availableCategoryIcons
import com.example.ui.util.availablePaletteHex
import com.example.ui.util.availableWalletIcons
import com.example.ui.util.colorFromHexLong
import com.example.ui.util.formatVnd
import com.example.ui.util.iconForKey
import com.example.ui.util.walletTypeLabel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalletSelectorSheet(
    wallets: List<WalletEntity>,
    selectedWalletId: Long?,
    totalBalance: Long,
    onSelectWallet: (Long?) -> Unit,
    onAddWallet: () -> Unit,
    onEditWallet: (WalletEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val finance = AppTheme.financeColors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Chọn ví hiển thị",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, finance.cardBorder)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // All wallets option
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectWallet(null)
                                onDismiss()
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccountBalanceWallet,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Tất cả ví",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = formatVnd(totalBalance),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (selectedWalletId == null) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Đang chọn",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    wallets.forEach { wallet ->
                        HorizontalDivider(color = finance.cardBorder)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectWallet(wallet.id)
                                    onDismiss()
                                }
                                .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CategoryIconBadge(
                                iconKey = wallet.iconKey,
                                colorHex = wallet.colorHex,
                                size = 42.dp,
                                iconSize = 20.dp,
                                cornerRadius = 12.dp
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = wallet.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = formatVnd(wallet.balance),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (selectedWalletId == wallet.id) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Đang chọn",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = {
                                    onDismiss()
                                    onEditWallet(wallet)
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "Sửa ví ${wallet.name}",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            Button(
                onClick = {
                    onDismiss()
                    onAddWallet()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("wallet_sheet_add_button"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Thêm ví mới")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalletEditorSheet(
    editingWallet: WalletEntity?,
    canDelete: Boolean,
    /** The wallet to store, and the wallet as it was when this form opened. */
    onSave: (WalletEntity, WalletEntity?) -> Unit,
    onDelete: ((WalletEntity) -> Unit)?,
    onDismiss: () -> Unit
) {
    val finance = AppTheme.financeColors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf(editingWallet?.name.orEmpty()) }
    var balanceDigits by remember { mutableStateOf(editingWallet?.balance?.toString() ?: "0") }
    var iconKey by remember { mutableStateOf(editingWallet?.iconKey ?: "cash") }
    var isDefault by remember { mutableStateOf(editingWallet?.isDefault ?: false) }
    var confirmDelete by remember { mutableStateOf(false) }
    if (confirmDelete && editingWallet != null && onDelete != null) {
        ConfirmDialog(
            title = "Xóa ví ${editingWallet.name}?",
            text = "Mọi giao dịch, giao dịch định kỳ và mẫu dùng ví này sẽ bị xóa và không hoàn tác được. " +
                "Số dư các ví khác không đổi, kể cả tiền đã chuyển qua lại.",
            confirmLabel = "Xóa ví",
            onConfirm = { confirmDelete = false; onDelete(editingWallet); onDismiss() },
            onDismiss = { confirmDelete = false }
        )
    }
    var colorHex by remember { mutableLongStateOf(editingWallet?.colorHex ?: availablePaletteHex.first()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (editingWallet == null) "Thêm ví mới" else "Chỉnh sửa ví",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                if (editingWallet != null && canDelete && onDelete != null) {
                    IconButton(onClick = { confirmDelete = true }, modifier = Modifier.testTag("wallet_delete")) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Xóa ví",
                            tint = finance.expense
                        )
                    }
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("wallet_name_input"),
                label = { Text("Tên ví") },
                placeholder = { Text("Ví dụ: Techcombank, Tiền tiết kiệm...") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = finance.cardBorder
                )
            )

            OutlinedTextField(
                value = balanceDigits,
                onValueChange = { raw ->
                    val cleaned = raw.filterIndexed { idx, ch -> ch.isDigit() || (idx == 0 && ch == '-') }
                    balanceDigits = cleaned.take(13)
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Số dư hiện tại (VND)") },
                suffix = { Text("₫", fontWeight = FontWeight.Bold) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(16.dp)
            )

            if (editingWallet != null && balanceDigits.toLongOrNull() != editingWallet.balance) {
                Text(
                    "Sửa số dư sẽ điều chỉnh số dư ban đầu của ví, không tạo giao dịch và không tính vào thu chi.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            SwitchRow("Ví mặc định", "Hiển thị đầu danh sách", isDefault, { isDefault = it }, "wallet_default")

            Text("Biểu tượng", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                availableWalletIcons.forEach { key ->
                    val selected = iconKey == key
                    Surface(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { iconKey = key },
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) colorFromHexLong(colorHex).copy(alpha = 0.2f)
                        else MaterialTheme.colorScheme.surfaceVariant,
                        border = if (selected) BorderStroke(1.5.dp, colorFromHexLong(colorHex)) else null
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = iconForKey(key),
                                contentDescription = walletTypeLabel(key),
                                tint = if (selected) colorFromHexLong(colorHex)
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Text("Màu sắc", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                availablePaletteHex.take(6).forEach { hex ->
                    val selected = colorHex == hex
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(colorFromHexLong(hex))
                            .clickable { colorHex = hex },
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            Button(
                onClick = {
                    val balance = balanceDigits.toLongOrNull() ?: 0L
                    onSave(
                        (editingWallet ?: WalletEntity(
                            name = name.trim(),
                            balance = balance,
                            iconKey = iconKey,
                            colorHex = colorHex
                        )).copy(
                            name = name.trim(),
                            balance = balance,
                            iconKey = iconKey,
                            colorHex = colorHex,
                            isDefault = isDefault
                        ),
                        editingWallet
                    )
                    onDismiss()
                },
                enabled = name.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("wallet_save_button"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text(if (editingWallet == null) "Tạo ví" else "Lưu thay đổi")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ManageCategoriesSheet(
    categories: List<CategoryEntity>,
    onAddCategory: (name: String, type: CategoryType, iconKey: String, colorHex: Long, parentId: Long?) -> Unit,
    onUpdateCategory: (category: CategoryEntity, applyColorToChildren: Boolean) -> Unit,
    onDeleteCategory: (CategoryEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val finance = AppTheme.financeColors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scrollState = rememberScrollState()

    var editingCategory by remember { mutableStateOf<CategoryEntity?>(null) }
    var categoryPendingDelete by remember { mutableStateOf<CategoryEntity?>(null) }

    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(CategoryType.EXPENSE) }
    var isSubcategory by remember { mutableStateOf(false) }
    var selectedParentId by remember { mutableStateOf<Long?>(null) }
    var iconKey by remember { mutableStateOf("shopping") }
    var colorHex by remember { mutableLongStateOf(availablePaletteHex[2]) }
    var applyColorToChildren by remember { mutableStateOf(false) }
    var expandedParentIds by remember { mutableStateOf(setOf<Long>()) }

    val parentsOfType = remember(categories, type) {
        categories.filter { it.type == type.name && it.isParent }
    }
    val childrenByParent = remember(categories) {
        categories.filter { !it.isParent }.groupBy { it.parentId!! }
    }

    val effectiveParentId = if (isSubcategory) {
        selectedParentId?.takeIf { id ->
            parentsOfType.any { it.id == id && it.id != editingCategory?.id }
        } ?: parentsOfType.firstOrNull { it.id != editingCategory?.id }?.id
    } else {
        null
    }

    fun startEditing(cat: CategoryEntity) {
        editingCategory = cat
        name = cat.name
        type = if (cat.type == CategoryType.INCOME.name) CategoryType.INCOME else CategoryType.EXPENSE
        isSubcategory = !cat.isParent
        selectedParentId = cat.parentId
        iconKey = cat.iconKey
        colorHex = cat.colorHex
        applyColorToChildren = false
    }

    fun resetForm() {
        editingCategory = null
        name = ""
        applyColorToChildren = false
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (editingCategory != null) {
                        if (editingCategory!!.isParent) "Sửa danh mục cha" else "Sửa danh mục con"
                    } else {
                        "Quản lý danh mục cha & con"
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (editingCategory != null) {
                    androidx.compose.material3.TextButton(
                        onClick = { resetForm() },
                        modifier = Modifier.testTag("cat_mgr_cancel_edit_button")
                    ) {
                        Text("Hủy sửa")
                    }
                }
            }

            // Highlighted banner when actively editing a parent or subcategory
            editingCategory?.let { target ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CategoryIconBadge(
                            iconKey = iconKey,
                            colorHex = colorHex,
                            size = 34.dp,
                            iconSize = 17.dp,
                            cornerRadius = 10.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Đang chỉnh sửa: ${target.name}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = if (target.isParent) {
                                    "Thay đổi tên, biểu tượng hoặc màu sắc áp dụng ngay cho toàn bộ giao dịch."
                                } else {
                                    "Có thể đổi tên, biểu tượng, màu hoặc chuyển sang danh mục cha khác."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }

            // Type toggle (locked during edit so parent/child budgets stay consistent)
            if (editingCategory == null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = type == CategoryType.EXPENSE,
                        onClick = {
                            type = CategoryType.EXPENSE
                            selectedParentId = null
                        },
                        label = { Text("Chi tiêu") },
                        modifier = Modifier.testTag("cat_mgr_type_expense")
                    )
                    FilterChip(
                        selected = type == CategoryType.INCOME,
                        onClick = {
                            type = CategoryType.INCOME
                            selectedParentId = null
                        },
                        label = { Text("Thu nhập") },
                        modifier = Modifier.testTag("cat_mgr_type_income")
                    )
                }

                // Hierarchy level toggle: Danh mục cha vs Danh mục con
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !isSubcategory,
                        onClick = { isSubcategory = false },
                        label = { Text("Danh mục cha") },
                        modifier = Modifier.testTag("cat_mgr_level_parent")
                    )
                    FilterChip(
                        selected = isSubcategory,
                        onClick = {
                            isSubcategory = true
                            if (selectedParentId == null) {
                                selectedParentId = parentsOfType.firstOrNull()?.id
                            }
                        },
                        label = { Text("Danh mục con") },
                        modifier = Modifier.testTag("cat_mgr_level_child")
                    )
                }
            }

            // Parent selector when creating or editing a subcategory
            if (isSubcategory && parentsOfType.isNotEmpty()) {
                Text(
                    text = "Thuộc danh mục cha",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    parentsOfType
                        .filter { it.id != editingCategory?.id }
                        .forEach { parent ->
                            val isSel = effectiveParentId == parent.id
                            FilterChip(
                                selected = isSel,
                                onClick = {
                                    selectedParentId = parent.id
                                    if (editingCategory == null) {
                                        colorHex = parent.colorHex
                                    }
                                },
                                label = { Text(parent.name) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = iconForKey(parent.iconKey),
                                        contentDescription = null,
                                        tint = colorFromHexLong(parent.colorHex),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            )
                        }
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cat_mgr_name_input"),
                label = { Text(if (isSubcategory) "Tên danh mục con" else "Tên danh mục cha") },
                placeholder = { Text(if (isSubcategory) "Ví dụ: Gửi xe, Trà sữa..." else "Ví dụ: Du lịch, Thú cưng...") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp)
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                availableCategoryIcons.forEach { key ->
                    val selected = iconKey == key
                    Surface(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { iconKey = key },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) colorFromHexLong(colorHex).copy(alpha = 0.2f)
                        else MaterialTheme.colorScheme.surfaceVariant,
                        border = if (selected) BorderStroke(1.5.dp, colorFromHexLong(colorHex)) else null
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = iconForKey(key),
                                contentDescription = key,
                                tint = if (selected) colorFromHexLong(colorHex)
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                availablePaletteHex.forEach { hex ->
                    val selected = colorHex == hex
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(colorFromHexLong(hex))
                            .clickable { colorHex = hex },
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Icon(Icons.Rounded.Check, contentDescription = "Màu đang chọn", tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            // Optional switch when editing a parent that has children
            val editingTarget = editingCategory
            val editingChildCount = editingTarget?.let { childrenByParent[it.id]?.size ?: 0 } ?: 0
            if (editingTarget != null && editingTarget.isParent && editingChildCount > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Đồng bộ màu này cho $editingChildCount danh mục con",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    androidx.compose.material3.Switch(
                        checked = applyColorToChildren,
                        onCheckedChange = { applyColorToChildren = it }
                    )
                }
            }

            Button(
                onClick = {
                    val current = editingCategory
                    if (current != null) {
                        val updated = current.copy(
                            name = name.trim(),
                            iconKey = iconKey,
                            colorHex = colorHex,
                            parentId = if (current.isParent) null else effectiveParentId
                        )
                        onUpdateCategory(updated, applyColorToChildren)
                        resetForm()
                    } else {
                        onAddCategory(name, type, iconKey, colorHex, effectiveParentId)
                        effectiveParentId?.let { expandedParentIds = expandedParentIds + it }
                        name = ""
                    }
                },
                enabled = name.isNotBlank() && (!isSubcategory || effectiveParentId != null),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("cat_mgr_add_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(
                    text = if (editingCategory != null) {
                        "Lưu thay đổi danh mục"
                    } else if (isSubcategory) {
                        "Thêm danh mục con"
                    } else {
                        "Thêm danh mục cha"
                    },
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(Modifier.height(6.dp))
            Text(
                text = "Cấu trúc danh mục (${parentsOfType.size} cha · chạm biểu tượng bút để sửa)",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, finance.cardBorder)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    parentsOfType.forEachIndexed { idx, parent ->
                        val children = childrenByParent[parent.id].orEmpty()
                        val expanded = parent.id in expandedParentIds
                        val isEditingThisParent = editingCategory?.id == parent.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    if (isEditingThisParent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                                    else Color.Transparent
                                )
                                .clickable {
                                    expandedParentIds = if (expanded) {
                                        expandedParentIds - parent.id
                                    } else {
                                        expandedParentIds + parent.id
                                    }
                                }
                                .padding(start = 12.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CategoryIconBadge(
                                iconKey = parent.iconKey,
                                colorHex = parent.colorHex,
                                size = 38.dp,
                                iconSize = 18.dp,
                                cornerRadius = 11.dp
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = parent.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (children.isEmpty()) "Chưa có danh mục con"
                                    else "${children.size} danh mục con · chạm để ${if (expanded) "thu gọn" else "mở"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { startEditing(parent) },
                                modifier = Modifier.testTag("cat_edit_parent_${parent.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "Sửa danh mục cha ${parent.name}",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    editingCategory = null
                                    name = ""
                                    isSubcategory = true
                                    selectedParentId = parent.id
                                    colorHex = parent.colorHex
                                    expandedParentIds = expandedParentIds + parent.id
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "Thêm danh mục con cho ${parent.name}",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = { categoryPendingDelete = parent },
                                modifier = Modifier.testTag("cat_delete_parent_${parent.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Xóa ${parent.name}",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }

                        if (expanded && children.isNotEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                                    .padding(start = 28.dp, end = 2.dp, top = 4.dp, bottom = 6.dp)
                            ) {
                                children.forEach { child ->
                                    val isEditingThisChild = editingCategory?.id == child.id
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(
                                                if (isEditingThisChild) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                                                else Color.Transparent
                                            )
                                            .clickable { startEditing(child) }
                                            .padding(vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(10.dp)
                                                .height(1.5.dp)
                                                .background(MaterialTheme.colorScheme.outline)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        CategoryIconBadge(
                                            iconKey = child.iconKey,
                                            colorHex = child.colorHex,
                                            size = 30.dp,
                                            iconSize = 15.dp,
                                            cornerRadius = 9.dp
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = child.name,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(
                                            onClick = { startEditing(child) },
                                            modifier = Modifier.testTag("cat_edit_child_${child.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Edit,
                                                contentDescription = "Sửa ${child.name}",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        IconButton(onClick = { categoryPendingDelete = child }) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = "Xóa ${child.name}",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (idx < parentsOfType.lastIndex) {
                            HorizontalDivider(color = finance.cardBorder)
                        }
                    }
                }
            }
        }
    }

    categoryPendingDelete?.let { pending ->
        val childCount = if (pending.isParent) childrenByParent[pending.id]?.size ?: 0 else 0
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { categoryPendingDelete = null },
            title = {
                Text(if (pending.isParent) "Xóa danh mục cha?" else "Xóa danh mục con?")
            },
            text = {
                Text(
                    if (pending.isParent && childCount > 0) {
                        "Xóa \"${pending.name}\" sẽ xóa kèm $childCount danh mục con. Các giao dịch cũ vẫn được giữ nguyên (chuyển sang chưa phân loại)."
                    } else if (pending.isParent) {
                        "Bạn muốn xóa danh mục cha \"${pending.name}\"? Các giao dịch cũ vẫn được giữ nguyên."
                    } else {
                        "Xóa \"${pending.name}\"? Các giao dịch thuộc danh mục này sẽ tự động chuyển về danh mục cha."
                    }
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    onClick = {
                        if (editingCategory?.id == pending.id) {
                            resetForm()
                        }
                        onDeleteCategory(pending)
                        categoryPendingDelete = null
                    }
                ) {
                    Text("Xóa", color = finance.expense, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { categoryPendingDelete = null }) {
                    Text("Hủy")
                }
            }
        )
    }
}

