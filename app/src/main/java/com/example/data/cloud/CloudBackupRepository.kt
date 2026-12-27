package com.example.data.cloud

import android.content.Context
import android.os.Build
import androidx.annotation.Keep
import com.example.R
import com.example.data.model.BudgetEntity
import com.example.data.model.CategoryEntity
import com.example.data.model.CategoryType
import com.example.data.model.TransactionEntity
import com.example.data.model.TransactionType
import com.example.data.model.WalletEntity
import com.example.data.repository.FinanceRepository
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

@Keep
@IgnoreExtraProperties
data class CloudBackupSummary(
    val userId: String = "",
    val deviceName: String = "",
    val walletCount: Long = 0L,
    val categoryCount: Long = 0L,
    val transactionCount: Long = 0L,
    val budgetCount: Long = 0L,
    val appSchemaVersion: Long = 2L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class CloudRestoreBundle(
    val wallets: List<WalletEntity>,
    val categories: List<CategoryEntity>,
    val transactions: List<TransactionEntity>,
    val budgets: List<BudgetEntity>
)

class CloudBackupRepository(
    private val db: FirebaseFirestore,
    private val localRepository: FinanceRepository
) {
    constructor(context: Context, localRepository: FinanceRepository) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        localRepository = localRepository
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("Vui lòng đăng nhập Google trước khi đồng bộ dữ liệu.")
        }
        return uid
    }

    private fun userRoot(uid: String): DocumentReference =
        db.collection("users").document(uid)

    fun observeBackupSummary(uid: String): Flow<CloudBackupSummary?> = flow {
        require(uid.isNotBlank()) { "User ID must not be blank" }
        val docPath = "users/$uid/meta/backup"
        val docRef = userRoot(uid).collection("meta").document("backup")
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) {
                        null
                    } else {
                        snapshot.toObject(
                            CloudBackupSummary::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, docPath)
                    }
                    throw error
                }
        )
    }

    suspend fun uploadBackup(): Result<CloudBackupSummary> {
        val uidPreview = auth.currentUser?.uid ?: "unauthenticated"
        var currentPath = "users/$uidPreview/meta/backup"
        return try {
            val uid = requireUserId()
            val root = userRoot(uid)
            val wallets = localRepository.getAllWalletsList()
            val categories = localRepository.getAllCategoriesList()
            val transactions = localRepository.getAllTransactionsList()
            val budgets = localRepository.getAllBudgetsList()

            val deviceName = "${Build.MANUFACTURER} ${Build.MODEL}"
                .trim()
                .ifBlank { "Android" }
                .take(100)

            // Fetch existing docs so deleted local items are pruned cleanly on cloud
            val existingWallets = root.collection("wallets").get().await().documents.associateBy { it.id }
            val existingCategories = root.collection("categories").get().await().documents.associateBy { it.id }
            val existingTransactions = root.collection("transactions").get().await().documents.associateBy { it.id }
            val existingBudgets = root.collection("budgets").get().await().documents.associateBy { it.id }
            val existingMetaSnap = root.collection("meta").document("backup").get().await()

            val ops = mutableListOf<BatchOp>()

            val targetWalletIds = mutableSetOf<String>()
            wallets.forEach { w ->
                val docId = "w_${w.id}"
                targetWalletIds.add(docId)
                val existingCreatedAt = existingWallets[docId]?.getTimestamp("createdAt")
                val payload = mapOf<String, Any?>(
                    "userId" to uid,
                    "localId" to w.id,
                    "name" to w.name.trim().ifBlank { "Ví" }.take(100),
                    "balance" to w.balance,
                    "iconKey" to w.iconKey.take(50).ifBlank { "cash" },
                    "colorHex" to w.colorHex,
                    "defaultWallet" to w.isDefault,
                    "createdAt" to (existingCreatedAt ?: FieldValue.serverTimestamp()),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).stripNulls()
                ops.add(BatchOp.Set(root.collection("wallets").document(docId), payload))
            }
            existingWallets.keys.filterNot { it in targetWalletIds }.forEach { staleId ->
                ops.add(BatchOp.Delete(root.collection("wallets").document(staleId)))
            }

            val targetCategoryIds = mutableSetOf<String>()
            categories.forEach { c ->
                val docId = "c_${c.id}"
                targetCategoryIds.add(docId)
                val existingCreatedAt = existingCategories[docId]?.getTimestamp("createdAt")
                val payload = mapOf<String, Any?>(
                    "userId" to uid,
                    "localId" to c.id,
                    "name" to c.name.trim().ifBlank { "Danh mục" }.take(100),
                    "type" to if (c.type == CategoryType.INCOME.name) CategoryType.INCOME.name else CategoryType.EXPENSE.name,
                    "iconKey" to c.iconKey.take(50).ifBlank { "category" },
                    "colorHex" to c.colorHex,
                    "parentLocalId" to c.parentId?.takeIf { it > 0L },
                    "createdAt" to (existingCreatedAt ?: FieldValue.serverTimestamp()),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).stripNulls()
                ops.add(BatchOp.Set(root.collection("categories").document(docId), payload))
            }
            existingCategories.keys.filterNot { it in targetCategoryIds }.forEach { staleId ->
                ops.add(BatchOp.Delete(root.collection("categories").document(staleId)))
            }

            val targetTxIds = mutableSetOf<String>()
            transactions.forEach { t ->
                val docId = "t_${t.id}"
                targetTxIds.add(docId)
                val existingCreatedAt = existingTransactions[docId]?.getTimestamp("createdAt")
                val validType = enumValues<TransactionType>().firstOrNull { it.name == t.type }?.name
                    ?: TransactionType.EXPENSE.name
                val payload = mapOf<String, Any?>(
                    "userId" to uid,
                    "localId" to t.id,
                    "walletLocalId" to t.walletId,
                    "toWalletLocalId" to t.toWalletId?.takeIf { it > 0L },
                    "categoryLocalId" to t.categoryId?.takeIf { it > 0L },
                    "type" to validType,
                    "amount" to t.amount.coerceIn(1L, 999_999_999_999L),
                    "note" to t.note.take(500),
                    "timestamp" to t.timestamp.coerceAtLeast(1L),
                    "yearMonth" to t.yearMonth,
                    "createdAt" to (existingCreatedAt ?: FieldValue.serverTimestamp()),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).stripNulls()
                ops.add(BatchOp.Set(root.collection("transactions").document(docId), payload))
            }
            existingTransactions.keys.filterNot { it in targetTxIds }.forEach { staleId ->
                ops.add(BatchOp.Delete(root.collection("transactions").document(staleId)))
            }

            val targetBudgetIds = mutableSetOf<String>()
            budgets.forEach { b ->
                val docId = "b_${b.id}"
                targetBudgetIds.add(docId)
                val existingCreatedAt = existingBudgets[docId]?.getTimestamp("createdAt")
                val payload = mapOf<String, Any?>(
                    "userId" to uid,
                    "localId" to b.id,
                    "categoryLocalId" to b.categoryId,
                    "yearMonth" to b.yearMonth,
                    "limitAmount" to b.limitAmount.coerceIn(1L, 999_999_999_999L),
                    "alertThresholdPercent" to b.alertThresholdPercent.coerceIn(10, 100).toLong(),
                    "alertsEnabled" to b.alertsEnabled,
                    "createdAt" to (existingCreatedAt ?: FieldValue.serverTimestamp()),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).stripNulls()
                ops.add(BatchOp.Set(root.collection("budgets").document(docId), payload))
            }
            existingBudgets.keys.filterNot { it in targetBudgetIds }.forEach { staleId ->
                ops.add(BatchOp.Delete(root.collection("budgets").document(staleId)))
            }

            currentPath = "users/$uid/meta/backup"
            val metaCreatedAt = existingMetaSnap.getTimestamp("createdAt")
            val metaPayload = mapOf<String, Any>(
                "userId" to uid,
                "deviceName" to deviceName,
                "walletCount" to wallets.size.toLong(),
                "categoryCount" to categories.size.toLong(),
                "transactionCount" to transactions.size.toLong(),
                "budgetCount" to budgets.size.toLong(),
                "appSchemaVersion" to 2L,
                "createdAt" to (metaCreatedAt ?: FieldValue.serverTimestamp()),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ops.add(BatchOp.Set(root.collection("meta").document("backup"), metaPayload))

            // Firestore limits batches to 500 writes; commit safely in chunks of 400
            ops.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { op ->
                    when (op) {
                        is BatchOp.Set -> batch.set(op.ref, op.data)
                        is BatchOp.Delete -> batch.delete(op.ref)
                    }
                }
                batch.commit().await()
            }

            Result.success(
                CloudBackupSummary(
                    userId = uid,
                    deviceName = deviceName,
                    walletCount = wallets.size.toLong(),
                    categoryCount = categories.size.toLong(),
                    transactionCount = transactions.size.toLong(),
                    budgetCount = budgets.size.toLong(),
                    appSchemaVersion = 2L,
                    updatedAt = Timestamp.now()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, currentPath)
            Result.failure(e)
        }
    }

    suspend fun downloadAndRestore(): Result<CloudRestoreBundle> {
        val uidPreview = auth.currentUser?.uid ?: "unauthenticated"
        val basePath = "users/$uidPreview"
        return try {
            val uid = requireUserId()
            val root = userRoot(uid)

            val walletDocs = root.collection("wallets").get().await().documents
            val categoryDocs = root.collection("categories").get().await().documents
            val txDocs = root.collection("transactions").get().await().documents
            val budgetDocs = root.collection("budgets").get().await().documents

            if (walletDocs.isEmpty() && categoryDocs.isEmpty()) {
                return Result.failure(IllegalStateException("Chưa tìm thấy bản sao lưu nào trên tài khoản Google này."))
            }

            val wallets = walletDocs.mapNotNull { doc ->
                val data = doc.data ?: return@mapNotNull null
                val localId = (data["localId"] as? Number)?.toLong() ?: return@mapNotNull null
                WalletEntity(
                    id = localId,
                    name = (data["name"] as? String).orEmpty().ifBlank { "Ví" },
                    balance = (data["balance"] as? Number)?.toLong() ?: 0L,
                    iconKey = (data["iconKey"] as? String).orEmpty().ifBlank { "cash" },
                    colorHex = (data["colorHex"] as? Number)?.toLong() ?: 0xFF0D7A5FL,
                    isDefault = (data["defaultWallet"] as? Boolean) ?: false
                )
            }

            val categories = categoryDocs.mapNotNull { doc ->
                val data = doc.data ?: return@mapNotNull null
                val localId = (data["localId"] as? Number)?.toLong() ?: return@mapNotNull null
                val rawType = data["type"] as? String
                val safeType = enumValues<CategoryType>().firstOrNull { it.name == rawType }?.name
                    ?: CategoryType.EXPENSE.name
                CategoryEntity(
                    id = localId,
                    name = (data["name"] as? String).orEmpty().ifBlank { "Danh mục" },
                    type = safeType,
                    iconKey = (data["iconKey"] as? String).orEmpty().ifBlank { "category" },
                    colorHex = (data["colorHex"] as? Number)?.toLong() ?: 0xFF0D7A5FL,
                    parentId = (data["parentLocalId"] as? Number)?.toLong()?.takeIf { it > 0L }
                )
            }

            val transactions = txDocs.mapNotNull { doc ->
                val data = doc.data ?: return@mapNotNull null
                val localId = (data["localId"] as? Number)?.toLong() ?: return@mapNotNull null
                val walletId = (data["walletLocalId"] as? Number)?.toLong() ?: return@mapNotNull null
                val rawType = data["type"] as? String
                val safeType = enumValues<TransactionType>().firstOrNull { it.name == rawType }?.name
                    ?: TransactionType.EXPENSE.name
                TransactionEntity(
                    id = localId,
                    walletId = walletId,
                    toWalletId = (data["toWalletLocalId"] as? Number)?.toLong()?.takeIf { it > 0L },
                    categoryId = (data["categoryLocalId"] as? Number)?.toLong()?.takeIf { it > 0L },
                    type = safeType,
                    amount = (data["amount"] as? Number)?.toLong() ?: return@mapNotNull null,
                    note = (data["note"] as? String).orEmpty(),
                    timestamp = (data["timestamp"] as? Number)?.toLong() ?: return@mapNotNull null,
                    yearMonth = (data["yearMonth"] as? String).orEmpty()
                )
            }

            val budgets = budgetDocs.mapNotNull { doc ->
                val data = doc.data ?: return@mapNotNull null
                val localId = (data["localId"] as? Number)?.toLong() ?: return@mapNotNull null
                val categoryId = (data["categoryLocalId"] as? Number)?.toLong() ?: return@mapNotNull null
                BudgetEntity(
                    id = localId,
                    categoryId = categoryId,
                    yearMonth = (data["yearMonth"] as? String).orEmpty(),
                    limitAmount = (data["limitAmount"] as? Number)?.toLong() ?: return@mapNotNull null,
                    alertThresholdPercent = (data["alertThresholdPercent"] as? Number)?.toInt() ?: 80,
                    alertsEnabled = (data["alertsEnabled"] as? Boolean) ?: true
                )
            }

            val bundle = CloudRestoreBundle(
                wallets = wallets,
                categories = categories,
                transactions = transactions,
                budgets = budgets
            )
            localRepository.replaceAllData(
                wallets = wallets,
                categories = categories,
                transactions = transactions,
                budgets = budgets
            )
            Result.success(bundle)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, basePath)
            Result.failure(e)
        }
    }

    private sealed class BatchOp {
        data class Set(val ref: DocumentReference, val data: Map<String, Any>) : BatchOp()
        data class Delete(val ref: DocumentReference) : BatchOp()
    }

    private fun Map<String, Any?>.stripNulls(): Map<String, Any> = buildMap {
        for ((k, v) in this@stripNulls) {
            if (v != null) put(k, v)
        }
    }
}
