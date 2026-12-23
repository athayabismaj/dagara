package id.dagara.app.ui.pricemanagement

import id.dagara.app.data.model.Product
import id.dagara.app.data.model.ProductDetail
import id.dagara.app.data.model.UpdateProductCommand
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.produk.shared.offline
import id.dagara.app.ui.produk.shared.testProduct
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
import org.junit.Before
import org.junit.Test

/** Edit harga satu produk dari Detail: tidak memuat daftar harga dan melapor saat tersimpan. */
@OptIn(ExperimentalCoroutinesApi::class)
class ProductPriceEditViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repository = FakePriceRepository()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    /** Panggilan lain (daftar produk, kategori) menggagalkan test. */
    private class FakePriceRepository : InventoryRepository by (
        Proxy.newProxyInstance(
            InventoryRepository::class.java.classLoader,
            arrayOf(InventoryRepository::class.java),
        ) { _, method, _ -> error("unexpected ${method.name}") } as InventoryRepository
        ) {
        var isOnline = true
        val product = Product(
            id = "p1",
            categoryId = "c1",
            baseUnitId = "u1",
            sku = "SKU-p1",
            name = "Semen",
            priceBuy = BigDecimal("80000"),
            priceRetail = BigDecimal("100000"),
            priceContractor = BigDecimal.ZERO,
            discount = BigDecimal.ZERO,
            minStock = BigDecimal.TEN,
            isActive = true,
        )
        var saved: UpdateProductCommand? = null

        override suspend fun getProductDetail(id: String): RepositoryResult<ProductDetail> =
            if (isOnline) RepositoryResult.Success(ProductDetail(product, testProduct(id))) else offline()

        override suspend fun getProduct(id: String): RepositoryResult<Product> = RepositoryResult.Success(product)

        override suspend fun updateProduct(id: String, command: UpdateProductCommand): RepositoryResult<Product> {
            saved = command
            return RepositoryResult.Success(product.copy(priceRetail = command.priceRetail))
        }
    }

    @Test
    fun `opens the form of the requested product and reports the saved price`() = runTest(dispatcher) {
        val viewModel = PriceManagementViewModel(repository, editProductId = "p1")
        advanceUntilIdle()
        assertEquals("p1", viewModel.uiState.value.selectedProductStock?.productId)
        assertNotNull(viewModel.uiState.value.selectedProductDetail)

        viewModel.updatePrice(BigDecimal("80000"), BigDecimal("110000"), BigDecimal.ZERO, BigDecimal.ZERO)
        advanceUntilIdle()
        assertEquals(BigDecimal("110000"), repository.saved?.priceRetail)
        assertEquals(BigDecimal("110000"), viewModel.uiState.value.lastUpdatedProduct?.priceRetail)
    }

    @Test
    fun `failed load shows an error and can be retried`() = runTest(dispatcher) {
        repository.isOnline = false
        val viewModel = PriceManagementViewModel(repository, editProductId = "p1")
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.selectedProductStock)
        assertNotNull(viewModel.uiState.value.error)

        repository.isOnline = true
        viewModel.openProduct("p1")
        advanceUntilIdle()
        assertEquals("p1", viewModel.uiState.value.selectedProductStock?.productId)
        assertNull(viewModel.uiState.value.error)
    }
}
