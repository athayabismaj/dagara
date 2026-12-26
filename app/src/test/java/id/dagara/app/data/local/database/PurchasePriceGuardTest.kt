package id.dagara.app.data.local.database

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.entity.LocalProductEntity
import id.dagara.app.data.local.entity.PendingSubmissionEntity
import id.dagara.app.data.local.entity.SyncQueueEntity
import id.dagara.app.data.local.mapper.toLocalProductEntity
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncOperation
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.remote.v1.StockLevelCashierDto
import java.math.BigDecimal
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Harga beli pemilik tidak tertinggal di HP saat kasir masuk (T-10 di rencana kasir). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class PurchasePriceGuardTest {
    private lateinit var database: TbTerminalDatabase
    private lateinit var settings: LocalAppSettingsDataSource
    private lateinit var guard: PurchasePriceGuard

    private val semen = LocalProductEntity(
        localId = 1, serverId = "p1", clientGeneratedId = "p1", name = "Semen", sku = "SMN",
        priceRetail = ScaledDecimal2.ofWhole(70_000), priceBuy = ScaledDecimal2.ofWhole(61_500), stock = ScaledDecimal2.ofWhole(12),
        stockUpdatedAt = "2026-12-25T08:00:00Z", updatedAt = 5L, createdAt = 5L,
    )

    @Before fun setUp() = runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, TbTerminalDatabase::class.java).allowMainThreadQueries().build()
        settings = LocalAppSettingsDataSource(database.appSettingDao())
        guard = PurchasePriceGuard(database.productDao(), settings)
        database.productDao().upsert(semen)
        settings.setDeltaCursor("stock", "2026-12-25T08:00:00Z")
        settings.setDeltaCursor("products", "2026-12-25T08:00:00Z")
    }

    @After fun tearDown() = database.close()

    @Test fun `kasir masuk mengosongkan harga beli saja`() = runBlocking {
        guard.onSignedIn(canSeeCost = false)
        assertEquals(semen.copy(priceBuy = ScaledDecimal2.ZERO), database.productDao().getByServerId("p1"))
        assertEquals("2026-12-25T08:00:00Z", settings.getDeltaCursor("stock"))
    }

    @Test fun `kiriman pemilik yang belum terkirim tidak tersentuh`() = runBlocking {
        val statuses = listOf(SyncStatus.PENDING, SyncStatus.FAILED, SyncStatus.IN_REVIEW)
        statuses.forEachIndexed { index, status ->
            database.syncQueueDao().enqueue(
                SyncQueueEntity(
                    entityType = SyncEntityType.CUSTOMER, entityLocalId = index + 1L, operation = SyncOperation.CREATE,
                    payloadJson = """{"unitCost":61500}""", status = status, ownerUserId = "pemilik-1",
                )
            )
        }
        val pending = PendingSubmissionEntity("pemilik-1", "product:p1", "kunci-1", """{"unitCost":61500}""", null, "AMBIGUOUS", 1, 1L, 1L)
        database.pendingSubmissionDao().upsert(pending)
        val queued = queueRows()
        assertEquals(3, queued.size)

        guard.onSignedIn(canSeeCost = false)

        assertEquals(queued, queueRows())
        assertEquals(listOf(pending), database.pendingSubmissionDao().getAll())
    }

    @Test fun `pemilik yang masuk lagi mengambil semua harga beli dari server`() = runBlocking {
        guard.onSignedIn(canSeeCost = false)
        guard.onSignedIn(canSeeCost = true)
        assertNull("stok diambil penuh, bukan hanya yang berubah", settings.getDeltaCursor("stock"))
        assertEquals("2026-12-25T08:00:00Z", settings.getDeltaCursor("products"))

        val cleared = database.productDao().getByServerId("p1")!!
        database.productDao().upsert(stockRow(avgCost = 61_500).toLocalProductEntity(cleared, now = 9L, storesCost = true))
        assertEquals(ScaledDecimal2.ofWhole(61_500), database.productDao().getByServerId("p1")!!.priceBuy)

        settings.setDeltaCursor("stock", "2026-12-25T09:00:00Z")
        guard.onSignedIn(canSeeCost = true)
        assertEquals("sekali saja", "2026-12-25T09:00:00Z", settings.getDeltaCursor("stock"))
    }

    @Test fun `harga beli tidak ditulis saat kasir yang masuk walau server mengirimnya`() {
        assertEquals(ScaledDecimal2.ZERO, stockRow(avgCost = 61_500).toLocalProductEntity(null, now = 9L).priceBuy)
    }

    private fun stockRow(avgCost: Long?) = StockLevelCashierDto(
        productId = "p1", sku = "SMN", productName = "Semen", priceRetail = 70_000, quantity = BigDecimal("12"), avgCost = avgCost,
    )

    private fun queueRows(): List<String> = database.query("SELECT * FROM sync_queue ORDER BY id", null).use { cursor ->
        buildList { while (cursor.moveToNext()) add((0 until cursor.columnCount).joinToString("|") { cursor.getString(it).orEmpty() }) }
    }
}
