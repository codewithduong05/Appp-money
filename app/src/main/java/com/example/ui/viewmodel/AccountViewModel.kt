package com.example.ui.viewmodel

import android.app.Activity
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.auth.AuthState
import com.example.data.backup.BackupMeta
import com.example.data.backup.BackupOutcome
import com.example.data.backup.RestoreCandidate
import com.example.data.cloud.CloudException
import com.example.data.backup.CloudProgress
import com.example.data.cloud.observeOnline
import com.example.data.model.SyncConflictEntity
import com.example.data.model.SyncState
import com.example.data.sync.LinkCheck
import com.example.data.sync.LinkMode
import com.example.data.sync.SyncReport
import com.example.domain.ValidationException
import com.example.ui.util.formatShortDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class CloudTask(val label: String) {
    BACKUP("Đang sao lưu"),
    RESTORE("Đang khôi phục"),
    SYNC("Đang đồng bộ"),
    LINK("Đang bật đồng bộ")
}

data class AccountNotice(val message: String, val isError: Boolean, val retry: CloudTask? = null)

data class AccountUiState(
    val auth: AuthState = AuthState.Unauthenticated,
    val isOnline: Boolean = true,
    val task: CloudTask? = null,
    val progress: CloudProgress? = null,
    val notice: AccountNotice? = null,
    /** False until the server answered; "no backup" is only shown when it is known to be true. */
    val backupKnown: Boolean = false,
    val backup: BackupMeta? = null,
    /** The cloud backup is one this device neither made nor restored. */
    val backupIsForeign: Boolean = false,
    val autoBackup: Boolean = true,
    /** Waiting for the user to allow replacing this cloud backup. */
    val confirmReplace: BackupMeta? = null,
    /** Downloaded and validated, waiting for the user's confirmation. */
    val restorePreview: RestoreCandidate? = null,
    val syncEnabled: Boolean = false,
    /** Local data is linked to a different account than the one signed in. */
    val linkedToOtherAccount: Boolean = false,
    val askLinkMode: Boolean = false,
    val lastSyncAt: Long = 0L,
    val pendingChanges: Int = 0,
    val failedChanges: Int = 0,
    val conflicts: List<SyncConflictEntity> = emptyList()
) {
    val user: AuthState.Authenticated? get() = auth as? AuthState.Authenticated
    val isBusy: Boolean get() = task != null

    /** True only when the server confirmed a current copy, never merely because someone is signed in. */
    val isProtected: Boolean
        get() = user != null && !isBusy && if (syncEnabled) pendingChanges == 0 && lastSyncAt > 0L else backup != null && !backupIsForeign

    val summary: String
        get() = when {
            auth is AuthState.Error -> "Lỗi đăng nhập"
            user == null -> "Chưa sao lưu đám mây"
            task != null -> task.label + "..."
            syncEnabled && failedChanges > 0 -> "$failedChanges lỗi đồng bộ"
            syncEnabled && pendingChanges > 0 -> "$pendingChanges chờ đồng bộ"
            syncEnabled && lastSyncAt > 0L -> "Đã đồng bộ ${formatShortDate(lastSyncAt).take(5)}"
            !isOnline -> "Ngoại tuyến"
            !backupKnown -> "Chưa rõ bản sao lưu"
            backup == null -> "Chưa có bản sao lưu"
            backupIsForeign -> "Có bản cần khôi phục"
            else -> "Đã sao lưu ${formatShortDate(backup.completedAt).take(5)}"
        }
}

class AccountViewModel(private val container: AppContainer) : ViewModel() {
    private val auth = container.auth
    private val cloud = container.cloud
    private val preferences = container.preferences

    private val local = MutableStateFlow(AccountUiState(auth = auth.state.value))

    private data class SyncInfo(
        val owner: String?, val lastSyncAt: Long, val counts: Map<String, Int>, val conflicts: List<SyncConflictEntity>
    )

