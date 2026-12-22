package id.dagara.app.ui.transaksi.faktur

import android.content.Context
import android.content.Intent
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import id.dagara.app.data.local.document.DocumentSessionStore
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import kotlin.math.roundToInt

/**
 * Menghasilkan PDF Faktur Penjualan A5 (420 x 595 pt) memakai SATU fungsi gambar
 * [InvoiceA5Renderer.drawPage].
 */
fun writeInvoiceA5Pdf(
    plan: InvoiceA5DocumentPlan,
    fonts: InvoiceA5Fonts,
    outputStream: OutputStream,
    observer: InvoiceA5DrawObserver? = null,
) {
    val pdf = PdfDocument()
    try {
        val pageW = InvoiceA5PageSpec.PAGE_WIDTH_PT.roundToInt()
        val pageH = InvoiceA5PageSpec.PAGE_HEIGHT_PT.roundToInt()
        for (i in 0 until plan.pageCount) {
            val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, i + 1).create()
            val page = pdf.startPage(pageInfo)
            InvoiceA5Renderer.drawPage(page.canvas, plan, i, fonts, observer)
            pdf.finishPage(page)
        }
        pdf.writeTo(outputStream)
    } finally {
        pdf.close()
    }
}

fun createShareableInvoicePdf(
    context: Context,
    data: InvoiceA5Data,
): File {
    val fonts = InvoiceA5Fonts.loadFrom(context)
    val plan = InvoiceA5Renderer.planDocument(data, fonts)
    val docsDir = File(context.cacheDir, DocumentSessionStore.TEMP_DOCUMENTS_DIR).apply { mkdirs() }
    val safeNo = data.invoiceNumber.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "faktur" }
    val outFile = File(docsDir, "faktur-$safeNo.pdf")
    FileOutputStream(outFile).use { fos ->
        writeInvoiceA5Pdf(plan, fonts, fos)
    }
    return outFile
}

fun shareInvoiceA5Pdf(
    context: Context,
    data: InvoiceA5Data,
    onError: (String) -> Unit = {},
) {
    runCatching {
        val file = createShareableInvoicePdf(context, data)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Faktur ${data.invoiceNumber}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Bagikan Faktur PDF"))
    }.onFailure {
        onError("Faktur PDF gagal dibagikan.")
    }
}

fun printInvoiceA5Pdf(
    context: Context,
    data: InvoiceA5Data,
) {
    val fonts = InvoiceA5Fonts.loadFrom(context)
    val plan = InvoiceA5Renderer.planDocument(data, fonts)
    val printManager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
    val jobPrefix = if (data.isVoidedOrRefunded) data.status.badgeLabel else "Faktur"
    printManager.print(
        "$jobPrefix-${data.invoiceNumber}",
        InvoiceA5PrintAdapter(plan, fonts),
        PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A5)
            .setColorMode(PrintAttributes.COLOR_MODE_MONOCHROME)
            .build(),
    )
}

private class InvoiceA5PrintAdapter(
    private val plan: InvoiceA5DocumentPlan,
    private val fonts: InvoiceA5Fonts,
) : PrintDocumentAdapter() {

    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes,
        signal: CancellationSignal,
        callback: LayoutResultCallback,
        extras: Bundle?,
    ) {
        if (signal.isCanceled) {
            callback.onLayoutCancelled()
            return
        }
        callback.onLayoutFinished(
            PrintDocumentInfo.Builder("faktur-${plan.data.invoiceNumber}.pdf")
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(plan.pageCount)
                .build(),
            true,
        )
    }

    override fun onWrite(
        pages: Array<out PageRange>,
        destination: ParcelFileDescriptor,
        signal: CancellationSignal,
        callback: WriteResultCallback,
    ) {
        try {
            if (signal.isCanceled) {
                callback.onWriteCancelled()
                return
            }
            FileOutputStream(destination.fileDescriptor).use { fos ->
                writeInvoiceA5Pdf(plan, fonts, fos)
            }
            callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        } catch (error: Exception) {
            callback.onWriteFailed(error.message ?: "Faktur gagal dicetak")
        }
    }
}
