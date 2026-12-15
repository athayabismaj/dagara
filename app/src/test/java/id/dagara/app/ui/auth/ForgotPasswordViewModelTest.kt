package id.dagara.app.ui.auth

import id.dagara.app.data.model.AuthenticatedSession
import id.dagara.app.data.model.UserProfile
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.repository.AuthRepository
import id.dagara.app.data.repository.PinUnlockResult
import id.dagara.app.data.repository.RepositoryResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ForgotPasswordViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun startFlowPrefillsEmailAndAntiEnumerationAdvancesToCodeStep() = runTest(testDispatcher) {
        val repo = ProgrammableForgotAuthRepository()
        val vm = AuthViewModel(
            authRepository = repo,
            tickIntervalMillis = 1_000L,
            elapsedRealtimeMillis = { testDispatcher.scheduler.currentTime },
        )

        vm.startForgotPasswordFlow("  owner@usaha.id ")
        assertEquals(ForgotPasswordStep.EMAIL, vm.forgotPasswordState.value.step)
        assertEquals("owner@usaha.id", vm.forgotPasswordState.value.email)

        vm.submitForgotEmailStep()
        runCurrent()

        assertEquals(1, repo.forgotCalls.size)
        assertEquals("owner@usaha.id", repo.forgotCalls.single())
        val state = vm.forgotPasswordState.value
        assertEquals(ForgotPasswordStep.CODE, state.step)
        assertEquals(AuthViewModel.DEFAULT_RESEND_COOLDOWN_SECONDS, state.resendRemainingSeconds)
        assertNull(state.failureMessage)

        advanceTimeBy(59_000L)
        runCurrent()
        assertEquals(0, vm.forgotPasswordState.value.resendRemainingSeconds)
    }

    @Test
    fun resendClearsExistingDigitsRestartsCooldownAndHonorsServer429RetryAfter() = runTest(testDispatcher) {
        val repo = ProgrammableForgotAuthRepository()
        val vm = AuthViewModel(
            authRepository = repo,
            tickIntervalMillis = 1_000L,
            elapsedRealtimeMillis = { testDispatcher.scheduler.currentTime },
        )

        vm.startForgotPasswordFlow("owner@usaha.id")
        vm.submitForgotEmailStep()
        runCurrent()

        vm.onForgotCodeDigitsChanged(listOf("1", "2", "3", "4", "5", ""))
        // Habiskan cooldown awal 59 detik
        advanceTimeBy(59_000L)
        runCurrent()
        assertEquals(0, vm.forgotPasswordState.value.resendRemainingSeconds)

        // Resend sukses -> kosongkan kotak kode & mulai hitung mundur lagi
        vm.resendForgotPasswordCode()
        runCurrent()

        val afterResend = vm.forgotPasswordState.value
        assertEquals(listOf("", "", "", "", "", ""), afterResend.codeDigits)
        assertEquals(AuthViewModel.DEFAULT_RESEND_COOLDOWN_SECONDS, afterResend.resendRemainingSeconds)
        assertEquals("Kode baru dikirim", afterResend.stepToastMessage)

        // Habiskan cooldown lagi lalu simulasikan 429 RATE_LIMITED dengan Retry-After = 180s
        advanceTimeBy(59_000L)
        runCurrent()
        repo.forgotResult = RepositoryResult.Error(
            code = ApiErrorCodes.RATE_LIMITED,
            message = "ignored",
            retryAfterSeconds = 180L,
        )
        vm.resendForgotPasswordCode()
        runCurrent()

        val after429 = vm.forgotPasswordState.value
        assertEquals(180, after429.resendRemainingSeconds)
        assertTrue(after429.failureMessage?.contains("3 menit") == true)

        advanceTimeBy(180_000L)
        runCurrent()
        assertEquals(0, vm.forgotPasswordState.value.resendRemainingSeconds)
    }

    @Test
    fun resetCodeInvalidReturnsToCodeStepAndPreservesNewPasswordUntilSuccess() = runTest(testDispatcher) {
        val repo = ProgrammableForgotAuthRepository()
        val vm = AuthViewModel(
            authRepository = repo,
            tickIntervalMillis = 1_000L,
            elapsedRealtimeMillis = { testDispatcher.scheduler.currentTime },
        )

        vm.startForgotPasswordFlow("owner@usaha.id")
        vm.submitForgotEmailStep()
        runCurrent()

        vm.onForgotCodeDigitsChanged(listOf("1", "1", "1", "1", "1", "1"))
        vm.submitForgotCodeStep()
        assertEquals(ForgotPasswordStep.NEW_PASSWORD, vm.forgotPasswordState.value.step)

        vm.onForgotNewPasswordChanged("SandiAman2026")
        vm.onForgotConfirmPasswordChanged("SandiAman2026")

        // Server menolak dengan RESET_CODE_INVALID -> kembali ke langkah 2, kata sandi tetap tersimpan di memori
        repo.resetResult = RepositoryResult.Error(ApiErrorCodes.RESET_CODE_INVALID, "ignored")
        vm.submitForgotNewPasswordStep()
        runCurrent()

        val bounced = vm.forgotPasswordState.value
        assertEquals(ForgotPasswordStep.CODE, bounced.step)
        assertEquals(ForgotPasswordValidatorAndErrorMapper.ERROR_CODE_INVALID_OR_EXPIRED, bounced.codeError)
        assertEquals("SandiAman2026", bounced.newPassword)
        assertEquals("SandiAman2026", bounced.confirmPassword)

        // Perbaiki kode -> lanjut ke langkah 3 tanpa perlu mengetik ulang sandi -> sukses
        vm.onForgotCodeDigitsChanged(listOf("4", "8", "2", "9", "1", "6"))
        vm.submitForgotCodeStep()
        assertEquals(ForgotPasswordStep.NEW_PASSWORD, vm.forgotPasswordState.value.step)
        assertEquals("SandiAman2026", vm.forgotPasswordState.value.newPassword)

        repo.resetResult = RepositoryResult.Success(Unit)
        vm.submitForgotNewPasswordStep()
        runCurrent()

        val completed = vm.forgotPasswordState.value
        assertTrue(completed.isCompleted)
        assertEquals("", completed.email)
        assertEquals("", completed.newPassword)
        assertEquals("", completed.confirmPassword)
        assertEquals(listOf("", "", "", "", "", ""), completed.codeDigits)
        assertEquals(AuthViewModel.FORGOT_PASSWORD_RESET_SUCCESS_MESSAGE, vm.loginNotice.value)
    }

    @Test
    fun cancelFlowClearsTypedPasswordsFromMemory() = runTest(testDispatcher) {
        val vm = AuthViewModel(
            authRepository = ProgrammableForgotAuthRepository(),
            tickIntervalMillis = 1_000L,
            elapsedRealtimeMillis = { testDispatcher.scheduler.currentTime },
        )
        vm.startForgotPasswordFlow("owner@usaha.id")
        vm.submitForgotEmailStep()
        runCurrent()
        vm.onForgotCodeDigitsChanged(listOf("4", "8", "2", "9", "1", "6"))
        vm.submitForgotCodeStep()
        vm.onForgotNewPasswordChanged("Rahasia123")
        vm.onForgotConfirmPasswordChanged("Rahasia123")

        vm.resetForgotPasswordState()

        val resetState = vm.forgotPasswordState.value
        assertEquals(ForgotPasswordStep.EMAIL, resetState.step)
        assertEquals("", resetState.email)
        assertEquals("", resetState.newPassword)
        assertEquals("", resetState.confirmPassword)
        assertFalse(resetState.isCompleted)
    }

    @Test
    fun networkFailureOnEmailStepStaysOnEmailStepAndChangingEmailClearsSavedPasswords() = runTest(testDispatcher) {
        val repo = ProgrammableForgotAuthRepository()
        val vm = AuthViewModel(
            authRepository = repo,
            tickIntervalMillis = 1_000L,
            elapsedRealtimeMillis = { testDispatcher.scheduler.currentTime },
        )

        vm.startForgotPasswordFlow("owner@usaha.id")
        repo.forgotResult = RepositoryResult.Exception(java.io.IOException("timeout"))
        vm.submitForgotEmailStep()
        runCurrent()

        assertEquals(ForgotPasswordStep.EMAIL, vm.forgotPasswordState.value.step)
        assertEquals(ForgotPasswordValidatorAndErrorMapper.FAILURE_SEND_CODE, vm.forgotPasswordState.value.failureMessage)

        // Berhasil ke langkah 2 & ketik sandi di langkah 3
        repo.forgotResult = RepositoryResult.Success("ok")
        vm.submitForgotEmailStep()
        runCurrent()
        vm.onForgotCodeDigitsChanged(listOf("1", "2", "3", "4", "5", "6"))
        vm.submitForgotCodeStep()
        vm.onForgotNewPasswordChanged("Rahasia123")
        vm.onForgotConfirmPasswordChanged("Rahasia123")

        // Kembali ke langkah 1 dan ubah email ke akun lain -> sandi sebelumnya harus dibersihkan
        vm.returnToForgotCodeStep()
        vm.returnToForgotEmailStep()
        vm.onForgotEmailChanged("lain@usaha.id")
        vm.submitForgotEmailStep()
        runCurrent()

        assertEquals(ForgotPasswordStep.CODE, vm.forgotPasswordState.value.step)
        assertEquals("", vm.forgotPasswordState.value.newPassword)
        assertEquals("", vm.forgotPasswordState.value.confirmPassword)
    }

    @Test
    fun rateLimitedWithoutRetryAfterAndDefaultCredentialForbiddenMapProperly() = runTest(testDispatcher) {
        val repo = ProgrammableForgotAuthRepository()
        val vm = AuthViewModel(
            authRepository = repo,
            tickIntervalMillis = 1_000L,
            elapsedRealtimeMillis = { testDispatcher.scheduler.currentTime },
        )

        vm.startForgotPasswordFlow("owner@usaha.id")
        repo.forgotResult = RepositoryResult.Error(code = ApiErrorCodes.RATE_LIMITED, message = "ignored", retryAfterSeconds = null)
        vm.submitForgotEmailStep()
        runCurrent()

        assertEquals(ForgotPasswordStep.EMAIL, vm.forgotPasswordState.value.step)
        assertEquals(0, vm.forgotPasswordState.value.resendRemainingSeconds)
        assertTrue(vm.forgotPasswordState.value.failureMessage?.contains("Terlalu banyak percobaan") == true)

        repo.forgotResult = RepositoryResult.Success("ok")
        vm.submitForgotEmailStep()
        runCurrent()
        vm.onForgotCodeDigitsChanged(listOf("4", "8", "2", "9", "1", "6"))
        vm.submitForgotCodeStep()
        vm.onForgotNewPasswordChanged("katasandi")
        vm.onForgotConfirmPasswordChanged("katasandi")
        repo.resetResult = RepositoryResult.Error(code = ApiErrorCodes.DEFAULT_CREDENTIAL_FORBIDDEN, message = "ignored")
        vm.submitForgotNewPasswordStep()
        runCurrent()

        assertEquals(ForgotPasswordStep.NEW_PASSWORD, vm.forgotPasswordState.value.step)
        assertEquals(
            ForgotPasswordValidatorAndErrorMapper.ERROR_DEFAULT_PASSWORD_FORBIDDEN,
            vm.forgotPasswordState.value.newPasswordError,
        )
    }
}

