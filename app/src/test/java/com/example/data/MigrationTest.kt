package com.example.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.at
import com.example.data.db.AppDatabase
import com.example.data.repository.FinanceRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Opens database files exactly as the published versions created them. Room itself verifies the migrated schema. */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun createOld(version: Int, name: String) {
        val file = context.getDatabasePath(name).apply { parentFile!!.mkdirs(); delete() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val parent = if (version >= 2) ", parentId INTEGER DEFAULT NULL" else ""
            db.execSQL("CREATE TABLE wallets (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, balance INTEGER NOT NULL, iconKey TEXT NOT NULL, colorHex INTEGER NOT NULL, isDefault INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE categories (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, type TEXT NOT NULL, iconKey TEXT NOT NULL, colorHex INTEGER NOT NULL$parent)")
            if (version >= 2) db.execSQL("CREATE INDEX index_categories_parentId ON categories(parentId)")
            db.execSQL("CREATE TABLE transactions (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, walletId INTEGER NOT NULL, toWalletId INTEGER, categoryId INTEGER, type TEXT NOT NULL, amount INTEGER NOT NULL, note TEXT NOT NULL, timestamp INTEGER NOT NULL, yearMonth TEXT NOT NULL)")
            listOf("yearMonth", "categoryId", "walletId").forEach { db.execSQL("CREATE INDEX index_transactions_$it ON transactions($it)") }
            db.execSQL("CREATE TABLE budgets (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, categoryId INTEGER NOT NULL, yearMonth TEXT NOT NULL, limitAmount INTEGER NOT NULL, alertThresholdPercent INTEGER NOT NULL, alertsEnabled INTEGER NOT NULL)")
            db.execSQL("CREATE UNIQUE INDEX index_budgets_categoryId_yearMonth ON budgets(categoryId, yearMonth)")

            db.execSQL("INSERT INTO wallets VALUES (1, 'Tiền mặt', 3450000, 'cash', 1, 1), (2, 'Bank', 18750000, 'bank', 2, 0)")
            db.execSQL("INSERT INTO categories (id, name, type, iconKey, colorHex) VALUES (1, 'Ăn uống', 'EXPENSE', 'food', 1)")
            // 00:30 on 1 June in Vietnam, saved as May by a phone in another timezone.
            db.execSQL("INSERT INTO transactions VALUES (1, 1, NULL, 1, 'EXPENSE', 55000, 'Phở', ${at(2026, 6, 1, 0) + 1_800_000L}, '2026-05')")
            db.execSQL("INSERT INTO transactions VALUES (2, 1, 2, NULL, 'TRANSFER', 1000000, '', ${at(2026, 6, 2)}, '2026-06')")
            db.execSQL("INSERT INTO budgets VALUES (1, 1, '2026-06', 3000000, 80, 1)")
            db.version = version
        }
    }

    private fun migrate(version: Int) = runBlocking {
        val name = "old-$version.db"
        createOld(version, name)
        val db = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(*AppDatabase.MIGRATIONS).allowMainThreadQueries().build()
        try {
            val dao = db.financeDao()
            assertEquals(listOf(3_450_000L, 18_750_000L), dao.getAllWalletsList().sortedBy { it.id }.map { it.balance })
            assertEquals(listOf(4_505_000L, 17_750_000L), dao.getAllWalletsList().sortedBy { it.id }.map { it.openingBalance })
            assertEquals(listOf("2026-06", "2026-06"), dao.getAllTransactionsList().map { it.yearMonth })
            assertEquals(1, dao.getAllBudgetsList().size)
            assertTrue(FinanceRepository(db).findBalanceMismatches().isEmpty())

            val tracked = db.syncDao().getAll()
            assertEquals(6, tracked.size)
            assertEquals(6, tracked.map { it.syncId }.distinct().size)
            FinanceRepository(db).deleteTransaction(dao.getTransactionById(1L)!!)
            assertEquals(3_505_000L, dao.getWalletById(1L)!!.balance)
        } finally {
            db.close()
        }
    }

    @Test fun `version 1 to 3 keeps every record and balance`() = migrate(1)
    @Test fun `version 2 to 3 keeps every record and balance`() = migrate(2)
}
