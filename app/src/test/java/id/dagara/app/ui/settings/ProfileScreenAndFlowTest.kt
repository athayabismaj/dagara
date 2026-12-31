package id.dagara.app.ui.settings

import android.app.Application
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.model.AuthenticatedSession
import id.dagara.app.data.model.UserProfile
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.repository.AuthRepository
import id.dagara.app.data.repository.ForgotPinChallenge
import id.dagara.app.data.repository.PinUnlockResult
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.auth.ASK_OWNER_NOTIF
import id.dagara.app.ui.auth.AuthViewModel
import id.dagara.app.ui.auth.ForgotPasswordContent
import id.dagara.app.ui.auth.ForgotPasswordStep
import id.dagara.app.ui.auth.ForgotPasswordUiState
import id.dagara.app.ui.auth.ForgotPinContent
import id.dagara.app.ui.auth.ForgotPinStep
import id.dagara.app.ui.auth.ForgotPinUiState
import id.dagara.app.ui.auth.ForgotPinValidatorAndErrorMapper
import id.dagara.app.ui.auth.ForgotPinViewModel
import id.dagara.app.ui.components.notifications.LocalNotifCenter
import id.dagara.app.ui.components.notifications.NotifCenter
import id.dagara.app.ui.components.notifications.PIN_SAVED
import id.dagara.app.ui.theme.DagaraTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class ProfileScreenAndFlowTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val testDispatcher = StandardTestDispatcher()
    private val center = NotifCenter(CoroutineScope(Dispatchers.Unconfined))

    private fun setContentWithNotif(content: @Composable () -> Unit) =
        composeRule.setContent { CompositionLocalProvider(LocalNotifCenter provides center, content = content) }

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun ownerDetailTabletShowsSidebarTwoColumnsAndEditAction() {
        var editClicked = false
        setContentWithNotif {
            DagaraTheme {
                ProfileScreen(
                    model = ProfileScreenUiModel(
                        userName = "Hendra Wijaya",
                        role = "OWNER",
                        email = "hendra@usaha.id",
                        userId = "OWN-540",
                        storeName = "Toko Barokah Jaya",
                    ),
                    onBack = {},
                    onEditProfileClick = { editClicked = true },
                    onCopyUserId = {},
                    onChangePasswordClick = {},
                    onChangePinClick = {},
                    onLogoutClick = {},
                )
            }
        }

        composeRule.onNodeWithTag("owner-sidebar-full").assertIsDisplayed()
        composeRule.onNodeWithText("Profil").assertIsDisplayed()
        composeRule.onAllNodesWithText("Hendra Wijaya").onFirst().assertIsDisplayed()
        composeRule.onNodeWithText("hendra@usaha.id").assertIsDisplayed()
        composeRule.onNodeWithTag("profile-edit-label", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("OWN-540").assertIsDisplayed()
        composeRule.onNodeWithTag("profile-role-value").assertIsDisplayed()
        composeRule.onNodeWithText("Pemilik").assertIsDisplayed()
        composeRule.onAllNodesWithText("Toko Barokah Jaya").onFirst().assertIsDisplayed()
        composeRule.onNodeWithText("Ubah kata sandi").assertIsDisplayed()
        composeRule.onNodeWithText("Dipakai saat masuk dengan email").assertIsDisplayed()
        composeRule.onNodeWithText("Ubah PIN").assertIsDisplayed()
        composeRule.onNodeWithText("6 angka untuk buka kunci dan persetujuan pemilik").assertIsDisplayed()
        composeRule.onNodeWithTag("profile-menu-password").assertIsDisplayed()
        composeRule.onNodeWithTag("profile-menu-pin").assertIsDisplayed()
        composeRule.onNodeWithTag("profile-logout-btn").assertIsDisplayed()

        composeRule.onNodeWithTag("profile-identity-card").performClick()
        assertTrue(editClicked)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun cashierDetailShowsUsernameNoEditCopyIdAndLogoutWarningConfirm() {
        val repo = ConfigurableTestProfileAuthRepository(
            profile = UserProfile(
                id = "KSR-213",
                username = "sari",
                name = "Sari Lestari",
                role = "KASIR",
                email = null,
                isActive = true,
                joinedAt = "2026-01-01",
                lastLoginAt = null,
            )
        )
        val vm = ProfileViewModel(repo)
        var loggedOut = false

        setContentWithNotif {
            DagaraTheme {
                ProfileRoute(
                    fallbackName = "Sari Lestari",
                    fallbackRole = "KASIR",
                    profileViewModel = vm,
                    onBack = {},
                    onEditProfileClick = null,
                    onLogout = { loggedOut = true },
                    isOnlineOverride = true,
                )
            }
        }
        testDispatcher.scheduler.advanceUntilIdle()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Sari Lestari").assertIsDisplayed()
        composeRule.onNodeWithText("@sari").assertIsDisplayed()
        composeRule.onNodeWithTag("profile-edit-label").assertDoesNotExist()
        composeRule.onNodeWithTag("profile-cashier-edit-hint").assertIsDisplayed()
        composeRule.onNodeWithText("Kasir").assertIsDisplayed()
        composeRule.onNodeWithText("Dipakai saat masuk dengan nama pengguna").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("6 angka untuk buka kunci aplikasi").performScrollTo().assertIsDisplayed()

        // Salin ID pengguna -> masuk clipboard + tampilkan toast
        composeRule.onNodeWithTag("profile-copy-id-btn").performClick()
        composeRule.waitForIdle()
        val clipboard = ApplicationProvider.getApplicationContext<Context>()
            .getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        assertEquals("KSR-213", clipboard.primaryClip?.getItemAt(0)?.text?.toString())

        // Keluar dengan konfirmasi
        composeRule.onNodeWithTag("profile-logout-btn").performScrollTo().performClick()
        composeRule.onNodeWithTag("profile-logout-dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Keluar dari akun?").assertIsDisplayed()
        composeRule.onNodeWithTag("account-confirm-logout").performClick()
        assertTrue(loggedOut)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun logoutConfirmDialogDisplaysActiveShiftAndUnsentDataWarnings() {
        setContentWithNotif {
            DagaraTheme {
                ProfileLogoutConfirmDialog(
                    isBusy = false,
                    onDismiss = {},
                    onConfirm = {},
                    colors = id.dagara.app.ui.theme.rememberDagaraColors(),
                    hasActiveShift = true,
                    unsyncedDataCount = 3,
                )
            }
        }

        composeRule.onNodeWithTag("profile-logout-dialog").assertIsDisplayed()
        composeRule.onNodeWithText("• Shift kasir saat ini masih aktif. Tutup shift lebih dulu bila sudah selesai.").assertIsDisplayed()
        composeRule.onNodeWithText("• Ada 3 data belum terkirim. Data tetap tersimpan aman di perangkat ini.").assertIsDisplayed()
        composeRule.onNodeWithText("Tetap keluar").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun offlineBlocksOpeningPasswordAndPinSheetsWithMessage() {
        val repo = ConfigurableTestProfileAuthRepository()
        val vm = ProfileViewModel(repo)

        setContentWithNotif {
            DagaraTheme {
                ProfileRoute(
                    fallbackName = "Hendra Wijaya",
                    fallbackRole = "OWNER",
                    profileViewModel = vm,
                    onBack = {},
                    onEditProfileClick = {},
                    onLogout = {},
                    isOnlineOverride = false,
                )
            }
        }
        testDispatcher.scheduler.advanceUntilIdle()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("profile-menu-password").performClick()
        composeRule.onNodeWithTag("credential-dialog").assertDoesNotExist()
        assertEquals(NEEDS_INTERNET, center.current.value?.notif)

        composeRule.onNodeWithTag("profile-menu-pin").performClick()
        composeRule.onNodeWithTag("credential-dialog").assertDoesNotExist()
        assertEquals(NEEDS_INTERNET, center.current.value?.notif)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun editProfileOwnerUpdatesNameChecksDiscardAndReadOnlyEmail() {
        val repo = ConfigurableTestProfileAuthRepository()
        val vm = ProfileViewModel(repo)
        var backCalled = false
        var savedCalled = false

        setContentWithNotif {
            DagaraTheme {
                EditProfileRoute(
                    fallbackName = "Hendra Wijaya",
                    fallbackRole = "OWNER",
                    fallbackEmail = "hendra@usaha.id",
                    profileViewModel = vm,
                    onBack = { backCalled = true },
                    onSaved = { savedCalled = true },
                    onLogout = {},
                    isOnlineOverride = true,
                )
            }
        }
        testDispatcher.scheduler.advanceUntilIdle()
        composeRule.waitForIdle()

        // Kamera tidak ada & email read-only
        composeRule.onNodeWithText("Perubahan email belum tersedia.").assertIsDisplayed()
        composeRule.onNodeWithTag("edit-profile-save").assertIsNotEnabled()

        // Ubah nama lalu batal -> dialog Buang perubahan?
        composeRule.onNodeWithTag("edit-profile-name").performTextReplacement("Hendra W.")
        composeRule.onNodeWithTag("edit-profile-save").assertIsEnabled()
        composeRule.onNodeWithTag("edit-profile-cancel").performScrollTo().performClick()
        composeRule.onNodeWithTag("edit-profile-discard-dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Buang perubahan?").assertIsDisplayed()

        // Lanjut ubah lalu simpan
        composeRule.onNodeWithTag("edit-profile-discard-cancel").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("edit-profile-discard-dialog").assertDoesNotExist()

        composeRule.onNodeWithTag("edit-profile-save").performScrollTo().assertIsEnabled().performClick()
        composeRule.waitForIdle()
        testDispatcher.scheduler.advanceUntilIdle()
        composeRule.waitForIdle()

        assertEquals(listOf("Hendra W."), repo.updatedNames)
        assertTrue(savedCalled)
        assertFalse(backCalled)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun changePasswordValidatesRulesServerWrongAndValidationErrorSeparately() {
        val repo = ConfigurableTestProfileAuthRepository().apply {
            passwordResults += RepositoryResult.Error(
                code = "INVALID_PASSWORD",
                message = "Kata sandi salah",
            )
            passwordResults += RepositoryResult.Error(
                code = "VALIDATION_ERROR",
                message = "Kata sandi ditolak kebijakan server",
            )
            passwordResults += RepositoryResult.Success(Unit)
        }
        val vm = ProfileViewModel(repo)

        setContentWithNotif {
            DagaraTheme {
                ProfileRoute(
                    fallbackName = "Hendra Wijaya",
                    fallbackRole = "OWNER",
                    profileViewModel = vm,
                    onBack = {},
                    onEditProfileClick = {},
                    onLogout = {},
                    isOnlineOverride = true,
                )
            }
        }
        testDispatcher.scheduler.advanceUntilIdle()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("profile-menu-password").performClick()
        composeRule.onNodeWithTag("credential-dialog").assertIsDisplayed()

        // Syarat klien: harus ada huruf dan angka
        composeRule.onNodeWithTag("credential-current").performTextReplacement("dagara123")
        composeRule.onNodeWithTag("credential-new").performTextReplacement("abcdefghij")
        composeRule.onNodeWithTag("credential-confirmation").performTextReplacement("abcdefghij")
        composeRule.onNodeWithText("Setelah diganti, HP lain harus masuk lagi.").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("credential-save").performScrollTo().performClick()
        assertEquals(0, repo.changePasswordCalls.size)

        // Tidak sama
        composeRule.onNodeWithTag("credential-new").performTextReplacement("tokobaru2026")
        composeRule.onNodeWithTag("credential-confirmation").performTextReplacement("tokobaru2025")
        composeRule.onNodeWithTag("credential-save").performScrollTo().performClick()
        composeRule.onNodeWithText("Kata sandi tidak sama.").assertIsDisplayed()
        assertEquals(0, repo.changePasswordCalls.size)

        // Salah dari server (INVALID_PASSWORD -> kolom 1 "Kata sandi salah.")
        composeRule.onNodeWithTag("credential-confirmation").performTextReplacement("tokobaru2026")
        composeRule.onNodeWithTag("credential-save").performScrollTo().performClick()
        testDispatcher.scheduler.advanceUntilIdle()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("credential-current-error").assertIsDisplayed()
        composeRule.onNodeWithText("Kata sandi salah.").assertIsDisplayed()

        // VALIDATION_ERROR -> pesan umum, bukan "Kata sandi salah."
        composeRule.onNodeWithTag("credential-current").performTextReplacement("dagara123")
        composeRule.onNodeWithTag("credential-save").performScrollTo().performClick()
        testDispatcher.scheduler.advanceUntilIdle()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("password-general-error").assertIsDisplayed()
        composeRule.onNodeWithText("Kata sandi ditolak kebijakan server").assertIsDisplayed()

        // Sukses -> tutup lembar + notif "Kata sandi diganti"
        composeRule.onNodeWithTag("credential-save").performScrollTo().performClick()
        testDispatcher.scheduler.advanceUntilIdle()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("credential-dialog").assertDoesNotExist()
        assertEquals(PASSWORD_CHANGED, center.current.value?.notif)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun forgotPasswordLinkCashierToastAndOwnerNavigate() {
        val cashierRepo = ConfigurableTestProfileAuthRepository(
            profile = UserProfile("u2", "sari", "Sari", "KASIR", null, true, "2026-01-01", null)
        )
        val cashierVm = ProfileViewModel(cashierRepo)
        var forgotOwnerCalled = false

        setContentWithNotif {
            DagaraTheme {
                ProfileRoute(
                    fallbackName = "Sari",
                    fallbackRole = "KASIR",
                    profileViewModel = cashierVm,
                    onBack = {},
                    onEditProfileClick = null,
                    onLogout = {},
                    onNavigateToForgotPassword = { forgotOwnerCalled = true },
                    isOnlineOverride = true,
                )
            }
        }
        testDispatcher.scheduler.advanceUntilIdle()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("profile-menu-password").performClick()
        composeRule.onNodeWithTag("password-forgot-link").performClick()
        assertEquals(ASK_OWNER_NOTIF, center.current.value?.notif)
        assertFalse(forgotOwnerCalled)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun forgotPasswordLinkOwnerNavigatesToForgotFlow() {
        val ownerRepo = ConfigurableTestProfileAuthRepository()
        val ownerVm = ProfileViewModel(ownerRepo)
        var forgotEmailArg: String? = null

        setContentWithNotif {
            DagaraTheme {
                ProfileRoute(
                    fallbackName = "Hendra Wijaya",
                    fallbackRole = "OWNER",
                    profileViewModel = ownerVm,
                    onBack = {},
                    onEditProfileClick = {},
                    onLogout = {},
                    onNavigateToForgotPassword = { email -> forgotEmailArg = email.orEmpty() },
                    isOnlineOverride = true,
                )
            }
        }
        testDispatcher.scheduler.advanceUntilIdle()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("profile-menu-password").performClick()
        composeRule.onNodeWithTag("password-forgot-link").performClick()
        assertEquals("hendra@usaha.id", forgotEmailArg)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun editProfileOfflineSaveShowsInternetRequiredMessage() {
        val repo = ConfigurableTestProfileAuthRepository()
        val vm = ProfileViewModel(repo)

        setContentWithNotif {
            DagaraTheme {
                EditProfileRoute(
                    fallbackName = "Hendra Wijaya",
                    fallbackRole = "OWNER",
                    fallbackEmail = "hendra@usaha.id",
                    profileViewModel = vm,
                    onBack = {},
                    onSaved = {},
                    onLogout = {},
                    isOnlineOverride = false,
                )
            }
        }
        testDispatcher.scheduler.advanceUntilIdle()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("edit-profile-name").performTextReplacement("Hendra W.")
        composeRule.onNodeWithTag("edit-profile-save").performScrollTo().performClick()
        assertEquals(NEEDS_INTERNET, center.current.value?.notif)
        assertEquals(emptyList<String>(), repo.updatedNames)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun changePinThreeStepFlowHandlesWeakSameMismatchServerRejectAndLockout() {
        val repo = ConfigurableTestProfileAuthRepository().apply {
            localVerifyResults += RepositoryResult.Success(
                PinUnlockResult.Failed(message = "PIN salah", attemptsLeft = 2, isLocked = false)
            )
            localVerifyResults += RepositoryResult.Success(PinUnlockResult.Unlocked)
            changePinResults += RepositoryResult.Error(
                code = ApiErrorCodes.INVALID_PIN,
                message = "PIN salah",
            )
            localVerifyResults += RepositoryResult.Success(PinUnlockResult.Unlocked)
            changePinResults += RepositoryResult.Success(Unit)
        }
        val vm = ProfileViewModel(repo)
        var pinLockedCalled = false

        setContentWithNotif {
            DagaraTheme {
                ProfileRoute(
                    fallbackName = "Hendra Wijaya",
                    fallbackRole = "OWNER",
                    profileViewModel = vm,
                    onBack = {},
                    onEditProfileClick = {},
                    onLogout = {},
                    onPinLocked = { pinLockedCalled = true },
                    isOnlineOverride = true,
                )
            }
        }
        testDispatcher.scheduler.advanceUntilIdle()
        composeRule.waitForIdle()

        fun tapPin(digits: String) {
            digits.forEach { d ->
                composeRule.onNodeWithTag("pin-key-$d").performClick()
            }
        }

        composeRule.onNodeWithTag("profile-menu-pin").performClick()
        composeRule.onNodeWithText("Masukkan PIN saat ini").assertIsDisplayed()

        // Langkah 1 salah lokal
        tapPin("999999")
        testDispatcher.scheduler.advanceUntilIdle()
        composeRule.onNodeWithText("PIN salah. Sisa 2 percobaan.").assertIsDisplayed()
        composeRule.mainClock.advanceTimeBy(700L)
        composeRule.waitForIdle()

        // Langkah 1 benar lokal -> Langkah 2
        tapPin("135790")
        testDispatcher.scheduler.advanceUntilIdle()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Buat PIN baru").assertIsDisplayed()

        // Langkah 2 PIN lemah
        tapPin("111111")
        composeRule.onNodeWithText("PIN terlalu mudah ditebak. Pilih yang lain.").assertIsDisplayed()
        composeRule.mainClock.advanceTimeBy(700L)
        composeRule.waitForIdle()

        // Langkah 2 sama dengan PIN saat ini
        tapPin("135790")
        composeRule.onNodeWithText("PIN baru harus beda dari PIN saat ini.").assertIsDisplayed()
        composeRule.mainClock.advanceTimeBy(700L)
        composeRule.waitForIdle()

        // Langkah 2 valid -> Langkah 3
        tapPin("246810")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Ulangi PIN baru").assertIsDisplayed()

        // Langkah 3 tidak sama
        tapPin("246811")
        composeRule.onNodeWithText("PIN tidak sama. Coba lagi.").assertIsDisplayed()
        composeRule.mainClock.advanceTimeBy(700L)
        composeRule.waitForIdle()

        // Langkah 3 cocok -> server tolak INVALID_PIN -> kembali ke langkah 1
        tapPin("246810")
        testDispatcher.scheduler.advanceUntilIdle()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Masukkan PIN saat ini").assertIsDisplayed()
        composeRule.onNodeWithText("PIN salah.").assertIsDisplayed()
        composeRule.mainClock.advanceTimeBy(700L)
        composeRule.waitForIdle()

        // Ulangi hingga sukses
        tapPin("135790")
        testDispatcher.scheduler.advanceUntilIdle()
        composeRule.waitForIdle()
        tapPin("246810")
        composeRule.waitForIdle()
        tapPin("246810")
        testDispatcher.scheduler.advanceUntilIdle()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("credential-dialog").assertDoesNotExist()
        assertEquals(PIN_SAVED, center.current.value?.notif)
        assertFalse(pinLockedCalled)
        assertEquals(2, repo.changePinCalls.size)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun changePinStep1LockoutClosesSheetAndTriggersPinLockedScreen() {
        val repo = ConfigurableTestProfileAuthRepository().apply {
            localVerifyResults += RepositoryResult.Success(
                PinUnlockResult.Failed(message = "PIN terkunci", attemptsLeft = 0, isLocked = true)
            )
        }
        val vm = ProfileViewModel(repo)
        var pinLockedCalled = false

        setContentWithNotif {
            DagaraTheme {
                ProfileRoute(
                    fallbackName = "Hendra Wijaya",
                    fallbackRole = "OWNER",
                    profileViewModel = vm,
                    onBack = {},
                    onEditProfileClick = {},
                    onLogout = {},
                    onPinLocked = { pinLockedCalled = true },
                    isOnlineOverride = true,
                )
            }
        }
        testDispatcher.scheduler.advanceUntilIdle()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("profile-menu-pin").performClick()
        "999999".forEach { d -> composeRule.onNodeWithTag("pin-key-$d").performClick() }
        testDispatcher.scheduler.advanceUntilIdle()
        composeRule.waitForIdle()

        assertTrue(pinLockedCalled)
        composeRule.onNodeWithTag("credential-dialog").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun forgotPinFailureFromProfileStaysReadableInThePinSheet() {
        val repo = ConfigurableTestProfileAuthRepository().apply {
            forgotPinResults += RepositoryResult.Exception(java.io.IOException())
        }
        var reset = false
        val profileViewModel = ProfileViewModel(repo)
        val forgotPinViewModel = ForgotPinViewModel(repo)

        setContentWithNotif {
            DagaraTheme {
                ProfileRoute(
                    fallbackName = "Hendra Wijaya",
                    fallbackRole = "OWNER",
                    profileViewModel = profileViewModel,
                    onBack = {},
                    onEditProfileClick = {},
                    onLogout = {},
                    onNavigateToResetPin = { reset = true },
                    forgotPinViewModel = forgotPinViewModel,
                    isOnlineOverride = true,
                )
            }
        }
        testDispatcher.scheduler.advanceUntilIdle()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("profile-menu-pin").performClick()
        composeRule.onNodeWithTag("pin-forgot-link").performClick()
        testDispatcher.scheduler.advanceUntilIdle()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("credential-dialog").assertExists()
        composeRule.onNodeWithText(ForgotPinValidatorAndErrorMapper.FAILURE_OFFLINE).assertExists()
        assertFalse(reset)
        assertNull(center.current.value)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun forgotPinFromProfileShowsKembaliKeProfilAndSafeLogoutSetsLoginToast() = runTest(testDispatcher) {
        val repo = ConfigurableTestProfileAuthRepository()
        val authVm = AuthViewModel(repo)
        var logoutDone = false

        authVm.startForgotPasswordFlow("hendra@usaha.id", fromProfile = true)
        assertTrue(authVm.forgotPasswordState.value.fromProfile)

        authVm.logoutCurrentDevice(
            noticeMessage = AuthViewModel.FORGOT_PASSWORD_RESET_SUCCESS_MESSAGE,
        ) {
            logoutDone = true
        }
        advanceUntilIdle()

        assertTrue(repo.logoutCurrentDeviceCalled)
        assertTrue(logoutDone)
        assertEquals(AuthViewModel.FORGOT_PASSWORD_RESET_SUCCESS_MESSAGE, authVm.loginNotice.value)

        setContentWithNotif {
            DagaraTheme {
                ForgotPinContent(
                    state = ForgotPinUiState(
                        isActive = true,
                        step = ForgotPinStep.CODE,
                        maskedEmail = "h•••@usaha.id",
                        fromProfile = true,
                    ),
                    onCodeDigitsChanged = {},
                    onSubmitCode = {},
                    onResendCode = {},
                    onNewPinDigitsChanged = {},
                    onConfirmPinDigitsChanged = {},
                    onSubmitNewPin = {},
                    onBackToPin = {},
                )
            }
        }
        composeRule.onNodeWithText("Kembali ke profil").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun forgotPasswordFromProfileShowsKembaliKeProfil() {
        setContentWithNotif {
            DagaraTheme {
                ForgotPasswordContent(
                    state = ForgotPasswordUiState(
                        step = ForgotPasswordStep.EMAIL,
                        email = "hendra@usaha.id",
                        fromProfile = true,
                    ),
                    onEmailChanged = {},
                    onSubmitEmail = {},
                    onCodeDigitsChanged = {},
                    onSubmitCode = {},
                    onChangeEmailClick = {},
                    onResendCode = {},
                    onNewPasswordChanged = {},
                    onConfirmPasswordChanged = {},
                    onSubmitNewPassword = {},
                    onBackToLogin = {},
                )
            }
        }
        composeRule.onAllNodesWithText("Kembali ke profil").onFirst().assertIsDisplayed()
    }
}

private class ConfigurableTestProfileAuthRepository(
    private var profile: UserProfile = UserProfile(
        id = "OWN-540",
        username = "hendra@usaha.id",
        name = "Hendra Wijaya",
        role = "OWNER",
        email = "hendra@usaha.id",
        isActive = true,
        joinedAt = "2026-01-01",
        lastLoginAt = null,
    ),
) : AuthRepository {
    val updatedNames = mutableListOf<String>()
    val changePasswordCalls = mutableListOf<Pair<String, String>>()
    val changePinCalls = mutableListOf<Pair<String, String>>()
    val passwordResults = ArrayDeque<RepositoryResult<Unit>>()
    val localVerifyResults = ArrayDeque<RepositoryResult<PinUnlockResult>>()
    val changePinResults = ArrayDeque<RepositoryResult<Unit>>()
    val forgotPinResults = ArrayDeque<RepositoryResult<ForgotPinChallenge>>()
    var logoutCurrentDeviceCalled = false

    override suspend fun login(username: String, password: String): RepositoryResult<AuthenticatedSession> = error("unused")
    override suspend fun unlock(pin: String): RepositoryResult<PinUnlockResult> =
        RepositoryResult.Success(PinUnlockResult.Unlocked)

    override suspend fun verifyCurrentPinLocally(pin: String): RepositoryResult<PinUnlockResult> =
        if (localVerifyResults.isNotEmpty()) localVerifyResults.removeFirst()
        else RepositoryResult.Success(PinUnlockResult.Unlocked)

    override suspend fun resetPinWithPassword(currentPassword: String, newPin: String): RepositoryResult<Unit> =
        RepositoryResult.Success(Unit)

    override suspend fun getProfile(): RepositoryResult<UserProfile> = RepositoryResult.Success(profile)

    override suspend fun updateProfile(
        name: String,
        username: String,
        email: String?,
    ): RepositoryResult<UserProfile> {
        updatedNames += name
        profile = profile.copy(name = name)
        return RepositoryResult.Success(profile)
    }

    override suspend fun changeMyPassword(oldPassword: String, newPassword: String): RepositoryResult<Unit> {
        changePasswordCalls += oldPassword to newPassword
        return if (passwordResults.isNotEmpty()) passwordResults.removeFirst() else RepositoryResult.Success(Unit)
    }

    override suspend fun changeMyPin(oldPin: String, newPin: String): RepositoryResult<Unit> {
        changePinCalls += oldPin to newPin
        return if (changePinResults.isNotEmpty()) changePinResults.removeFirst() else RepositoryResult.Success(Unit)
    }

    override suspend fun requestForgotPinCode(): RepositoryResult<ForgotPinChallenge> = forgotPinResults.removeFirst()

    override suspend fun logoutCurrentDevice() {
        logoutCurrentDeviceCalled = true
    }
}
