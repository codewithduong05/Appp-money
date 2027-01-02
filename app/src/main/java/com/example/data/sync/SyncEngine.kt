package com.example.data.sync

import android.util.Log
import androidx.room.withTransaction
import com.example.data.backup.LocalArchive.toFields
import com.example.data.backup.SafetyCopies
import com.example.data.cloud.CloudException
import com.example.data.cloud.toCloudException
import com.example.data.db.AppDatabase
import com.example.data.model.RecordKind
import com.example.data.model.SyncConflictEntity
import com.example.data.model.SyncRecordEntity
import com.example.data.model.SyncState
import com.example.data.preferences.UserPreferences
import com.example.data.repository.FinanceRepository
import com.example.ui.util.formatVnd
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

data class SyncReport(val received: Int = 0, val sent: Int = 0, val conflicts: Int = 0, val failed: Int = 0)

/** What the first synchronization of this device should do with data that exists on both sides. */
enum class LinkMode { MERGE, USE_CLOUD, USE_DEVICE }

enum class LinkCheck { ALREADY_LINKED, CLOUD_EMPTY, DEVICE_EMPTY, NEEDS_DECISION }

/**
 * Two-way synchronization between Room, the source of truth for the app, and the cloud ledger.
 *
 * - Every record has a global id and a revision. A write is accepted only if it is based on the
 *   current revision, so two devices can never overwrite each other unnoticed.
 * - Pull always happens before push, and both are idempotent: repeating a sync that was interrupted
 *   at any point neither loses nor duplicates a record.
 * - Wallet balances are never synchronized; they are recomputed from the merged ledger.
 *
 * Conflict policy, applied identically on every device:
 *   same content -> nothing to resolve; edit against deletion -> the edit survives; edit against
 *   edit -> the later edit wins (device id breaks ties) and the other version is stored in
 *   sync_conflicts, from where the user can bring it back.
 */
