package id.dagara.app.data.model

import java.math.BigDecimal

/** Filter status pada `GET /api/v1/inventory/products` (`status`). */
enum class CatalogStatusFilter(val apiValue: String) {
    ALL("all"),
    ACTIVE("active"),
    INACTIVE("inactive"),
}

/** Filter kondisi stok (`stockStatus`); `null` = tidak dikirim. */
enum class CatalogStockFilter(val apiValue: String?) {
    ALL(null),
    RESTOCK("restock"),
    SAFE("safe"),
}

/** Kondisi harga (`priceCondition`), khusus pemilik; `null` = tidak dikirim. */
enum class CatalogPriceCondition(val apiValue: String?) {
    ALL(null),
    NO_COST("no_cost"),
    LOW_MARGIN("low_margin"),
}

/** Diskon katalog dan harga grosir (`promo`); `null` = tidak dikirim. */
enum class CatalogPromoFilter(val apiValue: String?) {
    ALL(null),
    DISCOUNT("discount"),
    TIER("tier"),
}

/** Urutan margin khusus pemilik. */
enum class CatalogSort(val apiValue: String) {
    NAME_ASC("name_asc"),
    NAME_DESC("name_desc"),
    PRICE_DESC("price_desc"),
    PRICE_ASC("price_asc"),
    STOCK_RATIO_ASC("stock_ratio_asc"),
    MARGIN_ASC("margin_asc"),
    MARGIN_DESC("margin_desc"),
}

data class ProductCatalogQuery(
    val search: String = "",
    val categoryId: String? = null,
    val status: CatalogStatusFilter = CatalogStatusFilter.ALL,
    val stock: CatalogStockFilter = CatalogStockFilter.ALL,
    val sort: CatalogSort = CatalogSort.NAME_ASC,
    val priceCondition: CatalogPriceCondition = CatalogPriceCondition.ALL,
    val promo: CatalogPromoFilter = CatalogPromoFilter.ALL,
)

enum class CatalogStockStatus { OUT, LOW, SAFE }

/** Posisi stok satu outlet. [avgCost] dan [stockValue] hanya ada bila server mengirimnya (pemilik). */
data class CatalogStock(
    val outletId: String?,
    val quantity: BigDecimal,
    val version: Long,
    val status: CatalogStockStatus,
    val lastCountedAt: String? = null,
    val avgCost: Long? = null,
    val stockValue: Long? = null,
)

/**
 * Harga setelah diskon katalog. [marginPct] `null` berarti tanpa harga beli, atau dijual rugi total bila
 * [lowMargin] `true`; keduanya `null` bila server tidak mengirim biaya.
 */
data class CatalogEffectivePrice(
    val price: Long,
    val netPrice: Long,
    val marginPct: BigDecimal? = null,
    val lowMargin: Boolean? = null,
)

data class CatalogEffectiveTier(
    val minQty: BigDecimal,
    val effective: CatalogEffectivePrice,
)

/**
 * [product] memakai model lama supaya layar yang belum didesain ulang bisa dibuka langsung.
 * [stock] `null` berarti jumlah stok tidak diketahui (data lokal belum lengkap), bukan stok habis; jangan
 * memakai `product.quantity` untuk tampilan.
 */
data class ProductCatalogItem(
    val product: ProductStock,
    val stock: CatalogStock?,
    val effectiveRetail: CatalogEffectivePrice?,
) {
    val id: String get() = product.productId
}

data class ProductCatalogSummary(
    val totalCount: Long,
    val activeCount: Long,
    val inactiveCount: Long,
    val categoryCount: Long,
    val restockCount: Long,
    /** `null` bila tidak dikirim (bukan pemilik). */
    val pricing: CatalogPricingSummary? = null,
)

/** Angka margin seluruh hasil filter. [avgMarginPct] `null` bila belum ada produk dengan harga beli. */
data class CatalogPricingSummary(
    val avgMarginPct: BigDecimal?,
    val costedCount: Long,
    val noCostCount: Long,
    val lowMarginCount: Long,
)

data class CatalogCategoryFacet(val id: String, val name: String, val count: Long)

data class ProductCatalogFacets(
    val statusAll: Long,
    val statusActive: Long,
    val statusInactive: Long,
    val stockAll: Long,
    val stockRestock: Long,
    val stockSafe: Long,
    val categories: List<CatalogCategoryFacet>,
    val priceConditions: Map<CatalogPriceCondition, Long> = emptyMap(),
    val promos: Map<CatalogPromoFilter, Long> = emptyMap(),
) {
    val categoryAll: Long get() = categories.sumOf(CatalogCategoryFacet::count)
}

data class ProductCatalogPage(
    val items: List<ProductCatalogItem>,
    val total: Long,
    val page: Int,
    val totalPages: Int,
    val summary: ProductCatalogSummary? = null,
    val facets: ProductCatalogFacets? = null,
)

data class ProductCatalogDetail(
    val product: ProductStock,
    val stock: CatalogStock?,
    val retail: CatalogEffectivePrice?,
    val contractor: CatalogEffectivePrice? = null,
    val tiers: List<CatalogEffectiveTier> = emptyList(),
    /** Persis seperti dikirim server; dipakai sebagai `expectedUpdatedAt`. Kosong bila dari data tersimpan. */
    val updatedAt: String = "",
    /** `true` bila satuan dasar tidak boleh diganti; `null` bila tidak diketahui. */
    val baseUnitLocked: Boolean? = null,
    val categoryId: String = "",
)

/** Data tersimpan di perangkat. [savedAt] = `serverTime` sinkron terakhir (ISO), `null` bila tidak diketahui. */
data class CachedCatalog<T>(val data: T, val savedAt: String?)

/** Angka beranda dari data tersimpan; produk nonaktif bisa belum lengkap sehingga total katalog tidak dihitung. */
data class CachedCatalogCounts(val activeCount: Long, val restockCount: Long?)

enum class CatalogPriceField { RETAIL, CONTRACTOR, TIER, DISCOUNT, COST, UNKNOWN }

data class CatalogDiscount(val type: String, val value: BigDecimal)

data class CatalogPriceChange(
    val id: String,
    val field: CatalogPriceField,
    val tierMinQty: BigDecimal? = null,
    val oldValue: Long? = null,
    val newValue: Long? = null,
    val source: String? = null,
    val documentNumber: String? = null,
    val oldDiscount: CatalogDiscount? = null,
    val newDiscount: CatalogDiscount? = null,
    /** Kosong bila dicatat sistem. */
    val changedByName: String = "",
    val changedAt: String = "",
)

data class CatalogPriceHistoryPage(
    val items: List<CatalogPriceChange>,
    val total: Long,
    val page: Int,
    val totalPages: Int,
)
