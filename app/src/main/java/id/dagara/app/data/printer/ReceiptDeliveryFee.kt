package id.dagara.app.data.printer

import id.dagara.app.data.model.CashTransactionDetail
import java.math.BigDecimal

/**
 * Ongkir hanya tercatat di catatan transaksi; server tidak menagihnya dan tidak memasukkannya ke total. Karena itu ongkir
 * ditulis di bawah total dengan keterangan ini, sama di layar, struk, WhatsApp, dan faktur.
 */
const val DELIVERY_FEE_LABEL = "Ongkos kirim"
const val DELIVERY_FEE_OUTSIDE_TOTAL_NOTE = "(di luar total)"
const val DELIVERY_FEE_OUTSIDE_TOTAL_LABEL = "$DELIVERY_FEE_LABEL $DELIVERY_FEE_OUTSIDE_TOTAL_NOTE"

/** Rincian nota yang dipakai bersama oleh semua bentuk struk, supaya ongkir tidak pernah terbaca sebagai diskon. */
data class ReceiptAdjustments(
    val noteDiscount: BigDecimal,
    /** Ongkir pada nota lama yang totalnya memang memuat ongkir; selain itu nol. */
    val deliveryFeeInTotal: BigDecimal,
    /** Ongkir yang ditagih terpisah dari total; selain itu nol. */
    val deliveryFeeOutsideTotal: BigDecimal,
)

fun CashTransactionDetail.receiptAdjustments(): ReceiptAdjustments {
    val gross = items.fold(BigDecimal.ZERO) { acc, item -> acc.add(item.priceAtTransaction.multiply(item.quantity)) }
    val itemSubtotal = items.fold(BigDecimal.ZERO) { acc, item -> acc.add(item.subtotal) }
    val itemDiscount = gross.subtract(itemSubtotal).coerceAtLeast(BigDecimal.ZERO)
    val excludedTax = if (taxEnabled && taxMode.equals("EXCLUDE", ignoreCase = true)) taxAmount else BigDecimal.ZERO
    val recordedDiscount = transactionDiscountAmount.takeIf { it > BigDecimal.ZERO }
        ?: totalDiscountAmount.subtract(itemDiscount).coerceAtLeast(BigDecimal.ZERO)
    val totalWithoutFee = itemSubtotal.add(excludedTax).add(roundingAmount)

    val fee = parseDeliveryFeeAmount(DeliveryOrderFormatter.parseDeliveryInfo(notes).deliveryFeeText)
    val isFeeInTotal = fee > BigDecimal.ZERO &&
        totalWithoutFee.subtract(recordedDiscount).add(fee).compareTo(total) == 0
    val feeInTotal = if (isFeeInTotal) fee else BigDecimal.ZERO
    // Nota lama tidak selalu mencatat diskonnya; selisih terhadap total adalah diskon, ongkir di luar total tidak dihitung.
    val noteDiscount = recordedDiscount.takeIf { it > BigDecimal.ZERO }
        ?: totalWithoutFee.add(feeInTotal).subtract(total).coerceAtLeast(BigDecimal.ZERO)
    return ReceiptAdjustments(noteDiscount, feeInTotal, fee.subtract(feeInTotal))
}

private val DECIMAL_WITH_DOT = Regex("""\d+\.\d{1,2}""")

/** `35.000`, `35000`, `35000.00`, dan `35.000,00` sama-sama Rp 35.000. */
private fun parseDeliveryFeeAmount(text: String?): BigDecimal {
    val raw = text?.replace("Rp", "", ignoreCase = true)?.trim().orEmpty()
    val number = if (DECIMAL_WITH_DOT.matches(raw)) raw else raw.replace(".", "").replace(",", ".")
    return number.toBigDecimalOrNull()?.coerceAtLeast(BigDecimal.ZERO) ?: BigDecimal.ZERO
}
