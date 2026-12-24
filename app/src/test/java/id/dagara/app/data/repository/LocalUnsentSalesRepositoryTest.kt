package id.dagara.app.data.repository

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.entity.LocalTransactionEntity
import id.dagara.app.data.local.entity.LocalTransactionItemEntity
import id.dagara.app.data.local.entity.SyncQueueEntity
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncOperation
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.sync.v1.V1SyncEngine
import java.math.BigDecimal
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class LocalUnsentSalesRepositoryTest {
    private lateinit var database: TbTerminalDatabase
    private lateinit var repository: LocalUnsentSalesRepository
    private var codes = 0

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), TbTerminalDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = LocalUnsentSalesRepository({ database.transactionItemDao() }) { "pemilik" }
    }

    @After
    fun tearDown() = database.close()

    private suspend fun sale(
        status: SyncStatus,
        owner: String = "kasir-1",
        errorCode: String? = null,
        items: List<LocalTransactionItemEntity>,
    ) {
        val code = "TRX-${++codes}"
        val id = database.transactionDao().upsert(
            LocalTransactionEntity(clientGeneratedId = code, transactionCode = code, cashierUserId = owner, status = "LUNAS", syncStatus = status),
        )
        items.forEach { database.transactionItemDao().upsert(it.copy(transactionLocalId = id, syncStatus = status)) }
        database.syncQueueDao().enqueue(
            SyncQueueEntity(
                ownerUserId = owner, entityType = SyncEntityType.TRANSACTION, entityLocalId = id, operation = SyncOperation.CREATE,
                payloadJson = "{}", status = status, lastErrorCode = errorCode,
            ),
        )
    }

    private fun line(product: String, base: String? = null, factor: String? = null) = LocalTransactionItemEntity(
        transactionLocalId = 0, productServerId = product, productNameSnapshot = product,
        quantity = ScaledDecimal2.ofExact(BigDecimal(2)), baseQuantity = base?.let(::BigDecimal), conversionFactor = factor?.let(::BigDecimal),
    )

    private fun unsent(product: String = "p-1") = runBlocking { repository.getUnsentSales(product) }

    @Test
    fun `counts only sales of this product that the server does not know yet`() = runBlocking {
        sale(SyncStatus.PENDING, items = listOf(line("p-1"), line("p-2")))
        // Satuan kedua: 1 dus = 12.
        sale(SyncStatus.FAILED, items = listOf(line("p-1", factor = "12")))
        sale(SyncStatus.PENDING, items = listOf(line("p-1", base = "3.5")))
        sale(SyncStatus.SYNCED, items = listOf(line("p-1")))
        val sales = unsent()
        assertEquals(3, sales.saleCount)
        assertEquals(0, BigDecimal("29.5").compareTo(sales.quantity))
        assertTrue(unsent("p-3").isEmpty)
    }

    @Test
    fun `tells which sales this account can send`() = runBlocking {
        sale(SyncStatus.PENDING, owner = "pemilik", items = listOf(line("p-1")))
        sale(SyncStatus.PENDING, owner = "kasir-1", items = listOf(line("p-1")))
        sale(SyncStatus.IN_REVIEW, owner = "kasir-1", items = listOf(line("p-1")))
        val sales = unsent()
        assertEquals(listOf(3, 1, 1, 1), listOf(sales.saleCount, sales.otherAccountCount, sales.reviewCount, sales.sendableCount))
    }

    @Test
    fun `sales the owner rejected will never reduce the stock`() = runBlocking {
        sale(SyncStatus.FAILED, errorCode = V1SyncEngine.REVIEW_DISMISSED_CODE, items = listOf(line("p-1")))
        assertTrue(unsent().isEmpty)
    }

    @Test
    fun `one product on two lines is one sale`() = runBlocking {
        sale(SyncStatus.PENDING, items = listOf(line("p-1"), line("p-1")))
        val sales = unsent()
        assertEquals(1, sales.saleCount)
        assertEquals(0, BigDecimal(4).compareTo(sales.quantity))
    }
}
