package id.dagara.app.ui.auth

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.auth.components.CodeBoxStyle
import id.dagara.app.ui.auth.components.OtpCodeBoxes
import id.dagara.app.ui.auth.components.OtpCodeLogic
import id.dagara.app.ui.auth.components.PinCodeBoxes
import id.dagara.app.ui.auth.pin.PinRecoveryLayout
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors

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

    val isCodeStep = state.step == ForgotPinStep.CODE
    PinRecoveryLayout(
        step = if (isCodeStep) 1 else 2,
        title = if (isCodeStep) "Masukkan kode" else "Buat PIN baru",
        subtitle = if (isCodeStep) codeSubtitle(state, colors) else AnnotatedString("6 angka yang mudah kamu ingat."),
        colors = colors,
        reduceMotion = reduceMotion,
        modifier = modifier.testTag("forgot-pin-screen"),
    ) {
        val hasFailure = !state.failureMessage.isNullOrBlank()
        if (isCodeStep) {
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
                bringIntoViewBottomExtra = if (hasFailure) 164.dp else 134.dp,
                testTagPrefix = "forgot-pin-otp",
                style = RecoveryBoxStyle,
            )
            ResendRow(state, isEnabled = !isBusy, colors = colors, onResendCode = onResendCode)
            FailureOrGap(state.failureMessage, gap = 10.dp, failureTop = 2.dp, colors = colors, reduceMotion = reduceMotion)
            RecoveryButton("Lanjut", "Memeriksa…", state.isLoading, colors, reduceMotion, "forgot-pin-code-submit") {
                focusManager.clearFocus()
                onSubmitCode()
            }
        } else {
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
                onComplete = { confirmPinFocusRequesters.firstOrNull()?.requestFocus() },
                trailingActionLabel = if (showPin) "Sembunyikan" else "Tampilkan",
                onTrailingActionClick = { showPin = !showPin },
                trailingActionToggleState = showPin,
                trailingActionTestTag = "forgot-pin-toggle-visibility",
                digitAccessibilityPrefix = "PIN baru angka",
                testTagPrefix = "forgot-pin-new",
                style = RecoveryBoxStyle,
            )
            Spacer(modifier = Modifier.height(20.dp))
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
                onImeDone = {
                    focusManager.clearFocus()
                    onSubmitNewPin()
                },
                bringIntoViewBottomExtra = if (hasFailure) 124.dp else 92.dp,
                digitAccessibilityPrefix = "Ulangi PIN angka",
                testTagPrefix = "forgot-pin-confirm",
                style = RecoveryBoxStyle,
            )
            FailureOrGap(state.failureMessage, gap = 24.dp, failureTop = 16.dp, colors = colors, reduceMotion = reduceMotion)
            RecoveryButton("Simpan PIN", "Menyimpan…", state.isLoading, colors, reduceMotion, "forgot-pin-submit") {
                focusManager.clearFocus()
                onSubmitNewPin()
            }
        }
        RecoveryLink(
            label = if (state.fromProfile) "Kembali ke profil" else "Kembali ke PIN",
            isEnabled = !isBusy,
            colors = colors,
            testTag = "forgot-pin-back",
            onClick = onBackToPin,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 2.dp),
        )
    }
}

private fun codeSubtitle(state: ForgotPinUiState, colors: DagaraColorTokens): AnnotatedString = buildAnnotatedString {
    append(if (state.isSentToOwner) "Dikirim ke email pemilik, " else "Dikirim ke ")
    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = colors.teks)) { append(state.maskedEmail.ifBlank { "email akunmu" }) }
    append(if (state.isSentToOwner) ". Minta kodenya ke pemilik." else ".")
}

/** Tingginya tetap, jadi tombol di bawahnya tidak bergeser saat hitung mundurnya habis. */
@Composable
private fun ResendRow(state: ForgotPinUiState, isEnabled: Boolean, colors: DagaraColorTokens, onResendCode: () -> Unit) {
    val textStyle = loginTextStyle(14.sp, 20.sp, color = colors.teksKedua, tabularNumbers = true)
    Row(modifier = Modifier.heightIn(min = 48.dp).testTag("forgot-pin-resend-row"), verticalAlignment = Alignment.CenterVertically) {
        if (state.resendRemainingSeconds > 0) {
            val countdown = ForgotPasswordValidatorAndErrorMapper.formatCountdown(state.resendRemainingSeconds)
            Text("Kirim ulang kode dalam $countdown", style = textStyle, modifier = Modifier.testTag("forgot-pin-resend-countdown"))
        } else {
            Text("Belum dapat kode?", style = textStyle)
            RecoveryLink(if (state.isResending) "Mengirim…" else "Kirim ulang", isEnabled, colors, "forgot-pin-resend-button", onResendCode, horizontalPadding = 6.dp)
        }
    }
}

/** Jarak ke tombol, atau baris gagal dengan 16 di atas dan di bawahnya. */
@Composable
private fun FailureOrGap(message: String?, gap: Dp, failureTop: Dp, colors: DagaraColorTokens, reduceMotion: Boolean) {
    if (message.isNullOrBlank()) {
        Spacer(modifier = Modifier.height(gap))
        return
    }
    AnimatedVisibility(visible = true, enter = fadeIn(tween(durationMillis = if (reduceMotion) 0 else 150))) {
        LoginMessageRow(
            message = message,
            color = colors.salah,
            modifier = Modifier.padding(top = failureTop, bottom = 16.dp).semantics { liveRegion = LiveRegionMode.Polite },
            testTag = "forgot-pin-error",
        )
    }
}

@Composable
private fun RecoveryButton(
    label: String,
    loadingLabel: String,
    isLoading: Boolean,
    colors: DagaraColorTokens,
    reduceMotion: Boolean,
    testTag: String,
    onClick: () -> Unit,
) = LoginPrimaryButton(
    text = label,
    isLoading = isLoading,
    loadingText = loadingLabel,
    isSuccess = false,
    successText = "",
    colors = colors,
    reduceMotion = reduceMotion,
    onClick = onClick,
    testTag = testTag,
    style = PrimaryButtonStyle(colors.tombolHijau, colors.tombolHijauTekan, colors.teksTombolHijau, height = 52.dp, radius = 12.dp, fontWeight = FontWeight.Bold),
)

@Composable
private fun RecoveryLink(
    label: String,
    isEnabled: Boolean,
    colors: DagaraColorTokens,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 12.dp,
) {
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = isEnabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = horizontalPadding)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = loginTextStyle(14.sp, 20.sp, FontWeight.SemiBold, colors.tautan))
    }
}

private val RecoveryBoxStyle = CodeBoxStyle(radius = 12.dp, focusedBorder = 2.dp, labelWeight = FontWeight.SemiBold)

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
