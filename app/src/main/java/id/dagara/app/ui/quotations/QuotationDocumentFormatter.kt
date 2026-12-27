package id.dagara.app.ui.quotations

import android.content.Context
import android.content.Intent
import id.dagara.app.data.model.QuotationDetail
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val WIB_ZONE = ZoneId.of("Asia/Jakarta")

fun formatQuotationMoney(amount: BigDecimal): String {
    val formatter = NumberFormat.getNumberInstance(Locale.forLanguageTag("id-ID")).apply {
        maximumFractionDigits = 0
        minimumFractionDigits = 0
    }
    return "Rp ${formatter.format(amount.setScale(0, RoundingMode.HALF_UP))}"
}

/** Server mengirim waktu pembuatan beserta jamnya, tetapi masa berlaku hanya tanggal. */
fun formatQuotationDate(iso: String?): String {
    if (iso.isNullOrBlank()) return "-"
    val formatter = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.forLanguageTag("id-ID"))
    return runCatching { OffsetDateTime.parse(iso).atZoneSameInstant(WIB_ZONE).format(formatter) }
        .recoverCatching { Instant.parse(iso).atZone(WIB_ZONE).format(formatter) }
        .recoverCatching { LocalDate.parse(iso.take(10)).format(formatter) }
        .getOrDefault(iso.take(10))
}

fun buildQuotationShareText(quotation: QuotationDetail, storeName: String = ""): String =
    quotation.toDocument(storeName).toWhatsAppText()

fun shareQuotationText(
    context: Context,
    quotation: QuotationDetail,
    storeName: String = "",
) {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "Penawaran harga ${quotation.quotationNumber}")
        putExtra(Intent.EXTRA_TEXT, buildQuotationShareText(quotation, storeName))
    }
    context.startActivity(Intent.createChooser(sendIntent, "Kirim penawaran"))
}
