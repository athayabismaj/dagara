package id.dagara.app.ui.checkout.controller

import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.repository.QuotationRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.isClearRefusal
import id.dagara.app.data.validation.ServerTextLimit
import id.dagara.app.data.validation.limitChars
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.buildCreateQuotationCommand
import id.dagara.app.ui.common.UiText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Menyimpan keranjang sebagai penawaran. Server belum punya kunci pencegah ganda, jadi kiriman yang jawabannya hilang tidak
 * pernah diulang sendiri: kasir diminta memeriksa daftarnya dulu.
 */
internal class SaveQuotationController(
    private val uiState: MutableStateFlow<CheckoutUiState>,
    private val scope: CoroutineScope,
    private val repository: QuotationRepository?,
    private val setError: (UiText) -> Unit,
) {
    fun open() {
        if (uiState.value.cartItems.isEmpty()) {
            setError(UiText.DynamicString("Keranjang belanja masih kosong."))
            return
        }
        uiState.update {
            it.copy(
                isSaveQuotationDialogOpen = true,
                quotationError = null,
                quotationNameInput = it.customerSearchQuery.takeIf { _ -> it.selectedCustomer == null }.orEmpty(),
                quotationValidDaysInput = it.quotationValidDaysInput.ifBlank { "14" },
            )
        }
    }

    fun dismiss() {
        if (uiState.value.isSavingQuotation) return
        uiState.update { it.copy(isSaveQuotationDialogOpen = false) }
    }

    fun onNameChanged(value: String) = uiState.update { it.copy(quotationNameInput = value.limitChars(QUOTATION_NAME_LIMIT)) }

    fun onValidDaysChanged(value: String) = uiState.update { it.copy(quotationValidDaysInput = value.filter(Char::isDigit).take(3)) }

    fun onNotesChanged(value: String) = uiState.update { it.copy(quotationNotesInput = value.limitChars(ServerTextLimit.ITEM_NOTE)) }

    fun submit() {
        val repo = repository ?: return setError(UiText.DynamicString("Fitur penawaran belum siap."))
        val state = uiState.value
        if (state.isSavingQuotation) return
        if (state.cartItems.isEmpty()) return setError(UiText.DynamicString("Keranjang belanja kosong."))
        val validDays = state.quotationValidDaysInput.toIntOrNull()?.coerceIn(1, 365) ?: 14
        val command = state.buildCreateQuotationCommand(validDays).getOrElse { error ->
            uiState.update { it.copy(quotationError = error.message ?: "Keranjang belum valid.") }
            return
        }
        // Sebelum launch, supaya ketukan kedua pada saat yang sama sudah tertolak.
        uiState.update { it.copy(isSavingQuotation = true, quotationError = null) }
        scope.launch {
            val result = repo.createQuotation(command)
            uiState.update { current ->
                val done = current.copy(isSavingQuotation = false)
                when {
                    result is RepositoryResult.Success -> done.copy(
                        isSaveQuotationDialogOpen = false,
                        isQuotationSaveUncertain = false,
                        quotationNotesInput = "",
                        quickFeedbackMessage = "Penawaran ${result.data.quotationNumber} berhasil disimpan.",
                    )
                    ServerUnavailabilityClassifier.neverLeftPhone(result) ->
                        done.copy(quotationError = "Belum tersimpan. Simpan penawaran butuh internet.")
                    result is RepositoryResult.Error && result.isClearRefusal -> done.copy(quotationError = result.message)
                    else -> done.copy(isQuotationSaveUncertain = true)
                }
            }
        }
    }

    /** Kasir membuka daftar penawaran untuk memeriksa kiriman yang belum pasti. */
    fun onListOpened() = uiState.update { it.copy(isSaveQuotationDialogOpen = false, isQuotationSaveUncertain = false) }
}

/** Batas nama pelanggan di penawaran menurut server. */
private const val QUOTATION_NAME_LIMIT = 150
