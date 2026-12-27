package id.dagara.app.data.local.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import id.dagara.app.data.local.dao.AppSettingDao
import id.dagara.app.data.local.dao.CachedServerTransactionDao
import id.dagara.app.data.local.dao.CashExpenseDao
import id.dagara.app.data.local.dao.CashSessionDao
import id.dagara.app.data.local.dao.CategoryDao
import id.dagara.app.data.local.dao.CheckoutDraftDao
import id.dagara.app.data.local.dao.CustomerDao
import id.dagara.app.data.local.dao.OfflineCashReportDao
import id.dagara.app.data.local.dao.OfflineDashboardDao
import id.dagara.app.data.local.dao.OfflineExpenseReportDao
import id.dagara.app.data.local.dao.OfflineReceivableReportDao
import id.dagara.app.data.local.dao.OfflineSalesReportDao
import id.dagara.app.data.local.dao.PaymentDao
import id.dagara.app.data.local.dao.PendingSubmissionDao
import id.dagara.app.data.local.dao.ProductDao
import id.dagara.app.data.local.dao.ReceiptCounterDao
import id.dagara.app.data.local.dao.ReceivableDao
import id.dagara.app.data.local.dao.SyncQueueDao
import id.dagara.app.data.local.dao.TransactionDao
import id.dagara.app.data.local.dao.TransactionItemDao
import id.dagara.app.data.local.dao.UnitDao
import id.dagara.app.data.local.entity.AppSettingEntity
import id.dagara.app.data.local.entity.CachedServerTransactionEntity
import id.dagara.app.data.local.entity.CheckoutDraftEntity
import id.dagara.app.data.local.entity.LocalCashExpenseEntity
import id.dagara.app.data.local.entity.LocalCashSessionEntity
import id.dagara.app.data.local.entity.LocalCategoryEntity
import id.dagara.app.data.local.entity.LocalCustomerEntity
import id.dagara.app.data.local.entity.LocalPaymentEntity
import id.dagara.app.data.local.entity.LocalProductEntity
import id.dagara.app.data.local.entity.LocalReceiptCounterEntity
import id.dagara.app.data.local.entity.LocalReceivableEntity
import id.dagara.app.data.local.entity.LocalTransactionEntity
import id.dagara.app.data.local.entity.LocalTransactionItemEntity
import id.dagara.app.data.local.entity.LocalUnitEntity
import id.dagara.app.data.local.entity.PendingSubmissionEntity
import id.dagara.app.data.local.entity.SyncQueueEntity

@Database(
    entities = [
        LocalProductEntity::class,
        LocalCategoryEntity::class,
        LocalUnitEntity::class,
        LocalCustomerEntity::class,
        LocalTransactionEntity::class,
        LocalTransactionItemEntity::class,
        LocalPaymentEntity::class,
        LocalReceivableEntity::class,
        LocalCashSessionEntity::class,
        LocalCashExpenseEntity::class,
        SyncQueueEntity::class,
        AppSettingEntity::class,
        PendingSubmissionEntity::class,
        CheckoutDraftEntity::class,
        CachedServerTransactionEntity::class,
        LocalReceiptCounterEntity::class
    ],
    version = TbTerminalDatabase.DATABASE_VERSION,
    exportSchema = true
)
@TypeConverters(LocalConverters::class)
abstract class TbTerminalDatabase : RoomDatabase() {
    abstract fun productDao(): ProductDao
    abstract fun categoryDao(): CategoryDao
    abstract fun unitDao(): UnitDao
    abstract fun customerDao(): CustomerDao
    abstract fun transactionDao(): TransactionDao
    abstract fun transactionItemDao(): TransactionItemDao
    abstract fun paymentDao(): PaymentDao
    abstract fun receivableDao(): ReceivableDao
    abstract fun cashSessionDao(): CashSessionDao
    abstract fun cashExpenseDao(): CashExpenseDao
    abstract fun syncQueueDao(): SyncQueueDao
    abstract fun appSettingDao(): AppSettingDao
    abstract fun pendingSubmissionDao(): PendingSubmissionDao
    abstract fun checkoutDraftDao(): CheckoutDraftDao
    abstract fun cachedServerTransactionDao(): CachedServerTransactionDao
    abstract fun receiptCounterDao(): ReceiptCounterDao
    abstract fun offlineDashboardDao(): OfflineDashboardDao
    abstract fun offlineSalesReportDao(): OfflineSalesReportDao
    abstract fun offlineCashReportDao(): OfflineCashReportDao
    abstract fun offlineReceivableReportDao(): OfflineReceivableReportDao
    abstract fun offlineExpenseReportDao(): OfflineExpenseReportDao

    companion object {
        /** Versi 15 adalah awal: HP toko mulai dari sini. Menaikkannya wajib disertai [MIGRATIONS]; dijaga DatabaseVersionGuardTest. */
        const val DATABASE_VERSION = 15
        const val DATABASE_NAME = "dagara_local.db"

        /** Pembaruan isi database, berurutan sejak versi 15. Data tidak pernah dikosongkan; lihat docs/PENYELAMATAN_DATA.md. */
        val MIGRATIONS: List<Migration> = emptyList()

        @Volatile
        private var instance: TbTerminalDatabase? = null

        /** Diisi [DatabaseGate] milik aplikasi. */
        @Volatile
        var onDamaged: () -> Unit = {}

        fun getInstance(context: Context): TbTerminalDatabase {
            return instance ?: synchronized(this) {
                instance ?: open(context.applicationContext, onDamaged = { onDamaged() }).also { instance = it }
            }
        }

        /** Pengaturan yang sama untuk aplikasi dan test pembaruan. */
        internal fun open(
            context: Context,
            name: String = DATABASE_NAME,
            migrations: List<Migration> = MIGRATIONS,
            helper: SupportSQLiteOpenHelper.Factory = FrameworkSQLiteOpenHelperFactory(),
            onDamaged: () -> Unit = {},
        ): TbTerminalDatabase = Room.databaseBuilder(context, TbTerminalDatabase::class.java, name)
            .addMigrations(*migrations.toTypedArray())
            .openHelperFactory(KeepDataOpenHelperFactory(helper, onDamaged))
            .build()
    }
}
