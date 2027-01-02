package com.example.data.sync

import com.example.data.model.RecordKind

/** One record as stored in users/{uid}/ledger/{syncId}. References inside [data] are sync ids, never local ids. */
data class RemoteRecord(
    val syncId: String,
    val kind: RecordKind,
    /** Grows by exactly one with every accepted write; enforced by the security rules. */
    val rev: Long,
    val deleted: Boolean,
    /** Kept for tombstones too, so a deleted wallet can be revived if another device still needs it. */
    val data: Map<String, Any>,
    val deviceId: String,
    /** Time of the edit on the device that made it. */
    val clientUpdatedAt: Long
)

/** Position in the remote change feed (server time), so each sync only reads what changed. */
data class SyncCursor(val seconds: Long, val nanos: Int)

data class PullResult(val records: List<RemoteRecord>, val cursor: SyncCursor?)

sealed interface PushOutcome {
    data class Accepted(val rev: Long) : PushOutcome
    /** Someone else wrote first. Nothing was changed; [remote] is the version that won the race. */
    data class Stale(val remote: RemoteRecord) : PushOutcome
}

interface SyncRemote {
    suspend fun hasData(uid: String): Boolean
    /** Changes at or after [since]; null reads everything. May repeat records already seen. */
    suspend fun pull(uid: String, since: SyncCursor?): PullResult
    suspend fun fetch(uid: String, syncIds: List<String>): List<RemoteRecord>
    /** [records] carry the revision they are based on. Each is accepted only if that is still current. */
    suspend fun push(uid: String, records: List<RemoteRecord>): Map<String, PushOutcome>
}
