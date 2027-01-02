package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import com.example.ui.util.walletTypeLabel
import com.example.ui.util.formatVnd
import com.example.ui.state.percentOf
import com.example.ui.sheets.GoalRow
import com.example.ui.components.OutlinedCard
import com.example.domain.MonthInsights
import com.example.data.preferences.DashboardWidget
import com.example.data.model.SavingsGoalEntity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.TransactionEntity
import com.example.data.model.TransactionType
import com.example.data.model.WalletEntity
import com.example.ui.components.BudgetAlertSummaryBanner
import com.example.ui.components.BudgetProgressBar
import com.example.ui.components.BudgetStatusBadge
import com.example.ui.components.CategoryIconBadge
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.TransactionRow
import com.example.ui.state.FinanceUiState
import com.example.ui.theme.AppTheme
import com.example.ui.util.colorFromHexLong
import com.example.ui.util.formatVndCompact
import com.example.ui.util.formatYearMonthDisplay
import com.example.ui.util.iconForKey

@Composable
fun HomeScreen(
    uiState: FinanceUiState,
    isDarkTheme: Boolean,
    cloudSummary: String,
    isCloudProtected: Boolean,
    widgets: List<DashboardWidget>,
    goals: List<SavingsGoalEntity>,
    onStepMonth: (Int) -> Unit,
    onOpenWalletDetail: (WalletEntity) -> Unit,
    onOpenGoals: () -> Unit,
    onToggleHideBalance: () -> Unit,
    onToggleThemeQuick: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAccount: () -> Unit,
    onOpenWalletSelector: () -> Unit,
    onOpenManageCategories: () -> Unit,
    onSelectWallet: (Long?) -> Unit,
    onAddWallet: () -> Unit,
    onGoToBudgets: () -> Unit,
    onGoToTransactions: () -> Unit,
    onTransactionClick: (TransactionEntity) -> Unit,
    onQuickAddWithType: (TransactionType) -> Unit,
    onAddTransactionClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val finance = AppTheme.financeColors
    val activeWallet = uiState.selectedWalletId?.let { uiState.walletMap[it] }
    val walletLabel = activeWallet?.name ?: stringResource(R.string.wallet_all)
    val previewHero = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_wallet_hero_1798214517054)
    } else {
        null
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Top Header: Brand + Cloud Sync Pill + Quick Theme + Settings Menu
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onToggleThemeQuick,
                            modifier = Modifier.testTag("home_quick_theme_toggle")
                        ) {
                            Icon(
                                imageVector = if (isDarkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                contentDescription = if (isDarkTheme) "Chuyển giao diện sáng" else "Chuyển giao diện tối",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("home_settings_sync_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = "Cài đặt",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Second compact row: Wallet picker + Cloud Sync status pill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .minimumInteractiveComponentSize()
                            .testTag("home_wallet_selector")
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onOpenWalletSelector),
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, finance.cardBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = activeWallet?.let { iconForKey(it.iconKey) }
                                    ?: Icons.Rounded.AccountBalanceWallet,
                                contentDescription = null,
                                tint = activeWallet?.let { colorFromHexLong(it.colorHex) }
                                    ?: MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = walletLabel,
                                modifier = Modifier.weight(1f, fill = false),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    Spacer(Modifier.width(8.dp))
                    Surface(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("home_cloud_status_pill")
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onOpenAccount),
                        shape = RoundedCornerShape(50),
                        color = if (isCloudProtected) finance.safeSoft else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            if (isCloudProtected) finance.safe.copy(alpha = 0.35f) else finance.cardBorder
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (isCloudProtected) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                                contentDescription = null,
                                tint = if (isCloudProtected) finance.safe else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = cloudSummary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isCloudProtected) finance.safe else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Emerald Hero Balance Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.linearGradient(listOf(finance.heroStart, finance.heroEnd))
                    )
            ) {
                AsyncImage(
                    model = R.drawable.img_wallet_hero_1798214517054,
                    contentDescription = stringResource(R.string.cd_hero_bg),
                    placeholder = previewHero,
                    error = previewHero,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .matchParentSize(),
                    alpha = 0.42f
                )
                // Dark readability scrim on the left side for text contrast
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    finance.heroEnd.copy(alpha = 0.72f),
                                    Color.Transparent
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = if (activeWallet == null) {
                                    stringResource(R.string.total_balance)
                                } else {
                                    "Số dư · ${activeWallet.name}"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                        IconButton(
                            onClick = onToggleHideBalance,
                            modifier = Modifier.testTag("toggle_balance_button")
                        ) {
                            Icon(
                                imageVector = if (uiState.hideBalance) {
                                    Icons.Rounded.VisibilityOff
                                } else {
                                    Icons.Rounded.Visibility
                                },
                                contentDescription = stringResource(R.string.cd_toggle_balance),
                                tint = Color.White
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (uiState.hideBalance) "•••••••• ₫" else com.example.ui.util.formatVnd(uiState.displayBalance),
                        style = MaterialTheme.typography.displaySmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { onStepMonth(-1) }, modifier = Modifier.testTag("home_prev_month")) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(R.string.cd_prev_month), tint = Color.White)
                        }
                        Text(
                            text = formatYearMonthDisplay(uiState.selectedMonth),
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { onStepMonth(1) }, modifier = Modifier.testTag("home_next_month")) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.cd_next_month), tint = Color.White)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HeroFlowPill(
                            label = stringResource(R.string.monthly_income),
                            amountText = if (uiState.hideBalance) "•••••" else formatVndCompact(uiState.monthlyIncome),
                            isIncome = true,
                            modifier = Modifier.weight(1f)
                        )
                        HeroFlowPill(
                            label = stringResource(R.string.monthly_expense),
                            amountText = if (uiState.hideBalance) "•••••" else formatVndCompact(uiState.monthlyExpense),
                            isIncome = false,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    val net = uiState.monthlyIncome - uiState.monthlyExpense
                    Text(
                        text = buildString {
                            append("Chênh lệch ${if (uiState.hideBalance) "•••••" else formatVndCompact(net)}")
                            if (uiState.totalBudgetLimit > 0L) {
                                val left = uiState.totalBudgetLimit - uiState.totalBudgetSpent
                                append(" · Ngân sách ${if (left >= 0L) "còn" else "vượt"} ")
                                append(if (uiState.hideBalance) "•••••" else formatVndCompact(kotlin.math.abs(left)))
                            }
                            append(" · ${uiState.monthTransactions.size} giao dịch")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.testTag("home_month_facts")
                    )
                }
            }
        }

        // One-Handed Quick Action Thumb Dock
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickActionTile(
                    icon = Icons.Rounded.ArrowUpward,
                    label = "Ghi chi",
                    accent = finance.expense,
                    softBg = finance.expenseSoft,
                    onClick = { onQuickAddWithType(TransactionType.EXPENSE) },
                    testTag = "home_quick_expense",
                    modifier = Modifier.weight(1f)
                )
                QuickActionTile(
                    icon = Icons.Rounded.ArrowDownward,
                    label = "Ghi thu",
                    accent = finance.income,
                    softBg = finance.incomeSoft,
                    onClick = { onQuickAddWithType(TransactionType.INCOME) },
                    testTag = "home_quick_income",
                    modifier = Modifier.weight(1f)
                )
                QuickActionTile(
                    icon = Icons.Rounded.SwapHoriz,
                    label = "Chuyển ví",
                    accent = finance.transfer,
                    softBg = finance.transferSoft,
                    onClick = { onQuickAddWithType(TransactionType.TRANSFER) },
                    testTag = "home_quick_transfer",
                    modifier = Modifier.weight(1f)
                )
                QuickActionTile(
                    icon = Icons.Rounded.Category,
                    label = "Danh mục",
                    accent = MaterialTheme.colorScheme.primary,
                    softBg = MaterialTheme.colorScheme.primaryContainer,
                    onClick = onOpenManageCategories,
                    testTag = "home_quick_categories",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Visual Budget Alert Banner (surfaces prominently whenever approaching/exceeding limits)
        if (uiState.alertBudgets.isNotEmpty()) {
            item {
                BudgetAlertSummaryBanner(
                    alertBudgets = uiState.alertBudgets,
                    onClick = onGoToBudgets
                )
            }
        }

        widgets.forEach { widget ->
            when (widget) {
                DashboardWidget.WALLETS -> {
                        // Horizontal Wallets Carousel
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Ví của tôi",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                TextButton(
                                    onClick = onAddWallet,
                                    modifier = Modifier.testTag("home_add_wallet_button")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Thêm ví")
                                }
                            }
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                contentPadding = PaddingValues(vertical = 2.dp)
                            ) {
                                items(uiState.wallets, key = { it.id }) { wallet ->
                                    WalletMiniCard(
                                        wallet = wallet,
                                        selected = uiState.selectedWalletId == wallet.id,
                                        hideBalance = uiState.hideBalance,
                                        sharePercent = percentOf(wallet.balance.coerceAtLeast(0L), uiState.wallets.sumOf { it.balance.coerceAtLeast(0L) }),
                                        onClick = {
                                            onSelectWallet(if (uiState.selectedWalletId == wallet.id) null else wallet.id)
                                        }
                                    )
                                }
                            }
                            if (activeWallet != null) {
                                TextButton(onClick = { onOpenWalletDetail(activeWallet) }, modifier = Modifier.testTag("home_wallet_detail")) {
                                    Text("Chi tiết ví ${activeWallet.name}")
                                }
                            }
                        }
                }

                DashboardWidget.INSIGHTS -> uiState.insights?.let { insights ->
                    item(key = "insights") { InsightsCard(insights, uiState.hideBalance) }
                }

                DashboardWidget.GOALS -> if (goals.isNotEmpty()) {
                    item(key = "goals") {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Mục tiêu tiết kiệm", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                            TextButton(onClick = onOpenGoals) { Text("Xem tất cả") }
                        }
                        OutlinedCard { goals.take(2).forEach { GoalRow(it, uiState.walletMap, uiState.hideBalance, onOpenGoals) } }
                    }
                }

                DashboardWidget.BUDGETS -> {
                        // Quick Budget Watchlist (top 3 budgets)
                        if (uiState.budgetProgressList.isNotEmpty()) {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Theo dõi ngân sách",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    TextButton(
                                        onClick = onGoToBudgets,
                                        modifier = Modifier.testTag("home_view_all_budgets")
                                    ) {
                                        Text("Xem tất cả")
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, finance.cardBorder)
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        val previewBudgets = uiState.budgetProgressList.take(3)
                                        previewBudgets.forEachIndexed { idx, bp ->
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable(onClick = onGoToBudgets)
                                                    .padding(14.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    CategoryIconBadge(
                                                        iconKey = bp.category.iconKey,
                                                        colorHex = bp.category.colorHex,
                                                        size = 38.dp,
                                                        iconSize = 19.dp,
                                                        cornerRadius = 12.dp
                                                    )
                                                    Spacer(Modifier.width(10.dp))
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = bp.category.name,
                                                            style = MaterialTheme.typography.titleSmall,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = "${formatVndCompact(bp.spentAmount)} / ${formatVndCompact(bp.budget.limitAmount)}",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    BudgetStatusBadge(status = bp.status, percent = bp.percent)
                                                }
                                                Spacer(Modifier.height(10.dp))
                                                BudgetProgressBar(
                                                    ratio = bp.ratio,
                                                    thresholdPercent = bp.budget.alertThresholdPercent,
                                                    status = bp.status,
                                                    height = 8.dp
                                                )
                                            }
                                            if (idx < previewBudgets.lastIndex) {
                                                HorizontalDivider(
                                                    modifier = Modifier.padding(horizontal = 14.dp),
                                                    color = finance.cardBorder
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                }

                DashboardWidget.RECENT -> {
                        // Recent Transactions
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Giao dịch gần đây",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                TextButton(
                                    onClick = onGoToTransactions,
                                    modifier = Modifier.testTag("home_view_all_transactions")
                                ) {
                                    Text("Tất cả")
                                }
                            }
                        }

                        if (uiState.recentTransactions.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    title = "Chưa có giao dịch nào",
                                    subtitle = "Nhấn nút + bên dưới để ghi chép khoản thu hoặc chi đầu tiên của bạn.",
                                    actionLabel = "Thêm giao dịch",
                                    onAction = onAddTransactionClick
                                )
                            }
                        } else {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, finance.cardBorder)
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        uiState.recentTransactions.forEachIndexed { index, tx ->
                                            val cat = tx.categoryId?.let { uiState.categoryMap[it] }
                                            val parentCat = cat?.parentId?.let { uiState.categoryMap[it] }
                                            TransactionRow(
                                                transaction = tx,
                                                category = cat,
                                                parentCategory = parentCat,
                                                wallet = uiState.walletMap[tx.walletId],
                                                toWallet = tx.toWalletId?.let { uiState.walletMap[it] },
                                                showDate = true,
                                                onClick = { onTransactionClick(tx) }
                                            )
                                            if (index < uiState.recentTransactions.lastIndex) {
                                                HorizontalDivider(
                                                    modifier = Modifier.padding(start = 72.dp, end = 16.dp),
                                                    color = finance.cardBorder
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                }
            }
        }
    }
}

