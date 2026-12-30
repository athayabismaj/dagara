package id.dagara.app.ui.kasir.berhasil

import id.dagara.app.ui.theme.rememberDagaraColors
import androidx.compose.foundation.layout.navigationBarsPadding
import id.dagara.app.ui.common.whatsAppOpenedNotif
import id.dagara.app.ui.components.notifications.Notif
import id.dagara.app.ui.components.notifications.LocalNotifCenter
import id.dagara.app.ui.components.notifications.FailureBox
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.di.AppContainer
import id.dagara.app.data.model.DocumentBusinessProfile
import id.dagara.app.ui.checkout.CompletedSale
import id.dagara.app.ui.common.DocumentWhatsAppSheet
import id.dagara.app.ui.common.LocalDocumentProfile
import id.dagara.app.ui.common.LocalReceiptIdentity
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.common.displayStoreName
import id.dagara.app.ui.common.viewModelFactory
import id.dagara.app.ui.kasir.shared.isTabletWidth
import id.dagara.app.ui.kasir.shell.LocalKasirSidebarSignals
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.salestransactions.printTransactionReceiptPdf
import id.dagara.app.ui.transaksi.detail.buildReceiptWhatsAppMessage
import id.dagara.app.ui.transaksi.faktur.FakturPenjualanScreen
import id.dagara.app.ui.transaksi.faktur.buildInvoiceA5Data
import id.dagara.app.ui.transaksi.faktur.printInvoiceA5Pdf
import id.dagara.app.ui.transaksi.faktur.shareInvoiceA5Pdf
import id.dagara.app.ui.transaksi.suratjalan.SuratJalanScreen

private enum class SaleDocument { INVOICE, DELIVERY_NOTE }

