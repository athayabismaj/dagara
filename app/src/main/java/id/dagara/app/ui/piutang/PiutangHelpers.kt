package id.dagara.app.ui.piutang

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import id.dagara.app.data.model.ReceivablePaymentHistory
import id.dagara.app.ui.keuangan.shared.TagihanPrintableReceipt
import id.dagara.app.ui.keuangan.shared.formatAmountInputWithDots as sharedFormatAmountInputWithDots
import id.dagara.app.ui.keuangan.shared.printTagihanPaymentReceipt
import java.net.URLEncoder
import java.time.ZoneId

internal fun formatAmountInputWithDots(digitsOnly: String): String =
    sharedFormatAmountInputWithDots(digitsOnly)

internal fun copyTextToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
}

internal fun sendPiutangWhatsAppReminder(
    context: Context,
    message: String,
    phoneNumber: String?,
) {
    val cleanPhone = phoneNumber?.filter { it.isDigit() }?.let { raw ->
        when {
            raw.startsWith("0") -> "62" + raw.drop(1)
            raw.startsWith("62") -> raw
            raw.startsWith("8") -> "62$raw"
            else -> raw
        }
    }

    if (!cleanPhone.isNullOrBlank() && cleanPhone.length >= 8) {
        try {
            val encodedMsg = URLEncoder.encode(message, "UTF-8")
            val directUri = Uri.parse("https://api.whatsapp.com/send?phone=$cleanPhone&text=$encodedMsg")
            val directIntent = Intent(Intent.ACTION_VIEW, directUri).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(directIntent)
            return
        } catch (_: Exception) {
            // Fallback ke ACTION_SEND bila tautan langsung gagal dibuka
        }
    }

    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "Pengingat tagihan piutang")
        putExtra(Intent.EXTRA_TEXT, message)
        flags = Intent.FLAG_ACTIVITY_NEW_TASK
    }

    try {
        val waIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            setPackage("com.whatsapp")
            putExtra(Intent.EXTRA_TEXT, message)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(waIntent)
    } catch (_: Exception) {
        val chooser = Intent.createChooser(sendIntent, "Kirim pengingat tagihan").apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(chooser)
    }
}

internal fun printPiutangPaymentReceipt(
    context: Context,
    payment: ReceivablePaymentHistory,
    zone: ZoneId,
) {
    val statusText = when {
        payment.isReversed -> "Dibatalkan"
        paymentIsPaidFull(payment) -> "Lunas"
        else -> "Sebagian"
    }
    printTagihanPaymentReceipt(
        context = context,
        receipt = TagihanPrintableReceipt(
            title = "BUKTI PEMBAYARAN PIUTANG",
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
