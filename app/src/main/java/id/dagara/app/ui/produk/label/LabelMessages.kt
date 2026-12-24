package id.dagara.app.ui.produk.label

import id.dagara.app.data.printer.PrinterErrorReason
import id.dagara.app.data.printer.label.LabelJob
import id.dagara.app.data.printer.label.LabelJobStatus
import id.dagara.app.ui.transaksi.formatCountId

internal fun formatLabelCount(count: Int): String = "${formatCountId(count.toLong())} label"

internal fun printerMessage(reason: PrinterErrorReason): String = when (reason) {
    PrinterErrorReason.NOT_CONFIGURED -> "Printer belum dipilih."
    PrinterErrorReason.PERMISSION -> "Izinkan Bluetooth supaya label bisa dikirim ke printer."
    PrinterErrorReason.BLUETOOTH_OFF -> "Bluetooth mati. Nyalakan Bluetooth, lalu coba lagi."
    PrinterErrorReason.CONNECT_FAILED -> "Printer tidak tersambung. Nyalakan printer, lalu coba lagi."
    PrinterErrorReason.WRITE_FAILED -> "Sambungan ke printer terputus. Periksa printer dan kertasnya."
    PrinterErrorReason.SYSTEM_ONLY -> "Printer yang dipilih hanya bisa mencetak lewat PDF A4."
    PrinterErrorReason.OTHER -> "Printer gagal mencetak. Periksa printer, lalu coba lagi."
}

internal fun jobTitle(job: LabelJob): String {
    val queue = job.queue
    return when {
        job.status == LabelJobStatus.FINISHED -> "${formatLabelCount(queue.total)} terkirim ke printer"
        job.status == LabelJobStatus.RUNNING -> "Mencetak ${formatCountId(minOf(queue.sent + 1, queue.total).toLong())} dari ${formatLabelCount(queue.total)}"
        queue.sent == 0 -> "Label belum tercetak"
        else -> "Terkirim ${formatCountId(queue.sent.toLong())} dari ${formatLabelCount(queue.total)}"
    }
}

/** "Terakhir: Besi Beton 10mm, label 2 dari 3." */
internal fun lastSentText(job: LabelJob): String? = job.queue.positionOf(job.queue.sent)?.let {
    "Terakhir: ${it.item.productName}, label ${it.copy} dari ${it.copies}."
}

internal fun resumeTargetText(job: LabelJob, from: Int): String? = job.queue.positionOf(from)?.let {
    "${it.item.productName}, label ${it.copy} dari ${it.copies}"
}

internal fun barcodeProblemText(problem: BarcodeProblem): String = when (problem) {
    BarcodeProblem.TOO_LONG -> "SKU terlalu panjang untuk kertas ini"
    BarcodeProblem.UNSUPPORTED -> "SKU memakai huruf yang tidak bisa dijadikan barcode"
}

internal fun printedOldText(change: LabelChange): String =
    "${formatLabelCount(change.printedCopies)} sudah tercetak dengan ${if (change.isPriceChanged) "harga" else "data"} lama."

internal fun goneText(change: LabelChange): String =
    "Produk ini sudah dihapus atau dinonaktifkan. ${formatLabelCount(change.unprintedCopies)} tidak dicetak."
