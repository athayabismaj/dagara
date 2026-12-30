package id.dagara.app.ui.auth

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.auth.PinUnlockService
import id.dagara.app.data.repository.PinUnlockResult
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.sync.defaultElapsedRealtimeMillis
import id.dagara.app.data.sync.runSuspendCatching
import id.dagara.app.data.validation.CredentialValidator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class QuickPinLockUiState(
    val isScreenLocked: Boolean = false,
    val pinInput: String = "",
    val errorMessage: String? = null,
    val isUnlocking: Boolean = false,
    val lockedUntilEpochMillis: Long? = null,
    val remainingLockSeconds: Long = 0L,
) {
    val isLockedOut: Boolean get() = remainingLockSeconds > 0L
}

internal data class QuickPinLockClockConfig(
    val clockMillis: () -> Long = { System.currentTimeMillis() },
    val elapsedRealtimeMillis: () -> Long = { defaultElapsedRealtimeMillis() },
    val lockoutTickIntervalMillis: Long = 1_000L,
)

internal val LocalQuickPinLockClockConfig = staticCompositionLocalOf { QuickPinLockClockConfig() }

/**
 * Shared quick-PIN screen lock state machine enforcing PinUnlockService verification,
 * atomic single-flight PIN submission, monotonic lockout countdown, and fail-closed defaults.
 */
