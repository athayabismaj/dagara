package id.dagara.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import id.dagara.app.data.di.AppContainer
import id.dagara.app.ui.components.notifications.AppNotifier
import id.dagara.app.ui.kasir.shared.printProblemText

/** Kabar dari printer yang tidak lagi punya halaman: uangnya sudah tercatat, hanya perangkatnya yang gagal. */
@Composable
internal fun PrinterNotices(container: AppContainer, notifier: AppNotifier) {
    LaunchedEffect(container, notifier) {
        container.cashDrawer.failures.collect { reason ->
            notifier.warning(title = "Laci tidak terbuka", description = printProblemText(reason), key = "cash_drawer")
        }
    }
}
