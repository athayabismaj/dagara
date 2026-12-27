package id.dagara.app.ui.datastop

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.local.database.DatabaseGate
import id.dagara.app.data.local.database.DatabaseRescueCopy
import id.dagara.app.data.local.database.DatabaseState
import id.dagara.app.data.local.database.DatabaseStopReason
import id.dagara.app.data.local.database.RescueInfo
import id.dagara.app.data.local.database.RescueSummary
import id.dagara.app.data.local.isolation.TenantRecoveryPinResult
import id.dagara.app.data.local.isolation.TenantRecoveryPinVerifier
import id.dagara.app.data.local.isolation.TenantRecoveryVerifierMode
import id.dagara.app.data.sync.runSuspendCatching
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class DataStopUiState(
    val reason: DatabaseStopReason,
    val summary: RescueSummary? = null,
    val isCounting: Boolean = true,
    /** PIN siapa yang diminta sebelum salinan boleh disimpan; `null` bila tidak ada PIN yang bisa diperiksa di HP ini. */
    val pinOwner: TenantRecoveryVerifierMode? = null,
    val isPinVerified: Boolean = false,
    val isPinLocked: Boolean = false,
    val isBusy: Boolean = false,
    val savedFileName: String? = null,
    val error: String? = null,
) {
    val canCopy: Boolean get() = reason != DatabaseStopReason.MISSING
    val needsPin: Boolean get() = canCopy && pinOwner != null && !isPinVerified
}

internal class DataStopViewModel(
    private val reason: DatabaseStopReason,
    private val gate: DatabaseGate,
    private val copy: DatabaseRescueCopy,
    private val pinVerifier: TenantRecoveryPinVerifier,
    private val tenantId: String?,
    private val appVersion: String,
    private val deviceId: () -> String,
    private val clockMillis: () -> Long = System::currentTimeMillis,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private val _uiState = MutableStateFlow(DataStopUiState(reason))
    val uiState: StateFlow<DataStopUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val pin = runSuspendCatching { pinVerifier.inspectAvailability(tenantId) }.getOrNull()
            val owner = pin?.mode?.takeIf { it != TenantRecoveryVerifierMode.NO_VERIFIER_AVAILABLE }
            _uiState.update { it.copy(pinOwner = owner, isPinLocked = pin?.activeLockout != null, error = pin?.activeLockout?.message) }
            val summary = withContext(ioDispatcher) { copy.summary() }
            _uiState.update { it.copy(summary = summary, isCounting = false) }
        }
    }

    fun submitPin(pin: String) = work {
        when (val result = pinVerifier.verifyPin(tenantId, pin)) {
            is TenantRecoveryPinResult.Verified -> _uiState.update { it.copy(isPinVerified = true, isPinLocked = false) }
            is TenantRecoveryPinResult.InvalidFormat -> fail(result.message)
            is TenantRecoveryPinResult.InvalidPin -> fail("PIN salah. Coba lagi.")
            is TenantRecoveryPinResult.Locked -> {
                _uiState.update { it.copy(isPinLocked = true) }
                fail(result.message)
            }
            is TenantRecoveryPinResult.RevokedMaxAttempts -> fail(result.message)
            is TenantRecoveryPinResult.NoVerifierAvailable -> _uiState.update { it.copy(pinOwner = null) }
        }
    }

    fun suggestedFileName(): String = "dagara-penyelamatan-${FILE_TIME.format(now().atZone(ZoneId.systemDefault()))}.zip"

    fun save(fileName: String, output: () -> OutputStream?, input: () -> InputStream?) {
        if (_uiState.value.needsPin) return
        work {
            val info = RescueInfo(appVersion, deviceId(), now().toString(), reason)
            val isSaved = withContext(ioDispatcher) { runSuspendCatching { copy.save(info, output, input) }.getOrDefault(false) }
            if (isSaved) {
                _uiState.update { it.copy(savedFileName = fileName) }
            } else {
                fail("Salinan gagal disimpan. Periksa ruang penyimpanan atau pilih folder lain. Data di HP ini tidak berubah.")
            }
        }
    }

    fun retry() = work {
        gate.retry()
        val stillStopped = gate.state.value as? DatabaseState.Stopped
        if (stillStopped != null) fail("Data masih belum bisa dibuka. Tidak ada yang berubah di HP ini.")
    }

    private fun fail(message: String) = _uiState.update { it.copy(error = message) }

    private fun work(block: suspend () -> Unit) {
        if (_uiState.value.isBusy) return
        _uiState.update { it.copy(isBusy = true, error = null) }
        viewModelScope.launch {
            try {
                block()
            } finally {
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    private fun now(): Instant = Instant.ofEpochMilli(clockMillis())

    private companion object {
        val FILE_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")
    }
}