    private val syncInfo = combine(
        preferences.syncOwner,
        preferences.lastSyncAt,
        container.syncDao.observeStateCounts().map { rows -> rows.associate { it.state to it.count } },
        container.syncDao.observeOpenConflicts(),
        ::SyncInfo
    )

    val uiState: StateFlow<AccountUiState> = combine(
        local, auth.state, observeOnline(container.context), preferences.autoBackupEnabled, syncInfo
    ) { state, authState, online, autoBackup, sync ->
        val uid = (authState as? AuthState.Authenticated)?.uid
        val enabled = uid != null && sync.owner == uid
        state.copy(
            auth = authState,
            isOnline = online,
            autoBackup = autoBackup,
            syncEnabled = enabled,
            linkedToOtherAccount = uid != null && sync.owner != null && sync.owner != uid,
            lastSyncAt = sync.lastSyncAt,
            pendingChanges = if (enabled) sync.counts.filterKeys { it != SyncState.SYNCED.name }.values.sum() else 0,
            failedChanges = if (enabled) sync.counts[SyncState.FAILED.name] ?: 0 else 0,
            conflicts = sync.conflicts
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), local.value)

    init {
        viewModelScope.launch { auth.verifySession() }
        viewModelScope.launch {
            auth.state.map { (it as? AuthState.Authenticated)?.uid }.distinctUntilChanged().collect { uid ->
                // Nothing of the previous account may stay visible, or be confirmed, under the next one.
                local.update { AccountUiState(task = it.task, progress = it.progress) }
                if (uid != null) {
                    refreshBackupInfo()
                    if (preferences.syncOwner.value == uid) container.scheduler.requestSync()
                }
            }
        }
    }

    // region Account

    fun signIn(activity: Activity) {
        viewModelScope.launch { auth.signIn(activity) }
    }

    /** Ends the session. Local data, the cloud backup and the sync link all stay as they are. */
    fun signOut(context: Context) {
        viewModelScope.launch { auth.signOut(context.applicationContext) }
    }

    fun dismissAuthError() = auth.dismissError()
    fun dismissNotice() = local.update { it.copy(notice = null) }

    // endregion
    // region Backup and restore

    fun refreshBackupInfo() {
        val uid = auth.currentUid ?: return
        val service = cloud?.backup ?: return
        viewModelScope.launch {
            try {
                showBackup(uid, service.fetchMeta(uid))
            } catch (e: CloudException) {
                // Not knowing is not an error to report: the screen says that the state is unknown.
                local.update { it.copy(backupKnown = false) }
            }
        }
    }

    private fun showBackup(uid: String, meta: BackupMeta?) {
        if (auth.currentUid != uid) return
        local.update {
            it.copy(
                backupKnown = true,
                backup = meta,
                backupIsForeign = meta != null && meta.key != preferences.knownSnapshotId(uid)
            )
        }
    }

    fun setAutoBackup(enabled: Boolean) = preferences.setAutoBackupEnabled(enabled)

    fun backupNow(replaceForeign: Boolean = false) = run(CloudTask.BACKUP) { uid ->
        local.update { it.copy(confirmReplace = null) }
        val outcome = cloud!!.backup.backup(uid, replaceForeign) { progress ->
            local.update { it.copy(progress = progress) }
        }
        when (outcome) {
            is BackupOutcome.Done -> {
                showBackup(uid, outcome.meta)
                AccountNotice("Sao lưu thành công: ${outcome.meta.counts.describe()}", isError = false)
            }
            is BackupOutcome.WouldReplace -> {
                showBackup(uid, outcome.existing)
                local.update { it.copy(confirmReplace = outcome.existing) }
                null
            }
        }
    }

    fun cancelReplace() = local.update { it.copy(confirmReplace = null) }

    fun prepareRestore() = run(CloudTask.RESTORE) { uid ->
        val candidate = cloud!!.backup.prepareRestore(uid) { progress -> local.update { it.copy(progress = progress) } }
        if (auth.currentUid == uid) local.update { it.copy(restorePreview = candidate) }
        null
    }

    fun cancelRestore() = local.update { it.copy(restorePreview = null) }

