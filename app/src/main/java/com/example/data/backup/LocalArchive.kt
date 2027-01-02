package com.example.data.backup

import com.example.data.db.AppDatabase
import com.example.data.model.RecordKind
import com.example.data.model.TransactionType
import com.example.data.repository.LedgerSnapshot
import com.example.domain.AppTime
import com.example.domain.ValidationException
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File

/** JSON export/import, CSV export, and the safety copies taken before local data is replaced. */
object LocalArchive {
    private const val FORMAT = "so-thu-chi-backup"

    fun toJson(snapshot: LedgerSnapshot, exportedAt: Long = System.currentTimeMillis()): String =
        JSONObject().apply {
            put("format", FORMAT)
            put("schemaVersion", AppDatabase.SCHEMA_VERSION)
            put("exportedAt", exportedAt)
            SnapshotCodec.encode(snapshot).forEach { (kind, rows) ->
                put(kind.name, JSONArray(rows.map { JSONObject(it) }))
            }
        }.toString()

    /** Parses and validates; throws [ValidationException] with a message that can be shown. */
    fun fromJson(json: String): SnapshotValidator.Result {
        val root = try {
            JSONObject(json)
        } catch (e: JSONException) {
            throw ValidationException("Tệp không đúng định dạng JSON.")
        }
        if (root.optString("format") != FORMAT) throw ValidationException("Đây không phải tệp sao lưu của Sổ Thu Chi.")
        if (root.optInt("schemaVersion") > AppDatabase.SCHEMA_VERSION) {
            throw ValidationException("Tệp được tạo bởi phiên bản ứng dụng mới hơn. Vui lòng cập nhật ứng dụng.")
        }
        val records = RecordKind.entries.associateWith { kind ->
            val rows = root.optJSONArray(kind.name) ?: JSONArray()
            List(rows.length()) { rows.getJSONObject(it).toFields() }
        }
        return try {
            SnapshotValidator.validate(SnapshotCodec.decode(records))
        } catch (e: CorruptRecordException) {
            throw ValidationException(e.message ?: "Tệp sao lưu bị lỗi.")
        }
    }

    /** UTF-8 with a byte order mark, which Excel needs to display Vietnamese correctly. */
    fun toCsv(snapshot: LedgerSnapshot, yearMonth: String? = null): String {
        val wallets = snapshot.wallets.associate { it.id to it.name }
        val categories = snapshot.categories.associateBy { it.id }
        val rows = snapshot.transactions
            .filter { yearMonth == null || it.yearMonth == yearMonth }
            .sortedWith(compareBy({ it.timestamp }, { it.id }))
            .map { tx ->
                val category = tx.categoryId?.let { categories[it] }
                val parent = category?.parentId?.let { categories[it] } ?: category
                val sign = if (tx.type == TransactionType.EXPENSE.name) "-" else ""
                listOf(
                    AppTime.dayKey(tx.timestamp),
                    TransactionType.valueOf(tx.type).label,
                    sign + tx.amount,
                    parent?.name.orEmpty(),
                    category?.name.orEmpty().takeIf { category?.parentId != null }.orEmpty(),
                    wallets[tx.walletId].orEmpty(),
                    tx.toWalletId?.let { wallets[it] }.orEmpty(),
                    tx.note
                )
            }
        val header = listOf("Ngày", "Loại", "Số tiền (VND)", "Danh mục", "Danh mục con", "Ví", "Ví nhận", "Ghi chú")
        return "\uFEFF" + (listOf(header) + rows).joinToString("\r\n", postfix = "\r\n") { row ->
            row.joinToString(",", transform = ::csvCell)
        }
    }

    private fun csvCell(value: String): String {
        // A spreadsheet would execute a note such as "=HYPERLINK(...)"; a leading quote keeps it text.
        val isNumber = value.toLongOrNull() != null
        val safe = if (!isNumber && value.firstOrNull() in listOf('=', '+', '-', '@', '\t')) "'$value" else value
        return if (safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"${safe.replace("\"", "\"\"")}\"" else safe
    }

    /** Converts a JSON object to the field types Firestore also produces: String, Long, Boolean. */
    fun JSONObject.toFields(): Fields {
        val fields = mutableMapOf<String, Any>()
        for (key in keys()) {
            when (val value = this.get(key)) {
                is Int -> fields[key] = value.toLong()
                JSONObject.NULL -> Unit
                else -> fields[key] = value
            }
        }
        return fields
    }
}

/** Keeps the last few states of the ledger that were replaced by a restore, import or reset. */
class SafetyCopies(private val directory: File) {
    fun save(snapshot: LedgerSnapshot, at: Long = System.currentTimeMillis()): File {
        directory.mkdirs()
        val target = File(directory, "$at.json")
        val partial = File(directory, "$at.tmp")
        partial.writeText(LocalArchive.toJson(snapshot, at))
        check(partial.renameTo(target)) { "Không thể lưu bản dự phòng trên máy." }
        list().drop(KEEP).forEach { it.delete() }
        return target
    }

    /** Newest first. The file name is the time the copy was taken. */
    fun list(): List<File> = directory.listFiles { file -> file.extension == "json" }
        .orEmpty().sortedByDescending { it.nameWithoutExtension.toLongOrNull() ?: 0L }

    private companion object { const val KEEP = 5 }
}
