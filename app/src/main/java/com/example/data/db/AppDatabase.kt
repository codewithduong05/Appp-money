package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.dao.FinanceDao
import com.example.data.model.BudgetEntity
import com.example.data.model.CategoryEntity
import com.example.data.model.CategoryType
import com.example.data.model.TransactionEntity
import com.example.data.model.TransactionType
import com.example.data.model.WalletEntity
import com.example.ui.util.yearMonthFromCalendar
import com.example.ui.util.yearMonthOffset
import java.util.Calendar

@Database(
    entities = [
        WalletEntity::class,
        CategoryEntity::class,
        TransactionEntity::class,
        BudgetEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun financeDao(): FinanceDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "so_thu_chi.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

object SeedDataProvider {
    suspend fun seedIfEmpty(dao: FinanceDao) {
        if (dao.countCategories() > 0) return
        seedSampleData(dao)
    }

    suspend fun resetAndSeed(dao: FinanceDao) {
        dao.clearTransactions()
        dao.clearBudgets()
        dao.clearWallets()
        dao.clearCategories()
        seedSampleData(dao)
    }

    private suspend fun seedSampleData(dao: FinanceDao) {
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

        val expenseCategories = listOf(
            CategoryEntity(name = "Ăn uống", type = CategoryType.EXPENSE.name, iconKey = "food", colorHex = 0xFFE86A33),
            CategoryEntity(name = "Cà phê & Trà", type = CategoryType.EXPENSE.name, iconKey = "coffee", colorHex = 0xFF8C5B3C),
            CategoryEntity(name = "Di chuyển", type = CategoryType.EXPENSE.name, iconKey = "transport", colorHex = 0xFF2563EB),
            CategoryEntity(name = "Mua sắm", type = CategoryType.EXPENSE.name, iconKey = "shopping", colorHex = 0xFFD9468F),
            CategoryEntity(name = "Hóa đơn & Nhà ở", type = CategoryType.EXPENSE.name, iconKey = "bills", colorHex = 0xFF6B4EFF),
            CategoryEntity(name = "Giải trí", type = CategoryType.EXPENSE.name, iconKey = "entertainment", colorHex = 0xFF0EA5A4),
            CategoryEntity(name = "Sức khỏe", type = CategoryType.EXPENSE.name, iconKey = "health", colorHex = 0xFFDC2626),
            CategoryEntity(name = "Giáo dục", type = CategoryType.EXPENSE.name, iconKey = "education", colorHex = 0xFF4F46E5)
        )
        val incomeCategories = listOf(
            CategoryEntity(name = "Lương", type = CategoryType.INCOME.name, iconKey = "salary", colorHex = 0xFF0D7A5F),
            CategoryEntity(name = "Thưởng", type = CategoryType.INCOME.name, iconKey = "bonus", colorHex = 0xFFD99416),
            CategoryEntity(name = "Kinh doanh", type = CategoryType.INCOME.name, iconKey = "business", colorHex = 0xFF0284C7),
            CategoryEntity(name = "Thu nhập khác", type = CategoryType.INCOME.name, iconKey = "other_income", colorHex = 0xFF65A30D)
        )
        val expIds = dao.insertCategories(expenseCategories)
        val incIds = dao.insertCategories(incomeCategories)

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
        val bizId = incIds[2]

        val now = Calendar.getInstance()
        val currentYm = yearMonthFromCalendar(now)

        fun timestampInMonth(monthOffset: Int, dayAgoOrDay: Int, hour: Int, exactDayOfMonth: Boolean = false): Long {
            val cal = Calendar.getInstance()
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
            // Current month transactions — carefully balanced to show Exceeded, Warning, and Safe budget alerts!
            TransactionEntity(
                walletId = bankId,
                categoryId = salaryId,
                type = TransactionType.INCOME.name,
                amount = 22_000_000L,
                note = "Lương tháng hiện tại",
                timestamp = timestampInMonth(0, 1, 9, exactDayOfMonth = true),
                yearMonth = currentYm
            ),
            TransactionEntity(
                walletId = momoId,
                categoryId = bonusId,
                type = TransactionType.INCOME.name,
                amount = 2_500_000L,
                note = "Thưởng hoàn thành dự án",
                timestamp = timestampInMonth(0, 5, 16),
                yearMonth = currentYm
            ),
            TransactionEntity(
                walletId = bankId,
                categoryId = billsId,
                type = TransactionType.EXPENSE.name,
                amount = 4_200_000L,
                note = "Tiền thuê nhà & internet",
                timestamp = timestampInMonth(0, 2, 10, exactDayOfMonth = true),
                yearMonth = currentYm
            ),
            TransactionEntity(
                walletId = momoId,
                categoryId = billsId,
                type = TransactionType.EXPENSE.name,
                amount = 780_000L,
                note = "Hóa đơn điện nước",
                timestamp = timestampInMonth(0, 3, 14),
                yearMonth = currentYm
            ),
            TransactionEntity(
                walletId = cashId,
                categoryId = foodId,
                type = TransactionType.EXPENSE.name,
                amount = 1_850_000L,
                note = "Đi chợ & siêu thị WinMart",
                timestamp = timestampInMonth(0, 4, 18),
                yearMonth = currentYm
            ),
            TransactionEntity(
                walletId = momoId,
                categoryId = foodId,
                type = TransactionType.EXPENSE.name,
                amount = 1_420_000L,
                note = "Ăn tối cùng gia đình & bạn bè",
                timestamp = timestampInMonth(0, 1, 20),
                yearMonth = currentYm
            ),
            TransactionEntity(
                walletId = cashId,
                categoryId = foodId,
                type = TransactionType.EXPENSE.name,
                amount = 1_080_000L,
                note = "Cơm trưa văn phòng & đồ ăn vặt",
                timestamp = timestampInMonth(0, 0, 12),
                yearMonth = currentYm
            ),
            TransactionEntity(
                walletId = bankId,
                categoryId = shoppingId,
                type = TransactionType.EXPENSE.name,
                amount = 2_650_000L,
                note = "Mua áo khoác & giày chạy bộ",
                timestamp = timestampInMonth(0, 2, 15),
                yearMonth = currentYm
            ),
            TransactionEntity(
                walletId = momoId,
                categoryId = coffeeId,
                type = TransactionType.EXPENSE.name,
                amount = 340_000L,
                note = "Highlands & Phúc Long tuần này",
                timestamp = timestampInMonth(0, 0, 9),
                yearMonth = currentYm
            ),
            TransactionEntity(
                walletId = cashId,
                categoryId = transportId,
                type = TransactionType.EXPENSE.name,
                amount = 540_000L,
                note = "Đổ xăng & gửi xe",
                timestamp = timestampInMonth(0, 2, 8),
                yearMonth = currentYm
            ),
            TransactionEntity(
                walletId = momoId,
                categoryId = funId,
                type = TransactionType.EXPENSE.name,
                amount = 420_000L,
                note = "Vé xem phim cuối tuần",
                timestamp = timestampInMonth(0, 3, 19),
                yearMonth = currentYm
            ),
            TransactionEntity(
                walletId = bankId,
                categoryId = eduId,
                type = TransactionType.EXPENSE.name,
                amount = 690_000L,
                note = "Sách kỹ năng & khóa học online",
                timestamp = timestampInMonth(0, 6, 11),
                yearMonth = currentYm
            ),
            TransactionEntity(
                walletId = bankId,
                categoryId = healthId,
                type = TransactionType.EXPENSE.name,
                amount = 350_000L,
                note = "Vitamin & hiệu thuốc",
                timestamp = timestampInMonth(0, 4, 17),
                yearMonth = currentYm
            )
        )

        // Past 5 months history so the 6-month trend chart looks meaningful immediately
        val historyData = listOf(
            Triple(-1, 21_500_000L, 12_800_000L),
            Triple(-2, 23_200_000L, 14_900_000L),
            Triple(-3, 21_000_000L, 11_400_000L),
            Triple(-4, 24_500_000L, 15_600_000L),
            Triple(-5, 20_800_000L, 13_100_000L)
        )
        for ((offset, inc, exp) in historyData) {
            val ym = yearMonthOffset(currentYm, offset)
            transactions.add(
                TransactionEntity(
                    walletId = bankId,
                    categoryId = salaryId,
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
                    categoryId = billsId,
                    type = TransactionType.EXPENSE.name,
                    amount = (exp * 0.4).toLong(),
                    note = "Chi phí sinh hoạt cố định",
                    timestamp = timestampInMonth(offset, 6, 10),
                    yearMonth = ym
                )
            )
            transactions.add(
                TransactionEntity(
                    walletId = cashId,
                    categoryId = foodId,
                    type = TransactionType.EXPENSE.name,
                    amount = (exp * 0.35).toLong(),
                    note = "Ăn uống trong tháng",
                    timestamp = timestampInMonth(offset, 14, 12),
                    yearMonth = ym
                )
            )
            transactions.add(
                TransactionEntity(
                    walletId = momoId,
                    categoryId = if (offset % 2 == 0) bizId else shoppingId,
                    type = TransactionType.EXPENSE.name,
                    amount = (exp * 0.25).toLong(),
                    note = "Mua sắm & tiện ích",
                    timestamp = timestampInMonth(offset, 20, 18),
                    yearMonth = ym
                )
            )
        }
        dao.insertTransactions(transactions)

        // Category budgets for current month showcasing all 3 visual states:
        // - Ăn uống: 4.350.000 / 4.000.000 -> 109% (EXCEEDED - Red Alert)
        // - Hóa đơn & Nhà ở: 4.980.000 / 6.000.000 -> 83% (WARNING - Amber Alert)
        // - Mua sắm: 2.650.000 / 3.000.000 -> 88% (WARNING - Amber Alert)
        // - Cà phê & Trà: 340.000 / 600.000 -> 57% (SAFE - Green)
        // - Di chuyển: 540.000 / 1.200.000 -> 45% (SAFE - Green)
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
