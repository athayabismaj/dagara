package com.tbterminal.app.ui.users

import android.app.Application
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.tbterminal.app.data.remote.NetworkModule
import com.tbterminal.app.data.remote.v1.MembersV1Api
import com.tbterminal.app.data.remote.v1.OutletV1Api
import com.tbterminal.app.data.repository.v1.V1MemberRepository
import com.tbterminal.app.data.session.SessionManager
import com.tbterminal.app.data.session.SessionUser
import com.tbterminal.app.data.session.TokenStore
import com.tbterminal.app.ui.dashboard.owner.OwnerDetailUserRoute
import com.tbterminal.app.ui.settings.CredentialChangeDialog
import com.tbterminal.app.ui.settings.CredentialDialog
import com.tbterminal.app.ui.settings.PinVerifyOutcome
import com.tbterminal.app.ui.theme.TbterminalappTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class MemberCredentialResetAndOwnerPinContractTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun ownerDetailUserScreen_resetMemberPinAndPasswordWithoutOldCredential_andSurfaceError() {
        var submittedPin: Pair<String, String>? = null
        var submittedPassword: Pair<String, String>? = null
        val uiStateHolder = mutableStateOf(
            UserDetailUiState(
                isLoading = false,
                staff = StaffMember(
                    id = "mbr-kasir-1",
                    name = "Budi Kasir",
                    email = "budi@toko.id",
                    rawEmail = "budi@toko.id",
                    username = "budi_kasir",
                    roleId = "KASIR",
                    role = StaffRole.Kasir,
                    status = StaffStatus.Active,
                    lastLogin = "Hari ini",
                    initials = "BK",
                ),
            )
        )

        composeRule.setContent {
            TbterminalappTheme {
                val uiState = remember { uiStateHolder }.value
                OwnerDetailUserRoute(
                    uiState = uiState,
                    onBack = {},
                    onRetry = {},
                    onEditUserClick = {},
                    onChangePassword = { newPass, confirmPass ->
                        submittedPassword = newPass to confirmPass
                    },
                    onChangePin = { newPin, confirmPin ->
                        submittedPin = newPin to confirmPin
                    },
                    onClearCredentialMessages = {
                        uiStateHolder.value = uiStateHolder.value.copy(
                            credentialErrorMessage = null,
                            credentialSuccessMessage = null,
                        )
                    },
                    onDeactivateConfirm = {},
                    onClearActionError = {},
                    onDeactivatedReset = {},
                    onDashboardClick = {},
                    isOnlineOverride = true,
                )
            }
        }

        // Scroll & tap Ubah PIN transaksi on member screen
        composeRule.onNodeWithTag("detail-user-pin-btn").performScrollTo().performClick()
        composeRule.onNodeWithTag("credential-dialog").assertIsDisplayed()
        composeRule.onAllNodesWithText("Ubah PIN transaksi").onFirst().assertIsDisplayed()
        composeRule.onNodeWithText("Langkah 1 dari 2").assertIsDisplayed()
        composeRule.onNodeWithText("Buat PIN baru").assertIsDisplayed()
        composeRule.onNodeWithText("Masukkan PIN saat ini").assertDoesNotExist()
        composeRule.onNodeWithText("Kata sandi saat ini").assertDoesNotExist()
        composeRule.onNodeWithText("Masukkan password akun Anda untuk konfirmasi").assertDoesNotExist()
        composeRule.onNodeWithTag("pin-forgot-link").assertDoesNotExist()

        "258147".forEach { d -> composeRule.onNodeWithTag("pin-key-$d").performClick() }
        composeRule.onNodeWithText("Langkah 2 dari 2").assertIsDisplayed()
        composeRule.onNodeWithText("Ulangi PIN baru").assertIsDisplayed()
        "258147".forEach { d -> composeRule.onNodeWithTag("pin-key-$d").performClick() }
        assertEquals("258147" to "258147", submittedPin)

        // Close PIN sheet (simulate success message clearing it or close manually)
        composeRule.onNodeWithTag("credential-close-btn").performClick()

        // Tap Ubah kata sandi on member screen
        composeRule.onNodeWithTag("detail-user-password-btn").performScrollTo().performClick()
        composeRule.onNodeWithTag("credential-dialog").assertIsDisplayed()
        composeRule.onAllNodesWithText("Ubah kata sandi").onFirst().assertIsDisplayed()
        composeRule.onNodeWithTag("credential-current").assertDoesNotExist()
        composeRule.onNodeWithText("Kata sandi saat ini").assertDoesNotExist()
        composeRule.onNodeWithTag("password-forgot-link").assertDoesNotExist()

        // Even if server returns message containing "salah", member password reset shows it cleanly
        uiStateHolder.value = uiStateHolder.value.copy(
            credentialErrorMessage = "Format kata sandi salah atau terlalu lemah."
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Format kata sandi salah atau terlalu lemah.").assertIsDisplayed()

        uiStateHolder.value = uiStateHolder.value.copy(credentialErrorMessage = null)
        composeRule.onNodeWithTag("credential-new").performTextReplacement("kasirBaru2026")
        composeRule.onNodeWithTag("credential-confirmation").performTextReplacement("kasirBaru2026")
        composeRule.onNodeWithTag("credential-save").assertIsEnabled().performClick()
        assertEquals("kasirBaru2026" to "kasirBaru2026", submittedPassword)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun selfOwnerPinChangeAndResetViaPassword_followV1YamlContractLabels() {
        var submittedSelfPinChange: Triple<String, String, String>? = null
        var submittedResetWithPwd: Triple<String, String, String>? = null

        composeRule.setContent {
            TbterminalappTheme {
                CredentialChangeDialog(
                    type = CredentialDialog.PIN,
                    isSaving = false,
                    errorMessage = null,
                    onInputChanged = {},
                    onDismiss = {},
                    onVerifyCurrentPin = { _, onResult -> onResult(PinVerifyOutcome.Verified) },
                    onSubmit = { oldPin, newPin, confirmPin ->
                        submittedSelfPinChange = Triple(oldPin, newPin, confirmPin)
                    },
                    onResetPinWithPassword = { pwd, newPin, confirmPin, _ ->
                        submittedResetWithPwd = Triple(pwd, newPin, confirmPin)
                    },
                )
            }
        }

        // PUT /api/v1/auth/me/pin: asks oldPin only, NOT account password
        composeRule.onNodeWithText("Masukkan PIN saat ini").assertIsDisplayed()
        composeRule.onNodeWithText("Masukkan password akun Anda untuk konfirmasi").assertDoesNotExist()

        // Tap Lupa PIN? -> opens POST /api/v1/auth/me/pin/reset sheet with required password label
        composeRule.onNodeWithTag("pin-forgot-link").performClick()
        composeRule.onNodeWithTag("reset-pin-dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Masukkan password akun Anda untuk konfirmasi").assertIsDisplayed()

        composeRule.onNodeWithTag("reset-pin-password").performTextReplacement("OwnerPass#1")
        composeRule.onNodeWithTag("reset-pin-new").performTextReplacement("258147")
        composeRule.onNodeWithTag("reset-pin-confirm").performTextReplacement("258147")
        composeRule.onNodeWithTag("reset-pin-save").performClick()

        assertEquals(Triple("OwnerPass#1", "258147", "258147"), submittedResetWithPwd)
    }

    @Test
    fun ownerResetMemberPinAndPassword_hitV1ResetEndpointsWithoutOldCredential() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        val server = MockWebServer()
        try {
            runBlocking {
                server.enqueue(
                    MockResponse().setResponseCode(200).setBody(
                        """{"data":{"id":"mbr-kasir-1","userId":"usr-kasir-1","name":"Budi Kasir","username":"budi_kasir","role":"KASIR","status":"ACTIVE","userActive":true,"createdAt":"2026-01-01T00:00:00Z","updatedAt":"2026-01-01T00:00:00Z"},"meta":null}"""
                    )
                )
                server.enqueue(
                    MockResponse().setResponseCode(200).setBody("""{"data":[],"meta":null}""")
                )
                server.enqueue(
                    MockResponse().setResponseCode(200).setBody("""{"data":{"reset":true},"meta":null}""")
                )
                server.enqueue(
                    MockResponse().setResponseCode(200).setBody("""{"data":{"reset":true},"meta":null}""")
                )
                server.start()
                val retrofit = Retrofit.Builder()
                    .baseUrl(server.url("/"))
                    .client(OkHttpClient())
                    .addConverterFactory(NetworkModule.NETWORK_JSON.asConverterFactory("application/json".toMediaType()))
                    .build()
                val membersApi = retrofit.create(MembersV1Api::class.java)
                val outletApi = retrofit.create(OutletV1Api::class.java)
                val tokenStore = object : TokenStore {
                    private var access: String? = "acc-owner"
                    private var refresh: String? = "ref-owner"
                    private var user: SessionUser? = SessionUser("Owner", "OWNER", true, userId = "usr-owner-1", membershipId = "mbr-owner-1")
                    override fun readAccessToken(): String? = access
                    override fun readRefreshToken(): String? = refresh
                    override fun saveAccessToken(token: String) { access = token }
                    override fun saveTokens(accessToken: String, refreshToken: String) { access = accessToken; refresh = refreshToken }
                    override fun readSessionUser(): SessionUser? = user
                    override fun saveSessionUser(user: SessionUser) { this.user = user }
                    override fun clearAccessToken() { access = null; refresh = null; user = null }
                }
                val repo = V1MemberRepository({ membersApi }, { outletApi }, SessionManager(tokenStore), Dispatchers.IO)
                val vm = UserDetailViewModel(repo, "mbr-kasir-1")

                withTimeout(5_000L) {
                    while (vm.uiState.value.staff == null) delay(10)
                }
                // Take GET /members/{id} + sessions requests
                val detailReq = server.takeRequest()
                assertEquals("/api/v1/members/mbr-kasir-1", detailReq.path)
                server.takeRequest()

                vm.changePin("258147", "258147")
                withTimeout(5_000L) {
                    while (vm.uiState.value.credentialSuccessMessage == null && vm.uiState.value.credentialErrorMessage == null) delay(10)
                }
                val pinReq = server.takeRequest()
                assertEquals("POST", pinReq.method)
                assertEquals("/api/v1/members/mbr-kasir-1/reset-pin", pinReq.path)
                assertEquals("""{"newPin":"258147"}""", pinReq.body.readUtf8())
                assertEquals("PIN transaksi berhasil diperbarui", vm.uiState.value.credentialSuccessMessage)

                vm.clearCredentialMessages()
                vm.changePassword("KasirBaru#1", "KasirBaru#1")
                withTimeout(5_000L) {
                    while (vm.uiState.value.credentialSuccessMessage == null && vm.uiState.value.credentialErrorMessage == null) delay(10)
                }
                val pwdReq = server.takeRequest()
                assertEquals("POST", pwdReq.method)
                assertEquals("/api/v1/members/mbr-kasir-1/reset-password", pwdReq.path)
                assertEquals("""{"newPassword":"KasirBaru#1"}""", pwdReq.body.readUtf8())
                assertEquals("Kata sandi berhasil diperbarui", vm.uiState.value.credentialSuccessMessage)
            }
        } finally {
            server.shutdown()
            Dispatchers.resetMain()
        }
    }
}