internal class QuickPinLockController(
    private val scope: CoroutineScope,
    private val pinUnlockService: PinUnlockService?,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val elapsedRealtimeMillis: () -> Long = { defaultElapsedRealtimeMillis() },
    private val lockoutTickIntervalMillis: Long = 1_000L,
    private val onStateChanged: (QuickPinLockUiState) -> Unit = {},
) {
    private val _uiState = MutableStateFlow(QuickPinLockUiState())
    val uiState: StateFlow<QuickPinLockUiState> = _uiState.asStateFlow()

    private var unlockJob: Job? = null
    private var countdownJob: Job? = null
    private var restoreLockoutJob: Job? = null
    private var lockScreenDeadlineElapsedMillis: Long = 0L
    private var isShown = false
    private var mustMatchStoredLockout = false

    private fun updateState(transform: (QuickPinLockUiState) -> QuickPinLockUiState) {
        _uiState.update(transform)
        onStateChanged(_uiState.value)
    }

    /** Dipanggil saat layar kunci tampil. Layar yang sama yang dibuat ulang, misalnya HP diputar, meneruskan isiannya. */
    fun lockScreen() {
        pinUnlockService?.onScreenLocked()
        if (isShown) {
            refreshLockout()
            return
        }
        isShown = true
        val nowElapsed = elapsedRealtimeMillis()
        if (lockScreenDeadlineElapsedMillis > nowElapsed) {
            val remaining = remainingLockSecondsUntilElapsed(lockScreenDeadlineElapsedMillis)
            if (remaining > 0L) {
                updateState {
                    it.copy(
                        isScreenLocked = true,
                        pinInput = "",
                        isUnlocking = false,
                        remainingLockSeconds = remaining,
                        errorMessage = formatPinLockoutMessage(it.lockedUntilEpochMillis ?: 0L, remaining),
                    )
                }
                mustMatchStoredLockout = true
                refreshLockout()
                return
            }
        }
        countdownJob?.cancel()
        updateState {
            it.copy(
                isScreenLocked = true,
                pinInput = "",
                errorMessage = null,
                isUnlocking = false,
                lockedUntilEpochMillis = null,
                remainingLockSeconds = 0L,
            )
        }
        refreshLockout()
    }

    /** Layar kunci ditutup, misalnya untuk mengganti PIN. Angka yang sempat diketik dibuang. */
    fun onScreenClosed() {
        isShown = false
        if (!_uiState.value.isUnlocking) updateState { it.copy(pinInput = "") }
    }

    /**
     * Mencocokkan hitung mundur dengan yang tersimpan. Penyimpanan yang gagal dibaca tidak pernah melepas hitung mundur, dan
     * layanan PIN tetap menolak PIN apa pun selama kuncinya masih tercatat.
     */
    fun refreshLockout() {
        val verifierService = pinUnlockService ?: return
        restoreLockoutJob?.cancel()
        restoreLockoutJob = scope.launch {
            val stored = runSuspendCatching { verifierService.readActiveLockout() }
            if (stored.isFailure) return@launch
            val persisted = stored.getOrNull()
            if (persisted == null) {
                if (mustMatchStoredLockout && _uiState.value.isLockedOut) releaseLockout()
                mustMatchStoredLockout = false
                return@launch
            }
            mustMatchStoredLockout = false
            val currentState = _uiState.value
            if (!persisted.isLocked || !currentState.isScreenLocked || currentState.isUnlocking) {
                return@launch
            }
            val nowWall = clockMillis()
            val remainingMillis = persisted.remainingLockMillis?.takeIf { it > 0L } ?: DEFAULT_LOCKOUT_FALLBACK_MILLIS
            val candidateDeadline = elapsedRealtimeMillis() + remainingMillis
            if (_uiState.value.remainingLockSeconds <= 0L || candidateDeadline > lockScreenDeadlineElapsedMillis + 1_000L) {
                startCountdown(
                    displayLockedUntilEpochMillis = persisted.lockedUntilEpochMillis?.takeIf { it > nowWall } ?: 0L,
                    deadlineElapsedMillis = candidateDeadline,
                    initialRemainingSeconds = remainingLockSecondsFromMillis(remainingMillis),
                )
            }
        }
    }

    /** PIN yang sudah diganti menghapus kuncinya di penyimpanan, jadi hitung mundur lama tidak diteruskan. */
    private fun releaseLockout() {
        countdownJob?.cancel()
        lockScreenDeadlineElapsedMillis = 0L
        updateState { it.copy(errorMessage = null, lockedUntilEpochMillis = null, remainingLockSeconds = 0L) }
    }

    /** Menambah satu angka ke isian terbaru, jadi ketukan cepat tidak saling menimpa. Angka terakhir langsung memeriksa PIN. */
    fun appendDigit(digit: Char) {
        val before = _uiState.value.pinInput
        if (!digit.isDigit() || before.length >= CredentialValidator.PIN_MAX_LENGTH) return
        updatePinInput(before + digit)
        val after = _uiState.value.pinInput
        if (after != before && after.length == CredentialValidator.PIN_MAX_LENGTH) unlockScreen()
    }

    fun deleteDigit() {
        updatePinInput(_uiState.value.pinInput.dropLast(1))
    }

    fun updatePinInput(pin: String) {
        val currentState = _uiState.value
        if (currentState.isUnlocking ||
            unlockJob?.isActive == true ||
            currentState.remainingLockSeconds > 0L ||
            lockScreenDeadlineElapsedMillis > elapsedRealtimeMillis()
        ) {
            return
        }
        val cleanPin = pin.filter(Char::isDigit).take(CredentialValidator.PIN_MAX_LENGTH)
        updateState { it.copy(pinInput = cleanPin, errorMessage = null) }
    }

    fun unlockScreen() {
        val currentState = _uiState.value
        val isLockedOut = currentState.remainingLockSeconds > 0L ||
            lockScreenDeadlineElapsedMillis > elapsedRealtimeMillis()
        if (currentState.isUnlocking || unlockJob?.isActive == true || isLockedOut) {
            if (isLockedOut) {
                refreshLockout()
            }
            return
        }
        val input = currentState.pinInput
        if (!CredentialValidator.isValidPin(input)) {
            updateState {
                it.copy(
                    errorMessage = "PIN harus terdiri dari ${CredentialValidator.PIN_MIN_LENGTH} sampai ${CredentialValidator.PIN_MAX_LENGTH} digit angka.",
                )
            }
            return
        }
        val verifierService = pinUnlockService
        if (verifierService == null) {
            updateState {
                it.copy(
                    isScreenLocked = true,
                    pinInput = "",
                    errorMessage = "Layanan verifikasi PIN tidak tersedia.",
                )
            }
            return
        }
        countdownJob?.cancel()
        updateState { it.copy(isUnlocking = true, errorMessage = null) }
        val job = scope.launch(start = CoroutineStart.LAZY) {
            val currentJob = kotlin.coroutines.coroutineContext[Job]
            try {
                when (val result = verifierService.unlock(input)) {
                    is RepositoryResult.Success -> handleUnlockResult(result.data)
                    is RepositoryResult.Error -> {
                        updateState {
                            it.copy(
                                isScreenLocked = true,
                                isUnlocking = false,
                                pinInput = "",
                                errorMessage = result.message,
                            )
                        }
                    }
                    is RepositoryResult.Exception -> {
                        updateState {
                            it.copy(
                                isScreenLocked = true,
                                isUnlocking = false,
                                pinInput = "",
                                errorMessage = "Terjadi kesalahan saat memverifikasi PIN. Coba lagi.",
                            )
                        }
                    }
                }
            } finally {
                if (unlockJob === currentJob) {
                    unlockJob = null
                }
                if (_uiState.value.isUnlocking) {
                    updateState {
                        it.copy(
                            isUnlocking = false,
                            pinInput = "",
                        )
                    }
                }
            }
        }
        unlockJob = job
        job.start()
    }

    private fun handleUnlockResult(result: PinUnlockResult) {
        when (result) {
            PinUnlockResult.Unlocked -> {
                isShown = false
                lockScreenDeadlineElapsedMillis = 0L
                restoreLockoutJob?.cancel()
                countdownJob?.cancel()
                updateState {
                    it.copy(
                        isScreenLocked = false,
                        pinInput = "",
                        errorMessage = null,
                        isUnlocking = false,
                        lockedUntilEpochMillis = null,
                        remainingLockSeconds = 0L,
                    )
                }
            }

            is PinUnlockResult.ForceLogout -> {
                countdownJob?.cancel()
                updateState {
                    it.copy(
                        isScreenLocked = true,
                        pinInput = "",
                        errorMessage = result.message,
                        isUnlocking = false,
                    )
                }
            }

            is PinUnlockResult.Failed -> {
                if (result.isLocked) {
                    val nowWall = clockMillis()
                    val initialRemainingMillis = result.remainingLockMillis?.takeIf { it > 0L }
                        ?: result.lockedUntilEpochMillis?.let { (it - nowWall).takeIf { diff -> diff > 0L } }
                        ?: DEFAULT_LOCKOUT_FALLBACK_MILLIS
                    val deadlineElapsedMillis = elapsedRealtimeMillis() + initialRemainingMillis
                    val initialRemainingSeconds = remainingLockSecondsFromMillis(initialRemainingMillis)
                    val displayLockedUntil = result.lockedUntilEpochMillis?.takeIf { it > nowWall } ?: 0L
                    startCountdown(
                        displayLockedUntilEpochMillis = displayLockedUntil,
                        deadlineElapsedMillis = deadlineElapsedMillis,
                        initialRemainingSeconds = initialRemainingSeconds,
                    )
                } else {
                    val errorText = when {
                        result.attemptsLeft > 0 -> "PIN salah. Sisa percobaan: ${result.attemptsLeft}."
                        else -> "PIN salah. Coba lagi."
                    }
                    updateState {
                        it.copy(
                            isScreenLocked = true,
                            pinInput = "",
                            errorMessage = errorText,
                            isUnlocking = false,
                        )
                    }
                }
            }
        }
    }

    private fun startCountdown(
        displayLockedUntilEpochMillis: Long,
        deadlineElapsedMillis: Long,
        initialRemainingSeconds: Long,
    ) {
        countdownJob?.cancel()
        lockScreenDeadlineElapsedMillis = deadlineElapsedMillis
        val storedLockedUntil = displayLockedUntilEpochMillis.takeIf { it > 0L }
        updateState {
            it.copy(
                isScreenLocked = true,
                pinInput = "",
                isUnlocking = false,
                lockedUntilEpochMillis = storedLockedUntil,
                remainingLockSeconds = initialRemainingSeconds,
                errorMessage = formatPinLockoutMessage(displayLockedUntilEpochMillis, initialRemainingSeconds),
            )
        }
        countdownJob = scope.launch {
            var remaining = initialRemainingSeconds
            while (remaining > 0L) {
                delay(lockoutTickIntervalMillis)
                remaining = remainingLockSecondsUntilElapsed(deadlineElapsedMillis)
                if (remaining > 0L) {
                    updateState {
                        it.copy(
                            remainingLockSeconds = remaining,
                            errorMessage = formatPinLockoutMessage(displayLockedUntilEpochMillis, remaining),
                        )
                    }
                }
            }
            lockScreenDeadlineElapsedMillis = 0L
            updateState {
                it.copy(
                    lockedUntilEpochMillis = null,
                    remainingLockSeconds = 0L,
                    errorMessage = null,
                )
            }
        }
    }

    private fun remainingLockSecondsUntilElapsed(deadlineElapsedMillis: Long): Long {
        return remainingLockSecondsFromMillis(deadlineElapsedMillis - elapsedRealtimeMillis())
    }

    private fun remainingLockSecondsFromMillis(diffMillis: Long): Long {
        if (diffMillis <= 0L) return 0L
        return (diffMillis + 999L) / 1000L
    }

    fun clear() {
        unlockJob?.cancel()
        unlockJob = null
        countdownJob?.cancel()
        countdownJob = null
        restoreLockoutJob?.cancel()
        restoreLockoutJob = null
    }

    companion object {
        private const val DEFAULT_LOCKOUT_FALLBACK_MILLIS = 30_000L
    }
}

