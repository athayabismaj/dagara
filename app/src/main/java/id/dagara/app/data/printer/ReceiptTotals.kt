package id.dagara.app.data.printer

import id.dagara.app.data.model.CashTransactionDetail
import java.math.BigDecimal

/** Rincian nota yang dipakai bersama oleh cetak, WhatsApp, PDF, faktur, dan pratinjau, supaya angkanya selalu sama. */
data class ReceiptTotals(
    /** Sebelum diskon. Bila server tidak mencatatnya, jumlah subtotal barang seperti yang tertulis di tiap baris. */
    val subtotal: BigDecimal,
    val itemDiscount: BigDecimal,
    val noteDiscount: BigDecimal,
    /** Ongkir pada nota lama yang totalnya memang memuat ongkir; selain itu nol. */
    val deliveryFeeInTotal: BigDecimal,
    /** Ongkir yang ditagih terpisah dari total; selain itu nol. */
    val deliveryFeeOutsideTotal: BigDecimal,
) {
    val hasDiscount: Boolean get() = itemDiscount.signum() > 0 || noteDiscount.signum() > 0
}

/**
 * Hanya memakai angka yang tercatat. Harga per satuan sudah dibulatkan, jadi harga x jumlah bisa berbeda beberapa rupiah
 * dari subtotal yang dihitung server; selisih itu bukan diskon dan tidak boleh ditampilkan sebagai diskon.
 */
fun CashTransactionDetail.receiptTotals(): ReceiptTotals {
    val itemDiscount = itemDiscountTotal.coerceAtLeast(BigDecimal.ZERO)
    val hasSubtotal = grossSubtotal.signum() > 0
    val subtotal = if (hasSubtotal) grossSubtotal else items.fold(itemDiscount) { sum, item -> sum + item.subtotal }

    val excludedTax = if (taxEnabled && taxMode.equals("EXCLUDE", ignoreCase = true)) taxAmount else BigDecimal.ZERO
    val beforeNoteDiscount = subtotal - itemDiscount + excludedTax + roundingAmount
    val fee = parseDeliveryFeeAmount(DeliveryOrderFormatter.parseDeliveryInfo(notes).deliveryFeeText)
    fun matchesTotal(discount: BigDecimal, feeInTotal: BigDecimal) =
        (beforeNoteDiscount - discount + feeInTotal).compareTo(total) == 0

    val otherDiscount = (totalDiscountAmount - itemDiscount).coerceAtLeast(BigDecimal.ZERO)
    val noteDiscount = when {
        transactionDiscountAmount.signum() > 0 -> transactionDiscountAmount
        // Tanpa subtotal server, diskon yang tidak dirinci bisa saja sudah terpotong di subtotal barang.
        hasSubtotal || matchesTotal(otherDiscount, BigDecimal.ZERO) || matchesTotal(otherDiscount, fee) -> otherDiscount
        else -> BigDecimal.ZERO
    }
    val feeInTotal = fee.takeIf { it.signum() > 0 && matchesTotal(noteDiscount, it) } ?: BigDecimal.ZERO
    return ReceiptTotals(subtotal, itemDiscount, noteDiscount, feeInTotal, fee - feeInTotal)
}
