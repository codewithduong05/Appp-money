package com.example.domain

import com.example.data.model.CategoryEntity
import com.example.data.model.TransactionEntity
import com.example.data.model.TransactionType

/** A rule the user broke; [message] is Vietnamese and safe to show as is. */
class ValidationException(override val message: String) : IllegalArgumentException(message)

object TransactionValidator {
    const val MAX_AMOUNT = 999_999_999_999L
    const val MAX_NOTE_LENGTH = 500

    /** Returns null when the transaction may be recorded, otherwise the reason it may not. */
    fun validate(
        tx: TransactionEntity,
        walletExists: (Long) -> Boolean,
        categoryOf: (Long) -> CategoryEntity?
    ): String? {
        val type = TransactionType.entries.firstOrNull { it.name == tx.type }
            ?: return "Loại giao dịch không hợp lệ."
        if (tx.amount <= 0L) return "Số tiền phải lớn hơn 0."
        if (tx.amount > MAX_AMOUNT) return "Số tiền vượt quá giới hạn 999.999.999.999 ₫."
        if (tx.note.length > MAX_NOTE_LENGTH) return "Ghi chú tối đa $MAX_NOTE_LENGTH ký tự."
        if (AppTime.yearMonth(tx.timestamp) !in "2000-01".."2100-12") return "Ngày giao dịch không hợp lệ."
        if (!walletExists(tx.walletId)) return "Vui lòng chọn ví."
        if (type == TransactionType.TRANSFER) {
            val to = tx.toWalletId ?: return "Vui lòng chọn ví nhận."
            if (to == tx.walletId) return "Ví nhận phải khác ví chuyển."
            if (!walletExists(to)) return "Ví nhận không còn tồn tại."
            if (tx.categoryId != null) return "Giao dịch chuyển ví không gắn danh mục."
        } else {
            if (tx.toWalletId != null) return "Chỉ giao dịch chuyển ví mới có ví nhận."
            // A null category is legal: it is what remains after its category was deleted.
            val category = tx.categoryId?.let { categoryOf(it) ?: return "Danh mục không còn tồn tại." }
            if (category != null && category.type != type.name) {
                return "Danh mục ${category.name} không dùng cho giao dịch ${type.label.lowercase()}."
            }
        }
        return null
    }
}
