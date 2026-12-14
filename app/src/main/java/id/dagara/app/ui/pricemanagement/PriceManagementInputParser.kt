package id.dagara.app.ui.pricemanagement

import id.dagara.app.data.model.ProductPriceTier
import id.dagara.app.ui.common.parseIdrDecimalInput
import id.dagara.app.ui.common.parseWholeRupiahInput
import java.math.BigDecimal
import java.math.RoundingMode

internal data class PriceTierDraft(
    val id: String? = null,
    val minQty: String = "",
    val unitPrice: String = "",
)

internal fun parseCatalogBuyPriceInput(raw: String): BigDecimal? {
    return parseIdrDecimalInput(raw)?.takeIf { it >= BigDecimal.ZERO }
}

internal fun parseCatalogWholeRupiahInput(raw: String): BigDecimal? {
    return parseWholeRupiahInput(raw)?.takeIf { it >= BigDecimal.ZERO }
}

internal fun computePriceMarginPercent(priceBuy: BigDecimal, priceSell: BigDecimal): Int? {
    if (priceBuy.compareTo(BigDecimal.ZERO) <= 0) return null
    return priceSell.subtract(priceBuy)
        .multiply(BigDecimal(100))
        .divide(priceBuy, 0, RoundingMode.HALF_UP)
        .toInt()
}

internal fun formatSignedMarginPercent(marginPercent: Int): String =
    if (marginPercent > 0) "+$marginPercent%" else "$marginPercent%"

internal fun validatePriceTierDrafts(drafts: List<PriceTierDraft>): Pair<List<ProductPriceTier>, String?> {
    val parsed = mutableListOf<ProductPriceTier>()
    var errorMsg: String? = null
    val seenQty = mutableListOf<BigDecimal>()
    for ((idx, draft) in drafts.withIndex()) {
        val qty = draft.minQty.trim().replace(',', '.').toBigDecimalOrNull()
        val price = parseCatalogWholeRupiahInput(draft.unitPrice)
        when {
            qty == null || qty <= BigDecimal.ZERO -> {
                errorMsg = "Baris ${idx + 1}: Minimal qty harus > 0."
                break
            }
            price == null || price < BigDecimal.ZERO -> {
                errorMsg = "Baris ${idx + 1}: Harga satuan tidak valid."
                break
            }
            seenQty.any { it.compareTo(qty) == 0 } -> {
                errorMsg = "Minimal qty ${qty.stripTrailingZeros().toPlainString()} duplikat."
                break
            }
            else -> {
                seenQty += qty
                parsed += ProductPriceTier(
                    id = draft.id,
                    minQty = qty,
                    unitPrice = price,
                )
            }
        }
    }
    return parsed.sortedBy { it.minQty } to errorMsg
}
