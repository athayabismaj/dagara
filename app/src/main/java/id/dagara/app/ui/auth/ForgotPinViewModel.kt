package id.dagara.app.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.repository.AuthRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.sync.defaultElapsedRealtimeMillis
import id.dagara.app.ui.auth.components.OtpCodeLogic
import id.dagara.app.ui.common.viewModelFactory
import java.io.IOException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ForgotPinEntryState(
    val isRequestingCode: Boolean = false,
    val cooldownRemainingSeconds: Int = 0,
    val noticeId: Long = 0L,
    val noticeMessage: String? = null,
)

data class ForgotPinUiState(
    val isActive: Boolean = false,
    val step: ForgotPinStep = ForgotPinStep.CODE,
    val maskedEmail: String = "",
    val recipient: String = "SELF",
    val codeDigits: List<String> = OtpCodeLogic.emptyDigits(),
    val newPinDigits: List<String> = OtpCodeLogic.emptyDigits(),
    val confirmPinDigits: List<String> = OtpCodeLogic.emptyDigits(),
    val isLoading: Boolean = false,
    val isResending: Boolean = false,
    val codeError: String? = null,
    val newPinError: String? = null,
    val confirmPinError: String? = null,
    val failureMessage: String? = null,
    val resendRemainingSeconds: Int = 0,
    val stepToastId: Long = 0L,
    val stepToastMessage: String? = null,
    val shouldNavigateToResetScreen: Boolean = false,
    val isCompleted: Boolean = false,
    val fromProfile: Boolean = false,
    val sessionExpiredMessage: String? = null,
)

