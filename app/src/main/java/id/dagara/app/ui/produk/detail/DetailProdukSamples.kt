package id.dagara.app.ui.produk.detail

import id.dagara.app.data.model.CatalogEffectivePrice
import id.dagara.app.data.model.CatalogStock
import id.dagara.app.data.model.CatalogStockStatus
import id.dagara.app.data.model.ProductCatalogDetail
import id.dagara.app.data.model.ProductStock
import java.math.BigDecimal

/** Contoh dari desain, untuk preview dan screenshot. */
internal fun sampleDetailProdukState(): DetailProdukUiState = DetailProdukUiState(
    detail = ProductCatalogDetail(
        product = ProductStock(
            productId = "p1",
            sku = "ATP-005",
            productName = "Asbes Gelombang Kecil 180x105",
            categoryName = "Atap & Seng",
            unitName = "lembar",
            quantity = BigDecimal("9"),
            minStock = BigDecimal("20"),
            priceBuy = BigDecimal("46000"),
            priceRetail = BigDecimal("58000"),
            priceContractor = BigDecimal("55000"),
            discount = BigDecimal.ZERO,
            isActive = true,
            avgCost = BigDecimal("46000"),
        ),
        stock = CatalogStock(
            outletId = "o1",
            quantity = BigDecimal("9"),
            version = 1,
            status = CatalogStockStatus.LOW,
            avgCost = 46_000,
            stockValue = 414_000,
        ),
        retail = CatalogEffectivePrice(58_000, 58_000, BigDecimal("20.69"), false),
        contractor = CatalogEffectivePrice(55_000, 55_000, BigDecimal("16.36"), false),
    ),
    access = DetailProdukAccess(canSeeCost = true, canManage = true, canOpenStockCard = true, canRecordPurchase = true),
    isLoading = false,
)
