package com.example.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.TestDevice
import com.example.at
import com.example.data.backup.LocalArchive
import com.example.data.backup.SnapshotCodec
import com.example.data.backup.SnapshotValidator
import com.example.data.backup.CorruptRecordException
import com.example.data.model.RecordKind
import com.example.data.model.RecurringRuleEntity
import com.example.data.model.SavingsGoalEntity
import com.example.data.model.TxTemplateEntity
import com.example.data.repository.LedgerSnapshot
import com.example.domain.ValidationException
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SnapshotTest {
    private suspend fun filled(device: TestDevice): LedgerSnapshot {
        device.finance.loadSampleData()
        val wallet = device.dao.getAllWalletsList().first()
        device.spend(wallet, 12_345L, at = at(2026, 6, 14), note = "Phở \"đặc biệt\", +rau\nbàn 5")
        device.finance.saveRecurringRule(
            RecurringRuleEntity(type = "EXPENSE", walletId = wallet.id, amount = 9L, unit = "WEEK", interval = 2, startAt = device.time, nextDueAt = device.time)
        )
        device.finance.saveGoal(SavingsGoalEntity(name = "Xe", targetAmount = 5L, startAt = device.time, deadline = at(2027, 1, 1)))
        device.finance.saveTemplate(TxTemplateEntity(name = "Trưa", type = "EXPENSE", amount = 1L, walletId = wallet.id))
        return device.finance.readSnapshot()
    }

    @Test
    fun `JSON export and import reproduce everything`() = runBlocking {
        val original = filled(TestDevice("a"))
        val restored = LocalArchive.fromJson(LocalArchive.toJson(original))
        assertEquals(original, restored.snapshot)
        assertEquals(emptyList<String>(), restored.warnings)

        val other = TestDevice("b")
        other.finance.loadSampleData()
        other.finance.replaceWithSnapshot(restored.snapshot)
        assertEquals(original, other.finance.readSnapshot())
    }

    @Test
    fun `CSV has a BOM, escaped cells and no formulas`() = runBlocking {
        val device = TestDevice("c")
        val snapshot = filled(device)
        device.spend(device.dao.getAllWalletsList().first(), 1L, note = "=HYPERLINK(\"x\")")
        val csv = LocalArchive.toCsv(device.finance.readSnapshot())
        assertTrue(csv.startsWith("\uFEFF"))
        assertTrue(csv.contains("\"Phở \"\"đặc biệt\"\", +rau\nbàn 5\""))
        assertTrue(!csv.contains(",=HYPERLINK") && !csv.contains(",\"=HYPERLINK"))
        assertTrue(snapshot.transactions.isNotEmpty())
    }

    @Test
    fun `damaged files are refused and local data stays`() = runBlocking {
        val device = TestDevice("d")
        val snapshot = filled(device)
        val before = device.describe()
        listOf(
            "", "not json", "{}", "[]",
            LocalArchive.toJson(snapshot).dropLast(50),
            JSONObject(LocalArchive.toJson(snapshot)).put("schemaVersion", 99).toString()
        ).forEach { broken -> assertThrows(broken.take(20), ValidationException::class.java) { LocalArchive.fromJson(broken) } }

        // Structurally valid, but the balances contradict the transactions: all or nothing.
        val wrong = snapshot.copy(wallets = snapshot.wallets.map { it.copy(balance = it.balance + 1) })
        try {
            device.finance.replaceWithSnapshot(SnapshotValidator.validate(wrong).snapshot)
            throw AssertionError("accepted")
        } catch (expected: ValidationException) {
        }
        assertEquals(before, device.describe())
    }

    @Test
    fun `a record with a missing amount is an error, never a zero`() = runBlocking<Unit> {
        val records = SnapshotCodec.encode(filled(TestDevice("e")))
        val broken = records + (RecordKind.TRANSACTION to records.getValue(RecordKind.TRANSACTION).map { it - "amount" })
        assertThrows(CorruptRecordException::class.java) { SnapshotCodec.decode(broken) }
    }

    @Test
    fun `a backup from before opening balances keeps its balances`() = runBlocking {
        val snapshot = filled(TestDevice("f"))
        val old = SnapshotCodec.encode(snapshot).mapValues { (_, rows) -> rows.map { it - "openingBalance" - "syncId" } }
        val device = TestDevice("g")
        device.finance.replaceWithSnapshot(SnapshotValidator.validate(SnapshotCodec.decode(old)).snapshot)
        assertEquals(snapshot.wallets, device.dao.getAllWalletsList())
    }

    @Test
    fun `only the newest safety copies are kept`() = runBlocking {
        val device = TestDevice("h")
        val snapshot = filled(device)
        (1..8).forEach { device.safetyCopies.save(snapshot, at(2026, 6, it)) }
        assertEquals(5, device.safetyCopies.list().size)
        assertEquals(snapshot, LocalArchive.fromJson(device.safetyCopies.list().first().readText()).snapshot)
    }
}
