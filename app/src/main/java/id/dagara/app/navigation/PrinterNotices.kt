package id.dagara.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import id.dagara.app.data.di.AppContainer
import id.dagara.app.data.printer.PrinterErrorReason
import id.dagara.app.ui.components.notifications.Notif
import id.dagara.app.ui.components.notifications.NotifCenter
import id.dagara.app.ui.components.notifications.NotifKind
import id.dagara.app.ui.kasir.berhasil.SalePrintNotice
import id.dagara.app.ui.kasir.berhasil.problemText

/** Kabar dari printer yang tidak lagi punya halaman: uangnya sudah tercatat, hanya perangkatnya yang gagal. */
@Composable
internal fun PrinterNotices(container: AppContainer) {
    LaunchedEffect(container) {
        container.cashDrawer.failures.collect { container.notifCenter.show(drawerNotif(it)) }
    }
    LaunchedEffect(container) {
        container.salePrinter.notices.collect { keepPrintProblem(it, container) }
    }
}

/** Struk yang gagal menetap di halaman Kasir; yang gagal hanya lacinya cukup pop up. */
private fun keepPrintProblem(notice: SalePrintNotice, container: AppContainer) {
    if (notice.print.problemText() != null) {
        container.unprintedReceipts.add(notice)
        return
    }
    notice.print.drawerProblem?.let { container.notifCenter.show(drawerNotif(it)) }
}

internal fun drawerNotif(reason: PrinterErrorReason): Notif = Notif(
    NotifKind.TERTAHAN,
    "Laci tidak terbuka",
    when (reason) {
        PrinterErrorReason.NOT_CONFIGURED -> "Printer belum diatur"
        PrinterErrorReason.PERMISSION -> "Izin printer belum diberikan"
        PrinterErrorReason.BLUETOOTH_OFF -> "Bluetooth mati"
        PrinterErrorReason.CONNECT_FAILED -> "Printer tidak tersambung"
        PrinterErrorReason.WRITE_FAILED -> "Sambungan printer terputus"
        PrinterErrorReason.SYSTEM_ONLY -> "Printer bawaan Android tidak bisa"
        PrinterErrorReason.OTHER -> "Periksa printernya"
    },
)
