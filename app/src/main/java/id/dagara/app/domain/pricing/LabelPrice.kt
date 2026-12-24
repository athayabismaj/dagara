package id.dagara.app.domain.pricing

import java.math.BigDecimal

/**
 * Harga satu satuan dasar yang dicetak di label: harga umum (retail), bukan grosir atau kontraktor.
 * [amount] sama dengan yang dibayar di kasir untuk satu barang. [originalAmount] hanya ada bila sedang diskon,
 * [taxNote] hanya bila usaha memakai pajak.
 */
data class LabelPrice(
    val amount: Long,
    val originalAmount: Long? = null,
    val taxNote: String? = null,
)

object LabelPriceCalculator {

    /** [effectiveRetail] = harga umum setelah diskon katalog dari server, sebelum pajak yang ditambahkan. */
    fun calculate(retail: Long, effectiveRetail: Long, settings: PricingSettings): LabelPrice {
        val amount = PricingEngine.computeTax(effectiveRetail, settings).totalBeforeRounding
        val original = PricingEngine.computeTax(retail, settings).totalBeforeRounding
        return LabelPrice(
            amount = amount,
            originalAmount = original.takeIf { it > amount },
            taxNote = taxNote(settings),
        )
    }

    private fun taxNote(settings: PricingSettings): String? {
        if (!settings.taxEnabled || settings.taxRate.signum() <= 0) return null
        return "Termasuk ${settings.taxLabel.trim().ifEmpty { "pajak" }} ${percent(settings.taxRate)}%"
    }

    private fun percent(rate: BigDecimal): String = rate.stripTrailingZeros().toPlainString().replace('.', ',')
}
