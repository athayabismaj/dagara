package id.dagara.app.data.repository.v1

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.costing.ProductMargin
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.CatalogDiscount
import id.dagara.app.data.model.Customer
import id.dagara.app.data.model.CustomerPage
import id.dagara.app.data.model.PricingTier
import id.dagara.app.data.model.ProductCostChange
import id.dagara.app.data.model.ProductPricing
import id.dagara.app.data.model.ProductPricingUpdate
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.remote.v1.InventoryV1Api
import id.dagara.app.data.remote.v1.ProductPricingBody
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.CheckoutRepository
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.domain.pricing.PricingSettings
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
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/** Isi JSON yang benar-benar dikirim, dan harga yang dipakai kasir sesudahnya. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V1ProductPricingRepositoryTest {
    private val server = MockWebServer()
    private lateinit var db: TbTerminalDatabase
    private lateinit var api: InventoryV1Api
    private lateinit var repository: V1ProductPricingRepository

    private val tiers = listOf(PricingTier(BigDecimal("100"), 9_000), PricingTier(BigDecimal("500.00"), 8_600))
    private val current = ProductPricing(
        retail = 9_500,
        contractor = 9_000,
        discount = CatalogDiscount("PERCENTAGE", BigDecimal("5.00")),
        tiers = tiers,
    )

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
        repository = V1ProductPricingRepository({ api }, db.productDao(), { 1_000L })
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        db.close()
        server.shutdown()
    }

    private fun content(pricing: ProductPricing, cost: ProductCostChange? = null) =
        ProductPricingBody.content(ProductPricingUpdate(UPDATED_AT, pricing, cost))

    private fun sentBody(pricing: ProductPricing, cost: ProductCostChange? = null): String = runBlocking {
        server.enqueue(MockResponse().setBody("""{"data":${product()}}"""))
        repository.savePricing("p-1", content(pricing, cost), KEY)
        val request = server.takeRequest()
        assertEquals("PUT", request.method)
        assertEquals("/inventory/products/p-1/pricing", request.path!!.substringAfter("/api/v1"))
        request.body.readUtf8()
    }

    @Test
    fun `removing the discount sends null type and value and keeps the rest`() {
        assertEquals(
            """{"idempotencyKey":"$KEY","expectedUpdatedAt":"$UPDATED_AT","priceRetail":9500,"priceContractor":9000,""" +
                """"catalogDiscountType":null,"catalogDiscountValue":null,""" +
                """"priceTiers":[{"minQty":"100","unitPrice":9000},{"minQty":"500","unitPrice":8600}]}""",
            sentBody(current.copy(discount = null)),
        )
    }

    @Test
    fun `removing every tier sends an empty list`() {
        assertEquals(
            """{"idempotencyKey":"$KEY","expectedUpdatedAt":"$UPDATED_AT","priceRetail":9500,"priceContractor":9000,""" +
                """"catalogDiscountType":"PERCENTAGE","catalogDiscountValue":"5","priceTiers":[]}""",
            sentBody(current.copy(tiers = emptyList())),
        )
    }

    @Test
    fun `changed cost sends expected value and reason`() {
        assertEquals(
            """{"idempotencyKey":"$KEY","expectedUpdatedAt":"$UPDATED_AT","priceRetail":9500,"priceContractor":null,""" +
                """"catalogDiscountType":"FIXED_AMOUNT","catalogDiscountValue":"500","priceTiers":[],""" +
                """"cost":{"newUnitCost":7600,"expectedUnitCost":7400,"notes":"Nota supplier salah ketik"}}""",
            sentBody(
                ProductPricing(9_500, null, CatalogDiscount("FIXED_AMOUNT", BigDecimal("500")), emptyList()),
                ProductCostChange(7_600, 7_400, "Nota supplier salah ketik"),
            ),
        )
    }

    @Test
    fun `unchanged cost is not sent`() {
        assertTrue("\"cost\"" !in sentBody(current))
    }

    @Test
    fun `server rule error keeps its code and details`() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(422).setBody(
                """{"error":{"code":"PRICE_RULE_INVALID","message":"x",
                   "details":{"field":"priceTiers","tierIndex":1,"rule":"TIER_PRICE_NOT_DESCENDING"}}}""",
            ),
        )
        val error = repository.savePricing("p-1", content(current), KEY) as RepositoryResult.Error
        assertEquals(ApiErrorCodes.PRICE_RULE_INVALID, error.code)
        assertTrue(error.details.toString().contains("TIER_PRICE_NOT_DESCENDING"))
        assertNull(db.productDao().getByServerId("p-1"))
    }

    @Test
    fun `reply without data is not treated as saved`() = runBlocking {
        server.enqueue(MockResponse().setBody("{}"))
        val error = repository.savePricing("p-1", content(current), KEY) as RepositoryResult.Error
        assertEquals(ApiErrorCodes.INVALID_RESPONSE, error.code)
    }

    @Test
    fun `margin shown while typing equals the margin returned by the server`() = runBlocking {
        server.enqueue(
            MockResponse().setBody(
                """{"data":${product(discount = """"PERCENTAGE","catalogDiscountValue":"5.00"""", extra = """,
                   "effective":{"retail":{"price":9025,"netPrice":9025,"marginPct":"18.01","lowMargin":false},
                                "contractor":null,"tiers":[]}""")}}""",
            ),
        )
        val saved = (repository.savePricing("p-1", content(current), KEY) as RepositoryResult.Success).data
        val typed = ProductMargin.of(BigDecimal(9_500), "PERCENTAGE", BigDecimal(5), BigDecimal(7_400), PricingSettings())
        assertEquals(saved.retail!!.marginPct, typed.serverPercent)
        assertEquals(saved.retail!!.price, typed.effectivePrice)
    }

    @Test
    fun `cashier uses the new price, tier, and discount, then no discount after it is removed`() {
        // Harga lama tersimpan di perangkat.
        save(product(retail = 9_000, tiers = """[{"id":"t","minQty":"100.00","unitPrice":8800}]"""))
        // Harga, diskon, dan grosir baru.
        save(
            product(
                retail = 9_500,
                discount = """"PERCENTAGE","catalogDiscountValue":"5.00"""",
                tiers = """[{"id":"t2","minQty":"50.00","unitPrice":9000}]""",
            ),
        )
        listOf(true, false).forEach { online ->
            assertEquals("online=$online", listOf("9025", "427500"), cashierTotals(online, retail = 9_500, quantity = 50))
        }

        // Diskon baru saja dihapus, grosir dihapus juga.
        save(product(retail = 9_500))
        listOf(true, false).forEach { online ->
            assertEquals("online=$online", listOf("9500", "475000"), cashierTotals(online, retail = 9_500, quantity = 50))
        }
    }

    private fun save(serverProduct: String) = runBlocking {
        server.enqueue(MockResponse().setBody("""{"data":$serverProduct}"""))
        assertTrue(repository.savePricing("p-1", content(current), KEY) is RepositoryResult.Success)
    }

    /** Total satu buah dan [quantity] buah di layar kasir yang sebenarnya. */
    private fun cashierTotals(online: Boolean, retail: Long, quantity: Int): List<String> = runBlocking {
        val original = server.dispatcher
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = if (online) {
                MockResponse().setBody(
                    """{"data":[{"productId":"p-1","productName":"Bata Ringan","sku":"PSR-005","categoryName":"Pasir",
                       "outletId":"o-1","quantity":"1883.00","baseUnitId":"u-1","baseUnitName":"pcs","minStock":"10.00",
                       "priceRetail":$retail,"priceContractor":0,"isActive":true,"version":1}],
                       "meta":{"page":1,"limit":20,"total":1,"totalPages":1}}""",
                )
            } else {
                MockResponse().setResponseCode(503)
            }
        }
        try {
            Dispatchers.setMain(Dispatchers.Unconfined)
            val viewModel = cashier()
            val product = withTimeout(10_000) {
                viewModel.uiState.first { state -> state.products.any { it.productId == "p-1" } }
            }.products.single()
            viewModel.addProduct(product)
            val single = viewModel.uiState.value.finalTotal
            viewModel.updateCartQuantity(viewModel.uiState.value.cartItems.single().cartItemId, quantity)
            listOf(single, viewModel.uiState.value.finalTotal).map { it.stripTrailingZeros().toPlainString() }
        } finally {
            server.dispatcher = original
        }
    }

    private fun cashier() = CheckoutViewModel(
        checkoutRepository = stub(),
        inventoryRepository = V1InventoryRepository(inventoryApiProvider = { api }, productDao = db.productDao()),
        customerRepository = stub { name ->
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

    private inline fun <reified T : Any> stub(crossinline answer: (String) -> Any? = { null }): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ ->
            answer(method.name) ?: error("Tidak dipakai: ${method.name}")
        } as T

    private fun product(
        retail: Long = 9_500,
        discount: String = "null",
        tiers: String = "[]",
        extra: String = "",
    ) = """
        {"id":"p-1","categoryId":"c-1","categoryName":"Pasir","baseUnitId":"u-1","baseUnitName":"pcs",
         "baseUnitSymbol":"pcs","sku":"PSR-005","name":"Bata Ringan","priceRetail":$retail,"priceContractor":0,
         "catalogDiscountType":$discount,"minStock":"10.00","isActive":true,
         "priceTiers":$tiers,"createdAt":"","updatedAt":"$UPDATED_AT"$extra}
    """.trimIndent()

    private companion object {
        const val KEY = "pricing-0001"
        const val UPDATED_AT = "2026-12-23T03:32:14.123456Z"
    }
}
