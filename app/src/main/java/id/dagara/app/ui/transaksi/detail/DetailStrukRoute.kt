package id.dagara.app.ui.transaksi.detail

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.di.AppContainer
import id.dagara.app.data.di.cashierShiftReader
import id.dagara.app.data.di.onServerCashMoved
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.receiptNumber
import id.dagara.app.data.model.remainingAmount
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.data.repository.ManagerApprovalRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.transactions.PhoneSaleState
import id.dagara.app.data.transactions.PhoneSalesReader
import id.dagara.app.data.transactions.ReversalType
import id.dagara.app.navigation.AppAccessPolicy
import id.dagara.app.navigation.AppCapability
import id.dagara.app.ui.cashier.transactions.TransactionActionDialogs
import id.dagara.app.ui.cashier.transactions.transactionActionAccess
import id.dagara.app.ui.common.DocumentWhatsAppSheet
import id.dagara.app.ui.common.LocalDocumentProfile
import id.dagara.app.ui.common.LocalReceiptIdentity
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.common.displayStoreName
import id.dagara.app.ui.common.viewModelFactory
import id.dagara.app.ui.common.whatsAppOpenedNotif
import id.dagara.app.ui.components.notifications.LocalNotifCenter
import id.dagara.app.ui.components.notifications.NotifOnce
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.salestransactions.CetakStrukPreviewDialog
import id.dagara.app.ui.salestransactions.shareReceiptText
import id.dagara.app.ui.transaksi.faktur.FakturPenjualanScreen
import id.dagara.app.ui.transaksi.faktur.buildInvoiceA5Data
import id.dagara.app.ui.transaksi.faktur.printInvoiceA5Pdf
import id.dagara.app.ui.transaksi.faktur.shareInvoiceA5Pdf
import id.dagara.app.ui.transaksi.suratjalan.SuratJalanScreen
import java.math.BigDecimal
import java.math.RoundingMode

@Composable
internal fun detailStrukViewModel(container: AppContainer, user: SessionUser): DetailStrukViewModel = viewModel(
    factory = viewModelFactory {
        DetailStrukViewModel(
            repository = container.cashReconciliationRepository,
            actorRole = user.role,
            offlineLoader = container.offlineTransactionHistoryLoader,
            cacheStore = container.transactionHistoryCacheStore,
            phone = PhoneSalesReader(container.localDatabase.transactionDao(), container.offlineTransactionHistoryLoader, cashierId = { user.userId }),
            syncActions = container.offlineSyncActions,
            offlineStatusRepository = container.offlineStatusRepository,
            pendingSubmissionStore = container.pendingSubmissionStore,
            readShift = container.cashierShiftReader(user)::read,
            onCashReturned = container::onServerCashMoved,
        )
    },
)