class SyncEngine(
    private val database: AppDatabase,
    private val finance: FinanceRepository,
    private val remote: SyncRemote,
    private val preferences: UserPreferences,
    private val safetyCopies: SafetyCopies,
    private val now: () -> Long = System::currentTimeMillis
) {
    private val dao = database.financeDao()
    private val syncDao = database.syncDao()
    private val records = LedgerRecords(dao, syncDao)
    private val mutex = Mutex()

    // region Linking

    suspend fun checkLink(uid: String): LinkCheck = guarded {
        when {
            preferences.syncOwner.value == uid -> LinkCheck.ALREADY_LINKED
            !remote.hasData(uid) -> LinkCheck.CLOUD_EMPTY
            dao.countTransactions() == 0 && dao.getWalletLedgers().all { it.balance == 0L } -> LinkCheck.DEVICE_EMPTY
            else -> LinkCheck.NEEDS_DECISION
        }
    }

    /** Connects this device's data to the account. Only ever called for an explicit user choice. */
    suspend fun link(uid: String, mode: LinkMode): SyncReport {
        mutex.withLock {
            guarded {
                safetyCopies.save(finance.readSnapshot())
                syncDao.detachFromRemote()
                syncDao.clearTombstones()
                val pulled = remote.pull(uid, null)
                val cloud = pulled.records
                when (mode) {
                    LinkMode.USE_CLOUD -> {
                        if (cloud.none { it.kind == RecordKind.WALLET && !it.deleted }) {
                            throw CloudException("Dữ liệu đồng bộ trên đám mây đang trống.", retryable = false)
                        }
                        database.withTransaction {
                            finance.clearAll()
                            apply(cloud, emptyList())
                        }
                    }
                    LinkMode.USE_DEVICE -> {
                        database.withTransaction {
                            cloud.forEach { record ->
                                syncDao.findBySyncId(record.syncId)?.let { syncDao.upsert(it.copy(baseRev = record.rev)) }
                            }
                        }
                        val obsolete = cloud.filter { !it.deleted && syncDao.findBySyncId(it.syncId) == null }
                            .map { it.copy(deleted = true, deviceId = preferences.deviceId, clientUpdatedAt = now()) }
                        remote.push(uid, obsolete)
                    }
                    LinkMode.MERGE -> database.withTransaction { adoptMatchingIds(cloud.filterNot { it.deleted }) }
                }
                preferences.setSyncOwner(uid)
                if (mode == LinkMode.MERGE) integrate(uid, cloud)
                preferences.syncCursorJson = StoredCursor.advance(null, pulled.cursor, now())?.toJson()
            }
        }
        return sync(uid)
    }

    /** Stops synchronizing. Local data and the cloud ledger both stay as they are. */
    suspend fun unlink() = mutex.withLock {
        preferences.setSyncOwner(null)
        database.withTransaction {
            syncDao.detachFromRemote()
            syncDao.clearTombstones()
        }
    }

    /**
     * Before a merge: recognises records that are the same thing under different ids, such as the
     * default categories of a fresh install or transactions restored from a pre-2.0 backup.
     */
    private suspend fun adoptMatchingIds(cloud: List<RemoteRecord>) {
        val taken = syncDao.getAll().mapTo(HashSet()) { it.syncId }
        val free = cloud.filter { it.syncId !in taken }.groupBy { it.kind }.mapValues { it.value.toMutableList() }

        suspend fun adopt(kind: RecordKind, localId: Long, matches: (RemoteRecord) -> Boolean) {
            val candidates = free[kind] ?: return
            val row = syncDao.find(kind.name, localId) ?: return
            if (cloud.any { it.syncId == row.syncId }) return
            val match = candidates.firstOrNull(matches) ?: return
            candidates.remove(match)
            syncDao.delete(kind.name, localId)
            // Edit time 0: the cloud version is the established one and wins if the contents differ.
            syncDao.upsert(row.copy(syncId = match.syncId, updatedAt = 0L))
        }

        fun sameName(a: Any?, b: String) = (a as? String)?.trim().equals(b.trim(), ignoreCase = true)

        dao.getAllWalletsList().forEach { wallet ->
            val unused = wallet.openingBalance == 0L && dao.getTransactionsForWallet(wallet.id).isEmpty()
            adopt(RecordKind.WALLET, wallet.id) {
                sameName(it.data["name"], wallet.name) && (unused || it.data["openingBalance"] == wallet.openingBalance)
            }
        }
        dao.getAllCategoriesList().sortedBy { it.parentId != null }.forEach { category ->
            val parent = records.read(RecordKind.CATEGORY, category.id)?.get("parent")
            adopt(RecordKind.CATEGORY, category.id) {
                sameName(it.data["name"], category.name) && it.data["type"] == category.type && it.data["parent"] == parent
            }
        }
        val identity = listOf("type", "amount", "timestamp", "note", "wallet", "toWallet")
        val unmatched = free[RecordKind.TRANSACTION].orEmpty().groupingBy { r -> identity.map { r.data[it] } }.eachCount().toMutableMap()
        dao.getAllTransactionsList().forEach { tx ->
            val data = records.read(RecordKind.TRANSACTION, tx.id) ?: return@forEach
            val key = identity.map { data[it] }
            // Two genuinely separate but identical purchases stay two: each cloud record is matched once.
            if ((unmatched[key] ?: 0) > 0) {
                unmatched[key] = unmatched.getValue(key) - 1
                adopt(RecordKind.TRANSACTION, tx.id) { candidate -> identity.map { candidate.data[it] } == key }
            }
        }
        listOf(
            RecordKind.RECURRING to dao.getAllRecurringRules().map { it.id },
            RecordKind.GOAL to dao.getAllGoals().map { it.id },
            RecordKind.TEMPLATE to dao.getAllTemplates().map { it.id }
        ).forEach { (kind, ids) ->
            ids.forEach { id ->
                val data = records.read(kind, id)
                adopt(kind, id) { it.data == data }
            }
        }
        // Budgets need no matching: the one-budget-per-category-and-month rule merges them in apply().
    }

    // endregion
    // region Synchronizing

    suspend fun sync(uid: String): SyncReport = mutex.withLock {
        guarded {
            requireLinked(uid)
            syncDao.requeueInterrupted()
            var report = SyncReport()
            // A push that loses a race is resolved and retried; three rounds bound the loop.
            for (round in 1..3) {
                val cursor = StoredCursor.parse(preferences.syncCursorJson)
                val pulled = remote.pull(uid, cursor?.start())
                report = report.plus(integrate(uid, pulled.records))
                preferences.syncCursorJson = StoredCursor.advance(cursor, pulled.cursor, now())?.toJson()

                val stale = mutableListOf<RemoteRecord>()
                report = report.plus(pushPending(uid, stale))
                if (stale.isEmpty()) break
                report = report.plus(integrate(uid, stale))
            }
            preferences.setLastSyncAt(now())
            report.copy(failed = syncDao.getUnsynced().count { it.state == SyncState.FAILED.name })
        }
    }

    private suspend fun integrate(uid: String, incoming: List<RemoteRecord>): SyncReport {
        if (incoming.isEmpty()) return SyncReport()
        val missing = findMissingReferences(incoming)
        val revived = if (missing.isEmpty()) emptyList() else remote.fetch(uid, missing)
        return database.withTransaction {
            requireLinked(uid)
            apply(incoming, revived)
        }
    }

    /** Ids that incoming live records point to but that are neither in the batch nor alive locally. */
    private suspend fun findMissingReferences(incoming: List<RemoteRecord>): List<String> {
        val live = incoming.filter { !it.deleted }
        val known = live.mapTo(HashSet()) { it.syncId }
        fun referencesIn(fields: List<String>) =
            live.flatMap { record -> fields.mapNotNull { record.data[it] as? String } }.distinct().filter { it !in known }
        // A wallet deleted here is still needed if another device kept using it. A deleted category is not.
        return referencesIn(listOf("wallet", "toWallet")).filter { syncDao.findBySyncId(it)?.deleted != false } +
            referencesIn(listOf("category", "parent")).filter { syncDao.findBySyncId(it) == null }
    }

    /** Must run inside a database transaction. */
    private suspend fun apply(incoming: List<RemoteRecord>, revived: List<RemoteRecord>): SyncReport {
        var applied = 0
        val conflictsBefore = syncDao.getConflicts().size

        revived.filter { it.data.isNotEmpty() && (it.kind == RecordKind.WALLET || !it.deleted) }.sortedWith(CREATION_ORDER).forEach { record ->
            val localId = syncDao.findBySyncId(record.syncId)?.localId ?: 0L
            val id = records.write(record.kind, localId, record.data)
            syncDao.upsert(record.toRow(id, if (record.deleted) SyncState.PENDING else SyncState.SYNCED))
            logConflict(record, "Được giữ lại vì vẫn còn giao dịch sử dụng", discarded = null)
        }
        incoming.filter { !it.deleted }.sortedWith(CREATION_ORDER).forEach { record ->
            if (applySafely(record) { applyLive(record) }) applied++
        }
        incoming.filter { it.deleted }.sortedWith(CREATION_ORDER.reversed()).forEach { record ->
            if (applySafely(record) { applyDeletion(record) }) applied++
        }
        if (applied > 0 || revived.isNotEmpty()) dao.recomputeBalances()
        return SyncReport(received = applied, conflicts = syncDao.getConflicts().size - conflictsBefore)
    }

    /** One unreadable record must not stop all others; it is preserved in the conflict list. */
    private suspend fun applySafely(record: RemoteRecord, block: suspend () -> Boolean): Boolean = try {
        block()
    } catch (e: MissingReferenceException) {
        logConflict(record, "Ví hoặc danh mục liên quan không còn tồn tại", record.data)
        false
    } catch (e: IllegalStateException) {
        Log.w(TAG, "Skipped unreadable ${record.kind} record")
        logConflict(record, "Dữ liệu từ đám mây không đọc được", record.data)
        false
    }

    private suspend fun applyLive(record: RemoteRecord): Boolean {
        val row = syncDao.findBySyncId(record.syncId)
        if (row == null) {
            if (record.kind == RecordKind.BUDGET && !claimBudgetSlot(record)) return false
            val id = records.write(record.kind, 0L, withoutDeadLabels(record))
            syncDao.upsert(record.toRow(id, SyncState.SYNCED))
            return true
        }
        if (record.rev <= row.baseRev) return false // our own write, or already applied
        if (row.state == SyncState.SYNCED.name) {
            overwrite(row, record)
            return true
        }
        val local = if (row.deleted) null else records.read(record.kind, row.localId)
        when {
            local == null -> {
                overwrite(row, record)
                logConflict(record, "Đã xóa trên máy này nhưng được sửa trên thiết bị khác: giữ lại bản đã sửa", null)
            }
            local == record.data -> syncDao.upsert(row.copy(state = SyncState.SYNCED.name, baseRev = record.rev))
            record.kind == RecordKind.RECURRING && (local - SCHEDULE_FIELDS) == (record.data - SCHEDULE_FIELDS) -> {
                // Both devices only advanced the schedule; the further one is right.
                if ((local["nextDueAt"] as Long) >= (record.data["nextDueAt"] as Long)) rebase(row, record) else overwrite(row, record)
            }
            // Our own earlier upload whose confirmation got lost: simply newer content, not a conflict.
            record.deviceId == preferences.deviceId && row.updatedAt >= record.clientUpdatedAt -> rebase(row, record)
            localWins(row, record) -> {
                rebase(row, record)
                if (row.updatedAt > 0L) logConflict(record, "Giữ bản trên máy này (sửa sau)", record.data)
            }
            else -> {
                overwrite(row, record)
                // Edit time 0 means "not edited here": adopting the cloud version loses nothing.
                if (row.updatedAt > 0L) logConflict(record, "Giữ bản từ thiết bị khác (sửa sau)", local)
            }
        }
        return true
    }

    private fun localWins(row: SyncRecordEntity, record: RemoteRecord): Boolean =
        if (row.updatedAt != record.clientUpdatedAt) row.updatedAt > record.clientUpdatedAt
        else preferences.deviceId > record.deviceId

    /** Keeps the local version and lets the next push put it on top of the remote revision. */
    private suspend fun rebase(row: SyncRecordEntity, record: RemoteRecord) =
        syncDao.upsert(row.copy(state = SyncState.PENDING.name, baseRev = record.rev))

    private suspend fun overwrite(row: SyncRecordEntity, record: RemoteRecord) {
        if (record.kind == RecordKind.BUDGET && !claimBudgetSlot(record)) return
        records.write(record.kind, row.localId, withoutDeadLabels(record))
        syncDao.upsert(record.toRow(row.localId, SyncState.SYNCED))
    }

    /** A transaction without its category is still right about the money; one without its wallet is not. */
    private suspend fun withoutDeadLabels(record: RemoteRecord): Map<String, Any> {
        val field = when (record.kind) {
            RecordKind.TRANSACTION, RecordKind.RECURRING, RecordKind.TEMPLATE -> "category"
            RecordKind.CATEGORY -> "parent"
            else -> return record.data
        }
        val label = record.data[field] as? String ?: return record.data
        return if (syncDao.findBySyncId(label)?.deleted == false) record.data else record.data - field
    }

    /**
     * Two devices may each create a budget for the same category and month. The one with the smaller
     * sync id survives on every device; the other is deleted everywhere. Returns whether the incoming
     * budget may be written.
     */
    private suspend fun claimBudgetSlot(record: RemoteRecord): Boolean {
        val category = (record.data["category"] as? String)?.let { syncDao.findBySyncId(it) }?.takeIf { !it.deleted }
            ?: throw MissingReferenceException("")
        val occupant = dao.getBudget(category.localId, record.data["yearMonth"] as? String ?: "") ?: return true
        val occupantRow = syncDao.find(RecordKind.BUDGET.name, occupant.id) ?: return true
        if (occupantRow.syncId == record.syncId) return true
        if (occupantRow.syncId < record.syncId) {
            val existing = syncDao.findBySyncId(record.syncId)
            existing?.let { dao.deleteBudgetById(it.localId) }
            val localId = existing?.localId ?: syncDao.nextPlaceholderId(RecordKind.BUDGET.name)
            syncDao.upsert(record.toRow(localId, SyncState.PENDING).copy(deleted = true, updatedAt = now()))
            logConflict(record, "Trùng ngân sách cùng danh mục và tháng: giữ một bản", record.data)
            return false
        }
        val local = records.read(RecordKind.BUDGET, occupant.id)
        dao.deleteBudgetById(occupant.id)
        syncDao.upsert(occupantRow.copy(deleted = true, state = SyncState.PENDING.name, updatedAt = now()))
        logConflict(record, "Trùng ngân sách cùng danh mục và tháng: giữ một bản", local)
        return true
    }

    private suspend fun applyDeletion(record: RemoteRecord): Boolean {
        val row = syncDao.findBySyncId(record.syncId) ?: return false
        if (record.rev <= row.baseRev) return false
        if (!row.deleted) {
            val editedHere = row.state != SyncState.SYNCED.name
            val stillUsed = record.kind == RecordKind.WALLET && isWalletInUse(row.localId)
            if (editedHere || stillUsed) {
                rebase(row, record)
                logConflict(record, "Đã xóa trên thiết bị khác nhưng máy này còn sử dụng: giữ lại", null)
                return true
            }
            if (record.kind == RecordKind.CATEGORY) releaseCategory(row.localId)
            if (record.kind == RecordKind.WALLET) releaseWallet(row.localId)
            records.delete(record.kind, row.localId)
        }
        syncDao.upsert(record.toRow(row.localId, SyncState.SYNCED))
        return true
    }

    private suspend fun isWalletInUse(walletId: Long): Boolean =
        dao.getTransactionsForWallet(walletId).isNotEmpty() ||
            dao.getAllRecurringRules().any { it.walletId == walletId || it.toWalletId == walletId } ||
            dao.countWallets() <= 1

    private suspend fun releaseWallet(walletId: Long) {
        dao.getAllTemplates().filter { it.walletId == walletId || it.toWalletId == walletId }.forEach {
            dao.deleteTemplateById(it.id)
            markChanged(RecordKind.TEMPLATE, it.id, deleted = true)
        }
        dao.getAllGoals().filter { it.walletId == walletId }.forEach {
            dao.upsertGoal(it.copy(walletId = null))
            markChanged(RecordKind.GOAL, it.id)
        }
    }

    private suspend fun releaseCategory(categoryId: Long) {
        val transactions = dao.getTransactionIdsForCategory(categoryId)
        dao.reassignTransactionsCategory(categoryId, null)
        transactions.forEach { markChanged(RecordKind.TRANSACTION, it) }
        dao.getChildCategories(categoryId).forEach {
            dao.updateCategory(it.copy(parentId = null))
            markChanged(RecordKind.CATEGORY, it.id)
        }
        dao.getBudgetIdsForCategory(categoryId).forEach { markChanged(RecordKind.BUDGET, it, deleted = true) }
        dao.deleteBudgetsByCategory(categoryId)
        dao.getAllRecurringRules().filter { it.categoryId == categoryId }.forEach {
            dao.upsertRecurringRule(it.copy(categoryId = null))
            markChanged(RecordKind.RECURRING, it.id)
        }
        dao.getAllTemplates().filter { it.categoryId == categoryId }.forEach {
            dao.upsertTemplate(it.copy(categoryId = null))
            markChanged(RecordKind.TEMPLATE, it.id)
        }
    }

    private suspend fun markChanged(kind: RecordKind, localId: Long, deleted: Boolean = false) {
        val row = syncDao.find(kind.name, localId) ?: return
        syncDao.upsert(row.copy(state = SyncState.PENDING.name, deleted = deleted, updatedAt = maxOf(now(), row.updatedAt + 1)))
    }

    private suspend fun pushPending(uid: String, stale: MutableList<RemoteRecord>): SyncReport {
        val outgoing = database.withTransaction {
            syncDao.getUnsynced().mapNotNull { row ->
                val kind = RecordKind.valueOf(row.kind)
                val data = if (row.deleted) emptyMap() else records.read(kind, row.localId)
                if (data == null || (row.deleted && row.baseRev == 0L)) {
                    // Created and deleted before it was ever uploaded: no other device knows it.
                    syncDao.upsert(row.copy(state = SyncState.SYNCED.name))
                    null
                } else {
                    row to RemoteRecord(row.syncId, kind, row.baseRev, row.deleted, data, preferences.deviceId, row.updatedAt)
                }
            }
        }
        // Referenced records first, and deletions in the opposite order, so that a device pulling
        // halfway through never sees a transaction whose wallet has not arrived yet.
        val (deletions, writes) = outgoing.partition { it.first.deleted }
        val ordered = writes.sortedWith(compareBy(CREATION_ORDER) { it.second }) +
            deletions.sortedWith(compareBy(CREATION_ORDER.reversed()) { it.second })

        var sent = 0
        ordered.chunked(PUSH_CHUNK).forEach { chunk ->
            syncDao.setState(chunk.map { it.first.syncId }, SyncState.SYNCING.name)
            val outcomes = pushChunk(uid, chunk.map { it.second })
            database.withTransaction {
                requireLinked(uid)
                chunk.forEach { (pushed, _) ->
                    val row = syncDao.findBySyncId(pushed.syncId) ?: return@forEach
                    when (val outcome = outcomes[pushed.syncId]) {
                        is PushOutcome.Accepted -> {
                            sent++
                            // Edited again while uploading: stay pending, on top of the new revision.
                            val unchanged = row.updatedAt == pushed.updatedAt && row.deleted == pushed.deleted
                            val state = if (unchanged) SyncState.SYNCED else SyncState.PENDING
                            syncDao.upsert(row.copy(state = state.name, baseRev = outcome.rev, lastError = null))
                        }
                        is PushOutcome.Stale -> {
                            stale += outcome.remote
                            syncDao.upsert(row.copy(state = SyncState.CONFLICT.name))
                        }
                        null -> syncDao.upsert(row.copy(state = SyncState.FAILED.name, lastError = REJECTED))
                    }
                }
            }
        }
        return SyncReport(sent = sent)
    }

    /**
     * Uploads a chunk; if the server rejects it, finds out which records are to blame so that one bad
     * record cannot block the rest. Gives up when the first few all fail: then it is not the records.
     */
    private suspend fun pushChunk(uid: String, chunk: List<RemoteRecord>): Map<String, PushOutcome> {
        try {
            return remote.push(uid, chunk)
        } catch (e: CloudException) {
            if (e.retryable || chunk.size == 1) {
                syncDao.setState(chunk.map { it.syncId }, if (e.retryable) SyncState.PENDING.name else SyncState.FAILED.name, e.message)
                throw e
            }
            val outcomes = mutableMapOf<String, PushOutcome>()
            chunk.forEachIndexed { index, record ->
                try {
                    outcomes += remote.push(uid, listOf(record))
                } catch (single: CloudException) {
                    if (single.retryable || (outcomes.isEmpty() && index >= 2)) {
                        syncDao.setState(chunk.map { it.syncId } - outcomes.keys, SyncState.FAILED.name, single.message)
                        throw single
                    }
                }
            }
            return outcomes
        }
    }

    // endregion
    // region Conflicts

    /** Brings back the version a conflict discarded, as a new edit that will reach all devices. */
    suspend fun restoreDiscarded(conflictId: Long) = mutex.withLock {
        database.withTransaction {
            val conflict = syncDao.getConflict(conflictId) ?: return@withTransaction
            val data = conflict.discardedJson?.let { JSONObject(it).toFields() } ?: return@withTransaction
            val kind = RecordKind.valueOf(conflict.kind)
            val row = syncDao.findBySyncId(conflict.syncId)
            val id = try {
                records.write(kind, row?.localId?.takeIf { it > 0L } ?: 0L, data)
            } catch (e: MissingReferenceException) {
                throw CloudException("Không thể khôi phục vì ví hoặc danh mục liên quan đã bị xóa.", retryable = false)
            }
            if (row == null) {
                syncDao.upsert(SyncRecordEntity(kind.name, id, conflict.syncId, updatedAt = now()))
            } else {
                syncDao.upsert(row.copy(localId = id, state = SyncState.PENDING.name, deleted = false, updatedAt = maxOf(now(), row.updatedAt + 1)))
            }
            dao.recomputeBalances()
            syncDao.acknowledgeConflict(conflictId)
        }
    }

    suspend fun acknowledgeConflict(conflictId: Long) = syncDao.acknowledgeConflict(conflictId)

    private suspend fun logConflict(record: RemoteRecord, resolution: String, discarded: Map<String, Any>?) {
        val name = (record.data["name"] ?: record.data["note"]) as? String
        val amount = (record.data["amount"] ?: record.data["limitAmount"]) as? Long
        Log.i(TAG, "Conflict on ${record.kind}: $resolution")
        syncDao.insertConflict(
            SyncConflictEntity(
                kind = record.kind.name,
                syncId = record.syncId,
                summary = listOfNotNull(KIND_LABELS[record.kind], name?.takeIf { it.isNotBlank() }, amount?.let { formatVnd(it) }).joinToString(" · "),
                resolution = resolution,
                discardedJson = discarded?.let { JSONObject(it).toString() },
                createdAt = now()
            )
        )
    }

    // endregion

    private fun RemoteRecord.toRow(localId: Long, state: SyncState) =
        SyncRecordEntity(kind.name, localId, syncId, state.name, rev, deleted = false, updatedAt = clientUpdatedAt)
            .let { if (deleted && state == SyncState.SYNCED) it.copy(deleted = true) else it }

    private fun requireLinked(uid: String) {
        if (preferences.syncOwner.value != uid) throw CloudException("Đồng bộ đã được tắt.", retryable = false)
    }

    private suspend fun <T> guarded(block: suspend () -> T): T = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        throw e.toCloudException()
    }

    private operator fun SyncReport.plus(other: SyncReport) =
        SyncReport(received + other.received, sent + other.sent, conflicts + other.conflicts)

    private companion object {
        const val TAG = "Sync"
        const val PUSH_CHUNK = 200
        const val REJECTED = "Máy chủ từ chối bản ghi này."
        val SCHEDULE_FIELDS = setOf("nextDueAt", "isActive")
        val CREATION_ORDER: Comparator<RemoteRecord> =
            compareBy<RemoteRecord> { it.kind.ordinal }.thenBy { it.data["parent"] != null }
        val KIND_LABELS = mapOf(
            RecordKind.WALLET to "Ví", RecordKind.CATEGORY to "Danh mục", RecordKind.TRANSACTION to "Giao dịch",
            RecordKind.BUDGET to "Ngân sách", RecordKind.RECURRING to "Định kỳ", RecordKind.GOAL to "Mục tiêu",
            RecordKind.TEMPLATE to "Mẫu giao dịch"
        )
    }
}

