package com.example

import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.saveable.rememberSaveable
import com.example.data.model.RecurringRuleEntity
import com.example.data.model.SavingsGoalEntity
import com.example.data.sync.LinkMode
import com.example.domain.AppTime
import com.example.ui.screens.ReportsActions
import com.example.ui.sheets.AccountActions
import com.example.ui.sheets.AccountSheet
import com.example.ui.sheets.DashboardSettingsSheet
import com.example.ui.sheets.GoalEditorSheet
import com.example.ui.sheets.GoalsSheet
import com.example.ui.sheets.ImportPreviewDialog
import com.example.ui.sheets.RecurringEditorSheet
import com.example.ui.sheets.RecurringSheet
import com.example.ui.sheets.SafetyCopiesSheet
import com.example.ui.sheets.SettingsDestination
import com.example.ui.sheets.SettingsSheet
import com.example.ui.sheets.TemplatesSheet
import com.example.ui.sheets.TransactionDetailSheet
import com.example.ui.sheets.WalletDetailSheet
import com.example.ui.viewmodel.AccountViewModel
import com.example.ui.viewmodel.CloudTask
import com.example.ui.viewmodel.ExportFormat
import com.example.ui.viewmodel.ReportsViewModel
import com.example.ui.viewmodel.ToolsViewModel
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PieChartOutline
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.BudgetAlertStatus
import com.example.data.model.BudgetEntity
import com.example.data.model.CategoryEntity
import com.example.data.model.TransactionEntity
import com.example.data.model.TransactionType
import com.example.data.model.WalletEntity
import com.example.data.preferences.AppThemeMode
import com.example.data.preferences.UserPreferences
import com.example.ui.screens.BudgetsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.TransactionsScreen
import com.example.ui.sheets.BudgetDetailSheet
import com.example.ui.sheets.BudgetEditorSheet
import com.example.ui.sheets.ManageCategoriesSheet
import com.example.ui.sheets.TransactionEditorSheet
import com.example.ui.sheets.WalletEditorSheet
import com.example.ui.sheets.WalletSelectorSheet
import com.example.ui.state.AppTab
import com.example.ui.state.BudgetAlertNotice
import com.example.ui.state.BudgetProgress
import com.example.ui.theme.AppTheme
import com.example.ui.theme.SoThuChiTheme
import com.example.ui.util.formatVnd
import com.example.ui.viewmodel.FinanceViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = (application as SoThuChiApplication).container
        val preferences = container.preferences
        container.scheduler.schedulePeriodicWork()

        setContent {
            val themeMode by preferences.themeMode.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val isDarkTheme = when (themeMode) {
                AppThemeMode.SYSTEM -> systemDark
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }

            DisposableEffect(isDarkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDarkTheme) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    },
                    navigationBarStyle = if (isDarkTheme) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    }
                )
                onDispose {}
            }

            SoThuChiTheme(darkTheme = isDarkTheme) {
                val vm: FinanceViewModel = viewModel(
                    factory = FinanceViewModel.Factory(container.finance, preferences, container.scheduler::requestSync)
                )
                SoThuChiApp(
                    viewModel = vm,
                    accountViewModel = viewModel(factory = AccountViewModel.Factory(container)),
                    toolsViewModel = viewModel(factory = ToolsViewModel.Factory(container)),
                    reportsViewModel = viewModel(factory = ReportsViewModel.Factory(container.finance)),
                    preferences = preferences,
                    themeMode = themeMode,
                    isDarkTheme = isDarkTheme,
                    onSelectThemeMode = preferences::setThemeMode
                )
            }
        }
    }
}