/** Lembar "Pembayaran berhasil" di atas halaman Kasir, juga setelah aplikasi dibuka lagi. */
@Composable
internal fun PembayaranBerhasilRoute(
    sale: CompletedSale,
    container: AppContainer,
    onNewSale: () -> Unit,
    onOpenReceipt: (receiptId: String) -> Unit,
    onSetUpPrinter: () -> Unit,
) {
    val context = LocalContext.current
    val viewModel: PembayaranBerhasilViewModel = viewModel(
        factory = viewModelFactory { PembayaranBerhasilViewModel(container::loadSaleReceipt, container.salePrinter) },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val storeIdentity = LocalStoreIdentity.current
    val unsentCount = LocalKasirSidebarSignals.current.unsentCount
    var openDocument by rememberSaveable(sale.orderId) { mutableStateOf<SaleDocument?>(null) }
    var isWhatsAppOpen by rememberSaveable(sale.orderId) { mutableStateOf(false) }
    var shareFailure by remember { mutableStateOf<String?>(null) }
    val notifCenter = LocalNotifCenter.current

    // Jumlah yang belum terkirim berubah saat penjualan ini terkirim.
    LaunchedEffect(sale.orderId, unsentCount) { viewModel.show(sale) }
    LaunchedEffect(state.print.androidPrint) {
        val (detail, isReprint) = state.print.androidPrint ?: return@LaunchedEffect
        viewModel.onAndroidPrintOpened()
        printTransactionReceiptPdf(context, detail, storeIdentity, isReprint)
    }

    val receipt = state.receipt?.takeIf { state.orderId == sale.orderId }
    val profile = documentProfile()
    val document = openDocument
    if (document != null && receipt != null) {
        Box(modifier = Modifier.fillMaxSize()) {
            when (document) {
                SaleDocument.INVOICE -> InvoicePage(receipt, profile, onBack = { openDocument = null }, onMessage = { shareFailure = it })
                SaleDocument.DELIVERY_NOTE -> SuratJalanScreen(
                    transaction = receipt.detail,
                    profile = profile,
                    tenantId = container.sessionManager.readSessionUser()?.tenantId,
                    customerPhone = receipt.customerPhone,
                    onBack = { openDocument = null },
                )
            }
            FailureToClose(shareFailure) { shareFailure = null }
        }
        return
    }

    PembayaranBerhasilSheet(
        sale = sale,
        state = if (state.orderId == sale.orderId) state else PembayaranBerhasilUiState(isLoading = true),
        actions = BerhasilActions(
            onNewSale = onNewSale,
            onPrint = viewModel::print,
            onReload = { viewModel.show(sale) },
            onSetUpPrinter = onSetUpPrinter,
            onWhatsApp = { isWhatsAppOpen = true },
            onInvoice = { openDocument = SaleDocument.INVOICE },
            onDeliveryNote = { openDocument = SaleDocument.DELIVERY_NOTE },
            onOpenReceipt = { sale.receiptId?.let(onOpenReceipt) },
        ),
    )
    if (isWhatsAppOpen && receipt != null) {
        WhatsAppSheet(receipt, sale, profile, onOpened = { notifCenter?.show(it) }, onDismiss = { isWhatsAppOpen = false })
    }
}

@Composable
private fun InvoicePage(receipt: SaleReceipt, profile: DocumentBusinessProfile, onBack: () -> Unit, onMessage: (String) -> Unit) {
    val context = LocalContext.current
    val data = remember(receipt, profile) {
        buildInvoiceA5Data(tx = receipt.detail, profile = profile, isLocalUnsynced = receipt.isUnsent, cachedAtMillis = receipt.cachedAtMillis)
    }
    BackHandler(onBack = onBack)
    FakturPenjualanScreen(
        data = data,
        onBack = onBack,
        onSharePdf = { shareInvoiceA5Pdf(context, data, onMessage) },
        onPrintPdf = { printInvoiceA5Pdf(context, data) },
    )
}

@Composable
private fun WhatsAppSheet(
    receipt: SaleReceipt,
    sale: CompletedSale,
    profile: DocumentBusinessProfile,
    onOpened: (Notif) -> Unit,
    onDismiss: () -> Unit,
) {
    val message = remember(receipt, profile) {
        buildReceiptWhatsAppMessage(tx = receipt.detail, profile = profile, isLocalUnsynced = receipt.isUnsent, cachedAtMillis = receipt.cachedAtMillis)
    }
    DocumentWhatsAppSheet(
        title = "Kirim struk WhatsApp",
        documentNumber = sale.receiptNumber,
        documentSubtitle = sale.total.rupiah(),
        headerIcon = KeuanganIcons.Receipt,
        messageText = message,
        initialPhone = receipt.customerPhone,
        sourceHelperText = when {
            sale.customerName == null -> "Pelanggan umum tidak punya nomor tersimpan."
            receipt.customerPhone == null -> "${sale.customerName} belum punya nomor tersimpan."
            else -> "Nomor ${sale.customerName} dari data pelanggan."
        },
        isTablet = isTabletWidth(),
        onOpened = { phone -> onOpened(whatsAppOpenedNotif(phone)) },
        onDismiss = onDismiss,
    )
}

@Composable
private fun BoxScope.FailureToClose(failure: String?, onClose: () -> Unit) {
    if (failure == null) return
    FailureBox(
        failure,
        rememberDagaraColors(),
        Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp),
        onClose = onClose,
    )
}

/** Identitas toko untuk dokumen; yang kosong di pengaturan dokumen diambil dari data toko. */
@Composable
private fun documentProfile(): DocumentBusinessProfile {
    val profile = LocalDocumentProfile.current
    val store = LocalStoreIdentity.current
    val receipt = LocalReceiptIdentity.current
    return remember(profile, store, receipt) {
        profile.copy(
            storeName = profile.storeName.ifBlank { store.displayStoreName() },
            branchLabel = profile.branchLabel ?: store.branchLabel,
            address = profile.address ?: store.address,
            phone = profile.phone ?: store.phone,
            bankAccounts = profile.bankAccounts.ifEmpty { receipt.bankAccounts },
        )
    }
}
