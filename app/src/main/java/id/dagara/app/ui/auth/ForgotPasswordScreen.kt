package id.dagara.app.ui.auth

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.auth.components.ForgotPasswordStepIndicator
import id.dagara.app.ui.auth.components.OtpCodeBoxes
import id.dagara.app.ui.auth.components.OtpCodeLogic
import id.dagara.app.ui.auth.components.PasswordStrengthMeter
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors

private const val FORGOT_BRAND_HEADLINE = "Tenang, akunmu tetap aman."

@Composable
fun ForgotPasswordScreen(
    viewModel: AuthViewModel,
    onBackToLogin: () -> Unit,
    onResetSuccess: (() -> Unit)? = null,
) {
    val state by viewModel.forgotPasswordState.collectAsState()

    LaunchedEffect(state.isCompleted) {
        if (state.isCompleted) {
            (onResetSuccess ?: onBackToLogin).invoke()
        }
    }

    BackHandler(enabled = true) {
        if (state.isLoading || state.isResending) return@BackHandler
        when (state.step) {
            ForgotPasswordStep.EMAIL -> onBackToLogin()
            ForgotPasswordStep.CODE -> viewModel.returnToForgotEmailStep()
            ForgotPasswordStep.NEW_PASSWORD -> viewModel.returnToForgotCodeStep()
        }
    }

    ForgotPasswordContent(
        state = state,
        onEmailChanged = viewModel::onForgotEmailChanged,
        onSubmitEmail = viewModel::submitForgotEmailStep,
        onCodeDigitsChanged = viewModel::onForgotCodeDigitsChanged,
        onSubmitCode = viewModel::submitForgotCodeStep,
        onChangeEmailClick = viewModel::returnToForgotEmailStep,
        onResendCode = viewModel::resendForgotPasswordCode,
        onNewPasswordChanged = viewModel::onForgotNewPasswordChanged,
        onConfirmPasswordChanged = viewModel::onForgotConfirmPasswordChanged,
        onSubmitNewPassword = viewModel::submitForgotNewPasswordStep,
        onBackToLogin = onBackToLogin,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ForgotPasswordContent(
    state: ForgotPasswordUiState,
    onEmailChanged: (String) -> Unit,
    onSubmitEmail: () -> Unit,
    onCodeDigitsChanged: (List<String>) -> Unit,
    onSubmitCode: () -> Unit,
    onChangeEmailClick: () -> Unit,
    onResendCode: () -> Unit,
    onNewPasswordChanged: (String) -> Unit,
    onConfirmPasswordChanged: (String) -> Unit,
    onSubmitNewPassword: () -> Unit,
    onBackToLogin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = rememberDagaraColors()
    val reduceMotion = rememberAuthReduceMotion()
    val focusManager = LocalFocusManager.current

    var newPasswordVisible by remember { mutableStateOf(false) }
    var confirmPasswordVisible by remember { mutableStateOf(false) }

    val emailFocus = remember { FocusRequester() }
    val otpFocusRequesters = remember { List(OtpCodeLogic.CODE_LENGTH) { FocusRequester() } }
    val newPasswordFocus = remember { FocusRequester() }
    val confirmPasswordFocus = remember { FocusRequester() }

    val isBusy = state.isLoading || state.isResending
    var previousStep by remember { mutableStateOf(state.step) }
    var previousEmailError by remember { mutableStateOf(state.emailError) }
    var previousCodeError by remember { mutableStateOf(state.codeError) }
    var previousNewPasswordError by remember { mutableStateOf(state.newPasswordError) }
    var previousConfirmPasswordError by remember { mutableStateOf(state.confirmPasswordError) }

    LaunchedEffect(state.step) {
        if (previousStep != state.step) {
            previousStep = state.step
            when (state.step) {
                ForgotPasswordStep.EMAIL -> runCatching { emailFocus.requestFocus() }
                ForgotPasswordStep.CODE -> runCatching { otpFocusRequesters.firstOrNull()?.requestFocus() }
                ForgotPasswordStep.NEW_PASSWORD -> runCatching { newPasswordFocus.requestFocus() }
            }
        }
    }

    LaunchedEffect(state.emailError) {
        val changedToError = state.emailError != previousEmailError && !state.emailError.isNullOrBlank()
        previousEmailError = state.emailError
        if (state.step == ForgotPasswordStep.EMAIL && changedToError) {
            runCatching { emailFocus.requestFocus() }
        }
    }

    LaunchedEffect(state.codeError) {
        val changedToError = state.codeError != previousCodeError && !state.codeError.isNullOrBlank()
        previousCodeError = state.codeError
        if (state.step == ForgotPasswordStep.CODE && changedToError) {
            val idx = OtpCodeLogic.firstEmptyIndex(state.codeDigits)
            runCatching { otpFocusRequesters.getOrNull(idx)?.requestFocus() }
        }
    }

    LaunchedEffect(state.newPasswordError, state.confirmPasswordError) {
        val newChanged = state.newPasswordError != previousNewPasswordError
        val confirmChanged = state.confirmPasswordError != previousConfirmPasswordError
        previousNewPasswordError = state.newPasswordError
        previousConfirmPasswordError = state.confirmPasswordError
        if (state.step == ForgotPasswordStep.NEW_PASSWORD && (newChanged || confirmChanged)) {
            when {
                !state.newPasswordError.isNullOrBlank() -> runCatching { newPasswordFocus.requestFocus() }
                !state.confirmPasswordError.isNullOrBlank() -> runCatching { confirmPasswordFocus.requestFocus() }
            }
        }
    }

    val stepNumber = when (state.step) {
        ForgotPasswordStep.EMAIL -> 1
        ForgotPasswordStep.CODE -> 2
        ForgotPasswordStep.NEW_PASSWORD -> 3
    }

    AuthAdaptiveBrandLayout(
        brandHeadline = FORGOT_BRAND_HEADLINE,
        colors = colors,
        reduceMotion = reduceMotion,
        modifier = modifier,
    ) { isTablet ->
        ForgotPasswordStepIndicator(
            currentStep = stepNumber,
            totalSteps = 3,
            colors = colors,
        )
        Spacer(modifier = Modifier.height(16.dp))

        when (state.step) {
            ForgotPasswordStep.EMAIL -> {
                val showFailureRow = !state.failureMessage.isNullOrBlank()

                AuthPageHeader(
                    title = "Lupa kata sandi",
                    isTablet = isTablet,
                    colors = colors,
                    subtitleContent = {
                        Text(
                            text = "Kami kirim kode 6 angka ke emailmu.",
                            style = loginTextStyle(
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.Normal,
                                color = colors.teksKedua,
                            ),
                        )
                    },
                )

                Spacer(modifier = Modifier.height(24.dp))

                LoginInputField(
                    label = "Email",
                    value = state.email,
                    onValueChange = onEmailChanged,
                    placeholder = "nama@usaha.id",
                    errorMessage = state.emailError,
                    enabled = !isBusy,
                    colors = colors,
                    reduceMotion = reduceMotion,
                    contentType = ContentType.EmailAddress,
                    focusRequester = emailFocus,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            focusManager.clearFocus()
                            onSubmitEmail()
                        },
                    ),
                    testTag = "forgot-password-email",
                    bringIntoViewBottomExtra = if (showFailureRow) 120.dp else 88.dp,
                )

                if (showFailureRow) {
                    Spacer(modifier = Modifier.height(16.dp))
                    AnimatedVisibility(
                        visible = true,
                        enter = fadeIn(tween(durationMillis = if (reduceMotion) 0 else 150)),
                    ) {
                        LoginMessageRow(
                            message = state.failureMessage.orEmpty(),
                            color = colors.salah,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            testTag = "forgot-password-error",
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                } else {
                    Spacer(modifier = Modifier.height(24.dp))
                }

                LoginPrimaryButton(
                    text = "Kirim kode",
                    isLoading = state.isLoading,
                    loadingText = "Mengirim kode…",
                    isSuccess = false,
                    successText = "",
                    colors = colors,
                    reduceMotion = reduceMotion,
                    onClick = {
                        focusManager.clearFocus()
                        onSubmitEmail()
                    },
                    testTag = "forgot-password-request-otp",
                )
            }

            ForgotPasswordStep.CODE -> {
                val showFailureRow = !state.failureMessage.isNullOrBlank()

                AuthPageHeader(
                    title = "Masukkan kode",
                    isTablet = isTablet,
                    colors = colors,
                    subtitleContent = {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = "Dikirim ke",
                                style = loginTextStyle(
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp,
                                    fontWeight = FontWeight.Normal,
                                    color = colors.teksKedua,
                                ),
                            )
                            Text(
                                text = "${state.email}.",
                                style = loginTextStyle(
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.teks,
                                ),
                            )
                            Text(
                                text = "Ubah",
                                style = loginTextStyle(
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.tautan,
                                ),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .clickable(
                                        enabled = !isBusy,
                                        role = Role.Button,
                                        onClick = onChangeEmailClick,
                                    )
                                    .padding(horizontal = 2.dp)
                                    .testTag("forgot-password-change-email"),
                            )
                        }
                    },
                )

                Spacer(modifier = Modifier.height(24.dp))

                OtpCodeBoxes(
                    digits = state.codeDigits,
                    onDigitsChanged = onCodeDigitsChanged,
                    onCodeComplete = {
                        focusManager.clearFocus()
                        onSubmitCode()
                    },
                    errorMessage = state.codeError,
                    enabled = !isBusy,
                    focusRequesters = otpFocusRequesters,
                    colors = colors,
                    reduceMotion = reduceMotion,
                    bringIntoViewBottomExtra = if (showFailureRow) 140.dp else 110.dp,
                )

                Spacer(modifier = Modifier.height(12.dp))

                if (state.resendRemainingSeconds > 0) {
                    val countdown = ForgotPasswordValidatorAndErrorMapper.formatCountdown(
                        state.resendRemainingSeconds
                    )
                    Text(
                        text = "Kirim ulang kode dalam $countdown",
                        style = loginTextStyle(
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Normal,
                            color = colors.teksKedua,
                        ),
                        modifier = Modifier.testTag("forgot-password-resend-countdown"),
                    )
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.testTag("forgot-password-resend-row"),
                    ) {
                        Text(
                            text = "Belum dapat kode?",
                            style = loginTextStyle(
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.Normal,
                                color = colors.teksKedua,
                            ),
                        )
                        Box(
                            modifier = Modifier
                                .heightIn(min = 44.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(
                                    enabled = !isBusy,
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    role = Role.Button,
                                    onClick = onResendCode,
                                )
                                .padding(horizontal = 6.dp)
                                .testTag("forgot-password-resend-button"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (state.isResending) "Mengirim…" else "Kirim ulang",
                                style = loginTextStyle(
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.tautan,
                                ),
                            )
                        }
                    }
                }

                if (showFailureRow) {
                    Spacer(modifier = Modifier.height(16.dp))
                    AnimatedVisibility(
                        visible = true,
                        enter = fadeIn(tween(durationMillis = if (reduceMotion) 0 else 150)),
                    ) {
                        LoginMessageRow(
                            message = state.failureMessage.orEmpty(),
                            color = colors.salah,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            testTag = "forgot-password-error",
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                } else {
                    Spacer(modifier = Modifier.height(24.dp))
                }

                LoginPrimaryButton(
                    text = "Lanjut",
                    isLoading = state.isLoading,
                    loadingText = "Memeriksa…",
                    isSuccess = false,
                    successText = "",
                    colors = colors,
                    reduceMotion = reduceMotion,
                    onClick = {
                        focusManager.clearFocus()
                        onSubmitCode()
                    },
                    testTag = "forgot-password-code-submit",
                )
            }

            ForgotPasswordStep.NEW_PASSWORD -> {
                val showFailureRow = !state.failureMessage.isNullOrBlank()
                val hasNewPassError = !state.newPasswordError.isNullOrBlank()

                AuthPageHeader(
                    title = "Buat kata sandi baru",
                    isTablet = isTablet,
                    colors = colors,
                    subtitleContent = {
                        Text(
                            text = "Minimal 8 karakter.",
                            style = loginTextStyle(
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.Normal,
                                color = colors.teksKedua,
                            ),
                        )
                    },
                )

                Spacer(modifier = Modifier.height(24.dp))

                LoginInputField(
                    label = "Kata sandi baru",
                    value = state.newPassword,
                    onValueChange = onNewPasswordChanged,
                    placeholder = "",
                    errorMessage = state.newPasswordError,
                    enabled = !isBusy,
                    colors = colors,
                    reduceMotion = reduceMotion,
                    contentType = ContentType.NewPassword,
                    focusRequester = newPasswordFocus,
                    isPassword = true,
                    passwordVisible = newPasswordVisible,
                    onTogglePasswordVisibility = { newPasswordVisible = !newPasswordVisible },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Next,
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { confirmPasswordFocus.requestFocus() },
                    ),
                    testTag = "forgot-password-new",
                )

                if (state.newPassword.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    PasswordStrengthMeter(
                        password = state.newPassword,
                        hasFieldError = hasNewPassError,
                        colors = colors,
                        reduceMotion = reduceMotion,
                    )
                }

                Spacer(modifier = Modifier.height(LoginDimens.jarakAntarKolom))

                LoginInputField(
                    label = "Ulangi kata sandi baru",
                    value = state.confirmPassword,
                    onValueChange = onConfirmPasswordChanged,
                    placeholder = "",
                    errorMessage = state.confirmPasswordError,
                    enabled = !isBusy,
                    colors = colors,
                    reduceMotion = reduceMotion,
                    contentType = ContentType.NewPassword,
                    focusRequester = confirmPasswordFocus,
                    isPassword = true,
                    passwordVisible = confirmPasswordVisible,
                    onTogglePasswordVisibility = { confirmPasswordVisible = !confirmPasswordVisible },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            focusManager.clearFocus()
                            onSubmitNewPassword()
                        },
                    ),
                    testTag = "forgot-password-confirm",
                    bringIntoViewBottomExtra = if (showFailureRow) 150.dp else 118.dp,
                )

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = OTHER_PHONES_SIGN_IN_AGAIN,
                    style = loginTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Normal,
                        color = colors.teksKedua,
                    ),
                    modifier = Modifier.testTag("forgot-password-other-phones"),
                )

                if (showFailureRow) {
                    Spacer(modifier = Modifier.height(16.dp))
                    AnimatedVisibility(
                        visible = true,
                        enter = fadeIn(tween(durationMillis = if (reduceMotion) 0 else 150)),
                    ) {
                        LoginMessageRow(
                            message = state.failureMessage.orEmpty(),
                            color = colors.salah,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            testTag = "forgot-password-error",
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                } else {
                    Spacer(modifier = Modifier.height(24.dp))
                }

                LoginPrimaryButton(
                    text = "Simpan kata sandi",
                    isLoading = state.isLoading,
                    loadingText = "Menyimpan…",
                    isSuccess = false,
                    successText = "",
                    colors = colors,
                    reduceMotion = reduceMotion,
                    onClick = {
                        focusManager.clearFocus()
                        onSubmitNewPassword()
                    },
                    testTag = "forgot-password-reset-submit",
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(
                        enabled = !isBusy,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onBackToLogin,
                    )
                    .padding(horizontal = 12.dp)
                    .testTag("forgot-password-back-login"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (state.fromProfile) "Kembali ke profil" else "Kembali ke masuk",
                    style = loginTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.tautan,
                    ),
                )
            }
        }
    }
}

@Preview(name = "Lupa Sandi 1 - HP (390x844)", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
fun ForgotPasswordPhonePreview() {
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

@Preview(name = "Lupa Sandi 2 - Kode Tablet (1024x768)", widthDp = 1024, heightDp = 768, showBackground = true)
@Composable
fun ForgotPasswordOtpTabletPreview() {
    DagaraTheme {
        ForgotPasswordContent(
            state = ForgotPasswordUiState(
                step = ForgotPasswordStep.CODE,
                email = "owner@usaha.id",
                codeDigits = listOf("4", "8", "2", "", "", ""),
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

@Preview(name = "Lupa Sandi 3 - Sandi Baru HP (390x844)", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
fun ForgotPasswordNewPasswordPhonePreview() {
    DagaraTheme {
        ForgotPasswordContent(
            state = ForgotPasswordUiState(
                step = ForgotPasswordStep.NEW_PASSWORD,
                email = "owner@usaha.id",
                newPassword = "Tokoku2026",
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