    fun confirmRestore(onRestored: () -> Unit) {
        val candidate = local.value.restorePreview ?: return
        local.update { it.copy(restorePreview = null) }
        run(CloudTask.RESTORE) { uid ->
            cloud!!.backup.applyRestore(uid, candidate)
            showBackup(uid, candidate.meta)
            onRestored()
            AccountNotice(
                "Đã khôi phục ${candidate.snapshot.counts.describe()}. Dữ liệu cũ được giữ trong Cài đặt › Bản dự phòng trên máy.",
                isError = false
            )
        }
    }

    // endregion
    // region Synchronization

    fun enableSync() = run(CloudTask.LINK) { uid ->
        when (cloud!!.sync.checkLink(uid)) {
            LinkCheck.ALREADY_LINKED -> cloud.sync.sync(uid).toNotice()
            LinkCheck.CLOUD_EMPTY -> cloud.sync.link(uid, LinkMode.USE_DEVICE).toNotice()
            // Even an empty device can hold categories the user made, so merging is the safe default.
            LinkCheck.DEVICE_EMPTY -> cloud.sync.link(uid, LinkMode.MERGE).toNotice()
            LinkCheck.NEEDS_DECISION -> {
                local.update { it.copy(askLinkMode = true) }
                null
            }
        }
    }

    fun linkWith(mode: LinkMode) {
        local.update { it.copy(askLinkMode = false) }
        run(CloudTask.LINK) { uid -> cloud!!.sync.link(uid, mode).toNotice() }
    }

    fun cancelLink() = local.update { it.copy(askLinkMode = false) }

    fun disableSync() = run(CloudTask.SYNC) {
        cloud!!.sync.unlink()
        AccountNotice("Đã tắt đồng bộ trên máy này. Dữ liệu trên máy và trên đám mây được giữ nguyên.", isError = false)
    }

    fun syncNow() = run(CloudTask.SYNC) { uid -> cloud!!.sync.sync(uid).toNotice() }

    fun restoreConflict(id: Long) = resolve { cloud!!.sync.restoreDiscarded(id); container.scheduler.requestSync() }
    fun acceptConflict(id: Long) = resolve { cloud!!.sync.acknowledgeConflict(id) }

    private fun resolve(block: suspend () -> Unit) {
        if (cloud == null) return
        viewModelScope.launch {
            try {
                block()
            } catch (e: CloudException) {
                local.update { it.copy(notice = AccountNotice(e.message, isError = true)) }
            }
        }
    }

    private fun SyncReport.toNotice() = AccountNotice(
        buildString {
            append("Đồng bộ xong: nhận $received, gửi $sent thay đổi")
            if (conflicts > 0) append(", $conflicts xung đột cần xem lại")
            if (failed > 0) append(", $failed bản ghi chưa gửi được")
        },
        isError = failed > 0
    )

    // endregion

    /** Runs one cloud operation at a time. Success is only ever reported by [block] itself. */
    private fun run(task: CloudTask, block: suspend (uid: String) -> AccountNotice?) {
        val uid = auth.currentUid ?: return
        if (cloud == null || local.value.isBusy) return
        local.update { it.copy(task = task, progress = null, notice = null) }
        viewModelScope.launch {
            val notice = try {
                block(uid)
            } catch (e: CloudException) {
                AccountNotice(e.message, isError = true, retry = task.takeIf { e.retryable })
            } catch (e: ValidationException) {
                AccountNotice(e.message, isError = true)
            } finally {
                local.update { it.copy(task = null, progress = null) }
            }
            // The outcome belongs to the account that started it.
            if (auth.currentUid == uid) local.update { it.copy(notice = notice) }
        }
    }

    fun retry(task: CloudTask) {
        when (task) {
            CloudTask.BACKUP -> backupNow()
            CloudTask.RESTORE -> prepareRestore()
            CloudTask.SYNC -> syncNow()
            CloudTask.LINK -> enableSync()
        }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = AccountViewModel(container) as T
    }
}
