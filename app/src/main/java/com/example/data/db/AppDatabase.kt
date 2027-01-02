package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.dao.FinanceDao
import com.example.data.dao.SyncDao
import com.example.data.dao.WALLET_LEDGER_DELTA_SQL
import com.example.data.model.BudgetEntity
import com.example.data.model.CategoryEntity
import com.example.data.model.CategoryType
import com.example.data.model.RecurringRuleEntity
import com.example.data.model.SavingsGoalEntity
import com.example.data.model.SyncConflictEntity
import com.example.data.model.SyncRecordEntity
import com.example.data.model.TransactionEntity
import com.example.data.model.TransactionType
import com.example.data.model.TxTemplateEntity
import com.example.data.model.WalletEntity
import com.example.domain.AppTime
import java.util.Calendar

@Database(
    entities = [
        WalletEntity::class,
        CategoryEntity::class,
        TransactionEntity::class,
        BudgetEntity::class,
        RecurringRuleEntity::class,
        SavingsGoalEntity::class,
        TxTemplateEntity::class,
        SyncRecordEntity::class,
        SyncConflictEntity::class
    ],
    version = AppDatabase.SCHEMA_VERSION,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun financeDao(): FinanceDao
    abstract fun syncDao(): SyncDao

    companion object {
        const val SCHEMA_VERSION = 3

        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE categories ADD COLUMN parentId INTEGER DEFAULT NULL")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_categories_parentId ON categories(parentId)")
            }
        }

        /**
         * Additive only: no row is deleted and every wallet keeps exactly the balance it shows today.
         * The part of a balance that no transaction explains becomes the wallet's opening balance.
         */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE wallets ADD COLUMN openingBalance INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_transactions_toWalletId ON transactions(toWalletId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_transactions_timestamp ON transactions(timestamp)")
                // Earlier versions derived the month from the phone's timezone at save time.
                db.execSQL("UPDATE transactions SET yearMonth = strftime('%Y-%m', timestamp / 1000, 'unixepoch', '+7 hours')")
                db.execSQL("UPDATE wallets SET openingBalance = balance - $WALLET_LEDGER_DELTA_SQL")

                db.execSQL("CREATE TABLE IF NOT EXISTS recurring_rules (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, type TEXT NOT NULL, walletId INTEGER NOT NULL, toWalletId INTEGER, categoryId INTEGER, amount INTEGER NOT NULL, note TEXT NOT NULL, unit TEXT NOT NULL, interval INTEGER NOT NULL, startAt INTEGER NOT NULL, nextDueAt INTEGER NOT NULL, endAt INTEGER, isActive INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_recurring_rules_nextDueAt ON recurring_rules(nextDueAt)")
                db.execSQL("CREATE TABLE IF NOT EXISTS savings_goals (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, targetAmount INTEGER NOT NULL, savedAmount INTEGER NOT NULL, startAt INTEGER NOT NULL, deadline INTEGER, walletId INTEGER, note TEXT NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS tx_templates (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, type TEXT NOT NULL, amount INTEGER NOT NULL, walletId INTEGER NOT NULL, toWalletId INTEGER, categoryId INTEGER, note TEXT NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS sync_conflicts (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, kind TEXT NOT NULL, syncId TEXT NOT NULL, summary TEXT NOT NULL, resolution TEXT NOT NULL, discardedJson TEXT, createdAt INTEGER NOT NULL, acknowledged INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS sync_records (kind TEXT NOT NULL, localId INTEGER NOT NULL, syncId TEXT NOT NULL, state TEXT NOT NULL, baseRev INTEGER NOT NULL, deleted INTEGER NOT NULL, updatedAt INTEGER NOT NULL, lastError TEXT, PRIMARY KEY(kind, localId))")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_sync_records_syncId ON sync_records(syncId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sync_records_state ON sync_records(state)")

                val now = System.currentTimeMillis()
                listOf(
                    "WALLET" to "wallets",
                    "CATEGORY" to "categories",
                    "TRANSACTION" to "transactions",
                    "BUDGET" to "budgets"
                ).forEach { (kind, table) ->
                    db.execSQL("INSERT INTO sync_records (kind, localId, syncId, state, baseRev, deleted, updatedAt, lastError) SELECT '$kind', id, lower(hex(randomblob(16))), 'PENDING', 0, 0, $now, NULL FROM $table")
                }
            }
        }

        internal val MIGRATIONS = arrayOf(MIGRATION_1_2, MIGRATION_2_3)

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "so_thu_chi.db"
                )
                    .addMigrations(*MIGRATIONS)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

