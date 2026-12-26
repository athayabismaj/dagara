package id.dagara.app.ui.kasir.shared

import id.dagara.app.data.printer.PrinterErrorReason

/** Sebab printer gagal untuk kasir. */
internal fun printProblemText(reason: PrinterErrorReason): String = when (reason) {
    PrinterErrorReason.NOT_CONFIGURED -> "Printer belum diatur."
    PrinterErrorReason.PERMISSION -> "Izinkan aplikasi memakai printer lewat Pengaturan."
    PrinterErrorReason.BLUETOOTH_OFF -> "Bluetooth mati. Nyalakan Bluetooth lalu coba lagi."
    PrinterErrorReason.CONNECT_FAILED -> "Printer tidak tersambung. Pastikan printer menyala dan dekat."
    PrinterErrorReason.WRITE_FAILED -> "Sambungan ke printer terputus."
    PrinterErrorReason.SYSTEM_ONLY -> "Printer bawaan Android hanya mencetak lewat jendela cetak Android."
    PrinterErrorReason.OTHER -> "Printer bermasalah. Periksa printer lalu coba lagi."
}
