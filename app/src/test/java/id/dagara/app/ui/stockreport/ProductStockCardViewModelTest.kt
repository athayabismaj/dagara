package id.dagara.app.ui.stockreport

import id.dagara.app.data.model.ProductCatalogDetail
import id.dagara.app.data.model.StockCard
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.produk.shared.FakeProductCatalogRepository
import id.dagara.app.ui.produk.shared.testProduct
import id.dagara.app.ui.produk.shared.testStock
import java.lang.reflect.Proxy
import java.math.BigDecimal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProductStockCardViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val catalog = FakeProductCatalogRepository()
    private val inventory = FakeCardRepository()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private class CardCall(val productId: String?, val outletId: String?, val startDate: String?, val endDate: String?)

    private class FakeCardRepository : InventoryRepository by (
        Proxy.newProxyInstance(
            InventoryRepository::class.java.classLoader,
            arrayOf(InventoryRepository::class.java),
        ) { _, method, _ -> error("unexpected ${method.name}") } as InventoryRepository
        ) {
        val calls = mutableListOf<CardCall>()

        override suspend fun getStockCard(
            page: Int,
            limit: Int,
            productId: String?,
            search: String?,
            type: String?,
            startDate: String?,
            endDate: String?,
            outletId: String?,
        ): RepositoryResult<StockCard> {
            calls += CardCall(productId, outletId, startDate, endDate)
            return RepositoryResult.Success(
                StockCard(emptyList(), 0, 1, limit, 1, BigDecimal("40"), BigDecimal("40"), reconciled = true),
            )
        }
    }

    private fun viewModel() = ProductStockCardViewModel("p1", catalog, inventory)

    @Test
    fun `opens the card of the requested product with the stock and outlet shown in detail`() = runTest(dispatcher) {
        catalog.onDetail = { RepositoryResult.Success(ProductCatalogDetail(testProduct(it), testStock("40"), null)) }
        val viewModel = viewModel()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(BigDecimal("40"), state.product?.quantity)
        assertEquals(true, state.reconciled)
        val call = inventory.calls.single()
        assertEquals("p1", call.productId)
        assertEquals("outlet-1", call.outletId)
        assertNull(call.startDate)
    }

    @Test
    fun `changing the date reloads movements without reloading the product`() = runTest(dispatcher) {
        catalog.onDetail = { RepositoryResult.Success(ProductCatalogDetail(testProduct(it), testStock(), null)) }
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.selectDate("bukan tanggal")
        viewModel.selectDate("2026-12-01")
        advanceUntilIdle()

        assertEquals(1, catalog.detailCalls.size)
        assertEquals(2, inventory.calls.size)
        assertEquals("2026-12-01", inventory.calls.last().startDate)
        assertEquals(StockMovementPeriod.DATE, viewModel.state.value.period)
    }

    @Test
    fun `offline product load reports an error and can be retried`() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        assertNotNull(viewModel.state.value.productError)
        assertTrue(inventory.calls.isEmpty())

        catalog.onDetail = { RepositoryResult.Success(ProductCatalogDetail(testProduct(it), testStock(), null)) }
        viewModel.load()
        advanceUntilIdle()
        assertNull(viewModel.state.value.productError)
        assertEquals(1, inventory.calls.size)
    }
}
