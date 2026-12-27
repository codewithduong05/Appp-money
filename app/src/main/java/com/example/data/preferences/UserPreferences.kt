package com.example.data.preferences

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AppThemeMode(val label: String, val storageValue: String) {
    SYSTEM("Hệ thống", "system"),
    LIGHT("Sáng", "light"),
    DARK("Tối", "dark");

    companion object {
        fun fromStorage(raw: String?): AppThemeMode =
            entries.firstOrNull { it.storageValue == raw } ?: SYSTEM
    }
}

class UserPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _themeMode = MutableStateFlow(
        AppThemeMode.fromStorage(prefs.getString(KEY_THEME_MODE, AppThemeMode.SYSTEM.storageValue))
    )
    val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    private val _autoBackupEnabled = MutableStateFlow(prefs.getBoolean(KEY_AUTO_BACKUP, true))
    val autoBackupEnabled: StateFlow<Boolean> = _autoBackupEnabled.asStateFlow()

    private val _lastSyncEpochMs = MutableStateFlow(prefs.getLong(KEY_LAST_SYNC_MS, 0L))
    val lastSyncEpochMs: StateFlow<Long> = _lastSyncEpochMs.asStateFlow()

    fun setThemeMode(mode: AppThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.storageValue).apply()
        _themeMode.value = mode
    }

    fun setAutoBackupEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_BACKUP, enabled).apply()
        _autoBackupEnabled.value = enabled
    }

    fun setLastSyncEpochMs(epochMs: Long) {
        prefs.edit().putLong(KEY_LAST_SYNC_MS, epochMs).apply()
        _lastSyncEpochMs.value = epochMs
    }

    companion object {
        private const val PREFS_NAME = "so_thu_chi_prefs"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_AUTO_BACKUP = "auto_backup_enabled"
        private const val KEY_LAST_SYNC_MS = "last_sync_epoch_ms"
    }
}
