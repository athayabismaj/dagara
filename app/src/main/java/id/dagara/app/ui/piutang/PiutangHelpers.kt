package id.dagara.app.ui.piutang

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.print.pdf.PrintedPdfDocument
import id.dagara.app.data.model.ReceivablePaymentHistory
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.shared.formatDateWithYear
import id.dagara.app.ui.keuangan.shared.formatTimeDot
import id.dagara.app.ui.keuangan.shared.parseLocalDateTime
import java.io.FileOutputStream
import java.net.URLEncoder
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

internal fun formatAmountInputWithDots(digitsOnly: String): String {
    val clean = digitsOnly.filter { it.isDigit() }.trimStart('0')
    if (clean.isEmpty()) return ""
    val value = clean.toLongOrNull() ?: return clean
    val symbols = DecimalFormatSymbols(Locale.forLanguageTag("id-ID")).apply {
        groupingSeparator = '.'
    }
    return DecimalFormat("#,##0", symbols).format(value)
}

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
) {
    val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
    printManager.print(
        "Bukti-${payment.paymentNumber}",
        PiutangReceiptPrintAdapter(context, payment),
        PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A5)
            .setColorMode(PrintAttributes.COLOR_MODE_MONOCHROME)
            .build(),
    )
}

private class PiutangReceiptPrintAdapter(
    private val context: Context,
    private val payment: ReceivablePaymentHistory,
) : PrintDocumentAdapter() {
    private lateinit var attributes: PrintAttributes

    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes,
        cancellationSignal: CancellationSignal,
        callback: LayoutResultCallback,
        extras: Bundle?,
    ) {
        if (cancellationSignal.isCanceled) return callback.onLayoutCancelled()
        attributes = newAttributes
        callback.onLayoutFinished(
            PrintDocumentInfo.Builder("bukti-${payment.paymentNumber}.pdf")
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(1)
                .build(),
            true,
        )
    }

    override fun onWrite(
        pages: Array<out PageRange>,
        destination: ParcelFileDescriptor,
        cancellationSignal: CancellationSignal,
        callback: WriteResultCallback,
    ) {
        val document = PrintedPdfDocument(context, attributes)
        try {
            if (cancellationSignal.isCanceled) return callback.onWriteCancelled()
            val page = document.startPage(0)
            drawReceipt(page, payment)
            document.finishPage(page)
            FileOutputStream(destination.fileDescriptor).use(document::writeTo)
            callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        } catch (error: Exception) {
            callback.onWriteFailed(error.message ?: "Bukti pembayaran gagal dicetak")
        } finally {
            document.close()
        }
    }

    private fun drawReceipt(page: PdfDocument.Page, payment: ReceivablePaymentHistory) {
        val paint = Paint().apply {
            color = android.graphics.Color.BLACK
            textSize = 12f
        }
        val bold = Paint(paint).apply {
            isFakeBoldText = true
            textSize = 16f
        }
        val dateText = parseLocalDateTime(payment.paidAt)?.let {
            "${formatDateWithYear(it.toLocalDate())}, ${formatTimeDot(payment.paidAt)}"
        } ?: payment.paidAt
        val statusText = when {
            payment.isReversed -> "Dibatalkan"
            paymentIsPaidFull(payment) -> "Lunas"
            else -> "Sebagian"
        }
        var y = 48f
        page.canvas.drawText("BUKTI PEMBAYARAN PIUTANG", 36f, y, bold)
        y += 28f
        val lines = buildList {
            add("Nomor: ${payment.paymentNumber}")
            add("Pelanggan: ${payment.customerName}")
            add("Tanggal: $dateText")
            add("Metode: ${paymentMethodDisplay(payment.method)}")
            add("Nominal: ${formatRupiahFull(payment.amount.toLong())}")
            add("Status: $statusText")
            add("Diterima oleh: ${payment.receivedByName}")
            add("Sisa piutang sebelum: ${formatRupiahFull(payment.balanceBefore.toLong())}")
            add("Sisa piutang sesudah: ${formatRupiahFull(if (payment.isReversed) payment.balanceBefore.toLong() else payment.balanceAfter.toLong())}")
            add("Nota: ${paymentDocumentLabel(payment)}")
            if (!payment.reference.isNullOrBlank()) add("Referensi: ${payment.reference}")
            if (!payment.notes.isNullOrBlank()) add("Catatan: ${payment.notes}")
            if (payment.isReversed && !payment.reversalReason.isNullOrBlank()) {
                add("Alasan pembatalan: ${payment.reversalReason}")
            }
        }
        lines.forEach { line ->
            page.canvas.drawText(line.take(90), 36f, y, paint)
            y += 20f
        }
    }
}
