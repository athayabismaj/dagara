package id.dagara.app.ui.pricemanagement

import id.dagara.app.data.costing.ProductMargin
import id.dagara.app.data.model.ProductPriceTier
import id.dagara.app.ui.common.parseIdrDecimalInput
import id.dagara.app.ui.common.parseWholeRupiahInput
import java.math.BigDecimal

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

internal fun formatSignedMarginPercent(marginPercent: Int): String =
    if (marginPercent > 0) "+$marginPercent%" else "$marginPercent%"

/** Teks margin di sebelah isian harga: "Margin +14%", "Rugi 5%", atau "Rugi" bila harga neto 0. */
internal fun ProductMargin.formLabel(signed: Boolean = false): String {
    val rounded = roundedPercent
    return when {
        !hasCost -> "Isi harga beli untuk margin"
        rounded == null -> "Rugi"
        isLoss -> if (rounded == 0) "Rugi <1%" else "Rugi ${-rounded}%"
        signed -> "Margin ${formatSignedMarginPercent(rounded)}"
        else -> "Margin $rounded%"
    }
}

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
