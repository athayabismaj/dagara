package id.dagara.app.ui.auth

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.auth.components.ForgotPasswordStepIndicator
import id.dagara.app.ui.auth.components.OtpCodeBoxes
import id.dagara.app.ui.auth.components.OtpCodeLogic
import id.dagara.app.ui.auth.components.PinCodeBoxes
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors

private const val FORGOT_PIN_BRAND_HEADLINE = "Tenang, akunmu tetap aman."

@Composable
fun ResetPinScreen(
    viewModel: ForgotPinViewModel,
    onResetSuccess: () -> Unit,
    onBackToPin: () -> Unit,
) {
    val state by viewModel.uiState.collectAsState()

    LaunchedEffect(state.isCompleted) {
        if (state.isCompleted) {
            onResetSuccess()
        }
    }

    BackHandler(enabled = true) {
        if (state.isLoading || state.isResending) return@BackHandler
        viewModel.cancelFlow()
        onBackToPin()
    }

    ForgotPinContent(
        state = state,
        onCodeDigitsChanged = viewModel::onCodeDigitsChanged,
        onSubmitCode = viewModel::submitCodeStep,
        onResendCode = viewModel::resendCode,
        onNewPinDigitsChanged = viewModel::onNewPinDigitsChanged,
        onConfirmPinDigitsChanged = viewModel::onConfirmPinDigitsChanged,
        onSubmitNewPin = viewModel::submitNewPinStep,
        onBackToPin = {
            if (!state.isLoading && !state.isResending) {
                viewModel.cancelFlow()
                onBackToPin()
            }
        },
        onDismissToast = viewModel::dismissStepToast,
    )
}