@Composable
fun SoThuChiApp(
    viewModel: FinanceViewModel,
    accountViewModel: AccountViewModel,
    toolsViewModel: ToolsViewModel,
    reportsViewModel: ReportsViewModel,
    preferences: UserPreferences,
    themeMode: AppThemeMode,
    isDarkTheme: Boolean,
    onSelectThemeMode: (AppThemeMode) -> Unit
) {
    val context = LocalContext.current
    val resolver = context.contentResolver

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val accountState by accountViewModel.uiState.collectAsStateWithLifecycle()
    val dashboard by preferences.dashboard.collectAsStateWithLifecycle()
    val quickAmounts by preferences.quickAmounts.collectAsStateWithLifecycle()
    val goals by toolsViewModel.goals.collectAsStateWithLifecycle()
    val rules by toolsViewModel.rules.collectAsStateWithLifecycle()
    val templates by toolsViewModel.templates.collectAsStateWithLifecycle()
    val importPreview by toolsViewModel.importPreview.collectAsStateWithLifecycle()
    val safetyCopies by toolsViewModel.safetyCopies.collectAsStateWithLifecycle()
    val finance = AppTheme.financeColors

    var currentTab by rememberSaveable { mutableStateOf(AppTab.HOME) }
    var showTxSheet by remember { mutableStateOf(false) }
    var detailTx by remember { mutableStateOf<TransactionEntity?>(null) }
    var duplicateOf by remember { mutableStateOf<TransactionEntity?>(null) }
    var editingTx by remember { mutableStateOf<TransactionEntity?>(null) }
    var quickAddInitialType by remember { mutableStateOf(TransactionType.EXPENSE) }

    var showBudgetEditor by remember { mutableStateOf(false) }
    var editingBudget by remember { mutableStateOf<BudgetEntity?>(null) }
    var preselectedBudgetCategory by remember { mutableStateOf<CategoryEntity?>(null) }
    var detailBudget by remember { mutableStateOf<BudgetProgress?>(null) }

    var showWalletSelector by remember { mutableStateOf(false) }
    var showWalletEditor by remember { mutableStateOf(false) }
    var editingWallet by remember { mutableStateOf<WalletEntity?>(null) }

    var showManageCategories by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var page by remember { mutableStateOf<SettingsDestination?>(null) }
    var detailWallet by remember { mutableStateOf<WalletEntity?>(null) }
    var showRuleEditor by remember { mutableStateOf(false) }
    var editingRule by remember { mutableStateOf<RecurringRuleEntity?>(null) }
    var showGoalEditor by remember { mutableStateOf(false) }
    var editingGoal by remember { mutableStateOf<SavingsGoalEntity?>(null) }

    val exportJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ExportFormat.JSON.mime)) { uri ->
        uri?.let { toolsViewModel.export(ExportFormat.JSON, resolver, it) }
    }
    val exportCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ExportFormat.CSV.mime)) { uri ->
        uri?.let { toolsViewModel.export(ExportFormat.CSV, resolver, it) }
    }
    val importFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { toolsViewModel.readImport(resolver, it) }
    }
    val accountActions = remember(accountViewModel, context) {
        object : AccountActions {
            override fun signIn() { context.findActivity()?.let(accountViewModel::signIn) }
            override fun signOut() = accountViewModel.signOut(context)
            override fun dismissAuthError() = accountViewModel.dismissAuthError()
            override fun backupNow(replaceForeign: Boolean) = accountViewModel.backupNow(replaceForeign)
            override fun cancelReplace() = accountViewModel.cancelReplace()
            override fun prepareRestore() = accountViewModel.prepareRestore()
            override fun confirmRestore() = accountViewModel.confirmRestore(viewModel::onLedgerReplaced)
            override fun cancelRestore() = accountViewModel.cancelRestore()
            override fun setAutoBackup(enabled: Boolean) = accountViewModel.setAutoBackup(enabled)
            override fun enableSync() = accountViewModel.enableSync()
            override fun linkWith(mode: LinkMode) = accountViewModel.linkWith(mode)
            override fun cancelLink() = accountViewModel.cancelLink()
            override fun disableSync() = accountViewModel.disableSync()
            override fun syncNow() = accountViewModel.syncNow()
            override fun retry(task: CloudTask) = accountViewModel.retry(task)
            override fun restoreConflict(id: Long) = accountViewModel.restoreConflict(id)
            override fun acceptConflict(id: Long) = accountViewModel.acceptConflict(id)
            override fun refreshBackupInfo() = accountViewModel.refreshBackupInfo()
        }
    }

    fun openEditor(tx: TransactionEntity? = null, type: TransactionType = TransactionType.EXPENSE, copyOf: TransactionEntity? = null) {
        editingTx = tx
        duplicateOf = copyOf
        quickAddInitialType = type
        showTxSheet = true
    }

    var activeAlertNotice by remember { mutableStateOf<BudgetAlertNotice?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        toolsViewModel.messages.collect { snackbarHostState.showSnackbar(it, duration = SnackbarDuration.Short) }
    }

    if (currentTab != AppTab.HOME) {
        BackHandler { currentTab = AppTab.HOME }
    }

    LaunchedEffect(Unit) {
        viewModel.budgetAlerts.collectLatest { notice ->
            activeAlertNotice = notice
        }
    }

    LaunchedEffect(activeAlertNotice?.id) {
        if (activeAlertNotice != null) {
            delay(5500L)
            activeAlertNotice = null
        }
    }

    LaunchedEffect(Unit) {
        viewModel.statusMessages.collectLatest { msg ->
            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.undoDeleteEvent.collectLatest { deletedTx ->
            val result = snackbarHostState.showSnackbar(
                message = "Đã xóa giao dịch ${formatVnd(deletedTx.amount)}",
                actionLabel = "Hoàn tác",
                duration = SnackbarDuration.Long
            )
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.undoDeleteTransaction(deletedTx)
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = {
                        openEditor()
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White,
                    shape = RoundedCornerShape(18.dp),
                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp),
                    modifier = Modifier.testTag("fab_add_transaction")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.action_add_transaction),
                        modifier = Modifier.size(28.dp)
                    )
                }
            },
            bottomBar = {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    windowInsets = WindowInsets.navigationBars
                ) {
                    AppTab.entries.forEach { tab ->
                        val selected = currentTab == tab
                        val icon = when (tab) {
                            AppTab.HOME -> if (selected) Icons.Rounded.Home else Icons.Outlined.Home
                            AppTab.TRANSACTIONS -> if (selected) Icons.Rounded.ReceiptLong else Icons.Outlined.ReceiptLong
                            AppTab.BUDGETS -> if (selected) Icons.Rounded.Savings else Icons.Outlined.Savings
                            AppTab.REPORTS -> if (selected) Icons.Rounded.PieChart else Icons.Outlined.PieChartOutline
                        }
                        NavigationBarItem(
                            selected = selected,
                            onClick = { currentTab = tab },
                            modifier = Modifier.testTag("nav_${tab.name.lowercase()}"),
                            icon = {
                                if (tab == AppTab.BUDGETS && uiState.alertCount > 0) {
                                    BadgedBox(
                                        badge = {
                                            Badge(
                                                containerColor = if (uiState.exceededCount > 0) {
                                                    finance.expense
                                                } else {
                                                    finance.warning
                                                },
                                                contentColor = Color.White
                                            ) {
                                                Text(uiState.alertCount.toString())
                                            }
                                        }
                                    ) {
                                        Icon(imageVector = icon, contentDescription = null)
                                    }
                                } else {
                                    Icon(imageVector = icon, contentDescription = null)
                                }
                            },
                            label = {
                                // A quarter of a small screen cannot hold these at the largest font sizes.
                                val density = LocalDensity.current
                                CompositionLocalProvider(
                                    LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.2f))
                                ) {
                                    Text(
                                        text = tab.label,
                                        maxLines = 1,
                                        softWrap = false,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 640.dp)
                ) {
                    Crossfade(
                        targetState = currentTab,
                        label = "tab_crossfade"
                    ) { tab ->
                        when (tab) {
                            AppTab.HOME -> HomeScreen(
                                uiState = uiState,
                                isDarkTheme = isDarkTheme,
                                cloudSummary = accountState.summary,
                                isCloudProtected = accountState.isProtected,
                                widgets = dashboard,
                                goals = goals,
                                onStepMonth = viewModel::stepMonth,
                                onOpenWalletDetail = { detailWallet = it },
                                onOpenGoals = { page = SettingsDestination.GOALS },
                                onToggleHideBalance = viewModel::toggleHideBalance,
                                onToggleThemeQuick = {
                                    onSelectThemeMode(
                                        if (isDarkTheme) AppThemeMode.LIGHT else AppThemeMode.DARK
                                    )
                                },
                                onOpenSettings = { showSettings = true },
                                onOpenAccount = { page = SettingsDestination.ACCOUNT },
                                onOpenWalletSelector = { showWalletSelector = true },
                                onOpenManageCategories = { showManageCategories = true },
                                onSelectWallet = viewModel::selectWallet,
                                onAddWallet = {
                                    editingWallet = null
                                    showWalletEditor = true
                                },
                                onGoToBudgets = { currentTab = AppTab.BUDGETS },
                                onGoToTransactions = { currentTab = AppTab.TRANSACTIONS },
                                onTransactionClick = { tx ->
                                    detailTx = tx
                                },
                                onQuickAddWithType = { txType ->
                                    openEditor(type = txType)
                                },
                                onAddTransactionClick = {
                                    openEditor()
                                }
                            )

                            AppTab.TRANSACTIONS -> TransactionsScreen(
                                uiState = uiState,
                                onStepMonth = viewModel::stepMonth,
                                onFilterChange = viewModel::setTxFilter,
                                onSortOrderChange = viewModel::setTxSortOrder,
                                onSelectParentCategory = viewModel::setTxParentCategory,
                                onSelectSubcategory = viewModel::setTxSubcategory,
                                onClearFilters = viewModel::clearTxFilters,
                                onSearchQueryChange = viewModel::setSearchQuery,
                                onRangeChange = viewModel::setTxRange,
                                onSelectWallet = viewModel::selectWallet,
                                onTransactionClick = { tx ->
                                    detailTx = tx
                                },
                                onAddTransactionClick = {
                                    openEditor()
                                }
                            )

                            AppTab.BUDGETS -> BudgetsScreen(
                                uiState = uiState,
                                onStepMonth = viewModel::stepMonth,
                                onFilterChange = viewModel::setBudgetFilter,
                                onAddBudgetClick = {
                                    editingBudget = null
                                    preselectedBudgetCategory = uiState.unbudgetedExpenseCategories.firstOrNull()?.category
                                    showBudgetEditor = true
                                },
                                onCopyPrevious = viewModel::copyBudgetsFromPreviousMonth,
                                onSetBudgetForCategory = { category ->
                                    editingBudget = null
                                    preselectedBudgetCategory = category
                                    showBudgetEditor = true
                                },
                                onBudgetCardClick = { bp ->
                                    detailBudget = bp
                                }
                            )

                            AppTab.REPORTS -> {
                                val reports by reportsViewModel.uiState.collectAsStateWithLifecycle()
                                ReportsScreen(
                                    state = reports,
                                    hideBalance = uiState.hideBalance,
                                    actions = remember(reportsViewModel) {
                                        ReportsActions(
                                            onKind = reportsViewModel::setKind,
                                            onCustom = reportsViewModel::setCustom,
                                            onStep = reportsViewModel::step,
                                            onShowExpense = reportsViewModel::setShowExpense,
                                            onSelectParent = reportsViewModel::setParent,
                                            onSelectSubcategory = reportsViewModel::setSubcategory,
                                            onClearCategory = reportsViewModel::clearCategory,
                                            onTrendMonths = reportsViewModel::setTrendMonths,
                                            onTransactionClick = { detailTx = it }
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // High-visibility floating Budget Alert Overlay Banner
        AnimatedVisibility(
            visible = activeAlertNotice != null,
            enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .widthIn(max = 600.dp)
        ) {
            activeAlertNotice?.let { notice ->
                val isOver = notice.status == BudgetAlertStatus.EXCEEDED
                val bg = if (isOver) finance.expenseSoft else finance.warningSoft
                val border = if (isOver) finance.expenseBorder else finance.warningBorder
                val accent = if (isOver) finance.expense else finance.warning
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("floating_budget_alert_toast")
                        .clickable {
                            activeAlertNotice = null
                            currentTab = AppTab.BUDGETS
                        },
                    shape = RoundedCornerShape(18.dp),
                    color = bg,
                    border = BorderStroke(1.5.dp, border),
                    shadowElevation = 8.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isOver) Icons.Rounded.Error else Icons.Rounded.WarningAmber,
                            contentDescription = stringResource(R.string.budget_alerts_title),
                            tint = accent,
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isOver) {
                                    "Đã vượt ngân sách ${notice.categoryName}!"
                                } else {
                                    "Cảnh báo sắp vượt: ${notice.categoryName}"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = accent
                            )
                            Text(
                                text = "${formatVnd(notice.spentAmount)} / ${formatVnd(notice.limitAmount)} (${notice.percent}%) · Chạm để xem",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(onClick = { activeAlertNotice = null }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.action_close),
                                tint = accent
                            )
                        }
                    }
                }
            }
        }
    }

    // Modal Sheets
    if (showSettings) {
        SettingsSheet(
            themeMode = themeMode,
            accountSummary = accountState.user?.email?.let { "$it · ${accountState.summary}" } ?: accountState.summary,
            onSelectThemeMode = onSelectThemeMode,
            onOpen = {
                showSettings = false
                if (it == SettingsDestination.SAFETY_COPIES) toolsViewModel.refreshSafetyCopies()
                page = it
            },
            onExport = { format ->
                val name = "so-thu-chi-${AppTime.dayKey(System.currentTimeMillis())}.${format.extension}"
                if (format == ExportFormat.JSON) exportJson.launch(name) else exportCsv.launch(name)
            },
            // Some file managers report JSON as plain text or as a generic binary file.
            onImport = { importFile.launch(arrayOf("application/json", "text/*", "application/octet-stream")) },
            onLoadSampleData = { toolsViewModel.loadSampleData(viewModel::onLedgerReplaced) },
            onStartFresh = { toolsViewModel.startFresh(viewModel::onLedgerReplaced) },
            onDismiss = { showSettings = false }
        )
    }

    when (page) {
        SettingsDestination.ACCOUNT -> AccountSheet(accountState, accountActions) {
            page = null
            accountViewModel.dismissAuthError()
            accountViewModel.dismissNotice()
        }
        SettingsDestination.WALLETS -> LaunchedEffect(Unit) { page = null; showWalletSelector = true }
        SettingsDestination.CATEGORIES -> LaunchedEffect(Unit) { page = null; showManageCategories = true }
        SettingsDestination.RECURRING -> RecurringSheet(
            rules, uiState.categoryMap, uiState.walletMap,
            onAdd = { editingRule = null; showRuleEditor = true },
            onEdit = { editingRule = it; showRuleEditor = true },
            onDismiss = { page = null }
        )
        SettingsDestination.GOALS -> GoalsSheet(
            goals, uiState.walletMap,
            onAdd = { editingGoal = null; showGoalEditor = true },
            onEdit = { editingGoal = it; showGoalEditor = true },
            onDismiss = { page = null }
        )
        SettingsDestination.TEMPLATES -> TemplatesSheet(templates, toolsViewModel::deleteTemplate) { page = null }
        SettingsDestination.DASHBOARD -> DashboardSettingsSheet(
            dashboard, quickAmounts, preferences::setDashboard, preferences::setQuickAmounts
        ) { page = null }
        SettingsDestination.SAFETY_COPIES -> SafetyCopiesSheet(safetyCopies, toolsViewModel::readSafetyCopy) { page = null }
        null -> Unit
    }

    if (showRuleEditor) {
        RecurringEditorSheet(
            editingRule, uiState.wallets, uiState.categories, toolsViewModel::saveRule, toolsViewModel::deleteRule
        ) { showRuleEditor = false }
    }
    if (showGoalEditor) {
        GoalEditorSheet(editingGoal, uiState.wallets, toolsViewModel::saveGoal, toolsViewModel::deleteGoal) { showGoalEditor = false }
    }
    importPreview?.let { preview ->
        ImportPreviewDialog(
            preview,
            onConfirm = { page = null; toolsViewModel.confirmImport(viewModel::onLedgerReplaced) },
            onDismiss = toolsViewModel::cancelImport
        )
    }

    detailWallet?.let { wallet ->
        WalletDetailSheet(
            wallet = uiState.walletMap[wallet.id] ?: wallet,
            state = uiState,
            onEdit = { detailWallet = null; editingWallet = uiState.walletMap[wallet.id]; showWalletEditor = true },
            onTransactionClick = { detailWallet = null; detailTx = it },
            onDismiss = { detailWallet = null }
        )
    }

    detailTx?.let { tx ->
        TransactionDetailSheet(
            tx = tx,
            categories = uiState.categoryMap,
            wallets = uiState.walletMap,
            onEdit = { detailTx = null; openEditor(tx = tx) },
            onDuplicate = { detailTx = null; openEditor(copyOf = tx) },
            onSaveTemplate = { name -> detailTx = null; viewModel.saveAsTemplate(tx, name) },
            onDelete = { detailTx = null; viewModel.deleteTransaction(tx) },
            onDismiss = { detailTx = null }
        )
    }

    if (showTxSheet) {
        TransactionEditorSheet(
            editingTransaction = editingTx,
            duplicateOf = duplicateOf,
            quickAmounts = quickAmounts,
            wallets = uiState.wallets,
            categories = uiState.categories,
            defaultWalletId = uiState.selectedWalletId ?: uiState.lastUsedWalletId,
            defaultExpenseCategoryId = uiState.lastUsedExpenseCategoryId,
            defaultIncomeCategoryId = uiState.lastUsedIncomeCategoryId,
            quickTemplates = uiState.quickTemplates,
            initialType = quickAddInitialType,
            onPreviewBudgetImpact = viewModel::previewBudgetImpact,
            onSave = viewModel::saveTransaction,
            onDismiss = {
                showTxSheet = false
                editingTx = null
            }
        )
    }

    if (showBudgetEditor) {
        BudgetEditorSheet(
            yearMonth = uiState.selectedMonth,
            categories = uiState.categories,
            existingBudget = editingBudget,
            preselectedCategoryId = preselectedBudgetCategory?.id,
            onSave = viewModel::saveBudget,
            onDelete = { viewModel.deleteBudget(it) },
            onDismiss = {
                showBudgetEditor = false
                editingBudget = null
                preselectedBudgetCategory = null
            }
        )
    }

    detailBudget?.let { bp ->
        val fresh = uiState.budgetProgressList.firstOrNull { it.budget.id == bp.budget.id } ?: bp
        BudgetDetailSheet(
            progress = fresh,
            wallets = uiState.walletMap,
            history = viewModel.budgetHistory(fresh.budget.categoryId, fresh.budget.yearMonth),
            onEditBudget = {
                editingBudget = fresh.budget
                preselectedBudgetCategory = fresh.category
                showBudgetEditor = true
            },
            onDeleteBudget = {
                viewModel.deleteBudget(fresh.budget.id)
            },
            onTransactionClick = { tx ->
                detailTx = tx
            },
            onDismiss = { detailBudget = null }
        )
    }

    if (showWalletSelector) {
        WalletSelectorSheet(
            wallets = uiState.wallets,
            selectedWalletId = uiState.selectedWalletId,
            totalBalance = uiState.totalBalance,
            onSelectWallet = viewModel::selectWallet,
            onAddWallet = {
                editingWallet = null
                showWalletEditor = true
            },
            onEditWallet = { wallet ->
                editingWallet = wallet
                showWalletEditor = true
            },
            onDismiss = { showWalletSelector = false }
        )
    }

    if (showWalletEditor) {
        WalletEditorSheet(
            editingWallet = editingWallet,
            canDelete = uiState.wallets.size > 1,
            onSave = viewModel::saveWallet,
            onDelete = { viewModel.deleteWallet(it) },
            onDismiss = {
                showWalletEditor = false
                editingWallet = null
            }
        )
    }

    if (showManageCategories) {
        ManageCategoriesSheet(
            categories = uiState.categories,
            onAddCategory = viewModel::addCategory,
            onUpdateCategory = viewModel::updateCategory,
            onDeleteCategory = viewModel::deleteCategory,
            onDismiss = { showManageCategories = false }
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
