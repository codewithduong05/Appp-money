package com.example.data.repository

import com.example.data.model.BudgetEntity
import com.example.data.model.CategoryEntity
import com.example.data.model.RecordKind
import com.example.data.model.RecurringRuleEntity
import com.example.data.model.SavingsGoalEntity
import com.example.data.model.TransactionEntity
import com.example.data.model.TxTemplateEntity
import com.example.data.model.WalletEntity

/** Everything the user owns, read in one database transaction. Shared by cloud backup, restore and JSON export. */
data class LedgerSnapshot(
    val wallets: List<WalletEntity>,
    val categories: List<CategoryEntity>,
    val transactions: List<TransactionEntity>,
    val budgets: List<BudgetEntity>,
    val recurring: List<RecurringRuleEntity> = emptyList(),
    val goals: List<SavingsGoalEntity> = emptyList(),
    val templates: List<TxTemplateEntity> = emptyList(),
    /** Stable ids, so a restored device still recognises its records when it synchronizes. */
    val syncIds: Map<RecordKind, Map<Long, String>> = emptyMap(),
    /** False for backups made before opening balances existed; they are then derived from the balance. */
    val hasOpeningBalances: Boolean = true
) {
    val counts: SnapshotCounts
        get() = SnapshotCounts(
            wallets.size, categories.size, transactions.size, budgets.size,
            recurring.size, goals.size, templates.size
        )
}

data class SnapshotCounts(
    val wallets: Int = 0,
    val categories: Int = 0,
    val transactions: Int = 0,
    val budgets: Int = 0,
    val recurring: Int = 0,
    val goals: Int = 0,
    val templates: Int = 0
) {
    val total: Int get() = wallets + categories + transactions + budgets + recurring + goals + templates

    fun describe(): String = buildList {
        add("$wallets ví")
        add("$categories danh mục")
        add("$transactions giao dịch")
        add("$budgets ngân sách")
        if (recurring > 0) add("$recurring định kỳ")
        if (goals > 0) add("$goals mục tiêu")
        if (templates > 0) add("$templates mẫu")
    }.joinToString(" · ")
}
