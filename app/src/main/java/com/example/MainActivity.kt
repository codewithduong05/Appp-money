package com.example

import android.graphics.Color as AndroidColor
import android.os.Bundle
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
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.cloud.CloudBackupRepository
import com.example.data.cloud.attemptAutoSignIn
import com.example.data.cloud.signOutGoogle
import com.example.data.db.AppDatabase
import com.example.data.model.BudgetAlertStatus
import com.example.data.model.BudgetEntity
import com.example.data.model.CategoryEntity
import com.example.data.model.TransactionEntity
import com.example.data.model.TransactionType
import com.example.data.model.WalletEntity
import com.example.data.preferences.AppThemeMode
import com.example.data.preferences.UserPreferences
import com.example.data.repository.FinanceRepository
import com.example.ui.screens.BudgetsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.TransactionsScreen
import com.example.ui.sheets.BudgetDetailSheet
import com.example.ui.sheets.BudgetEditorSheet
import com.example.ui.sheets.ManageCategoriesSheet
import com.example.ui.sheets.SettingsAndSyncSheet
import com.example.ui.sheets.TransactionEditorSheet
import com.example.ui.sheets.WalletEditorSheet
import com.example.ui.sheets.WalletSelectorSheet
import com.example.ui.state.AppTab
import com.example.ui.state.BudgetAlertNotice
import com.example.ui.state.BudgetProgress
import com.example.ui.theme.AppTheme
import com.example.ui.theme.SoThuChiTheme
import com.example.ui.util.formatVnd
import com.example.ui.viewmodel.CloudSyncViewModel
import com.example.ui.viewmodel.FinanceViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val preferences = UserPreferences(applicationContext)
        val database = AppDatabase.getInstance(applicationContext)
        val repository = FinanceRepository(database)
        val cloudRepository = CloudBackupRepository(applicationContext, repository)

        val financeFactory = FinanceViewModel.Factory(repository)
        val cloudFactory = CloudSyncViewModel.Factory(cloudRepository, preferences)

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
                val vm: FinanceViewModel = viewModel(factory = financeFactory)
                val cloudVm: CloudSyncViewModel = viewModel(factory = cloudFactory)
                SoThuChiApp(
                    viewModel = vm,
                    cloudViewModel = cloudVm,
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
    cloudViewModel: CloudSyncViewModel,
    themeMode: AppThemeMode,
    isDarkTheme: Boolean,
    onSelectThemeMode: (AppThemeMode) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val cloudState by cloudViewModel.uiState.collectAsStateWithLifecycle()
    val finance = AppTheme.financeColors

    var currentTab by remember { mutableStateOf(AppTab.HOME) }
    var showTxSheet by remember { mutableStateOf(false) }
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
    var showSettingsAndSync by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }

    var activeAlertNotice by remember { mutableStateOf<BudgetAlertNotice?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    // Keep Firebase Auth state strictly synchronized with cloud backup listener lifecycle
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            val user = auth.currentUser
            cloudViewModel.attachUser(user?.uid, user?.email)
        }
        Firebase.auth.addAuthStateListener(listener)
        val initialUser = Firebase.auth.currentUser
        cloudViewModel.attachUser(initialUser?.uid, initialUser?.email)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    // Attempt silent auto sign-in for already-authorized Google accounts (never blocks offline use)
    LaunchedEffect(Unit) {
        if (Firebase.auth.currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {
                    val u = Firebase.auth.currentUser
                    cloudViewModel.attachUser(u?.uid, u?.email)
                },
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    // Auto-backup debounced whenever local financial data changes while signed in
    LaunchedEffect(Unit) {
        viewModel.dataChangedEvent.collectLatest {
            cloudViewModel.scheduleAutoBackupIfNeeded()
        }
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
                        editingTx = null
                        quickAddInitialType = TransactionType.EXPENSE
                        showTxSheet = true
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
                                        Icon(imageVector = icon, contentDescription = tab.label)
                                    }
                                } else {
                                    Icon(imageVector = icon, contentDescription = tab.label)
                                }
                            },
                            label = {
                                Text(
                                    text = tab.label,
                                    maxLines = 1,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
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
                                isCloudSignedIn = cloudState.signedInUid != null,
                                isCloudSyncing = cloudState.isSyncing,
                                onToggleHideBalance = viewModel::toggleHideBalance,
                                onToggleThemeQuick = {
                                    onSelectThemeMode(
                                        if (isDarkTheme) AppThemeMode.LIGHT else AppThemeMode.DARK
                                    )
                                },
                                onOpenSettingsAndSync = { showSettingsAndSync = true },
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
                                    editingTx = tx
                                    showTxSheet = true
                                },
                                onQuickAddWithType = { txType ->
                                    editingTx = null
                                    quickAddInitialType = txType
                                    showTxSheet = true
                                },
                                onAddTransactionClick = {
                                    editingTx = null
                                    quickAddInitialType = TransactionType.EXPENSE
                                    showTxSheet = true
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
                                onTransactionClick = { tx ->
                                    editingTx = tx
                                    showTxSheet = true
                                },
                                onAddTransactionClick = {
                                    editingTx = null
                                    quickAddInitialType = TransactionType.EXPENSE
                                    showTxSheet = true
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
                                onSetBudgetForCategory = { category ->
                                    editingBudget = null
                                    preselectedBudgetCategory = category
                                    showBudgetEditor = true
                                },
                                onBudgetCardClick = { bp ->
                                    detailBudget = bp
                                }
                            )

                            AppTab.REPORTS -> ReportsScreen(
                                uiState = uiState,
                                onStepMonth = viewModel::stepMonth,
                                onShowExpenseChange = viewModel::setReportShowExpense,
                                onSelectParentCategory = viewModel::setReportParentCategory,
                                onSelectSubcategory = viewModel::setReportSubcategory,
                                onClearCategoryFilter = viewModel::clearReportCategoryFilter,
                                onTransactionClick = { tx ->
                                    editingTx = tx
                                    showTxSheet = true
                                },
                                onOpenManageSheet = { showSettingsAndSync = true },
                                onRequestResetDemo = { showResetConfirm = true }
                            )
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
    if (showSettingsAndSync) {
        SettingsAndSyncSheet(
            themeMode = themeMode,
            cloudState = cloudState,
            onSelectThemeMode = onSelectThemeMode,
            onGoogleAuthSuccess = {
                val u = Firebase.auth.currentUser
                cloudViewModel.attachUser(u?.uid, u?.email)
            },
            onSignOut = {
                scope.launch {
                    cloudViewModel.detachListenersForSignOut()
                    signOutGoogle(credentialManager, scope)
                }
            },
            onBackupNow = { cloudViewModel.backupNow(silent = false) },
            onRestoreFromCloud = { cloudViewModel.restoreFromCloud() },
            onToggleAutoBackup = cloudViewModel::setAutoBackupEnabled,
            onOpenManageCategories = { showManageCategories = true },
            onOpenManageWallets = { showWalletSelector = true },
            onRequestResetDemo = { showResetConfirm = true },
            onDismiss = { showSettingsAndSync = false }
        )
    }

    if (showTxSheet) {
        TransactionEditorSheet(
            editingTransaction = editingTx,
            wallets = uiState.wallets,
            categories = uiState.categories,
            defaultWalletId = uiState.selectedWalletId ?: uiState.lastUsedWalletId,
            defaultExpenseCategoryId = uiState.lastUsedExpenseCategoryId,
            defaultIncomeCategoryId = uiState.lastUsedIncomeCategoryId,
            quickTemplates = uiState.quickTemplates,
            initialType = quickAddInitialType,
            onPreviewBudgetImpact = viewModel::previewBudgetImpact,
            onSave = viewModel::saveTransaction,
            onDelete = { viewModel.deleteTransaction(it) },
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
            onEditBudget = {
                editingBudget = fresh.budget
                preselectedBudgetCategory = fresh.category
                showBudgetEditor = true
            },
            onDeleteBudget = {
                viewModel.deleteBudget(fresh.budget.id)
            },
            onTransactionClick = { tx ->
                editingTx = tx
                showTxSheet = true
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

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Khôi phục dữ liệu mẫu?") },
            text = {
                Text("Thao tác này sẽ thay thế toàn bộ ví, giao dịch và ngân sách hiện tại bằng dữ liệu mẫu ban đầu.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetConfirm = false
                        viewModel.resetDemoData()
                    }
                ) {
                    Text("Khôi phục", color = finance.expense, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text("Hủy")
                }
            }
        )
    }
}
