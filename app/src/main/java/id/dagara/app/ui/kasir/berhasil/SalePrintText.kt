package id.dagara.app.ui.kasir.berhasil

import id.dagara.app.ui.kasir.shared.printProblemText

/** Bukan kegagalan: struknya keluar sendiri setelah label selesai. */
internal const val WAITING_FOR_LABELS_TEXT = "Menunggu label selesai dicetak"

internal data class SalePrintProblem(val title: String, val message: String)

/** Struk yang belum tercetak dan yang harus dilakukan kasir; `null` bila tidak ada masalah. */
internal fun SalePrint.problemText(): SalePrintProblem? {
    val drawer = if (drawerProblem != null) " dan laci tidak terbuka" else ""
    return when (status) {
        PrintStatus.Idle, PrintStatus.Checking, PrintStatus.Printing, PrintStatus.Printed -> null
        PrintStatus.NotConfigured ->
            SalePrintProblem("Printer belum diatur", "Struknya juga bisa dicetak nanti dari Riwayat.")
        PrintStatus.ReceiptMissing ->
            SalePrintProblem("Struk belum dicetak$drawer", "Isi struknya belum bisa dimuat. Tekan Cetak struk untuk mencoba lagi.")
        is PrintStatus.Failed -> SalePrintProblem(
            "Struk gagal dicetak$drawer",
            printProblemText(status.reason) + if (status.mayHavePrinted) " Periksa kertasnya dulu. Bila struknya belum keluar, tekan Cetak ulang." else "",
        )
    }
}
