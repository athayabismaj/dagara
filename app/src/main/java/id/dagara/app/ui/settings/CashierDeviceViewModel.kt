package id.dagara.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.local.receipt.ReceiptNumberFormatter
import id.dagara.app.data.local.receipt.TerminalActionResult
import id.dagara.app.data.local.receipt.TerminalReceiptSequenceManager
import id.dagara.app.data.local.receipt.TerminalSyncResult
import id.dagara.app.data.model.PosTerminalDto
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.v1.TerminalDeviceHistoryItem
import id.dagara.app.data.repository.v1.TerminalRepository
import id.dagara.app.data.sync.runSuspendCatching
import id.dagara.app.ui.common.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class DeviceHistoryUiState(
    val terminalCode: String,
    val items: List<TerminalDeviceHistoryItem> = emptyList(),
    val page: Int = 0,
    val hasMore: Boolean = false,
    val isLoading: Boolean = true,
    val error: String? = null,
)

internal data class CashierDeviceUiState(
    val deviceId: String = "",
    val ownCode: String? = null,
    val ownLabel: String? = null,
    val syncedAtMillis: Long? = null,
    val isSyncing: Boolean = false,
    val isSubmitting: Boolean = false,
    /** `null` = daftar belum pernah berhasil dimuat. */
    val devices: List<PosTerminalDto>? = null,
    val listError: String? = null,
    val moveWarning: String? = null,
    val history: DeviceHistoryUiState? = null,
    val error: String? = null,
    val message: String? = null,
) {
    val isRegistered: Boolean get() = !ownCode.isNullOrBlank()

    /** Kosong bila daftar belum termuat: menebak kode bisa bentrok dengan perangkat lain. */
    val suggestedCode: String
        get() = devices
            ?.let { list -> ReceiptNumberFormatter.nextAvailableTerminalCode(list.map(PosTerminalDto::terminalCode).toSet()) }
            .orEmpty()
}

/**
 * Status perangkat kasir HP ini, dan daftar semua perangkat kasir bila [canManageDevices].
 * Server tetap menolak perubahan dari akun selain pemilik.
 */
