package id.dagara.app.ui.produk.daftar

import id.dagara.app.data.model.CatalogCategoryFacet
import id.dagara.app.data.model.CatalogStock
import id.dagara.app.data.model.CatalogStockStatus
import id.dagara.app.data.model.ProductCatalogFacets
import id.dagara.app.data.model.ProductCatalogItem
import id.dagara.app.data.model.ProductCatalogSummary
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

internal fun sampleProductFacets(): ProductCatalogFacets = ProductCatalogFacets(
    statusAll = 60, statusActive = 57, statusInactive = 3,
    stockAll = 60, stockRestock = 7, stockSafe = 53,
    categories = listOf("Alat Tukang", "Atap & Seng", "Besi & Baja", "Cat & Pelapis", "Kayu & Triplek", "Semen & Perekat")
        .mapIndexed { index, name -> CatalogCategoryFacet("k$index", name, 10) },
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
