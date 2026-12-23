package id.dagara.app.ui.produk.daftar

import id.dagara.app.data.model.CatalogCategoryFacet
import id.dagara.app.data.model.CatalogEffectivePrice
import id.dagara.app.data.model.CatalogPriceCondition
import id.dagara.app.data.model.CatalogPricingSummary
import id.dagara.app.data.model.CatalogPromoFilter
import id.dagara.app.data.model.CatalogStock
import id.dagara.app.data.model.CatalogStockStatus
import id.dagara.app.data.model.ProductCatalogFacets
import id.dagara.app.data.model.ProductCatalogItem
import id.dagara.app.data.model.ProductCatalogSummary
import id.dagara.app.data.model.ProductPriceTier
import id.dagara.app.data.model.ProductStock
import java.math.BigDecimal

/** Contoh dari desain, untuk preview dan screenshot. */
internal fun sampleDaftarProdukState(): DaftarProdukUiState = DaftarProdukUiState(
    items = listOf(
        sampleItem("Acian Instan MU-301 40kg", "SMN-005", "Semen & Perekat", 108_000, "40", "sak"),
        sampleItem("Asbes Gelombang Kecil 180x105", "ATP-005", "Atap & Seng", 58_000, "9", "lembar", CatalogStockStatus.LOW),
        sampleItem("Baja Ringan Kanal C75 0.75mm 6m", "BSI-004", "Besi & Baja", 105_000, "174", "batang"),
        sampleItem("Balok Meranti 6x12 4m", "KYU-005", "Kayu & Triplek", 165_000, "0", "batang", CatalogStockStatus.OUT),
        sampleItem("Bata Ringan Hebel 10cm", "PSR-005", "Pasir & Agregat", 9_500, "1883", "pcs"),
        sampleItem("Batu Belah Pondasi", "PSR-004", "Pasir & Agregat", 295_000, "8.5", "m³"),
        sampleItem("Batu Split Cor 1/2", "PSR-003", "Pasir & Agregat", 330_000, "8", "m³", active = false),
        sampleItem("Baut Baja Ringan 10x16", "PKU-003", "Paku & Baut", 78_000, "22", "dus"),
    ),
    summary = ProductCatalogSummary(60, 57, 3, 12, 7),
    hasMore = true,
    isLoading = false,
)

internal fun sampleHargaMarginState(): DaftarProdukUiState = DaftarProdukUiState(
    tab = DaftarProdukTab.HARGA,
    items = listOf(
        samplePriceItem("Acian Instan MU-301 40kg", "SMN-005", 108_000, cost = 88_000, margin = "18.52"),
        samplePriceItem("Asbes Gelombang Kecil 180x105", "ATP-005", 58_000, cost = 0, margin = null),
        samplePriceItem("Baja Ringan Kanal C75 0.75mm 6m", "BSI-004", 105_000, cost = 85_000, margin = "14.80", discount = "5"),
        samplePriceItem("Bata Ringan Hebel 10cm", "PSR-005", 9_500, cost = 7_400, margin = "22.11", tiers = 2),
        samplePriceItem("Batu Belah Pondasi", "PSR-004", 295_000, cost = 270_000, margin = "8.47"),
        samplePriceItem("Baut Baja Ringan 10x16", "PKU-003", 78_000, cost = 81_000, margin = "-3.85"),
    ),
    summary = ProductCatalogSummary(60, 57, 3, 12, 7, CatalogPricingSummary(BigDecimal("18.40"), 58, 2, 4)),
    hasMore = true,
    isLoading = false,
)

private fun samplePriceItem(
    name: String,
    sku: String,
    price: Long,
    cost: Long,
    margin: String?,
    discount: String? = null,
    tiers: Int = 0,
): ProductCatalogItem {
    val base = sampleItem(name, sku, "Pasir & Agregat", price, "40", "pcs")
    val percent = margin?.let(::BigDecimal)
    return base.copy(
        product = base.product.copy(
            catalogDiscountType = discount?.let { "PERCENTAGE" },
            catalogDiscountValue = discount?.let(::BigDecimal),
            priceTiers = List(tiers) { ProductPriceTier(minQty = BigDecimal(100L * (it + 1)), unitPrice = BigDecimal(price - 500L * (it + 1))) },
        ),
        stock = base.stock?.copy(avgCost = cost),
        effectiveRetail = CatalogEffectivePrice(price, price, percent, percent?.let { it < BigDecimal.TEN }),
    )
}

internal fun sampleProductFacets(): ProductCatalogFacets = ProductCatalogFacets(
    statusAll = 60, statusActive = 57, statusInactive = 3,
    stockAll = 60, stockRestock = 7, stockSafe = 53,
    categories = listOf("Alat Tukang", "Atap & Seng", "Besi & Baja", "Cat & Pelapis", "Kayu & Triplek", "Semen & Perekat")
        .mapIndexed { index, name -> CatalogCategoryFacet("k$index", name, 10) },
    priceConditions = mapOf(
        CatalogPriceCondition.ALL to 60, CatalogPriceCondition.NO_COST to 2, CatalogPriceCondition.LOW_MARGIN to 4,
    ),
    promos = mapOf(CatalogPromoFilter.ALL to 60, CatalogPromoFilter.DISCOUNT to 7, CatalogPromoFilter.TIER to 9),
)

private fun sampleItem(
    name: String,
    sku: String,
    category: String,
    price: Long,
    quantity: String,
    unit: String,
    status: CatalogStockStatus = CatalogStockStatus.SAFE,
    active: Boolean = true,
) = ProductCatalogItem(
    product = ProductStock(
        productId = sku,
        sku = sku,
        productName = name,
        categoryName = category,
        unitName = unit,
        quantity = BigDecimal(quantity),
        minStock = BigDecimal.TEN,
        priceBuy = BigDecimal.ZERO,
        priceRetail = BigDecimal(price),
        priceContractor = BigDecimal.ZERO,
        discount = BigDecimal.ZERO,
        isActive = active,
    ),
    stock = CatalogStock(outletId = null, quantity = BigDecimal(quantity), version = 1, status = status),
    effectiveRetail = null,
)
