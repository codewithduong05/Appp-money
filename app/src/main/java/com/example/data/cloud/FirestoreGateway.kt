package com.example.data.cloud

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.Transaction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

/**
 * Firestore access for backup and sync.
 *
 * Two properties matter here. Reads always come from the server: the default source silently falls
 * back to the local cache when offline, which could turn a restore into a wipe. Writes always go
 * through transactions: a plain batch commit never completes while offline, which used to leave
 * "Đang sao lưu..." spinning forever, and is then replayed later behind the user's back.
 */
class FirestoreGateway(val db: FirebaseFirestore) {
    fun userRoot(uid: String) = db.collection("users").document(uid)

    suspend fun get(path: com.google.firebase.firestore.DocumentReference): DocumentSnapshot =
        attempt { path.get(Source.SERVER).await() }

    /** Reads a whole query page by page. */
    suspend fun readAll(query: Query, onPage: (Int) -> Unit = {}): List<DocumentSnapshot> {
        val result = mutableListOf<DocumentSnapshot>()
        while (true) {
            currentCoroutineContext().ensureActive()
            val page = attempt {
                var next = query.orderBy(FieldPath.documentId()).limit(PAGE_SIZE)
                result.lastOrNull()?.let { next = next.startAfter(it) }
                next.get(Source.SERVER).await().documents
            }
            result += page
            onPage(result.size)
            if (page.size < PAGE_SIZE) return result
        }
    }

    suspend fun <T> transaction(block: (Transaction) -> T): T = attempt { db.runTransaction(block).await() }

    /** Bounded: three tries with a timeout each, and only for failures that can heal by themselves. */
    suspend fun <T> attempt(block: suspend () -> T): T {
        var tries = 0
        while (true) {
            val failure = try {
                return withTimeout(TIMEOUT_MS) { block() }
            } catch (e: TimeoutCancellationException) {
                e.toCloudException()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                e.toCloudException()
            }
            if (!failure.retryable || ++tries >= MAX_TRIES) throw failure
            delay(RETRY_BASE_MS shl tries)
        }
    }

    companion object {
        const val PAGE_SIZE = 500L
        const val WRITE_CHUNK = 400 // Firestore allows 500 writes per commit
        private const val TIMEOUT_MS = 30_000L
        private const val MAX_TRIES = 3
        private const val RETRY_BASE_MS = 500L
    }
}
