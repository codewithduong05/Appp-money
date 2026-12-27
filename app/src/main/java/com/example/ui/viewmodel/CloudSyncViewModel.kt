package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.cloud.CloudBackupRepository
import com.example.data.cloud.CloudBackupSummary
import com.example.data.preferences.UserPreferences
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class CloudSyncUiState(
    val signedInUid: String? = null,
    val signedInEmail: String? = null,
    val isSyncing: Boolean = false,
    val isRestoring: Boolean = false,
    val autoBackupEnabled: Boolean = true,
    val lastLocalSyncMs: Long = 0L,
    val cloudSummary: CloudBackupSummary? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

class CloudSyncViewModel(
    private val cloudRepository: CloudBackupRepository,
    private val preferences: UserPreferences
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        CloudSyncUiState(
            autoBackupEnabled = preferences.autoBackupEnabled.value,
            lastLocalSyncMs = preferences.lastSyncEpochMs.value
        )
    )
    val uiState: StateFlow<CloudSyncUiState> = _uiState.asStateFlow()

    private var summaryJob: Job? = null
    private var autoBackupJob: Job? = null

    init {
        viewModelScope.launch {
            preferences.autoBackupEnabled.collect { enabled ->
                _uiState.update { it.copy(autoBackupEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            preferences.lastSyncEpochMs.collect { ms ->
                _uiState.update { it.copy(lastLocalSyncMs = ms) }
            }
        }
    }

    fun attachUser(uid: String?, email: String?) {
        if (uid.isNullOrBlank()) {
            detachListeners()
            _uiState.update {
                it.copy(
                    signedInUid = null,
                    signedInEmail = null,
                    cloudSummary = null,
                    isSyncing = false,
                    isRestoring = false,
                    errorMessage = null
                )
            }
            return
        }

        if (_uiState.value.signedInUid == uid && summaryJob?.isActive == true) {
            return
        }

        detachListeners()
        _uiState.update {
            it.copy(
                signedInUid = uid,
                signedInEmail = email,
                errorMessage = null
            )
        }

        summaryJob = viewModelScope.launch {
            cloudRepository.observeBackupSummary(uid)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (Firebase.auth.currentUser?.uid == uid) {
                        val rootError = firestoreError ?: error
                        Log.w("CloudSync", "Failed to observe backup summary: ${rootError.message}")
                        _uiState.update {
                            it.copy(errorMessage = "Không thể tải trạng thái sao lưu. Kiểm tra kết nối mạng.")
                        }
                    }
                }
                .collect { summary ->
                    _uiState.update {
                        it.copy(
                            cloudSummary = summary,
                            errorMessage = null
                        )
                    }
                    summary?.updatedAt?.toDate()?.time?.let { cloudMs ->
                        if (cloudMs > preferences.lastSyncEpochMs.value) {
                            preferences.setLastSyncEpochMs(cloudMs)
                        }
                    }
                }
        }
    }

    suspend fun detachListenersForSignOut() {
        withContext(NonCancellable) {
            detachListeners()
            _uiState.update {
                it.copy(
                    signedInUid = null,
                    signedInEmail = null,
                    cloudSummary = null,
                    isSyncing = false,
                    isRestoring = false
                )
            }
        }
    }

    private fun detachListeners() {
        summaryJob?.cancel()
        summaryJob = null
        autoBackupJob?.cancel()
        autoBackupJob = null
    }

    fun setAutoBackupEnabled(enabled: Boolean) {
        preferences.setAutoBackupEnabled(enabled)
    }

    fun clearMessages() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    fun scheduleAutoBackupIfNeeded() {
        val state = _uiState.value
        if (state.signedInUid.isNullOrBlank() || !state.autoBackupEnabled) return
        if (state.isRestoring) return
        autoBackupJob?.cancel()
        autoBackupJob = viewModelScope.launch {
            delay(2500L)
            if (_uiState.value.signedInUid != null && _uiState.value.autoBackupEnabled && !_uiState.value.isSyncing) {
                backupNow(silent = true)
            }
        }
    }

    fun backupNow(silent: Boolean = false) {
        val uid = Firebase.auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            if (!silent) {
                _uiState.update { it.copy(errorMessage = "Vui lòng đăng nhập Google trước khi sao lưu.") }
            }
            return
        }
        if (_uiState.value.isSyncing || _uiState.value.isRestoring) return

        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, errorMessage = null, statusMessage = if (silent) it.statusMessage else null) }
            val result = cloudRepository.uploadBackup()
            result.fold(
                onSuccess = { summary ->
                    val now = System.currentTimeMillis()
                    preferences.setLastSyncEpochMs(now)
                    _uiState.update {
                        it.copy(
                            isSyncing = false,
                            cloudSummary = summary,
                            lastLocalSyncMs = now,
                            statusMessage = if (silent) null else "Đã sao lưu ${summary.transactionCount} giao dịch lên Google!"
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isSyncing = false,
                            errorMessage = if (silent) null else (err.localizedMessage ?: "Sao lưu thất bại. Vui lòng thử lại.")
                        )
                    }
                }
            )
        }
    }

    fun restoreFromCloud(onRestored: () -> Unit = {}) {
        val uid = Firebase.auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            _uiState.update { it.copy(errorMessage = "Vui lòng đăng nhập Google để khôi phục dữ liệu.") }
            return
        }
        if (_uiState.value.isSyncing || _uiState.value.isRestoring) return

        viewModelScope.launch {
            _uiState.update { it.copy(isRestoring = true, errorMessage = null, statusMessage = null) }
            val result = cloudRepository.downloadAndRestore()
            result.fold(
                onSuccess = { bundle ->
                    val now = System.currentTimeMillis()
                    preferences.setLastSyncEpochMs(now)
                    _uiState.update {
                        it.copy(
                            isRestoring = false,
                            lastLocalSyncMs = now,
                            statusMessage = "Đã khôi phục ${bundle.wallets.size} ví, ${bundle.categories.size} danh mục, ${bundle.transactions.size} giao dịch!"
                        )
                    }
                    onRestored()
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isRestoring = false,
                            errorMessage = err.localizedMessage ?: "Khôi phục thất bại. Vui lòng kiểm tra kết nối mạng."
                        )
                    }
                }
            )
        }
    }

    override fun onCleared() {
        detachListeners()
        super.onCleared()
    }

    class Factory(
        private val cloudRepository: CloudBackupRepository,
        private val preferences: UserPreferences
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CloudSyncViewModel(cloudRepository, preferences) as T
        }
    }
}
