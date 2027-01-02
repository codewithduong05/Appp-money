package com.example.data.sync

import com.example.data.cloud.FirestoreGateway
import com.example.data.model.RecordKind
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await

class FirestoreSyncRemote(private val gateway: FirestoreGateway) : SyncRemote {
    private fun ledger(uid: String) = gateway.userRoot(uid).collection("ledger")

    override suspend fun hasData(uid: String): Boolean =
        gateway.attempt { !ledger(uid).limit(1).get(Source.SERVER).await().isEmpty }

    override suspend fun pull(uid: String, since: SyncCursor?): PullResult {
        val documents = mutableListOf<DocumentSnapshot>()
        do {
            val page = gateway.attempt {
                var query: Query = ledger(uid).orderBy("updatedAt").orderBy(FieldPath.documentId())
                if (since != null) query = query.whereGreaterThanOrEqualTo("updatedAt", Timestamp(since.seconds, since.nanos))
                documents.lastOrNull()?.let { query = query.startAfter(it) }
                query.limit(FirestoreGateway.PAGE_SIZE).get(Source.SERVER).await().documents
            }
            documents += page
        } while (page.size >= FirestoreGateway.PAGE_SIZE)
        val newest = documents.lastOrNull()?.getTimestamp("updatedAt")
        return PullResult(
            documents.mapNotNull { it.toRecord() },
            newest?.let { SyncCursor(it.seconds, it.nanoseconds) } ?: since
        )
    }

    override suspend fun fetch(uid: String, syncIds: List<String>): List<RemoteRecord> =
        syncIds.mapNotNull { gateway.get(ledger(uid).document(it)).toRecord() }

    override suspend fun push(uid: String, records: List<RemoteRecord>): Map<String, PushOutcome> {
        val outcomes = mutableMapOf<String, PushOutcome>()
        records.chunked(PUSH_CHUNK).forEach { chunk ->
            outcomes += gateway.transaction { tx ->
                val current = chunk.associate { it.syncId to tx.get(ledger(uid).document(it.syncId)) }
                chunk.associate { record ->
                    val document = current.getValue(record.syncId)
                    val remote = document.toRecord()
                    record.syncId to if (remote != null && remote.rev != record.rev) {
                        PushOutcome.Stale(remote)
                    } else {
                        val rev = (remote?.rev ?: 0L) + 1L
                        tx.set(
                            document.reference,
                            mapOf(
                                "userId" to uid,
                                "kind" to record.kind.name,
                                "rev" to rev,
                                "deleted" to record.deleted,
                                // A tombstone keeps the last data, so the record can be revived if it is still needed.
                                "data" to if (record.deleted) remote?.data.orEmpty() else record.data,
                                "deviceId" to record.deviceId,
                                "clientUpdatedAt" to record.clientUpdatedAt,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        PushOutcome.Accepted(rev)
                    }
                }
            }
        }
        return outcomes
    }

    /** Null for a record kind introduced by a newer app version; such records are left untouched. */
    @Suppress("UNCHECKED_CAST")
    private fun DocumentSnapshot.toRecord(): RemoteRecord? {
        if (!exists()) return null
        val kind = RecordKind.entries.firstOrNull { it.name == getString("kind") } ?: return null
        return RemoteRecord(
            syncId = id,
            kind = kind,
            rev = getLong("rev") ?: return null,
            deleted = getBoolean("deleted") ?: false,
            data = get("data") as? Map<String, Any> ?: emptyMap(),
            deviceId = getString("deviceId").orEmpty(),
            clientUpdatedAt = getLong("clientUpdatedAt") ?: 0L
        )
    }

    private companion object { const val PUSH_CHUNK = 200 }
}