object SeedDataProvider {
    /**
     * A new install starts with usable categories and one empty cash wallet, never with invented
     * balances or transactions. The sample data set is only loaded when the user asks for it.
     */
    suspend fun seedIfEmpty(dao: FinanceDao) {
        if (dao.countCategories() != 0 || dao.countWallets() != 0) return
        dao.insertWallet(
            WalletEntity(name = "Tiền mặt", balance = 0L, iconKey = "cash", colorHex = 0xFF0D7A5F, isDefault = true)
        )
        seedDefaultCategories(dao)
    }

    private class DefaultCategories(val expense: List<Long>, val income: List<Long>, val children: List<Long>)

    private suspend fun seedDefaultCategories(dao: FinanceDao): DefaultCategories {
        // Parent categories
        val expenseParents = listOf(
            CategoryEntity(name = "Ăn uống", type = CategoryType.EXPENSE.name, iconKey = "food", colorHex = 0xFFE86A33),
            CategoryEntity(name = "Cà phê & Trà", type = CategoryType.EXPENSE.name, iconKey = "coffee", colorHex = 0xFF8C5B3C),
            CategoryEntity(name = "Di chuyển", type = CategoryType.EXPENSE.name, iconKey = "transport", colorHex = 0xFF2563EB),
            CategoryEntity(name = "Mua sắm", type = CategoryType.EXPENSE.name, iconKey = "shopping", colorHex = 0xFFD9468F),
            CategoryEntity(name = "Hóa đơn & Nhà ở", type = CategoryType.EXPENSE.name, iconKey = "bills", colorHex = 0xFF6B4EFF),
            CategoryEntity(name = "Giải trí", type = CategoryType.EXPENSE.name, iconKey = "entertainment", colorHex = 0xFF0EA5A4),
            CategoryEntity(name = "Sức khỏe", type = CategoryType.EXPENSE.name, iconKey = "health", colorHex = 0xFFDC2626),
            CategoryEntity(name = "Giáo dục", type = CategoryType.EXPENSE.name, iconKey = "education", colorHex = 0xFF4F46E5)
        )
        val incomeParents = listOf(
            CategoryEntity(name = "Lương", type = CategoryType.INCOME.name, iconKey = "salary", colorHex = 0xFF0D7A5F),
            CategoryEntity(name = "Thưởng", type = CategoryType.INCOME.name, iconKey = "bonus", colorHex = 0xFFD99416),
            CategoryEntity(name = "Kinh doanh", type = CategoryType.INCOME.name, iconKey = "business", colorHex = 0xFF0284C7),
            CategoryEntity(name = "Thu nhập khác", type = CategoryType.INCOME.name, iconKey = "other_income", colorHex = 0xFF65A30D)
        )
        val expIds = dao.insertCategories(expenseParents)
        val incIds = dao.insertCategories(incomeParents)

        val foodId = expIds[0]
        val coffeeId = expIds[1]
        val transportId = expIds[2]
        val shoppingId = expIds[3]
        val billsId = expIds[4]
        val funId = expIds[5]
        val healthId = expIds[6]
        val eduId = expIds[7]

        val salaryId = incIds[0]
        val bonusId = incIds[1]

        // Subcategories under parents
        val subIds = dao.insertCategories(
            listOf(
                // Ăn uống children
                CategoryEntity(name = "Đi chợ / Siêu thị", type = CategoryType.EXPENSE.name, iconKey = "shopping", colorHex = 0xFFE86A33, parentId = foodId),
                CategoryEntity(name = "Ăn ngoài / Nhà hàng", type = CategoryType.EXPENSE.name, iconKey = "food", colorHex = 0xFFE86A33, parentId = foodId),
                CategoryEntity(name = "Cơm trưa văn phòng", type = CategoryType.EXPENSE.name, iconKey = "food", colorHex = 0xFFE86A33, parentId = foodId),
                CategoryEntity(name = "Đồ ăn vặt", type = CategoryType.EXPENSE.name, iconKey = "coffee", colorHex = 0xFFE86A33, parentId = foodId),
                // Cà phê children
                CategoryEntity(name = "Cà phê sáng", type = CategoryType.EXPENSE.name, iconKey = "coffee", colorHex = 0xFF8C5B3C, parentId = coffeeId),
                CategoryEntity(name = "Trà sữa & Nước ép", type = CategoryType.EXPENSE.name, iconKey = "coffee", colorHex = 0xFF8C5B3C, parentId = coffeeId),
                // Di chuyển children
                CategoryEntity(name = "Xăng xe", type = CategoryType.EXPENSE.name, iconKey = "transport", colorHex = 0xFF2563EB, parentId = transportId),
                CategoryEntity(name = "Gửi xe", type = CategoryType.EXPENSE.name, iconKey = "transport", colorHex = 0xFF2563EB, parentId = transportId),
                CategoryEntity(name = "Grab / Taxi", type = CategoryType.EXPENSE.name, iconKey = "transport", colorHex = 0xFF2563EB, parentId = transportId),
                // Mua sắm children
                CategoryEntity(name = "Quần áo & Giày dép", type = CategoryType.EXPENSE.name, iconKey = "shopping", colorHex = 0xFFD9468F, parentId = shoppingId),
                CategoryEntity(name = "Đồ gia dụng", type = CategoryType.EXPENSE.name, iconKey = "home", colorHex = 0xFFD9468F, parentId = shoppingId),
                CategoryEntity(name = "Công nghệ", type = CategoryType.EXPENSE.name, iconKey = "ewallet", colorHex = 0xFFD9468F, parentId = shoppingId),
                // Hóa đơn children
                CategoryEntity(name = "Tiền thuê nhà", type = CategoryType.EXPENSE.name, iconKey = "home", colorHex = 0xFF6B4EFF, parentId = billsId),
                CategoryEntity(name = "Điện & Nước", type = CategoryType.EXPENSE.name, iconKey = "bills", colorHex = 0xFF6B4EFF, parentId = billsId),
                CategoryEntity(name = "Internet", type = CategoryType.EXPENSE.name, iconKey = "bills", colorHex = 0xFF6B4EFF, parentId = billsId),
                // Giải trí / Sức khỏe / Giáo dục
                CategoryEntity(name = "Xem phim", type = CategoryType.EXPENSE.name, iconKey = "entertainment", colorHex = 0xFF0EA5A4, parentId = funId),
                CategoryEntity(name = "Du lịch", type = CategoryType.EXPENSE.name, iconKey = "transport", colorHex = 0xFF0EA5A4, parentId = funId),
                CategoryEntity(name = "Thuốc men", type = CategoryType.EXPENSE.name, iconKey = "health", colorHex = 0xFFDC2626, parentId = healthId),
                CategoryEntity(name = "Khám bệnh", type = CategoryType.EXPENSE.name, iconKey = "health", colorHex = 0xFFDC2626, parentId = healthId),
                CategoryEntity(name = "Sách & Tài liệu", type = CategoryType.EXPENSE.name, iconKey = "education", colorHex = 0xFF4F46E5, parentId = eduId),
                CategoryEntity(name = "Khóa học", type = CategoryType.EXPENSE.name, iconKey = "education", colorHex = 0xFF4F46E5, parentId = eduId),
                // Income children
                CategoryEntity(name = "Lương chính", type = CategoryType.INCOME.name, iconKey = "salary", colorHex = 0xFF0D7A5F, parentId = salaryId),
                CategoryEntity(name = "Làm thêm giờ", type = CategoryType.INCOME.name, iconKey = "salary", colorHex = 0xFF0D7A5F, parentId = salaryId),
                CategoryEntity(name = "Thưởng dự án", type = CategoryType.INCOME.name, iconKey = "bonus", colorHex = 0xFFD99416, parentId = bonusId),
                CategoryEntity(name = "Thưởng lễ", type = CategoryType.INCOME.name, iconKey = "bonus", colorHex = 0xFFD99416, parentId = bonusId)
            )
        )
        return DefaultCategories(expIds, incIds, subIds)
    }

