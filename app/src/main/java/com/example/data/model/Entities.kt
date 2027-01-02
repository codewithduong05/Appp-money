package com.example.data.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class TransactionType(val label: String) {
    EXPENSE("Chi tiêu"),
    INCOME("Thu nhập"),
    TRANSFER("Chuyển ví")
}

enum class CategoryType {
    EXPENSE,
    INCOME
}

enum class BudgetAlertStatus {
    SAFE,
    WARNING,
    EXCEEDED
}

@Entity(tableName = "wallets")
data class WalletEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val balance: Long,
    val iconKey: String,
    val colorHex: Long,
    val isDefault: Boolean = false,
    /**
     * Money the wallet held before its first recorded transaction. The ledger is authoritative:
     * [balance] is a cached copy of openingBalance + every transaction touching the wallet and is
     * only ever written by FinanceDao.recomputeBalances.
     */
    @ColumnInfo(defaultValue = "0") val openingBalance: Long = 0L
)

@Entity(
    tableName = "categories",
    indices = [Index("parentId")]
)
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val type: String, // "EXPENSE" or "INCOME"
    val iconKey: String,
    val colorHex: Long,
    val parentId: Long? = null // null = Danh mục cha, non-null = Danh mục con
) {
    val isParent: Boolean get() = parentId == null
}

@Entity(
    tableName = "transactions",
    indices = [
        Index("yearMonth"),
        Index("categoryId"),
        Index("walletId"),
        Index("toWalletId"),
        Index("timestamp")
    ]
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val walletId: Long,
    val toWalletId: Long? = null,
    val categoryId: Long? = null,
    val type: String, // "EXPENSE", "INCOME", "TRANSFER"
    val amount: Long,
    val note: String = "",
    val timestamp: Long,
    val yearMonth: String // "YYYY-MM"
)

@Entity(
    tableName = "budgets",
    indices = [
        Index(value = ["categoryId", "yearMonth"], unique = true)
    ]
)
data class BudgetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val categoryId: Long,
    val yearMonth: String, // "YYYY-MM"
    val limitAmount: Long,
    val alertThresholdPercent: Int = 80,
    val alertsEnabled: Boolean = true
)


enum class RecurrenceUnit(val label: String) {
    DAY("ngày"),
    WEEK("tuần"),
    MONTH("tháng"),
    YEAR("năm")
}

/** A rule that creates one real transaction per due date. */
@Entity(tableName = "recurring_rules", indices = [Index("nextDueAt")])
data class RecurringRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val type: String,
    val walletId: Long,
    val toWalletId: Long? = null,
    val categoryId: Long? = null,
    val amount: Long,
    val note: String = "",
    val unit: String, // RecurrenceUnit name
    val interval: Int = 1,
    val startAt: Long,
    val nextDueAt: Long,
    val endAt: Long? = null,
    val isActive: Boolean = true
)

@Entity(tableName = "savings_goals")
data class SavingsGoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val targetAmount: Long,
    val savedAmount: Long = 0L,
    val startAt: Long,
    val deadline: Long? = null,
    val walletId: Long? = null,
    val note: String = ""
)

@Entity(tableName = "tx_templates")
data class TxTemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val type: String,
    val amount: Long,
    val walletId: Long,
    val toWalletId: Long? = null,
    val categoryId: Long? = null,
    val note: String = ""
)

/** Record types that take part in backup and synchronization, in dependency order. */
enum class RecordKind { WALLET, CATEGORY, TRANSACTION, BUDGET, RECURRING, GOAL, TEMPLATE }

enum class SyncState { PENDING, SYNCING, SYNCED, FAILED, CONFLICT }

/**
 * Synchronization bookkeeping for one local record. Kept apart from the financial tables so that a
 * deleted record can leave a tombstone behind.
 */
@Entity(
    tableName = "sync_records",
    primaryKeys = ["kind", "localId"],
    indices = [Index(value = ["syncId"], unique = true), Index("state")]
)
data class SyncRecordEntity(
    val kind: String,
    val localId: Long,
    /** Globally unique and stable across devices; also the Firestore document id. */
    val syncId: String,
    val state: String = SyncState.PENDING.name,
    /** Remote revision this local copy is based on; 0 = never uploaded. */
    val baseRev: Long = 0L,
    val deleted: Boolean = false,
    /** Device time of the last local edit; only used to pick a winner between two conflicting edits. */
    val updatedAt: Long,
    val lastError: String? = null
)

/** The losing side of a resolved conflict, kept so that nothing is silently lost. */
@Entity(tableName = "sync_conflicts")
data class SyncConflictEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val kind: String,
    val syncId: String,
    val summary: String,
    val resolution: String,
    /** JSON of the version that was not kept; null when there is nothing to recover. */
    val discardedJson: String? = null,
    val createdAt: Long,
    val acknowledged: Boolean = false
)