class ForgotPinViewModel(
    private val authRepository: AuthRepository,
    private val isOnlineProvider: () -> Boolean = { true },
    private val tickIntervalMillis: Long = 1_000L,
    private val elapsedRealtimeMillis: () -> Long = { defaultElapsedRealtimeMillis() },
) : ViewModel() {

    private val _entryState = MutableStateFlow(ForgotPinEntryState())
    val entryState: StateFlow<ForgotPinEntryState> = _entryState.asStateFlow()

    private val _uiState = MutableStateFlow(ForgotPinUiState())
    val uiState: StateFlow<ForgotPinUiState> = _uiState.asStateFlow()

    private var resetToken: String? = null
    private var resendCountdownJob: Job? = null
    private var entryCooldownJob: Job? = null
    private var nextToastId: Long = 1L
    private var nextEntryNoticeId: Long = 1L

    fun requestStartForgotPin(
        isOnline: Boolean = isOnlineProvider(),
        fromProfile: Boolean = false,
    ) {
        if (!isOnline) {
            _entryState.value = _entryState.value.copy(
                noticeId = nextEntryNoticeId++,
                noticeMessage = ForgotPinValidatorAndErrorMapper.FAILURE_OFFLINE,
            )
            return
        }
        val currentEntry = _entryState.value
        if (currentEntry.isRequestingCode) return
        if (currentEntry.cooldownRemainingSeconds > 0) {
            _entryState.value = currentEntry.copy(
                noticeId = nextEntryNoticeId++,
                noticeMessage = ForgotPinValidatorAndErrorMapper.formatRateLimitMessage(
                    currentEntry.cooldownRemainingSeconds.toLong()
                ),
            )
            return
        }

        _entryState.value = currentEntry.copy(
            isRequestingCode = true,
            noticeMessage = null,
        )
        viewModelScope.launch {
            when (val result = authRepository.requestForgotPinCode()) {
                is RepositoryResult.Success -> {
                    val challenge = result.data
                    entryCooldownJob?.cancel()
                    resetToken = null
                    _entryState.value = ForgotPinEntryState()
                    _uiState.value = ForgotPinUiState(
                        isActive = true,
                        step = ForgotPinStep.CODE,
                        maskedEmail = challenge.maskedEmail,
                        recipient = challenge.recipient,
                        shouldNavigateToResetScreen = true,
                        fromProfile = fromProfile,
                    )
                    startResendCountdown(challenge.resendAfterSeconds)
                }

                is RepositoryResult.Error -> {
                    val mapped = ForgotPinValidatorAndErrorMapper.mapForgotCodeFailure(
                        code = result.code,
                        retryAfterSeconds = result.retryAfterSeconds,
                        httpStatus = result.httpStatus,
                    )
                    if (mapped.isUnauthorized) {
                        clearAllState(sessionExpiredMessage = mapped.message)
                    } else {
                        _entryState.value = _entryState.value.copy(
                            isRequestingCode = false,
                            noticeId = nextEntryNoticeId++,
                            noticeMessage = mapped.message,
                        )
                        mapped.retryAfterSeconds?.takeIf { it > 0L }?.let { retrySec ->
                            startEntryCooldown(retrySec.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
                        }
                    }
                }

                is RepositoryResult.Exception -> {
                    val msg = if (result.throwable is IOException) {
                        ForgotPinValidatorAndErrorMapper.FAILURE_OFFLINE
                    } else {
                        ForgotPinValidatorAndErrorMapper.FAILURE_SEND_CODE
                    }
                    _entryState.value = _entryState.value.copy(
                        isRequestingCode = false,
                        noticeId = nextEntryNoticeId++,
                        noticeMessage = msg,
                    )
                }
            }
        }
    }

    /** Mengarahkan pemilik yang belum punya PIN; kode email di "Lupa PIN" juga dipakai untuk PIN pertama. */
    fun suggestCreatingPin() {
        _entryState.value = _entryState.value.copy(
            noticeId = nextEntryNoticeId++,
            noticeMessage = "Belum punya PIN? Ketuk Lupa PIN untuk membuatnya.",
        )
    }

    fun consumeEntryNotice() {
        _entryState.value = _entryState.value.copy(noticeMessage = null)
    }

    fun consumeNavigationToResetScreen() {
        _uiState.value = _uiState.value.copy(shouldNavigateToResetScreen = false)
    }

    fun onCodeDigitsChanged(digits: List<String>) {
        val current = _uiState.value
        _uiState.value = current.copy(
            codeDigits = digits,
            codeError = null,
            failureMessage = null,
        )
    }

    fun submitCodeStep(isOnline: Boolean = isOnlineProvider()) {
        val current = _uiState.value
        if (current.isLoading || current.isResending) return
        val code = OtpCodeLogic.toCodeString(current.codeDigits)
        val validationError = ForgotPinValidatorAndErrorMapper.validateCode(code)
        if (validationError != null) {
            _uiState.value = current.copy(
                codeError = validationError,
                failureMessage = null,
            )
            return
        }
        if (!isOnline) {
            _uiState.value = current.copy(
                codeError = null,
                failureMessage = ForgotPinValidatorAndErrorMapper.FAILURE_OFFLINE,
            )
            return
        }

        _uiState.value = current.copy(
            isLoading = true,
            codeError = null,
            failureMessage = null,
        )
        viewModelScope.launch {
            when (val result = authRepository.verifyPinResetCode(code)) {
                is RepositoryResult.Success -> {
                    resetToken = result.data.resetToken
                    _uiState.value = _uiState.value.copy(
                        step = ForgotPinStep.NEW_PIN,
                        codeDigits = OtpCodeLogic.emptyDigits(),
                        newPinDigits = OtpCodeLogic.emptyDigits(),
                        confirmPinDigits = OtpCodeLogic.emptyDigits(),
                        isLoading = false,
                        codeError = null,
                        newPinError = null,
                        confirmPinError = null,
                        failureMessage = null,
                    )
                }

                is RepositoryResult.Error -> {
                    val mapped = ForgotPinValidatorAndErrorMapper.mapVerifyCodeFailure(
                        code = result.code,
                        retryAfterSeconds = result.retryAfterSeconds,
                        httpStatus = result.httpStatus,
                    )
                    when (mapped) {
                        is ForgotPinVerifyFailure.CodeFieldError -> {
                            _uiState.value = _uiState.value.copy(
                                isLoading = false,
                                codeError = mapped.message,
                                failureMessage = null,
                            )
                        }
                        is ForgotPinVerifyFailure.FailureBanner -> {
                            if (mapped.isUnauthorized) {
                                clearAllState(sessionExpiredMessage = mapped.message)
                            } else {
                                _uiState.value = _uiState.value.copy(
                                    isLoading = false,
                                    codeError = null,
                                    failureMessage = mapped.message,
                                )
                                mapped.retryAfterSeconds?.takeIf { it > 0L }?.let { retrySec ->
                                    startResendCountdown(retrySec.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
                                }
                            }
                        }
                    }
                }

                is RepositoryResult.Exception -> {
                    val msg = if (result.throwable is IOException) {
                        ForgotPinValidatorAndErrorMapper.FAILURE_OFFLINE
                    } else {
                        ForgotPinValidatorAndErrorMapper.FAILURE_VERIFY_CODE
                    }
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        failureMessage = msg,
                    )
                }
            }
        }
    }

    fun resendCode(isOnline: Boolean = isOnlineProvider()) {
        val current = _uiState.value
        if (current.isLoading || current.isResending || current.resendRemainingSeconds > 0) return
        if (!isOnline) {
            _uiState.value = current.copy(
                failureMessage = ForgotPinValidatorAndErrorMapper.FAILURE_OFFLINE,
            )
            return
        }

        _uiState.value = current.copy(
            isResending = true,
            codeError = null,
            failureMessage = null,
        )
        viewModelScope.launch {
            when (val result = authRepository.requestForgotPinCode()) {
                is RepositoryResult.Success -> {
                    val challenge = result.data
                    _uiState.value = _uiState.value.copy(
                        maskedEmail = challenge.maskedEmail,
                        recipient = challenge.recipient,
                        codeDigits = OtpCodeLogic.emptyDigits(),
                        isResending = false,
                        codeError = null,
                        failureMessage = null,
                        stepToastId = nextToastId++,
                        stepToastMessage = "Kode baru dikirim.",
                    )
                    startResendCountdown(challenge.resendAfterSeconds)
                }

                is RepositoryResult.Error -> {
                    val mapped = ForgotPinValidatorAndErrorMapper.mapForgotCodeFailure(
                        code = result.code,
                        retryAfterSeconds = result.retryAfterSeconds,
                        httpStatus = result.httpStatus,
                    )
                    if (mapped.isUnauthorized) {
                        clearAllState(sessionExpiredMessage = mapped.message)
                    } else {
                        _uiState.value = _uiState.value.copy(
                            isResending = false,
                            failureMessage = mapped.message,
                        )
                        mapped.retryAfterSeconds?.takeIf { it > 0L }?.let { retrySec ->
                            startResendCountdown(retrySec.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
                        }
                    }
                }

                is RepositoryResult.Exception -> {
                    val msg = if (result.throwable is IOException) {
                        ForgotPinValidatorAndErrorMapper.FAILURE_OFFLINE
                    } else {
                        ForgotPinValidatorAndErrorMapper.FAILURE_SEND_CODE
                    }
                    _uiState.value = _uiState.value.copy(
                        isResending = false,
                        failureMessage = msg,
                    )
                }
            }
        }
    }

    fun onNewPinDigitsChanged(digits: List<String>) {
        val current = _uiState.value
        _uiState.value = current.copy(
            newPinDigits = digits,
            newPinError = null,
            failureMessage = null,
        )
    }

    fun onConfirmPinDigitsChanged(digits: List<String>) {
        val current = _uiState.value
        _uiState.value = current.copy(
            confirmPinDigits = digits,
            confirmPinError = null,
            failureMessage = null,
        )
    }

    fun submitNewPinStep(isOnline: Boolean = isOnlineProvider()) {
        val current = _uiState.value
        if (current.isLoading) return
        val newPin = OtpCodeLogic.toCodeString(current.newPinDigits)
        val confirmPin = OtpCodeLogic.toCodeString(current.confirmPinDigits)
        val validation = ForgotPinValidatorAndErrorMapper.validateNewPins(
            newPin = newPin,
            confirmPin = confirmPin,
        )
        if (!validation.isValid) {
            _uiState.value = current.copy(
                newPinError = validation.newPinError,
                confirmPinError = validation.confirmPinError,
                failureMessage = null,
            )
            return
        }
        if (!isOnline) {
            _uiState.value = current.copy(
                newPinError = null,
                confirmPinError = null,
                failureMessage = ForgotPinValidatorAndErrorMapper.FAILURE_OFFLINE,
            )
            return
        }

        val tokenSnapshot = resetToken?.trim().orEmpty()
        if (tokenSnapshot.isEmpty()) {
            _uiState.value = current.copy(
                step = ForgotPinStep.CODE,
                codeDigits = OtpCodeLogic.emptyDigits(),
                newPinDigits = OtpCodeLogic.emptyDigits(),
                confirmPinDigits = OtpCodeLogic.emptyDigits(),
                newPinError = null,
                confirmPinError = null,
                failureMessage = ForgotPinValidatorAndErrorMapper.ERROR_TOKEN_INVALID,
            )
            return
        }

        _uiState.value = current.copy(
            isLoading = true,
            newPinError = null,
            confirmPinError = null,
            failureMessage = null,
        )
        viewModelScope.launch {
            when (val result = authRepository.resetPinWithCode(tokenSnapshot, newPin)) {
                is RepositoryResult.Success -> {
                    resetToken = null
                    resendCountdownJob?.cancel()
                    entryCooldownJob?.cancel()
                    _entryState.value = ForgotPinEntryState()
                    _uiState.value = ForgotPinUiState(
                        isCompleted = true,
                        fromProfile = _uiState.value.fromProfile,
                    )
                }

                is RepositoryResult.Error -> {
                    val mapped = ForgotPinValidatorAndErrorMapper.mapResetWithCodeFailure(
                        code = result.code,
                        retryAfterSeconds = result.retryAfterSeconds,
                        httpStatus = result.httpStatus,
                    )
                    when (mapped) {
                        is ForgotPinResetFailure.ReturnToCodeStep -> {
                            resetToken = null
                            _uiState.value = _uiState.value.copy(
                                step = ForgotPinStep.CODE,
                                codeDigits = OtpCodeLogic.emptyDigits(),
                                newPinDigits = OtpCodeLogic.emptyDigits(),
                                confirmPinDigits = OtpCodeLogic.emptyDigits(),
                                isLoading = false,
                                codeError = null,
                                newPinError = null,
                                confirmPinError = null,
                                failureMessage = mapped.message,
                            )
                        }

                        is ForgotPinResetFailure.NewPinFieldError -> {
                            _uiState.value = _uiState.value.copy(
                                isLoading = false,
                                newPinError = mapped.message,
                                failureMessage = null,
                            )
                        }

                        is ForgotPinResetFailure.FailureBanner -> {
                            if (mapped.isUnauthorized) {
                                clearAllState(sessionExpiredMessage = mapped.message)
                            } else {
                                _uiState.value = _uiState.value.copy(
                                    isLoading = false,
                                    failureMessage = mapped.message,
                                )
                                mapped.retryAfterSeconds?.takeIf { it > 0L }?.let { retrySec ->
                                    startResendCountdown(retrySec.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
                                }
                            }
                        }
                    }
                }

                is RepositoryResult.Exception -> {
                    val msg = if (result.throwable is IOException) {
                        ForgotPinValidatorAndErrorMapper.FAILURE_OFFLINE
                    } else {
                        ForgotPinValidatorAndErrorMapper.FAILURE_SAVE_PIN
                    }
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        failureMessage = msg,
                    )
                }
            }
        }
    }

    fun dismissStepToast() {
        _uiState.value = _uiState.value.copy(stepToastMessage = null)
    }

    fun cancelFlow() {
        resetToken = null
        resendCountdownJob?.cancel()
        _uiState.value = ForgotPinUiState()
    }

    fun resetState() {
        clearAllState(sessionExpiredMessage = null)
    }

    private fun clearAllState(sessionExpiredMessage: String?) {
        resetToken = null
        resendCountdownJob?.cancel()
        entryCooldownJob?.cancel()
        _entryState.value = ForgotPinEntryState()
        _uiState.value = ForgotPinUiState(sessionExpiredMessage = sessionExpiredMessage)
    }

    private fun startResendCountdown(seconds: Int) {
        resendCountdownJob?.cancel()
        val safeSeconds = seconds.coerceAtLeast(0)
        if (safeSeconds == 0) {
            _uiState.value = _uiState.value.copy(resendRemainingSeconds = 0)
            return
        }
        val safeTickMillis = tickIntervalMillis.coerceAtLeast(1L)
        var remainingMillis = safeSeconds * 1_000L
        var lastElapsed = elapsedRealtimeMillis()
        _uiState.value = _uiState.value.copy(resendRemainingSeconds = safeSeconds)
        resendCountdownJob = viewModelScope.launch {
            while (remainingMillis > 0L) {
                delay(safeTickMillis)
                val nowElapsed = elapsedRealtimeMillis()
                val rawDelta = (nowElapsed - lastElapsed).coerceAtLeast(0L)
                lastElapsed = nowElapsed
                val stepDelta = maxOf(rawDelta, safeTickMillis)
                remainingMillis = (remainingMillis - stepDelta).coerceAtLeast(0L)
                val remaining = ((remainingMillis + 999L) / 1_000L).toInt()
                _uiState.value = _uiState.value.copy(resendRemainingSeconds = remaining.coerceAtLeast(0))
            }
        }
    }

    private fun startEntryCooldown(seconds: Int) {
        entryCooldownJob?.cancel()
        val safeSeconds = seconds.coerceAtLeast(0)
        if (safeSeconds == 0) {
            _entryState.value = _entryState.value.copy(cooldownRemainingSeconds = 0)
            return
        }
        val safeTickMillis = tickIntervalMillis.coerceAtLeast(1L)
        var remainingMillis = safeSeconds * 1_000L
        var lastElapsed = elapsedRealtimeMillis()
        _entryState.value = _entryState.value.copy(cooldownRemainingSeconds = safeSeconds)
        entryCooldownJob = viewModelScope.launch {
            while (remainingMillis > 0L) {
                delay(safeTickMillis)
                val nowElapsed = elapsedRealtimeMillis()
                val rawDelta = (nowElapsed - lastElapsed).coerceAtLeast(0L)
                lastElapsed = nowElapsed
                val stepDelta = maxOf(rawDelta, safeTickMillis)
                remainingMillis = (remainingMillis - stepDelta).coerceAtLeast(0L)
                val remaining = ((remainingMillis + 999L) / 1_000L).toInt()
                _entryState.value = _entryState.value.copy(
                    cooldownRemainingSeconds = remaining.coerceAtLeast(0),
                )
            }
        }
    }

    override fun onCleared() {
        resetToken = null
        resendCountdownJob?.cancel()
        entryCooldownJob?.cancel()
        _entryState.value = ForgotPinEntryState()
        _uiState.value = ForgotPinUiState()
        super.onCleared()
    }

    companion object {
        fun factory(
            authRepository: AuthRepository,
            isOnlineProvider: () -> Boolean = { true },
        ): ViewModelProvider.Factory {
            return viewModelFactory {
                ForgotPinViewModel(
                    authRepository = authRepository,
                    isOnlineProvider = isOnlineProvider,
                    elapsedRealtimeMillis = { defaultElapsedRealtimeMillis() },
                )
            }
        }
    }
}
