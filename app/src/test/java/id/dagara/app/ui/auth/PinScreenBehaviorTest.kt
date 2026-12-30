package id.dagara.app.ui.auth

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import id.dagara.app.data.auth.DefaultPinUnlockService
import id.dagara.app.data.auth.InMemoryOfflinePinVerifierStore
import id.dagara.app.data.model.AuthenticatedSession
import id.dagara.app.data.model.UserProfile
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.dto.UnlockDataDto
import id.dagara.app.data.remote.dto.UnlockRequestDto
import id.dagara.app.data.remote.v1.AuthApi
import id.dagara.app.data.repository.AuthRepository
import id.dagara.app.data.repository.PinUnlockResult
import id.dagara.app.data.repository.RemoteAuthRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.session.SessionManager
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.session.TokenStore
import id.dagara.app.ui.checkout.components.LocalUncertainOrders
import id.dagara.app.ui.checkout.components.UncertainOrders
import id.dagara.app.ui.theme.DagaraTheme
import java.net.ConnectException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import retrofit2.Response

/** Halaman PIN pemilik bersama AuthViewModel. Tata letak dan ketukannya diuji di `pin/PinPageTest`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class PinScreenBehaviorTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val pinDiperiksa = mutableListOf<String>()
    private var kembaliKeMasuk = 0
    private var terbuka = 0

    private fun viewModel(unlock: suspend () -> RepositoryResult<PinUnlockResult>) = AuthViewModel(FakeAuthRepository { pin ->
        pinDiperiksa += pin
        unlock()
    })

    private fun tampilkan(viewModel: AuthViewModel, uncertainOrders: Int = 0, onBiometric: (() -> Unit)? = null) {
        composeRule.setContent {
            CompositionLocalProvider(LocalUncertainOrders provides UncertainOrders(uncertainOrders)) {
                DagaraTheme {
                    PinScreen(
                        viewModel = viewModel,
                        userName = "Hendra Wijaya",
                        onUnlockSuccess = { terbuka++ },
                        onBackToLogin = { kembaliKeMasuk++ },
                        onBiometricClick = onBiometric,
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun ketik(angka: String) {
        angka.forEach { composeRule.onNodeWithTag("pin-key-$it").performClick() }
        composeRule.waitForIdle()
    }

    private fun tap(tag: String) {
        composeRule.onNodeWithTag(tag).performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun `PIN salah memberi sisa percobaan dan hilang saat angka berikutnya ditekan`() {
        var sisa = 4
        val vm = viewModel { RepositoryResult.Success(PinUnlockResult.Failed(message = "PIN salah", attemptsLeft = sisa)) }
        tampilkan(vm)
        ketik("999999")
        composeRule.onNodeWithText("PIN salah.").assertIsDisplayed()

        ketik("1")
        composeRule.onNodeWithText("PIN salah.").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("PIN, 1 dari 6 angka").assertExists()

        sisa = 2
        ketik("23456")
        composeRule.onNodeWithText("PIN salah. Sisa 2 percobaan.").assertIsDisplayed()
        composeRule.mainClock.advanceTimeBy(650L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("PIN salah. Sisa 2 percobaan.").assertIsDisplayed()
        assertEquals(listOf("999999", "123456"), pinDiperiksa)
    }

    @Test
    fun `gagal koneksi bukan PIN salah dan papan angka langsung bisa dipakai lagi`() {
        val vm = viewModel { RepositoryResult.Error("NETWORK_UNAVAILABLE", "Periksa koneksi internet.") }
        tampilkan(vm)
        ketik("123456")
        composeRule.onNodeWithText("Tidak ada internet. Coba lagi.").assertIsDisplayed()
        composeRule.onNodeWithText("PIN salah", substring = true).assertDoesNotExist()
        composeRule.onNodeWithTag("pin-key-1").assertIsEnabled()
        ketik("123456")
        assertEquals(2, pinDiperiksa.size)
        assertFalse(vm.unlockState.value is UnlockState.LockedOut)
    }

    @Test
    fun offlineWithoutVerifierShowsButuhKoneksiVerbatimInsteadOfGenericNetworkAlert() {
        val viewModel = viewModel { RepositoryResult.Error("OFFLINE_VERIFIER_UNAVAILABLE", "Butuh koneksi untuk membuka kunci") }

        composeRule.setContent {
            DagaraTheme {
                PinScreen(
                    viewModel = viewModel,
                    userName = "Kasir",
                    onUnlockSuccess = {},
                    onBackToLogin = {}
                )
            }
        }

        listOf("1", "2", "3", "4", "5", "6").forEach { d ->
            composeRule.onNodeWithTag("pin-key-$d").performClick()
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Butuh koneksi untuk membuka kunci").assertIsDisplayed()
        composeRule.onNodeWithText("Periksa koneksi internet.").assertDoesNotExist()
    }

    @Test
    fun offlineWrongPinFiveTimesShowsLockoutCountdownAndDisablesKeypad() {
        var wallMillis = 1_800_000_000_000L
        var elapsedMillis = 50_000L
        var unlockApiCalls = 0
        val tokenStore = object : TokenStore {
            private var access: String? = "access-token"
            private var refresh: String? = "refresh-token"
            private var user: SessionUser? = SessionUser("Kasir", "kasir", true, "2026-01-01", null, userId = "kasir-ui")
            override fun readAccessToken(): String? = access
            override fun readRefreshToken(): String? = refresh
            override fun saveAccessToken(token: String) { access = token }
            override fun saveTokens(accessToken: String, refreshToken: String) {
                access = accessToken
                refresh = refreshToken
            }
            override fun readSessionUser(): SessionUser? = user
            override fun saveSessionUser(user: SessionUser) { this.user = user }
            override fun clearAccessToken() {
                access = null
                refresh = null
                user = null
            }
        }
        val sessionManager = SessionManager(tokenStore).apply { lockForResume() }
        val verifierStore = InMemoryOfflinePinVerifierStore(pbkdf2Iterations = 10)
        verifierStore.saveVerifier(
            userId = "kasir-ui",
            pin = "123456",
            verifiedAtMillis = wallMillis,
            verifiedAtElapsedMillis = elapsedMillis,
            verifiedAtBootCount = 1L,
        )
        val offlineApi = object : AuthApi {
            override suspend fun ownerLogin(request: id.dagara.app.data.remote.dto.OwnerLoginRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.AuthDataDto>> = error("unused")
            override suspend fun cashierLogin(request: id.dagara.app.data.remote.dto.CashierLoginRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.AuthDataDto>> = error("unused")
            override suspend fun getOwnerTenants(): Response<ApiEnvelope<JsonElement>> = error("unused")
            override suspend fun switchTenant(request: id.dagara.app.data.remote.dto.SwitchTenantRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.AuthDataDto>> = error("unused")
            override suspend fun logout(request: id.dagara.app.data.remote.dto.LogoutRequestDto): Response<ApiEnvelope<JsonObject>> = error("unused")
            override suspend fun logoutAll(): Response<ApiEnvelope<JsonObject>> = error("unused")
            override suspend fun getMe(): Response<ApiEnvelope<id.dagara.app.data.remote.dto.MeDataDto>> = error("unused")
            override suspend fun unlock(request: UnlockRequestDto): Response<ApiEnvelope<UnlockDataDto>> {
                unlockApiCalls++
                throw ConnectException("offline")
            }
            override suspend fun changeMyPassword(request: id.dagara.app.data.remote.dto.ChangePasswordRequestDto): Response<ApiEnvelope<JsonElement>> = error("unused")
            override suspend fun changeMyPin(request: id.dagara.app.data.remote.dto.ChangePinRequestDto): Response<ApiEnvelope<JsonObject>> = error("unused")
            override suspend fun resetOwnerPin(request: id.dagara.app.data.remote.dto.ResetOwnerPinRequestDto): Response<ApiEnvelope<JsonObject>> = error("unused")
            override suspend fun forgotPin(): Response<ApiEnvelope<id.dagara.app.data.remote.dto.ForgotPinDataDto>> = error("unused")
            override suspend fun verifyPinResetCode(request: id.dagara.app.data.remote.dto.VerifyPinResetCodeRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.VerifyPinResetCodeDataDto>> = error("unused")
            override suspend fun resetPinWithCode(request: id.dagara.app.data.remote.dto.ResetPinWithCodeRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.ResetPinWithCodeDataDto>> = error("unused")
            override suspend fun forgotPassword(request: id.dagara.app.data.remote.dto.ForgotPasswordRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.ForgotPasswordDataDto>> = error("unused")
            override suspend fun resetPasswordWithOtp(request: id.dagara.app.data.remote.dto.ResetPasswordOtpRequestDto): Response<ApiEnvelope<JsonObject>> = error("unused")
            override suspend fun getSessions(): Response<ApiEnvelope<List<id.dagara.app.data.remote.dto.DeviceSessionDto>>> = error("unused")
            override suspend fun revokeSession(familyId: String): Response<ApiEnvelope<JsonObject>> = error("unused")
        }
        val pinUnlockService = DefaultPinUnlockService(
            authApiProvider = { offlineApi },
            sessionManager = sessionManager,
            verifierStore = verifierStore,
            ioDispatcher = Dispatchers.Main.immediate,
            elapsedRealtimeMillis = { elapsedMillis },
            bootCountProvider = { 1L },
            clockMillis = { wallMillis },
        )
        val repo = RemoteAuthRepository(
            sessionManager = sessionManager,
            authApiProvider = { offlineApi },
            ioDispatcher = Dispatchers.Main.immediate,
            clockMillis = { wallMillis },
            pinUnlockService = pinUnlockService,
        )
        val viewModel = AuthViewModel(
            authRepository = repo,
            clockMillis = { wallMillis },
            tickIntervalMillis = 1_000L,
            elapsedRealtimeMillis = { elapsedMillis },
        )

        composeRule.setContent {
            DagaraTheme {
                PinScreen(
                    viewModel = viewModel,
                    userName = "Kasir",
                    onUnlockSuccess = {},
                    onBackToLogin = {},
                )
            }
        }

        // Submit wrong PIN 5 times via UI keypad
        repeat(5) {
            repeat(6) {
                composeRule.onNodeWithTag("pin-key-9").performClick()
            }
            composeRule.waitForIdle()
        }

        assertEquals(5, unlockApiCalls)
        assertTrue(viewModel.unlockState.value is UnlockState.LockedOut)
        composeRule.onNodeWithText("PIN terkunci").assertIsDisplayed()
        composeRule.onNodeWithText("00:30").assertIsDisplayed()
        composeRule.onNodeWithText("PIN terkunci hingga", substring = true).assertDoesNotExist()
        composeRule.onNodeWithTag("pin-dots-row").assertDoesNotExist()
        composeRule.onNodeWithTag("pin-key-1").assertIsNotEnabled()
        composeRule.onNodeWithTag("pin-key-backspace").assertIsNotEnabled()

        // Calling unlock while locked does not trigger API unlock
        viewModel.unlock("123456")
        composeRule.waitForIdle()
        assertEquals(5, unlockApiCalls)
        viewModel.forceClearUnlockState()
    }

    @Test
    fun `ketukan cepat setelah angka keenam diabaikan dan PIN hanya diperiksa sekali`() {
        val gate = CompletableDeferred<PinUnlockResult>()
        val vm = viewModel { RepositoryResult.Success(gate.await()) }
        tampilkan(vm)
        "1234567890".forEach { composeRule.onNodeWithTag("pin-key-$it").performTouchInput { click() } }
        composeRule.waitForIdle()
        assertEquals(listOf("123456"), pinDiperiksa)
        composeRule.onNodeWithTag("pin-verifying-message").assertExists()

        gate.complete(PinUnlockResult.Unlocked)
        composeRule.waitForIdle()
        assertEquals(listOf("123456"), pinDiperiksa)
        assertEquals(1, terbuka)
    }

    @Test
    fun `menu berisi pengguna, peran, dan dua jalan keluar yang bertanya dulu`() {
        tampilkan(viewModel { error("unused") })
        ketik("12")
        tap("pin-user-button")
        composeRule.onNodeWithTag("pin-user-menu").assertIsDisplayed()
        composeRule.onNodeWithText("Pemilik", useUnmergedTree = true).assertIsDisplayed()

        tap("pin-switch-account-option")
        composeRule.onNodeWithTag("profile-logout-dialog").assertIsDisplayed()
        assertEquals("Bertanya dulu", 0, kembaliKeMasuk)
        tap("profile-logout-cancel")
        composeRule.onNodeWithTag("profile-logout-dialog").assertDoesNotExist()
        assertEquals(0, kembaliKeMasuk)

        tap("pin-user-button")
        tap("pin-logout-option")
        tap("account-confirm-logout")
        assertEquals(1, kembaliKeMasuk)
    }

    @Test
    fun `pesanan yang belum pasti diingatkan tanpa jalan masuk ke halaman yang terkunci`() {
        tampilkan(viewModel { error("unused") }, uncertainOrders = 2)
        tap("pin-user-button")
        tap("pin-logout-option")
        composeRule.onNodeWithTag("uncertain-orders-reminder").assertExists()
        composeRule.onNodeWithTag("uncertain-orders-check").assertDoesNotExist()
    }

    @Test
    fun `tombol kembali menutup menu tetapi tidak menutup halaman PIN`() {
        tampilkan(viewModel { error("unused") })
        tap("pin-user-button")
        kembali()
        composeRule.onNodeWithTag("pin-user-menu").assertDoesNotExist()
        kembali()
        composeRule.onNodeWithTag("pin-screen-root").assertIsDisplayed()
        assertFalse(composeRule.activity.isFinishing)
        assertEquals(0, kembaliKeMasuk)
    }

    @Test
    fun `sidik jari tampil bila diizinkan dan kosong bila tidak`() {
        var ketukan = 0
        var sidikJari by mutableStateOf<(() -> Unit)?>({ ketukan++ })
        composeRule.setContent {
            DagaraTheme {
                PinScreen(viewModel { error("unused") }, "Hendra Wijaya", {}, {}, onBiometricClick = sidikJari)
            }
        }
        tap("pin-biometric-button")
        assertEquals(1, ketukan)
        sidikJari = null
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pin-biometric-button").assertDoesNotExist()
    }

    private fun kembali() {
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
    }
}

private class FakeAuthRepository(private val onUnlock: suspend (String) -> RepositoryResult<PinUnlockResult>) : AuthRepository {
    override suspend fun unlock(pin: String): RepositoryResult<PinUnlockResult> = onUnlock(pin)
    override suspend fun login(username: String, password: String): RepositoryResult<AuthenticatedSession> = error("unused")
    override suspend fun resetPinWithPassword(currentPassword: String, newPin: String): RepositoryResult<Unit> = error("unused")
    override suspend fun getProfile(): RepositoryResult<UserProfile> = error("unused")
    override suspend fun changeMyPassword(oldPassword: String, newPassword: String): RepositoryResult<Unit> = error("unused")
    override suspend fun changeMyPin(oldPin: String, newPin: String): RepositoryResult<Unit> = error("unused")
}
