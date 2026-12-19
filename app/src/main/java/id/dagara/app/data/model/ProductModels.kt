package id.dagara.app.data.model

import java.math.BigDecimal

data class ProductCategory(
    val id: String,
    val name: String,
    val createdAt: String,
    val isActive: Boolean = true,
    /** Jumlah produk yang memakainya (dari server, tidak ikut delta sync); `null` bila tidak dikirim. */
    val productCount: Long? = null,
)

data class ProductCategoryPage(
    val data: List<ProductCategory>,
    val total: Long,
    val page: Int,
    val limit: Int,
    val totalPages: Int
)

data class ProductUnit(
    val id: String,
    val name: String,
    val symbol: String,
    val createdAt: String,
    val isActive: Boolean = true,
    /** Jumlah produk yang memakainya (dari server, tidak ikut delta sync); `null` bila tidak dikirim. */
    val productCount: Long? = null,
)

data class ProductUnitPage(
    val data: List<ProductUnit>,
    val total: Long,
    val page: Int,
    val limit: Int,
    val totalPages: Int
)

data class ProductPriceTier(
    val id: String? = null,
    val minQty: BigDecimal,
    val unitPrice: BigDecimal
)

data class Product(
    val id: String,
    val categoryId: String,
    val baseUnitId: String,
    val sku: String,
    val name: String,
    val priceBuy: BigDecimal,
    val priceRetail: BigDecimal,
    val priceContractor: BigDecimal,
    val discount: BigDecimal,
    val minStock: BigDecimal,
    val photoUrl: String? = null,
    val isActive: Boolean,
    val secondaryUnitId: String? = null,
    val secondaryUnitFactor: BigDecimal? = null,
    val priceTiers: List<ProductPriceTier> = emptyList(),
    val catalogDiscountType: String? = null,
    val catalogDiscountValue: BigDecimal? = null,
)


data class ProductPage(
    val data: List<Product>,
    val total: Long,
    val page: Int,
    val limit: Int,
    val totalPages: Int
)

data class ProductStock(
    val productId: String,
    val sku: String,
    val productName: String,
    val categoryName: String,
    val unitName: String,
    val quantity: BigDecimal,
    val minStock: BigDecimal,
    val priceBuy: BigDecimal,
    val priceRetail: BigDecimal,
    val priceContractor: BigDecimal,
    val discount: BigDecimal,
    val isActive: Boolean,
    val secondaryUnitId: String? = null,
    val secondaryUnitName: String? = null,
    val secondaryUnitFactor: BigDecimal? = null,
    val priceTiers: List<ProductPriceTier> = emptyList(),
    val photoUrl: String? = null,
    val baseUnitId: String? = null,
    val catalogDiscountType: String? = null,
    val catalogDiscountValue: BigDecimal? = null,
    val avgCost: BigDecimal? = null,
    val outletId: String? = null,
    val version: Long = 0L,
    val lowStock: Boolean = false,
) {
    val hasHpp: Boolean
        get() = avgCost != null

    /** Nilai HPP efektif untuk Owner (`avgCost` v1 atau `priceBuy > 0`), `null` bila tidak boleh/belum ada HPP. */
    val effectiveAvgCost: BigDecimal?
        get() = avgCost ?: priceBuy.takeIf { it > BigDecimal.ZERO }
}

data class ProductStockPage(
    val data: List<ProductStock>,
    val total: Long,
    val page: Int,
    val limit: Int,
    val totalPages: Int
)

data class StockAdjustment(
    val id: String,
    val productId: String,
    val sku: String,
    val productName: String,
    val categoryName: String,
    val unitName: String,
    val adjustmentType: String,
    val adjustmentTypeLabel: String,
    val qtyBefore: BigDecimal,
    val qtyAfter: BigDecimal,
    val difference: BigDecimal,
    val reason: String,
    val userId: String,
    val source: String,
    val occurredOn: String,
    val createdAt: String,
    val adjustmentNumber: String? = null,
    val unitCost: BigDecimal? = null,
    val createdByName: String? = null,
)

data class StockAdjustmentPage(
    val data: List<StockAdjustment>,
    val total: Long,
    val page: Int,
    val limit: Int,
    val totalPages: Int
)

data class ProductDetail(
    val product: Product,
    val stock: ProductStock?
)

data class CreateProductCommand(
    val categoryId: String,
    val baseUnitId: String,
    val sku: String,
    val name: String,
    val priceBuy: BigDecimal,
    val priceRetail: BigDecimal,
    val priceContractor: BigDecimal,
    val discount: BigDecimal,
    val minStock: BigDecimal,
    val secondaryUnitId: String? = null,
    val secondaryUnitFactor: BigDecimal? = null,
    val priceTiers: List<ProductPriceTier>? = null,
    val catalogDiscountType: String? = null,
    val catalogDiscountValue: BigDecimal? = null,
)

data class UpdateProductCommand(
    val categoryId: String,
    val baseUnitId: String,
    val name: String,
    val priceBuy: BigDecimal,
    val priceRetail: BigDecimal,
    val priceContractor: BigDecimal,
    val discount: BigDecimal,
    val minStock: BigDecimal,
    val secondaryUnitId: String? = null,
    val secondaryUnitFactor: BigDecimal? = null,
    val priceTiers: List<ProductPriceTier>? = null,
    val sku: String? = null,
    val catalogDiscountType: String? = null,
    val catalogDiscountValue: BigDecimal? = null,
)

data class OutletSummary(
    val id: String,
    val code: String,
    val name: String,
    val isActive: Boolean = true,
)

data class PriceHistoryEntry(
    val id: String,
    val productId: String,
    val field: String,
    val tierMinQty: BigDecimal? = null,
    val oldValue: BigDecimal? = null,
    val newValue: BigDecimal? = null,
    val changedBy: String,
    val changedByName: String,
    val changedAt: String,
)

data class PriceHistoryPage(
    val data: List<PriceHistoryEntry>,
    val total: Long,
    val page: Int,
    val limit: Int,
    val totalPages: Int,
)

data class ProductCsvRowPreview(
    val rowNumber: Int,
    val sku: String,
    val name: String,
    val category: String,
    val unit: String,
    val errors: List<String>
) {
    val valid: Boolean get() = errors.isEmpty()
}

data class ProductCsvPreview(
    val totalRows: Int,
    val validRows: Int,
    val invalidRows: Int,
    val rows: List<ProductCsvRowPreview>
)

data class ProductCsvImportResult(
    val importedProducts: Int,
    val openingBalances: Int
)
