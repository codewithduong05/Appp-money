package com.example.data.backup

import com.example.data.model.BudgetEntity
import com.example.data.model.CategoryEntity
import com.example.data.model.RecordKind
import com.example.data.model.RecurringRuleEntity
import com.example.data.model.SavingsGoalEntity
import com.example.data.model.TransactionEntity
import com.example.data.model.TxTemplateEntity
import com.example.data.model.WalletEntity
import com.example.data.repository.LedgerSnapshot
import com.example.domain.AppTime

typealias Fields = Map<String, Any>

/** A record in the snapshot could not be read. Restoring without it would silently lose data. */
class CorruptRecordException(kind: RecordKind, id: Any?, field: String) :
    IllegalArgumentException("Bản ghi ${kind.name} $id bị lỗi ở trường '$field'.")

/**
 * Converts a [LedgerSnapshot] to and from plain field maps. The names are those of the existing
 * Firestore schema (firebase-blueprint.json); cloud backup and JSON export share them.
 */
object SnapshotCodec {
    fun encode(snapshot: LedgerSnapshot): Map<RecordKind, List<Fields>> {
        fun syncId(kind: RecordKind, id: Long) = "syncId" to snapshot.syncIds[kind]?.get(id)
        return mapOf(
            RecordKind.WALLET to snapshot.wallets.map {
                fields(
                    "localId" to it.id, syncId(RecordKind.WALLET, it.id), "name" to it.name,
                    "balance" to it.balance, "openingBalance" to it.openingBalance,
                    "iconKey" to it.iconKey, "colorHex" to it.colorHex, "defaultWallet" to it.isDefault
                )
            },
            RecordKind.CATEGORY to snapshot.categories.map {
                fields(
                    "localId" to it.id, syncId(RecordKind.CATEGORY, it.id), "name" to it.name, "type" to it.type,
                    "iconKey" to it.iconKey, "colorHex" to it.colorHex, "parentLocalId" to it.parentId
                )
            },
            RecordKind.TRANSACTION to snapshot.transactions.map {
                fields(
                    "localId" to it.id, syncId(RecordKind.TRANSACTION, it.id), "walletLocalId" to it.walletId,
                    "toWalletLocalId" to it.toWalletId, "categoryLocalId" to it.categoryId, "type" to it.type,
                    "amount" to it.amount, "note" to it.note, "timestamp" to it.timestamp, "yearMonth" to it.yearMonth
                )
            },
            RecordKind.BUDGET to snapshot.budgets.map {
                fields(
                    "localId" to it.id, syncId(RecordKind.BUDGET, it.id), "categoryLocalId" to it.categoryId,
                    "yearMonth" to it.yearMonth, "limitAmount" to it.limitAmount,
                    "alertThresholdPercent" to it.alertThresholdPercent.toLong(), "alertsEnabled" to it.alertsEnabled
                )
            },
            RecordKind.RECURRING to snapshot.recurring.map {
                fields(
                    "localId" to it.id, syncId(RecordKind.RECURRING, it.id), "walletLocalId" to it.walletId,
                    "toWalletLocalId" to it.toWalletId, "categoryLocalId" to it.categoryId, "type" to it.type,
                    "amount" to it.amount, "note" to it.note, "unit" to it.unit, "interval" to it.interval.toLong(),
                    "startAt" to it.startAt, "nextDueAt" to it.nextDueAt, "endAt" to it.endAt, "isActive" to it.isActive
                )
            },
            RecordKind.GOAL to snapshot.goals.map {
                fields(
                    "localId" to it.id, syncId(RecordKind.GOAL, it.id), "name" to it.name,
                    "targetAmount" to it.targetAmount, "savedAmount" to it.savedAmount, "startAt" to it.startAt,
                    "deadline" to it.deadline, "walletLocalId" to it.walletId, "note" to it.note
                )
            },
            RecordKind.TEMPLATE to snapshot.templates.map {
                fields(
                    "localId" to it.id, syncId(RecordKind.TEMPLATE, it.id), "name" to it.name, "type" to it.type,
                    "amount" to it.amount, "walletLocalId" to it.walletId, "toWalletLocalId" to it.toWalletId,
                    "categoryLocalId" to it.categoryId, "note" to it.note
                )
            }
        )
    }

