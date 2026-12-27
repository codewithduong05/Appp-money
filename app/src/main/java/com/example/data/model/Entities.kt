package com.example.data.model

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
    val isDefault: Boolean = false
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
        Index("walletId")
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