    suspend fun seedSampleData(dao: FinanceDao) {
        val walletIds = dao.insertWallets(
            listOf(
                WalletEntity(
                    name = "Tiền mặt",
                    balance = 3_450_000L,
                    iconKey = "cash",
                    colorHex = 0xFF0D7A5F,
                    isDefault = true
                ),
                WalletEntity(
                    name = "Vietcombank",
                    balance = 18_750_000L,
                    iconKey = "bank",
                    colorHex = 0xFF1D68A8,
                    isDefault = false
                ),
                WalletEntity(
                    name = "Ví MoMo",
                    balance = 2_180_000L,
                    iconKey = "ewallet",
                    colorHex = 0xFFB83280,
                    isDefault = false
                )
            )
        )
        val cashId = walletIds[0]
        val bankId = walletIds[1]
        val momoId = walletIds[2]

        val defaults = seedDefaultCategories(dao)
        val foodId = defaults.expense[0]
        val coffeeId = defaults.expense[1]
        val transportId = defaults.expense[2]
        val shoppingId = defaults.expense[3]
        val billsId = defaults.expense[4]
        val subIds = defaults.children

        val groceryId = subIds[0]
        val dineOutId = subIds[1]
        val lunchId = subIds[2]
        val morningCoffeeId = subIds[4]
        val milkTeaId = subIds[5]
        val gasId = subIds[6]
        val clothesId = subIds[9]
        val rentId = subIds[12]
        val electricId = subIds[13]
        val movieId = subIds[15]
        val medicineId = subIds[17]
        val bookId = subIds[19]
        val mainSalaryId = subIds[21]
        val projectBonusId = subIds[23]

        val currentYm = AppTime.yearMonth(System.currentTimeMillis())

        fun timestampInMonth(monthOffset: Int, dayAgoOrDay: Int, hour: Int, exactDayOfMonth: Boolean = false): Long {
            val cal = AppTime.calendar()
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            cal.set(Calendar.HOUR_OF_DAY, hour)
            if (monthOffset == 0 && !exactDayOfMonth) {
                val maxDay = cal.get(Calendar.DAY_OF_MONTH)
                val targetDay = (maxDay - dayAgoOrDay).coerceAtLeast(1)
                cal.set(Calendar.DAY_OF_MONTH, targetDay)
            } else {
                cal.add(Calendar.MONTH, monthOffset)
                val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
                cal.set(Calendar.DAY_OF_MONTH, dayAgoOrDay.coerceIn(1, maxDay))
            }
            return cal.timeInMillis
        }

        val transactions = mutableListOf(
            // Current month transactions logged directly under subcategories so parent budget rollup is immediately visible!
            TransactionEntity(
                walletId = bankId,
                categoryId = mainSalaryId,
                type = TransactionType.INCOME.name,
                amount = 22_000_000L,
                note = "Lương tháng hiện tại",
                timestamp = timestampInMonth(0, 1, 9, exactDayOfMonth = true),
                yearMonth = currentYm
            ),
            TransactionEntity(
                walletId = momoId,
                categoryId = projectBonusId,
                type = TransactionType.INCOME.name,
                amount = 2_500_000L,
                note = "Thưởng hoàn thành dự án",
                timestamp = timestampInMonth(0, 5, 16),
                yearMonth = currentYm
            ),
            TransactionEntity(
                walletId = bankId,
                categoryId = rentId,
                type = TransactionType.EXPENSE.name,
                amount = 4_200_000L,
                note = "Tiền thuê nhà tháng này",
                timestamp = timestampInMonth(0, 2, 10, exactDayOfMonth = true),
                yearMonth = currentYm
            ),
            TransactionEntity(
                walletId = momoId,
                categoryId = electricId,
                type = TransactionType.EXPENSE.name,
                amount = 780_000L,
                note = "Hóa đơn điện nước",
                timestamp = timestampInMonth(0, 3, 14),
                yearMonth = currentYm
            ),
            TransactionEntity(
                walletId = cashId,
                categoryId = groceryId,
                type = TransactionType.EXPENSE.name,
                amount = 1_850_000L,
                note = "Siêu thị WinMart",
                timestamp = timestampInMonth(0, 4, 18),
                yearMonth = currentYm
            ),
            TransactionEntity(
                walletId = momoId,
                categoryId = dineOutId,
                type = TransactionType.EXPENSE.name,
                amount = 1_420_000L,
                note = "Ăn tối cùng gia đình",
                timestamp = timestampInMonth(0, 1, 20),
                yearMonth = currentYm
            ),
            TransactionEntity(
                walletId = cashId,
                categoryId = lunchId,
                type = TransactionType.EXPENSE.name,
                amount = 1_080_000L,
                note = "Cơm trưa văn phòng",
                timestamp = timestampInMonth(0, 0, 12),
                yearMonth = currentYm
            ),
            TransactionEntity(
                walletId = bankId,
                categoryId = clothesId,
                type = TransactionType.EXPENSE.name,
                amount = 2_650_000L,
                note = "Áo khoác & giày chạy bộ",
                timestamp = timestampInMonth(0, 2, 15),
                yearMonth = currentYm
            ),
            TransactionEntity(
                walletId = momoId,
                categoryId = morningCoffeeId,
                type = TransactionType.EXPENSE.name,
                amount = 210_000L,
                note = "Highlands sáng",
                timestamp = timestampInMonth(0, 0, 9),
                yearMonth = currentYm
            ),
            TransactionEntity(
                walletId = momoId,
                categoryId = milkTeaId,
                type = TransactionType.EXPENSE.name,
                amount = 130_000L,
                note = "Phúc Long chiều",
                timestamp = timestampInMonth(0, 2, 15),
                yearMonth = currentYm
            ),
            TransactionEntity(
                walletId = cashId,
                categoryId = gasId,
                type = TransactionType.EXPENSE.name,
                amount = 540_000L,
                note = "Đổ xăng RON95",
                timestamp = timestampInMonth(0, 2, 8),
                yearMonth = currentYm
            ),
            TransactionEntity(
                walletId = momoId,
                categoryId = movieId,
                type = TransactionType.EXPENSE.name,
                amount = 420_000L,
                note = "Vé xem phim cuối tuần",
                timestamp = timestampInMonth(0, 3, 19),
                yearMonth = currentYm
            ),
            TransactionEntity(
                walletId = bankId,
                categoryId = bookId,
                type = TransactionType.EXPENSE.name,
                amount = 690_000L,
                note = "Sách tài chính cá nhân",
                timestamp = timestampInMonth(0, 6, 11),
                yearMonth = currentYm
            ),
            TransactionEntity(
                walletId = bankId,
                categoryId = medicineId,
                type = TransactionType.EXPENSE.name,
                amount = 350_000L,
                note = "Vitamin & hiệu thuốc",
                timestamp = timestampInMonth(0, 4, 17),
                yearMonth = currentYm
            )
        )

        val historyData = listOf(
            Triple(-1, 21_500_000L, 12_800_000L),
            Triple(-2, 23_200_000L, 14_900_000L),
            Triple(-3, 21_000_000L, 11_400_000L),
            Triple(-4, 24_500_000L, 15_600_000L),
            Triple(-5, 20_800_000L, 13_100_000L)
        )
        for ((offset, inc, exp) in historyData) {
            val ym = AppTime.addMonths(currentYm, offset)
            transactions.add(
                TransactionEntity(
                    walletId = bankId,
                    categoryId = mainSalaryId,
                    type = TransactionType.INCOME.name,
                    amount = inc,
                    note = "Lương tháng",
                    timestamp = timestampInMonth(offset, 2, 9),
                    yearMonth = ym
                )
            )
            transactions.add(
                TransactionEntity(
                    walletId = bankId,
                    categoryId = rentId,
                    type = TransactionType.EXPENSE.name,
                    amount = exp * 40 / 100,
                    note = "Chi phí sinh hoạt cố định",
                    timestamp = timestampInMonth(offset, 6, 10),
                    yearMonth = ym
                )
            )
            transactions.add(
                TransactionEntity(
                    walletId = cashId,
                    categoryId = groceryId,
                    type = TransactionType.EXPENSE.name,
                    amount = exp * 35 / 100,
                    note = "Ăn uống trong tháng",
                    timestamp = timestampInMonth(offset, 14, 12),
                    yearMonth = ym
                )
            )
            transactions.add(
                TransactionEntity(
                    walletId = momoId,
                    categoryId = if (offset % 2 == 0) electricId else clothesId,
                    type = TransactionType.EXPENSE.name,
                    amount = exp * 25 / 100,
                    note = "Mua sắm & tiện ích",
                    timestamp = timestampInMonth(offset, 20, 18),
                    yearMonth = ym
                )
            )
        }
        dao.insertTransactions(transactions)
        // The sample balances are "current" balances, so the opening balance is whatever remains.
        dao.deriveOpeningBalances()

        // Budgets on parent categories automatically roll up subcategory spending!
        // Plus one subcategory budget example (Cà phê sáng) showing granular tracking!
        dao.insertBudgets(
            listOf(
                BudgetEntity(
                    categoryId = foodId,
                    yearMonth = currentYm,
                    limitAmount = 4_000_000L,
                    alertThresholdPercent = 80,
                    alertsEnabled = true
                ),
                BudgetEntity(
                    categoryId = shoppingId,
                    yearMonth = currentYm,
                    limitAmount = 3_000_000L,
                    alertThresholdPercent = 80,
                    alertsEnabled = true
                ),
                BudgetEntity(
                    categoryId = billsId,
                    yearMonth = currentYm,
                    limitAmount = 6_000_000L,
                    alertThresholdPercent = 80,
                    alertsEnabled = true
                ),
                BudgetEntity(
                    categoryId = coffeeId,
                    yearMonth = currentYm,
                    limitAmount = 600_000L,
                    alertThresholdPercent = 80,
                    alertsEnabled = true
                ),
                BudgetEntity(
                    categoryId = transportId,
                    yearMonth = currentYm,
                    limitAmount = 1_200_000L,
                    alertThresholdPercent = 80,
                    alertsEnabled = true
                )
            )
        )
    }
}