    fun decode(records: Map<RecordKind, List<Fields>>): LedgerSnapshot {
        fun <T> read(kind: RecordKind, build: Reader.() -> T): List<T> =
            records[kind].orEmpty().map { Reader(kind, it).build() }

        val walletRows = records[RecordKind.WALLET].orEmpty()
        return LedgerSnapshot(
            wallets = read(RecordKind.WALLET) {
                WalletEntity(
                    id = long("localId"), name = text("name"), balance = long("balance"), iconKey = text("iconKey"),
                    colorHex = long("colorHex"), isDefault = flag("defaultWallet"),
                    openingBalance = longOrNull("openingBalance") ?: 0L
                )
            },
            categories = read(RecordKind.CATEGORY) {
                CategoryEntity(
                    id = long("localId"), name = text("name"), type = text("type"), iconKey = text("iconKey"),
                    colorHex = long("colorHex"), parentId = longOrNull("parentLocalId")
                )
            },
            transactions = read(RecordKind.TRANSACTION) {
                TransactionEntity(
                    id = long("localId"), walletId = long("walletLocalId"), toWalletId = longOrNull("toWalletLocalId"),
                    categoryId = longOrNull("categoryLocalId"), type = text("type"), amount = long("amount"),
                    note = text("note"), timestamp = long("timestamp"), yearMonth = AppTime.yearMonth(long("timestamp"))
                )
            },
            budgets = read(RecordKind.BUDGET) {
                BudgetEntity(
                    id = long("localId"), categoryId = long("categoryLocalId"), yearMonth = text("yearMonth"),
                    limitAmount = long("limitAmount"), alertThresholdPercent = long("alertThresholdPercent").toInt(),
                    alertsEnabled = flag("alertsEnabled")
                )
            },
            recurring = read(RecordKind.RECURRING) {
                RecurringRuleEntity(
                    id = long("localId"), type = text("type"), walletId = long("walletLocalId"),
                    toWalletId = longOrNull("toWalletLocalId"), categoryId = longOrNull("categoryLocalId"),
                    amount = long("amount"), note = text("note"), unit = text("unit"), interval = long("interval").toInt(),
                    startAt = long("startAt"), nextDueAt = long("nextDueAt"), endAt = longOrNull("endAt"),
                    isActive = flag("isActive")
                )
            },
            goals = read(RecordKind.GOAL) {
                SavingsGoalEntity(
                    id = long("localId"), name = text("name"), targetAmount = long("targetAmount"),
                    savedAmount = long("savedAmount"), startAt = long("startAt"), deadline = longOrNull("deadline"),
                    walletId = longOrNull("walletLocalId"), note = text("note")
                )
            },
            templates = read(RecordKind.TEMPLATE) {
                TxTemplateEntity(
                    id = long("localId"), name = text("name"), type = text("type"), amount = long("amount"),
                    walletId = long("walletLocalId"), toWalletId = longOrNull("toWalletLocalId"),
                    categoryId = longOrNull("categoryLocalId"), note = text("note")
                )
            },
            syncIds = records.mapValues { (kind, rows) ->
                rows.mapNotNull { row ->
                    (row["syncId"] as? String)?.let { Reader(kind, row).long("localId") to it }
                }.toMap()
            },
            hasOpeningBalances = walletRows.all { "openingBalance" in it }
        )
    }

    private fun fields(vararg pairs: Pair<String, Any?>): Fields =
        buildMap { pairs.forEach { (key, value) -> if (value != null) put(key, value) } }

    private class Reader(private val kind: RecordKind, private val row: Fields) {
        private fun fail(name: String): Nothing = throw CorruptRecordException(kind, row["localId"], name)
        fun longOrNull(name: String): Long? = when (val value = row[name]) {
            null -> null
            is Long -> value
            is Int -> value.toLong()
            else -> fail(name) // a Double here would mean money lost precision somewhere
        }
        fun long(name: String): Long = longOrNull(name) ?: fail(name)
        fun text(name: String): String = row[name] as? String ?: fail(name)
        fun flag(name: String): Boolean = row[name] as? Boolean ?: fail(name)
    }
}
