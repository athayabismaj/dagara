package id.dagara.app.ui.transaksi.faktur

import android.content.Context
import id.dagara.app.ui.transaksi.dokumen.A5PdfOutput
import java.io.File
import java.io.OutputStream

/**
 * Menghasilkan PDF Faktur Penjualan A5 (420 x 595 pt) memakai SATU fungsi gambar
 * [InvoiceA5Renderer.drawPage] melalui utilitas bersama [A5PdfOutput].
 */
fun writeInvoiceA5Pdf(
    plan: InvoiceA5DocumentPlan,
    fonts: InvoiceA5Fonts,
    outputStream: OutputStream,
    observer: InvoiceA5DrawObserver? = null,
) {
    A5PdfOutput.writePdf(
        pageCount = plan.pageCount,
        outputStream = outputStream,
    ) { canvas, pageIndex ->
        InvoiceA5Renderer.drawPage(canvas, plan, pageIndex, fonts, observer)
    }
}

fun createShareableInvoicePdf(
    context: Context,
    data: InvoiceA5Data,
): File {
    val fonts = InvoiceA5Fonts.loadFrom(context)
    val plan = InvoiceA5Renderer.planDocument(data, fonts)
    return A5PdfOutput.createShareablePdfFile(
        context = context,
        filePrefix = "faktur",
        documentNumber = data.invoiceNumber,
        pageCount = plan.pageCount,
    ) { canvas, pageIndex ->
        InvoiceA5Renderer.drawPage(canvas, plan, pageIndex, fonts)
    }
}

fun shareInvoiceA5Pdf(
    context: Context,
    data: InvoiceA5Data,
    onError: (String) -> Unit = {},
) {
    runCatching {
        val file = createShareableInvoicePdf(context, data)
        A5PdfOutput.sharePdfFile(
            context = context,
            file = file,
            subject = "Faktur ${data.invoiceNumber}",
            chooserTitle = "Bagikan Faktur PDF",
            errorMessage = "Faktur PDF gagal dibagikan.",
            onError = onError,
        )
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
    val jobPrefix = if (data.isVoidedOrRefunded) data.status.badgeLabel else "Faktur"
    A5PdfOutput.printPdf(
        context = context,
        jobName = "$jobPrefix-${data.invoiceNumber}",
        fileName = "faktur-${data.invoiceNumber}.pdf",
        pageCount = plan.pageCount,
        failMessage = "Faktur gagal dicetak",
    ) { canvas, pageIndex ->
        InvoiceA5Renderer.drawPage(canvas, plan, pageIndex, fonts)
    }
}