@Composable
internal fun DetailStrukRoute(
    sessionUser: SessionUser,
    transactionId: String,
    viewModel: DetailStrukViewModel,
    managerApprovalRepository: ManagerApprovalRepository,
    customerRepository: CustomerRepository? = null,
    onBack: () -> Unit,
    onPayReceivableClick: ((customerId: String, receivableId: String?) -> Unit)? = null,
    onCustomerClick: ((String) -> Unit)? = null,
    onReorderClick: ((CashTransactionDetail) -> Unit)? = null,
    kasir: KasirDetailExtras? = null,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val reversal by viewModel.reversal.collectAsStateWithLifecycle()
    val reversalActions = viewModel.reversalActions
    LaunchedEffect(viewModel, transactionId) { viewModel.load(transactionId) }
    val context = LocalContext.current
    val storeIdentity = LocalStoreIdentity.current
    val receiptIdentity = LocalReceiptIdentity.current
    val documentProfile = LocalDocumentProfile.current
    val isTablet = LocalConfiguration.current.screenWidthDp >= 720
    var showPrintDialog by remember { mutableStateOf(false) }
    var showWhatsAppDialog by remember { mutableStateOf(false) }
    var showInvoiceA5Page by rememberSaveable { mutableStateOf(false) }
    var showDeliveryOrderPage by rememberSaveable { mutableStateOf(false) }
    val notifCenter = LocalNotifCenter.current
    var pdfFailure by remember { mutableStateOf<String?>(null) }
    // Uang yang harus dikembalikan sesudah pembatalan: menetap, juga setelah HP diputar.
    var reversalNote by rememberSaveable { mutableStateOf<String?>(null) }
    var customerPhone by remember(uiState.transaction?.customerId) { mutableStateOf<String?>(null) }

    val tx = uiState.transaction

    LaunchedEffect(tx?.customerId, customerRepository) {
        val custId = tx?.customerId?.takeIf(String::isNotBlank)
        customerPhone = if (custId != null && customerRepository != null) {
            when (val res = runCatching { customerRepository.getCustomerById(custId) }.getOrNull()) {
                is RepositoryResult.Success -> res.data.phone?.trim()?.takeIf(String::isNotEmpty)
                else -> null
            }
        } else {
            null
        }
    }

    NotifOnce(uiState.notice, viewModel::clearNotice) { it }
    LaunchedEffect(reversal.done) {
        if (kasir == null) reversal.done?.let {
            notifCenter?.show(it.notif())
            reversalNote = it.message().takeIf { _ -> it.wasUncertain || it.returned.isNotEmpty() }
            reversalActions.dismissDone()
        }
    }

    // Halaman Faktur penjualan A5 (satu fungsi gambar untuk pratinjau dan PDF).
    if (showInvoiceA5Page && tx != null) {
        val effectiveProfile = remember(documentProfile, storeIdentity, receiptIdentity) {
            documentProfile.copy(
                storeName = documentProfile.storeName.ifBlank { storeIdentity.displayStoreName() },
                branchLabel = documentProfile.branchLabel ?: storeIdentity.branchLabel,
                address = documentProfile.address ?: storeIdentity.address,
                phone = documentProfile.phone ?: storeIdentity.phone,
                bankAccounts = documentProfile.bankAccounts.ifEmpty { receiptIdentity.bankAccounts },
            )
        }
        val invoiceData = remember(
            tx,
            effectiveProfile,
            uiState.isLocalUnsyncedReceipt,
            uiState.offlineDataCachedAtMillis,
        ) {
            buildInvoiceA5Data(
                tx = tx,
                profile = effectiveProfile,
                isLocalUnsynced = uiState.isLocalUnsyncedReceipt,
                cachedAtMillis = uiState.offlineDataCachedAtMillis,
                offlineDataLabel = null,
            )
        }
        FakturPenjualanScreen(
            data = invoiceData,
            onBack = { showInvoiceA5Page = false },
            onSharePdf = {
                pdfFailure = null
                shareInvoiceA5Pdf(context, invoiceData) { msg -> pdfFailure = msg }
            },
            onPrintPdf = { printInvoiceA5Pdf(context, invoiceData) },
            failure = pdfFailure,
            onCloseFailure = { pdfFailure = null },
        )
        return
    }

    // Halaman Surat jalan baru sesuai SPESIFIKASI.md poin 19–22.
    if (showDeliveryOrderPage && tx != null) {
        val effectiveProfile = remember(documentProfile, storeIdentity, receiptIdentity) {
            documentProfile.copy(
                storeName = documentProfile.storeName.ifBlank { storeIdentity.displayStoreName() },
                branchLabel = documentProfile.branchLabel ?: storeIdentity.branchLabel,
                address = documentProfile.address ?: storeIdentity.address,
                phone = documentProfile.phone ?: storeIdentity.phone,
                bankAccounts = documentProfile.bankAccounts.ifEmpty { receiptIdentity.bankAccounts },
            )
        }
        SuratJalanScreen(
            transaction = tx,
            profile = effectiveProfile,
            tenantId = sessionUser.tenantId,
            customerPhone = customerPhone,
            onBack = { showDeliveryOrderPage = false },
        )
        return
    }

    val canViewMargin = remember(sessionUser) {
        AppAccessPolicy.can(sessionUser, AppCapability.FINANCIAL_ANALYTICS)
    }
    val canOpenCustomer = remember(sessionUser) {
        AppAccessPolicy.can(sessionUser, AppCapability.CUSTOMERS)
    }
    val canUseReceivablePay = remember(sessionUser) {
        AppAccessPolicy.can(sessionUser, AppCapability.RECEIVABLE_PAYMENTS)
    }
    val canReorder = remember(sessionUser, onReorderClick) {
        onReorderClick != null && AppAccessPolicy.can(sessionUser, AppCapability.POS)
    }
    val actionAccess = remember(sessionUser.role, tx?.status, tx?.type) {
        if (tx != null) transactionActionAccess(sessionUser.role, tx.status, tx.type) else null
    }
    val canPayReceivable = tx != null &&
        canUseReceivablePay &&
        onPayReceivableClick != null &&
        !tx.customerId.isNullOrBlank() &&
        !tx.status.equals("VOIDED", ignoreCase = true) &&
        !tx.status.equals("VOID", ignoreCase = true) &&
        !tx.status.equals("REFUNDED", ignoreCase = true) &&
        tx.remainingAmount() > BigDecimal.ZERO

    DetailStrukScreen(
        transaction = tx,
        isLoading = uiState.isLoading,
        errorMessage = uiState.errorMessage,
        offlineDataLabel = uiState.offlineDataLabel,
        isServerActionsDisabled = uiState.isServerActionsDisabled,
        serverActionsDisabledMessage = when {
            kasir == null || !uiState.isLocalUnsyncedReceipt -> uiState.serverActionsDisabledMessage
            uiState.phoneState == PhoneSaleState.IN_REVIEW -> "Tersimpan di HP ini, menunggu keputusan pemilik."
            else -> "Tersimpan di HP ini, akan dikirim saat online."
        },
        canViewMargin = canViewMargin,
        canVoid = actionAccess?.canVoid == true,
        canRefund = actionAccess?.canRefund == true,
        canPayReceivable = canPayReceivable,
        canOpenCustomer = canOpenCustomer,
        canReorder = canReorder,
        failure = uiState.failure,
        note = reversalNote,
        onCloseFailure = viewModel::dismissFailure,
        onCloseNote = { reversalNote = null },
        onBack = onBack,
        onRetry = viewModel::reload,
        onCopyReceiptNo = { receiptNo ->
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("Nomor struk", receiptNo))
        },
        // Tetap gunakan alur lama WA / Faktur PDF / Surat jalan / Bagikan / Cetak sampai T3.
        onWhatsAppClick = { showWhatsAppDialog = true },
        onPdfClick = { if (tx != null) showInvoiceA5Page = true },
        onDeliveryOrderClick = { showDeliveryOrderPage = true },
        onShareClick = {
            tx?.let { shareReceiptText(context, it, storeIdentity.displayStoreName(), receiptIdentity.bankAccounts) }
        },
        onPrintClick = { showPrintDialog = true },
        onPayReceivableClick = {
            val customerId = tx?.customerId
            if (!customerId.isNullOrBlank()) {
                onPayReceivableClick?.invoke(customerId, tx.receivableId)
            }
        },
        onCustomerClick = onCustomerClick,
        onReorderClick = onReorderClick?.let { cb -> { tx?.let(cb) } },
        onVoidClick = { reversalActions.open(ReversalType.VOID) },
        onRefundClick = { reversalActions.open(ReversalType.REFUND) },
        kasir = kasir,
    )

    if (showPrintDialog && tx != null) {
        CetakStrukPreviewDialog(
            transaction = tx,
            refundResult = reversal.refund ?: uiState.refundResult,
            onDismiss = { showPrintDialog = false },
        )
    }

    if (showWhatsAppDialog && tx != null) {
        val effectiveProfile = remember(documentProfile, storeIdentity, receiptIdentity) {
            documentProfile.copy(
                storeName = documentProfile.storeName.ifBlank { storeIdentity.displayStoreName() },
                branchLabel = documentProfile.branchLabel ?: storeIdentity.branchLabel,
                address = documentProfile.address ?: storeIdentity.address,
                phone = documentProfile.phone ?: storeIdentity.phone,
                bankAccounts = documentProfile.bankAccounts.ifEmpty { receiptIdentity.bankAccounts },
            )
        }
        val waMessage = remember(tx, effectiveProfile, uiState.isLocalUnsyncedReceipt, uiState.offlineDataCachedAtMillis) {
            buildReceiptWhatsAppMessage(
                tx = tx,
                profile = effectiveProfile,
                offlineDataLabel = null,
                isLocalUnsynced = uiState.isLocalUnsyncedReceipt,
                cachedAtMillis = uiState.offlineDataCachedAtMillis,
            )
        }
        val customerName = tx.customerName?.trim()?.takeIf(String::isNotEmpty)
        val sourceHelper = when {
            !customerPhone.isNullOrBlank() && customerName != null ->
                "Nomor $customerName dari data pelanggan."
            !customerPhone.isNullOrBlank() ->
                "Nomor dari data pelanggan."
            customerName != null ->
                "$customerName belum punya nomor tersimpan."
            else ->
                "Pelanggan umum tidak punya nomor tersimpan."
        }
        DocumentWhatsAppSheet(
            title = "Kirim struk WhatsApp",
            documentNumber = tx.receiptNumber(),
            documentSubtitle = formatRupiahFull(tx.total.setScale(0, RoundingMode.HALF_UP).toLong()),
            headerIcon = KeuanganIcons.Receipt,
            messageText = waMessage,
            initialPhone = customerPhone,
            sourceHelperText = sourceHelper,
            isTablet = isTablet,
            onOpened = { displayPhone -> notifCenter?.show(whatsAppOpenedNotif(displayPhone)) },
            onDismiss = { showWhatsAppDialog = false },
        )
    }

    if (kasir != null) return kasir.sheets()

    TransactionActionDialogs(
        state = reversal,
        transaction = tx,
        managerApprovalRepository = managerApprovalRepository,
        actions = reversalActions,
    )
}