/**
 * Commits can become visible slightly out of order with their timestamps, so the last minute before
 * the cursor is read again until a minute has passed without news; after that, nothing is re-read.
 */
private data class StoredCursor(val seconds: Long, val nanos: Int, val seenAt: Long, val settled: Boolean) {
    fun start(): SyncCursor = when {
        !settled -> SyncCursor(seconds - OVERLAP_SECONDS, nanos)
        nanos + 1_000 < 1_000_000_000 -> SyncCursor(seconds, nanos + 1_000) // Firestore keeps microseconds
        else -> SyncCursor(seconds + 1, 0)
    }

    fun toJson(): String =
        JSONObject().put("s", seconds).put("n", nanos).put("at", seenAt).put("settled", settled).toString()

    companion object {
        private const val OVERLAP_SECONDS = 60L

        fun parse(json: String?): StoredCursor? = json?.let {
            val o = JSONObject(it)
            StoredCursor(o.getLong("s"), o.getInt("n"), o.getLong("at"), o.getBoolean("settled"))
        }

        fun advance(old: StoredCursor?, newest: SyncCursor?, now: Long): StoredCursor? = when {
            newest == null -> old
            old == null || newest.seconds > old.seconds || (newest.seconds == old.seconds && newest.nanos > old.nanos + 1_000) ->
                StoredCursor(newest.seconds, newest.nanos, now, settled = false)
            else -> old.copy(settled = old.settled || now - old.seenAt > OVERLAP_SECONDS * 1_000)
        }
    }
}
