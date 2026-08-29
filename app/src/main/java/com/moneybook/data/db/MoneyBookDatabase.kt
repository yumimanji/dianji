package com.moneybook.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase
import com.moneybook.data.db.dao.AccountDao
import com.moneybook.data.db.dao.BudgetDao
import com.moneybook.data.db.dao.CaptureDao
import com.moneybook.data.db.dao.CategoryDao
import com.moneybook.data.db.dao.MerchantCategoryDao
import com.moneybook.data.db.dao.NotificationLogDao
import com.moneybook.data.db.dao.ParseRuleDao
import com.moneybook.data.db.dao.SavingsDao
import com.moneybook.data.db.dao.TransactionDao
import com.moneybook.data.model.AccountEntity
import com.moneybook.data.model.BudgetEntity
import com.moneybook.data.model.CaptureEntity
import com.moneybook.data.model.CategoryEntity
import com.moneybook.data.model.MerchantCategoryEntity
import com.moneybook.data.model.NotificationLogEntity
import com.moneybook.data.model.ParseRuleEntity
import com.moneybook.data.model.SavingsGoalEntity
import com.moneybook.data.model.SavingsRecordEntity
import com.moneybook.data.model.TransactionEntity

@Database(
    entities = [
        CategoryEntity::class,
        AccountEntity::class,
        TransactionEntity::class,
        BudgetEntity::class,
        SavingsGoalEntity::class,
        SavingsRecordEntity::class,
        ParseRuleEntity::class,
        CaptureEntity::class,
        MerchantCategoryEntity::class,
        NotificationLogEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class MoneyBookDatabase : RoomDatabase() {

    abstract fun transactionDao(): TransactionDao
    abstract fun categoryDao(): CategoryDao
    abstract fun accountDao(): AccountDao
    abstract fun budgetDao(): BudgetDao
    abstract fun savingsDao(): SavingsDao
    abstract fun parseRuleDao(): ParseRuleDao
    abstract fun captureDao(): CaptureDao
    abstract fun merchantCategoryDao(): MerchantCategoryDao
    abstract fun notificationLogDao(): NotificationLogDao

    companion object {
        const val DB_NAME = "moneybook.db"

        @Volatile
        private var instance: MoneyBookDatabase? = null

        /**
         * 单例。通知监听服务、小组件、磁贴、主界面是四个独立入口，
         * 各自建实例会拿到各自的写锁，并发写时必然 SQLITE_BUSY，所以必须共用一个。
         */
        fun get(context: Context): MoneyBookDatabase =
            instance ?: synchronized(this) {
                instance ?: build(context.applicationContext).also { instance = it }
            }

        private fun build(context: Context): MoneyBookDatabase =
            Room.databaseBuilder(context, MoneyBookDatabase::class.java, DB_NAME)
                .addCallback(SeedCallback)
                // 本地自用的账本，数据没有别处备份。宁可升级时报错卡住，
                // 也不能用 fallbackToDestructiveMigration 把用户几个月的账悄悄删了。
                .build()

        /** 内置数据在建库事务里一次写完，界面第一次查询就能看到完整的分类和账户。 */
        private object SeedCallback : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                Seed.statements().forEach(db::execSQL)
            }
        }
    }
}
