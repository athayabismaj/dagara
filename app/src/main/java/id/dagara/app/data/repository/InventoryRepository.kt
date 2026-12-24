package id.dagara.app.data.repository

import id.dagara.app.data.model.OutletSummary
import id.dagara.app.data.model.Product
import id.dagara.app.data.model.ProductCategory
import id.dagara.app.data.model.ProductCategoryPage
import id.dagara.app.data.model.ProductDetail
import id.dagara.app.data.model.ProductPage
import id.dagara.app.data.model.ProductStockPage
import id.dagara.app.data.model.ProductUnit
import id.dagara.app.data.model.ProductUnitPage
import id.dagara.app.data.model.StockMovement

interface InventoryRepository {
    suspend fun getProductStocks(
        page: Int = 1,
        limit: Int = 20,
        search: String? = null
    ): RepositoryResult<ProductStockPage>

    suspend fun getProductStocks(
        page: Int = 1,
        limit: Int = 20,
        search: String? = null,
        outletId: String? = null,
        categoryId: String? = null,
        lowStock: Boolean? = null,
        isActive: Boolean? = null,
    ): RepositoryResult<ProductStockPage> = getProductStocks(page = page, limit = limit, search = search)

    suspend fun getOutlets(): RepositoryResult<List<OutletSummary>> =
        RepositoryResult.Success(emptyList())

    /** Barang masuk terakhir satu produk dalam satuan dasar, terbaru dulu; `referenceNumber` = nomor pembelian. */
    suspend fun getPurchaseMovements(productId: String, limit: Int): RepositoryResult<List<StockMovement>> =
        RepositoryResult.Success(emptyList())

    suspend fun getProductDetail(id: String): RepositoryResult<ProductDetail>

    suspend fun getProductsPage(
        page: Int = 1,
        limit: Int = 20,
        search: String? = null
    ): RepositoryResult<ProductPage>

    suspend fun deleteProduct(id: String): RepositoryResult<Unit>

    suspend fun activateProduct(id: String): RepositoryResult<Product>

    suspend fun getCategories(): RepositoryResult<List<ProductCategory>>

    suspend fun getCategoryPage(
        page: Int = 1,
        limit: Int = 10,
        search: String? = null
    ): RepositoryResult<ProductCategoryPage>

    suspend fun createCategory(name: String): RepositoryResult<ProductCategory>

    suspend fun updateCategory(
        id: String,
        name: String
    ): RepositoryResult<ProductCategory>

    suspend fun deleteCategory(id: String): RepositoryResult<Unit>

    suspend fun getUnits(): RepositoryResult<List<ProductUnit>>

    suspend fun getUnitPage(
        page: Int = 1,
        limit: Int = 10,
        search: String? = null
    ): RepositoryResult<ProductUnitPage>

    suspend fun createUnit(
        name: String,
        symbol: String
    ): RepositoryResult<ProductUnit>

    suspend fun updateUnit(
        id: String,
        name: String,
        symbol: String
    ): RepositoryResult<ProductUnit>

    suspend fun deleteUnit(id: String): RepositoryResult<Unit>
}
