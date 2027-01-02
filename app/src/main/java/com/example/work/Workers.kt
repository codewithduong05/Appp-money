package com.example.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.SoThuChiApplication
import com.example.data.cloud.CloudException
import java.util.concurrent.TimeUnit

private const val MAX_ATTEMPTS = 5
private val ONLINE = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

/** Exchanges changes with the cloud ledger once the network is available. */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as SoThuChiApplication).container
        val cloud = container.cloud ?: return Result.success()
        val uid = container.auth.currentUid ?: return Result.success()
        if (container.preferences.syncOwner.value != uid) return Result.success()
        return runBounded(runAttemptCount) { cloud.sync.sync(uid) }
    }
}

/** At most one automatic backup per day, and never over a backup made by another device. */
class BackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as SoThuChiApplication).container
        val cloud = container.cloud ?: return Result.success()
        val uid = container.auth.currentUid ?: return Result.success()
        // Only keeps an existing choice up to date: the first backup of a device is always made by hand.
        if (!container.preferences.autoBackupEnabled.value || container.preferences.knownSnapshotId(uid) == null) {
            return Result.success()
        }
        return runBounded(runAttemptCount) { cloud.backup.backup(uid, replaceForeign = false) }
    }
}

/** Records due recurring transactions even when the app is not opened. Works offline. */
class RecurringWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as SoThuChiApplication).container
        if (container.finance.generateDueRecurring() > 0) container.scheduler.requestSync()
        return Result.success()
    }
}

private suspend fun runBounded(attempt: Int, block: suspend () -> Unit): androidx.work.ListenableWorker.Result = try {
    block()
    androidx.work.ListenableWorker.Result.success()
} catch (e: CloudException) {
    if (e.retryable && attempt < MAX_ATTEMPTS - 1) androidx.work.ListenableWorker.Result.retry()
    else androidx.work.ListenableWorker.Result.failure()
}

class WorkScheduler(private val context: Context) {
    private val workManager get() = WorkManager.getInstance(context)

    /** Coalesces a burst of edits: each new request replaces the one still waiting. Sync is safe to interrupt. */
    fun requestSync(delaySeconds: Long = 5) {
        workManager.enqueueUniqueWork(
            "ledger-sync",
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(ONLINE)
                .setInitialDelay(delaySeconds, TimeUnit.SECONDS)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
        )
    }

    fun schedulePeriodicWork() {
        workManager.enqueueUniquePeriodicWork(
            "recurring", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<RecurringWorker>(12, TimeUnit.HOURS).build()
        )
        workManager.enqueueUniquePeriodicWork(
            "ledger-sync-periodic", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<SyncWorker>(6, TimeUnit.HOURS).setConstraints(ONLINE).build()
        )
        workManager.enqueueUniquePeriodicWork(
            "daily-backup", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<BackupWorker>(24, TimeUnit.HOURS).setConstraints(ONLINE).build()
        )
    }
}
