package com.example

import android.content.Context
import android.content.ContextWrapper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.SafetyCopies
import com.example.data.cloud.CloudException
import com.example.data.db.AppDatabase
import com.example.data.model.CategoryEntity
import com.example.data.model.TransactionEntity
import com.example.data.model.TransactionType
import com.example.data.model.WalletEntity
import com.example.data.preferences.UserPreferences
import com.example.data.repository.FinanceRepository
import com.example.data.sync.PullResult
import com.example.data.sync.PushOutcome
import com.example.data.sync.RemoteRecord
import com.example.data.sync.SyncCursor
import com.example.data.sync.SyncEngine
import com.example.data.sync.SyncRemote
import com.example.domain.AppTime
import java.io.File
import java.util.Calendar
import java.util.UUID

/** Midnight in Vietnam plus [hour]. */
fun at(year: Int, month: Int, day: Int, hour: Int = 12): Long =
    Calendar.getInstance(AppTime.zone).apply { clear(); set(year, month - 1, day, hour, 0, 0) }.timeInMillis

/** One phone: its own database, preferences and clock. */
class TestDevice(name: String, remote: SyncRemote? = null, var time: Long = at(2026, 6, 15)) {
    val context: Context = object : ContextWrapper(ApplicationProvider.getApplicationContext<Context>()) {
        override fun getApplicationContext(): Context = this
        override fun getSharedPreferences(file: String, mode: Int) = super.getSharedPreferences("$name-$file", mode)
    }
    val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
    val dao = database.financeDao()
    val syncDao = database.syncDao()
    val preferences = UserPreferences(context)
    val finance = FinanceRepository(database, { time }, { preferences.setSyncOwner(null) })
    val safetyCopies = SafetyCopies(File(context.cacheDir, "copies-$name-${UUID.randomUUID()}"))
    val engine: SyncEngine? = remote?.let { SyncEngine(database, finance, it, preferences, safetyCopies) { time } }

    suspend fun wallet(name: String, balance: Long = 0L): WalletEntity =
        dao.getWalletById(finance.saveWallet(WalletEntity(name = name, balance = balance, iconKey = "cash", colorHex = 1L)))!!

    suspend fun category(name: String, type: TransactionType = TransactionType.EXPENSE, parentId: Long? = null): CategoryEntity =
        CategoryEntity(name = name, type = type.name, iconKey = "food", colorHex = 1L, parentId = parentId)
            .let { it.copy(id = finance.addCategory(it)) }

    suspend fun spend(wallet: WalletEntity, amount: Long, category: CategoryEntity? = null, at: Long = time, note: String = ""): Long =
        finance.saveTransaction(tx(wallet, amount, TransactionType.EXPENSE, category?.id, at, note))

    suspend fun earn(wallet: WalletEntity, amount: Long, at: Long = time): Long =
        finance.saveTransaction(tx(wallet, amount, TransactionType.INCOME, null, at))

    suspend fun transfer(from: WalletEntity, to: WalletEntity, amount: Long, at: Long = time): Long =
        finance.saveTransaction(tx(from, amount, TransactionType.TRANSFER, null, at).copy(toWalletId = to.id))

    fun tx(wallet: WalletEntity, amount: Long, type: TransactionType, categoryId: Long? = null, at: Long = time, note: String = "") =
        TransactionEntity(walletId = wallet.id, categoryId = categoryId, type = type.name, amount = amount, note = note, timestamp = at, yearMonth = "")

    suspend fun balance(name: String): Long = dao.getAllWalletsList().single { it.name == name }.balance
    suspend fun transactions(): List<TransactionEntity> = dao.getAllTransactionsList()

    /** Content without local ids, for comparing two devices. */
    suspend fun describe(): String {
        val wallets = dao.getAllWalletsList().associateBy { it.id }
        val categories = dao.getAllCategoriesList().associateBy { it.id }
        return buildList {
            wallets.values.forEach { add("W ${it.name} ${it.openingBalance} ${it.balance}") }
            categories.values.forEach { add("C ${it.name} ${it.type} ${categories[it.parentId]?.name}") }
            transactions().forEach {
                add("T ${it.type} ${it.amount} ${it.note} ${it.timestamp} ${wallets[it.walletId]?.name} ${wallets[it.toWalletId]?.name} ${categories[it.categoryId]?.name}")
            }
            dao.getAllBudgetsList().forEach { add("B ${categories[it.categoryId]?.name} ${it.yearMonth} ${it.limitAmount}") }
            dao.getAllGoals().forEach { add("G ${it.name} ${it.targetAmount}") }
            dao.getAllRecurringRules().forEach { add("R ${it.amount} ${it.nextDueAt}") }
        }.sorted().joinToString("\n")
    }
}

/** Behaves like the Firestore ledger under the published rules: revisions grow by one, stale writes lose. */
class FakeRemote : SyncRemote {
    val stored = linkedMapOf<String, Pair<Long, RemoteRecord>>()
    private var clock = 1_000L
    var pushes = 0
    /** Throws before anything is written. */
    var offline = false
    /** Writes, then pretends the answer got lost. */
    var loseAcknowledgement = false
    var reject: (RemoteRecord) -> Boolean = { false }
    /** Runs once between another device's pull and push. */
    var beforeNextPush: (suspend () -> Unit)? = null

    private fun requireOnline() { if (offline) throw CloudException("offline", retryable = true) }

    override suspend fun hasData(uid: String): Boolean { requireOnline(); return stored.isNotEmpty() }

    override suspend fun pull(uid: String, since: SyncCursor?): PullResult {
        requireOnline()
        val rows = stored.values.filter { since == null || it.first >= since.seconds }.sortedBy { it.first }
        return PullResult(rows.map { it.second }, rows.lastOrNull()?.let { SyncCursor(it.first, 0) } ?: since)
    }

    override suspend fun fetch(uid: String, syncIds: List<String>) = syncIds.mapNotNull { stored[it]?.second }

    override suspend fun push(uid: String, records: List<RemoteRecord>): Map<String, PushOutcome> {
        beforeNextPush?.let { beforeNextPush = null; it() }
        requireOnline()
        pushes++
        if (records.any(reject)) throw CloudException("rejected", retryable = false)
        val outcomes = records.associate { record ->
            val current = stored[record.syncId]?.second
            record.syncId to if (current != null && current.rev != record.rev) PushOutcome.Stale(current) else {
                val rev = (current?.rev ?: 0L) + 1
                stored[record.syncId] = clock++ to
                    record.copy(rev = rev, data = if (record.deleted) current?.data.orEmpty() else record.data)
                PushOutcome.Accepted(rev)
            }
        }
        if (loseAcknowledgement) { loseAcknowledgement = false; throw CloudException("timeout", retryable = true) }
        return outcomes
    }
}