class QuickPinLockViewModel(
    pinUnlockService: PinUnlockService?,
    clockMillis: () -> Long = { System.currentTimeMillis() },
    elapsedRealtimeMillis: () -> Long = { defaultElapsedRealtimeMillis() },
    lockoutTickIntervalMillis: Long = 1_000L,
) : ViewModel() {
    private val controller = QuickPinLockController(
        scope = viewModelScope,
        pinUnlockService = pinUnlockService,
        clockMillis = clockMillis,
        elapsedRealtimeMillis = elapsedRealtimeMillis,
        lockoutTickIntervalMillis = lockoutTickIntervalMillis,
    )

    val uiState: StateFlow<QuickPinLockUiState> = controller.uiState

    fun lockScreen() {
        controller.lockScreen()
    }

    fun onScreenClosed() {
        controller.onScreenClosed()
    }

    fun refreshLockout() {
        controller.refreshLockout()
    }

    fun appendDigit(digit: Char) {
        controller.appendDigit(digit)
    }

    fun deleteDigit() {
        controller.deleteDigit()
    }

    fun updatePinInput(pin: String) {
        controller.updatePinInput(pin)
    }

    fun unlockScreen() {
        controller.unlockScreen()
    }

    override fun onCleared() {
        controller.clear()
        super.onCleared()
    }

    companion object {
        fun factory(
            pinUnlockService: PinUnlockService?,
            clockMillis: () -> Long = { System.currentTimeMillis() },
            elapsedRealtimeMillis: () -> Long = { defaultElapsedRealtimeMillis() },
            lockoutTickIntervalMillis: Long = 1_000L,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return QuickPinLockViewModel(
                    pinUnlockService = pinUnlockService,
                    clockMillis = clockMillis,
                    elapsedRealtimeMillis = elapsedRealtimeMillis,
                    lockoutTickIntervalMillis = lockoutTickIntervalMillis,
                ) as T
            }
        }
    }
}