@Composable
internal fun ForgotPinContent(
    state: ForgotPinUiState,
    onCodeDigitsChanged: (List<String>) -> Unit,
    onSubmitCode: () -> Unit,
    onResendCode: () -> Unit,
    onNewPinDigitsChanged: (List<String>) -> Unit,
    onConfirmPinDigitsChanged: (List<String>) -> Unit,
    onSubmitNewPin: () -> Unit,
    onBackToPin: () -> Unit,
    onDismissToast: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = rememberDagaraColors()
    val reduceMotion = rememberAuthReduceMotion()
    val focusManager = LocalFocusManager.current

    var showPin by remember(state.step) { mutableStateOf(false) }

    val otpFocusRequesters = remember { List(OtpCodeLogic.CODE_LENGTH) { FocusRequester() } }
    val newPinFocusRequesters = remember { List(OtpCodeLogic.CODE_LENGTH) { FocusRequester() } }
    val confirmPinFocusRequesters = remember { List(OtpCodeLogic.CODE_LENGTH) { FocusRequester() } }

    val isBusy = state.isLoading || state.isResending
    val activeToast = state.stepToastMessage?.takeIf(String::isNotBlank)?.let { msg ->
        LoginToastMessage(
            id = state.stepToastId,
            message = msg,
            tone = LoginToastTone.SUCCESS,
        )
    }

    var previousStep by remember { mutableStateOf(state.step) }
    var previousCodeError by remember { mutableStateOf(state.codeError) }
    var previousNewPinError by remember { mutableStateOf(state.newPinError) }
    var previousConfirmPinError by remember { mutableStateOf(state.confirmPinError) }

    LaunchedEffect(state.step) {
        if (previousStep != state.step) {
            previousStep = state.step
            when (state.step) {
                ForgotPinStep.CODE -> runCatching { otpFocusRequesters.firstOrNull()?.requestFocus() }
                ForgotPinStep.NEW_PIN -> runCatching { newPinFocusRequesters.firstOrNull()?.requestFocus() }
            }
        }
    }

    LaunchedEffect(state.codeError) {
        val changedToError = state.codeError != previousCodeError && !state.codeError.isNullOrBlank()
        previousCodeError = state.codeError
        if (state.step == ForgotPinStep.CODE && changedToError) {
            val idx = OtpCodeLogic.firstEmptyIndex(state.codeDigits)
            runCatching { otpFocusRequesters.getOrNull(idx)?.requestFocus() }
        }
    }

    LaunchedEffect(state.newPinError, state.confirmPinError) {
        val newChanged = state.newPinError != previousNewPinError
        val confirmChanged = state.confirmPinError != previousConfirmPinError
        previousNewPinError = state.newPinError
        previousConfirmPinError = state.confirmPinError
        if (state.step == ForgotPinStep.NEW_PIN && (newChanged || confirmChanged)) {
            when {
                !state.newPinError.isNullOrBlank() -> {
                    val idx = OtpCodeLogic.firstEmptyIndex(state.newPinDigits)
                    runCatching { newPinFocusRequesters.getOrNull(idx)?.requestFocus() }
                }
                !state.confirmPinError.isNullOrBlank() -> {
                    val idx = OtpCodeLogic.firstEmptyIndex(state.confirmPinDigits)
                    runCatching { confirmPinFocusRequesters.getOrNull(idx)?.requestFocus() }
                }
            }
        }
    }

    val stepNumber = when (state.step) {
        ForgotPinStep.CODE -> 1
        ForgotPinStep.NEW_PIN -> 2
    }

    AuthAdaptiveBrandLayout(
        brandHeadline = FORGOT_PIN_BRAND_HEADLINE,
        colors = colors,
        toast = activeToast,
        onDismissToast = onDismissToast,
        reduceMotion = reduceMotion,
        modifier = modifier.testTag("forgot-pin-screen"),
    ) { isTablet ->
        ForgotPasswordStepIndicator(
            currentStep = stepNumber,
            totalSteps = 2,
            colors = colors,
        )
        Spacer(modifier = Modifier.height(16.dp))

        when (state.step) {
            ForgotPinStep.CODE -> {
                val showFailureRow = !state.failureMessage.isNullOrBlank()
                val isOwnerRecipient = state.recipient.trim().equals("OWNER", ignoreCase = true)
                val emailText = state.maskedEmail.ifBlank { "email akunmu" }

                AuthPageHeader(
                    title = "Masukkan kode",
                    isTablet = isTablet,
                    colors = colors,
                    subtitleContent = {
                        Text(
                            text = buildAnnotatedString {
                                if (isOwnerRecipient) {
                                    append("Dikirim ke email pemilik, ")
                                    withStyle(
                                        SpanStyle(
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.teks,
                                        )
                                    ) {
                                        append(emailText)
                                    }
                                    append(". Minta kodenya ke pemilik.")
                                } else {
                                    append("Dikirim ke ")
                                    withStyle(
                                        SpanStyle(
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.teks,
                                        )
                                    ) {
                                        append(emailText)
                                    }
                                    append(".")
                                }
                            },
                            style = loginTextStyle(
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.Normal,
                                color = colors.teksKedua,
                            ),
                            modifier = Modifier.testTag("forgot-pin-code-subtitle"),
                        )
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
                    testTagPrefix = "forgot-pin-otp",
                )

                Spacer(modifier = Modifier.height(12.dp))

                if (state.resendRemainingSeconds > 0) {
                    val countdown = ForgotPasswordValidatorAndErrorMapper.formatCountdown(
                        state.resendRemainingSeconds
                    )
                    Text(
                        text = "Kirim ulang kode dalam $countdown",
                        style = loginTextStyle(
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Normal,
                            color = colors.teksKedua,
                        ),
                        modifier = Modifier.testTag("forgot-pin-resend-countdown"),
                    )
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.testTag("forgot-pin-resend-row"),
                    ) {
                        Text(
                            text = "Belum dapat kode?",
                            style = loginTextStyle(
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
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
                                .testTag("forgot-pin-resend-button"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (state.isResending) "Mengirim…" else "Kirim ulang",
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
                            testTag = "forgot-pin-error",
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
                    testTag = "forgot-pin-code-submit",
                )
            }

            ForgotPinStep.NEW_PIN -> {
                val showFailureRow = !state.failureMessage.isNullOrBlank()

                AuthPageHeader(
                    title = "Buat PIN baru",
                    isTablet = isTablet,
                    colors = colors,
                    subtitleContent = {
                        Text(
                            text = "6 angka yang mudah kamu ingat.",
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

                PinCodeBoxes(
                    label = "PIN baru",
                    digits = state.newPinDigits,
                    onDigitsChanged = onNewPinDigitsChanged,
                    errorMessage = state.newPinError,
                    enabled = !isBusy,
                    isVisible = showPin,
                    focusRequesters = newPinFocusRequesters,
                    colors = colors,
                    reduceMotion = reduceMotion,
                    onComplete = {
                        confirmPinFocusRequesters.firstOrNull()?.requestFocus()
                    },
                    trailingActionLabel = if (showPin) "Sembunyikan" else "Tampilkan",
                    onTrailingActionClick = { showPin = !showPin },
                    trailingActionToggleState = showPin,
                    trailingActionTestTag = "forgot-pin-toggle-visibility",
                    digitAccessibilityPrefix = "PIN baru angka",
                    testTagPrefix = "forgot-pin-new",
                )

                Spacer(modifier = Modifier.height(16.dp))

                PinCodeBoxes(
                    label = "Ulangi PIN baru",
                    digits = state.confirmPinDigits,
                    onDigitsChanged = onConfirmPinDigitsChanged,
                    errorMessage = state.confirmPinError,
                    enabled = !isBusy,
                    isVisible = showPin,
                    focusRequesters = confirmPinFocusRequesters,
                    colors = colors,
                    reduceMotion = reduceMotion,
                    onComplete = null,
                    onImeDone = {
                        focusManager.clearFocus()
                        onSubmitNewPin()
                    },
                    bringIntoViewBottomExtra = if (showFailureRow) 120.dp else 88.dp,
                    digitAccessibilityPrefix = "Ulangi PIN angka",
                    testTagPrefix = "forgot-pin-confirm",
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
                            testTag = "forgot-pin-error",
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                } else {
                    Spacer(modifier = Modifier.height(24.dp))
                }

                LoginPrimaryButton(
                    text = "Simpan PIN",
                    isLoading = state.isLoading,
                    loadingText = "Menyimpan…",
                    isSuccess = false,
                    successText = "",
                    colors = colors,
                    reduceMotion = reduceMotion,
                    onClick = {
                        focusManager.clearFocus()
                        onSubmitNewPin()
                    },
                    testTag = "forgot-pin-submit",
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
                        onClick = onBackToPin,
                    )
                    .padding(horizontal = 12.dp)
                    .testTag("forgot-pin-back"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (state.fromProfile) "Kembali ke profil" else "Kembali ke PIN",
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

@Preview(name = "Lupa PIN 1 - HP (390x844)", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
fun ForgotPinStep1PhonePreview() {
    DagaraTheme {
        ForgotPinContent(
            state = ForgotPinUiState(
                isActive = true,
                step = ForgotPinStep.CODE,
                maskedEmail = "h•••@usaha.id",
                recipient = "SELF",
                codeDigits = listOf("2", "4", "6", "", "", ""),
                resendRemainingSeconds = 59,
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

@Preview(name = "Lupa PIN 1 - Kasir Gelap Tablet (1024x768)", widthDp = 1024, heightDp = 768, showBackground = true)
@Composable
fun ForgotPinStep1CashierDarkTabletPreview() {
    DagaraTheme(darkTheme = true) {
        ForgotPinContent(
            state = ForgotPinUiState(
                isActive = true,
                step = ForgotPinStep.CODE,
                maskedEmail = "h•••@usaha.id",
                recipient = "OWNER",
                codeDigits = listOf("2", "4", "", "", "", ""),
                resendRemainingSeconds = 0,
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

@Preview(name = "Lupa PIN 2 - PIN Baru HP (390x844)", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
fun ForgotPinStep2PhonePreview() {
    DagaraTheme {
        ForgotPinContent(
            state = ForgotPinUiState(
                isActive = true,
                step = ForgotPinStep.NEW_PIN,
                newPinDigits = listOf("1", "3", "5", "7", "9", "0"),
                confirmPinDigits = listOf("1", "3", "", "", "", ""),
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
