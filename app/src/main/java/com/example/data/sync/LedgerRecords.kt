package com.example.data.sync

import com.example.data.dao.FinanceDao
import com.example.data.dao.SyncDao
import com.example.data.model.BudgetEntity
import com.example.data.model.CategoryEntity
import com.example.data.model.RecordKind
import com.example.data.model.RecurringRuleEntity
import com.example.data.model.SavingsGoalEntity
import com.example.data.model.TransactionEntity
import com.example.data.model.TxTemplateEntity
import com.example.data.model.WalletEntity
import com.example.domain.AppTime

/** The record refers to a wallet or category this device does not have (any more). */
class MissingReferenceException(val syncId: String) : Exception("Missing reference $syncId")

/** Translates between local rows, which use local ids, and sync data, which uses global sync ids. */
class LedgerRecords(private val dao: FinanceDao, private val syncDao: SyncDao) {

    /** Sync data of a local record, or null when the row does not exist. */
    suspend fun read(kind: RecordKind, localId: Long): Map<String, Any>? = when (kind) {
        RecordKind.WALLET -> dao.getWalletById(localId)?.let {
            // The balance is deliberately absent: every device derives it from the merged ledger.
            data(
                "name" to it.name, "openingBalance" to it.openingBalance, "iconKey" to it.iconKey,
                "colorHex" to it.colorHex, "isDefault" to it.isDefault
            )
        }
        RecordKind.CATEGORY -> dao.getCategoryById(localId)?.let {
            data(
                "name" to it.name, "type" to it.type, "iconKey" to it.iconKey, "colorHex" to it.colorHex,
                "parent" to global(RecordKind.CATEGORY, it.parentId)
            )
        }
        RecordKind.TRANSACTION -> dao.getTransactionById(localId)?.let {
            data(
                "type" to it.type, "amount" to it.amount, "note" to it.note, "timestamp" to it.timestamp,
                "wallet" to global(RecordKind.WALLET, it.walletId), "toWallet" to global(RecordKind.WALLET, it.toWalletId),
                "category" to global(RecordKind.CATEGORY, it.categoryId)
            )
        }
        RecordKind.BUDGET -> dao.getBudgetById(localId)?.let {
            data(
                "category" to global(RecordKind.CATEGORY, it.categoryId), "yearMonth" to it.yearMonth,
                "limitAmount" to it.limitAmount, "alertThresholdPercent" to it.alertThresholdPercent.toLong(),
                "alertsEnabled" to it.alertsEnabled
            )
        }
        RecordKind.RECURRING -> dao.getRecurringRuleById(localId)?.let {
            data(
                "type" to it.type, "amount" to it.amount, "note" to it.note, "unit" to it.unit,
                "interval" to it.interval.toLong(), "startAt" to it.startAt, "nextDueAt" to it.nextDueAt,
                "endAt" to it.endAt, "isActive" to it.isActive,
                "wallet" to global(RecordKind.WALLET, it.walletId), "toWallet" to global(RecordKind.WALLET, it.toWalletId),
                "category" to global(RecordKind.CATEGORY, it.categoryId)
            )
        }
        RecordKind.GOAL -> dao.getGoalById(localId)?.let {
            data(
                "name" to it.name, "targetAmount" to it.targetAmount, "savedAmount" to it.savedAmount,
                "startAt" to it.startAt, "deadline" to it.deadline, "note" to it.note,
                "wallet" to global(RecordKind.WALLET, it.walletId)
            )
        }
        RecordKind.TEMPLATE -> dao.getTemplateById(localId)?.let {
            data(
                "name" to it.name, "type" to it.type, "amount" to it.amount, "note" to it.note,
                "wallet" to global(RecordKind.WALLET, it.walletId), "toWallet" to global(RecordKind.WALLET, it.toWalletId),
                "category" to global(RecordKind.CATEGORY, it.categoryId)
            )
        }
    }