@Composable
private fun InsightsCard(insights: MonthInsights, hideAmounts: Boolean) {
    fun money(value: Long) = if (hideAmounts) "•••••" else formatVnd(value)
    val facts = buildList {
        insights.topCategory?.let { add("Chi nhiều nhất" to "${it.name} · ${money(insights.topCategoryAmount)}") }
        insights.busiestDay?.let { day ->
            val (_, month, date) = day.split("-")
            add("Ngày chi cao nhất" to "$date/$month · ${money(insights.busiestDayAmount)}")
        }
        insights.dailyAverage?.let { add("Trung bình mỗi ngày" to money(it)) }
        insights.expenseChangePercent?.let { change ->
            add("So với tháng trước" to when {
                change > 0 -> "Chi tăng $change%"
                change < 0 -> "Chi giảm ${-change}%"
                else -> "Không đổi"
            })
        }
        insights.dailyAllowance?.let { add("Còn được chi mỗi ngày" to money(it)) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Phân tích tháng", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
        OutlinedCard(Modifier.testTag("home_insights")) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (facts.isEmpty()) {
                    Text("Ghi vài khoản chi để xem phân tích.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                facts.forEach { (label, value) ->
                    Row {
                        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            value, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.End
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroFlowPill(
    label: String,
    amountText: String,
    isIncome: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = Color.White.copy(alpha = 0.16f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(
                        if (isIncome) Color(0xFF34D399).copy(alpha = 0.28f)
                        else Color(0xFFFF7A7A).copy(alpha = 0.28f)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isIncome) Icons.Rounded.ArrowDownward else Icons.Rounded.ArrowUpward,
                    contentDescription = null,
                    tint = if (isIncome) Color(0xFF9DF7D6) else Color(0xFFFFCACA),
                    modifier = Modifier.size(16.dp)
                )
            }
            Spacer(Modifier.width(8.dp))
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.8f),
                    maxLines = 1
                )
                Text(
                    text = amountText,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun WalletMiniCard(
    wallet: WalletEntity,
    selected: Boolean,
    hideBalance: Boolean,
    sharePercent: Int,
    onClick: () -> Unit
) {
    val finance = AppTheme.financeColors
    val accent = colorFromHexLong(wallet.colorHex)
    Surface(
        modifier = Modifier
            .widthIn(min = 152.dp, max = 220.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = if (selected) accent.copy(alpha = 0.1f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) accent else finance.cardBorder
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = iconForKey(wallet.iconKey),
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = wallet.name,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = if (hideBalance) "••••••" else formatVndCompact(wallet.balance),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${walletTypeLabel(wallet.iconKey)} · $sharePercent%",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    accent: Color,
    softBg: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val finance = AppTheme.financeColors
    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, finance.cardBorder)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(softBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