internal class CashierDeviceViewModel(
    private val sequenceManager: TerminalReceiptSequenceManager,
    private val terminalRepository: TerminalRepository,
    private val canManageDevices: Boolean,
) : ViewModel() {
    private val _uiState = MutableStateFlow(CashierDeviceUiState(deviceId = sequenceManager.getDeviceId()))
    val uiState: StateFlow<CashierDeviceUiState> = _uiState.asStateFlow()

    init {
        refresh(announce = false)
    }

    fun refresh(announce: Boolean = true) {
        if (_uiState.value.isSyncing) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, error = null, message = null) }
            showCachedStatus()
            val result = runSuspendCatching { sequenceManager.syncFromServer() }.getOrNull()
            showCachedStatus()
            if (canManageDevices) reloadDevices()
            _uiState.update { state ->
                val done = state.copy(isSyncing = false)
                when (result) {
                    is TerminalSyncResult.Synced ->
                        if (announce) done.copy(message = "Status perangkat sudah diperbarui.") else done
                    is TerminalSyncResult.Unregistered -> if (announce) done.copy(message = result.message) else done
                    is TerminalSyncResult.Inactive -> done.copy(error = result.message)
                    is TerminalSyncResult.Failed, null ->
                        if (announce) done.copy(error = "Status perangkat gagal dimuat. Periksa koneksi lalu coba lagi.") else done
                }
            }
        }
    }

    fun register(code: String, label: String) {
        val cleanCode = validCode(code) ?: return
        submit {
            when (val result = sequenceManager.registerTerminal(cleanCode, label.trim().ifEmpty { null })) {
                is TerminalActionResult.Success -> {
                    showCachedStatus()
                    "HP ini terdaftar sebagai perangkat kasir ${result.data.terminalCode}."
                }
                is TerminalActionResult.Error -> throw DeviceActionFailure(result.userMessage())
            }
        }
    }

    /** Memindahkan kode perangkat lain ke HP ini. Transaksi yang belum terkirim di HP lama akan ditolak server. */
    fun moveToThisDevice(code: String, label: String?) {
        val cleanCode = validCode(code) ?: return
        submit {
            when (val result = sequenceManager.reassignTerminal(cleanCode, label)) {
                is TerminalActionResult.Success -> {
                    val movedCode = result.data.terminal.terminalCode
                    val warning = result.data.warning.trim().ifBlank {
                        "Kode $movedCode sekarang dipakai HP ini. Transaksi yang belum terkirim di HP lama akan ditolak server."
                    }
                    showCachedStatus()
                    _uiState.update { it.copy(moveWarning = warning) }
                    "Kode $movedCode sudah dipindahkan ke HP ini."
                }
                is TerminalActionResult.Error -> throw DeviceActionFailure(result.userMessage())
            }
        }
    }

    fun rename(code: String, label: String) {
        val cleanLabel = label.trim()
        if (cleanLabel.isEmpty()) {
            _uiState.update { it.copy(error = "Nama perangkat wajib diisi.", message = null) }
            return
        }
        submit {
            update(code, label = cleanLabel, failure = "Nama perangkat gagal diubah karena koneksi bermasalah.")
            "Nama perangkat $code diperbarui."
        }
    }

    fun setActive(code: String, isActive: Boolean) = submit {
        update(code, isActive = isActive, failure = "Status perangkat gagal diubah karena koneksi bermasalah.")
        if (isActive) "Perangkat $code diaktifkan." else "Perangkat $code dinonaktifkan."
    }

    fun openHistory(code: String) {
        _uiState.update { it.copy(history = DeviceHistoryUiState(terminalCode = code)) }
        loadHistoryPage(code, page = 1)
    }

    fun loadMoreHistory() {
        val history = _uiState.value.history ?: return
        val canRetryFirstPage = history.page == 0 && history.error != null
        if (history.isLoading || !(history.hasMore || canRetryFirstPage)) return
        _uiState.update { it.copy(history = history.copy(isLoading = true, error = null)) }
        loadHistoryPage(history.terminalCode, page = history.page + 1)
    }

    fun closeHistory() = _uiState.update { it.copy(history = null) }

    fun dismissMoveWarning() = _uiState.update { it.copy(moveWarning = null) }

    fun clearMessage() = _uiState.update { it.copy(message = null, error = null) }

    private suspend fun showCachedStatus() {
        val cached = runSuspendCatching { sequenceManager.getCachedTerminalConfig() }.getOrNull() ?: return
        _uiState.update {
            it.copy(
                deviceId = sequenceManager.getDeviceId(),
                ownCode = cached.terminalCode,
                ownLabel = cached.label,
                syncedAtMillis = cached.syncedAtMillis,
            )
        }
    }

    private suspend fun reloadDevices() {
        val result = terminalRepository.getTerminals()
        _uiState.update {
            if (result is RepositoryResult.Success) {
                it.copy(devices = result.data, listError = null)
            } else {
                it.copy(listError = result.settingsError("Daftar perangkat gagal dimuat. Periksa koneksi lalu coba lagi."))
            }
        }
    }

    private suspend fun update(code: String, label: String? = null, isActive: Boolean? = null, failure: String) {
        val result = terminalRepository.updateTerminal(terminalCode = code, label = label, isActive = isActive)
        if (result !is RepositoryResult.Success) throw DeviceActionFailure(result.settingsError(failure))
        val updated = result.data
        _uiState.update { state ->
            state.copy(
                devices = state.devices?.map { if (it.terminalCode == code) updated else it },
                ownLabel = if (state.ownCode == code) updated.label else state.ownLabel,
            )
        }
    }

    private fun submit(action: suspend () -> String) {
        if (_uiState.value.isSubmitting) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, error = null, message = null) }
            val result = runSuspendCatching { action() }
            if (result.isSuccess) reloadDevices()
            _uiState.update {
                it.copy(
                    isSubmitting = false,
                    message = result.getOrNull(),
                    error = result.exceptionOrNull()?.let { cause -> (cause as? DeviceActionFailure)?.userMessage ?: UNEXPECTED_ERROR },
                )
            }
        }
    }

    private fun loadHistoryPage(code: String, page: Int) {
        viewModelScope.launch {
            val result = terminalRepository.getDeviceHistory(terminalCode = code, page = page, limit = HISTORY_PAGE_SIZE)
            _uiState.update { state ->
                val history = state.history?.takeIf { it.terminalCode == code } ?: return@update state
                state.copy(
                    history = if (result is RepositoryResult.Success) {
                        history.copy(
                            items = (history.items + result.data.items).distinctBy { it.id },
                            page = result.data.page,
                            hasMore = result.data.hasMore,
                            isLoading = false,
                            error = null,
                        )
                    } else {
                        history.copy(isLoading = false, error = result.settingsError("Riwayat perangkat gagal dimuat karena koneksi bermasalah."))
                    },
                )
            }
        }
    }

    private fun validCode(raw: String): String? {
        val padded = raw.trim().padStart(CODE_LENGTH, '0')
        if (ReceiptNumberFormatter.isValidTerminalCode(padded)) return padded
        _uiState.update { it.copy(error = "Kode perangkat harus 2 angka, dari 01 sampai 99.", message = null) }
        return null
    }

    private fun TerminalActionResult.Error.userMessage(): String =
        if (code == "NETWORK_UNAVAILABLE") "Perangkat gagal disimpan karena koneksi bermasalah." else message

    private class DeviceActionFailure(val userMessage: String) : Exception()

    companion object {
        private const val CODE_LENGTH = 2
        private const val HISTORY_PAGE_SIZE = 20
        private const val UNEXPECTED_ERROR = "Perubahan perangkat gagal disimpan. Coba lagi."

        fun factory(
            sequenceManager: TerminalReceiptSequenceManager,
            terminalRepository: TerminalRepository,
            canManageDevices: Boolean,
        ): ViewModelProvider.Factory = viewModelFactory {
            CashierDeviceViewModel(sequenceManager, terminalRepository, canManageDevices)
        }
    }
}
