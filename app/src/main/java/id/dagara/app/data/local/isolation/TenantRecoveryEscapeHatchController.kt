package id.dagara.app.data.local.isolation

import java.io.OutputStream
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class TenantRecoveryStep {
    LOADING,
    NO_VERIFIER,
    VERIFY_PIN,
    EXPORT_REQUIRED,
    CONFIRM_DELETE,
    COMPLETED,
}

data class TenantRecoveryUiState(
    val step: TenantRecoveryStep = TenantRecoveryStep.LOADING,
    val verifierMode: TenantRecoveryVerifierMode = TenantRecoveryVerifierMode.NO_VERIFIER_AVAILABLE,
    val isBusy: Boolean = false,
    val pinVerified: Boolean = false,
    val verifiedByLabel: String? = null,
    val exportCompleted: Boolean = false,
    val exportedFileName: String? = null,
    val confirmationInput: String = "",
    val errorMessage: String? = null,
    val isLockedOut: Boolean = false,
    val lastResortGuidance: String? = null,
) {
    val canTriggerExport: Boolean
        get() = step == TenantRecoveryStep.EXPORT_REQUIRED && pinVerified && !isBusy

    val canConfirmDelete: Boolean
        get() = step == TenantRecoveryStep.CONFIRM_DELETE &&
            pinVerified &&
            exportCompleted &&
            confirmationInput == TenantLocalIsolationManager.CONFIRM_DELETE_KEYWORD &&
            !isBusy
}

/**
 * Enforces the mandatory sequence for clearing stuck previous-tenant local data:
 * 1) Offline PIN verification of previous tenant (OWNER preferred; else any old-tenant user;
 *    when no verifier exists, BOTH export and delete stay blocked with last-resort guidance).
 * 2) Mandatory SAF JSON export of all unsynced local data (cannot skip, cancel, or fail silently).
 * 3) Exact "HAPUS" confirmation before wiping old-tenant tables, caches, settings, and verifiers.
 */
