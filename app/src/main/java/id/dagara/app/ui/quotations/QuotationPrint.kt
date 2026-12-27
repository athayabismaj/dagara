package id.dagara.app.ui.quotations

import android.content.Context
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import id.dagara.app.data.model.QuotationDetail
import id.dagara.app.ui.transaksi.dokumen.A5DocumentFonts
import id.dagara.app.ui.transaksi.dokumen.A5PdfOutput
import java.io.FileOutputStream

fun printQuotationPdf(
    context: Context,
    quotation: QuotationDetail,
    storeName: String = "",
) {
    val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
    printManager.print(
        "Penawaran_${quotation.quotationNumber}",
        QuotationPrintAdapter(quotation.toDocument(storeName), A5DocumentFonts.loadFrom(context)),
        PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
            .build(),
    )
}

/** Halamannya disusun ulang setiap kali ukuran kertas di jendela cetak diganti. */
internal class QuotationPrintAdapter(
    private val document: QuotationDocument,
    private val fonts: A5DocumentFonts,
) : PrintDocumentAdapter() {
    private var pdf: QuotationPdf? = null

    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes,
        cancellationSignal: CancellationSignal?,
        callback: LayoutResultCallback,
        extras: Bundle?,
    ) {
        if (cancellationSignal?.isCanceled == true) {
            callback.onLayoutCancelled()
            return
        }
        val paper = newAttributes.mediaSize ?: PrintAttributes.MediaSize.ISO_A4
        val layout = QuotationPdf(document, fonts, paper.widthMils.toPoints(), paper.heightMils.toPoints())
        pdf = layout
        callback.onLayoutFinished(
            PrintDocumentInfo.Builder("penawaran_${document.number}.pdf")
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(layout.pageCount)
                .build(),
            true,
        )
    }

    override fun onWrite(
        pages: Array<out PageRange>?,
        destination: ParcelFileDescriptor,
        cancellationSignal: CancellationSignal?,
        callback: WriteResultCallback,
    ) {
        val layout = pdf
        if (layout == null) {
            callback.onWriteFailed("Penawaran belum siap dicetak. Coba lagi.")
            return
        }
        try {
            FileOutputStream(destination.fileDescriptor).use { output ->
                A5PdfOutput.writePdf(layout.pageCount, output, layout.width, layout.height, layout::drawPage)
            }
            callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        } catch (error: Exception) {
            callback.onWriteFailed(error.message ?: "Penawaran gagal disiapkan untuk dicetak.")
        }
    }

    private fun Int.toPoints(): Float = this * POINTS_PER_INCH / MILS_PER_INCH
}

private const val POINTS_PER_INCH = 72f
private const val MILS_PER_INCH = 1000f
