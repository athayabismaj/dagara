package id.dagara.app.ui.auth

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.provider.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.model.AuthenticatedSession
import id.dagara.app.data.model.AuthenticatedUser
import id.dagara.app.data.model.UserProfile
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.repository.AuthLoginOutcome
import id.dagara.app.data.repository.AuthRepository
import id.dagara.app.data.repository.PinUnlockResult
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.components.notifications.LocalNotifCenter
import id.dagara.app.ui.components.notifications.NotifCenter
import id.dagara.app.ui.dev.loginDeveloperFooter
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.theme.TbBackground
import id.dagara.app.ui.theme.rememberDagaraColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class LoginScreenBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun phoneShowsAppIconAndHidesRegisterLinkWhenFlagDisabled() {
        composeRule.setContent {
            DagaraTheme {
                LoginScreen(
                    state = LoginUiState(),
                    onLogin = { _, _ -> },
                    onForgot = {},
                    onRetry = {},
                )
            }
        }

        composeRule.onNodeWithTag("login-app-icon").assertIsDisplayed()
        composeRule.onNodeWithTag("login-register-row").assertDoesNotExist()
        composeRule.onNodeWithText("Masuk ke akun").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun tabletPortraitShowsBrandPanelAndHidesPhoneAppIcon() {
        composeRule.setContent {
            DagaraTheme {
                LoginScreen(
                    state = LoginUiState(),
                    onLogin = { _, _ -> },
                    onForgot = {},
                    onRetry = {},
                )
            }
        }

        composeRule.onNodeWithText("Catatan dagang tokomu, rapi setiap hari.").assertIsDisplayed()
        composeRule.onNodeWithTag("login-app-icon").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun tabletLandscapeShowsBrandPanelAndHidesPhoneAppIcon() {
        composeRule.setContent {
            DagaraTheme {
                LoginScreen(
                    state = LoginUiState(),
                    onLogin = { _, _ -> },
                    onForgot = {},
                    onRetry = {},
                )
            }
        }

        composeRule.onNodeWithText("Catatan dagang tokomu, rapi setiap hari.").assertIsDisplayed()
        composeRule.onNodeWithTag("login-app-icon").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun passwordToggleHasAccessibleTouchTargetAndTogglesDescription() {
        composeRule.setContent {
            DagaraTheme {
                LoginScreen(
                    state = LoginUiState(initialPassword = "katasandi"),
                    onLogin = { _, _ -> },
                    onForgot = {},
                    onRetry = {},
                )
            }
        }

        val toggle = composeRule.onNodeWithTag("login-password-toggle")
        toggle.assertWidthIsAtLeast(44.dp)
        toggle.assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithContentDescription("Tampilkan kata sandi").assertIsDisplayed()

        toggle.performClick()
        composeRule.onNodeWithContentDescription("Sembunyikan kata sandi").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun imeNextAndDoneSubmitsOwnerAndCashierLogin() {
        var submittedMode: LoginMode? = null
        var submittedTenant = ""
        var submittedUser = ""
        var submittedPass = ""

        composeRule.setContent {
            DagaraTheme {
                LoginScreen(
                    state = LoginUiState(loginMode = LoginMode.CASHIER),
                    onLogin = { _, _ -> },
                    onForgot = {},
                    onRetry = {},
                    onSubmitWithMode = { mode, tenant, user, pass ->
                        submittedMode = mode
                        submittedTenant = tenant
                        submittedUser = user
                        submittedPass = pass
                    },
                )
            }
        }

        composeRule.onNodeWithTag("login-tenant-code-input").performTextInput("demo")
        composeRule.onNodeWithTag("login-tenant-code-input").performImeAction()
        composeRule.onNodeWithTag("login-username-input").performTextInput("kasir1")
        composeRule.onNodeWithTag("login-username-input").performImeAction()
        composeRule.onNodeWithTag("login-password-input").performTextInput("sandi123")
        composeRule.onNodeWithTag("login-password-input").performImeAction()

        assertEquals(LoginMode.CASHIER, submittedMode)
        assertEquals("demo", submittedTenant)
        assertEquals("kasir1", submittedUser)
        assertEquals("sandi123", submittedPass)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun submittingInvalidOwnerFieldsShowsSpecErrorsAndFocusesFirstInvalidField() {
        val viewModel = AuthViewModel(FakeLoginAuthRepository())

        composeRule.setContent {
            DagaraTheme {
                LoginScreen(
                    viewModel = viewModel,
                    onLoginSuccess = { _, _ -> },
                )
            }
        }

        // Kosong semua -> fokus ke Email
        composeRule.onNodeWithTag("login-submit-button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("login-username-input")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Error))
            .assertIsFocused()
        composeRule.onNodeWithTag("login-password-input")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Error))
        composeRule.onNodeWithTag("login-username-input-error").assertIsDisplayed()
        composeRule.onNodeWithTag("login-password-input-error").assertIsDisplayed()
        composeRule.onNodeWithTag("login-failure-row").assertDoesNotExist()

        // Isi email salah format, masih fokus ke email saat submit
        composeRule.onNodeWithTag("login-username-input").performTextInput("bukan-email")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("login-username-input-error").assertDoesNotExist()

        composeRule.onNodeWithTag("login-submit-button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(LoginValidatorAndErrorMapper.ERROR_INVALID_EMAIL).assertIsDisplayed()
        composeRule.onNodeWithTag("login-username-input").assertIsFocused()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun wrongCredentialsShowGenericFailureRowWithoutHighlightingColumns() {
        val ownerVm = AuthViewModel(
            FakeLoginAuthRepository(
                ownerOutcome = AuthLoginOutcome.Failure(ApiErrorCodes.UNAUTHORIZED, "ignored message")
            )
        )

        composeRule.setContent {
            DagaraTheme {
                LoginScreen(
                    viewModel = ownerVm,
                    onLoginSuccess = { _, _ -> },
                )
            }
        }

        composeRule.onNodeWithTag("login-username-input").performTextInput("owner@usaha.id")
        composeRule.onNodeWithTag("login-password-input").performTextInput("salah123")
        composeRule.onNodeWithTag("login-submit-button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("login-failure-row").assertIsDisplayed()
        composeRule.onNodeWithText(LoginValidatorAndErrorMapper.FAILURE_OWNER_CREDENTIALS).assertIsDisplayed()
        composeRule.onNodeWithTag("login-username-input-error").assertDoesNotExist()
        composeRule.onNodeWithTag("login-password-input-error").assertDoesNotExist()

        // Ganti ke Kasir -> gagal kredensial kasir
        composeRule.onNodeWithTag("login-mode-cashier").performClick()
        composeRule.onNodeWithTag("login-tenant-code-input").performTextInput("demo")
        composeRule.onNodeWithTag("login-username-input").performTextInput("kasir1")
        composeRule.onNodeWithTag("login-password-input").performTextInput("salah123")
        composeRule.onNodeWithTag("login-submit-button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("login-failure-row").assertIsDisplayed()
        composeRule.onNodeWithText(LoginValidatorAndErrorMapper.FAILURE_CASHIER_CREDENTIALS).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun cashierForgotPasswordPostsAskOwnerNotifWithoutCallingServer() {
        val repo = FakeLoginAuthRepository()
        val viewModel = AuthViewModel(repo)
        var navigatedForgot = false

        val center = NotifCenter(CoroutineScope(Dispatchers.Unconfined))

        composeRule.setContent {
            CompositionLocalProvider(LocalNotifCenter provides center) { DagaraTheme {
                LoginScreen(
                    viewModel = viewModel,
                    onLoginSuccess = { _, _ -> },
                    onNavigateToForgotPassword = { navigatedForgot = true },
                )
            } }
        }

        composeRule.onNodeWithTag("login-mode-cashier").performClick()
        composeRule.onNodeWithTag("login-forgot-password-link").performClick()
        composeRule.waitForIdle()

        assertFalse(navigatedForgot)
        assertFalse(repo.forgotPasswordCalled)
        assertEquals(ASK_OWNER_NOTIF, center.current.value?.notif)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun passwordChangedNoticeIsPostedOnce() {
        val viewModel = AuthViewModel(FakeLoginAuthRepository())

        val center = NotifCenter(CoroutineScope(Dispatchers.Unconfined))

        composeRule.setContent {
            CompositionLocalProvider(LocalNotifCenter provides center) { DagaraTheme {
                LoginScreen(
                    viewModel = viewModel,
                    onLoginSuccess = { _, _ -> },
                )
            } }
        }

        composeRule.runOnIdle {
            viewModel.notifyPasswordChanged()
        }
        composeRule.waitForIdle()

        assertEquals(PASSWORD_CHANGED_NOTIF, center.current.value?.notif)
        assertNull(viewModel.loginNotice.value)
    }

    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun capsLockWarningAndLoadingAndSuccessStatesDisplayCorrectly() {
        var isLoading by mutableStateOf(false)
        var isSuccess by mutableStateOf(false)

        composeRule.setContent {
            DagaraTheme {
                LoginContent(
                    state = LoginUiState(
                        isLoading = isLoading,
                        isSuccess = isSuccess,
                    ),
                    initialCapsLockOn = true,
                    onLogin = { _, _ -> },
                    onForgot = {},
                )
            }
        }

        composeRule.onNodeWithTag("login-password-input-capslock").assertIsDisplayed()
        composeRule.onNodeWithText("Caps Lock menyala").assertIsDisplayed()

        isLoading = true
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Memeriksa…").assertIsDisplayed()

        isLoading = false
        isSuccess = true
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Berhasil masuk").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun stateRestorationPreservesTypedCredentialsAcrossRecreation() {
        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent {
            DagaraTheme {
                LoginContent(
                    state = LoginUiState(loginMode = LoginMode.CASHIER),
                    onLogin = { _, _ -> },
                    onForgot = {},
                )
            }
        }

        composeRule.onNodeWithTag("login-tenant-code-input").performTextInput("tb-jaya")
        composeRule.onNodeWithTag("login-username-input").performTextInput("kasir2")
        composeRule.onNodeWithTag("login-password-input").performTextInput("Rahasia123")

        restorationTester.emulateSavedInstanceStateRestore()

        composeRule.onNodeWithText("tb-jaya").assertIsDisplayed()
        composeRule.onNodeWithText("kasir2").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun reducedMotionRespectsZeroAnimatorDurationScale() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        composeRule.setContent {
            DagaraTheme {
                LoginContent(
                    state = LoginUiState(
                        failureMessage = LoginValidatorAndErrorMapper.FAILURE_OWNER_CREDENTIALS,
                    ),
                    onLogin = { _, _ -> },
                    onForgot = {},
                )
            }
        }
        composeRule.onNodeWithTag("login-failure-row").assertIsDisplayed()
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun ownerForgotPasswordCarriesTypedEmail() {
        val repo = FakeLoginAuthRepository()
        val viewModel = AuthViewModel(repo)
        var capturedEmail: String? = null

        composeRule.setContent {
            DagaraTheme {
                LoginScreen(
                    viewModel = viewModel,
                    onLoginSuccess = { _, _ -> },
                    onNavigateToForgotPassword = { capturedEmail = it },
                )
            }
        }

        composeRule.onNodeWithTag("login-username-input").performTextInput("owner@usaha.id")
        composeRule.onNodeWithTag("login-forgot-password-link").performClick()
        composeRule.waitForIdle()

        assertEquals("owner@usaha.id", capturedEmail)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun forgotPasswordScreenFollowsThreeStepFlowForOwner() {
        val repo = FakeLoginAuthRepository()
        val viewModel = AuthViewModel(repo)
        viewModel.startForgotPasswordFlow("owner@usaha.id")
        var backToLoginCalled = false

        composeRule.setContent {
            DagaraTheme {
                ForgotPasswordScreen(
                    viewModel = viewModel,
                    onBackToLogin = { backToLoginCalled = true },
                )
            }
        }

        composeRule.onNodeWithTag("forgot-password-back-icon").assertDoesNotExist()
        composeRule.onNodeWithText("Langkah 1 dari 3").assertIsDisplayed()
        composeRule.onNodeWithText("owner@usaha.id").assertIsDisplayed()

        composeRule.onNodeWithTag("forgot-password-request-otp").performClick()
        composeRule.waitForIdle()

        assertTrue(repo.forgotPasswordCalled)
        composeRule.onNodeWithText("Langkah 2 dari 3").assertIsDisplayed()
        composeRule.onNodeWithTag("forgot-password-otp").assertIsDisplayed()

        val digits = listOf("1", "2", "3", "4", "5", "6")
        digits.forEachIndexed { index, d ->
            composeRule.onNodeWithTag("forgot-password-otp-$index").performTextInput(d)
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Langkah 3 dari 3").assertIsDisplayed()
        composeRule.onNodeWithTag("forgot-password-new").performTextInput("Baru12345")
        composeRule.onNodeWithTag("forgot-password-strength-meter").assertIsDisplayed()
        composeRule.onNodeWithTag("forgot-password-confirm").performTextInput("Baru12345")
        composeRule.onNodeWithTag("forgot-password-reset-submit").performClick()
        composeRule.waitForIdle()

        assertTrue(repo.resetOtpCalled)
        assertTrue(backToLoginCalled)
        assertEquals(AuthViewModel.FORGOT_PASSWORD_RESET_SUCCESS_MESSAGE, viewModel.loginNotice.value)
    }

    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun forgotPasswordTabletShowsTenangBrandPanelAndSteps() {
        composeRule.setContent {
            DagaraTheme {
                ForgotPasswordContent(
                    state = ForgotPasswordUiState(step = ForgotPasswordStep.EMAIL),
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

        composeRule.onNodeWithText("Tenang, akunmu tetap aman.").assertIsDisplayed()
        composeRule.onNodeWithTag("forgot-password-back-icon").assertDoesNotExist()
        composeRule.onNodeWithText("Langkah 1 dari 3").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun forgotPasswordSystemBackStepsBackwardAndExitsToLoginFromStep1() {
        val viewModel = AuthViewModel(FakeLoginAuthRepository())
        viewModel.startForgotPasswordFlow("owner@usaha.id")
        var backToLoginCalled = false
        var hostView: android.view.View? = null

        composeRule.setContent {
            DagaraTheme {
                ForgotPasswordScreen(
                    viewModel = viewModel,
                    onBackToLogin = { backToLoginCalled = true },
                )
                hostView = LocalView.current
            }
        }

        composeRule.onNodeWithTag("forgot-password-request-otp").performClick()
        composeRule.waitForIdle()
        listOf("1", "2", "3", "4", "5", "6").forEachIndexed { i, d ->
            composeRule.onNodeWithTag("forgot-password-otp-$i").performTextInput(d)
        }
        composeRule.waitForIdle()
        assertEquals(ForgotPasswordStep.NEW_PASSWORD, viewModel.forgotPasswordState.value.step)

        val dispatcher = (hostView!!.context.findActivityOrNull() as androidx.activity.ComponentActivity)
            .onBackPressedDispatcher

        composeRule.runOnIdle { dispatcher.onBackPressed() }
        composeRule.waitForIdle()
        assertEquals(ForgotPasswordStep.CODE, viewModel.forgotPasswordState.value.step)

        composeRule.runOnIdle { dispatcher.onBackPressed() }
        composeRule.waitForIdle()
        assertEquals(ForgotPasswordStep.EMAIL, viewModel.forgotPasswordState.value.step)

        composeRule.runOnIdle { dispatcher.onBackPressed() }
        composeRule.waitForIdle()
        assertTrue(backToLoginCalled)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun loginAndForgotPasswordDoNotScrollOnPhoneWhenContentFitsWithSystemBars() {
        val systemBarInsets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, 48, 0, 0))
            .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, 48))
            .build()

        var showForgot by mutableStateOf(false)
        composeRule.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.WindowInsets(systemBarInsets)) {
                DagaraTheme {
                    if (!showForgot) {
                        LoginScreen(
                            state = LoginUiState(loginMode = LoginMode.CASHIER),
                            developerFooter = loginDeveloperFooter(),
                            onLogin = { _, _ -> },
                            onForgot = {},
                            onRetry = {},
                        )
                    } else {
                        ForgotPasswordContent(
                            state = ForgotPasswordUiState(
                                step = ForgotPasswordStep.CODE,
                                email = "owner@usaha.id",
                                resendRemainingSeconds = 59,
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
            }
        }
        composeRule.waitForIdle()

        val initialLoginTop = composeRule.onNodeWithTag("login-submit-button")
            .fetchSemanticsNode().boundsInRoot.top
        composeRule.onNodeWithTag("auth-scroll-container")
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.VerticalScrollAxisRange))
            .assert(hasScrollAction().not())
        composeRule.onNodeWithTag("auth-scroll-container").performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        val afterSwipeLoginTop = composeRule.onNodeWithTag("login-submit-button")
            .fetchSemanticsNode().boundsInRoot.top
        assertEquals(initialLoginTop, afterSwipeLoginTop, 0.5f)

        showForgot = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("auth-scroll-container")
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.VerticalScrollAxisRange))
            .assert(hasScrollAction().not())
    }

    @Test
    @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun loginDoesNotScrollOnPortraitTabletWhenContentFits() {
        composeRule.setContent {
            DagaraTheme {
                LoginScreen(
                    state = LoginUiState(loginMode = LoginMode.CASHIER),
                    onLogin = { _, _ -> },
                    onForgot = {},
                    onRetry = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("auth-scroll-container")
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.VerticalScrollAxisRange))
            .assert(hasScrollAction().not())
    }

    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun loginDoesNotScrollOnLandscapeTabletWhenContentFits() {
        composeRule.setContent {
            DagaraTheme {
                LoginScreen(
                    state = LoginUiState(loginMode = LoginMode.CASHIER),
                    onLogin = { _, _ -> },
                    onForgot = {},
                    onRetry = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("auth-scroll-container")
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.VerticalScrollAxisRange))
            .assert(hasScrollAction().not())
    }

    @Test
    @Config(qualifiers = "w844dp-h390dp-mdpi")
    fun shortLandscapePhoneEnablesScrollAndReachesSubmitButton() {
        composeRule.setContent {
            DagaraTheme {
                LoginScreen(
                    state = LoginUiState(loginMode = LoginMode.CASHIER),
                    onLogin = { _, _ -> },
                    onForgot = {},
                    onRetry = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("auth-scroll-container")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
            .assert(hasScrollAction())

        composeRule.onNodeWithTag("login-submit-button")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-mdpi")
    fun largeFontScaleEnablesScrollOnLoginAndForgotPasswordWhenContentOverflows() {
        var showForgot by mutableStateOf(false)
        composeRule.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.FontScale(2.0f)) {
                DagaraTheme {
                    if (!showForgot) {
                        LoginScreen(
                            state = LoginUiState(loginMode = LoginMode.CASHIER),
                            onLogin = { _, _ -> },
                            onForgot = {},
                            onRetry = {},
                        )
                    } else {
                        ForgotPasswordContent(
                            state = ForgotPasswordUiState(
                                step = ForgotPasswordStep.NEW_PASSWORD,
                                email = "owner@usaha.id",
                                newPassword = "katasandi",
                                confirmPasswordError = "Kata sandi dan konfirmasinya belum cocok.",
                                failureMessage = "Gagal memperbarui kata sandi. Periksa koneksi lalu coba lagi.",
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
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("auth-scroll-container").assert(hasScrollAction())
        composeRule.onNodeWithTag("login-submit-button").performScrollTo().assertIsDisplayed()

        showForgot = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("auth-scroll-container").assert(hasScrollAction())
        composeRule.onNodeWithTag("forgot-password-reset-submit").performScrollTo().assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun openingKeyboardOnPhoneEnablesScrollAndBringsFocusedFieldAndSubmitIntoView() {
        assertImeKeepsFocusedFieldAndSubmitVisible(
            imeHeightPx = 360,
            totalHeightPx = 844,
        )
    }

    @Test
    @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun openingKeyboardOnPortraitTabletEnablesScrollAndBringsFocusedFieldAndSubmitIntoView() {
        assertImeKeepsFocusedFieldAndSubmitVisible(
            imeHeightPx = 420,
            totalHeightPx = 1180,
        )
    }

    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun openingKeyboardOnLandscapeTabletEnablesScrollAndBringsFocusedFieldAndSubmitIntoView() {
        assertImeKeepsFocusedFieldAndSubmitVisible(
            imeHeightPx = 420,
            totalHeightPx = 820,
        )
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun forgotPasswordOpeningKeyboardBringsActiveConfirmFieldAndSubmitIntoView() {
        var imeHeight by mutableStateOf(0)

        composeRule.setContent {
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, imeHeight))
                .build()
            DeviceConfigurationOverride(DeviceConfigurationOverride.WindowInsets(insets)) {
                DagaraTheme {
                    ForgotPasswordContent(
                        state = ForgotPasswordUiState(
                            step = ForgotPasswordStep.NEW_PASSWORD,
                            email = "owner@usaha.id",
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
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("auth-scroll-container").assert(hasScrollAction().not())

        composeRule.onNodeWithTag("forgot-password-confirm").performClick()
        imeHeight = 380
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("forgot-password-confirm").assertIsFocused()
        composeRule.onNodeWithTag("auth-scroll-container")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
        val visibleBottom = 844f - imeHeight
        val confirmBounds = composeRule.onNodeWithTag("forgot-password-confirm")
            .fetchSemanticsNode().boundsInRoot
        val submitBounds = composeRule.onNodeWithTag("forgot-password-reset-submit")
            .fetchSemanticsNode().boundsInRoot
        assertTrue("Confirm field bottom (${confirmBounds.bottom}) should stay above IME ($visibleBottom)", confirmBounds.bottom <= visibleBottom + 1f)
        assertTrue("Confirm field top (${confirmBounds.top}) should stay visible", confirmBounds.top >= 0f)
        assertTrue("Submit button bottom (${submitBounds.bottom}) should stay above IME ($visibleBottom)", submitBounds.bottom <= visibleBottom + 1f)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-notnight-mdpi")
    fun loginColorsFollowDefaultLightAppTheme() {
        var resolvedColors: DagaraColorTokens? = null
        var hostView: android.view.View? = null
        composeRule.setContent {
            DagaraTheme {
                resolvedColors = rememberDagaraColors()
                LoginScreen(
                    state = LoginUiState(),
                    onLogin = { _, _ -> },
                    onForgot = {},
                    onRetry = {},
                )
                hostView = LocalView.current
            }
        }
        composeRule.waitForIdle()

        val controller = requireNotNull(hostView).let { view ->
            WindowCompat.getInsetsController(requireNotNull(view.context.findActivityOrNull()).window, view)
        }
        assertEquals(LightDagaraColors, resolvedColors)
        assertFalse(resolvedColors!!.isDark)
        assertEquals(true, controller.isAppearanceLightStatusBars)
        assertEquals(true, controller.isAppearanceLightNavigationBars)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun loginAndForgotPasswordFollowSystemDarkThemeWhileOtherScreensStayLight() {
        var resolvedColors: DagaraColorTokens? = null
        var materialBackground: Color? = null
        var hostView: android.view.View? = null
        var showForgot by mutableStateOf(false)

        composeRule.setContent {
            DagaraTheme {
                resolvedColors = rememberDagaraColors()
                materialBackground = MaterialTheme.colorScheme.background
                if (!showForgot) {
                    LoginScreen(
                        state = LoginUiState(loginMode = LoginMode.CASHIER),
                        onLogin = { _, _ -> },
                        onForgot = {},
                        onRetry = {},
                    )
                } else {
                    ForgotPasswordContent(
                        state = ForgotPasswordUiState(step = ForgotPasswordStep.EMAIL),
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
                hostView = LocalView.current
            }
        }
        composeRule.waitForIdle()

        val controller = requireNotNull(hostView).let { view ->
            WindowCompat.getInsetsController(requireNotNull(view.context.findActivityOrNull()).window, view)
        }
        assertEquals(DarkDagaraColors, resolvedColors)
        assertTrue(resolvedColors!!.isDark)
        assertEquals(Color(0xFF121212), resolvedColors!!.latar)
        assertEquals(Color(0xFFEDEDED), resolvedColors!!.tombol)
        assertEquals(Color(0xFF121212), resolvedColors!!.teksTombol)
        assertEquals(TbBackground, materialBackground)
        assertEquals(false, controller.isAppearanceLightStatusBars)
        assertEquals(false, controller.isAppearanceLightNavigationBars)

        showForgot = true
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Lupa kata sandi").assertIsDisplayed()
        assertEquals(false, controller.isAppearanceLightStatusBars)
        assertEquals(false, controller.isAppearanceLightNavigationBars)
    }

    @Test
    @Config(qualifiers = "w820dp-h1180dp-notnight-mdpi")
    fun portraitTabletLightUsesLightStatusIconsOverGreenBandAndDarkNavIcons() {
        var hostView: android.view.View? = null
        composeRule.setContent {
            DagaraTheme {
                ForgotPasswordContent(
                    state = ForgotPasswordUiState(
                        step = ForgotPasswordStep.CODE,
                        email = "owner@usaha.id",
                        resendRemainingSeconds = 59,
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
                hostView = LocalView.current
            }
        }
        composeRule.waitForIdle()

        val controller = requireNotNull(hostView).let { view ->
            WindowCompat.getInsetsController(requireNotNull(view.context.findActivityOrNull()).window, view)
        }
        composeRule.onNodeWithTag("auth-scroll-container")
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.VerticalScrollAxisRange))
            .assert(hasScrollAction().not())
        assertEquals(false, controller.isAppearanceLightStatusBars)
        assertEquals(true, controller.isAppearanceLightNavigationBars)
    }

    @Test
    @Config(qualifiers = "w820dp-h1180dp-night-mdpi")
    fun portraitTabletDarkUsesDarkTokensAndLightSystemBars() {
        var resolvedColors: DagaraColorTokens? = null
        var hostView: android.view.View? = null
        composeRule.setContent {
            DagaraTheme {
                resolvedColors = rememberDagaraColors()
                LoginScreen(
                    state = LoginUiState(loginMode = LoginMode.OWNER),
                    onLogin = { _, _ -> },
                    onForgot = {},
                    onRetry = {},
                )
                hostView = LocalView.current
            }
        }
        composeRule.waitForIdle()

        val controller = requireNotNull(hostView).let { view ->
            WindowCompat.getInsetsController(requireNotNull(view.context.findActivityOrNull()).window, view)
        }
        assertEquals(DarkDagaraColors, resolvedColors)
        assertEquals(false, controller.isAppearanceLightStatusBars)
        assertEquals(false, controller.isAppearanceLightNavigationBars)
    }

    @Test
    @Config(qualifiers = "w1180dp-h820dp-night-mdpi")
    fun landscapeTabletDarkUsesDarkTokensLightSystemBarsAndFixedLayoutWhenFits() {
        var resolvedColors: DagaraColorTokens? = null
        var hostView: android.view.View? = null
        var showForgot by mutableStateOf(false)
        composeRule.setContent {
            DagaraTheme {
                resolvedColors = rememberDagaraColors()
                if (!showForgot) {
                    LoginScreen(
                        state = LoginUiState(loginMode = LoginMode.OWNER),
                        onLogin = { _, _ -> },
                        onForgot = {},
                        onRetry = {},
                    )
                } else {
                    ForgotPasswordContent(
                        state = ForgotPasswordUiState(
                            step = ForgotPasswordStep.CODE,
                            email = "owner@usaha.id",
                            resendRemainingSeconds = 59,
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
                hostView = LocalView.current
            }
        }
        composeRule.waitForIdle()

        val controller = requireNotNull(hostView).let { view ->
            WindowCompat.getInsetsController(requireNotNull(view.context.findActivityOrNull()).window, view)
        }
        assertEquals(DarkDagaraColors, resolvedColors)
        assertEquals(false, controller.isAppearanceLightStatusBars)
        assertEquals(false, controller.isAppearanceLightNavigationBars)
        composeRule.onNodeWithTag("auth-scroll-container")
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.VerticalScrollAxisRange))
            .assert(hasScrollAction().not())

        showForgot = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("auth-scroll-container")
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.VerticalScrollAxisRange))
            .assert(hasScrollAction().not())
    }

    @Test
    @Config(qualifiers = "w360dp-h480dp-mdpi")
    fun shortPortraitPhoneEnablesScrollAndReachesSubmitButton() {
        composeRule.setContent {
            DagaraTheme {
                LoginScreen(
                    state = LoginUiState(loginMode = LoginMode.CASHIER),
                    onLogin = { _, _ -> },
                    onForgot = {},
                    onRetry = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("auth-scroll-container")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
            .assert(hasScrollAction())
        composeRule.onNodeWithTag("login-submit-button")
            .performScrollTo()
            .assertIsDisplayed()
    }

    private fun assertImeKeepsFocusedFieldAndSubmitVisible(
        imeHeightPx: Int,
        totalHeightPx: Int,
    ) {
        var imeHeight by mutableStateOf(0)

        composeRule.setContent {
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, imeHeight))
                .build()
            DeviceConfigurationOverride(DeviceConfigurationOverride.WindowInsets(insets)) {
                DagaraTheme {
                    LoginScreen(
                        state = LoginUiState(loginMode = LoginMode.CASHIER),
                        onLogin = { _, _ -> },
                        onForgot = {},
                        onRetry = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("auth-scroll-container").assert(hasScrollAction().not())

        composeRule.onNodeWithTag("login-password-input").performClick()
        imeHeight = imeHeightPx
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("login-password-input").assertIsFocused()
        composeRule.onNodeWithTag("auth-scroll-container")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))

        val visibleBottom = (totalHeightPx - imeHeightPx).toFloat()
        val passwordBounds = composeRule.onNodeWithTag("login-password-input")
            .fetchSemanticsNode().boundsInRoot
        val submitBounds = composeRule.onNodeWithTag("login-submit-button")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Password field bottom (${passwordBounds.bottom}) must be above IME ($visibleBottom)",
            passwordBounds.bottom <= visibleBottom + 1f,
        )
        assertTrue(
            "Password field top (${passwordBounds.top}) must remain >= 0",
            passwordBounds.top >= 0f,
        )
        assertTrue(
            "Submit button bottom (${submitBounds.bottom}) must be above IME ($visibleBottom)",
            submitBounds.bottom <= visibleBottom + 1f,
        )

        // Menutup papan ketik kembali mengembalikan layout tetap tanpa scroll
        imeHeight = 0
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("auth-scroll-container")
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.VerticalScrollAxisRange))
            .assert(hasScrollAction().not())
    }
}

private class FakeLoginAuthRepository(
    private val ownerOutcome: AuthLoginOutcome = AuthLoginOutcome.Failure(ApiErrorCodes.UNAUTHORIZED, "salah"),
    private val cashierOutcome: AuthLoginOutcome = AuthLoginOutcome.Failure(ApiErrorCodes.UNAUTHORIZED, "salah"),
) : AuthRepository {
    var forgotPasswordCalled = false
    var resetOtpCalled = false

    override suspend fun login(username: String, password: String): RepositoryResult<AuthenticatedSession> =
        RepositoryResult.Error(ApiErrorCodes.UNAUTHORIZED, "salah")

    override suspend fun loginOwner(
        email: String,
        password: String,
        tenantCode: String?,
    ): AuthLoginOutcome = ownerOutcome

    override suspend fun loginCashier(
        tenantCode: String,
        username: String,
        password: String,
    ): AuthLoginOutcome = cashierOutcome

    override suspend fun forgotPassword(email: String): RepositoryResult<String> {
        forgotPasswordCalled = true
        return RepositoryResult.Success("Kode OTP 6 digit telah dikirim ke $email.")
    }

    override suspend fun resetPasswordWithOtp(
        email: String,
        code: String,
        newPassword: String,
    ): RepositoryResult<Unit> {
        resetOtpCalled = true
        return RepositoryResult.Success(Unit)
    }

    override suspend fun unlock(pin: String): RepositoryResult<PinUnlockResult> = error("not used")
    override suspend fun resetPinWithPassword(currentPassword: String, newPin: String): RepositoryResult<Unit> = error("not used")
    override suspend fun getProfile(): RepositoryResult<UserProfile> = error("not used")
    override suspend fun changeMyPassword(oldPassword: String, newPassword: String): RepositoryResult<Unit> = error("not used")
    override suspend fun changeMyPin(oldPin: String, newPin: String): RepositoryResult<Unit> = error("not used")
}

private tailrec fun Context.findActivityOrNull(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivityOrNull()
    else -> null
}