class TenantRecoveryEscapeHatchController(
    private val blocked: TenantIsolationResult.Blocked,
    private val pinVerifier: TenantRecoveryPinVerifier,
    private val exporter: LocalTenantEmergencyExporter,
    private val isolationManager: TenantLocalIsolationManager,
) {
    private val _uiState = MutableStateFlow(TenantRecoveryUiState())
    val uiState: StateFlow<TenantRecoveryUiState> = _uiState.asStateFlow()

    private var isVerifiedOwner = false

    suspend fun initialize() {
        _uiState.update { it.copy(step = TenantRecoveryStep.LOADING, isBusy = true, errorMessage = null) }
        val availability = pinVerifier.inspectAvailability(blocked.currentTenantId)
        _uiState.update {
            if (availability.mode == TenantRecoveryVerifierMode.NO_VERIFIER_AVAILABLE) {
                TenantRecoveryUiState(
                    step = TenantRecoveryStep.NO_VERIFIER,
                    verifierMode = availability.mode,
                    isBusy = false,
                    lastResortGuidance = LAST_RESORT_GUIDANCE,
                )
            } else {
                TenantRecoveryUiState(
                    step = TenantRecoveryStep.VERIFY_PIN,
                    verifierMode = availability.mode,
                    isBusy = false,
                    isLockedOut = availability.activeLockout != null,
                    errorMessage = availability.activeLockout?.message,
                )
            }
        }
    }

    suspend fun submitPin(pin: String): Boolean {
        val current = _uiState.value
        if (current.step != TenantRecoveryStep.VERIFY_PIN || current.isBusy) {
            return false
        }
        _uiState.update { it.copy(isBusy = true, errorMessage = null) }
        return when (val result = pinVerifier.verifyPin(blocked.currentTenantId, pin)) {
            is TenantRecoveryPinResult.Verified -> {
                isVerifiedOwner = result.role?.trim().equals("OWNER", ignoreCase = true)
                val label = result.displayName?.takeIf(String::isNotBlank)
                    ?: result.role?.takeIf(String::isNotBlank)
                    ?: result.userId
                _uiState.update {
                    it.copy(
                        step = TenantRecoveryStep.EXPORT_REQUIRED,
                        isBusy = false,
                        pinVerified = true,
                        verifiedByLabel = label,
                        errorMessage = null,
                        isLockedOut = false,
                    )
                }
                true
            }
            is TenantRecoveryPinResult.InvalidFormat -> {
                _uiState.update { it.copy(isBusy = false, errorMessage = result.message) }
                false
            }
            is TenantRecoveryPinResult.InvalidPin -> {
                val attemptsText = if (result.attemptsLeft > 0) {
                    " (${result.attemptsLeft} percobaan tersisa sebelum terkunci)"
                } else {
                    ""
                }
                _uiState.update {
                    it.copy(isBusy = false, errorMessage = result.message + attemptsText, isLockedOut = false)
                }
                false
            }
            is TenantRecoveryPinResult.Locked -> {
                _uiState.update {
                    it.copy(isBusy = false, errorMessage = result.message, isLockedOut = true)
                }
                false
            }
            is TenantRecoveryPinResult.RevokedMaxAttempts -> {
                _uiState.update {
                    it.copy(
                        step = TenantRecoveryStep.NO_VERIFIER,
                        verifierMode = TenantRecoveryVerifierMode.NO_VERIFIER_AVAILABLE,
                        isBusy = false,
                        pinVerified = false,
                        errorMessage = result.message,
                        lastResortGuidance = LAST_RESORT_GUIDANCE,
                    )
                }
                false
            }
            is TenantRecoveryPinResult.NoVerifierAvailable -> {
                _uiState.update {
                    it.copy(
                        step = TenantRecoveryStep.NO_VERIFIER,
                        verifierMode = TenantRecoveryVerifierMode.NO_VERIFIER_AVAILABLE,
                        isBusy = false,
                        pinVerified = false,
                        errorMessage = result.message,
                        lastResortGuidance = LAST_RESORT_GUIDANCE,
                    )
                }
                false
            }
        }
    }

    fun suggestedExportFileName(): String = LocalTenantEmergencyExporter.buildExportFileName(
        tenantCode = blocked.currentTenantCode,
        tenantName = blocked.currentTenantName,
    )

    suspend fun exportToSafStream(
        fileName: String,
        outputStreamProvider: () -> OutputStream?,
    ): Boolean {
        val current = _uiState.value
        if (current.step != TenantRecoveryStep.EXPORT_REQUIRED || !current.pinVerified || current.isBusy) {
            return false
        }
        _uiState.update { it.copy(isBusy = true, errorMessage = null) }
        val result = runCatching {
            val json = exporter.buildExportJson(
                tenantId = blocked.currentTenantId,
                tenantCode = blocked.currentTenantCode,
                tenantName = blocked.currentTenantName,
                includesPurchaseContent = isVerifiedOwner,
            )
            val stream = outputStreamProvider()
                ?: error("File tujuan ekspor tidak dapat dibuka.")
            exporter.writeToOutputStream(json, stream)
        }
        return result.fold(
            onSuccess = {
                _uiState.update {
                    it.copy(
                        step = TenantRecoveryStep.CONFIRM_DELETE,
                        isBusy = false,
                        exportCompleted = true,
                        exportedFileName = fileName,
                        errorMessage = null,
                    )
                }
                true
            },
            onFailure = { error ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        exportCompleted = false,
                        errorMessage = "Gagal mengekspor data lokal: ${error.message ?: "kesalahan penyimpanan"}. Data belum dihapus.",
                    )
                }
                false
            },
        )
    }

    fun onSafCancelled() {
        if (_uiState.value.step != TenantRecoveryStep.EXPORT_REQUIRED) return
        _uiState.update {
            it.copy(
                isBusy = false,
                exportCompleted = false,
                errorMessage = "Ekspor dibatalkan. Anda wajib menyimpan file ekspor sebelum menghapus data usaha lama.",
            )
        }
    }

    fun onConfirmationInputChanged(value: String) {
        if (_uiState.value.step != TenantRecoveryStep.CONFIRM_DELETE) return
        _uiState.update { it.copy(confirmationInput = value, errorMessage = null) }
    }

    suspend fun confirmDelete(): Boolean {
        val current = _uiState.value
        if (current.step != TenantRecoveryStep.CONFIRM_DELETE || current.isBusy) {
            return false
        }
        if (!current.pinVerified || !current.exportCompleted) {
            _uiState.update {
                it.copy(errorMessage = "Verifikasi PIN dan ekspor data wajib diselesaikan lebih dahulu.")
            }
            return false
        }
        if (current.confirmationInput != TenantLocalIsolationManager.CONFIRM_DELETE_KEYWORD) {
            _uiState.update {
                it.copy(errorMessage = "Ketik HAPUS dengan huruf kapital persis untuk mengonfirmasi.")
            }
            return false
        }
        _uiState.update { it.copy(isBusy = true, errorMessage = null) }
        return runCatching {
            isolationManager.forceClearOldTenantAfterExport(
                expectedTenantId = blocked.currentTenantId,
                pinVerified = current.pinVerified,
                exportCompleted = current.exportCompleted,
                confirmationText = current.confirmationInput,
            )
        }.fold(
            onSuccess = {
                _uiState.update {
                    it.copy(
                        step = TenantRecoveryStep.COMPLETED,
                        isBusy = false,
                        errorMessage = null,
                    )
                }
                true
            },
            onFailure = { error ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        errorMessage = "Gagal menghapus data lama: ${error.message ?: "kesalahan internal"}",
                    )
                }
                false
            },
        )
    }

    companion object {
        const val LAST_RESORT_GUIDANCE =
            "Hubungi pemilik usaha lama, atau hapus data aplikasi lewat Pengaturan HP > Aplikasi > Dagara > Penyimpanan > Hapus data. Peringatan: data yang belum tersinkron akan hilang."
    }
}
