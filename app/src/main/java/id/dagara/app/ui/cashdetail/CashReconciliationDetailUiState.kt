package id.dagara.app.ui.cashdetail

import id.dagara.app.data.model.CashExpense
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.CashTransaction

data class CashReconciliationDetailUiState(
    val sessionId: String = "",
    val session: CashSession? = null,
    val expenses: List<CashExpense> = emptyList(),
    val transactions: List<CashTransaction> = emptyList(),
    val page: Int = 1,
    val totalPages: Int = 1,
    val totalTransactions: Long = 0,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val errorMessage: String? = null,
    val loadMoreError: String? = null,
    val isClosingSession: Boolean = false,
    val closeSuccessMessage: String? = null,
    val closeErrorMessage: String? = null,
    val showCloseDialog: Boolean = false
)
