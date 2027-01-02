package com.example.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.FakeRemote
import com.example.TestDevice
import com.example.data.cloud.CloudException
import com.example.data.model.BudgetEntity
import com.example.data.model.RecurringRuleEntity
import com.example.data.sync.LinkCheck
import com.example.data.sync.LinkMode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SyncEngineTest {
    private val remote = FakeRemote()
    private val a = TestDevice("a", remote)
    private val b = TestDevice("b", remote)

    private suspend fun TestDevice.sync() = engine!!.sync(UID)
    private suspend fun TestDevice.expectFailure() = try { sync(); fail("expected failure") } catch (e: CloudException) { }

    /** Both devices hold one shared wallet with 1000 and one category. */
    private suspend fun linkBoth() {
        a.wallet("Cash", 1_000L)
        a.category("Food")
        assertEquals(LinkCheck.CLOUD_EMPTY, a.engine!!.checkLink(UID))
        a.engine.link(UID, LinkMode.MERGE)
        assertEquals(LinkCheck.DEVICE_EMPTY, b.engine!!.checkLink(UID))
        b.engine.link(UID, LinkMode.USE_CLOUD)
        tick()
    }

    private fun tick() { a.time += 120_000L; b.time += 120_000L }

    private suspend fun settle() {
        repeat(2) { a.sync(); b.sync() }
        assertEquals(a.describe(), b.describe())
        listOf(a, b).forEach {
            assertEquals(emptyList<Any>(), it.finance.findBalanceMismatches())
            assertEquals(emptyList<Any>(), it.syncDao.getUnsynced())
        }
        val writes = remote.pushes
        a.sync(); b.sync()
        assertEquals("an idle sync must not write", writes, remote.pushes)
    }

    private suspend fun TestDevice.cash() = dao.getAllWalletsList().single { it.name == "Cash" }

    @Test
    fun `changes travel both ways`() = runBlocking {
        linkBoth()
        a.spend(a.cash(), 100L, a.dao.getAllCategoriesList().single(), note = "from a")
        b.spend(b.cash(), 30L, note = "from b")
        settle()
        assertEquals(870L, a.balance("Cash"))
        assertEquals(2, b.transactions().size)
    }

    @Test
    fun `edits and deletions propagate`() = runBlocking {
        linkBoth()
        val first = a.spend(a.cash(), 100L)
        a.spend(a.cash(), 200L)
        settle(); tick()
        a.finance.saveTransaction(a.dao.getTransactionById(first)!!.copy(amount = 150L))
        b.finance.deleteTransaction(b.transactions().single { it.amount == 200L })
        settle()
        assertEquals(listOf(150L), a.transactions().map { it.amount })
        assertEquals(850L, b.balance("Cash"))
        assertEquals(0, a.syncDao.getConflicts().size + b.syncDao.getConflicts().size)
    }

    @Test
    fun `concurrent edits keep the later one and remember the other`() = runBlocking {
        linkBoth()
        a.spend(a.cash(), 100L)
        settle(); tick()
        a.finance.saveTransaction(a.transactions().single().copy(amount = 111L))
        b.time += 5_000L
        b.finance.saveTransaction(b.transactions().single().copy(amount = 222L))
        settle()
        assertEquals(listOf(222L), a.transactions().map { it.amount })
        val (device, conflict) = listOf(a, b).flatMap { d -> d.syncDao.getConflicts().map { d to it } }.single { it.second.discardedJson != null }
        assertTrue(conflict.discardedJson!!.contains("111"))
        tick()
        device.engine!!.restoreDiscarded(conflict.id)
        settle()
        assertEquals(listOf(111L), b.transactions().map { it.amount })
    }

    @Test
    fun `an edit survives a deletion made elsewhere, in either order`() = runBlocking {
        linkBoth()
        a.spend(a.cash(), 100L)
        a.spend(a.cash(), 500L)
        settle(); tick()
        a.finance.deleteTransaction(a.transactions().single { it.amount == 100L })
        b.finance.saveTransaction(b.transactions().single { it.amount == 100L }.copy(amount = 101L))
        b.finance.deleteTransaction(b.transactions().single { it.amount == 500L })
        a.finance.saveTransaction(a.transactions().single { it.amount == 500L }.copy(amount = 501L))
        settle()
        assertEquals(listOf(101L, 501L), a.transactions().map { it.amount }.sorted())
    }

    @Test
    fun `offline and lost confirmations neither lose nor duplicate`() = runBlocking {
        linkBoth()
        a.spend(a.cash(), 100L)
        remote.offline = true
        a.expectFailure()
        assertEquals(1, a.syncDao.getUnsynced().size)
        remote.offline = false
        remote.loseAcknowledgement = true
        a.expectFailure()
        assertEquals("the write did arrive", 1, remote.stored.values.count { it.second.kind.name == "TRANSACTION" })
        // Edited again before the retry: still our own record, not a conflict.
        a.time += 1_000L
        a.finance.saveTransaction(a.transactions().single().copy(amount = 120L))
        settle()
        assertEquals(listOf(120L), b.transactions().map { it.amount })
        assertEquals(0, a.syncDao.getConflicts().size)
    }

    @Test
    fun `losing a race is resolved within the same sync`() = runBlocking {
        linkBoth()
        a.spend(a.cash(), 100L)
        settle(); tick()
        a.finance.saveTransaction(a.transactions().single().copy(amount = 111L))
        b.time += 1_000L
        b.finance.saveTransaction(b.transactions().single().copy(amount = 222L))
        remote.beforeNextPush = { b.sync() }
        a.sync()
        assertEquals(listOf(222L), a.transactions().map { it.amount })
        settle()
    }

    @Test
    fun `a wallet deleted on one device but used on the other comes back`() = runBlocking {
        linkBoth()
        a.wallet("Bank", 50L)
        settle(); tick()
        a.finance.deleteWallet(a.dao.getAllWalletsList().single { it.name == "Bank" })
        b.spend(b.dao.getAllWalletsList().single { it.name == "Bank" }, 20L)
        settle()
        assertEquals(30L, a.balance("Bank"))
        assertEquals(1, a.transactions().size)
    }

    @Test
    fun `two budgets for the same category and month become one`() = runBlocking {
        linkBoth()
        listOf(a to 100L, b to 200L).forEach { (device, limit) ->
            val food = device.dao.getAllCategoriesList().single()
            device.finance.upsertBudget(BudgetEntity(categoryId = food.id, yearMonth = "2026-06", limitAmount = limit))
        }
        settle()
        assertEquals(1, a.dao.getAllBudgetsList().size)
    }

    @Test
    fun `a recurring payment due on both devices is recorded once`() = runBlocking {
        linkBoth()
        a.finance.saveRecurringRule(
            RecurringRuleEntity(type = "EXPENSE", walletId = a.cash().id, amount = 10L, unit = "DAY", interval = 1, startAt = a.time + 1_000L, nextDueAt = a.time + 1_000L)
        )
        settle()
        repeat(3) { a.time += 86_400_000L; b.time += 86_400_000L }
        assertEquals(3, a.finance.generateDueRecurring())
        assertEquals(3, b.finance.generateDueRecurring())
        settle()
        assertEquals(3, a.transactions().size)
        assertEquals(970L, b.balance("Cash"))
    }

    @Test
    fun `merging two used phones unites equal records and keeps the rest`() = runBlocking {
        listOf(a, b).forEach { it.finance.ensureSeeded() }
        val defaults = a.dao.getAllCategoriesList().size
        val cashA = a.dao.getAllWalletsList().single()
        val cashB = b.dao.getAllWalletsList().single()
        repeat(2) { a.spend(cashA, 50L, at = a.time, note = "twice") }
        b.spend(cashB, 50L, at = b.time, note = "twice")
        b.spend(cashB, 7L, note = "only b")
        a.engine!!.link(UID, LinkMode.MERGE)
        assertEquals(LinkCheck.NEEDS_DECISION, b.engine!!.checkLink(UID))
        b.engine.link(UID, LinkMode.MERGE)
        settle()
        assertEquals(defaults, b.dao.getAllCategoriesList().size)
        assertEquals(1, b.dao.getAllWalletsList().size)
        assertEquals(listOf("only b", "twice", "twice"), a.transactions().map { it.note }.sorted())
        assertEquals(1, b.safetyCopies.list().size)
    }

    @Test
    fun `choosing this device replaces the cloud ledger on every device`() = runBlocking {
        linkBoth()
        a.spend(a.cash(), 100L)
        settle(); tick()
        b.finance.startFresh() // unlinks: must not reach the cloud as deletions
        a.sync()
        assertEquals(1, a.transactions().size)
        b.earn(b.dao.getAllWalletsList().single(), 9L)
        b.engine!!.link(UID, LinkMode.USE_DEVICE)
        settle()
        assertEquals(listOf(9L), a.transactions().map { it.amount })
    }

    @Test
    fun `restoring a backup unlinks and later merges without duplicates`() = runBlocking {
        linkBoth()
        a.spend(a.cash(), 100L)
        settle(); tick()
        val backup = b.finance.readSnapshot()
        a.finance.saveTransaction(a.transactions().single().copy(amount = 130L))
        a.sync()
        b.finance.replaceWithSnapshot(backup)
        assertEquals(null, b.preferences.syncOwner.value)
        b.engine!!.link(UID, LinkMode.MERGE)
        settle()
        assertEquals(listOf(130L), b.transactions().map { it.amount })
    }

    @Test
    fun `one rejected record does not block the others`() = runBlocking {
        linkBoth()
        a.spend(a.cash(), 1L)
        a.spend(a.cash(), 666L)
        a.spend(a.cash(), 2L)
        remote.reject = { it.data["amount"] == 666L }
        assertEquals(1, a.sync().failed)
        b.sync()
        assertEquals(listOf(1L, 2L), b.transactions().map { it.amount }.sorted())
        remote.reject = { false }
        settle()
        assertEquals(3, b.transactions().size)
    }

    @Test
    fun `a deleted category is released everywhere`() = runBlocking {
        linkBoth()
        a.spend(a.cash(), 5L, a.dao.getAllCategoriesList().single())
        settle(); tick()
        a.finance.deleteCategory(a.dao.getAllCategoriesList().single())
        b.spend(b.cash(), 6L, b.dao.getAllCategoriesList().single())
        settle()
        assertEquals(listOf(5L, 6L), a.transactions().map { it.amount }.sorted())
    }

    private companion object { const val UID = "user-1" }
}
