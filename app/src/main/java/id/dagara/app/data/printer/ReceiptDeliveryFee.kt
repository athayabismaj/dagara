package id.dagara.app.data.printer

import java.math.BigDecimal

/**
 * Ongkir hanya tercatat di catatan transaksi; server tidak menagihnya dan tidak memasukkannya ke total. Karena itu ongkir
 * ditulis di bawah total dengan keterangan ini, sama di layar, struk, WhatsApp, dan faktur.
 */
const val DELIVERY_FEE_LABEL = "Ongkos kirim"
const val DELIVERY_FEE_OUTSIDE_TOTAL_NOTE = "(di luar total)"
const val DELIVERY_FEE_OUTSIDE_TOTAL_LABEL = "$DELIVERY_FEE_LABEL $DELIVERY_FEE_OUTSIDE_TOTAL_NOTE"

private val DECIMAL_WITH_DOT = Regex("""\d+\.\d{1,2}""")

/** `35.000`, `35000`, `35000.00`, dan `35.000,00` sama-sama Rp 35.000. */
internal fun parseDeliveryFeeAmount(text: String?): BigDecimal {
    val raw = text?.replace("Rp", "", ignoreCase = true)?.trim().orEmpty()
    val number = if (DECIMAL_WITH_DOT.matches(raw)) raw else raw.replace(".", "").replace(",", ".")
    return number.toBigDecimalOrNull()?.coerceAtLeast(BigDecimal.ZERO) ?: BigDecimal.ZERO
}
