package com.example.data.backup

import com.example.data.cloud.CloudException
import com.example.data.cloud.FirestoreGateway
import com.example.data.cloud.toCloudException
import com.example.data.db.AppDatabase
import com.example.data.model.RecordKind
import com.example.data.preferences.UserPreferences
import com.example.data.repository.FinanceRepository
import com.example.data.repository.LedgerSnapshot
import com.example.data.repository.SnapshotCounts
import com.example.domain.ValidationException
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import java.util.UUID

data class BackupMeta(
    /** Null for backups written by app versions before 2.0. */
    val snapshotId: String?,
    val deviceName: String,
    val deviceId: String?,
    val counts: SnapshotCounts,
    val schemaVersion: Int,
    val completedAt: Long
) {
    /** Identifies this exact backup, also when it predates snapshot ids. */
    val key: String get() = snapshotId ?: "legacy-$completedAt"
}

sealed interface BackupOutcome {
    data class Done(val meta: BackupMeta) : BackupOutcome
    /** The cloud holds a backup this device did not make and has not restored; replacing it needs a decision. */
    data class WouldReplace(val existing: BackupMeta) : BackupOutcome
}

data class CloudProgress(val step: String, val done: Int, val total: Int)

/** A downloaded, validated backup that has not been applied yet. */
data class RestoreCandidate(
    val meta: BackupMeta,
    val snapshot: LedgerSnapshot,
    val warnings: List<String>,
    val localCounts: SnapshotCounts
)

/**
 * Point-in-time cloud backup below users/{uid}.
 *
 * Firestore cannot write a whole ledger atomically, so each backup writes its records under a new
 * snapshot id, next to the previous ones. Only when the server confirms that every record arrived
 * does one final write point meta/backup at the new snapshot. Until then the previous backup stays
 * complete and active, whatever happens to the network.
 */
