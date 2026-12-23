package id.dagara.app.ui.produk.detail

import id.dagara.app.data.model.CachedCatalog
import id.dagara.app.data.model.Product
import id.dagara.app.data.model.ProductCatalogDetail
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.produk.shared.FakeProductCatalogRepository
import id.dagara.app.ui.produk.shared.offline
import id.dagara.app.ui.produk.shared.testProduct
import id.dagara.app.ui.produk.shared.testStock
import id.dagara.app.ui.settings.ProfileToastTone
import java.lang.reflect.Proxy
import java.math.BigDecimal
import java.time.LocalDateTime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DetailProdukViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val catalog = FakeProductCatalogRepository()
    private val inventory = FakeStatusRepository()
    private var now = LocalDateTime.parse("2026-12-23T10:32:00")

    private var serverActive = true
    private var serverPrice = "100000"

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        catalog.onDetail = { RepositoryResult.Success(serverDetail()) }
        inventory.onChange = { active ->
            serverActive = active
            RepositoryResult.Success(Unit)
        }
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun serverDetail() =
        ProductCatalogDetail(testProduct("p1", active = serverActive, priceRetail = serverPrice), testStock(), null)

    private class FakeStatusRepository : InventoryRepository by (
        Proxy.newProxyInstance(
            InventoryRepository::class.java.classLoader,
            arrayOf(InventoryRepository::class.java),
        ) { _, method, _ -> error("unexpected ${method.name}") } as InventoryRepository
        ) {
        val changes = mutableListOf<Boolean>()
        var onChange: suspend (Boolean) -> RepositoryResult<Unit> = { offline() }

        override suspend fun deleteProduct(id: String): RepositoryResult<Unit> {
            changes += false
            return onChange(false)
        }

        override suspend fun activateProduct(id: String): RepositoryResult<Product> {
            changes += true
            return when (val result = onChange(true)) {
                is RepositoryResult.Success -> RepositoryResult.Success(product)
                is RepositoryResult.Error -> result
                is RepositoryResult.Exception -> result
            }
        }

        private val product = Product(
            id = "p1", categoryId = "c", baseUnitId = "u", sku = "s", name = "n",
            priceBuy = BigDecimal.ZERO, priceRetail = BigDecimal.ONE, priceContractor = BigDecimal.ZERO,
            discount = BigDecimal.ZERO, minStock = BigDecimal.ZERO, isActive = true,
        )
    }

    private fun viewModel(canManage: Boolean = true) = DetailProdukViewModel(
        productId = "p1",
        access = DetailProdukAccess(canSeeCost = true, canManage = canManage, canOpenStockCard = true),
        catalogRepository = catalog,
        inventoryRepository = inventory,
        nowProvider = { now },
    )

    @Test
    fun `returning from another screen shows the new values without a skeleton`() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.onScreenResumed()
        runCurrent()
        assertFalse(viewModel.state.value.isLoading)

        serverPrice = "125000"
        val reply = CompletableDeferred<Unit>()
        catalog.onDetail = {
            reply.await()
            RepositoryResult.Success(serverDetail())
        }
        viewModel.onScreenResumed()
        runCurrent()
        assertFalse(viewModel.state.value.isLoading)
        assertFalse(viewModel.state.value.isRefreshing)
        assertNotNull(viewModel.state.value.detail)
        reply.complete(Unit)
        advanceUntilIdle()
        assertEquals(BigDecimal("125000"), viewModel.state.value.detail?.product?.priceRetail)
    }

    @Test
    fun `switch moves immediately, then stays after the server confirms`() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.onScreenResumed()
        advanceUntilIdle()

        viewModel.setActive(false)
        assertFalse(viewModel.state.value.isActive)
        viewModel.setActive(true)
        advanceUntilIdle()

        assertEquals(listOf(false), inventory.changes)
        val state = viewModel.state.value
        assertFalse(state.isActive)
        assertNull(state.pendingActive)
        assertEquals(DEACTIVATED_MESSAGE, state.toast?.message)
        assertEquals(2, catalog.detailCalls.size)

        viewModel.setActive(true)
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isActive)
        assertEquals(ACTIVATED_MESSAGE, viewModel.state.value.toast?.message)
    }

    @Test
    fun `rejected change returns the switch and shows the server message`() = runTest(dispatcher) {
        inventory.onChange = { RepositoryResult.Error("FORBIDDEN", "Tidak diizinkan.") }
        val viewModel = viewModel()
        viewModel.onScreenResumed()
        advanceUntilIdle()
        viewModel.setActive(false)
        advanceUntilIdle()

        assertTrue(viewModel.state.value.isActive)
        assertEquals("Tidak diizinkan.", viewModel.state.value.toast?.message)
    }

    @Test
    fun `lost reply is checked against the server instead of guessed`() = runTest(dispatcher) {
        inventory.onChange = { active ->
            serverActive = active
            offline()
        }
        val viewModel = viewModel()
        viewModel.onScreenResumed()
        advanceUntilIdle()
        viewModel.setActive(false)
        advanceUntilIdle()
        assertFalse(viewModel.state.value.isActive)
        assertEquals(ProfileToastTone.SUCCESS, viewModel.state.value.toast?.tone)

        inventory.onChange = { offline() }
        viewModel.setActive(true)
        advanceUntilIdle()
        assertFalse(viewModel.state.value.isActive)
        assertEquals(ProfileToastTone.INFO, viewModel.state.value.toast?.tone)
    }

    @Test
    fun `status is reported as uncertain when the check also fails`() = runTest(dispatcher) {
        inventory.onChange = { offline() }
        val viewModel = viewModel()
        viewModel.onScreenResumed()
        advanceUntilIdle()
        catalog.onDetail = { offline() }
        viewModel.setActive(false)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.isActive)
        assertTrue(state.isOffline)
        assertTrue(state.toast?.message.orEmpty().contains("belum pasti"))
        viewModel.setActive(false)
        advanceUntilIdle()
        assertEquals(1, inventory.changes.size)
    }

    @Test
    fun `offline uses the stored product with its date and locks the switch`() = runTest(dispatcher) {
        catalog.onDetail = { offline() }
        catalog.cachedDetailValue = CachedCatalog(serverDetail(), "2026-12-22T10:32:00")
        val viewModel = viewModel()
        viewModel.onScreenResumed()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.isFromCache)
        assertEquals(CostDisplay.UNAVAILABLE, state.costDisplay)
        assertTrue(state.note.orEmpty().contains("Data per 22 Des 2026, 10.32"))
        viewModel.setActive(false)
        advanceUntilIdle()
        assertTrue(inventory.changes.isEmpty())
    }

    @Test
    fun `connection lost while open keeps the loaded values and tells their time`() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.onScreenResumed()
        advanceUntilIdle()
        now = now.plusMinutes(20)
        catalog.onDetail = { offline() }
        viewModel.refresh()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.isFromCache)
        assertEquals(CostDisplay.SHOWN, state.costDisplay)
        assertTrue(state.note.orEmpty().contains("Data per 10.32"))
    }

    @Test
    fun `never loaded product shows an error, and a server error is not treated as offline`() = runTest(dispatcher) {
        catalog.onDetail = { offline() }
        val viewModel = viewModel()
        viewModel.onScreenResumed()
        advanceUntilIdle()
        assertNull(viewModel.state.value.detail)
        assertNotNull(viewModel.state.value.error)

        catalog.cachedDetailValue = CachedCatalog(serverDetail(), null)
        catalog.onDetail = { RepositoryResult.Error("PRODUCT_NOT_FOUND", "Produk tidak ditemukan.") }
        viewModel.retry()
        advanceUntilIdle()
        assertEquals("Produk tidak ditemukan.", viewModel.state.value.error)
        assertNull(viewModel.state.value.detail)
    }

    @Test
    fun `users without manage access cannot change the status`() = runTest(dispatcher) {
        val viewModel = viewModel(canManage = false)
        viewModel.onScreenResumed()
        advanceUntilIdle()
        viewModel.setActive(false)
        advanceUntilIdle()
        assertTrue(inventory.changes.isEmpty())
    }
}
