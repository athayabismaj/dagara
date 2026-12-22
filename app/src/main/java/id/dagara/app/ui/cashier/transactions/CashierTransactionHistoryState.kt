package id.dagara.app.ui.cashier.transactions

import id.dagara.app.data.local.database.LocalTransactionRouteId
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.CashTransaction
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.HistoryDailyTotal
import id.dagara.app.data.model.HistoryListSummary
import id.dagara.app.ui.offline.LocalPendingTransactionUi
import java.time.LocalDate
import id.dagara.app.data.model.ManagerApprovalAction
import id.dagara.app.data.model.RefundDisposition
import id.dagara.app.data.model.TransactionRefundResult

data class CashierTransactionHistoryUiState(
    val activeSession: CashSession? = null,
    val transactions: List<CashTransaction> = emptyList(),
    val localPendingTransactions: List<LocalPendingTransactionUi> = emptyList(),
    val selectedTransaction: CashTransactionDetail? = null,
    val page: Int = 1,
    val limit: Int = CASHIER_TRANSACTION_PAGE_SIZE,
    val total: Long = 0,
    val totalPages: Int = 1,
    val isLoading: Boolean = false,
    val isReceiptLoading: Boolean = false,
    val errorMessage: String? = null,
    val receiptMessage: String? = null,
    val localSyncMessage: String? = null,
    val isBulkSyncing: Boolean = false,
    val bulkSyncProgressMessage: String? = null,
    val query: String = "",
    val statusFilter: String = "Semua",
    val paymentMethodFilter: String = "Semua",
    val sortOrder: id.dagara.app.ui.salestransactions.SalesSortOrder = id.dagara.app.ui.salestransactions.SalesSortOrder.Newest,
    val selectedDate: String? = LocalDate.now(java.time.ZoneId.of("Asia/Jakarta")).toString(),
    val startDate: String? = LocalDate.now(java.time.ZoneId.of("Asia/Jakarta")).toString(),
    val endDate: String? = LocalDate.now(java.time.ZoneId.of("Asia/Jakarta")).toString(),
    val selectedPreset: String? = "Hari ini",
    val summaryTotalSales: java.math.BigDecimal = java.math.BigDecimal.ZERO,
    val summaryTotalPaid: java.math.BigDecimal = java.math.BigDecimal.ZERO,
    val summaryTotalRemaining: java.math.BigDecimal = java.math.BigDecimal.ZERO,
    val summaryTransactionCount: Int = 0,
    val summaryPaidCount: Int = 0,
    val summaryDebtCount: Int = 0,
    val serverSummary: HistoryListSummary? = null,
    val serverDailyTotals: Map<String, HistoryDailyTotal> = emptyMap(),
    val isPayDebtDialogOpen: Boolean = false,
    val payDebtAmountInput: String = "",
    val payDebtMethodInput: String = "TUNAI",
    val payDebtIdempotencyKey: String? = null,
    val payDebtError: String? = null,
    val isSubmittingDebt: Boolean = false,
    val isPayDebtOutcomeAmbiguous: Boolean = false,
    val isVoidDialogOpen: Boolean = false,
    val voidReasonInput: String = "",
    val voidIdempotencyKey: String? = null,
    val isSubmittingVoid: Boolean = false,
    val voidErrorMessage: String? = null,
    val voidManagerApprovalId: String? = null,
    val isVoidOutcomeAmbiguous: Boolean = false,
    val isRefundDialogOpen: Boolean = false,
    val refundReasonInput: String = "",
    val refundDisposition: RefundDisposition = RefundDisposition.RETURN_TO_STOCK,
    val refundIdempotencyKey: String? = null,
    val isSubmittingRefund: Boolean = false,
    val refundErrorMessage: String? = null,
    val refundManagerApprovalId: String? = null,
    val isRefundOutcomeAmbiguous: Boolean = false,
    val refundResult: TransactionRefundResult? = null,
    val pendingManagerApprovalAction: ManagerApprovalAction? = null,
    val isOfflineData: Boolean = false,
    val offlineDataLabel: String? = null,
    val offlineDataCachedAtMillis: Long? = null,
    val isNetworkOffline: Boolean = false,
    val isLocalUnsyncedReceipt: Boolean = false,
) {
    val isServerActionsDisabled: Boolean
        get() = isNetworkOffline ||
            isOfflineData ||
            isLocalUnsyncedReceipt ||
            (selectedTransaction?.id?.let(LocalTransactionRouteId::isLocalUnsyncedId) == true)

    val serverActionsDisabledMessage: String?
        get() = when {
            isLocalUnsyncedReceipt ||
                (selectedTransaction?.id?.let(LocalTransactionRouteId::isLocalUnsyncedId) == true) ->
                "Transaksi lokal belum tersinkron ke server. Pelunasan, void, dan refund tidak tersedia."
            isNetworkOffline || isOfflineData ->
                "Pelunasan, void, dan refund tidak tersedia saat offline."
            else -> null
        }

    val hasActiveSession: Boolean
        get() = activeSession?.status.equals("OPEN", ignoreCase = true)

    val currentStart: Long
        get() = if (total == 0L) 0 else ((page - 1L) * limit) + 1

    val currentEnd: Long
        get() = minOf(page.toLong() * limit, total)
}

const val CASHIER_TRANSACTION_PAGE_SIZE = 50
