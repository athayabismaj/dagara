package id.dagara.app.ui.transaksi.suratjalan

import android.content.Context
import id.dagara.app.ui.transaksi.dokumen.A5DocumentFonts
import id.dagara.app.ui.transaksi.dokumen.A5PdfOutput
import java.io.File
import java.io.OutputStream

/**
 * Menghasilkan PDF Surat Jalan A5 (420 x 595 pt) memakai SATU fungsi gambar
 * [SuratJalanRenderer.drawPage] melalui utilitas bersama [A5PdfOutput].
 */
fun writeSuratJalanPdf(
    plan: SuratJalanDocumentPlan,
    fonts: A5DocumentFonts,
    outputStream: OutputStream,
    observer: SuratJalanDrawObserver? = null,
) {
    require(!plan.data.isBlocked) { plan.data.blockedReason ?: "Surat jalan tidak dapat dicetak." }
    require(plan.data.hasAddressForPrint) { SURAT_JALAN_MISSING_ADDRESS_MESSAGE }
    A5PdfOutput.writePdf(
        pageCount = plan.pageCount,
        outputStream = outputStream,
    ) { canvas, pageIndex ->
        SuratJalanRenderer.drawPage(canvas, plan, pageIndex, fonts, observer)
    }
}

fun createShareableSuratJalanPdf(
    context: Context,
    data: SuratJalanData,
): File {
    require(!data.isBlocked) { data.blockedReason ?: "Surat jalan tidak dapat dibuat." }
    require(data.hasAddressForPrint) { SURAT_JALAN_MISSING_ADDRESS_MESSAGE }
    val fonts = A5DocumentFonts.loadFrom(context)
    val plan = SuratJalanRenderer.planDocument(data, fonts)
    return A5PdfOutput.createShareablePdfFile(
        context = context,
        filePrefix = "surat-jalan",
        documentNumber = data.suratJalanNumber,
        pageCount = plan.pageCount,
    ) { canvas, pageIndex ->
        SuratJalanRenderer.drawPage(canvas, plan, pageIndex, fonts)
    }
}

fun shareSuratJalanPdf(
    context: Context,
    data: SuratJalanData,
    onError: (String) -> Unit = {},
) {
    if (data.isBlocked) {
        onError(data.blockedReason ?: "Surat jalan tidak dapat dibagikan.")
        return
    }
    if (!data.hasAddressForPrint) {
        onError(SURAT_JALAN_MISSING_ADDRESS_MESSAGE)
        return
    }
    runCatching {
        val file = createShareableSuratJalanPdf(context, data)
        A5PdfOutput.sharePdfFile(
            context = context,
            file = file,
            subject = "Surat jalan ${data.suratJalanNumber}",
            chooserTitle = "Bagikan Surat Jalan PDF",
            errorMessage = "Surat jalan PDF gagal dibagikan.",
            onError = onError,
        )
    }.onFailure {
        onError("Surat jalan PDF gagal dibagikan.")
    }
}

fun printSuratJalanPdf(
    context: Context,
    data: SuratJalanData,
): Boolean {
    if (data.isBlocked || !data.hasAddressForPrint) return false
    val fonts = A5DocumentFonts.loadFrom(context)
    val plan = SuratJalanRenderer.planDocument(data, fonts)
    A5PdfOutput.printPdf(
        context = context,
        jobName = "SuratJalan-${data.invoiceNumber}",
        fileName = "surat-jalan-${data.invoiceNumber}.pdf",
        pageCount = plan.pageCount,
        failMessage = "Surat jalan gagal dicetak",
    ) { canvas, pageIndex ->
        SuratJalanRenderer.drawPage(canvas, plan, pageIndex, fonts)
    }
    return true
}
