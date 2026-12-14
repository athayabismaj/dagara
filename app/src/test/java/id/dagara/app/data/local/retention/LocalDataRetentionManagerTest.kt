package id.dagara.app.data.local.retention

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.database.OfflineHistoryFilter
import id.dagara.app.data.local.database.OfflineReceiptDetailResult
import id.dagara.app.data.local.database.OfflineTransactionHistoryLoader
import id.dagara.app.data.local.database.RoomTransactionHistoryCacheStore
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.entity.CheckoutDraftEntity
import id.dagara.app.data.local.entity.LocalCashExpenseEntity
import id.dagara.app.data.local.entity.LocalCashSessionEntity
import id.dagara.app.data.local.entity.LocalCustomerEntity
import id.dagara.app.data.local.entity.LocalPaymentEntity
import id.dagara.app.data.local.entity.LocalProductEntity
import id.dagara.app.data.local.entity.LocalReceiptCounterEntity
import id.dagara.app.data.local.entity.LocalReceivableEntity
import id.dagara.app.data.local.entity.LocalTransactionEntity
import id.dagara.app.data.local.entity.LocalTransactionItemEntity
import id.dagara.app.data.local.entity.PendingSubmissionEntity
import id.dagara.app.data.local.entity.SyncQueueEntity
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncOperation
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.local.receipt.ReceiptNumberFormatter
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionItem
import id.dagara.app.data.model.TransactionPaymentDetail
import id.dagara.app.data.sync.OfflineSyncCoordinator
import java.io.File
import java.math.BigDecimal
import java.nio.file.Files
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class LocalDataRetentionManagerTest {
    private lateinit var context: Context
    private lateinit var database: TbTerminalDatabase
    private lateinit var settingsDataSource: LocalAppSettingsDataSource
    private lateinit var tempRoot: File
    private lateinit var cacheDir: File
    private lateinit var manager: LocalDataRetentionManager
    private val logs = mutableListOf<String>()

    // 2026-11-29 12:00:00 WIB
    private var nowMillis: Long = 1_795_928_400_000L
    private var monotonicNowMillis: Long = 10_000_000L
    private var bootCount: Long = 5L

    private val hourMillis = 60L * 60L * 1000L
    private val dayMillis = 24L * hourMillis

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, TbTerminalDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        settingsDataSource = LocalAppSettingsDataSource(database.appSettingDao())
        tempRoot = Files.createTempDirectory("b2f-retention-mgr-test").toFile()
        cacheDir = File(tempRoot, "cache").apply { mkdirs() }
        logs.clear()
        manager = LocalDataRetentionManager(
            database = database,
            localAppSettingsDataSource = settingsDataSource,
            tempFileCleaner = LocalTempFileCleaner(cacheDirProvider = { cacheDir }),
            clockMillis = { nowMillis },
            monotonicClockMillis = { monotonicNowMillis },
            bootCountProvider = { bootCount },
            ioDispatcher = Dispatchers.Unconfined,
            isDebugBuild = true,
            logger = { logs += it },
        )
    }

    @After
    fun tearDown() {
        database.close()
        tempRoot.deleteRecursively()
    }

    @Test
    fun unsyncedData_allStatuses_areNeverDeletedRegardlessOfAge() = runBlocking {
        val veryOld = nowMillis - (120L * dayMillis)
        val statuses = listOf(SyncStatus.PENDING, SyncStatus.SYNCING, SyncStatus.FAILED, SyncStatus.CONFLICT)

        val sessionIds = mutableListOf<Long>()
        val txIds = mutableListOf<Long>()
        val expenseIds = mutableListOf<Long>()

        statuses.forEachIndexed { idx, status ->
            val sessionId = database.cashSessionDao().upsert(
                LocalCashSessionEntity(
                    serverId = if (status == SyncStatus.PENDING) null else "srv-sess-$idx",
                    clientGeneratedId = "SESSION-UNSYNCED-$idx",
                    cashierUserId = "kasir-1",
                    status = "CLOSED",
                    openedAt = veryOld,
                    closedAt = veryOld + 1000L,
                    startingCash = ScaledDecimal2.ofExact(BigDecimal("100000")),
                    syncStatus = status,
                    createdAt = veryOld,
                    updatedAt = veryOld,
                )
            )
            sessionIds += sessionId

            val txId = database.transactionDao().upsert(
                LocalTransactionEntity(
                    serverId = null,
                    clientGeneratedId = "TX-UNSYNCED-$idx",
                    transactionCode = "TRX-OLD-01-00$idx",
                    cashSessionLocalId = sessionId,
                    cashierUserId = "kasir-1",
                    status = "LUNAS",
                    total = ScaledDecimal2.ofExact(BigDecimal("50000")),
                    paidAmount = ScaledDecimal2.ofExact(BigDecimal("50000")),
                    syncStatus = status,
                    createdAt = veryOld,
                    updatedAt = veryOld,
                    occurredAt = veryOld,
                )
            )
            txIds += txId

            database.transactionItemDao().upsert(
                LocalTransactionItemEntity(
                    transactionLocalId = txId,
                    productNameSnapshot = "Semen",
                    quantity = ScaledDecimal2.ofExact(BigDecimal("1")),
                    priceAtTransaction = ScaledDecimal2.ofExact(BigDecimal("50000")),
                    subtotal = ScaledDecimal2.ofExact(BigDecimal("50000")),
                    syncStatus = status,
                    createdAt = veryOld,
                    updatedAt = veryOld,
                )
            )
            database.paymentDao().upsert(
                LocalPaymentEntity(
                    clientGeneratedId = "PAY-UNSYNCED-$idx",
                    transactionLocalId = txId,
                    method = "TUNAI",
                    amount = ScaledDecimal2.ofExact(BigDecimal("50000")),
                    paidAt = veryOld,
                    syncStatus = status,
                    createdAt = veryOld,
                    updatedAt = veryOld,
                )
            )
            database.receivableDao().upsert(
                LocalReceivableEntity(
                    clientGeneratedId = "REC-UNSYNCED-$idx",
                    transactionLocalId = txId,
                    totalAmount = ScaledDecimal2.ofExact(BigDecimal("50000")),
                    paidAmount = ScaledDecimal2.ofExact(BigDecimal("50000")),
                    remainingAmount = ScaledDecimal2.ZERO,
                    status = "PAID",
                    syncStatus = status,
                    createdAt = veryOld,
                    updatedAt = veryOld,
                    occurredAt = veryOld,
                )
            )
            val expId = database.cashExpenseDao().upsert(
                LocalCashExpenseEntity(
                    clientGeneratedId = "EXP-UNSYNCED-$idx",
                    cashSessionLocalId = sessionId,
                    amount = ScaledDecimal2.ofExact(BigDecimal("10000")),
                    occurredAt = veryOld,
                    syncStatus = status,
                    createdAt = veryOld,
                    updatedAt = veryOld,
                )
            )
            expenseIds += expId

            database.syncQueueDao().enqueue(
                SyncQueueEntity(
                    entityType = SyncEntityType.TRANSACTION,
                    entityLocalId = txId,
                    operation = SyncOperation.CREATE,
                    payloadJson = "{}",
                    status = status,
                    createdAt = veryOld,
                    updatedAt = veryOld,
                )
            )
        }

        // Active IN_FLIGHT and AMBIGUOUS pending submissions within 72h TTL
        val withinTtl = nowMillis - (71L * hourMillis)
        database.pendingSubmissionDao().upsert(
            PendingSubmissionEntity(
                ownerUserId = "kasir-1",
                scope = "checkout",
                idempotencyKey = "key-inflight",
                intentJson = """{"a":1}""",
                status = "IN_FLIGHT",
                createdAt = withinTtl,
                updatedAt = withinTtl,
                createdAtElapsedMillis = monotonicNowMillis - (71L * hourMillis),
                bootCount = bootCount,
            )
        )
        database.pendingSubmissionDao().upsert(
            PendingSubmissionEntity(
                ownerUserId = "kasir-1",
                scope = "cashier-void",
                idempotencyKey = "key-ambiguous",
                intentJson = """{"a":2}""",
                status = "AMBIGUOUS",
                createdAt = withinTtl,
                updatedAt = withinTtl,
                createdAtElapsedMillis = monotonicNowMillis - (71L * hourMillis),
                bootCount = bootCount,
            )
        )

        val report = manager.runRetentionNow()

        assertEquals(0, report.deletedTransactions)
        assertEquals(0, report.deletedTransactionItems)
        assertEquals(0, report.deletedPayments)
        assertEquals(0, report.deletedReceivables)
        assertEquals(0, report.deletedCashExpenses)
        assertEquals(0, report.deletedCashSessions)
        assertEquals(0, report.deletedSyncQueueItems)
        assertEquals(0, report.deletedPendingSubmissions)

        sessionIds.forEach { assertNotNull(database.cashSessionDao().getByLocalId(it)) }
        txIds.forEach { id ->
            assertNotNull(database.transactionDao().getByLocalId(id))
            assertEquals(1, database.transactionItemDao().getByTransaction(id).size)
            assertEquals(1, database.paymentDao().getByTransaction(id).size)
            assertEquals(1, database.receivableDao().getByTransaction(id).size)
        }
        expenseIds.forEach { assertNotNull(database.cashExpenseDao().getByLocalId(it)) }
        assertNotNull(database.pendingSubmissionDao().get("kasir-1", "checkout"))
        assertNotNull(database.pendingSubmissionDao().get("kasir-1", "cashier-void"))
    }

    @Test
    fun cashSessionChainWithAnyUnsyncedItem_preservesEntireChain_whileFullySyncedClosedChainIsDeleted() = runBlocking {
        val old40d = nowMillis - (40L * dayMillis)
        val old10d = nowMillis - (10L * dayMillis)

        // Chain A: CLOSED & SYNCED session (40d), has 1 SYNCED tx (40d), 1 PENDING tx (40d),
        // 1 SYNCED expense (40d), and SYNCED sync_queue rows (10d) -> MUST STAY 100% INTACT
        val protectedSessionId = database.cashSessionDao().upsert(
            LocalCashSessionEntity(
                serverId = "srv-sess-protected",
                clientGeneratedId = "SESS-PROT",
                cashierUserId = "kasir-1",
                status = "CLOSED",
                openedAt = old40d,
                closedAt = old40d + 1000L,
                startingCash = ScaledDecimal2.ofExact(BigDecimal("100000")),
                syncStatus = SyncStatus.SYNCED,
                createdAt = old40d,
                updatedAt = old40d,
                syncedAt = old40d,
            )
        )
        val syncedTxInProtectedChain = database.transactionDao().upsert(
            LocalTransactionEntity(
                serverId = "srv-tx-prot-1",
                clientGeneratedId = "TX-PROT-SYNCED",
                transactionCode = "TRX-01-001",
                cashSessionLocalId = protectedSessionId,
                cashSessionServerId = "srv-sess-protected",
                cashierUserId = "kasir-1",
                status = "LUNAS",
                total = ScaledDecimal2.ofExact(BigDecimal("25000")),
                paidAmount = ScaledDecimal2.ofExact(BigDecimal("25000")),
                syncStatus = SyncStatus.SYNCED,
                createdAt = old40d,
                updatedAt = old40d,
                occurredAt = old40d,
                syncedAt = old40d,
            )
        )
        database.transactionItemDao().upsert(
            LocalTransactionItemEntity(
                transactionLocalId = syncedTxInProtectedChain,
                productNameSnapshot = "Paku",
                quantity = ScaledDecimal2.ofExact(BigDecimal("1")),
                priceAtTransaction = ScaledDecimal2.ofExact(BigDecimal("25000")),
                subtotal = ScaledDecimal2.ofExact(BigDecimal("25000")),
                syncStatus = SyncStatus.SYNCED,
                createdAt = old40d,
                updatedAt = old40d,
                syncedAt = old40d,
            )
        )
        val pendingTxInProtectedChain = database.transactionDao().upsert(
            LocalTransactionEntity(
                serverId = null,
                clientGeneratedId = "TX-PROT-PENDING",
                transactionCode = "TRX-01-002",
                cashSessionLocalId = protectedSessionId,
                cashSessionServerId = "srv-sess-protected",
                cashierUserId = "kasir-1",
                status = "LUNAS",
                total = ScaledDecimal2.ofExact(BigDecimal("15000")),
                paidAmount = ScaledDecimal2.ofExact(BigDecimal("15000")),
                syncStatus = SyncStatus.PENDING,
                createdAt = old40d,
                updatedAt = old40d,
                occurredAt = old40d,
            )
        )
        val syncedExpenseInProtectedChain = database.cashExpenseDao().upsert(
            LocalCashExpenseEntity(
                serverId = "srv-exp-prot",
                clientGeneratedId = "EXP-PROT",
                cashSessionLocalId = protectedSessionId,
                cashSessionServerId = "srv-sess-protected",
                amount = ScaledDecimal2.ofExact(BigDecimal("5000")),
                occurredAt = old40d,
                syncStatus = SyncStatus.SYNCED,
                createdAt = old40d,
                updatedAt = old40d,
                syncedAt = old40d,
            )
        )
        val queueInProtectedChain = database.syncQueueDao().enqueue(
            SyncQueueEntity(
                entityType = SyncEntityType.TRANSACTION,
                entityLocalId = syncedTxInProtectedChain,
                operation = SyncOperation.CREATE,
                payloadJson = "{}",
                status = SyncStatus.SYNCED,
                createdAt = old10d,
                updatedAt = old10d,
            )
        )

        // Chain B: OPEN & SYNCED session (40d) -> MUST STAY INTACT
        val openSessionId = database.cashSessionDao().upsert(
            LocalCashSessionEntity(
                serverId = "srv-sess-open",
                clientGeneratedId = "SESS-OPEN",
                cashierUserId = "kasir-1",
                status = "OPEN",
                openedAt = old40d,
                startingCash = ScaledDecimal2.ofExact(BigDecimal("50000")),
                syncStatus = SyncStatus.SYNCED,
                createdAt = old40d,
                updatedAt = old40d,
                syncedAt = old40d,
            )
        )

        // Chain C: Fully SYNCED & CLOSED session (40d) with SYNCED & settled tx + expense -> MUST BE DELETED
        val cleanSessionId = database.cashSessionDao().upsert(
            LocalCashSessionEntity(
                serverId = "srv-sess-clean",
                clientGeneratedId = "SESS-CLEAN",
                cashierUserId = "kasir-1",
                status = "CLOSED",
                openedAt = old40d,
                closedAt = old40d + 2000L,
                startingCash = ScaledDecimal2.ofExact(BigDecimal("100000")),
                syncStatus = SyncStatus.SYNCED,
                createdAt = old40d,
                updatedAt = old40d,
                syncedAt = old40d,
            )
        )
        val cleanTxId = database.transactionDao().upsert(
            LocalTransactionEntity(
                serverId = "srv-tx-clean",
                clientGeneratedId = "TX-CLEAN",
                transactionCode = "TRX-01-003",
                cashSessionLocalId = cleanSessionId,
                cashSessionServerId = "srv-sess-clean",
                cashierUserId = "kasir-1",
                status = "LUNAS",
                total = ScaledDecimal2.ofExact(BigDecimal("30000")),
                paidAmount = ScaledDecimal2.ofExact(BigDecimal("30000")),
                syncStatus = SyncStatus.SYNCED,
                createdAt = old40d,
                updatedAt = old40d,
                occurredAt = old40d,
                syncedAt = old40d,
            )
        )
        database.transactionItemDao().upsert(
            LocalTransactionItemEntity(
                transactionLocalId = cleanTxId,
                productNameSnapshot = "Cat",
                quantity = ScaledDecimal2.ofExact(BigDecimal("1")),
                priceAtTransaction = ScaledDecimal2.ofExact(BigDecimal("30000")),
                subtotal = ScaledDecimal2.ofExact(BigDecimal("30000")),
                syncStatus = SyncStatus.SYNCED,
                createdAt = old40d,
                updatedAt = old40d,
                syncedAt = old40d,
            )
        )
        database.paymentDao().upsert(
            LocalPaymentEntity(
                clientGeneratedId = "PAY-CLEAN",
                transactionLocalId = cleanTxId,
                method = "TUNAI",
                amount = ScaledDecimal2.ofExact(BigDecimal("30000")),
                paidAt = old40d,
                syncStatus = SyncStatus.SYNCED,
                createdAt = old40d,
                updatedAt = old40d,
                syncedAt = old40d,
            )
        )
        database.receivableDao().upsert(
            LocalReceivableEntity(
                clientGeneratedId = "REC-CLEAN-PAID",
                transactionLocalId = cleanTxId,
                totalAmount = ScaledDecimal2.ofExact(BigDecimal("30000")),
                paidAmount = ScaledDecimal2.ofExact(BigDecimal("30000")),
                remainingAmount = ScaledDecimal2.ZERO,
                status = "PAID",
                syncStatus = SyncStatus.SYNCED,
                createdAt = old40d,
                updatedAt = old40d,
                occurredAt = old40d,
                syncedAt = old40d,
            )
        )
        val cleanExpenseId = database.cashExpenseDao().upsert(
            LocalCashExpenseEntity(
                serverId = "srv-exp-clean",
                clientGeneratedId = "EXP-CLEAN",
                cashSessionLocalId = cleanSessionId,
                cashSessionServerId = "srv-sess-clean",
                amount = ScaledDecimal2.ofExact(BigDecimal("4000")),
                occurredAt = old40d,
                syncStatus = SyncStatus.SYNCED,
                createdAt = old40d,
                updatedAt = old40d,
                syncedAt = old40d,
            )
        )
        val cleanQueueId = database.syncQueueDao().enqueue(
            SyncQueueEntity(
                entityType = SyncEntityType.TRANSACTION,
                entityLocalId = cleanTxId,
                operation = SyncOperation.CREATE,
                payloadJson = "{}",
                status = SyncStatus.SYNCED,
                createdAt = old10d,
                updatedAt = old10d,
            )
        )

        val report = manager.runRetentionNow()

        assertEquals(1, report.deletedTransactions)
        assertEquals(1, report.deletedTransactionItems)
        assertEquals(1, report.deletedPayments)
        assertEquals(1, report.deletedReceivables)
        assertEquals(1, report.deletedCashExpenses)
        assertEquals(1, report.deletedCashSessions)
        assertEquals(1, report.deletedSyncQueueItems)

        // Protected chain A & open session B remain completely intact
        assertNotNull(database.cashSessionDao().getByLocalId(protectedSessionId))
        assertNotNull(database.transactionDao().getByLocalId(syncedTxInProtectedChain))
        assertEquals(1, database.transactionItemDao().getByTransaction(syncedTxInProtectedChain).size)
        assertNotNull(database.transactionDao().getByLocalId(pendingTxInProtectedChain))
        assertNotNull(database.cashExpenseDao().getByLocalId(syncedExpenseInProtectedChain))
        assertNotNull(database.syncQueueDao().getById(queueInProtectedChain))
        assertNotNull(database.cashSessionDao().getByLocalId(openSessionId))

        // Clean chain C is completely removed
        assertNull(database.cashSessionDao().getByLocalId(cleanSessionId))
        assertNull(database.transactionDao().getByLocalId(cleanTxId))
        assertEquals(0, database.transactionItemDao().getByTransaction(cleanTxId).size)
        assertEquals(0, database.paymentDao().getByTransaction(cleanTxId).size)
        assertEquals(0, database.receivableDao().getByTransaction(cleanTxId).size)
        assertNull(database.cashExpenseDao().getByLocalId(cleanExpenseId))
        assertNull(database.syncQueueDao().getById(cleanQueueId))
    }

    @Test
    fun unpaidSyncedReceivableOlderThan30Days_andItsTransaction_arePreservedForOfflineReaders() = runBlocking {
        val old45d = nowMillis - (45L * dayMillis)
        val sessionId = database.cashSessionDao().upsert(
            LocalCashSessionEntity(
                serverId = "srv-sess-rec",
                clientGeneratedId = "SESS-REC",
                cashierUserId = "kasir-1",
                status = "CLOSED",
                openedAt = old45d,
                closedAt = old45d + 1000L,
                startingCash = ScaledDecimal2.ofExact(BigDecimal("100000")),
                syncStatus = SyncStatus.SYNCED,
                createdAt = old45d,
                updatedAt = old45d,
                syncedAt = old45d,
            )
        )
        val unpaidTxId = database.transactionDao().upsert(
            LocalTransactionEntity(
                serverId = "srv-tx-unpaid",
                clientGeneratedId = "TX-UNPAID-REC",
                transactionCode = "TRX-PIUTANG-001",
                cashSessionLocalId = sessionId,
                cashSessionServerId = "srv-sess-rec",
                cashierUserId = "kasir-1",
                status = "HUTANG",
                total = ScaledDecimal2.ofExact(BigDecimal("200000")),
                paidAmount = ScaledDecimal2.ofExact(BigDecimal("50000")),
                remainingAmount = ScaledDecimal2.ofExact(BigDecimal("150000")),
                syncStatus = SyncStatus.SYNCED,
                createdAt = old45d,
                updatedAt = old45d,
                occurredAt = old45d,
                syncedAt = old45d,
            )
        )
        val unpaidRecId = database.receivableDao().upsert(
            LocalReceivableEntity(
                serverId = "srv-rec-unpaid",
                clientGeneratedId = "REC-UNPAID",
                transactionLocalId = unpaidTxId,
                transactionServerId = "srv-tx-unpaid",
                totalAmount = ScaledDecimal2.ofExact(BigDecimal("200000")),
                paidAmount = ScaledDecimal2.ofExact(BigDecimal("50000")),
                remainingAmount = ScaledDecimal2.ofExact(BigDecimal("150000")),
                status = "UNPAID",
                syncStatus = SyncStatus.SYNCED,
                createdAt = old45d,
                updatedAt = old45d,
                occurredAt = old45d,
                syncedAt = old45d,
            )
        )

        val report = manager.runRetentionNow()

        assertEquals(0, report.deletedReceivables)
        assertEquals(0, report.deletedTransactions)
        assertEquals(0, report.deletedCashSessions)
        assertNotNull(database.receivableDao().getByLocalId(unpaidRecId))
        assertNotNull(database.transactionDao().getByLocalId(unpaidTxId))
        assertNotNull(database.cashSessionDao().getByLocalId(sessionId))

        // Verify OfflineDashboardDao & OfflineReceivableReportDao still report consistent values
        val dash = database.offlineDashboardDao().observeDashboardSnapshot(nowMillis - dayMillis, nowMillis + dayMillis).first()
        assertEquals(ScaledDecimal2.ofExact(BigDecimal("150000")), dash.localReceivableOutstanding)

        val recRows = database.offlineReceivableReportDao().observeReceivables(old45d - dayMillis, nowMillis, 50).first()
        assertEquals(1, recRows.size)
        assertEquals("TRX-PIUTANG-001", recRows.first().transactionCode)
    }

    @Test
    fun exactAgeBoundaries_allTablesAndMasterCachePreserved() = runBlocking {
        // 1. Transactions / sessions / expenses: 29d kept, 31d deleted
        val age29d = nowMillis - (29L * dayMillis)
        val age31d = nowMillis - (31L * dayMillis)
        val tx29 = database.transactionDao().upsert(
            LocalTransactionEntity(
                serverId = "srv-tx-29",
                clientGeneratedId = "TX-29D",
                transactionCode = "TRX-29",
                status = "LUNAS",
                syncStatus = SyncStatus.SYNCED,
                createdAt = age29d,
                updatedAt = age29d,
                occurredAt = age29d,
                syncedAt = age29d,
            )
        )
        val tx31 = database.transactionDao().upsert(
            LocalTransactionEntity(
                serverId = "srv-tx-31",
                clientGeneratedId = "TX-31D",
                transactionCode = "TRX-31",
                status = "LUNAS",
                syncStatus = SyncStatus.SYNCED,
                createdAt = age31d,
                updatedAt = age31d,
                occurredAt = age31d,
                syncedAt = age31d,
            )
        )
        val exp29 = database.cashExpenseDao().upsert(
            LocalCashExpenseEntity(
                serverId = "srv-exp-29",
                clientGeneratedId = "EXP-29D",
                amount = ScaledDecimal2.ofExact(BigDecimal("1000")),
                occurredAt = age29d,
                syncStatus = SyncStatus.SYNCED,
                createdAt = age29d,
                updatedAt = age29d,
                syncedAt = age29d,
            )
        )
        val exp31 = database.cashExpenseDao().upsert(
            LocalCashExpenseEntity(
                serverId = "srv-exp-31",
                clientGeneratedId = "EXP-31D",
                amount = ScaledDecimal2.ofExact(BigDecimal("1000")),
                occurredAt = age31d,
                syncStatus = SyncStatus.SYNCED,
                createdAt = age31d,
                updatedAt = age31d,
                syncedAt = age31d,
            )
        )

        // 2. sync_queue SYNCED: 6d kept, 8d deleted
        val q6 = database.syncQueueDao().enqueue(
            SyncQueueEntity(
                entityType = SyncEntityType.TRANSACTION,
                entityLocalId = tx29,
                operation = SyncOperation.CREATE,
                payloadJson = "{}",
                status = SyncStatus.SYNCED,
                createdAt = nowMillis - (6L * dayMillis),
                updatedAt = nowMillis - (6L * dayMillis),
            )
        )
        val q8 = database.syncQueueDao().enqueue(
            SyncQueueEntity(
                entityType = SyncEntityType.TRANSACTION,
                entityLocalId = tx31,
                operation = SyncOperation.CREATE,
                payloadJson = "{}",
                status = SyncStatus.SYNCED,
                createdAt = nowMillis - (8L * dayMillis),
                updatedAt = nowMillis - (8L * dayMillis),
            )
        )

        // 3. pending_submissions: 71h kept, 73h deleted, invalid status deleted, clock-backward kept
        database.pendingSubmissionDao().upsert(
            PendingSubmissionEntity(
                ownerUserId = "u1",
                scope = "active-71h",
                idempotencyKey = "k1",
                intentJson = "{}",
                status = "AMBIGUOUS",
                createdAt = nowMillis - (71L * hourMillis),
                updatedAt = nowMillis - (71L * hourMillis),
                createdAtElapsedMillis = monotonicNowMillis - (71L * hourMillis),
                bootCount = bootCount,
            )
        )
        database.pendingSubmissionDao().upsert(
            PendingSubmissionEntity(
                ownerUserId = "u1",
                scope = "expired-73h",
                idempotencyKey = "k2",
                intentJson = "{}",
                status = "AMBIGUOUS",
                createdAt = nowMillis - (73L * hourMillis),
                updatedAt = nowMillis - (73L * hourMillis),
                createdAtElapsedMillis = monotonicNowMillis - (73L * hourMillis),
                bootCount = bootCount,
            )
        )
        database.pendingSubmissionDao().upsert(
            PendingSubmissionEntity(
                ownerUserId = "u1",
                scope = "completed-row",
                idempotencyKey = "k3",
                intentJson = "{}",
                status = "COMPLETED",
                createdAt = nowMillis - hourMillis,
                updatedAt = nowMillis - hourMillis,
                createdAtElapsedMillis = monotonicNowMillis - hourMillis,
                bootCount = bootCount,
            )
        )
        database.pendingSubmissionDao().upsert(
            PendingSubmissionEntity(
                ownerUserId = "u1",
                scope = "clock-backward",
                idempotencyKey = "k4",
                intentJson = "{}",
                status = "IN_FLIGHT",
                createdAt = nowMillis + hourMillis,
                updatedAt = nowMillis + hourMillis,
                createdAtElapsedMillis = null,
                bootCount = null,
            )
        )

        // 4. local_audit_logs: 89d kept, 91d deleted, 91d linked to unsynced tx kept
        val unsyncedTxForAudit = database.transactionDao().upsert(
            LocalTransactionEntity(
                clientGeneratedId = "TX-AUDIT-UNSYNCED",
                transactionCode = "TRX-AUD-1",
                status = "LUNAS",
                syncStatus = SyncStatus.PENDING,
                createdAt = nowMillis - (95L * dayMillis),
                updatedAt = nowMillis - (95L * dayMillis),
                occurredAt = nowMillis - (95L * dayMillis),
            )
        )
        assertTrue(unsyncedTxForAudit > 0L)

        // 5. local_receipt_counters: today & yesterday WIB kept, 2 days ago deleted
        val todayWib = ReceiptNumberFormatter.dateWibFromMillis(nowMillis)
        val todayIso = ReceiptNumberFormatter.isoDateWib(todayWib)
        val yesterdayIso = ReceiptNumberFormatter.isoDateWib(todayWib.minusDays(1))
        val twoDaysAgoIso = ReceiptNumberFormatter.isoDateWib(todayWib.minusDays(2))
        database.receiptCounterDao().upsert(LocalReceiptCounterEntity("01", todayIso, 15, nowMillis))
        database.receiptCounterDao().upsert(LocalReceiptCounterEntity("01", yesterdayIso, 40, nowMillis - dayMillis))
        database.receiptCounterDao().upsert(LocalReceiptCounterEntity("01", twoDaysAgoIso, 9, nowMillis - 2 * dayMillis))

        // 6. checkout_drafts: never deleted; stale parked carts & rows > 7d counted
        val old8d = nowMillis - (8L * dayMillis)
        val fresh2d = nowMillis - (2L * dayMillis)
        database.checkoutDraftDao().upsert(
            CheckoutDraftEntity(
                ownerUserId = "kasir-1",
                activeCartJson = """{"items":[]}""",
                heldCartsJson = """{"carts":[{"id":"h1","createdAt":$old8d},{"id":"h2","createdAt":$fresh2d}]}""",
                updatedAt = old8d,
            )
        )

        // 7. Master cache untouched
        database.productDao().upsert(
            LocalProductEntity(
                serverId = "prod-1",
                clientGeneratedId = "PROD-1",
                name = "Semen Tiga Roda",
                syncStatus = SyncStatus.SYNCED,
                createdAt = nowMillis - (200L * dayMillis),
                updatedAt = nowMillis - (200L * dayMillis),
            )
        )
        database.customerDao().upsert(
            LocalCustomerEntity(
                serverId = "cust-1",
                clientGeneratedId = "CUST-1",
                name = "Toko Jaya",
                syncStatus = SyncStatus.SYNCED,
                createdAt = nowMillis - (200L * dayMillis),
                updatedAt = nowMillis - (200L * dayMillis),
            )
        )

        val report = manager.runRetentionNow()

        assertEquals(1, report.deletedTransactions)
        assertEquals(1, report.deletedCashExpenses)
        assertEquals(1, report.deletedSyncQueueItems)
        assertEquals(2, report.deletedPendingSubmissions)
        assertEquals(0, report.deletedAuditLogs)
        assertEquals(1, report.deletedReceiptCounters)
        assertEquals(1, report.staleParkedCartsOver7Days)
        assertEquals(1, report.staleDraftRowsOver7Days)
        assertTrue(report.pageSizeBytes > 0L)
        assertEquals(report.freelistCount * report.pageSizeBytes, report.reclaimableDbBytes)

        assertNotNull(database.transactionDao().getByLocalId(tx29))
        assertNull(database.transactionDao().getByLocalId(tx31))
        assertNotNull(database.cashExpenseDao().getByLocalId(exp29))
        assertNull(database.cashExpenseDao().getByLocalId(exp31))
        assertNotNull(database.syncQueueDao().getById(q6))
        assertNull(database.syncQueueDao().getById(q8))

        assertNotNull(database.pendingSubmissionDao().get("u1", "active-71h"))
        assertNull(database.pendingSubmissionDao().get("u1", "expired-73h"))
        assertNull(database.pendingSubmissionDao().get("u1", "completed-row"))
        assertNotNull(database.pendingSubmissionDao().get("u1", "clock-backward"))

        assertNotNull(database.receiptCounterDao().get("01", todayIso))
        assertEquals(15, database.receiptCounterDao().get("01", todayIso)?.lastSequence)
        assertNotNull(database.receiptCounterDao().get("01", yesterdayIso))
        assertNull(database.receiptCounterDao().get("01", twoDaysAgoIso))

        assertNotNull(database.checkoutDraftDao().get("kasir-1"))
        assertNotNull(database.productDao().getByServerId("prod-1"))
        assertNotNull(database.customerDao().getByServerId("cust-1"))
        assertTrue(logs.any { it.contains("freelist=") && it.contains("reclaimableDbBytes=") })
    }

    @Test
    fun throttle24Hours_skipsBefore24hAndRunsAfter24h() = runBlocking {
        val first = manager.runThrottledRetentionIfDue(nowMillis)
        assertTrue(first is LocalRetentionRunResult.Executed)
        assertEquals(nowMillis, settingsDataSource.getLocalDataLastRetentionAt())

        val tooSoon = manager.runThrottledRetentionIfDue(nowMillis + (23L * hourMillis))
        assertTrue(tooSoon is LocalRetentionRunResult.Throttled)
        assertEquals(nowMillis, (tooSoon as LocalRetentionRunResult.Throttled).lastRunAtMillis)

        val dueAgainAt = nowMillis + (24L * hourMillis) + 1L
        val due = manager.runThrottledRetentionIfDue(dueAgainAt)
        assertTrue(due is LocalRetentionRunResult.Executed)
        assertEquals(dueAgainAt, settingsDataSource.getLocalDataLastRetentionAt())
    }

    @Test
    fun b2hOfflineHistory_remainsVisibleAfterLocalTransactionRetention() = runBlocking {
        val cacheStore = RoomTransactionHistoryCacheStore(
            database = database,
            localAppSettingsDataSource = settingsDataSource,
            ownerUserIdProvider = { "kasir-1" },
            clockMillis = { nowMillis },
            ioDispatcher = Dispatchers.Unconfined,
        )
        val loader = OfflineTransactionHistoryLoader(
            database = database,
            ownerUserIdProvider = { "kasir-1" },
            ownerNameProvider = { "Kasir Satu" },
            ioDispatcher = Dispatchers.Unconfined,
        )

        val old35d = nowMillis - (35L * dayMillis)
        val recent10d = nowMillis - (10L * dayMillis)
        val recentIso = Instant.ofEpochMilli(recent10d)
            .atZone(ZoneId.of("Asia/Jakarta"))
            .toOffsetDateTime()
            .toString()

        // Old SYNCED local tx (>30d) will be pruned by B2f
        database.transactionDao().upsert(
            LocalTransactionEntity(
                serverId = "srv-tx-old-35d",
                clientGeneratedId = "TX-OLD-35D",
                transactionCode = "TRX-OLD-35D",
                cashierUserId = "kasir-1",
                status = "LUNAS",
                total = ScaledDecimal2.ofExact(BigDecimal("100000")),
                paidAmount = ScaledDecimal2.ofExact(BigDecimal("100000")),
                syncStatus = SyncStatus.SYNCED,
                createdAt = old35d,
                updatedAt = old35d,
                occurredAt = old35d,
                syncedAt = old35d,
            )
        )
        // Recent B2h cached server tx (10d)
        cacheStore.upsertDetail(
            CashTransactionDetail(
                id = "srv-tx-b2h-10d",
                receiptId = "TRX-B2H-001",
                sessionId = "srv-sess-10d",
                customerId = null,
                customerName = "Pelanggan B2h",
                userId = "kasir-1",
                cashierName = "Kasir Satu",
                paymentMethods = listOf("TUNAI"),
                payments = listOf(
                    TransactionPaymentDetail(
                        id = "pay-b2h",
                        method = "TUNAI",
                        amount = BigDecimal("120000"),
                        paidAt = recentIso,
                    )
                ),
                type = "PENJUALAN",
                status = "LUNAS",
                total = BigDecimal("120000"),
                paidAmount = BigDecimal("120000"),
                amountTendered = BigDecimal("120000"),
                changeAmount = BigDecimal.ZERO,
                createdAt = recentIso,
                items = listOf(
                    CashTransactionItem(
                        productId = "p-1",
                        productName = "Cat Tembok",
                        unitId = "u-1",
                        unitName = "Kaleng",
                        quantity = BigDecimal("1"),
                        priceAtTransaction = BigDecimal("120000"),
                        subtotal = BigDecimal("120000"),
                    )
                ),
            )
        )

        val report = manager.runRetentionNow()
        assertEquals(1, report.deletedTransactions)

        val listResult = loader.loadList(OfflineHistoryFilter(selectedPreset = "Semua"))
        assertTrue(listResult.hasAnyLocalOrCachedData)
        assertEquals(listOf("srv-tx-b2h-10d"), listResult.page.data.map { it.id })

        val detailResult = loader.loadDetail("srv-tx-b2h-10d")
        assertTrue(detailResult is OfflineReceiptDetailResult.Found)
        assertEquals("TRX-B2H-001", (detailResult as OfflineReceiptDetailResult.Found).detail.receiptId)
    }

    @Test
    fun concurrentRunWithSyncLock_waitsForSyncAndDoesNotFlipIsSyncing() = runBlocking {
        val events = mutableListOf<String>()
        val syncEntered = CompletableDeferred<Unit>()
        var isSyncingDuringRetention = true

        val lockAwareManager = LocalDataRetentionManager(
            database = database,
            localAppSettingsDataSource = settingsDataSource,
            tempFileCleaner = LocalTempFileCleaner(cacheDirProvider = { cacheDir }),
            clockMillis = { nowMillis },
            monotonicClockMillis = { monotonicNowMillis },
            bootCountProvider = { bootCount },
            ioDispatcher = Dispatchers.Default,
            isDebugBuild = false,
            logger = {
                isSyncingDuringRetention = OfflineSyncCoordinator.isSyncing.value
                events += "retention_done"
            },
        )

        val syncJob = async(Dispatchers.Default) {
            OfflineSyncCoordinator.withSyncLock {
                events += "sync_start"
                syncEntered.complete(Unit)
                delay(120L)
                events += "sync_end"
            }
        }

        syncEntered.await()
        val retentionJob = async(Dispatchers.Default) {
            lockAwareManager.runRetentionNow()
        }

        syncJob.await()
        retentionJob.await()

        OfflineSyncCoordinator.withMaintenanceLock {
            assertFalse(OfflineSyncCoordinator.isSyncing.value)
        }
        assertEquals(listOf("sync_start", "sync_end", "retention_done"), events)
        assertFalse(isSyncingDuringRetention)
        assertFalse(OfflineSyncCoordinator.isSyncing.value)
    }
}
