package id.dagara.app.data.local.isolation

import id.dagara.app.data.local.entity.PendingSubmissionEntity
import id.dagara.app.data.local.database.PendingSubmissionScopes
import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.auth.InMemoryOfflinePinVerifierStore
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.entity.CheckoutDraftEntity
import id.dagara.app.data.local.entity.LocalCashSessionEntity
import id.dagara.app.data.local.entity.LocalProductEntity
import id.dagara.app.data.local.entity.SyncQueueEntity
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncOperation
import id.dagara.app.data.local.model.SyncStatus
import java.io.File
import kotlin.io.path.createTempDirectory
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
class TenantLocalIsolationManagerTest {
    private lateinit var db: TbTerminalDatabase
    private lateinit var settings: LocalAppSettingsDataSource
    private lateinit var verifierStore: InMemoryOfflinePinVerifierStore
    private lateinit var cacheRoot: File
    private var workCancelledCount: Int = 0
    private var memoryCacheClearedCount: Int = 0
    private lateinit var manager: TenantLocalIsolationManager

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, TbTerminalDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        settings = LocalAppSettingsDataSource(db.appSettingDao())
        verifierStore = InMemoryOfflinePinVerifierStore(pbkdf2Iterations = 50)
        cacheRoot = createTempDirectory("isolation-cache-test").toFile()
        workCancelledCount = 0
        memoryCacheClearedCount = 0
        manager = TenantLocalIsolationManager(
            database = db,
            localAppSettingsDataSource = settings,
            offlinePinVerifierStore = verifierStore,
            cacheDirectoriesProvider = { listOf(cacheRoot) },
            filesDirProvider = { cacheRoot },
            cancelSyncWorkAction = { workCancelledCount++ },
            clearCoilMemoryCacheAction = { memoryCacheClearedCount++ },
        )
    }

    @After
    fun tearDown() {
        db.close()
        cacheRoot.deleteRecursively()
    }

    /** Keluar akun hanya mengingatkan pengirimnya; pindah usaha tetap menunggu kiriman siapa pun. */
    @Test
    fun uncertainPurchaseRemindsOnlyItsSenderButBlocksTenantSwitch() = runBlocking {
        settings.setActiveTenant("tenant-a", "toko-a", "Toko A")
        db.pendingSubmissionDao().upsert(
            PendingSubmissionEntity(
                ownerUserId = "pemilik",
                scope = PendingSubmissionScopes.purchaseCreate("tenant-a"),
                idempotencyKey = "k",
                intentJson = "{}",
                status = "AMBIGUOUS",
                createdAt = 1L,
                updatedAt = 1L,
            ),
        )
        assertEquals(1, manager.readBlockingSummary("pemilik").unsyncedDataCount)
        assertEquals(0, manager.readBlockingSummary("kasir-1").unsyncedDataCount)
        assertTrue(manager.prepareForTenant("tenant-b") is TenantIsolationResult.Blocked)
    }

    private suspend fun park(userId: String, heldCartsJson: String?) = db.checkoutDraftDao().upsert(
        CheckoutDraftEntity(ownerUserId = userId, activeCartJson = null, heldCartsJson = heldCartsJson, updatedAt = 1L),
    )

    /** Pesanan parkir hanya ada di HP ini, jadi pindah usaha tidak boleh menghapusnya diam-diam. */
    @Test
    fun parkedOrdersHoldTenantSwitch_andTheNoticeNamesTheCashierButNotTheContent() = runBlocking {
        settings.setActiveTenant("tenant-a", "toko-a", "Toko A")
        settings.userNames.remember("kasir-1", "Andi")
        settings.userNames.remember("kasir-2", "Siti")
        park("kasir-1", """{"carts":[{"id":"h1","note":"Pak Budi Rahasia","finalTotal":"987654"},{"id":"h2","items":[{"name":"Semen"}]}]}""")
        park("kasir-2", """{"carts":[{"id":"h3"}]}""")
        park("kasir-3", """{"carts":[]}""")

        val blocked = manager.prepareForTenant("tenant-b", "toko-b", "Toko B") as TenantIsolationResult.Blocked

        assertEquals(listOf(ParkedOrders("Andi", 2), ParkedOrders("Siti", 1)), blocked.parkedOrders)
        val message = blocked.toIndonesianMessage()
        assertEquals(
            "Usaha Toko A masih punya 3 transaksi diparkir (Andi 2, Siti 1) di HP ini. Pesanan itu hanya ada di HP ini. " +
                "Minta kasirnya masuk lagi ke usaha itu, lalu selesaikan atau hapus pesanannya.",
            message,
        )
        listOf("Budi", "987654", "Semen", "kasir-").forEach { assertFalse(message, message.contains(it)) }
        assertEquals("tenant-a", settings.getActiveTenantId())
        assertEquals(3, db.checkoutDraftDao().getAll().size)

        park("kasir-1", null)
        park("kasir-2", """{"carts":[]}""")
        assertEquals(TenantIsolationResult.ClearedAndAllowed, manager.prepareForTenant("tenant-b", "toko-b", "Toko B"))
        assertNull("nama akun usaha lama ikut terhapus", settings.userNames.nameOf("kasir-1"))
    }

    @Test
    fun unreadableParkedOrdersAlsoHoldTenantSwitch() = runBlocking {
        settings.setActiveTenant("tenant-a", "toko-a", "Toko A")
        park("kasir-9", "{rusak")
        val blocked = manager.prepareForTenant("tenant-b") as TenantIsolationResult.Blocked
        assertEquals(listOf(ParkedOrders(null, 1)), blocked.parkedOrders)
        assertTrue(blocked.toIndonesianMessage(), "1 transaksi diparkir (akun lain 1)" in blocked.toIndonesianMessage())
    }

    @Test
    fun parkedOrdersTogetherWithUnsentData_areBothMentioned() = runBlocking {
        settings.setActiveTenant("tenant-a", "toko-a", "Toko A")
        settings.userNames.remember("kasir-1", "Andi")
        park("kasir-1", """{"carts":[{"id":"h1"}]}""")
        db.cashSessionDao().upsert(
            LocalCashSessionEntity(tenantId = "tenant-a", clientGeneratedId = "cs-1", cashierUserId = "kasir-1", status = "OPEN"),
        )
        val blocked = manager.prepareForTenant("tenant-b") as TenantIsolationResult.Blocked
        assertTrue(blocked.toIndonesianMessage().startsWith("Usaha Toko A masih punya 1 shift belum ditutup dan 1 transaksi diparkir (Andi 1) di HP ini."))
        assertFalse(blocked.isOnlyParkedOrders)
    }

    /** Pesanan parkir tetap ada setelah keluar akun, jadi pengingat keluar tidak menyebutnya. */
    @Test
    fun parkedOrdersAreNotPartOfTheLogoutReminder() = runBlocking {
        park("kasir-1", """{"carts":[{"id":"h1"}]}""")
        assertEquals(0, manager.readBlockingSummary("kasir-1").unsyncedDataCount)
        assertTrue(manager.hasBlockingLocalData())
    }

    /** Status baru yang belum terkirim tidak boleh lolos dari hitungan ini: datanya ikut terhapus saat pindah usaha. */
    @Test
    fun lastSaleScreenIsNotUnsentDataAndNeverBlocksTenantSwitch() = runBlocking {
        settings.setActiveTenant("tenant-a", "toko-a", "Toko A")
        db.pendingSubmissionDao().upsert(
            PendingSubmissionEntity(
                ownerUserId = "kasir-1", scope = PendingSubmissionScopes.LAST_SALE, idempotencyKey = "order-1",
                intentJson = "TRX-1", status = "IN_FLIGHT", createdAt = 1L, updatedAt = 1L,
            ),
        )
        assertEquals(0, manager.readBlockingSummary("kasir-1").unsyncedDataCount)
        assertFalse(manager.prepareForTenant("tenant-b") is TenantIsolationResult.Blocked)
    }

    @Test
    fun everyUnsentStatusBlocksTenantSwitchAndKeepsTheData() = runBlocking {
        SyncStatus.entries.filter { it.isUnsent }.forEachIndexed { index, status ->
            db.clearAllTables()
            settings.setActiveTenant("tenant-a", "toko-a", "Toko A")
            db.syncQueueDao().enqueue(
                SyncQueueEntity(
                    tenantId = "tenant-a",
                    entityType = SyncEntityType.TRANSACTION,
                    entityLocalId = index + 1L,
                    operation = SyncOperation.CREATE,
                    payloadJson = "{}",
                    status = status,
                ),
            )
            val outcome = manager.prepareForTenant("tenant-b")
            assertTrue("$status", outcome is TenantIsolationResult.Blocked)
            assertEquals("$status", 1, (outcome as TenantIsolationResult.Blocked).totalBlockingSyncCount)
            assertEquals("$status", 1, db.syncQueueDao().countByStatus(status))
        }
    }

    @Test
    fun scenario1_sameTenantDifferentUserPreservesMasterDataAndSyncQueue() = runBlocking {
        settings.setActiveTenant("tenant-a", "toko-a", "Toko A")
        db.productDao().upsert(LocalProductEntity(clientGeneratedId = "p-1", name = "Semen Tiga Roda"))
        db.syncQueueDao().enqueue(
            SyncQueueEntity(
                tenantId = "tenant-a",
                entityType = SyncEntityType.TRANSACTION,
                entityLocalId = 1L,
                operation = SyncOperation.CREATE,
                payloadJson = "{}",
                status = SyncStatus.PENDING,
            )
        )
        File(cacheRoot, "image_cache/img.png").apply {
            parentFile?.mkdirs()
            writeText("img")
        }

        val outcome = manager.prepareForTenant("tenant-a", "toko-a", "Toko A")

        assertEquals(TenantIsolationResult.Allowed, outcome)
        assertEquals(1L, db.productDao().countCachedProducts(null))
        assertEquals(1, db.syncQueueDao().countByStatus(SyncStatus.PENDING))
        assertEquals(0, workCancelledCount)
        assertTrue(File(cacheRoot, "image_cache/img.png").exists())
    }

    @Test
    fun scenario2_differentTenantWithPendingInReviewOrOpenCashSessionIsBlocked() = runBlocking {
        settings.setActiveTenant("tenant-a", "toko-a", "Toko A")
        db.productDao().upsert(LocalProductEntity(clientGeneratedId = "p-1", name = "Pasir Lumajang"))
        db.syncQueueDao().enqueue(
            SyncQueueEntity(
                tenantId = "tenant-a",
                entityType = SyncEntityType.TRANSACTION,
                entityLocalId = 10L,
                operation = SyncOperation.CREATE,
                payloadJson = "{}",
                status = SyncStatus.IN_REVIEW,
                reviewId = "rev-1",
            )
        )
        db.cashSessionDao().upsert(
            LocalCashSessionEntity(
                tenantId = "tenant-a",
                clientGeneratedId = "cs-1",
                cashierUserId = "kasir-1",
                status = "OPEN",
            )
        )

        val blocked = manager.prepareForTenant("tenant-b", "toko-b", "Toko B")

        assertTrue(blocked is TenantIsolationResult.Blocked)
        blocked as TenantIsolationResult.Blocked
        assertEquals(1, blocked.inReviewSyncCount)
        assertEquals(1, blocked.openCashSessionsCount)
        assertEquals("tenant-a", settings.getActiveTenantId())
        assertEquals(1L, db.productDao().countCachedProducts(null))
        assertEquals(0, workCancelledCount)
    }

    @Test
    fun scenario3_differentTenantAndCleanClearsBusinessTablesCachesTerminalAndVerifiers() = runBlocking {
        settings.setActiveTenant("tenant-a", "toko-a", "Toko A")
        settings.setLastCashierTenantCode("toko-a")
        settings.setTerminalConfig("01", "Kasir Depan", 1000L)
        settings.setOfflinePinValidDays(14)
        db.productDao().upsert(LocalProductEntity(clientGeneratedId = "p-1", name = "Batu Bata"))
        db.syncQueueDao().enqueue(
            SyncQueueEntity(
                tenantId = "tenant-a",
                entityType = SyncEntityType.TRANSACTION,
                entityLocalId = 1L,
                operation = SyncOperation.CREATE,
                payloadJson = "{}",
                status = SyncStatus.SYNCED,
            )
        )
        verifierStore.saveVerifier("tenant-a:user-1", "123456", verifiedAtMillis = 1000L)
        File(cacheRoot, "image_cache/p1.webp").apply {
            parentFile?.mkdirs()
            writeText("cached")
        }
        File(cacheRoot, "temp/draft.pdf").apply {
            parentFile?.mkdirs()
            writeText("pdf")
        }

        val outcome = manager.prepareForTenant("tenant-b", "toko-b", "Toko B")

        assertEquals(TenantIsolationResult.ClearedAndAllowed, outcome)
        assertEquals("tenant-b", settings.getActiveTenantId())
        assertEquals("toko-b", settings.getActiveTenantCode())
        assertTrue(db.productDao().countCachedProducts(null) == 0L)
        assertEquals(0, db.syncQueueDao().countByStatus(SyncStatus.SYNCED))
        assertNull(settings.getTerminalCode())
        assertNull(verifierStore.readVerifier("tenant-a:user-1"))
        assertEquals("toko-a", settings.getLastCashierTenantCode())
        assertEquals(1, workCancelledCount)
        assertEquals(1, memoryCacheClearedCount)
        assertFalse(File(cacheRoot, "image_cache/p1.webp").exists())
        assertFalse(File(cacheRoot, "temp/draft.pdf").exists())
        assertNotNull(settings.getActiveTenantId())
    }
}