class CloudBackupRepository(
    private val gateway: FirestoreGateway,
    private val finance: FinanceRepository,
    private val preferences: UserPreferences,
    private val safetyCopies: SafetyCopies,
    private val deviceName: String
) {
    private val mutex = Mutex()

    private fun collection(uid: String, kind: RecordKind) =
        gateway.userRoot(uid).collection(COLLECTIONS.getValue(kind))

    private fun metaRef(uid: String) = gateway.userRoot(uid).collection("meta").document("backup")

    suspend fun fetchMeta(uid: String): BackupMeta? = gateway.get(metaRef(uid)).toMeta()

    suspend fun backup(
        uid: String,
        replaceForeign: Boolean,
        onProgress: (CloudProgress) -> Unit = {}
    ): BackupOutcome = exclusively {
        onProgress(CloudProgress("Đang kiểm tra bản sao lưu hiện có", 0, 0))
        val existing = fetchMeta(uid)
        val snapshot = finance.readSnapshot()
        if (existing != null && !replaceForeign) {
            val isOurs = existing.key == preferences.knownSnapshotId(uid)
            val wouldEraseHistory = snapshot.transactions.isEmpty() && existing.counts.transactions > 0
            if (!isOurs || wouldEraseHistory) return@exclusively BackupOutcome.WouldReplace(existing)
        }

        val snapshotId = UUID.randomUUID().toString().take(13)
        preferences.setAbandonedSnapshots(uid, preferences.abandonedSnapshots(uid) + snapshotId)

        val writes = SnapshotCodec.encode(snapshot).flatMap { (kind, rows) ->
            rows.map { row ->
                val id = "${snapshotId}_${kind.name.first().lowercase()}_${row["localId"]}"
                collection(uid, kind).document(id) to row + mapOf(
                    "userId" to uid,
                    "snapshotId" to snapshotId,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            }
        }
        var done = 0
        writes.chunked(FirestoreGateway.WRITE_CHUNK).forEach { chunk ->
            onProgress(CloudProgress("Đang tải dữ liệu lên", done, writes.size))
            gateway.transaction { tx -> chunk.forEach { (ref, data) -> tx.set(ref, data) } }
            done += chunk.size
        }

        onProgress(CloudProgress("Đang kiểm tra dữ liệu trên máy chủ", done, writes.size))
        val stored = countRecords(uid, snapshotId)
        if (stored != snapshot.counts) {
            throw CloudException("Bản sao lưu chưa đầy đủ trên máy chủ. Bản sao lưu cũ vẫn được giữ nguyên.", retryable = true)
        }

        val counts = snapshot.counts
        gateway.transaction { tx ->
            val current = tx.get(metaRef(uid))
            if (current.getString("snapshotId") != existing?.snapshotId || current.exists() != (existing != null)) {
                throw CloudException("Một thiết bị khác vừa sao lưu. Vui lòng thử lại.", retryable = false)
            }
            tx.set(
                metaRef(uid),
                mapOf(
                    "userId" to uid,
                    "deviceName" to deviceName,
                    "deviceId" to preferences.deviceId,
                    "snapshotId" to snapshotId,
                    "walletCount" to counts.wallets,
                    "categoryCount" to counts.categories,
                    "transactionCount" to counts.transactions,
                    "budgetCount" to counts.budgets,
                    "recurringCount" to counts.recurring,
                    "goalCount" to counts.goals,
                    "templateCount" to counts.templates,
                    "appSchemaVersion" to AppDatabase.SCHEMA_VERSION,
                    "createdAt" to (current.getTimestamp("createdAt") ?: FieldValue.serverTimestamp()),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }
        val confirmed = fetchMeta(uid)
        if (confirmed?.snapshotId != snapshotId) {
            throw CloudException("Máy chủ chưa xác nhận bản sao lưu. Vui lòng thử lại.", retryable = true)
        }
        preferences.setKnownSnapshotId(uid, snapshotId)

        onProgress(CloudProgress("Đang dọn bản sao lưu cũ", done, writes.size))
        removeSupersededSnapshots(uid, snapshotId, existing)
        BackupOutcome.Done(confirmed)
    }

    /** Step 1 of a restore: download everything into memory and validate it. Changes nothing. */
    suspend fun prepareRestore(uid: String, onProgress: (CloudProgress) -> Unit = {}): RestoreCandidate = exclusively {
        val meta = fetchMeta(uid) ?: throw CloudException("Tài khoản này chưa có bản sao lưu nào.", retryable = false)
        if (meta.schemaVersion > AppDatabase.SCHEMA_VERSION) {
            throw CloudException("Bản sao lưu được tạo bởi phiên bản mới hơn. Vui lòng cập nhật ứng dụng.", retryable = false)
        }
        var loaded = 0
        val records = RecordKind.entries.associateWith { kind ->
            val source = collection(uid, kind)
            val documents = if (meta.snapshotId == null) {
                // The old format had no snapshot id; skip records of a newer backup that never completed.
                gateway.readAll(source).filter { it.getString("snapshotId") == null }
            } else {
                gateway.readAll(source.whereEqualTo("snapshotId", meta.snapshotId)) { count ->
                    onProgress(CloudProgress("Đang tải bản sao lưu", loaded + count, meta.counts.total))
                }
            }
            loaded += documents.size
            documents.map { it.data.orEmpty() }
        }
        onProgress(CloudProgress("Đang kiểm tra dữ liệu", loaded, meta.counts.total))
        val downloaded = SnapshotCodec.decode(records)
        val warnings = mutableListOf<String>()
        if (downloaded.counts != meta.counts) {
            val detail = "có ${downloaded.counts.describe()}, cần ${meta.counts.describe()}"
            // A 2.0 backup is only activated once complete, so this means records were lost afterwards.
            if (meta.snapshotId != null) throw CloudException("Bản sao lưu không đầy đủ ($detail).", retryable = false)
            warnings += "Bản sao lưu của phiên bản cũ không khớp số lượng đã ghi: $detail."
        }
        val result = SnapshotValidator.validate(downloaded)
        RestoreCandidate(meta, result.snapshot, warnings + result.warnings, finance.readSnapshot().counts)
    }

    /** Step 2, after the user confirmed: keep a local safety copy, then swap the data in one transaction. */
    suspend fun applyRestore(uid: String, candidate: RestoreCandidate) = exclusively {
        safetyCopies.save(finance.readSnapshot())
        finance.replaceWithSnapshot(candidate.snapshot)
        preferences.setKnownSnapshotId(uid, candidate.meta.key)
    }

    private suspend fun countRecords(uid: String, snapshotId: String): SnapshotCounts {
        val counts = RecordKind.entries.associateWith { kind ->
            gateway.attempt {
                collection(uid, kind).whereEqualTo("snapshotId", snapshotId).count().get(AggregateSource.SERVER).await().count.toInt()
            }
        }
        return SnapshotCounts(
            counts.getValue(RecordKind.WALLET), counts.getValue(RecordKind.CATEGORY),
            counts.getValue(RecordKind.TRANSACTION), counts.getValue(RecordKind.BUDGET),
            counts.getValue(RecordKind.RECURRING), counts.getValue(RecordKind.GOAL), counts.getValue(RecordKind.TEMPLATE)
        )
    }

    /** The new backup is already safe here, so a failure only leaves garbage for the next run to collect. */
    private suspend fun removeSupersededSnapshots(uid: String, active: String, previous: BackupMeta?) {
        val obsolete = (preferences.abandonedSnapshots(uid) + listOfNotNull(previous?.snapshotId)) - active
        preferences.setAbandonedSnapshots(uid, obsolete)
        try {
            val stale = mutableListOf<DocumentReference>()
            RecordKind.entries.forEach { kind ->
                obsolete.forEach { id ->
                    stale += gateway.readAll(collection(uid, kind).whereEqualTo("snapshotId", id)).map { it.reference }
                }
                if (previous != null && previous.snapshotId == null) {
                    stale += gateway.readAll(collection(uid, kind)).filter { it.getString("snapshotId") == null }.map { it.reference }
                }
            }
            stale.chunked(FirestoreGateway.WRITE_CHUNK).forEach { chunk ->
                gateway.transaction { tx -> chunk.forEach { tx.delete(it) } }
            }
            preferences.setAbandonedSnapshots(uid, emptySet())
        } catch (e: CloudException) {
            // Retried by the next backup.
        }
    }

    private suspend fun <T> exclusively(block: suspend () -> T): T {
        if (!mutex.tryLock()) throw CloudException("Một thao tác sao lưu khác đang chạy.", retryable = true)
        try {
            return block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: CorruptRecordException) {
            throw ValidationException(e.message + " Dữ liệu trên máy không bị thay đổi.")
        } catch (e: Exception) {
            throw e.toCloudException()
        } finally {
            mutex.unlock()
        }
    }

    private fun DocumentSnapshot.toMeta(): BackupMeta? {
        if (!exists()) return null
        fun count(name: String) = getLong(name)?.toInt() ?: 0
        return BackupMeta(
            snapshotId = getString("snapshotId"),
            deviceName = getString("deviceName") ?: "Android",
            deviceId = getString("deviceId"),
            counts = SnapshotCounts(
                count("walletCount"), count("categoryCount"), count("transactionCount"), count("budgetCount"),
                count("recurringCount"), count("goalCount"), count("templateCount")
            ),
            schemaVersion = count("appSchemaVersion"),
            completedAt = getTimestamp("updatedAt")?.toDate()?.time ?: 0L
        )
    }

    private companion object {
        val COLLECTIONS = mapOf(
            RecordKind.WALLET to "wallets",
            RecordKind.CATEGORY to "categories",
            RecordKind.TRANSACTION to "transactions",
            RecordKind.BUDGET to "budgets",
            RecordKind.RECURRING to "recurring",
            RecordKind.GOAL to "goals",
            RecordKind.TEMPLATE to "templates"
        )
    }
}
