package id.dagara.app.data.repository.v1

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.CatalogDiscount
import id.dagara.app.data.model.Customer
import id.dagara.app.data.model.CustomerPage
import id.dagara.app.data.model.OpeningStock
import id.dagara.app.data.model.PricingTier
import id.dagara.app.data.model.ProductContent
import id.dagara.app.data.model.ProductCostChange
import id.dagara.app.data.model.ProductPricing
import id.dagara.app.data.model.ProductPricingUpdate
import id.dagara.app.data.model.SecondaryUnit
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.remote.v1.InventoryV1Api
import id.dagara.app.data.remote.v1.ProductPricingBody
import id.dagara.app.data.remote.v1.ProductWriteBody
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.data.repository.OpeningStockResult
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.checkout.CheckoutViewModel
import id.dagara.app.ui.checkout.updateCartQuantity
import java.lang.reflect.Proxy
import java.math.BigDecimal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/** Isi JSON yang benar-benar dikirim, dan apa yang dilihat kasir sesudahnya. Jawaban disalin dari server asli. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V1ProductWriteRepositoryTest {
    private val server = MockWebServer()
    private lateinit var db: TbTerminalDatabase
    private lateinit var api: InventoryV1Api
    private lateinit var repository: V1ProductWriteRepository

    private val semen = ProductContent(
        name = "Semen Uji 50kg",
        sku = "SMN-9",
        categoryId = "c-1",
        baseUnitId = "u-1",
        priceRetail = 60_000,
        priceContractor = 55_000,
        discount = CatalogDiscount("PERCENTAGE", BigDecimal("5.00")),
        minStock = BigDecimal("5.00"),
        secondaryUnit = SecondaryUnit("u-2", BigDecimal("40.0000")),
    )
    private val stock = OpeningStock("p-1", "2026-12-24", BigDecimal("12.50"), 47_000, "Stok awal", userId = "user-1")

    @Before
    fun setUp() {
        server.start()
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(),
            TbTerminalDatabase::class.java,
        ).allowMainThreadQueries().build()
        val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
        api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(InventoryV1Api::class.java)
        repository = V1ProductWriteRepository({ api }, db.productDao(), { 1_000L })
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        db.close()
        server.shutdown()
    }

    @Test
    fun `create sends every field and the initial cost once`() {
        assertEquals(
            """{"idempotencyKey":"$KEY","name":"Semen Uji 50kg","sku":"SMN-9","categoryId":"c-1","baseUnitId":"u-1",""" +
                """"priceRetail":60000,"priceContractor":55000,"catalogDiscountType":"PERCENTAGE","catalogDiscountValue":"5",""" +
                """"minStock":"5","secondaryUnitId":"u-2","secondaryUnitFactor":"40","initialUnitCost":47000}""",
            sentCreate(ProductWriteBody.create(semen, 47_000)),
        )
    }

    @Test
    fun `create without optional values leaves out sku and cost and sends explicit nulls`() {
        val plain = semen.copy(sku = "", priceContractor = null, discount = null, minStock = BigDecimal.ZERO, secondaryUnit = null)
        assertEquals(
            """{"idempotencyKey":"$KEY","name":"Semen Uji 50kg","categoryId":"c-1","baseUnitId":"u-1",""" +
                """"priceRetail":60000,"priceContractor":0,"catalogDiscountType":null,"catalogDiscountValue":null,""" +
                """"minStock":"0","secondaryUnitId":null,"secondaryUnitFactor":null}""",
            sentCreate(ProductWriteBody.create(plain, 0)),
        )
    }

    @Test
    fun `update always sends the values that already exist, and the cost only when it changed`() = runBlocking {
        val renamed = ProductWriteBody.update(semen.copy(name = "Semen Baru"), UPDATED_AT, cost = null)
        val common = """"expectedUpdatedAt":"$UPDATED_AT","name":"Semen Baru","sku":"SMN-9","categoryId":"c-1",""" +
            """"baseUnitId":"u-1","priceRetail":60000,"priceContractor":55000,"catalogDiscountType":"PERCENTAGE",""" +
            """"catalogDiscountValue":"5","minStock":"5","secondaryUnitId":"u-2","secondaryUnitFactor":"40""""
        assertEquals("{$common}", renamed.toString())

        val withCost = ProductWriteBody.update(
            semen.copy(name = "Semen Baru"),
            UPDATED_AT,
            ProductCostChange(48_000, 47_000, "Nota salah ketik"),
        )
        server.enqueue(MockResponse().setBody("""{"data":${product()}}"""))
        val saved = repository.update("p-1", withCost, KEY) as RepositoryResult.Success
        val request = server.takeRequest()
        assertEquals("PUT /api/v1/inventory/products/p-1", "${request.method} ${request.path}")
        assertEquals(
            """{"idempotencyKey":"$KEY",$common,"cost":{"newUnitCost":48000,"expectedUnitCost":47000,"notes":"Nota salah ketik"}}""",
            request.body.readUtf8(),
        )
        assertEquals(UPDATED_AT, saved.data.updatedAt)
    }

    @Test
    fun `opening stock is written to the device with its time rounded to the second`() = runBlocking {
        create()
        server.enqueue(MockResponse().setResponseCode(201).setBody("""{"data":${opening()}}"""))
        assertEquals(OpeningStockResult.Saved, repository.saveOpeningStock(stock))
        val request = server.takeRequest()
        assertEquals("POST /api/v1/inventory/stock/opening-balance", "${request.method} ${request.path}")
        assertEquals(
            """{"productId":"p-1","date":"2026-12-24","quantity":"12.5","unitCost":47000,"note":"Stok awal"}""",
            request.body.readUtf8(),
        )
        val local = db.productDao().getByServerId("p-1")!!
        assertEquals("12.50", local.stock.toBigDecimal().toPlainString())
        assertEquals("2026-12-24T02:35:04Z", local.stockUpdatedAt)
    }

    @Test
    fun `resending after a lost reply recognises our own opening stock`() = runBlocking {
        create()
        assertEquals(OpeningStockResult.Saved, resend(opening(createdByName = "Budi")))
        val check = server.takeRequest().path!!
        assertTrue(check, "productId=p-1" in check && "type=OPENING_BALANCE" in check)
        assertEquals("12.50", db.productDao().getByServerId("p-1")!!.stock.toBigDecimal().toPlainString())
    }

    @Test
    fun `an opening stock recorded by someone else or with other values is not called ours`() = runBlocking {
        create()
        val cases = listOf(
            opening(user = "user-2", createdByName = "Sari") to OpeningStockResult.TakenByOther(BigDecimal("12.50"), "Sari"),
            opening(quantity = "20.00") to OpeningStockResult.TakenByOther(BigDecimal("20.00"), null),
            opening(cost = 1_000) to OpeningStockResult.TakenByOther(BigDecimal("12.50"), null),
            opening(date = "2026-12-23") to OpeningStockResult.TakenByOther(BigDecimal("12.50"), null),
            opening(note = "Impor") to OpeningStockResult.TakenByOther(BigDecimal("12.50"), null),
        )
        cases.forEach { (row, expected) ->
            assertEquals(expected, resend(row))
            server.takeRequest()
        }
        assertEquals("0.00", db.productDao().getByServerId("p-1")!!.stock.toBigDecimal().toPlainString())
    }

    @Test
    fun `an unreadable record stays unverified and moved stock reports the current amount`() = runBlocking {
        server.enqueue(error(409, "OPENING_BALANCE_EXISTS"))
        server.enqueue(MockResponse().setResponseCode(503))
        assertEquals(OpeningStockResult.Unverified, repository.saveOpeningStock(stock))

        server.enqueue(error(422, "OPENING_BALANCE_NOT_ALLOWED", """{"movementCount":1,"currentStock":"4.00"}"""))
        assertEquals(OpeningStockResult.StockMoved(BigDecimal("4.00")), repository.saveOpeningStock(stock))
    }

    @Test
    fun `a newer stock already synced is not overwritten`() = runBlocking {
        create()
        val dao = db.productDao()
        dao.upsert(dao.getByServerId("p-1")!!.copy(stockUpdatedAt = "2026-12-24T03:00:00Z"))
        resend(opening())
        assertEquals("2026-12-24T03:00:00Z", dao.getByServerId("p-1")!!.stockUpdatedAt)
        assertEquals("0.00", dao.getByServerId("p-1")!!.stock.toBigDecimal().toPlainString())
    }

    @Test
    fun `photo is uploaded as file and removed locally after delete`() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"data":${product(photo = "\"/media/p-1.jpg\"")}}"""))
        val saved = repository.uploadPhoto("p-1", byteArrayOf(1, 2, 3)) as RepositoryResult.Success
        val body = server.takeRequest().body.readUtf8()
        assertTrue("name=\"file\"" in body && "image/jpeg" in body)
        assertEquals("/media/p-1.jpg", saved.data.photoUrl)
        assertNotNull(db.productDao().getByServerId("p-1")!!.photoUrl)

        server.enqueue(MockResponse().setResponseCode(204))
        assertTrue(repository.deletePhoto("p-1") is RepositoryResult.Success)
        assertNull(db.productDao().getByServerId("p-1")!!.photoUrl)
    }

    @Test
    fun `reply without data is not treated as saved`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(201).setBody("{}"))
        val error = repository.create(ProductWriteBody.create(semen, 0), KEY) as RepositoryResult.Error
        assertEquals(ApiErrorCodes.INVALID_RESPONSE, error.code)
    }

    /** Tambahan 3: tanpa sinkron apa pun, produk baru bisa dicari dan dijual dengan harga, grosir, dan stok yang benar. */
    @Test
    fun `cashier can find and sell the new product with its price, tier, and stock`() {
        create()
        val pricing = ProductPricing(60_000, null, null, listOf(PricingTier(BigDecimal.TEN, 57_000)))
        runBlocking {
            server.enqueue(MockResponse().setBody("""{"data":${product(tiers = TIERS)}}"""))
            V1ProductPricingRepository({ api }, db.productDao(), { 1_000L })
                .savePricing("p-1", ProductPricingBody.content(ProductPricingUpdate(UPDATED_AT, pricing, null)), KEY)
            server.enqueue(MockResponse().setResponseCode(201).setBody("""{"data":${opening()}}"""))
            repository.saveOpeningStock(stock)
        }
        listOf(true, false).forEach { online ->
            assertEquals("online=$online", listOf("12.5", "60000", "570000"), sellTen(online))
        }
    }

    /** Stok yang terlihat, total 1 buah, dan total 10 buah setelah produk dicari di layar kasir. */
    private fun sellTen(online: Boolean): List<String> = runBlocking {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = if (online) {
                MockResponse().setBody(
                    """{"data":[{"productId":"p-1","productName":"Semen Uji 50kg","sku":"SMN-9","categoryName":"Semen",
                       "outletId":"o-1","quantity":"12.50","baseUnitId":"u-1","baseUnitName":"Sak","minStock":"5.00",
                       "priceRetail":60000,"priceContractor":0,"isActive":true,"version":2}],
                       "meta":{"page":1,"limit":20,"total":1,"totalPages":1}}""",
                )
            } else {
                MockResponse().setResponseCode(503)
            }
        }
        Dispatchers.setMain(Dispatchers.Unconfined)
        val viewModel = CheckoutViewModel(
            checkoutRepository = stub(),
            inventoryRepository = V1InventoryRepository(inventoryApiProvider = { api }, productDao = db.productDao()),
            customerRepository = stub<CustomerRepository> { name ->
                when (name) {
                    "getCustomers" -> RepositoryResult.Success(CustomerPage(emptyList(), 0L, 1, 20, 1))
                    "getUnsentCustomers" -> emptyList<Customer>()
                    else -> null
                }
            },
            cashReconciliationRepository = stub<CashReconciliationRepository> { name ->
                if (name == "getActiveSession") RepositoryResult.Success<CashSession?>(null) else null
            },
        )
        viewModel.onSearchChanged("Semen Uji")
        val product = withTimeout(10_000) {
            viewModel.uiState.first { state -> state.products.any { it.productId == "p-1" } }
        }.products.single()
        viewModel.addProduct(product)
        val single = viewModel.uiState.value.finalTotal
        viewModel.updateCartQuantity(viewModel.uiState.value.cartItems.single().cartItemId, 10)
        listOf(product.stockQty, single, viewModel.uiState.value.finalTotal).map { it.stripTrailingZeros().toPlainString() }
    }

    private fun sentCreate(content: JsonObject): String {
        create(content)
        return lastBody
    }

    private var lastBody = ""

    private fun create(content: JsonObject = ProductWriteBody.create(semen, 47_000)) = runBlocking {
        server.enqueue(MockResponse().setResponseCode(201).setBody("""{"data":${product()}}"""))
        val saved = repository.create(content, KEY) as RepositoryResult.Success
        assertEquals("p-1" to "SMN-9", saved.data.id to saved.data.sku)
        val request = server.takeRequest()
        assertEquals("POST /api/v1/inventory/products", "${request.method} ${request.path}")
        lastBody = request.body.readUtf8()
    }

    private suspend fun resend(recorded: String): OpeningStockResult {
        server.enqueue(error(409, "OPENING_BALANCE_EXISTS"))
        server.enqueue(MockResponse().setBody("""{"data":[$recorded],"meta":{"page":1,"limit":1,"total":1,"totalPages":1}}"""))
        return repository.saveOpeningStock(stock).also { server.takeRequest() }
    }

    private fun error(status: Int, code: String, details: String = "null") =
        MockResponse().setResponseCode(status).setBody("""{"error":{"code":"$code","message":"x","details":$details}}""")

    private fun opening(
        quantity: String = "12.50",
        cost: Long = 47_000,
        date: String = "2026-12-24",
        note: String = "Stok awal",
        user: String = "user-1",
        createdByName: String = "",
    ) = """{"id":"a-1","productId":"p-1","adjustmentType":"OPENING_BALANCE","qtyBefore":"0.00","qtyAfter":"$quantity",
        "unitCost":$cost,"occurredOn":"$date","notes":"$note","source":"MANUAL","createdAt":"2026-12-24T02:35:04.48615Z",
        "createdBy":"$user","createdByName":"$createdByName"}"""

    private fun product(tiers: String = "[]", photo: String = "null") = """
        {"id":"p-1","categoryId":"c-1","categoryName":"Semen","baseUnitId":"u-1","baseUnitName":"Sak",
         "baseUnitSymbol":"sak","sku":"SMN-9","name":"Semen Uji 50kg","priceRetail":60000,"priceContractor":0,
         "catalogDiscountType":null,"catalogDiscountValue":null,"minStock":"5.00","photoUrl":$photo,"isActive":true,
         "priceTiers":$tiers,"createdAt":"$UPDATED_AT","updatedAt":"$UPDATED_AT"}
    """.trimIndent()

    private inline fun <reified T : Any> stub(crossinline answer: (String) -> Any? = { null }): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ ->
            answer(method.name) ?: error("Tidak dipakai: ${method.name}")
        } as T

    private companion object {
        const val KEY = "produk-0001"
        const val UPDATED_AT = "2026-12-24T02:35:04.47266Z"
        const val TIERS = """[{"id":"t","minQty":"10.00","unitPrice":57000}]"""
    }
}
