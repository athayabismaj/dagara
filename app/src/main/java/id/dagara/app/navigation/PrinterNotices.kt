package id.dagara.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import id.dagara.app.data.di.AppContainer
import id.dagara.app.data.printer.PrinterErrorReason
import id.dagara.app.ui.components.notifications.AppNotifier
import id.dagara.app.ui.kasir.berhasil.PrintStatus
import id.dagara.app.ui.kasir.berhasil.SalePrintNotice
import id.dagara.app.ui.kasir.berhasil.problemText
import id.dagara.app.ui.kasir.shared.printProblemText

/** Kabar dari printer yang tidak lagi punya halaman: uangnya sudah tercatat, hanya perangkatnya yang gagal. */
@Composable
internal fun PrinterNotices(container: AppContainer, notifier: AppNotifier) {
    LaunchedEffect(container, notifier) {
        container.cashDrawer.failures.collect(notifier::showDrawerProblem)
    }
    LaunchedEffect(container, notifier) {
        container.salePrinter.notices.collect { notice -> notifier.showPrintProblem(notice) { container.salePrinter.printAgain(notice.sale) } }
    }
}

private fun AppNotifier.showDrawerProblem(reason: PrinterErrorReason) {
    warning(title = "Laci tidak terbuka", description = printProblemText(reason), key = "cash_drawer")
}

internal fun AppNotifier.showPrintProblem(notice: SalePrintNotice, onPrintAgain: () -> Unit) {
    val problem = notice.print.problemText() ?: return notice.print.drawerProblem?.let(::showDrawerProblem) ?: Unit
    val number = notice.sale.receiptNumber
    val isFailed = notice.print.status is PrintStatus.Failed
    // Tanpa printer, mencoba lagi pasti gagal; jalan keluarnya ada di Pengaturan.
    val canPrintAgain = notice.print.status != PrintStatus.NotConfigured
    error(
        title = if (isFailed) "Struk $number gagal dicetak" else "Struk $number belum dicetak",
        description = if (canPrintAgain) problem.message else "Printer belum diatur. ${problem.message}",
        key = "print_${notice.sale.orderId}",
        actionLabel = when {
            !canPrintAgain -> null
            isFailed -> "Cetak ulang"
            else -> "Cetak struk"
        },
        onAction = if (canPrintAgain) { { onPrintAgain(); true } } else null,
        bypassServerDownSuppression = true,
    )
}
