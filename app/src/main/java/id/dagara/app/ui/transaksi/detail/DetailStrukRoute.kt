package id.dagara.app.ui.transaksi.detail

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.ManagerApprovalGrant
import id.dagara.app.data.model.RefundDisposition
import id.dagara.app.data.model.receiptNumber
import id.dagara.app.data.model.remainingAmount
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.data.repository.ManagerApprovalRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.session.SessionUser
import id.dagara.app.navigation.AppAccessPolicy
import id.dagara.app.navigation.AppCapability
import id.dagara.app.ui.cashier.transactions.CashierTransactionHistoryUiState
import id.dagara.app.ui.cashier.transactions.TransactionActionDialogs
import id.dagara.app.ui.cashier.transactions.transactionActionAccess
import id.dagara.app.ui.common.DocumentWhatsAppSheet
import id.dagara.app.ui.common.LocalDocumentProfile
import id.dagara.app.ui.common.LocalReceiptIdentity
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.common.displayStoreName
import id.dagara.app.ui.common.formatWhatsAppOpenedToast
import id.dagara.app.ui.dashboard.cashier.CashierExpandedBreakpoint
import id.dagara.app.ui.dashboard.cashier.LocalCashierScreenChrome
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
import kotlinx.coroutines.delay

@Composable
internal fun DetailStrukRoute(
    sessionUser: SessionUser,
    uiState: CashierTransactionHistoryUiState,
    managerApprovalRepository: ManagerApprovalRepository,
    customerRepository: CustomerRepository? = null,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onPayReceivableClick: ((customerId: String, receivableId: String?) -> Unit)? = null,
    onCustomerClick: ((String) -> Unit)? = null,
    onReorderClick: ((CashTransactionDetail) -> Unit)? = null,
    onShowVoid: () -> Unit,
    onHideVoid: () -> Unit,
    onVoidReasonChanged: (String) -> Unit,
    onSubmitVoid: () -> Unit,
    onShowRefund: () -> Unit,
    onHideRefund: () -> Unit,
    onRefundReasonChanged: (String) -> Unit,
    onRefundDispositionChanged: (RefundDisposition) -> Unit,
    onSubmitRefund: () -> Unit,
    onApprovalGranted: (ManagerApprovalGrant) -> Unit,
    onApprovalDismissed: () -> Unit,
    onClearFeedback: () -> Unit,
) {
    val context = LocalContext.current
    val storeIdentity = LocalStoreIdentity.current
    val receiptIdentity = LocalReceiptIdentity.current
    val documentProfile = LocalDocumentProfile.current
    val isTablet = LocalConfiguration.current.screenWidthDp >= 720
    var showPrintDialog by remember { mutableStateOf(false) }
    var showWhatsAppDialog by remember { mutableStateOf(false) }
    var showInvoiceA5Page by rememberSaveable { mutableStateOf(false) }
    var showDeliveryOrderPage by rememberSaveable { mutableStateOf(false) }
    var toastMessage by remember { mutableStateOf<String?>(null) }
    var customerPhone by remember(uiState.selectedTransaction?.customerId) { mutableStateOf<String?>(null) }

    val tx = uiState.selectedTransaction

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

    LaunchedEffect(uiState.receiptMessage) {
        if (!uiState.receiptMessage.isNullOrBlank()) {
            toastMessage = uiState.receiptMessage
        }
    }
    LaunchedEffect(toastMessage) {
        if (toastMessage != null) {
            delay(2400L)
            toastMessage = null
            onClearFeedback()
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
        val cashierChrome = LocalCashierScreenChrome.current
        if (cashierChrome != null) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val showSidebar = maxWidth >= CashierExpandedBreakpoint
                Row(modifier = Modifier.fillMaxSize()) {
                    if (showSidebar) cashierChrome.tabletSidebar()
                    FakturPenjualanScreen(
                        data = invoiceData,
                        onBack = { showInvoiceA5Page = false },
                        onSharePdf = {
                            shareInvoiceA5Pdf(context, invoiceData) { msg -> toastMessage = msg }
                        },
                        onPrintPdf = { printInvoiceA5Pdf(context, invoiceData) },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            }
        } else {
            FakturPenjualanScreen(
                data = invoiceData,
                onBack = { showInvoiceA5Page = false },
                onSharePdf = {
                    shareInvoiceA5Pdf(context, invoiceData) { msg -> toastMessage = msg }
                },
                onPrintPdf = { printInvoiceA5Pdf(context, invoiceData) },
            )
        }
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
        val cashierChrome = LocalCashierScreenChrome.current
        if (cashierChrome != null) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val showSidebar = maxWidth >= CashierExpandedBreakpoint
                Row(modifier = Modifier.fillMaxSize()) {
                    if (showSidebar) cashierChrome.tabletSidebar()
                    SuratJalanScreen(
                        transaction = tx,
                        profile = effectiveProfile,
                        tenantId = sessionUser.tenantId,
                        customerPhone = customerPhone,
                        onBack = { showDeliveryOrderPage = false },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            }
        } else {
            SuratJalanScreen(
                transaction = tx,
                profile = effectiveProfile,
                tenantId = sessionUser.tenantId,
                customerPhone = customerPhone,
                onBack = { showDeliveryOrderPage = false },
            )
        }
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
        isLoading = uiState.isReceiptLoading,
        errorMessage = uiState.errorMessage,
        offlineDataLabel = uiState.offlineDataLabel,
        isServerActionsDisabled = uiState.isServerActionsDisabled,
        serverActionsDisabledMessage = uiState.serverActionsDisabledMessage,
        canViewMargin = canViewMargin,
        canVoid = actionAccess?.canVoid == true,
        canRefund = actionAccess?.canRefund == true,
        canPayReceivable = canPayReceivable,
        canOpenCustomer = canOpenCustomer,
        canReorder = canReorder,
        toastMessage = toastMessage,
        onBack = onBack,
        onRetry = onRetry,
        onCopyReceiptNo = { receiptNo ->
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("Nomor struk", receiptNo))
            toastMessage = "Nomor struk disalin"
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
        onVoidClick = onShowVoid,
        onRefundClick = onShowRefund,
    )

    if (showPrintDialog && tx != null) {
        CetakStrukPreviewDialog(
            transaction = tx,
            refundResult = uiState.refundResult,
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
            onCopied = { toastMessage = "Pesan struk disalin" },
            onOpened = { displayPhone -> toastMessage = formatWhatsAppOpenedToast(displayPhone) },
            onDismiss = { showWhatsAppDialog = false },
        )
    }

    TransactionActionDialogs(
        state = uiState,
        managerApprovalRepository = managerApprovalRepository,
        onDismissVoid = onHideVoid,
        onVoidReasonChanged = onVoidReasonChanged,
        onConfirmVoid = onSubmitVoid,
        onDismissRefund = onHideRefund,
        onRefundReasonChanged = onRefundReasonChanged,
        onRefundDispositionChanged = onRefundDispositionChanged,
        onConfirmRefund = onSubmitRefund,
        onApprovalGranted = onApprovalGranted,
        onApprovalDismissed = onApprovalDismissed,
    )
}
