package id.dagara.app.ui.kasir.kunci

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import id.dagara.app.data.auth.DefaultPinUnlockService
import id.dagara.app.data.auth.InMemoryOfflinePinVerifierStore
import id.dagara.app.data.auth.OfflinePinLockoutRecord
import id.dagara.app.data.auth.PinUnlockService
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.dto.UnlockDataDto
import id.dagara.app.data.remote.dto.UnlockRequestDto
import id.dagara.app.data.remote.v1.AuthApi
import id.dagara.app.data.session.SessionManager
import id.dagara.app.data.session.TokenStore
import id.dagara.app.ui.auth.LocalQuickPinLockClockConfig
import id.dagara.app.ui.auth.QuickPinLockClockConfig
import id.dagara.app.ui.kasir.shell.KasirMenu
import id.dagara.app.ui.kasir.shell.KasirShell
import id.dagara.app.ui.kasir.shell.rememberKasirDrawerState
import id.dagara.app.ui.theme.DagaraTheme
import java.net.ConnectException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w1280dp-h800dp-mdpi")
class KasirLockHostTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private var uangFisik by mutableStateOf("")
    private var keluar = 0
    private var lupaPin = 0
    private var kasir by mutableStateOf("kasir-shell-test")
    private var sedangGantiPin by mutableStateOf(false)

    /** Susunannya sama dengan aplikasi: halaman tetap ada, layar kunci tampil di atasnya selama sesi terkunci. */
    private fun tampilkan(harness: PinTestHarness, layanan: PinUnlockService? = harness.service, halaman: @Composable () -> Unit) =
        composeRule.setContent {
            val terkunci by harness.sessionManager.pinUnlockRequiredFlow.collectAsState()
            CompositionLocalProvider(
                LocalQuickPinLockClockConfig provides harness.clockConfig,
                LocalKasirLock provides { harness.sessionManager.lockForResume() },
                LocalKasirTerkunci provides terkunci,
            ) {
                DagaraTheme {
                    Box {
                        halaman()
                        if (terkunci && !sedangGantiPin) KasirLockHost("Budi Santoso", kasir, layanan, onForgotPin = { lupaPin++ }, onLogout = { keluar++ })
                    }
                }
            }
        }

    @Composable
    private fun HalamanKasir() {
        KasirShell(userName = "Budi Santoso", role = "KASIR", activeMenu = KasirMenu.KAS_SHIFT, onLogout = {}, drawer = rememberKasirDrawerState(initialOpen = true)) {
            var ketikan by remember { mutableStateOf("") }
            uangFisik = ketikan
            BasicTextField(ketikan, { ketikan = it }, Modifier.testTag("uang-fisik"))
        }
    }

    @Test
    fun `salah PIN ditolak dan dibatasi, PIN benar mengembalikan isian yang tadi diketik`() = alurKunci()

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun `sama di HP`() = alurKunci()

    private fun alurKunci() {
        val harness = createPinHarness()
        tampilkan(harness) { HalamanKasir() }
        composeRule.onNodeWithTag("uang-fisik").performTextInput("150000")
        kunci()

        ketik("123456")
        composeRule.onNodeWithText("PIN salah", substring = true).assertIsDisplayed()

        harness.isOnline = false
        repeat(5) { ketik("000000") }
        composeRule.onNodeWithText("00:30", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("pin-key-1").assertIsNotEnabled()
        ketik("654321")
        composeRule.onNodeWithTag("kunci-layar").assertIsDisplayed()

        harness.elapsedMillis += 30_001L
        testDispatcher.scheduler.advanceTimeBy(1_100L)
        testDispatcher.scheduler.runCurrent()
        composeRule.waitForIdle()
        ketik("654321")
        composeRule.onNodeWithTag("kunci-layar").assertDoesNotExist()
        assertFalse(harness.sessionManager.requiresPinUnlock())
        assertEquals("150000", uangFisik)
    }

    @Test
    fun `halaman yang dipakai bersama pemilik juga bisa dikunci`() {
        val harness = createPinHarness()
        tampilkan(harness) {
            KasirShell(userName = "Budi Santoso", role = "kasir", activeMenu = KasirMenu.LAPORAN, onLogout = {}) {
                Box(modifier = Modifier.fillMaxSize())
            }
        }
        kunci()
        ketik("654321")
        composeRule.onNodeWithTag("kunci-layar").assertDoesNotExist()
    }

    @Test
    fun `tanpa layanan PIN tetap terkunci`() {
        val harness = createPinHarness()
        tampilkan(harness, layanan = null) { HalamanKasir() }
        kunci()
        ketik("654321")
        composeRule.onNodeWithText("PIN belum bisa diperiksa. Tutup aplikasi, lalu buka lagi.").assertIsDisplayed()
        assertTrue(harness.sessionManager.requiresPinUnlock())
    }

    @Test
    fun `selalu ada jalan keluar, juga saat PIN sedang ditahan`() {
        val harness = createPinHarness()
        harness.isOnline = false
        tampilkan(harness) { HalamanKasir() }
        kunci()
        repeat(5) { ketik("000000") }
        tap("pin-forgot-link")
        assertEquals(1, lupaPin)
        listOf("pin-switch-account-option", "pin-logout-option").forEachIndexed { urutan, pilihan ->
            tap("pin-user-button")
            tap(pilihan)
            assertEquals("Bertanya dulu", urutan, keluar)
            tap("account-confirm-logout")
            assertEquals(urutan + 1, keluar)
        }
    }

    @Test
    fun `PIN yang sudah diganti langsung bisa dipakai walau tadi terkunci`() {
        val harness = createPinHarness()
        harness.isOnline = false
        tampilkan(harness) { HalamanKasir() }
        kunci()
        repeat(5) { ketik("000000") }
        composeRule.onNodeWithTag("pin-key-1").assertIsNotEnabled()

        sedangGantiPin = true
        composeRule.waitForIdle()
        sedangGantiPin = false
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pin-key-1").assertIsNotEnabled()

        sedangGantiPin = true
        composeRule.waitForIdle()
        runBlocking { harness.service.recordOnlineVerifiedPin("112233") }
        sedangGantiPin = false
        composeRule.waitForIdle()
        ketik("112233")
        composeRule.onNodeWithTag("kunci-layar").assertDoesNotExist()
    }

    @Test
    fun `gagal koneksi tanpa PIN offline bukan PIN salah, dan pesan salah kasir sama dengan pemilik`() {
        val harness = PinTestHarness(testDispatcher)
        tampilkan(harness) { HalamanKasir() }
        kunci()
        ketik("000000")
        composeRule.onNodeWithText("PIN salah.").assertIsDisplayed()
        harness.isOnline = false
        repeat(6) { ketik("000000") }
        composeRule.onNodeWithText("PIN salah", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText(DefaultPinUnlockService.OFFLINE_VERIFIER_REQUIRED_MESSAGE).assertIsDisplayed()
        composeRule.onNodeWithTag("pin-key-1").assertIsEnabled()
        assertTrue(harness.sessionManager.requiresPinUnlock())
    }

    @Test
    fun `kasir berikutnya memakai hitungan kuncinya sendiri dari penyimpanan`() {
        val harness = createPinHarness()
        harness.isOnline = false
        tampilkan(harness) { HalamanKasir() }
        kunci()
        repeat(5) { ketik("000000") }
        composeRule.onNodeWithTag("pin-key-1").assertIsNotEnabled()

        harness.masukSebagai("kasir-dua", detikTerkunci = null)
        kasir = "kasir-dua"
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pin-key-1").assertIsEnabled()

        harness.masukSebagai("kasir-tiga", detikTerkunci = 45L)
        kasir = "kasir-tiga"
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pin-key-1").assertIsNotEnabled()
        composeRule.onNodeWithText("00:45", substring = true).assertIsDisplayed()
    }

    private fun kunci() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("kasir-sidebar-KUNCI_LAYAR").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("kunci-layar").assertIsDisplayed()
    }

    private fun tap(tag: String) {
        composeRule.onNodeWithTag(tag).performClick()
        composeRule.waitForIdle()
    }

    private fun ketik(pin: String) {
        pin.forEach { composeRule.onNodeWithTag("pin-key-$it").performClick() }
        composeRule.waitForIdle()
    }

    private fun createPinHarness(): PinTestHarness {
        val harness = PinTestHarness(testDispatcher)
        runBlocking {
            harness.service.recordOnlineVerifiedPin("654321")
        }
        return harness
    }

    private class PinTestHarness(
        dispatcher: kotlinx.coroutines.CoroutineDispatcher,
    ) {
        var wallMillis = 1_800_000_000_000L
        var elapsedMillis = 20_000L
        var isOnline = true

        val sessionManager = SessionManager(FakeShellTokenStore(kasir("kasir-shell-test")))

        private fun kasir(userId: String) =
            SessionUser(name = "Kasir", role = "KASIR", isActive = true, joinedAt = "2026-01-01", lastLoginAt = null, userId = userId)

        fun masukSebagai(userId: String, detikTerkunci: Long?) {
            sessionManager.updateSessionUser(kasir(userId))
            if (detikTerkunci == null) return
            val durasi = detikTerkunci * 1_000L
            verifierStore.saveLockout(
                OfflinePinLockoutRecord(
                    userId = userId,
                    failedAttempts = 5,
                    lockedUntilEpochMillis = wallMillis + durasi,
                    lockedUntilElapsedMillis = elapsedMillis + durasi,
                    lockDurationMillis = durasi,
                    lockBootCount = 1L,
                ),
            )
        }

        private val verifierStore = InMemoryOfflinePinVerifierStore(pbkdf2Iterations = 100)
        private val api = object : AuthApi {
            override suspend fun ownerLogin(request: id.dagara.app.data.remote.dto.OwnerLoginRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.AuthDataDto>> = error("unused")
            override suspend fun cashierLogin(request: id.dagara.app.data.remote.dto.CashierLoginRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.AuthDataDto>> = error("unused")
            override suspend fun getOwnerTenants(): Response<ApiEnvelope<JsonElement>> = error("unused")
            override suspend fun switchTenant(request: id.dagara.app.data.remote.dto.SwitchTenantRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.AuthDataDto>> = error("unused")
            override suspend fun logout(request: id.dagara.app.data.remote.dto.LogoutRequestDto): Response<ApiEnvelope<JsonObject>> = error("unused")
            override suspend fun logoutAll(): Response<ApiEnvelope<JsonObject>> = error("unused")
            override suspend fun getMe(): Response<ApiEnvelope<id.dagara.app.data.remote.dto.MeDataDto>> = error("unused")
            override suspend fun unlock(request: UnlockRequestDto): Response<ApiEnvelope<UnlockDataDto>> {
                if (!isOnline) throw ConnectException("offline")
                return if (request.pin == "654321") {
                    Response.success(ApiEnvelope(data = UnlockDataDto(valid = true, attemptsLeft = 5)))
                } else {
                    val body = """{"error":{"code":"INVALID_PIN","message":"PIN salah","details":{"attemptsLeft":4}}}"""
                        .toResponseBody("application/json".toMediaType())
                    Response.error(422, body)
                }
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

        val service: PinUnlockService = DefaultPinUnlockService(
            authApiProvider = { api },
            sessionManager = sessionManager,
            verifierStore = verifierStore,
            ioDispatcher = dispatcher,
            elapsedRealtimeMillis = { elapsedMillis },
            bootCountProvider = { 1L },
            clockMillis = { wallMillis },
        )

        val clockConfig: QuickPinLockClockConfig = QuickPinLockClockConfig(
            clockMillis = { wallMillis },
            elapsedRealtimeMillis = { elapsedMillis },
            lockoutTickIntervalMillis = 1_000L,
        )
    }
}

private class FakeShellTokenStore(
    private var user: SessionUser?,
) : TokenStore {
    private var access: String? = "access-token"
    private var refresh: String? = "refresh-token"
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
