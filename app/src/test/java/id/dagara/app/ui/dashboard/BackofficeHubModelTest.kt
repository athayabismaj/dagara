package id.dagara.app.ui.dashboard

import id.dagara.app.data.model.CreateProductCommand
import id.dagara.app.data.model.Product
import id.dagara.app.data.model.ProductCategory
import id.dagara.app.data.model.ProductCategoryPage
import id.dagara.app.data.model.ProductCsvImportResult
import id.dagara.app.data.model.ProductCsvPreview
import id.dagara.app.data.model.ProductDetail
import id.dagara.app.data.model.ProductPage
import id.dagara.app.data.model.ProductStock
import id.dagara.app.data.model.ProductStockPage
import id.dagara.app.data.model.ProductUnit
import id.dagara.app.data.model.ProductUnitPage
import id.dagara.app.data.model.StockAdjustmentPage
import id.dagara.app.data.model.StockCard
import id.dagara.app.data.model.UpdateProductCommand
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.data.repository.RepositoryResult
import java.math.BigDecimal
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackofficeHubModelTest {
    @Test
    fun `loadAllProductStocks fetches every page beyond first 100 items`() = runBlocking {
        val repo = MultiPageFakeInventoryRepository()
        val result = loadAllProductStocks(repo, pageSize = 2)

        assertTrue(result is RepositoryResult.Success)
        val aggregate = (result as RepositoryResult.Success).data
        assertEquals(3, aggregate.products.size)
        assertEquals(3, aggregate.totalProducts)
        assertFalse(aggregate.isPartial)
    }

    private class MultiPageFakeInventoryRepository : InventoryRepository {
        private val sampleItems = listOf(
            fakeStock("p-1"),
            fakeStock("p-2"),
            fakeStock("p-3"),
        )

        override suspend fun getProductStocks(
            page: Int,
            limit: Int,
            search: String?,
        ): RepositoryResult<ProductStockPage> {
            val fromIndex = (page - 1) * limit
            val slice = if (fromIndex in sampleItems.indices) {
                sampleItems.subList(fromIndex, (fromIndex + limit).coerceAtMost(sampleItems.size))
            } else {
                emptyList()
            }
            return RepositoryResult.Success(
                ProductStockPage(
                    data = slice,
                    total = sampleItems.size.toLong(),
                    page = page,
                    limit = limit,
                    totalPages = 2,
                )
            )
        }

        private fun fakeStock(id: String) = ProductStock(
            productId = id,
            sku = "SKU-$id",
            productName = "Produk $id",
            categoryName = "Material",
            unitName = "Sak",
            quantity = BigDecimal.TEN,
            minStock = BigDecimal.ONE,
            priceBuy = BigDecimal(50_000),
            priceRetail = BigDecimal(65_000),
            priceContractor = BigDecimal(60_000),
            discount = BigDecimal.ZERO,
            isActive = true,
        )

        override suspend fun getStockAdjustments(page: Int, limit: Int, search: String?, type: String?): RepositoryResult<StockAdjustmentPage> = error("unused")
        override suspend fun getStockCard(page: Int, limit: Int, productId: String?, search: String?, type: String?, startDate: String?, endDate: String?): RepositoryResult<StockCard> = error("unused")
        override suspend fun getProduct(id: String): RepositoryResult<Product> = error("unused")
        override suspend fun getProductDetail(id: String): RepositoryResult<ProductDetail> = error("unused")
        override suspend fun getProductsPage(page: Int, limit: Int, search: String?): RepositoryResult<ProductPage> = error("unused")
        override suspend fun createProduct(command: CreateProductCommand): RepositoryResult<Product> = error("unused")
        override suspend fun updateProduct(id: String, command: UpdateProductCommand): RepositoryResult<Product> = error("unused")
        override suspend fun deleteProduct(id: String): RepositoryResult<Unit> = error("unused")
        override suspend fun activateProduct(id: String): RepositoryResult<Product> = error("unused")
        override suspend fun executeStockOpname(productId: String, adjustmentType: String, actualQty: BigDecimal, notes: String?): RepositoryResult<Unit> = error("unused")
        override suspend fun previewProductCsv(csv: String): RepositoryResult<ProductCsvPreview> = error("unused")
        override suspend fun commitProductCsv(csv: String): RepositoryResult<ProductCsvImportResult> = error("unused")
        override suspend fun createOpeningStock(productId: String, date: String, quantity: BigDecimal, note: String): RepositoryResult<Unit> = error("unused")
        override suspend fun getCategories(): RepositoryResult<List<ProductCategory>> = error("unused")
        override suspend fun getCategoryPage(page: Int, limit: Int, search: String?): RepositoryResult<ProductCategoryPage> = error("unused")
        override suspend fun createCategory(name: String): RepositoryResult<ProductCategory> = error("unused")
        override suspend fun updateCategory(id: String, name: String): RepositoryResult<ProductCategory> = error("unused")
        override suspend fun deleteCategory(id: String): RepositoryResult<Unit> = error("unused")
        override suspend fun getUnits(): RepositoryResult<List<ProductUnit>> = error("unused")
        override suspend fun getUnitPage(page: Int, limit: Int, search: String?): RepositoryResult<ProductUnitPage> = error("unused")
        override suspend fun createUnit(name: String, symbol: String): RepositoryResult<ProductUnit> = error("unused")
        override suspend fun updateUnit(id: String, name: String, symbol: String): RepositoryResult<ProductUnit> = error("unused")
        override suspend fun deleteUnit(id: String): RepositoryResult<Unit> = error("unused")
    }
}
