package id.dagara.app.ui.auth

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import id.dagara.app.data.validation.CredentialValidator
import id.dagara.app.ui.theme.DagaraTheme

private val FORGOT_EMAIL_REGEX = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

@Composable
fun ForgotPasswordScreen(
    viewModel: AuthViewModel,
    initialEmail: String = "",
    onBackToLogin: () -> Unit,
) {
    val state by viewModel.forgotPasswordState.collectAsState()

    DisposableEffect(Unit) {
        onDispose {
            viewModel.resetForgotPasswordState()
        }
    }

    ForgotPasswordContent(
        state = state,
        initialEmail = initialEmail,
        onRequestOtp = { email -> viewModel.requestForgotPasswordOtp(email) },
        onSubmitResetOtp = { email, otp, newPassword, confirmPassword ->
            viewModel.submitResetPasswordOtp(
                email = email,
                code = otp,
                newPassword = newPassword,
                confirmPassword = confirmPassword,
            )
        },
        onBackToLogin = onBackToLogin,
    )
}

@Composable
internal fun ForgotPasswordContent(
    state: ForgotPasswordState,
    initialEmail: String = "",
    onRequestOtp: (String) -> Unit,
    onSubmitResetOtp: (email: String, otp: String, newPassword: String, confirmPassword: String) -> Unit,
    onBackToLogin: () -> Unit,
) {
    val colors = rememberLoginColors()
    val reduceMotion = rememberAuthReduceMotion()
    val focusManager = LocalFocusManager.current

    var email by rememberSaveable(initialEmail) { mutableStateOf(initialEmail) }
    var otpCode by rememberSaveable { mutableStateOf("") }
    var newPassword by rememberSaveable { mutableStateOf("") }
    var confirmPassword by rememberSaveable { mutableStateOf("") }
    var newPasswordVisible by rememberSaveable { mutableStateOf(false) }
    var confirmPasswordVisible by rememberSaveable { mutableStateOf(false) }

    var emailFieldError by rememberSaveable { mutableStateOf<String?>(null) }
    var otpFieldError by rememberSaveable { mutableStateOf<String?>(null) }
    var newPasswordFieldError by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmPasswordFieldError by rememberSaveable { mutableStateOf<String?>(null) }

    val emailFocus = remember { FocusRequester() }
    val otpFocus = remember { FocusRequester() }
    val newPasswordFocus = remember { FocusRequester() }
    val confirmPasswordFocus = remember { FocusRequester() }

    val isLoading = state is ForgotPasswordState.Loading

    fun submitEmailStep() {
        if (isLoading) return
        val trimmed = email.trim()
        val error = when {
            trimmed.isEmpty() -> LoginValidatorAndErrorMapper.ERROR_REQUIRED
            !FORGOT_EMAIL_REGEX.matches(trimmed) -> LoginValidatorAndErrorMapper.ERROR_INVALID_EMAIL
            else -> null
        }
        if (error != null) {
            emailFieldError = error
            emailFocus.requestFocus()
            return
        }
        emailFieldError = null
        focusManager.clearFocus()
        onRequestOtp(trimmed)
    }

    fun submitOtpStep(targetEmail: String) {
        if (isLoading) return
        val trimmedOtp = otpCode.trim()
        val otpErr = when {
            trimmedOtp.isEmpty() -> LoginValidatorAndErrorMapper.ERROR_REQUIRED
            trimmedOtp.length != 6 || trimmedOtp.any { !it.isDigit() } -> "Kode OTP harus 6 digit angka."
            else -> null
        }
        val passErr = when {
            newPassword.isBlank() -> LoginValidatorAndErrorMapper.ERROR_REQUIRED
            newPassword.length < CredentialValidator.PASSWORD_MIN_LENGTH ->
                "Minimal ${CredentialValidator.PASSWORD_MIN_LENGTH} karakter."
            newPassword.length > CredentialValidator.PASSWORD_MAX_LENGTH ->
                LoginValidatorAndErrorMapper.ERROR_PASSWORD_MAX
            else -> null
        }
        val confirmErr = when {
            confirmPassword.isBlank() -> LoginValidatorAndErrorMapper.ERROR_REQUIRED
            confirmPassword != newPassword -> "Konfirmasi kata sandi tidak cocok."
            else -> null
        }
        otpFieldError = otpErr
        newPasswordFieldError = passErr
        confirmPasswordFieldError = confirmErr

        when {
            otpErr != null -> otpFocus.requestFocus()
            passErr != null -> newPasswordFocus.requestFocus()
            confirmErr != null -> confirmPasswordFocus.requestFocus()
            else -> {
                focusManager.clearFocus()
                onSubmitResetOtp(targetEmail, trimmedOtp, newPassword, confirmPassword)
            }
        }
    }

    AuthAdaptiveBrandLayout(
        brandHeadline = "Catatan dagang tokomu, rapi setiap hari.",
        colors = colors,
        toast = null,
        onDismissToast = {},
        reduceMotion = reduceMotion,
    ) { isTablet ->
        if (state !is ForgotPasswordState.ResetSuccess) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(
                        enabled = !isLoading,
                        role = Role.Button,
                        onClick = onBackToLogin,
                    )
                    .semantics { contentDescription = "Kembali" }
                    .testTag("forgot-password-back-icon"),
                contentAlignment = Alignment.CenterStart,
            ) {
                BackArrowStrokeIcon(color = colors.teks)
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        when (state) {
            is ForgotPasswordState.OtpStep -> {
                AuthPageHeader(
                    title = "Masukkan kode OTP",
                    isTablet = isTablet,
                    colors = colors,
                    subtitleContent = {
                        Text(
                            text = state.notice,
                            style = loginTextStyle(
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.Normal,
                                color = colors.teksKedua,
                            ),
                        )
                    },
                )

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Email: ${state.email}",
                    style = loginTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.teksKedua,
                    ),
                )
                Spacer(modifier = Modifier.height(24.dp))

                LoginInputField(
                    label = "Kode OTP 6 digit",
                    value = otpCode,
                    onValueChange = { input ->
                        otpCode = input.filter(Char::isDigit).take(6)
                        otpFieldError = null
                    },
                    placeholder = "123456",
                    errorMessage = otpFieldError,
                    enabled = !isLoading,
                    colors = colors,
                    reduceMotion = reduceMotion,
                    contentType = ContentType.SmsOtpCode,
                    focusRequester = otpFocus,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.NumberPassword,
                        imeAction = ImeAction.Next,
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { newPasswordFocus.requestFocus() },
                    ),
                    testTag = "forgot-password-otp",
                )

                Spacer(modifier = Modifier.height(LoginDimens.jarakAntarKolom))

                LoginInputField(
                    label = "Kata sandi baru",
                    value = newPassword,
                    onValueChange = {
                        newPassword = it
                        newPasswordFieldError = null
                    },
                    placeholder = "",
                    errorMessage = newPasswordFieldError,
                    hintText = "Minimal 8 karakter.",
                    enabled = !isLoading,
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

                Spacer(modifier = Modifier.height(LoginDimens.jarakAntarKolom))

                val serverError = state.error

                LoginInputField(
                    label = "Konfirmasi kata sandi baru",
                    value = confirmPassword,
                    onValueChange = {
                        confirmPassword = it
                        confirmPasswordFieldError = null
                    },
                    placeholder = "",
                    errorMessage = confirmPasswordFieldError,
                    enabled = !isLoading,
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
                        onDone = { submitOtpStep(state.email) },
                    ),
                    testTag = "forgot-password-confirm",
                    bringIntoViewBottomExtra = if (!serverError.isNullOrBlank()) 120.dp else 88.dp,
                )

                if (!serverError.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(16.dp))
                    LoginMessageRow(
                        message = serverError,
                        color = colors.salah,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        testTag = "forgot-password-error",
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                } else {
                    Spacer(modifier = Modifier.height(24.dp))
                }

                LoginPrimaryButton(
                    text = "Simpan kata sandi baru",
                    isLoading = isLoading,
                    loadingText = "Menyimpan…",
                    isSuccess = false,
                    successText = "",
                    colors = colors,
                    reduceMotion = reduceMotion,
                    onClick = { submitOtpStep(state.email) },
                    testTag = "forgot-password-reset-submit",
                )
            }

            is ForgotPasswordState.ResetSuccess -> {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(colors.panelMerek),
                    contentAlignment = Alignment.Center,
                ) {
                    CheckStrokeIcon(
                        color = Color(0xFFF4F1EA),
                        size = 28.dp,
                        strokeWidth = 2.4f,
                    )
                }
                Spacer(modifier = Modifier.height(24.dp))
                Text(
                    text = "Kata sandi diperbarui",
                    style = loginTextStyle(
                        fontSize = if (isTablet) 32.sp else 28.sp,
                        lineHeight = if (isTablet) 40.sp else 36.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.teks,
                        letterSpacing = (-0.02).em,
                    ),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = state.message,
                    style = loginTextStyle(
                        fontSize = if (isTablet) 16.sp else 15.sp,
                        lineHeight = if (isTablet) 24.sp else 22.sp,
                        fontWeight = FontWeight.Normal,
                        color = colors.teksKedua,
                    ),
                )
                Spacer(modifier = Modifier.height(32.dp))
                LoginPrimaryButton(
                    text = "Masuk sekarang",
                    isLoading = false,
                    loadingText = "",
                    isSuccess = false,
                    successText = "",
                    colors = colors,
                    reduceMotion = reduceMotion,
                    onClick = onBackToLogin,
                    testTag = "forgot-password-done-login",
                )
            }

            else -> {
                AuthPageHeader(
                    title = "Lupa kata sandi",
                    isTablet = isTablet,
                    colors = colors,
                    subtitleContent = {
                        Text(
                            text = "Khusus pemilik usaha. Kami akan mengirim kode OTP 6 digit ke email kamu.",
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

                val errMsg = (state as? ForgotPasswordState.Error)?.message

                LoginInputField(
                    label = "Email",
                    value = email,
                    onValueChange = {
                        email = it
                        emailFieldError = null
                    },
                    placeholder = "nama@usaha.id",
                    errorMessage = emailFieldError,
                    enabled = !isLoading,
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
                        onDone = { submitEmailStep() },
                    ),
                    testTag = "forgot-password-email",
                    bringIntoViewBottomExtra = if (!errMsg.isNullOrBlank()) 120.dp else 88.dp,
                )

                if (!errMsg.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(16.dp))
                    LoginMessageRow(
                        message = errMsg,
                        color = colors.salah,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        testTag = "forgot-password-error",
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                } else {
                    Spacer(modifier = Modifier.height(24.dp))
                }

                LoginPrimaryButton(
                    text = "Kirim kode OTP",
                    isLoading = isLoading,
                    loadingText = "Mengirim…",
                    isSuccess = false,
                    successText = "",
                    colors = colors,
                    reduceMotion = reduceMotion,
                    onClick = { submitEmailStep() },
                    testTag = "forgot-password-request-otp",
                )
            }
        }

        if (state !is ForgotPasswordState.ResetSuccess) {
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
                            enabled = !isLoading,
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
                        text = "Kembali ke masuk",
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
}

@Composable
private fun BackArrowStrokeIcon(color: Color) {
    val path = remember { PathParser().parsePathString("M19 12H5M12 19l-7-7 7-7").toPath() }
    Canvas(modifier = Modifier.size(24.dp)) {
        val scale = size.width / 24f
        val stroke = Stroke(width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        withTransform({ scale(scale, scale, Offset.Zero) }) {
            drawPath(path = path, color = color, style = stroke)
        }
    }
}

@Preview(name = "Lupa Sandi - HP (390x844)", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
fun ForgotPasswordPhonePreview() {
    DagaraTheme {
        ForgotPasswordContent(
            state = ForgotPasswordState.EnterEmail,
            onRequestOtp = {},
            onSubmitResetOtp = { _, _, _, _ -> },
            onBackToLogin = {},
        )
    }
}

@Preview(name = "Lupa Sandi - OTP Tablet (1024x768)", widthDp = 1024, heightDp = 768, showBackground = true)
@Composable
fun ForgotPasswordOtpTabletPreview() {
    DagaraTheme {
        ForgotPasswordContent(
            state = ForgotPasswordState.OtpStep(
                email = "owner@usaha.id",
                notice = "Kode OTP 6 digit telah dikirim ke email kamu.",
            ),
            onRequestOtp = {},
            onSubmitResetOtp = { _, _, _, _ -> },
            onBackToLogin = {},
        )
    }
}
