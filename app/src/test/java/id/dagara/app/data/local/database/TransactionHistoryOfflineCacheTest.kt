package id.dagara.app.data.local.database

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.entity.LocalCustomerEntity
import id.dagara.app.data.local.entity.LocalPaymentEntity
import id.dagara.app.data.local.entity.LocalTransactionEntity
import id.dagara.app.data.local.entity.LocalTransactionItemEntity
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.model.CashTransaction
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionItem
import id.dagara.app.data.model.RefundDisposition
import id.dagara.app.data.model.TransactionPaymentDetail
import id.dagara.app.data.model.TransactionRefundResult
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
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
class TransactionHistoryOfflineCacheTest {
    private lateinit var database: TbTerminalDatabase
    private lateinit var settingsDataSource: LocalAppSettingsDataSource
    private var activeUserId: String? = "kasir-1"
    private var activeUserName: String? = "Kasir Satu"
    private var nowMillis: Long = 1_795_920_000_000L // 2026-11-29 in WIB
    private lateinit var cacheStore: RoomTransactionHistoryCacheStore
    private lateinit var loader: OfflineTransactionHistoryLoader

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, TbTerminalDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        settingsDataSource = LocalAppSettingsDataSource(database.appSettingDao())
        cacheStore = RoomTransactionHistoryCacheStore(
            database = database,
            localAppSettingsDataSource = settingsDataSource,
            ownerUserIdProvider = { activeUserId },
            clockMillis = { nowMillis },
            ioDispatcher = Dispatchers.Unconfined,
        )
        loader = OfflineTransactionHistoryLoader(
            database = database,
            ownerUserIdProvider = { activeUserId },
            ownerNameProvider = { activeUserName },
            ioDispatcher = Dispatchers.Unconfined,
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun oldReceiptNumber_isKeptOffline_andCanBeSearched() = runBlocking {
        cacheStore.upsertDetail(sampleDetail(id = "srv-9", receiptId = "TRX-29112026-01-004-S1").copy(originalReceiptId = "TRX-29112026-01-004"))
        cacheStore.upsertDetail(sampleDetail(id = "srv-8", receiptId = "TRX-29112026-01-777-S1").copy(originalReceiptId = "NOTA-LAMA"))

        val rows = loader.loadList(OfflineHistoryFilter(query = "nota-lama", selectedPreset = "Semua")).page.data
        assertEquals(listOf("srv-8"), rows.map { it.id })
        val detail = (loader.loadDetail("srv-9") as OfflineReceiptDetailResult.Found).detail
        assertEquals("TRX-29112026-01-004", detail.originalReceiptId)
    }

    @Test
    fun loadList_and_loadDetail_offlineFromCache_supportsFilterSearchAndOfflineLabel() = runBlocking {
        val detail = sampleDetail(
            id = "srv-1",
            receiptId = "TRX-20261129-001",
            customerName = "CV Maju",
            status = "LUNAS",
            total = BigDecimal("250000"),
            paid = BigDecimal("250000"),
            createdAt = "2026-11-29T09:15:00+07:00",
        )
        cacheStore.upsertSummaries(
            listOf(
                sampleSummary(
                    id = "srv-2",
                    receiptId = "TRX-20261129-002",
                    customerName = "Pak Budi",
                    status = "HUTANG",
                    paymentMethods = listOf("hutang"),
                    total = BigDecimal("500000"),
                    paid = BigDecimal("100000"),
                    createdAt = "2026-11-29T10:30:00+07:00",
                )
            )
        )
        cacheStore.upsertDetail(detail)

        val expectedLabel = "Data offline per " + Instant.ofEpochMilli(nowMillis)
            .atZone(ZoneId.of("Asia/Jakarta"))
            .format(DateTimeFormatter.ofPattern("dd MMM HH:mm", Locale.forLanguageTag("id-ID")))

        val allResult = loader.loadList(
            OfflineHistoryFilter(
                selectedPreset = "Semua",
                sortOrder = OfflineHistorySortOrder.HIGHEST_AMOUNT,
            )
        )
        assertTrue(allResult.hasAnyLocalOrCachedData)
        assertEquals(expectedLabel, allResult.offlineDataLabel)
        assertEquals(listOf("srv-2", "srv-1"), allResult.page.data.map { it.id })

        val searchResult = loader.loadList(
            OfflineHistoryFilter(
                query = "maju",
                statusFilter = "Lunas",
                selectedPreset = "Semua",
            )
        )
        assertEquals(1, searchResult.page.data.size)
        assertEquals("srv-1", searchResult.page.data.single().id)

        val loadedDetail = loader.loadDetail("srv-1")
        assertTrue(loadedDetail is OfflineReceiptDetailResult.Found)
        val found = loadedDetail as OfflineReceiptDetailResult.Found
        assertEquals(expectedLabel, found.offlineDataLabel)
        assertFalse(found.isLocalUnsynced)
        assertEquals("Semen Gresik 50kg", found.detail.items.single().productName)
        assertEquals("Sak", found.detail.items.single().unitName)

        // Summary without detail returns DetailNotCached
        val missingDetail = loader.loadDetail("srv-2")
        assertTrue(missingDetail is OfflineReceiptDetailResult.DetailNotCached)
    }

    @Test
    fun loadList_mergesLocalAndCachedWithoutDuplicates_viaServerIdAndClientGeneratedId() = runBlocking {
        // 1. Seed customer & 3 local transactions for kasir-1:
        //    - tx1: SYNCED with serverId = "srv-dup-id" (also in cache -> deduped by serverId)
        //    - tx2: local row with clientGeneratedId = "cli-dup-2" matched in cache -> deduped by clientGeneratedId
        //    - tx3: PENDING unsynced local row -> appears once as "local:<id>"
        val custLocalId = database.customerDao().upsert(
            LocalCustomerEntity(
                serverId = "cust-1",
                clientGeneratedId = "cust-cli-1",
                name = "Toko Jaya",
                isActive = true,
            )
        )

        database.transactionDao().upsert(
            LocalTransactionEntity(
                localId = 11L,
                serverId = "srv-dup-id",
                clientGeneratedId = "cli-dup-1",
                transactionCode = "TRX-LCL-11",
                cashierUserId = "kasir-1",
                customerLocalId = custLocalId,
                status = "PAID",
                total = ScaledDecimal2.ofWhole(100000),
                paidAmount = ScaledDecimal2.ofWhole(100000),
                remainingAmount = ScaledDecimal2.ZERO,
                syncStatus = SyncStatus.SYNCED,
                occurredAt = nowMillis - 10_000L,
            )
        )
        database.transactionDao().upsert(
            LocalTransactionEntity(
                localId = 12L,
                serverId = null,
                clientGeneratedId = "cli-dup-2",
                transactionCode = "TRX-LCL-12",
                cashierUserId = "kasir-1",
                status = "PAID",
                total = ScaledDecimal2.ofWhole(200000),
                paidAmount = ScaledDecimal2.ofWhole(200000),
                remainingAmount = ScaledDecimal2.ZERO,
                syncStatus = SyncStatus.SYNCING,
                occurredAt = nowMillis - 5_000L,
            )
        )
        val pendingLocalId = database.transactionDao().upsert(
            LocalTransactionEntity(
                localId = 13L,
                serverId = null,
                clientGeneratedId = "cli-pending-13",
                transactionCode = "TRX-LCL-13",
                cashierUserId = "kasir-1",
                customerLocalId = custLocalId,
                status = "PAID",
                total = ScaledDecimal2.ofWhole(300000),
                paidAmount = ScaledDecimal2.ofWhole(300000),
                remainingAmount = ScaledDecimal2.ZERO,
                syncStatus = SyncStatus.PENDING,
                occurredAt = nowMillis - 1_000L,
            )
        )
        database.transactionItemDao().upsert(
            LocalTransactionItemEntity(
                transactionLocalId = pendingLocalId,
                productServerId = "prod-1",
                productNameSnapshot = "Besi Beton 10mm",
                unitNameSnapshot = "Batang",
                quantity = ScaledDecimal2.ofWhole(3),
                priceAtTransaction = ScaledDecimal2.ofWhole(100000),
                cogsAtTransaction = ScaledDecimal2.ofWhole(80000),
                subtotal = ScaledDecimal2.ofWhole(300000),
            )
        )
        database.paymentDao().upsert(
            LocalPaymentEntity(
                clientGeneratedId = "pay-13",
                transactionLocalId = pendingLocalId,
                method = "qris",
                amount = ScaledDecimal2.ofWhole(300000),
                paidAt = nowMillis - 1_000L,
            )
        )

        // Put srv-dup-id and srv-from-cli-2 in server cache
        cacheStore.upsertSummaries(
            listOf(
                sampleSummary(
                    id = "srv-dup-id",
                    receiptId = "TRX-SRV-11",
                    status = "REFUNDED",
                    total = BigDecimal("100000"),
                    paid = BigDecimal("100000"),
                )
            )
        )
        database.cachedServerTransactionDao().upsert(
            database.cachedServerTransactionDao().getByOwnerAndServerId("kasir-1", "srv-dup-id")!!.copy(
                serverId = "srv-from-cli-2",
                clientGeneratedId = "cli-dup-2",
                receiptId = "TRX-SRV-12",
                status = "LUNAS",
                total = ScaledDecimal2.ofWhole(200000),
                paidAmount = ScaledDecimal2.ofWhole(200000),
            )
        )

        val merged = loader.loadList(OfflineHistoryFilter(selectedPreset = "Semua"))
        val ids = merged.page.data.map { it.id }
        assertEquals(3, ids.size)
        assertTrue("srv-dup-id" in ids)
        assertTrue("srv-from-cli-2" in ids)
        assertTrue("local:13" in ids)
        // Server status REFUNDED won over local PAID
        assertEquals("REFUNDED", merged.page.data.first { it.id == "srv-dup-id" }.status)

        // Local unsynced detail loads cleanly with items & payments
        val localDetail = loader.loadDetail("local:13")
        assertTrue(localDetail is OfflineReceiptDetailResult.Found)
        val foundLocal = localDetail as OfflineReceiptDetailResult.Found
        assertTrue(foundLocal.isLocalUnsynced)
        assertEquals("Toko Jaya", foundLocal.detail.customerName)
        assertEquals(listOf("qris"), foundLocal.detail.paymentMethods)
        assertEquals("Besi Beton 10mm", foundLocal.detail.items.single().productName)
    }

    @Test
    fun serverRefundAndVoid_overwriteCacheAndPreserveExistingDetail() = runBlocking {
        cacheStore.upsertDetail(
            sampleDetail(
                id = "srv-rf-1",
                receiptId = "TRX-RF-1",
                status = "LUNAS",
            )
        )

        // Summary refresh from server brings REFUNDED -> preserves detailJson/hasDetail
        cacheStore.upsertSummaries(
            listOf(
                sampleSummary(
                    id = "srv-rf-1",
                    receiptId = "TRX-RF-1",
                    status = "REFUNDED",
                )
            )
        )

        val cachedAfterList = database.cachedServerTransactionDao().getByOwnerAndServerId("kasir-1", "srv-rf-1")!!
        assertEquals("REFUNDED", cachedAfterList.status)
        assertTrue(cachedAfterList.hasDetail)
        assertEquals("LUNAS", cachedAfterList.detailStatus) // mismatch triggers future re-fetch if needed

        // Explicit markRefunded stores refund metadata for offline receipt card
        cacheStore.markRefunded(
            serverId = "srv-rf-1",
            refundResult = TransactionRefundResult(
                refundId = "rf-1",
                refundNumber = "RF-2026-001",
                transactionId = "srv-rf-1",
                status = "COMPLETED",
                transactionAmount = BigDecimal("250000"),
                refundedAmount = BigDecimal("250000"),
                returnDisposition = RefundDisposition.RETURN_TO_STOCK,
                reason = "Barang rusak",
                createdAt = "2026-11-29T11:00:00+07:00",
                idempotentReplay = false,
            ),
        )
        val detail = loader.loadDetail("srv-rf-1") as OfflineReceiptDetailResult.Found
        assertEquals("REFUNDED", detail.detail.status)
        assertEquals("RF-2026-001", detail.refundResult?.refundNumber)
        assertEquals("Semen Gresik 50kg", detail.detail.items.single().productName)

        // Void also overwrites status & reason while preserving detail
        cacheStore.markVoided(
            serverId = "srv-rf-1",
            voidedAt = "2026-11-29T11:05:00+07:00",
            voidReason = "Salah input",
            voidedByName = "Owner Toko",
        )
        val afterVoid = loader.loadDetail("srv-rf-1") as OfflineReceiptDetailResult.Found
        assertEquals("VOIDED", afterVoid.detail.status)
        assertEquals("Salah input", afterVoid.detail.voidReason)
        assertEquals("Owner Toko", afterVoid.detail.voidedByName)
    }

    @Test
    fun upsertSummaries_neverDeletesExistingRowsMissingFromFilteredResponse() = runBlocking {
        cacheStore.upsertSummaries(
            (1..5).map { idx ->
                sampleSummary(
                    id = "srv-keep-$idx",
                    receiptId = "TRX-KEEP-$idx",
                    status = "LUNAS",
                )
            }
        )
        assertEquals(5, database.cachedServerTransactionDao().countForOwner("kasir-1"))

        // Filtered/paginated upsert with just 1 new row must NOT delete any of the 5 existing rows
        cacheStore.upsertSummaries(
            listOf(
                sampleSummary(
                    id = "srv-keep-6",
                    receiptId = "TRX-KEEP-6",
                    status = "HUTANG",
                )
            )
        )
        assertEquals(6, database.cachedServerTransactionDao().countForOwner("kasir-1"))
    }

    @Test
    fun userIsolation_preventsCrossUserReadAndOverwrite() = runBlocking {
        activeUserId = "kasir-1"
        cacheStore.upsertDetail(sampleDetail(id = "shared-srv-id", receiptId = "TRX-A", status = "LUNAS"))
        database.transactionDao().upsert(
            LocalTransactionEntity(
                localId = 55L,
                clientGeneratedId = "cli-kasir-1",
                transactionCode = "TRX-LCL-A",
                cashierUserId = "kasir-1",
                status = "PAID",
                total = ScaledDecimal2.ofWhole(50000),
                paidAmount = ScaledDecimal2.ofWhole(50000),
                remainingAmount = ScaledDecimal2.ZERO,
                syncStatus = SyncStatus.PENDING,
                occurredAt = nowMillis,
            )
        )

        activeUserId = "kasir-2"
        val kasir2ListEmpty = loader.loadList(OfflineHistoryFilter(selectedPreset = "Semua"))
        assertFalse(kasir2ListEmpty.hasAnyLocalOrCachedData)
        assertTrue(kasir2ListEmpty.page.data.isEmpty())
        assertTrue(loader.loadDetail("shared-srv-id") is OfflineReceiptDetailResult.NotFound)
        assertTrue(loader.loadDetail("local:55") is OfflineReceiptDetailResult.NotFound)

        // Kasir 2 upserting same serverId does not overwrite Kasir 1
        cacheStore.upsertSummaries(
            listOf(sampleSummary(id = "shared-srv-id", receiptId = "TRX-B", status = "VOIDED"))
        )
        activeUserId = "kasir-1"
        val kasir1Detail = loader.loadDetail("shared-srv-id") as OfflineReceiptDetailResult.Found
        assertEquals("TRX-A", kasir1Detail.detail.receiptId)
        assertEquals("LUNAS", kasir1Detail.detail.status)
    }

    @Test
    fun retention_deletesOlderThan30Days_capsAt2000PerUser_andNeverTouchesLocalTransactions() = runBlocking {
        val thirtyOneDaysAgoMillis = nowMillis - (31L * 24L * 60L * 60L * 1000L)
        val oldIso = Instant.ofEpochMilli(thirtyOneDaysAgoMillis)
            .atZone(ZoneId.of("Asia/Jakarta"))
            .toOffsetDateTime()
            .toString()

        // Seed 1 unsynced local transaction older than 30 days -> must NEVER be deleted
        database.transactionDao().upsert(
            LocalTransactionEntity(
                localId = 99L,
                clientGeneratedId = "cli-old-pending",
                transactionCode = "TRX-OLD-PENDING",
                cashierUserId = "kasir-1",
                status = "PAID",
                total = ScaledDecimal2.ofWhole(75000),
                paidAmount = ScaledDecimal2.ofWhole(75000),
                remainingAmount = ScaledDecimal2.ZERO,
                syncStatus = SyncStatus.PENDING,
                occurredAt = thirtyOneDaysAgoMillis,
            )
        )

        // Seed 1 cached server tx > 30 days old + 2,005 recent cached txs for kasir-1 + 10 for kasir-2
        val recentRows = (1..2_005).map { idx ->
            val ts = nowMillis - ((2_006 - idx) * 1_000L) // idx=1 oldest, idx=2005 newest
            sampleSummary(
                id = "srv-cap-$idx",
                receiptId = "TRX-$idx",
                createdAt = Instant.ofEpochMilli(ts).atZone(ZoneId.of("Asia/Jakarta")).toOffsetDateTime().toString(),
            )
        }
        cacheStore.upsertSummaries(
            listOf(sampleSummary(id = "srv-too-old", receiptId = "TRX-OLD", createdAt = oldIso)) + recentRows,
            ownerUserIdOverride = "kasir-1",
        )
        cacheStore.upsertSummaries(
            (1..10).map { idx -> sampleSummary(id = "srv-other-$idx", receiptId = "TRX-O-$idx") },
            ownerUserIdOverride = "kasir-2",
        )

        cacheStore.enforceRetentionForOwner("kasir-1", nowMillis)

        assertNull(database.cachedServerTransactionDao().getByOwnerAndServerId("kasir-1", "srv-too-old"))
        assertEquals(2_000, database.cachedServerTransactionDao().countForOwner("kasir-1"))
        // Oldest 5 recent rows (1..5) deleted; 6..2005 remain
        assertNull(database.cachedServerTransactionDao().getByOwnerAndServerId("kasir-1", "srv-cap-5"))
        assertNotNull(database.cachedServerTransactionDao().getByOwnerAndServerId("kasir-1", "srv-cap-6"))
        assertNotNull(database.cachedServerTransactionDao().getByOwnerAndServerId("kasir-1", "srv-cap-2005"))
        // Other user untouched & unsynced local transaction untouched
        assertEquals(10, database.cachedServerTransactionDao().countForOwner("kasir-2"))
        assertNotNull(database.transactionDao().getByLocalId(99L))
    }

    @Test
    fun runThrottledRetentionIfDue_enforcesSixHourThrottleInAppSettings() = runBlocking {
        val thirtyOneDaysAgoIso = Instant.ofEpochMilli(nowMillis - (31L * 24L * 60L * 60L * 1000L))
            .atZone(ZoneId.of("Asia/Jakarta"))
            .toOffsetDateTime()
            .toString()
        cacheStore.upsertSummaries(listOf(sampleSummary(id = "srv-old-1", receiptId = "TRX-1", createdAt = thirtyOneDaysAgoIso)))

        // First run executes retention and persists timestamp
        assertTrue(cacheStore.runThrottledRetentionIfDue(nowMillis))
        assertEquals(0, database.cachedServerTransactionDao().countForOwner("kasir-1"))
        assertEquals(nowMillis, settingsDataSource.getHistoryCacheLastRetentionAt())

        // Insert another old row and run before 6 hours elapsed -> throttled (skipped)
        cacheStore.upsertSummaries(listOf(sampleSummary(id = "srv-old-2", receiptId = "TRX-2", createdAt = thirtyOneDaysAgoIso)))
        val fiveHours59MinLater = nowMillis + (6L * 60L * 60L * 1000L) - 1_000L
        assertFalse(cacheStore.runThrottledRetentionIfDue(fiveHours59MinLater))
        assertEquals(1, database.cachedServerTransactionDao().countForOwner("kasir-1"))

        // At >= 6 hours -> executes again
        val sixHoursLater = nowMillis + (6L * 60L * 60L * 1000L)
        assertTrue(cacheStore.runThrottledRetentionIfDue(sixHoursLater))
        assertEquals(0, database.cachedServerTransactionDao().countForOwner("kasir-1"))
    }

    @Test
    fun loadList_offlineFromCache_findsNewTerminalReceiptNumbers() = runBlocking {
        val trx3 = sampleSummary(
            id = "srv-term-1",
            receiptId = "TRX-29112026-01-001",
            customerName = "Pak Joko",
            createdAt = "2026-11-29T08:15:00+07:00",
        )
        val trx4 = sampleSummary(
            id = "srv-term-1000",
            receiptId = "TRX-29112026-01-1000",
            customerName = "Bu Siti",
            createdAt = "2026-11-29T18:15:00+07:00",
        )
        cacheStore.upsertSummaries(listOf(trx3, trx4))

        val exact3 = loader.loadList(OfflineHistoryFilter(query = "TRX-29112026-01-001"))
        assertEquals(listOf("srv-term-1"), exact3.page.data.map { it.id })

        val exact4 = loader.loadList(OfflineHistoryFilter(query = "TRX-29112026-01-1000"))
        assertEquals(listOf("srv-term-1000"), exact4.page.data.map { it.id })

        val partialTerminal = loader.loadList(OfflineHistoryFilter(query = "-01-1000"))
        assertEquals(listOf("srv-term-1000"), partialTerminal.page.data.map { it.id })
    }

    private fun sampleSummary(
        id: String,
        receiptId: String,
        customerName: String? = "Pelanggan",
        status: String = "LUNAS",
        paymentMethods: List<String> = listOf("tunai"),
        total: BigDecimal = BigDecimal("250000"),
        paid: BigDecimal = total,
        createdAt: String = "2026-11-29T09:00:00+07:00",
    ) = CashTransaction(
        id = id,
        receiptId = receiptId,
        sessionId = "sess-1",
        customerId = "cust-1",
        customerName = customerName,
        cashierId = "kasir-1",
        cashierName = "Kasir Satu",
        paymentMethods = paymentMethods,
        type = "PENJUALAN",
        status = status,
        total = total,
        paidAmount = paid,
        remainingAmount = total.subtract(paid).coerceAtLeast(BigDecimal.ZERO),
        createdAt = createdAt,
    )

    private fun sampleDetail(
        id: String,
        receiptId: String,
        customerName: String? = "Pelanggan",
        status: String = "LUNAS",
        total: BigDecimal = BigDecimal("250000"),
        paid: BigDecimal = total,
        createdAt: String = "2026-11-29T09:00:00+07:00",
    ) = CashTransactionDetail(
        id = id,
        receiptId = receiptId,
        sessionId = "sess-1",
        customerId = "cust-1",
        customerName = customerName,
        userId = "kasir-1",
        cashierName = "Kasir Satu",
        paymentMethods = listOf("tunai"),
        payments = listOf(
            TransactionPaymentDetail(
                id = "pay-1",
                method = "tunai",
                amount = paid,
                paidAt = createdAt,
            )
        ),
        type = "PENJUALAN",
        status = status,
        total = total,
        paidAmount = paid,
        amountTendered = paid,
        changeAmount = BigDecimal.ZERO,
        createdAt = createdAt,
        items = listOf(
            CashTransactionItem(
                productId = "prod-1",
                productName = "Semen Gresik 50kg",
                unitId = "unit-sak",
                unitName = "Sak",
                quantity = BigDecimal("5"),
                priceAtTransaction = BigDecimal("50000"),
                subtotal = BigDecimal("250000"),
            )
        ),
    )
}
