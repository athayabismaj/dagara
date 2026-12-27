package id.dagara.app.data.local.database

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteFullException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.dao.PendingSubmissionDao
import id.dagara.app.data.local.entity.PendingSubmissionEntity
import kotlinx.coroutines.test.runTest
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
class PendingSubmissionStoreTest {
    private lateinit var database: TbTerminalDatabase
    private var currentOwner = "kasir-1"
    private var nowMillis = 1_000_000L
    private lateinit var store: RoomPendingSubmissionStore

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, TbTerminalDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        store = RoomPendingSubmissionStore(
            dao = database.pendingSubmissionDao(),
            ownerUserIdProvider = { currentOwner },
            clockMillis = { nowMillis }
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun saveLoadClear_roundTripsAndIsolatesByOwnerUserId() = runTest {
        val record = PendingSubmissionRecord(
            scope = PendingSubmissionScopes.CHECKOUT,
            idempotencyKey = "idem-key-1",
            intentJson = """{"fp":"v1"}""",
            payloadJson = """{"cmd":"x"}""",
            status = PendingSubmissionStatus.AMBIGUOUS,
            createdAt = nowMillis,
            updatedAt = nowMillis
        )
        store.save(record)

        val loadedForKasir1 = store.load(PendingSubmissionScopes.CHECKOUT)
        assertNotNull(loadedForKasir1)
        assertEquals("idem-key-1", loadedForKasir1!!.idempotencyKey)
        assertEquals(PendingSubmissionStatus.AMBIGUOUS, loadedForKasir1.status)

        currentOwner = "kasir-2"
        assertNull(store.load(PendingSubmissionScopes.CHECKOUT))

        currentOwner = "kasir-1"
        store.clear(PendingSubmissionScopes.CHECKOUT)
        assertNull(store.load(PendingSubmissionScopes.CHECKOUT))
    }

    @Test
    fun load_expiresAfter72HoursAndDeletesRow() = runTest {
        val created = 10_000L
        nowMillis = created
        store.save(
            PendingSubmissionRecord(
                scope = PendingSubmissionScopes.PURCHASE,
                idempotencyKey = "pur-1",
                intentJson = """{"s":"1"}""",
                status = PendingSubmissionStatus.AMBIGUOUS,
                createdAt = created,
                updatedAt = created
            )
        )

        // Just before 72h -> still valid
        nowMillis = created + RoomPendingSubmissionStore.DEFAULT_TTL_MILLIS
        assertNotNull(store.load(PendingSubmissionScopes.PURCHASE))

        // Past 72h -> expired, returns null and deletes row
        nowMillis = created + RoomPendingSubmissionStore.DEFAULT_TTL_MILLIS + 1L
        assertNull(store.load(PendingSubmissionScopes.PURCHASE))
        assertNull(database.pendingSubmissionDao().get("kasir-1", PendingSubmissionScopes.PURCHASE))
    }

    /** Setelah tiga hari pun uang dan stoknya tetap belum pasti, jadi hanya "Periksa lagi" yang boleh menghapus catatannya. */
    @Test
    fun uncertainMoneyAndStockRecordsWaitForPeriksaLagi_howeverOldTheyAre() = runTest {
        val scopes = listOf(
            PendingSubmissionScopes.purchaseCreate("usaha-1"),
            PendingSubmissionScopes.purchaseVoid("usaha-1", "nota-1"),
            PendingSubmissionScopes.stockAdjust("usaha-1", "outlet-1", "produk-1"),
            PendingSubmissionScopes.productCreate("usaha-1"),
            PendingSubmissionScopes.productEdit("usaha-1", "produk-1"),
            PendingSubmissionScopes.productPricing("usaha-1", "produk-1"),
            PendingSubmissionScopes.checkoutOrder("pesanan-1"),
            PendingSubmissionScopes.cashOut("shift-1"),
            PendingSubmissionScopes.receivableBatchPayment("pelanggan-1"),
        )
        val created = nowMillis
        scopes.forEach { scope ->
            store.save(
                PendingSubmissionRecord(
                    scope = scope, idempotencyKey = "kunci-$scope", intentJson = "{}", payloadJson = "{}",
                    status = PendingSubmissionStatus.AMBIGUOUS, createdAt = created, updatedAt = created,
                )
            )
        }
        nowMillis = created + 40L * 24L * 3_600_000L
        store.purgeExpired()
        scopes.forEach { assertEquals(it, "kunci-$it", store.load(it)?.idempotencyKey) }
    }

    /** Setiap "Periksa lagi" yang gagal menulis ulang catatannya; umurnya tetap dihitung dari kiriman pertama. */
    @Test
    fun savingTheSameRequestAgainKeepsWhenItWasFirstSent() = runTest {
        val scope = PendingSubmissionScopes.purchaseCreate("usaha-1")
        fun record(key: String) = PendingSubmissionRecord(
            scope = scope, idempotencyKey = key, intentJson = "{}", status = PendingSubmissionStatus.AMBIGUOUS,
            createdAt = nowMillis, updatedAt = nowMillis,
        )
        val first = nowMillis
        store.save(record("kunci-1"))
        nowMillis += 5_000L
        store.save(record("kunci-1"))
        assertEquals(first, store.load(scope)!!.createdAt)
        assertEquals(nowMillis, store.load(scope)!!.updatedAt)

        store.save(record("kunci-2"))
        assertEquals("kiriman lain mulai dari awal", nowMillis, store.load(scope)!!.createdAt)
    }

    @Test
    fun load_deletesCorruptRecordsButKeepsUnreadableCheckouts() = runTest {
        val dao = database.pendingSubmissionDao()
        dao.upsert(
            PendingSubmissionEntity(
                ownerUserId = "kasir-1",
                scope = PendingSubmissionScopes.CHECKOUT,
                idempotencyKey = "key-bad-schema",
                intentJson = "{}",
                payloadJson = null,
                status = "AMBIGUOUS",
                schemaVersion = 99,
                createdAt = nowMillis,
                updatedAt = nowMillis
            )
        )
        assertNull("isi dari versi lain tidak dipakai", store.load(PendingSubmissionScopes.CHECKOUT)!!.payloadJson)
        assertNotNull(dao.get("kasir-1", PendingSubmissionScopes.CHECKOUT))

        dao.upsert(
            PendingSubmissionEntity(
                ownerUserId = "kasir-1",
                scope = PendingSubmissionScopes.CASHIER_PAY_DEBT,
                idempotencyKey = "",
                intentJson = "{}",
                payloadJson = null,
                status = "UNKNOWN_STATUS",
                schemaVersion = 1,
                createdAt = nowMillis,
                updatedAt = nowMillis
            )
        )
        assertNull(store.load(PendingSubmissionScopes.CASHIER_PAY_DEBT))
        assertNull(dao.get("kasir-1", PendingSubmissionScopes.CASHIER_PAY_DEBT))
    }

    @Test
    fun loadByScopePrefix_returnsOnlyMatchingOwnerValidRecords() = runTest {
        store.save(
            PendingSubmissionRecord(
                scope = PendingSubmissionScopes.supplierPayment("pay-1"),
                idempotencyKey = "k-1",
                intentJson = """{"p":"1"}""",
                status = PendingSubmissionStatus.AMBIGUOUS,
                createdAt = nowMillis,
                updatedAt = nowMillis
            )
        )
        store.save(
            PendingSubmissionRecord(
                scope = PendingSubmissionScopes.supplierPayment("pay-2"),
                idempotencyKey = "k-2",
                intentJson = """{"p":"2"}""",
                status = PendingSubmissionStatus.IN_FLIGHT,
                createdAt = nowMillis,
                updatedAt = nowMillis
            )
        )
        store.save(
            PendingSubmissionRecord(
                scope = PendingSubmissionScopes.PURCHASE,
                idempotencyKey = "k-pur",
                intentJson = """{"p":"3"}""",
                status = PendingSubmissionStatus.AMBIGUOUS,
                createdAt = nowMillis,
                updatedAt = nowMillis
            )
        )

        val records = store.loadByScopePrefix(PendingSubmissionScopes.SUPPLIER_PAYMENT_PREFIX)
        assertEquals(2, records.size)
        assertEquals(setOf("k-1", "k-2"), records.map { it.idempotencyKey }.toSet())
    }

    @Test
    fun save_returnsFalseWhenDaoThrowsSqliteFullException() = runTest {
        val delegate = database.pendingSubmissionDao()
        val fullDiskDao = object : PendingSubmissionDao by delegate {
            override suspend fun upsert(entity: PendingSubmissionEntity) {
                throw SQLiteFullException("database or disk is full (code 13)")
            }
        }
        val failingStore = RoomPendingSubmissionStore(
            dao = fullDiskDao,
            ownerUserIdProvider = { currentOwner },
            clockMillis = { nowMillis },
        )

        val saved = failingStore.save(
            PendingSubmissionRecord(
                scope = PendingSubmissionScopes.CHECKOUT,
                idempotencyKey = "k-full",
                intentJson = """{"fp":"v1"}""",
                status = PendingSubmissionStatus.IN_FLIGHT,
                createdAt = nowMillis,
                updatedAt = nowMillis,
            )
        )
        assertFalse(saved)
        assertTrue(
            store.save(
                PendingSubmissionRecord(
                    scope = PendingSubmissionScopes.CHECKOUT,
                    idempotencyKey = "k-ok",
                    intentJson = """{"fp":"v1"}""",
                    status = PendingSubmissionStatus.IN_FLIGHT,
                    createdAt = nowMillis,
                    updatedAt = nowMillis,
                )
            )
        )
    }

    @Test
    fun forwardAndBackwardWallClockJumps_doNotDeleteActiveAmbiguousKeys_untilMonotonicTtlExpires() = runTest {
        var wallMillis = 1_800_000_000_000L
        var elapsedMillis = 50_000L
        val monotonicStore = RoomPendingSubmissionStore(
            dao = database.pendingSubmissionDao(),
            ownerUserIdProvider = { currentOwner },
            clockMillis = { wallMillis },
            monotonicClockMillis = { elapsedMillis },
            bootCountProvider = { 7L },
        )

        monotonicStore.save(
            PendingSubmissionRecord(
                scope = PendingSubmissionScopes.CASHIER_PAY_DEBT,
                idempotencyKey = "idem-jump-1",
                intentJson = """{"fp":"v1"}""",
                status = PendingSubmissionStatus.AMBIGUOUS,
                createdAt = wallMillis,
                updatedAt = wallMillis,
            )
        )

        // Device wall clock jumps +10 days forward, while monotonic elapsed is only +5 minutes -> MUST NOT expire!
        wallMillis += 10L * 24L * 60L * 60L * 1000L
        elapsedMillis += 5L * 60L * 1000L
        monotonicStore.purgeExpired()
        assertNotNull(monotonicStore.load(PendingSubmissionScopes.CASHIER_PAY_DEBT))

        // Device wall clock jumps backward -> MUST NOT expire!
        wallMillis -= 20L * 24L * 60L * 60L * 1000L
        monotonicStore.purgeExpired()
        assertNotNull(monotonicStore.load(PendingSubmissionScopes.CASHIER_PAY_DEBT))

        // Once monotonic elapsed exceeds 72h -> expires and is deleted on purgeExpired/load
        elapsedMillis += RoomPendingSubmissionStore.DEFAULT_TTL_MILLIS + 1L
        monotonicStore.purgeExpired()
        assertNull(monotonicStore.load(PendingSubmissionScopes.CASHIER_PAY_DEBT))
        assertNull(database.pendingSubmissionDao().get("kasir-1", PendingSubmissionScopes.CASHIER_PAY_DEBT))
    }

    @Test
    fun uncertainCheckoutAndReversal_areNeverPurged_whileOtherScopesStillExpire() = runTest {
        fun record(scope: String) = PendingSubmissionRecord(
            scope = scope,
            idempotencyKey = "k-$scope",
            intentJson = """{"fp":"v1"}""",
            status = PendingSubmissionStatus.AMBIGUOUS,
            createdAt = nowMillis,
            updatedAt = nowMillis,
        )
        val order = PendingSubmissionScopes.checkoutOrder("order-a")
        val void = PendingSubmissionScopes.CASHIER_VOID_PREFIX + "tx-1"
        val refund = PendingSubmissionScopes.CASHIER_REFUND_PREFIX + "tx-2"
        listOf(PendingSubmissionScopes.CHECKOUT, order, void, refund, PendingSubmissionScopes.CASHIER_PAY_DEBT).forEach { store.save(record(it)) }

        nowMillis += 10 * RoomPendingSubmissionStore.DEFAULT_TTL_MILLIS
        store.purgeExpired()

        assertEquals("k-${PendingSubmissionScopes.CHECKOUT}", store.load(PendingSubmissionScopes.CHECKOUT)?.idempotencyKey)
        listOf(order, void, refund).forEach { assertEquals("k-$it", store.load(it)?.idempotencyKey) }
        assertNull(store.load(PendingSubmissionScopes.CASHIER_PAY_DEBT))
    }

    @Test
    fun uncertainDebtPayment_survivesPastTheTtl_includingOnesLeftByTheReleasedVersion() = runTest {
        val scopes = listOf("receivable-pay:cust-1:batch", "supplier-pay:supplier:sup-1:batch")
        (scopes + "supplier-pay:p-1").forEach {
            store.save(
                PendingSubmissionRecord(
                    scope = it, idempotencyKey = "k-$it", intentJson = """{"amount":400}""",
                    status = PendingSubmissionStatus.IN_FLIGHT, createdAt = nowMillis, updatedAt = nowMillis,
                )
            )
        }
        nowMillis += 10 * RoomPendingSubmissionStore.DEFAULT_TTL_MILLIS
        store.purgeExpired()
        scopes.forEach { assertEquals("k-$it", store.load(it)?.idempotencyKey) }
        assertNull(store.load("supplier-pay:p-1"))
    }
}
