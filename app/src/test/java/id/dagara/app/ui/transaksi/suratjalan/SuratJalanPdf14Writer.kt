package id.dagara.app.ui.transaksi.suratjalan

import id.dagara.app.ui.transaksi.dokumen.A5DocumentFonts
import id.dagara.app.ui.transaksi.dokumen.A5PageSpec
import id.dagara.app.ui.transaksi.dokumen.writeA5VectorPdf14
import java.io.OutputStream

/**
 * Penulis vektor PDF 1.4 untuk unit test Surat Jalan A5 memakai utilitas bersama
 * [writeA5VectorPdf14] dan fungsi gambar tunggal [SuratJalanRenderer.drawPageInternal].
 */
internal fun writeSuratJalanVectorPdf14(
    plan: SuratJalanDocumentPlan,
    fonts: A5DocumentFonts,
    outputStream: OutputStream,
    observer: SuratJalanDrawObserver? = null,
) {
    require(!plan.data.isBlocked) { plan.data.blockedReason ?: "Surat jalan tidak dapat dicetak." }
    require(plan.data.hasAddressForPrint) { SURAT_JALAN_MISSING_ADDRESS_MESSAGE }
    writeA5VectorPdf14(
        pageCount = plan.pageCount,
        fonts = fonts,
        outputStream = outputStream,
        pageWidthPt = A5PageSpec.PAGE_WIDTH_PT,
        pageHeightPt = A5PageSpec.PAGE_HEIGHT_PT,
    ) { canvas, pageIndex, vectorSink ->
        SuratJalanRenderer.drawPageInternal(canvas, plan, pageIndex, fonts, observer, vectorSink)
    }
}
