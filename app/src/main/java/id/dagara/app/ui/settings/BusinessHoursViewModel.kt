package id.dagara.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.hours.BusinessHours
import id.dagara.app.data.hours.BusinessHoursRepository
import id.dagara.app.data.hours.ShiftPermit
import id.dagara.app.data.hours.ShiftPermitDuration
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.common.viewModelFactory
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class BusinessHoursUiState(
    val isLoading: Boolean = true,
    /** Selama belum termuat dari server, isian tidak tampil sehingga jam bawaan tidak bisa menimpa jam toko. */
    val isLoaded: Boolean = false,
    val loadError: String? = null,
    val isSaving: Boolean = false,
    val isSaved: Boolean = false,
    val error: String? = null,
    val form: BusinessHoursForm = BusinessHoursForm(),
    val saved: BusinessHoursForm = BusinessHoursForm(),
    val permit: ShiftPermitUiState = ShiftPermitUiState(),
) {
    val hasChanges: Boolean get() = form != saved
}

internal data class ShiftPermitUiState(
    /** Izin tidak ada artinya selama jam buka yang tersimpan mati. */
    val isAvailable: Boolean = false,
    val granted: ShiftPermit? = null,
    val choice: ShiftPermitDuration = ShiftPermitDuration.ONE_HOUR,
    val isBusy: Boolean = false,
    val error: String? = null,
    val now: Instant = Instant.EPOCH,
    val zone: ZoneId = ZoneId.of("Asia/Jakarta"),
) {
    val activePermit: ShiftPermit? get() = granted?.takeIf { it.isActiveAt(now) }
}

/** Halaman "Jam buka toko" milik pemilik. */
internal class BusinessHoursViewModel(
    private val outletId: suspend () -> String?,
    private val repository: BusinessHoursRepository,
    /** Jam yang sudah dicocokkan dengan server. */
    private val clockMillis: suspend () -> Long,
) : ViewModel() {
    private val _uiState = MutableStateFlow(BusinessHoursUiState())
    val uiState: StateFlow<BusinessHoursUiState> = _uiState.asStateFlow()
    private var loadedOutletId: String? = null

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, loadError = null) }
            val outlet = outletId()
            val result = outlet?.let { repository.load(it) }
            if (result is RepositoryResult.Success) {
                loadedOutletId = outlet
                applyHours(result.data, isSaved = false)
            } else {
                _uiState.update {
                    it.copy(isLoading = false, loadError = result?.settingsError(LOAD_FAILED) ?: LOAD_FAILED)
                }
            }
        }
    }

    fun edit(change: BusinessHoursForm.() -> BusinessHoursForm) =
        _uiState.update { it.copy(form = it.form.change(), error = null) }

    fun save() {
        val state = _uiState.value
        val outlet = loadedOutletId ?: return
        if (state.isSaving) return
        _uiState.update { it.copy(isSaving = true, error = null, isSaved = false) }
        viewModelScope.launch {
            when (val result = repository.save(outlet, state.form.isEnabled, state.form.days)) {
                is RepositoryResult.Success -> applyHours(result.data, isSaved = true)
                else -> _uiState.update { it.copy(isSaving = false, error = result.settingsError(SAVE_FAILED)) }
            }
        }
    }

    /** Dipanggil berkala selama halaman terbuka supaya sisa waktu izin ikut berjalan. */
    fun refreshClock() {
        viewModelScope.launch {
            val now = Instant.ofEpochMilli(clockMillis())
            updatePermit { copy(now = now) }
        }
    }

    fun choosePermit(duration: ShiftPermitDuration) = updatePermit { copy(choice = duration, error = null) }

    fun grantPermit() {
        val duration = _uiState.value.permit.choice
        changePermit(GRANT_FAILED) { repository.grantPermit(it, duration) }
    }

    fun revokePermit() = changePermit(REVOKE_FAILED) { repository.revokePermit(it) }

    /** Hanya kartu izin yang berubah; isian jam yang belum disimpan tetap ada. */
    private fun changePermit(fallback: String, request: suspend (String) -> RepositoryResult<BusinessHours>) {
        val outlet = loadedOutletId ?: return
        if (_uiState.value.permit.isBusy) return
        updatePermit { copy(isBusy = true, error = null) }
        viewModelScope.launch {
            val result = request(outlet)
            val now = Instant.ofEpochMilli(clockMillis())
            updatePermit {
                if (result is RepositoryResult.Success) {
                    copy(isBusy = false, granted = result.data.activePermit, now = now)
                } else {
                    copy(isBusy = false, error = result.settingsError(fallback))
                }
            }
        }
    }

    private fun updatePermit(change: ShiftPermitUiState.() -> ShiftPermitUiState) =
        _uiState.update { it.copy(permit = it.permit.change()) }

    fun consumeSaved() = _uiState.update { it.copy(isSaved = false) }

    private suspend fun applyHours(hours: BusinessHours, isSaved: Boolean) {
        val form = hours.toForm()
        val now = Instant.ofEpochMilli(clockMillis())
        _uiState.update {
            it.copy(
                isLoading = false,
                isLoaded = true,
                isSaving = false,
                isSaved = isSaved,
                error = null,
                form = form,
                saved = form,
                permit = it.permit.copy(isAvailable = hours.isEnabled, granted = hours.activePermit, now = now, zone = hours.zone),
            )
        }
    }

    companion object {
        private const val LOAD_FAILED = "Jam buka gagal dimuat. Periksa internet, lalu coba lagi."
        private const val SAVE_FAILED = "Jam buka belum tersimpan. Periksa internet, lalu coba lagi."

        private const val GRANT_FAILED = "Izin belum diberikan. Periksa internet, lalu coba lagi."
        private const val REVOKE_FAILED = "Izin belum dicabut. Periksa internet, lalu coba lagi."

        fun factory(
            outletId: suspend () -> String?,
            repository: BusinessHoursRepository,
            clockMillis: suspend () -> Long,
        ): ViewModelProvider.Factory = viewModelFactory { BusinessHoursViewModel(outletId, repository, clockMillis) }
    }
}
