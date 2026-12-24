package id.dagara.app.data.printer.label

import android.content.Context
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.util.Log
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** PDF label lewat dialog cetak Android: bisa ke printer kantor atau disimpan sebagai berkas. */
object LabelPdfPrinter {
    /** 200 halaman A4; lebih dari itu dialog cetak menjadi sangat lambat. */
    const val MAX_LABELS = 3_600

    /** [context] harus Activity; `false` bila layanan cetak tidak ada di perangkat ini. */
    fun print(context: Context, items: List<LabelItem>): Boolean {
        val manager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return false
        val attributes = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .setColorMode(PrintAttributes.COLOR_MODE_MONOCHROME)
            .build()
        manager.print("Label ${items.totalLabels()} lembar", LabelPdfAdapter(items, LabelRenderer.create(context)), attributes)
        return true
    }
}

/** Menulis PDF di luar thread utama, hanya halaman yang diminta, dan boleh diminta berkali-kali. */
internal class LabelPdfAdapter(
    items: List<LabelItem>,
    renderer: LabelRenderer,
    /** Satu thread: [LabelSheetWriter] tidak dipakai bersamaan. */
    private val executor: Executor = Executors.newSingleThreadExecutor(),
) : PrintDocumentAdapter() {
    private val writer = LabelSheetWriter(items, renderer)

    @Volatile
    private var grid = LabelSheetGrid(A4_WIDTH, A4_HEIGHT)

    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes,
        cancellationSignal: CancellationSignal?,
        callback: LayoutResultCallback,
        extras: Bundle?,
    ) {
        if (cancellationSignal?.isCanceled == true) return callback.onLayoutCancelled()
        val size = newAttributes.mediaSize ?: PrintAttributes.MediaSize.ISO_A4
        grid = LabelSheetGrid(size.widthMils * POINTS_PER_INCH / MILS_PER_INCH, size.heightMils * POINTS_PER_INCH / MILS_PER_INCH)
        val info = PrintDocumentInfo.Builder("label_harga.pdf")
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .setPageCount(grid.pageCount(writer.total))
            .build()
        callback.onLayoutFinished(info, oldAttributes?.mediaSize != newAttributes.mediaSize)
    }

    override fun onWrite(
        pages: Array<out PageRange>,
        destination: ParcelFileDescriptor,
        cancellationSignal: CancellationSignal?,
        callback: WriteResultCallback,
    ) {
        val current = grid
        executor.execute {
            val wanted = requestedPages(pages, current.pageCount(writer.total))
            try {
                val finished = FileOutputStream(destination.fileDescriptor).use { output ->
                    writer.writePdf(output, current, wanted) { cancellationSignal?.isCanceled == true }
                }
                if (finished) callback.onWriteFinished(pages) else callback.onWriteCancelled()
            } catch (error: IOException) {
                Log.w(TAG, "PDF label gagal ditulis", error)
                callback.onWriteFailed("PDF label gagal dibuat. Coba lagi.")
            }
        }
    }

    override fun onFinish() {
        (executor as? ExecutorService)?.shutdown()
    }

    internal companion object {
        private const val TAG = "LabelPdfAdapter"
        private const val POINTS_PER_INCH = 72
        private const val MILS_PER_INCH = 1_000
        const val A4_WIDTH = 595
        const val A4_HEIGHT = 842

        fun requestedPages(ranges: Array<out PageRange>, pageCount: Int): List<Int> =
            (0 until pageCount).filter { page -> ranges.any { page in it.start..it.end } }
    }
}
