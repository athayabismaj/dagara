package id.dagara.app.data.costing

import id.dagara.app.data.model.ProductStock
import id.dagara.app.domain.pricing.PricingEngine
import id.dagara.app.domain.pricing.PricingSettings
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Margin satu satuan dasar, sama dengan `effective.*` dari server (docs/openapi `ProductEffectivePriceData`):
 * harga setelah diskon katalog, dikurangi pajak bila mode INCLUDE, dibagi harga jual neto.
 *
 * Dipakai layar yang menghitung dari isian yang sedang diketik. Layar yang membaca data server memakai angka
 * server langsung.
 */
data class ProductMargin(
    val effectivePrice: Long,
    val netPrice: Long,
    /** Belum dibulatkan. `null` bila harga beli belum diisi atau harga neto 0. */
    val percent: BigDecimal?,
    val hasCost: Boolean,
) {
    /** Dijual tanpa sisa untuk menutup harga beli, termasuk saat harga neto 0. */
    val isLoss: Boolean get() = hasCost && (percent == null || percent.signum() < 0)

    val isLow: Boolean get() = hasCost && (percent == null || percent < LOW_MARGIN_PERCENT)

    /** Dibulatkan seperti `marginPct` dari server (2 desimal). */
    val serverPercent: BigDecimal? get() = percent?.setScale(2, RoundingMode.HALF_UP)

    val roundedPercent: Int? get() = serverPercent?.setScale(0, RoundingMode.HALF_UP)?.toInt()

    companion object {
        private val LOW_MARGIN_PERCENT = BigDecimal.TEN
        private val HUNDRED = BigDecimal(100)
        private const val PERCENT_SCALE = 8

        fun of(
            price: BigDecimal,
            discountType: String?,
            discountValue: BigDecimal?,
            cost: BigDecimal,
            tax: PricingSettings,
        ): ProductMargin {
            val gross = price.setScale(0, RoundingMode.HALF_UP).max(BigDecimal.ZERO)
            val discount = when (discountType) {
                "PERCENTAGE" -> gross.multiply(discountValue ?: BigDecimal.ZERO).divide(HUNDRED, 0, RoundingMode.HALF_UP)
                "FIXED_AMOUNT" -> (discountValue ?: BigDecimal.ZERO).setScale(0, RoundingMode.HALF_UP)
                else -> BigDecimal.ZERO
            }.max(BigDecimal.ZERO).min(gross)
            val effective = gross.subtract(discount).toLong()
            val net = PricingEngine.computeTax(effective, tax).taxableBase
            val hasCost = cost.signum() > 0
            val percent = if (hasCost && net > 0) {
                val netDecimal = BigDecimal.valueOf(net)
                netDecimal.subtract(cost).multiply(HUNDRED).divide(netDecimal, PERCENT_SCALE, RoundingMode.HALF_UP)
            } else {
                null
            }
            return ProductMargin(effective, net, percent, hasCost)
        }

        /** Margin harga retail; diskon tanpa jenis (data lama) dianggap nominal rupiah. */
        fun ofRetail(product: ProductStock, tax: PricingSettings): ProductMargin {
            val type = product.catalogDiscountType
            return of(
                price = product.priceRetail,
                discountType = type ?: "FIXED_AMOUNT",
                discountValue = if (type != null) product.catalogDiscountValue else product.discount,
                cost = product.priceBuy,
                tax = tax,
            )
        }
    }
}
