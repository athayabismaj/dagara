package id.dagara.app.ui.keuangan.shared

import android.content.Context
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.print.pdf.PrintedPdfDocument
import id.dagara.app.data.printer.paymentProofJobName
import id.dagara.app.ui.keuangan.formatRupiahFull
import java.io.FileOutputStream
import java.time.ZoneId

internal data class TagihanPrintableReceipt(
    val title: String,
    val paymentNumber: String,
    val partyLabel: String,
    val partyName: String,
    val paidAt: String,
    /** Zona waktu usaha. */
    val zone: ZoneId,
    val methodLabel: String,
    val amount: Long,
    val statusLabel: String,
    val actorLabel: String,
    val actorName: String,
    val debtLabel: String,
    val balanceBefore: Long,
    val balanceAfter: Long,
    val documentLabel: String,
    val reference: String? = null,
    val notes: String? = null,
    val isReversed: Boolean = false,
    val reversalReason: String? = null,
)

internal fun printTagihanPaymentReceipt(
    context: Context,
    receipt: TagihanPrintableReceipt,
) {
    val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
    printManager.print(
        paymentProofJobName(receipt.paymentNumber),
        TagihanReceiptPrintAdapter(context, receipt),
        PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A5)
            .setColorMode(PrintAttributes.COLOR_MODE_MONOCHROME)
            .build(),
    )
}

private class TagihanReceiptPrintAdapter(
    private val context: Context,
    private val receipt: TagihanPrintableReceipt,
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
            PrintDocumentInfo.Builder("bukti-${receipt.paymentNumber}.pdf")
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
            drawReceipt(page, receipt)
            document.finishPage(page)
            FileOutputStream(destination.fileDescriptor).use(document::writeTo)
            callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        } catch (error: Exception) {
            callback.onWriteFailed(error.message ?: "Bukti pembayaran gagal dicetak")
        } finally {
            document.close()
        }
    }

    private fun drawReceipt(page: PdfDocument.Page, receipt: TagihanPrintableReceipt) {
        val paint = Paint().apply {
            color = android.graphics.Color.BLACK
            textSize = 12f
        }
        val bold = Paint(paint).apply {
            isFakeBoldText = true
            textSize = 16f
        }
        val dateText = parseLocalDateTime(receipt.paidAt, receipt.zone)?.let {
            "${formatDateWithYear(it.toLocalDate())}, ${formatTimeDot(receipt.paidAt, receipt.zone)}"
        } ?: receipt.paidAt
        var y = 48f
        page.canvas.drawText(receipt.title, 36f, y, bold)
        y += 28f
        val lines = buildList {
            add("Nomor: ${receipt.paymentNumber}")
            add("${receipt.partyLabel}: ${receipt.partyName}")
            add("Tanggal: $dateText")
            add("Metode: ${receipt.methodLabel}")
            add("Nominal: ${formatRupiahFull(receipt.amount)}")
            add("Status: ${receipt.statusLabel}")
            add("${receipt.actorLabel}: ${receipt.actorName}")
            add("Sisa ${receipt.debtLabel} sebelum: ${formatRupiahFull(receipt.balanceBefore)}")
            add("Sisa ${receipt.debtLabel} sesudah: ${formatRupiahFull(if (receipt.isReversed) receipt.balanceBefore else receipt.balanceAfter)}")
            add("Nota: ${receipt.documentLabel}")
            if (!receipt.reference.isNullOrBlank()) add("Referensi: ${receipt.reference}")
            if (!receipt.notes.isNullOrBlank()) add("Catatan: ${receipt.notes}")
            if (receipt.isReversed && !receipt.reversalReason.isNullOrBlank()) {
                add("Alasan pembatalan: ${receipt.reversalReason}")
            }
        }
        lines.forEach { line ->
            page.canvas.drawText(line.take(90), 36f, y, paint)
            y += 20f
        }
    }
}
