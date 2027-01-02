package com.example.data.preferences

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

enum class AppThemeMode(val label: String, val storageValue: String) {
    SYSTEM("Hệ thống", "system"),
    LIGHT("Sáng", "light"),
    DARK("Tối", "dark");

    companion object {
        fun fromStorage(raw: String?): AppThemeMode =
            entries.firstOrNull { it.storageValue == raw } ?: SYSTEM
    }
}

/** Optional dashboard sections, in display order. */
enum class DashboardWidget(val label: String) {
    WALLETS("Ví của tôi"),
    INSIGHTS("Phân tích tháng"),
    BUDGETS("Theo dõi ngân sách"),
    GOALS("Mục tiêu tiết kiệm"),
    RECENT("Giao dịch gần đây")
}

data class EntryDefaults(
    val walletId: Long? = null,
    val expenseCategoryId: Long? = null,
    val incomeCategoryId: Long? = null
)

class UserPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _themeMode = MutableStateFlow(AppThemeMode.fromStorage(prefs.getString(KEY_THEME_MODE, null)))
    val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    private val _autoBackupEnabled = MutableStateFlow(prefs.getBoolean(KEY_AUTO_BACKUP, true))
    val autoBackupEnabled: StateFlow<Boolean> = _autoBackupEnabled.asStateFlow()

    private val _hideBalance = MutableStateFlow(prefs.getBoolean(KEY_HIDE_BALANCE, false))
    val hideBalance: StateFlow<Boolean> = _hideBalance.asStateFlow()

    private val _dashboard = MutableStateFlow(readDashboard())
    /** Visible widgets in the order the user chose. */
    val dashboard: StateFlow<List<DashboardWidget>> = _dashboard.asStateFlow()

    private val _quickAmounts = MutableStateFlow(readQuickAmounts())
    val quickAmounts: StateFlow<List<Long>> = _quickAmounts.asStateFlow()

    private val _entryDefaults = MutableStateFlow(
        EntryDefaults(longOrNull(KEY_LAST_WALLET), longOrNull(KEY_LAST_EXPENSE_CATEGORY), longOrNull(KEY_LAST_INCOME_CATEGORY))
    )
    val entryDefaults: StateFlow<EntryDefaults> = _entryDefaults.asStateFlow()

    private val _syncOwner = MutableStateFlow(prefs.getString(KEY_SYNC_OWNER, null))
    /** UID whose cloud ledger the local data is linked to, or null when sync is off. */
    val syncOwner: StateFlow<String?> = _syncOwner.asStateFlow()

    private val _lastSyncAt = MutableStateFlow(prefs.getLong(KEY_LAST_SYNC_AT, 0L))
    val lastSyncAt: StateFlow<Long> = _lastSyncAt.asStateFlow()

    /** Random per-install identifier; says nothing about the person or the hardware. */
    val deviceId: String = prefs.getString(KEY_DEVICE_ID, null)
        ?: UUID.randomUUID().toString().also { edit { putString(KEY_DEVICE_ID, it) } }

    fun setThemeMode(mode: AppThemeMode) {
        edit { putString(KEY_THEME_MODE, mode.storageValue) }
        _themeMode.value = mode
    }

    fun setAutoBackupEnabled(enabled: Boolean) {
        edit { putBoolean(KEY_AUTO_BACKUP, enabled) }
        _autoBackupEnabled.value = enabled
    }

    fun setHideBalance(hide: Boolean) {
        edit { putBoolean(KEY_HIDE_BALANCE, hide) }
        _hideBalance.value = hide
    }

    fun setDashboard(widgets: List<DashboardWidget>) {
        edit { putString(KEY_DASHBOARD, widgets.joinToString(",") { it.name }) }
        _dashboard.value = widgets
    }

    fun setQuickAmounts(amounts: List<Long>) {
        edit { putString(KEY_QUICK_AMOUNTS, amounts.joinToString(",")) }
        _quickAmounts.value = amounts
    }

    fun setEntryDefaults(defaults: EntryDefaults) {
        edit {
            putLong(KEY_LAST_WALLET, defaults.walletId ?: 0L)
            putLong(KEY_LAST_EXPENSE_CATEGORY, defaults.expenseCategoryId ?: 0L)
            putLong(KEY_LAST_INCOME_CATEGORY, defaults.incomeCategoryId ?: 0L)
        }
        _entryDefaults.value = defaults
    }

    // Backup bookkeeping, per account
    fun knownSnapshotId(uid: String): String? = prefs.getString("$KEY_KNOWN_SNAPSHOT$uid", null)
    fun setKnownSnapshotId(uid: String, snapshotId: String) = edit { putString("$KEY_KNOWN_SNAPSHOT$uid", snapshotId) }

    /** Snapshots that were started but never became the active backup; cleaned up on the next run. */
    fun abandonedSnapshots(uid: String): Set<String> = prefs.getStringSet("$KEY_ABANDONED$uid", emptySet()).orEmpty().toSet()
    fun setAbandonedSnapshots(uid: String, ids: Set<String>) = edit { putStringSet("$KEY_ABANDONED$uid", ids) }

    // Sync bookkeeping
    var syncCursorJson: String?
        get() = prefs.getString(KEY_SYNC_CURSOR, null)
        set(value) = edit { putString(KEY_SYNC_CURSOR, value) }

    fun setSyncOwner(uid: String?) {
        // commit, not apply: the link must never outlive a crash in a different state than the database.
        prefs.edit().putString(KEY_SYNC_OWNER, uid).remove(KEY_SYNC_CURSOR).commit()
        _syncOwner.value = uid
    }

    fun setLastSyncAt(at: Long) {
        edit { putLong(KEY_LAST_SYNC_AT, at) }
        _lastSyncAt.value = at
    }

    private fun readDashboard(): List<DashboardWidget> {
        val raw = prefs.getString(KEY_DASHBOARD, null) ?: return DashboardWidget.entries
        return raw.split(",").mapNotNull { name -> DashboardWidget.entries.firstOrNull { it.name == name } }
    }

    private fun readQuickAmounts(): List<Long> =
        prefs.getString(KEY_QUICK_AMOUNTS, null)?.split(",")?.mapNotNull { it.toLongOrNull() }?.takeIf { it.isNotEmpty() }
            ?: DEFAULT_QUICK_AMOUNTS

    private fun longOrNull(key: String): Long? = prefs.getLong(key, 0L).takeIf { it != 0L }

    private inline fun edit(block: SharedPreferences.Editor.() -> Unit) = prefs.edit().apply(block).apply()

    companion object {
        val DEFAULT_QUICK_AMOUNTS = listOf(20_000L, 50_000L, 100_000L, 500_000L)
        private const val PREFS_NAME = "so_thu_chi_prefs"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_AUTO_BACKUP = "auto_backup_enabled"
        private const val KEY_HIDE_BALANCE = "hide_balance"
        private const val KEY_DASHBOARD = "dashboard_widgets"
        private const val KEY_QUICK_AMOUNTS = "quick_amounts"
        private const val KEY_LAST_WALLET = "last_wallet"
        private const val KEY_LAST_EXPENSE_CATEGORY = "last_expense_category"
        private const val KEY_LAST_INCOME_CATEGORY = "last_income_category"
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_KNOWN_SNAPSHOT = "known_snapshot_"
        private const val KEY_ABANDONED = "abandoned_snapshots_"
        private const val KEY_SYNC_OWNER = "sync_owner_uid"
        private const val KEY_SYNC_CURSOR = "sync_cursor"
        private const val KEY_LAST_SYNC_AT = "last_sync_at"
    }
}
