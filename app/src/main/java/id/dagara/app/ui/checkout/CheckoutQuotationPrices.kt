package id.dagara.app.ui.checkout

import id.dagara.app.data.model.CashTransactionItem
import id.dagara.app.data.model.CheckoutDiscount
import id.dagara.app.data.model.QuotationDetail
import id.dagara.app.data.model.QuotationItemDetail
import id.dagara.app.domain.pricing.DiscountSource
import id.dagara.app.domain.pricing.DiscountType
import id.dagara.app.domain.pricing.QuotationLineOverride
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

/**
 * Harga satu baris RAB, per satuan yang tertulis di RAB. Seperti di server, harga ini hanya berlaku selama satuan baris sama
 * dengan satuan di RAB. Dipakai untuk tampilan; server tetap menentukan harga lewat `quotationId`.
 */
data class QuotationLinePrice(
    val unitPrice: BigDecimal,
    val discountType: String? = null,
    val discountValue: BigDecimal = BigDecimal.ZERO,
    val isCatalogDiscount: Boolean = false,
    val isSecondaryUnit: Boolean = false,
    /** Hari terakhir harga ini berlaku; kosong bila penawarannya tidak menyebutkan. */
    val validUntil: LocalDate? = null,
)

internal fun CartItem.quotationOverride(): QuotationLineOverride? {
    val quoted = quotationPrice?.takeIf { it.isSecondaryUnit == isSecondaryUnit } ?: return null
    val factor = secondaryUnitFactor?.takeIf { isSecondaryUnit && it.signum() > 0 } ?: BigDecimal.ONE
    val type = DiscountType.entries.firstOrNull { it.name == quoted.discountType }
    return QuotationLineOverride(
        // Server menyimpan harga dasar dalam rupiah bulat, jadi pembagian ini mengembalikan angka yang sama persis.
        baseUnitPrice = quoted.unitPrice.divide(factor, 0, RoundingMode.HALF_UP).toLong(),
        discountSource = when {
            type == null -> DiscountSource.NONE
            quoted.isCatalogDiscount -> DiscountSource.CATALOG
            else -> DiscountSource.MANUAL
        },
        discountType = type,
        discountValue = quoted.discountValue,
    )
}

/** Isi RAB untuk keranjang. RAB yang lewat masa berlakunya memakai harga biasa, sama seperti di server. */
internal class QuotationCartSource(quotation: QuotationDetail, nowMillis: Long) {
    private val validUntil = quotation.lastValidDay()
    private val isExpired = validUntil != null && validUntil < storeDate(nowMillis)

    val items: List<CashTransactionItem> = quotation.items.map { item ->
        CashTransactionItem(
            productId = item.productId,
            productName = item.productName,
            unitId = item.unitId,
            unitName = item.unitName,
            quantity = item.quantity,
            priceAtTransaction = item.unitPrice,
            subtotal = item.subtotal,
            note = item.note,
        )
    }

    val prices: Map<Pair<String, String>, QuotationLinePrice> =
        if (isExpired) emptyMap() else quotation.items.associate { (it.productId to it.unitId) to it.toLinePrice(validUntil) }

    val transactionDiscount: CheckoutDiscount? = quotation.transactionDiscountType
        ?.takeIf { !isExpired && quotation.transactionDiscountValue.signum() > 0 }
        ?.let { CheckoutDiscount(it, quotation.transactionDiscountValue) }
}

private fun QuotationItemDetail.toLinePrice(validUntil: LocalDate?): QuotationLinePrice {
    val discount = catalogDiscount ?: discountType?.let { CheckoutDiscount(it, discountValue) }
    return QuotationLinePrice(
        unitPrice = unitPrice,
        discountType = discount?.type?.name,
        discountValue = discount?.value ?: BigDecimal.ZERO,
        isCatalogDiscount = catalogDiscount != null,
        validUntil = validUntil,
    )
}

/** Berlaku sampai akhir hari `validUntil` waktu toko (WIB); tanggal yang tidak terbaca dianggap masih berlaku. */
private fun QuotationDetail.lastValidDay(): LocalDate? = runCatching { LocalDate.parse(validUntil.orEmpty().take(10)) }.getOrNull()

/** Satu pesanan hanya bisa memakai satu RAB; harga RAB sebelumnya dilepas bila RAB lain yang dipakai. */
internal fun CheckoutUiState.itemsWithoutOtherQuotation(quotationId: String?): List<CartItem> =
    if (quotationId == null || quotationId == activeQuotationId) cartItems else cartItems.map { it.copy(quotationPrice = null) }
