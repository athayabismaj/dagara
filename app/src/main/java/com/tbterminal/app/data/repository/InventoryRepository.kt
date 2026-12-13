package com.tbterminal.app.data.repository

import com.tbterminal.app.data.model.CreateProductCommand
import com.tbterminal.app.data.model.OutletSummary
import com.tbterminal.app.data.model.PriceHistoryPage
import com.tbterminal.app.data.model.Product
import com.tbterminal.app.data.model.ProductCategory
import com.tbterminal.app.data.model.ProductCategoryPage
import com.tbterminal.app.data.model.ProductCsvImportResult
import com.tbterminal.app.data.model.ProductCsvPreview
import com.tbterminal.app.data.model.ProductDetail
import com.tbterminal.app.data.model.ProductPage
import com.tbterminal.app.data.model.ProductPriceTier
import com.tbterminal.app.data.model.ProductStock
import com.tbterminal.app.data.model.ProductStockPage
import com.tbterminal.app.data.model.ProductUnit
import com.tbterminal.app.data.model.ProductUnitPage
import com.tbterminal.app.data.model.StockAdjustment
import com.tbterminal.app.data.model.StockAdjustmentPage
import com.tbterminal.app.data.model.StockCard
import com.tbterminal.app.data.model.UpdateProductCommand
import java.math.BigDecimal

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

    suspend fun getStockAdjustments(
        page: Int = 1,
        limit: Int = 20,
        search: String? = null,
        type: String? = null
    ): RepositoryResult<StockAdjustmentPage>

    suspend fun getStockAdjustments(
        page: Int = 1,
        limit: Int = 20,
        search: String? = null,
        type: String? = null,
        outletId: String? = null,
        productId: String? = null,
        number: String? = null,
        startDate: String? = null,
        endDate: String? = null,
    ): RepositoryResult<StockAdjustmentPage> = getStockAdjustments(
        page = page,
        limit = limit,
        search = search,
        type = type,
    )

    suspend fun getStockCard(
        page: Int = 1,
        limit: Int = 20,
        productId: String? = null,
        search: String? = null,
        type: String? = null,
        startDate: String? = null,
        endDate: String? = null
    ): RepositoryResult<StockCard>

    suspend fun getStockCard(
        page: Int = 1,
        limit: Int = 20,
        productId: String? = null,
        search: String? = null,
        type: String? = null,
        startDate: String? = null,
        endDate: String? = null,
        outletId: String? = null,
    ): RepositoryResult<StockCard> = getStockCard(
        page = page,
        limit = limit,
        productId = productId,
        search = search,
        type = type,
        startDate = startDate,
        endDate = endDate,
    )

    suspend fun getProduct(id: String): RepositoryResult<Product>

    suspend fun getProductDetail(id: String): RepositoryResult<ProductDetail>

    suspend fun getProductsPage(
        page: Int = 1,
        limit: Int = 20,
        search: String? = null
    ): RepositoryResult<ProductPage>


    suspend fun createProduct(command: CreateProductCommand): RepositoryResult<Product>

    suspend fun updateProduct(
        id: String,
        command: UpdateProductCommand
    ): RepositoryResult<Product>

    suspend fun deleteProduct(id: String): RepositoryResult<Unit>

    suspend fun activateProduct(id: String): RepositoryResult<Product>

    suspend fun getProductPriceTiers(productId: String): RepositoryResult<List<ProductPriceTier>> =
        RepositoryResult.Success(emptyList())

    suspend fun updateProductPriceTiers(
        productId: String,
        tiers: List<ProductPriceTier>
    ): RepositoryResult<List<ProductPriceTier>> = RepositoryResult.Success(tiers)

    suspend fun getProductPriceHistory(
        productId: String,
        field: String? = null,
        page: Int = 1,
        limit: Int = 20,
    ): RepositoryResult<PriceHistoryPage> =
        RepositoryResult.Success(PriceHistoryPage(emptyList(), 0L, page, limit, 1))

    suspend fun uploadProductPhoto(
        productId: String,
        bytes: ByteArray,
        fileName: String = "product.jpg"
    ): RepositoryResult<String> = RepositoryResult.Error("UNSUPPORTED", "Upload foto produk tidak didukung.")

    suspend fun deleteProductPhoto(productId: String): RepositoryResult<Unit> = RepositoryResult.Success(Unit)

    suspend fun executeStockOpname(
        productId: String,
        adjustmentType: String,
        actualQty: java.math.BigDecimal,
        notes: String?
    ): RepositoryResult<Unit>

    suspend fun executeStockOpnameV1(
        productId: String,
        adjustmentType: String,
        actualQty: BigDecimal,
        expectedVersion: Long,
        outletId: String? = null,
        unitCost: Long? = null,
        notes: String? = null,
    ): RepositoryResult<StockAdjustment> {
        return when (val legacy = executeStockOpname(productId, adjustmentType, actualQty, notes)) {
            is RepositoryResult.Success -> RepositoryResult.Success(
                StockAdjustment(
                    id = "",
                    productId = productId,
                    sku = "",
                    productName = "",
                    categoryName = "",
                    unitName = "",
                    adjustmentType = adjustmentType,
                    adjustmentTypeLabel = adjustmentType,
                    qtyBefore = BigDecimal.ZERO,
                    qtyAfter = actualQty,
                    difference = BigDecimal.ZERO,
                    reason = notes.orEmpty(),
                    userId = "",
                    source = "MANUAL",
                    occurredOn = "",
                    createdAt = "",
                )
            )
            is RepositoryResult.Error -> legacy
            is RepositoryResult.Exception -> legacy
        }
    }

    suspend fun previewProductCsv(csv: String): RepositoryResult<ProductCsvPreview>
    suspend fun commitProductCsv(csv: String): RepositoryResult<ProductCsvImportResult>
    suspend fun createOpeningStock(
        productId: String,
        date: String,
        quantity: BigDecimal,
        note: String
    ): RepositoryResult<Unit>

    suspend fun createOpeningStockV1(
        productId: String,
        date: String,
        quantity: BigDecimal,
        unitCost: Long,
        note: String,
        outletId: String? = null,
    ): RepositoryResult<StockAdjustment> {
        return when (val legacy = createOpeningStock(productId, date, quantity, note)) {
            is RepositoryResult.Success -> RepositoryResult.Success(
                StockAdjustment(
                    id = "",
                    productId = productId,
                    sku = "",
                    productName = "",
                    categoryName = "",
                    unitName = "",
                    adjustmentType = "OPENING_BALANCE",
                    adjustmentTypeLabel = "Saldo Awal",
                    qtyBefore = BigDecimal.ZERO,
                    qtyAfter = quantity,
                    difference = quantity,
                    reason = note,
                    userId = "",
                    source = "MANUAL",
                    occurredOn = date,
                    createdAt = "",
                )
            )
            is RepositoryResult.Error -> legacy
            is RepositoryResult.Exception -> legacy
        }
    }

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
