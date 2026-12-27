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
import com.example.ui.theme.AppTheme
import com.example.ui.util.availableCategoryIcons
import com.example.ui.util.availablePaletteHex
import com.example.ui.util.availableWalletIcons
import com.example.ui.util.colorFromHexLong
import com.example.ui.util.formatVnd
import com.example.ui.util.iconForKey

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
    onSave: (WalletEntity) -> Unit,
    onDelete: ((WalletEntity) -> Unit)?,
    onDismiss: () -> Unit
) {
    val finance = AppTheme.financeColors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf(editingWallet?.name.orEmpty()) }
    var balanceDigits by remember { mutableStateOf(editingWallet?.balance?.toString() ?: "0") }
    var iconKey by remember { mutableStateOf(editingWallet?.iconKey ?: "cash") }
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
                    IconButton(onClick = {
                        onDelete(editingWallet)
                        onDismiss()
                    }) {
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
                                contentDescription = null,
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
                            colorHex = colorHex
                        )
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
    onDeleteCategory: (CategoryEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val finance = AppTheme.financeColors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(CategoryType.EXPENSE) }
    var isSubcategory by remember { mutableStateOf(false) }
    var selectedParentId by remember { mutableStateOf<Long?>(null) }
    var iconKey by remember { mutableStateOf("shopping") }
    var colorHex by remember { mutableLongStateOf(availablePaletteHex[2]) }
    var expandedParentIds by remember { mutableStateOf(setOf<Long>()) }

    val parentsOfType = remember(categories, type) {
        categories.filter { it.type == type.name && it.isParent }
    }
    val childrenByParent = remember(categories) {
        categories.filter { !it.isParent }.groupBy { it.parentId!! }
    }

    val effectiveParentId = if (isSubcategory) {
        selectedParentId?.takeIf { id -> parentsOfType.any { it.id == id } }
            ?: parentsOfType.firstOrNull()?.id
    } else {
        null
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Quản lý danh mục cha & con",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )

            // Type toggle: Chi tiêu / Thu nhập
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

            // Parent selector when creating subcategory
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
                    parentsOfType.forEach { parent ->
                        val isSel = effectiveParentId == parent.id
                        FilterChip(
                            selected = isSel,
                            onClick = {
                                selectedParentId = parent.id
                                colorHex = parent.colorHex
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
                                contentDescription = null,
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
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            Button(
                onClick = {
                    onAddCategory(name, type, iconKey, colorHex, effectiveParentId)
                    effectiveParentId?.let { expandedParentIds = expandedParentIds + it }
                    name = ""
                },
                enabled = name.isNotBlank() && (!isSubcategory || effectiveParentId != null),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("cat_mgr_add_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(if (isSubcategory) "Thêm danh mục con" else "Thêm danh mục cha")
            }

            Spacer(Modifier.height(6.dp))
            Text(
                text = "Cấu trúc danh mục (${parentsOfType.size} cha)",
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
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    expandedParentIds = if (expanded) {
                                        expandedParentIds - parent.id
                                    } else {
                                        expandedParentIds + parent.id
                                    }
                                }
                                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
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
                                onClick = {
                                    isSubcategory = true
                                    selectedParentId = parent.id
                                    colorHex = parent.colorHex
                                    expandedParentIds = expandedParentIds + parent.id
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "Thêm danh mục con cho ${parent.name}",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        if (expanded && children.isNotEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                                    .padding(start = 32.dp, end = 4.dp, top = 4.dp, bottom = 6.dp)
                            ) {
                                children.forEach { child ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp),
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
                                        IconButton(onClick = { onDeleteCategory(child) }) {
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
}
