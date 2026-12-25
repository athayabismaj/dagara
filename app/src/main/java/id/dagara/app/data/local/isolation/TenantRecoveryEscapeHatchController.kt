package id.dagara.app.data.local.isolation

import id.dagara.app.data.sync.runSuspendCatching
import java.io.InputStream
import java.io.OutputStream
import java.time.ZonedDateTime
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
 * 2) Mandatory SAF JSON export of all unsynced local data, read back and compared byte for byte.
 * 3) Exact "HAPUS" confirmation; the saved file is read again and must still match the data in the
 *    phone right before wiping old-tenant tables, caches, settings, and verifiers.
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
    private var savedCopy: SavedCopy? = null

    private class SavedCopy(val json: String, val exportedAt: ZonedDateTime, val openInput: () -> InputStream?)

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
                    " Sisa ${result.attemptsLeft} kali mencoba."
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
        inputStreamProvider: () -> InputStream?,
        outputStreamProvider: () -> OutputStream?,
    ): Boolean {
        val current = _uiState.value
        if (current.step != TenantRecoveryStep.EXPORT_REQUIRED || !current.pinVerified || current.isBusy) {
            return false
        }
        _uiState.update { it.copy(isBusy = true, errorMessage = null) }
        val exportedAt = ZonedDateTime.now()
        val json = runSuspendCatching {
            buildExportJson(exportedAt).also { json ->
                exporter.writeToOutputStream(json, outputStreamProvider() ?: error("Berkas tujuan tidak bisa dibuka."))
            }
        }.getOrElse { return failExport("Salinan data gagal disimpan. Periksa ruang penyimpanan lalu coba lagi. Data belum dihapus.") }

        val copy = SavedCopy(json, exportedAt, inputStreamProvider)
        if (!copy.isReadable()) {
            return failExport("Berkas tidak bisa dibaca kembali. Simpan di folder lain, misalnya Unduhan. Data belum dihapus.")
        }
        savedCopy = copy
        _uiState.update {
            it.copy(
                step = TenantRecoveryStep.CONFIRM_DELETE,
                isBusy = false,
                exportCompleted = true,
                exportedFileName = fileName,
                errorMessage = null,
            )
        }
        return true
    }

    private suspend fun buildExportJson(exportedAt: ZonedDateTime): String = exporter.buildExportJson(
        tenantId = blocked.currentTenantId,
        tenantCode = blocked.currentTenantCode,
        tenantName = blocked.currentTenantName,
        now = exportedAt,
        includesPurchaseContent = isVerifiedOwner,
    )

    private suspend fun SavedCopy.isReadable(): Boolean = runSuspendCatching {
        openInput()?.let { exporter.readFromInputStream(it) } == json
    }.getOrDefault(false)

    private fun failExport(message: String): Boolean {
        savedCopy = null
        _uiState.update {
            it.copy(
                step = TenantRecoveryStep.EXPORT_REQUIRED,
                isBusy = false,
                exportCompleted = false,
                exportedFileName = null,
                confirmationInput = "",
                errorMessage = message,
            )
        }
        return false
    }

    fun onSafCancelled() {
        if (_uiState.value.step != TenantRecoveryStep.EXPORT_REQUIRED) return
        _uiState.update {
            it.copy(
                isBusy = false,
                exportCompleted = false,
                errorMessage = "Salinan data belum disimpan. Data usaha lama belum dihapus.",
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
                it.copy(errorMessage = "Masukkan PIN dan simpan salinan data dulu.")
            }
            return false
        }
        if (current.confirmationInput != TenantLocalIsolationManager.CONFIRM_DELETE_KEYWORD) {
            _uiState.update {
                it.copy(errorMessage = "Ketik HAPUS dengan huruf besar.")
            }
            return false
        }
        _uiState.update { it.copy(isBusy = true, errorMessage = null) }
        val copy = savedCopy
        if (copy == null || !copy.isReadable()) {
            return failExport("Berkas salinan tidak ditemukan lagi. Simpan ulang sebelum menghapus.")
        }
        if (runSuspendCatching { buildExportJson(copy.exportedAt) }.getOrNull() != copy.json) {
            return failExport("Data di HP ini berubah setelah salinan disimpan. Simpan ulang sebelum menghapus.")
        }
        return runSuspendCatching {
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
                        errorMessage = error.message ?: "Data lama gagal dihapus. Coba lagi.",
                    )
                }
                false
            },
        )
    }

    companion object {
        const val LAST_RESORT_GUIDANCE =
            "PIN usaha lama tidak tersimpan di HP ini, jadi datanya belum bisa disalin atau dihapus dari sini. " +
                "Datanya aman di HP ini. Masuk lagi ke usaha lama supaya datanya terkirim, atau hubungi pemiliknya. " +
                "Jangan hapus aplikasi atau data aplikasinya."
    }
}
