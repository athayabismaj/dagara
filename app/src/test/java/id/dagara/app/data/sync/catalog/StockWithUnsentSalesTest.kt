package id.dagara.app.data.sync.catalog

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.checkout.LocalCheckoutCommand
import id.dagara.app.data.local.checkout.LocalCheckoutItemCommand
import id.dagara.app.data.local.checkout.LocalCheckoutResult
import id.dagara.app.data.local.checkout.LocalCheckoutService
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.stock.UnsentStockReader
import id.dagara.app.data.remote.v1.CatalogV1Api
import id.dagara.app.data.remote.v1.InventoryV1Api
import id.dagara.app.data.remote.v1.SettingsV1Api
import id.dagara.app.data.remote.v1.SyncV1Api
import id.dagara.app.data.repository.PosCatalogQuery
import id.dagara.app.data.repository.PosCatalogRepository
import id.dagara.app.data.repository.v1.V1InventoryRepository
import id.dagara.app.data.sync.v1.V1SyncEngine
import id.dagara.app.data.repository.RepositoryResult
import java.math.BigDecimal
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/** Angka stok dari server tidak menimpa penjualan offline yang belum terkirim, dan tidak memotongnya dua kali. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class StockWithUnsentSalesTest {
    private lateinit var database: TbTerminalDatabase
    private lateinit var web: MockWebServer
    private lateinit var catalog: CatalogSyncRepository
    private lateinit var engine: V1SyncEngine
    private lateinit var checkout: LocalCheckoutService
    private lateinit var inventory: V1InventoryRepository
    private val server = FakeShop()

    /** Server dengan satu produk; hanya mengirim stok yang berubah sejak `updatedSince`, seperti server sebenarnya. */
    private class FakeShop {
        var now: Instant = Instant.parse("2026-12-26T03:00:00Z")
        var stock = 10
        var stockChangedAt: Instant = now.minusSeconds(86_400)
        val recorded = mutableSetOf<String>()
        var reviewStatus: String? = null
        var dropsNextAnswer = false
        var duringStockRequest: (() -> Unit)? = null

        fun sellElsewhere(quantity: Int) = change(-quantity)

        private fun change(by: Int) {
            stock += by
            stockChangedAt = now
        }

        fun answer(request: RecordedRequest): MockResponse {
            val path = request.requestUrl!!.encodedPath
            return when {
                path.endsWith("/sync/checkouts") -> receiveSale(request.body.readUtf8())
                path.endsWith("/sync/reviews") -> json(
                    """[{"id":"rev-1","kind":"CHECKOUT","clientGeneratedId":"${recorded.firstOrNull()}","status":"$reviewStatus"}]""",
                )
                path.endsWith("/inventory/stock") -> stockPage(request.requestUrl!!.queryParameter("updatedSince"))
                path.endsWith("/settings") -> json("""{"tenantId":"t-1","outlet":{"id":"o-1","code":"OUT-1","name":"Toko"}}""")
                else -> json("[]")
            }
        }

        private fun receiveSale(body: String): MockResponse {
            val id = Regex("\"clientGeneratedId\":\"([^\"]+)\"").find(body)!!.groupValues[1]
            val isNew = recorded.add(id)
            if (reviewStatus != null) return json("""{"syncStatus":"IN_REVIEW","reviewId":"rev-1","reasonCode":"OFFLINE_INSUFFICIENT_STOCK"}""", 202)
            if (isNew) change(-3)
            if (dropsNextAnswer) {
                dropsNextAnswer = false
                return MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST)
            }
            return json("""{"syncStatus":"${if (isNew) "CREATED" else "DUPLICATE"}","serverId":"srv-$id"}""", if (isNew) 201 else 200)
        }

        private fun stockPage(updatedSince: String?): MockResponse {
            val isIncluded = updatedSince == null || stockChangedAt >= Instant.parse(updatedSince)
            val row = """{"outletId":"o-1","productId":"$PRODUCT","sku":"S-1","productName":"Semen","baseUnitId":"u-1",
                "baseUnitName":"sak","priceRetail":64000,"isActive":true,"quantity":"$stock.00","updatedAt":"$stockChangedAt"}"""
            duringStockRequest?.invoke()
            return json(if (isIncluded) "[$row]" else "[]")
        }

        private fun json(data: String, status: Int = 200) = MockResponse().setResponseCode(status)
            .setHeader("Content-Type", "application/json")
            .setBody("""{"data":$data,"meta":{"page":1,"limit":100,"total":1,"totalPages":1,"serverTime":"$now"}}""")
    }

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), TbTerminalDatabase::class.java)
            .allowMainThreadQueries().build()
        web = MockWebServer().apply {
            dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest) = server.answer(request)
            }
            start()
        }
        val retrofit = Retrofit.Builder().baseUrl(web.url("/"))
            // Tanpa pengulangan otomatis, jawaban yang hilang benar-benar tidak sampai ke antrean.
            .client(OkHttpClient.Builder().retryOnConnectionFailure(false).build())
            .addConverterFactory(Json { ignoreUnknownKeys = true; explicitNulls = false }.asConverterFactory("application/json".toMediaType()))
            .build()
        val clock = { server.now.toEpochMilli() }
        catalog = CatalogSyncRepository(
            database = database,
            catalogApiProvider = { retrofit.create(CatalogV1Api::class.java) },
            settingsApiProvider = { retrofit.create(SettingsV1Api::class.java) },
            localAppSettingsDataSource = LocalAppSettingsDataSource(database.appSettingDao()),
            clockMillis = clock,
        )
        engine = V1SyncEngine(database, { retrofit.create(SyncV1Api::class.java) }, deviceId = "android-1", clockMillis = clock)
        checkout = LocalCheckoutService(database, deviceId = "android-1", clockMillis = clock)
        inventory = V1InventoryRepository(
            inventoryApiProvider = { retrofit.create(InventoryV1Api::class.java) },
            productDao = database.productDao(),
            unsentStock = UnsentStockReader({ database.transactionItemDao() }),
        )
        runBlocking { refresh() }
    }

    @After
    fun tearDown() {
        web.shutdown()
        database.close()
    }

    private suspend fun refresh() {
        catalog.syncStockOnly() as DeltaSyncOutcome.Synced
    }

    /** Sama dengan yang tampil di kartu produk Kasir. */
    private suspend fun shown(): BigDecimal = PosCatalogRepository(database.productDao(), database.appSettingDao(), { error("unused") })
        .observe(PosCatalogQuery(), limit = 10).first().products.single().quantity

    private suspend fun assertShown(expected: Int) = assertEquals(0, BigDecimal(expected).compareTo(shown()))

    private fun later(minutes: Long) {
        server.now = server.now.plusSeconds(minutes * 60)
    }

    private suspend fun sellThreeOffline() {
        val product = database.productDao().getByServerId(PRODUCT)!!
        val result = checkout.saveCheckout(
            LocalCheckoutCommand(
                cashierUserId = CASHIER,
                cashSessionServerId = "shift-1",
                paymentMethod = "tunai",
                subtotal = BigDecimal("192000"),
                total = BigDecimal("192000"),
                paidAmount = BigDecimal("192000"),
                items = listOf(
                    LocalCheckoutItemCommand(
                        productLocalId = product.localId,
                        productServerId = PRODUCT,
                        productNameSnapshot = "Semen",
                        quantity = BigDecimal(3),
                        priceAtTransaction = BigDecimal("64000"),
                        subtotal = BigDecimal("192000"),
                    ),
                ),
            ),
        )
        check(result is LocalCheckoutResult.Success) { result }
    }

    @Test
    fun `ten minus three sold offline stays seven until sent, and is not cut twice`() = runBlocking {
        assertShown(10)
        sellThreeOffline()
        assertShown(7)

        server.sellElsewhere(0)
        refresh()
        assertShown(7)

        later(minutes = 30)
        assertEquals(1, engine.runOnce(CASHIER).synced)
        assertEquals(7, server.stock)
        assertShown(7)
        refresh()
        assertShown(7)
        later(minutes = 30)
        refresh()
        assertShown(7)
    }

    @Test
    fun `sales on another device still come through while ours is waiting`() = runBlocking {
        sellThreeOffline()
        later(minutes = 10)
        server.sellElsewhere(1)
        refresh()
        assertShown(6)
        engine.runOnce(CASHIER)
        refresh()
        assertShown(6)
    }

    @Test
    fun `a sale the server recorded without answering is not cut twice`() = runBlocking {
        sellThreeOffline()
        later(minutes = 10)
        server.dropsNextAnswer = true
        assertEquals(0, engine.runOnce(CASHIER).synced)
        assertEquals(7, server.stock)
        refresh()
        assertShown(7)

        // Jeda panjang: perubahan stoknya sudah jauh lebih lama daripada sinkron stok terakhir.
        later(minutes = 120)
        refresh()
        assertShown(7)
        assertEquals(1, engine.runOnce(CASHIER).synced)
        refresh()
        assertShown(7)
        server.sellElsewhere(2)
        refresh()
        assertShown(5)
    }

    @Test
    fun `a change skipped while the answer was uncertain is fetched later`() = runBlocking {
        sellThreeOffline()
        later(minutes = 10)
        server.dropsNextAnswer = true
        assertEquals(0, engine.runOnce(CASHIER).synced)
        server.sellElsewhere(4)
        refresh()
        later(minutes = 120)
        refresh()
        engine.runOnce(CASHIER)
        refresh()
        assertShown(3)
    }

    @Test
    fun `a sale that finishes sending during the stock request does not bring the old number back`() = runBlocking {
        sellThreeOffline()
        server.sellElsewhere(0)
        server.duringStockRequest = {
            server.duringStockRequest = null
            runBlocking { engine.runOnce(CASHIER) }
        }
        refresh()
        assertShown(7)
        refresh()
        assertShown(7)
    }

    @Test
    fun `goods come back when the owner decides not to record the sale`() = runBlocking {
        sellThreeOffline()
        server.reviewStatus = "PENDING"
        assertEquals(1, engine.runOnce(CASHIER).inReview)
        refresh()
        assertShown(7)
        server.reviewStatus = "DISMISSED"
        later(minutes = 600)
        engine.refreshReviews(CASHIER).getOrThrow()
        refresh()
        assertShown(10)
    }

    @Test
    fun `stock read directly from the server is reduced the same way`() = runBlocking {
        sellThreeOffline()
        assertEquals(0, BigDecimal(7).compareTo((inventory.getProductStocks(1, 24, null) as RepositoryResult.Success).data.data.single().quantity))
        assertShown(7)
    }

    private companion object {
        const val PRODUCT = "11111111-1111-1111-1111-111111111111"
        const val CASHIER = "kasir-1"
    }
}
