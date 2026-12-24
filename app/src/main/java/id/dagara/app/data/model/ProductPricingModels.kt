package id.dagara.app.data.model

import java.math.BigDecimal

data class PricingTier(val minQty: BigDecimal, val unitPrice: Long)

/** Seluruh harga jual satu produk; [contractor] `null` = ikut harga retail, [discount] `null` = tanpa diskon. */
data class ProductPricing(
    val retail: Long,
    val contractor: Long?,
    val discount: CatalogDiscount?,
    val tiers: List<PricingTier>,
)

/** Koreksi harga beli; hanya dibuat bila nilainya benar-benar diubah pengguna. */
data class ProductCostChange(
    val newUnitCost: Long,
    val expectedUnitCost: Long,
    val reason: String,
)

data class ProductPricingUpdate(
    /** `updatedAt` yang diterima dari server, dikirim balik tanpa diubah. */
    val expectedUpdatedAt: String,
    val pricing: ProductPricing,
    val cost: ProductCostChange?,
)