    /** Creates ([localId] = 0) or overwrites a local row from sync data and returns its local id. */
    suspend fun write(kind: RecordKind, localId: Long, data: Map<String, Any>): Long {
        val newId = when (kind) {
            RecordKind.WALLET -> dao.insertWallet(
                WalletEntity(
                    id = localId, name = data.text("name"), balance = 0L, iconKey = data.text("iconKey"),
                    colorHex = data.long("colorHex"), isDefault = data.flag("isDefault"),
                    openingBalance = data.long("openingBalance")
                )
            )
            RecordKind.CATEGORY -> dao.insertCategory(
                CategoryEntity(
                    id = localId, name = data.text("name"), type = data.text("type"), iconKey = data.text("iconKey"),
                    colorHex = data.long("colorHex"), parentId = local(data["parent"])
                )
            )
            RecordKind.TRANSACTION -> dao.insertTransaction(
                TransactionEntity(
                    id = localId, type = data.text("type"), amount = data.long("amount"), note = data.text("note"),
                    timestamp = data.long("timestamp"), yearMonth = AppTime.yearMonth(data.long("timestamp")),
                    walletId = requireLocal(data["wallet"]), toWalletId = local(data["toWallet"]),
                    categoryId = local(data["category"])
                )
            )
            RecordKind.BUDGET -> dao.upsertBudget(
                BudgetEntity(
                    id = localId, categoryId = requireLocal(data["category"]), yearMonth = data.text("yearMonth"),
                    limitAmount = data.long("limitAmount"), alertThresholdPercent = data.long("alertThresholdPercent").toInt(),
                    alertsEnabled = data.flag("alertsEnabled")
                )
            )
            RecordKind.RECURRING -> dao.upsertRecurringRule(
                RecurringRuleEntity(
                    id = localId, type = data.text("type"), amount = data.long("amount"), note = data.text("note"),
                    unit = data.text("unit"), interval = data.long("interval").toInt(), startAt = data.long("startAt"),
                    nextDueAt = data.long("nextDueAt"), endAt = data["endAt"] as? Long, isActive = data.flag("isActive"),
                    walletId = requireLocal(data["wallet"]), toWalletId = local(data["toWallet"]),
                    categoryId = local(data["category"])
                )
            )
            RecordKind.GOAL -> dao.upsertGoal(
                SavingsGoalEntity(
                    id = localId, name = data.text("name"), targetAmount = data.long("targetAmount"),
                    savedAmount = data.long("savedAmount"), startAt = data.long("startAt"),
                    deadline = data["deadline"] as? Long, walletId = local(data["wallet"]), note = data.text("note")
                )
            )
            RecordKind.TEMPLATE -> dao.upsertTemplate(
                TxTemplateEntity(
                    id = localId, name = data.text("name"), type = data.text("type"), amount = data.long("amount"),
                    note = data.text("note"), walletId = requireLocal(data["wallet"]), toWalletId = local(data["toWallet"]),
                    categoryId = local(data["category"])
                )
            )
        }
        return if (localId != 0L) localId else newId
    }

    suspend fun delete(kind: RecordKind, localId: Long) = when (kind) {
        RecordKind.WALLET -> dao.getWalletById(localId)?.let { dao.deleteWallet(it) } ?: Unit
        RecordKind.CATEGORY -> dao.getCategoryById(localId)?.let { dao.deleteCategory(it) } ?: Unit
        RecordKind.TRANSACTION -> dao.deleteTransactionById(localId)
        RecordKind.BUDGET -> dao.deleteBudgetById(localId)
        RecordKind.RECURRING -> dao.deleteRecurringRuleById(localId)
        RecordKind.GOAL -> dao.deleteGoalById(localId)
        RecordKind.TEMPLATE -> dao.deleteTemplateById(localId)
    }

    private suspend fun global(kind: RecordKind, localId: Long?): String? =
        localId?.let { syncDao.find(kind.name, it)?.syncId }

    /** Null stays null; a reference to something this device lacks is an error the caller must resolve. */
    private suspend fun local(reference: Any?): Long? = (reference as? String)?.let { syncId ->
        syncDao.findBySyncId(syncId)?.takeIf { !it.deleted }?.localId ?: throw MissingReferenceException(syncId)
    }

    private suspend fun requireLocal(reference: Any?): Long = local(reference) ?: throw MissingReferenceException("")

    private fun data(vararg pairs: Pair<String, Any?>): Map<String, Any> =
        buildMap { pairs.forEach { (key, value) -> if (value != null) put(key, value) } }

    private fun Map<String, Any>.long(name: String) = this[name] as? Long ?: error("Invalid field $name")
    private fun Map<String, Any>.text(name: String) = this[name] as? String ?: error("Invalid field $name")
    private fun Map<String, Any>.flag(name: String) = this[name] as? Boolean ?: error("Invalid field $name")
}
