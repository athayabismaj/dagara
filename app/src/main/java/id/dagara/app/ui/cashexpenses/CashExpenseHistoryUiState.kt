package id.dagara.app.ui.cashexpenses

import id.dagara.app.data.model.CashExpense
import java.time.LocalDate

data class CashExpenseHistoryUiState(
    val expenses: List<CashExpense> = emptyList(),
    val searchQuery: String = "",
    val selectedDate: String? = LocalDate.now().toString(),
    val startDate: String? = LocalDate.now().toString(),
    val endDate: String? = LocalDate.now().toString(),
    val selectedPreset: String? = "Hari ini",
    val page: Int = 1,
    val pageSize: Int = 20,
    val totalPages: Int = 1,
    val totalExpenses: Long = 0,
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val errorMessage: String? = null,
    val loadMoreError: String? = null
)
