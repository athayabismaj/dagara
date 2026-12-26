package id.dagara.app.ui.cash

import id.dagara.app.data.cash.UncertainCashOut
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.CashTransaction
import id.dagara.app.data.sync.OfflineSessionAgeAlert
import java.math.BigDecimal

data class CashMovementItem(
    val id: String,
    val title: String,
    val categoryLabel: String? = null,
    val isCashIn: Boolean,
    val amount: BigDecimal,
    val createdAt: String,
    val isPendingSync: Boolean = false,
)

data class CashReconciliationUiState(
    val activeSession: CashSession? = null,
    val transactions: List<CashTransaction> = emptyList(),
    val cashMovements: List<CashMovementItem> = emptyList(),
    val openingCashInput: String = "",
    val closingCashInput: String = "",
    val closingNotesInput: String = "",
    val isExpenseDialogOpen: Boolean = false,
    val expenseAmountInput: String = "",
    val expenseDescriptionInput: String = "",
    val isPettyCashDialogOpen: Boolean = false,
    val pettyCashType: id.dagara.app.data.local.cashexpense.CashMovementType = id.dagara.app.data.local.cashexpense.CashMovementType.CASH_OUT,
    val pettyCashAmountInput: String = "",
    val pettyCashCategoryInput: String = "Bensin Armada",
    val pettyCashDescriptionInput: String = "",
    /** Kas keluar yang jawabannya belum pasti; isiannya terkunci sampai diperiksa lagi. */
    val uncertainCashOut: UncertainCashOut? = null,
    val totalCashIn: BigDecimal = BigDecimal.ZERO,
    val totalCashOut: BigDecimal = BigDecimal.ZERO,
    val page: Int = 1,
    val limit: Int = CASH_TRANSACTION_PAGE_SIZE,
    val total: Long = 0,
    val totalPages: Int = 1,
    val isLoading: Boolean = false,
    val isSubmitting: Boolean = false,
    val isUsingLocalActiveSession: Boolean = false,
    /** Penjualan tunai shift ini yang tersimpan di HP; hanya terisi saat [isUsingLocalActiveSession]. */
    val localCashSales: BigDecimal = BigDecimal.ZERO,
    val unsentShiftData: UnsentShiftData = UnsentShiftData(),
    val localCashSessionId: Long? = null,
    val localCashSessionSyncStatus: String? = null,
    val lastClosedSession: CashSession? = null,
    val canOpenCashSession: Boolean = true,
    val offlineSessionAgeAlert: OfflineSessionAgeAlert? = null,
    val closeSessionSuccessEventId: Long = 0L,
    val errorMessage: String? = null,
    val message: String? = null
) {
    val hasActiveSession: Boolean
        get() = activeSession?.status.equals("OPEN", ignoreCase = true)

    val systemCash: BigDecimal
        get() = activeSession?.systemCash ?: activeSession?.openingCash ?: BigDecimal.ZERO

    val currentStart: Long
        get() = if (total == 0L) 0 else ((page - 1L) * limit) + 1

    val currentEnd: Long
        get() = minOf(page.toLong() * limit, total)
}

internal const val CASH_TRANSACTION_PAGE_SIZE = 10
