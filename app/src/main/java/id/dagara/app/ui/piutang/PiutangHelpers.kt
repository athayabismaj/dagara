package id.dagara.app.ui.piutang

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import id.dagara.app.data.model.ReceivablePaymentHistory
import id.dagara.app.data.printer.REPRINT_MARK
import id.dagara.app.ui.common.IndonesianPhoneValidation
import id.dagara.app.ui.common.parseIndonesianPhone
import id.dagara.app.ui.keuangan.shared.TagihanPrintableReceipt
import id.dagara.app.ui.keuangan.shared.formatAmountInputWithDots as sharedFormatAmountInputWithDots
import id.dagara.app.ui.keuangan.shared.printTagihanPaymentReceipt
import java.time.ZoneId

internal fun formatAmountInputWithDots(digitsOnly: String): String =
    sharedFormatAmountInputWithDots(digitsOnly)

internal fun copyTextToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
}

/** Nomor WhatsApp pelanggan berawalan kode negara; `null` bila kosong atau terlalu pendek untuk dihubungi. */
internal fun whatsAppDigits(phoneNumber: String?): String? = when (val phone = parseIndonesianPhone(phoneNumber.orEmpty())) {
    is IndonesianPhoneValidation.Valid -> phone.e164Digits
    IndonesianPhoneValidation.ForeignCountryCode -> phoneNumber.orEmpty().filter(Char::isDigit).removePrefix("00")
    is IndonesianPhoneValidation.TooShort, IndonesianPhoneValidation.Empty -> null
}

internal fun printPiutangPaymentReceipt(
    context: Context,
    payment: ReceivablePaymentHistory,
    zone: ZoneId,
    isReprint: Boolean = false,
) {
    val statusText = when {
        payment.isReversed -> "Dibatalkan"
        paymentIsPaidFull(payment) -> "Lunas"
        else -> "Sebagian"
    }
    printTagihanPaymentReceipt(
        context = context,
        receipt = TagihanPrintableReceipt(
            title = "BUKTI PEMBAYARAN PIUTANG" + if (isReprint) " ($REPRINT_MARK)" else "",
            paymentNumber = payment.paymentNumber,
            partyLabel = "Pelanggan",
            partyName = payment.customerName,
            paidAt = payment.paidAt,
            zone = zone,
            methodLabel = paymentMethodDisplay(payment.method),
            amount = payment.amount.toLong(),
            statusLabel = statusText,
            actorLabel = "Diterima oleh",
            actorName = payment.receivedByName,
            debtLabel = "piutang",
            balanceBefore = payment.balanceBefore.toLong(),
            balanceAfter = payment.balanceAfter.toLong(),
            documentLabel = paymentDocumentLabel(payment),
            reference = payment.reference,
            notes = payment.notes,
            isReversed = payment.isReversed,
            reversalReason = payment.reversalReason,
        ),
    )
}

internal const val MISSING_PHONE_HINT =
    "Belum ada nomor WhatsApp. Pesan tetap bisa disalin, atau tekan Kirim lalu pilih kontaknya di WhatsApp. Minta pemilik menambahkan nomornya di data pelanggan."
