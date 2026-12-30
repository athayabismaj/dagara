package id.dagara.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.v1.BankAccount
import id.dagara.app.data.repository.v1.BankAccountRepository
import id.dagara.app.data.repository.v1.BankAccountUpsertCommand
import id.dagara.app.ui.common.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class BankAccountsUiState(
    val isLoading: Boolean = true,
    val loadError: String? = null,
    val isSaving: Boolean = false,
    val accounts: List<BankAccount> = emptyList(),
    val error: String? = null,
) {
    val isBusy: Boolean get() = isLoading || isSaving
}

internal class BankAccountsViewModel(
    private val repository: BankAccountRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(BankAccountsUiState())
    val uiState: StateFlow<BankAccountsUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch { refresh() }
    }

    fun create(command: BankAccountUpsertCommand) = change(
        failure = "Rekening bank gagal ditambahkan karena internet bermasalah.",
    ) { repository.createBankAccount(command) }

    fun update(id: String, command: BankAccountUpsertCommand) = change(
        failure = "Rekening bank gagal diperbarui karena internet bermasalah.",
    ) { repository.updateBankAccount(id, command) }

    fun delete(id: String) = change(
        failure = "Rekening bank gagal dihapus karena internet bermasalah.",
    ) { repository.deleteBankAccount(id) }

    fun setShownOnReceipt(account: BankAccount, shown: Boolean) = update(
        id = account.id,
        command = BankAccountUpsertCommand(
            outletId = account.outletId,
            bankName = account.bankName,
            accountNumber = account.accountNumber,
            accountHolder = account.accountHolder,
            showOnReceipt = shown,
            sortOrder = account.sortOrder,
            isActive = account.isActive,
        ),
    )

    fun move(index: Int, delta: Int) {
        val accounts = _uiState.value.accounts
        val first = accounts.getOrNull(index) ?: return
        val second = accounts.getOrNull(index + delta) ?: return
        change(
            failure = "Urutan rekening gagal diperbarui karena internet bermasalah.",
        ) { repository.swapSortOrder(first, second) }
    }

    private fun change(failure: String, action: suspend () -> RepositoryResult<*>) {
        if (_uiState.value.isSaving) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, error = null) }
            val result = action()
            if (result is RepositoryResult.Success) {
                _uiState.update { it.copy(isSaving = false) }
                refresh()
            } else {
                _uiState.update { it.copy(isSaving = false, error = result.settingsError(failure)) }
            }
        }
    }

    private suspend fun refresh() {
        _uiState.update { it.copy(isLoading = true, loadError = null) }
        val result = repository.listBankAccounts()
        _uiState.update {
            if (result is RepositoryResult.Success) {
                it.copy(isLoading = false, accounts = result.data)
            } else {
                it.copy(isLoading = false, loadError = result.settingsError("Daftar rekening gagal dimuat. Periksa internet, lalu coba lagi."))
            }
        }
    }

    companion object {
        fun factory(repository: BankAccountRepository): ViewModelProvider.Factory =
            viewModelFactory { BankAccountsViewModel(repository) }
    }
}
