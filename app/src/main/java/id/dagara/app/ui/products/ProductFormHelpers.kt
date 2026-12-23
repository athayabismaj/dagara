package id.dagara.app.ui.products

import id.dagara.app.data.costing.ProductMargin
import id.dagara.app.data.model.ProductUnit
import id.dagara.app.domain.pricing.PricingSettings
import id.dagara.app.ui.common.parseIdrDecimalInput
import id.dagara.app.ui.common.parseWholeRupiahInput
import java.math.BigDecimal

internal fun List<ProductUnit>.selectedUnitLabel(unitId: String): String {
    return firstOrNull { unit -> unit.id == unitId }?.let { unit ->
        "${unit.name} (${unit.symbol})"
    } ?: "Pilih satuan"
}

/** Teks margin retail pada formulir produk; diskon katalog yang tersimpan di formulir ikut dihitung. */
internal fun ProductFormInput.retailMarginText(tax: PricingSettings): String = marginText(priceRetail, tax)

/** Harga kontraktor kosong atau 0 berarti pelanggan kontraktor membayar harga retail. */
internal fun ProductFormInput.contractorMarginText(tax: PricingSettings): String {
    val price = parseWholeRupiahInput(priceContractor)
    return if (price == null || price.signum() == 0) "Ikut harga retail" else marginText(priceContractor, tax)
}

private fun ProductFormInput.marginText(sellPrice: String, tax: PricingSettings): String {
    val cost = parseIdrDecimalInput(priceBuy) ?: BigDecimal.ZERO
    val price = parseWholeRupiahInput(sellPrice)
    if (cost.signum() > 0 && (price == null || price.signum() == 0)) return "Isi harga jual untuk margin"
    return ProductMargin.of(
        price = price ?: BigDecimal.ZERO,
        discountType = catalogDiscountType,
        discountValue = catalogDiscountValue.toProductDecimalOrNull(),
        cost = cost,
        tax = tax,
    ).formLabel()
}

/** Teks margin di sebelah isian harga: "Margin 14%", "Rugi 5%", atau "Rugi" bila harga neto 0. */
internal fun ProductMargin.formLabel(): String {
    val rounded = roundedPercent
    return when {
        !hasCost -> "Isi harga beli untuk margin"
        rounded == null -> "Rugi"
        isLoss -> if (rounded == 0) "Rugi <1%" else "Rugi ${-rounded}%"
        else -> "Margin $rounded%"
    }
}

internal fun generateSku(productName: String): String {
    val prefix = productName
        .filter(Char::isLetterOrDigit)
        .uppercase()
        .take(3)
        .ifBlank { "PRD" }
    return "$prefix-${System.currentTimeMillis().toString().takeLast(6)}"
}
