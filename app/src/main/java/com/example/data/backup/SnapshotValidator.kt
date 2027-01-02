package com.example.data.backup

import com.example.data.model.RecurrenceUnit
import com.example.data.repository.LedgerSnapshot
import com.example.domain.TransactionValidator
import com.example.domain.ValidationException

/**
 * Checks a downloaded or imported snapshot before it may touch the database.
 *
 * Anything that would lose money or a transaction is an error. References whose loss is harmless
 * (a category label, a budget for a deleted category) are repaired and reported as warnings.
 */
object SnapshotValidator {
    data class Result(val snapshot: LedgerSnapshot, val warnings: List<String>)

    fun validate(input: LedgerSnapshot): Result {
        val warnings = mutableListOf<String>()
        if (input.wallets.isEmpty()) fail("không có ví nào")
        requireUnique("ví", input.wallets.map { it.id })
        requireUnique("danh mục", input.categories.map { it.id })
        requireUnique("giao dịch", input.transactions.map { it.id })
        requireUnique("ngân sách", input.budgets.map { it.id })

        val walletIds = input.wallets.mapTo(HashSet()) { it.id }
        val parents = input.categories.filter { it.parentId == null }.associateBy { it.id }
        var orphanChildren = 0
        val categories = input.categories.map { category ->
            val parent = category.parentId?.let { parents[it] }
            if (category.parentId != null && (parent == null || parent.type != category.type)) {
                orphanChildren++
                category.copy(parentId = null)
            } else {
                category
            }
        }
        if (orphanChildren > 0) warnings += "$orphanChildren danh mục con mất danh mục cha, được chuyển thành danh mục cha."
        val byId = categories.associateBy { it.id }

        var relabelled = 0
        val transactions = input.transactions.map { tx ->
            val category = tx.categoryId?.let { byId[it] }
            // Older versions could store a category of the wrong type; the amount is right, the label is not.
            val cleaned = if (tx.categoryId != null && category?.type != tx.type) {
                relabelled++
                tx.copy(categoryId = null)
            } else {
                tx
            }
            TransactionValidator.validate(cleaned, { it in walletIds }, { byId[it] })
                ?.let { fail("giao dịch ${tx.id}: $it") }
            cleaned
        }
        if (relabelled > 0) warnings += "$relabelled giao dịch có danh mục không còn hợp lệ, được chuyển về \"Khác\"."

        val budgets = input.budgets
            .filter { byId[it.categoryId] != null && it.limitAmount > 0L }
            .distinctBy { it.categoryId to it.yearMonth }
        (input.budgets.size - budgets.size).let { if (it > 0) warnings += "$it ngân sách không còn danh mục, bị bỏ qua." }

        val recurring = input.recurring.filter { rule ->
            rule.walletId in walletIds && (rule.toWalletId == null || rule.toWalletId in walletIds) &&
                rule.amount > 0L && RecurrenceUnit.entries.any { it.name == rule.unit }
        }.map { if (it.categoryId != null && byId[it.categoryId] == null) it.copy(categoryId = null) else it }
        (input.recurring.size - recurring.size).let { if (it > 0) warnings += "$it giao dịch định kỳ không hợp lệ, bị bỏ qua." }

        return Result(
            input.copy(
                categories = categories,
                transactions = transactions,
                budgets = budgets,
                recurring = recurring,
                goals = input.goals.map { if (it.walletId != null && it.walletId !in walletIds) it.copy(walletId = null) else it },
                templates = input.templates.filter { it.walletId in walletIds }
            ),
            warnings
        )
    }

    private fun requireUnique(label: String, ids: List<Long>) {
        if (ids.toHashSet().size != ids.size) fail("trùng mã $label")
    }

    private fun fail(reason: String): Nothing =
        throw ValidationException("Bản sao lưu không hợp lệ ($reason). Dữ liệu trên máy không bị thay đổi.")
}