private class ProgrammableForgotAuthRepository : AuthRepository {
    val forgotCalls = mutableListOf<String>()
    var forgotResult: RepositoryResult<String> = RepositoryResult.Success("Jika email terdaftar, kode dikirim.")
    var resetResult: RepositoryResult<Unit> = RepositoryResult.Success(Unit)

    override suspend fun login(username: String, password: String): RepositoryResult<AuthenticatedSession> =
        error("unused")

    override suspend fun forgotPassword(email: String): RepositoryResult<String> {
        forgotCalls += email
        return forgotResult
    }

    override suspend fun resetPasswordWithOtp(
        email: String,
        code: String,
        newPassword: String,
    ): RepositoryResult<Unit> = resetResult

    override suspend fun unlock(pin: String): RepositoryResult<PinUnlockResult> = error("unused")
    override suspend fun resetPinWithPassword(currentPassword: String, newPin: String): RepositoryResult<Unit> =
        error("unused")
    override suspend fun getProfile(): RepositoryResult<UserProfile> = error("unused")
    override suspend fun changeMyPassword(oldPassword: String, newPassword: String): RepositoryResult<Unit> =
        error("unused")
    override suspend fun changeMyPin(oldPin: String, newPin: String): RepositoryResult<Unit> = error("unused")
}
