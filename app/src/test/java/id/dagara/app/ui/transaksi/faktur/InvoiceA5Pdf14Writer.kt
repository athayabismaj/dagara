package id.dagara.app.ui.transaksi.faktur

import id.dagara.app.ui.transaksi.dokumen.writeA5VectorPdf14
import java.io.OutputStream

/**
 * Penulis vektor PDF 1.4 untuk unit test Faktur Penjualan A5 yang memakai
 * utilitas bersama [writeA5VectorPdf14] dan fungsi gambar tunggal [InvoiceA5Renderer.drawPageInternal].
 */
internal fun writeInvoiceA5VectorPdf14(
    plan: InvoiceA5DocumentPlan,
    fonts: InvoiceA5Fonts,
    outputStream: OutputStream,
    observer: InvoiceA5DrawObserver? = null,
) {
    writeA5VectorPdf14(
        pageCount = plan.pageCount,
        fonts = fonts,
        outputStream = outputStream,
        pageWidthPt = InvoiceA5PageSpec.PAGE_WIDTH_PT,
        pageHeightPt = InvoiceA5PageSpec.PAGE_HEIGHT_PT,
    ) { canvas, pageIndex, vectorSink ->
        InvoiceA5Renderer.drawPageInternal(canvas, plan, pageIndex, fonts, observer, vectorSink)
    }
}
