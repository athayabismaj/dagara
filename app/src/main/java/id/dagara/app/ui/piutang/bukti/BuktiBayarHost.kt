package id.dagara.app.ui.piutang.bukti

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.printer.PaymentProofPrinter
import id.dagara.app.data.printer.ReceivablePaymentSlipFormatter
import id.dagara.app.data.repository.ReceivableRepository
import id.dagara.app.ui.common.DocumentWhatsAppSheet
import id.dagara.app.ui.common.LocalBusinessZone
import id.dagara.app.ui.common.toRupiahText
import id.dagara.app.ui.common.viewModelFactory
import id.dagara.app.ui.kasir.shared.isTabletWidth
import id.dagara.app.ui.kasir.shell.KasirTujuan
import id.dagara.app.ui.kasir.shell.LocalKasirNavigator
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.piutang.printPiutangPaymentReceipt

@Composable
internal fun buktiBayarViewModel(repository: ReceivableRepository, printer: PaymentProofPrinter): BuktiBayarViewModel =
    viewModel(factory = viewModelFactory { BuktiBayarViewModel(repository, printer::print, printer::isReprint) })

/** Bukti bayar kasir di atas halaman piutang mana pun, beserta WhatsApp dan jendela cetak Android-nya. */
@Composable
internal fun BuktiBayarHost(viewModel: BuktiBayarViewModel, recorded: RecordedPayment?, isJustRecorded: Boolean, onDone: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val paymentId = state.paymentId ?: return
    val context = LocalContext.current
    val zone = LocalBusinessZone.current
    val navigator = LocalKasirNavigator.current
    var isWhatsAppOpen by rememberSaveable(paymentId) { mutableStateOf(false) }

    LaunchedEffect(state.androidPrint) {
        val (payment, isReprint) = state.androidPrint ?: return@LaunchedEffect
        viewModel.onAndroidPrintOpened()
        printPiutangPaymentReceipt(context, payment, zone, isReprint)
    }

    BuktiBayarSheet(
        state = state,
        recorded = recorded,
        isJustRecorded = isJustRecorded,
        actions = BuktiBayarActions(
            onPrint = viewModel::onPrintClicked,
            onWhatsApp = { isWhatsAppOpen = true },
            onReload = viewModel::reload,
            onSetUpPrinter = { navigator?.invoke(KasirTujuan.PRINTER) },
            onDone = onDone,
        ),
    )

    val proof = state.proof ?: return
    val debt = state.debt ?: return
    if (isWhatsAppOpen) {
        DocumentWhatsAppSheet(
            title = "Kirim bukti WhatsApp",
            documentNumber = proof.payment.paymentNumber,
            documentSubtitle = "${proof.payment.amount.toRupiahText()} · ${proof.payment.customerName}",
            headerIcon = KeuanganIcons.Receipt,
            messageText = remember(proof, debt, zone) { ReceivablePaymentSlipFormatter.whatsAppText(proof, debt, zone) },
            initialPhone = proof.customerPhone,
            sourceHelperText = if (proof.customerPhone == null) {
                "${proof.payment.customerName} belum punya nomor tersimpan."
            } else {
                "Nomor ${proof.payment.customerName} dari data pelanggan."
            },
            isTablet = isTabletWidth(),
            onDismiss = { isWhatsAppOpen = false },
        )
    }
}
