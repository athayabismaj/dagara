package id.dagara.app.ui.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import id.dagara.app.BuildConfig
import id.dagara.app.data.local.isolation.TenantIsolationResult
import id.dagara.app.data.remote.DevServerConfigStore
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors

private const val LOGIN_BRAND_HEADLINE = "Catatan dagang tokomu, rapi setiap hari."
internal const val CASHIER_FORGOT_PASSWORD_MESSAGE = "Minta pemilik mengatur ulang sandi"

@Immutable
data class LoginAlertState(
    val type: AlertType,
    val title: String,
    val message: String,
    val actionLabel: String? = null,
)

@Immutable
data class LoginUiState(
    val initialUsername: String = "",
    val initialPassword: String = "",
    val initialTenantCode: String = "",
    val loginMode: LoginMode = LoginMode.OWNER,
    val showModeSelector: Boolean = true,
    val isLoading: Boolean = false,
    val isSuccess: Boolean = false,
    val usernameError: String? = null,
    val passwordError: String? = null,
    val tenantCodeError: String? = null,
    val failureMessage: String? = null,
    val isUsernameError: Boolean = !usernameError.isNullOrBlank(),
    val isPasswordError: Boolean = !passwordError.isNullOrBlank(),
    val isTenantCodeError: Boolean = !tenantCodeError.isNullOrBlank(),
    val alert: LoginAlertState? = null,
    val showDevServerButton: Boolean = false,
)

@Composable
fun LoginScreen(
    viewModel: AuthViewModel,
    onLoginSuccess: (role: String, name: String) -> Unit,
    onNavigateToTenantSelection: () -> Unit = {},
    onNavigateToForgotPassword: (String) -> Unit = {},
    devServerConfigStore: DevServerConfigStore? = null,
    onSyncFirstForIsolation: (() -> Unit)? = null,
    onNavigateToRegister: (() -> Unit)? = null,
) {
    val authState by viewModel.authState.collectAsState()
    val loginMode by viewModel.loginMode.collectAsState()
    val lastCashierTenantCode by viewModel.lastCashierTenantCode.collectAsState()
    val loginNotice by viewModel.loginNotice.collectAsState()

    var showDevServerDialog by remember { mutableStateOf(false) }
    var blockedForRecovery by remember { mutableStateOf<TenantIsolationResult.Blocked?>(null) }
    var lastSubmittedTenantCode by rememberSaveable { mutableStateOf("") }
    var lastSubmittedUsername by rememberSaveable { mutableStateOf("") }
    var lastSubmittedPassword by rememberSaveable { mutableStateOf("") }
    var toastState by remember { mutableStateOf<LoginToastMessage?>(null) }
    var nextToastId by remember { mutableLongStateOf(1L) }

    fun showToast(message: String, tone: LoginToastTone) {
        toastState = LoginToastMessage(
            id = nextToastId++,
            message = message,
            tone = tone,
        )
    }

    LaunchedEffect(Unit) {
        viewModel.loadRememberedLoginPreferences()
    }

    LaunchedEffect(loginNotice) {
        val notice = loginNotice
        if (!notice.isNullOrBlank()) {
            showToast(notice, LoginToastTone.SUCCESS)
        }
    }

    LaunchedEffect(authState) {
        when (val st = authState) {
            is AuthState.Success -> {
                onLoginSuccess(st.role, st.name)
                viewModel.resetState()
            }
            is AuthState.TenantSelectionRequired -> {
                onNavigateToTenantSelection()
            }
            else -> Unit
        }
    }

    val errorState = authState as? AuthState.Error
    val failureMessage = when {
        errorState == null -> null
        errorState.isFailureBanner -> errorState.message
        errorState.tenantCodeError == null &&
            errorState.usernameError == null &&
            errorState.passwordError == null -> errorState.message
        else -> null
    }

    LoginContent(
        state = LoginUiState(
            initialTenantCode = lastCashierTenantCode,
            loginMode = loginMode,
            showModeSelector = true,
            isLoading = authState is AuthState.Loading,
            isSuccess = authState is AuthState.Success,
            usernameError = if (errorState?.isFailureBanner == true) null else errorState?.usernameError,
            passwordError = if (errorState?.isFailureBanner == true) null else errorState?.passwordError,
            tenantCodeError = if (errorState?.isFailureBanner == true) null else errorState?.tenantCodeError,
            failureMessage = failureMessage,
            showDevServerButton = BuildConfig.DEBUG && devServerConfigStore?.isRuntimeOverrideEnabled == true,
        ),
        onLogin = { username, password ->
            lastSubmittedUsername = username.trim()
            lastSubmittedPassword = password
            viewModel.loginOwner(lastSubmittedUsername, lastSubmittedPassword)
        },
        onSubmitWithMode = { mode, tenantCode, username, password ->
            lastSubmittedTenantCode = tenantCode.trim()
            lastSubmittedUsername = username.trim()
            lastSubmittedPassword = password
            when (mode) {
                LoginMode.OWNER -> viewModel.loginOwner(lastSubmittedUsername, lastSubmittedPassword)
                LoginMode.CASHIER -> viewModel.loginCashier(lastSubmittedTenantCode, lastSubmittedUsername, lastSubmittedPassword)
            }
        },
        onModeSelected = viewModel::setLoginMode,
        onForgot = {
            if (loginMode == LoginMode.OWNER) {
                onNavigateToForgotPassword(lastSubmittedUsername.trim())
            } else {
                showToast(CASHIER_FORGOT_PASSWORD_MESSAGE, LoginToastTone.INFO)
            }
        },
        onRetry = {
            if (lastSubmittedUsername.isNotEmpty() || lastSubmittedPassword.isNotEmpty()) {
                when (loginMode) {
                    LoginMode.OWNER -> viewModel.loginOwner(lastSubmittedUsername, lastSubmittedPassword)
                    LoginMode.CASHIER -> viewModel.loginCashier(lastSubmittedTenantCode, lastSubmittedUsername, lastSubmittedPassword)
                }
            } else {
                viewModel.resetState()
            }
        },
        onTenantCodeChanged = { viewModel.onTenantCodeChanged() },
        onUsernameChanged = {
            lastSubmittedUsername = it
            viewModel.onLoginInputChanged(isUsername = true)
        },
        onPasswordChanged = { viewModel.onLoginInputChanged(isUsername = false) },
        onDevServerClick = { showDevServerDialog = true },
        onRegisterClick = onNavigateToRegister,
        externalToast = toastState,
        onDismissExternalToast = {
            toastState = null
            if (!loginNotice.isNullOrBlank()) {
                viewModel.clearLoginNotice()
            }
        },
    )

    val blockedState = (authState as? AuthState.IsolationBlocked)?.blocked
    if (blockedState != null && blockedForRecovery == null) {
        TenantIsolationBlockedDialog(
            blocked = blockedState,
            onSyncFirstClick = onSyncFirstForIsolation,
            onExportAndClearClick = { blockedForRecovery = blockedState },
            onDismiss = { viewModel.resetState() },
        )
    }

    blockedForRecovery?.let { targetBlocked ->
        TenantRecoveryEscapeHatchDialog(
            blocked = targetBlocked,
            onCompleted = {
                blockedForRecovery = null
                viewModel.resetState()
            },
            onDismiss = {
                blockedForRecovery = null
            },
        )
    }

    if (BuildConfig.DEBUG && showDevServerDialog && devServerConfigStore?.isRuntimeOverrideEnabled == true) {
        DevServerConfigDialog(
            store = devServerConfigStore,
            onDismiss = { showDevServerDialog = false },
        )
    }
}

@Composable
fun LoginScreen(
    state: LoginUiState,
    onLogin: (username: String, password: String) -> Unit,
    onForgot: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    onAlertDismiss: () -> Unit = {},
    onUsernameChanged: (String) -> Unit = {},
    onPasswordChanged: (String) -> Unit = {},
    onTenantCodeChanged: (String) -> Unit = {},
    onModeSelected: (LoginMode) -> Unit = {},
    onSubmitWithMode: ((LoginMode, String, String, String) -> Unit)? = null,
    onDevServerClick: () -> Unit = {},
    onRegisterClick: (() -> Unit)? = null,
) {
    LoginContent(
        state = state,
        onLogin = onLogin,
        onForgot = onForgot,
        onRetry = onRetry,
        onAlertDismiss = onAlertDismiss,
        modifier = modifier,
        onUsernameChanged = onUsernameChanged,
        onPasswordChanged = onPasswordChanged,
        onTenantCodeChanged = onTenantCodeChanged,
        onModeSelected = onModeSelected,
        onSubmitWithMode = onSubmitWithMode,
        onDevServerClick = onDevServerClick,
        onRegisterClick = onRegisterClick,
    )
}

@Composable
internal fun LoginContent(
    state: LoginUiState,
    onLogin: (username: String, password: String) -> Unit,
    onForgot: () -> Unit,
    onRetry: () -> Unit = {},
    onAlertDismiss: () -> Unit = {},
    modifier: Modifier = Modifier,
    onUsernameChanged: (String) -> Unit = {},
    onPasswordChanged: (String) -> Unit = {},
    onTenantCodeChanged: (String) -> Unit = {},
    onModeSelected: (LoginMode) -> Unit = {},
    onSubmitWithMode: ((LoginMode, String, String, String) -> Unit)? = null,
    onDevServerClick: () -> Unit = {},
    onRegisterClick: (() -> Unit)? = null,
    externalToast: LoginToastMessage? = null,
    onDismissExternalToast: () -> Unit = {},
    initialCapsLockOn: Boolean = false,
) {
    val colors = rememberDagaraColors()
    val reduceMotion = rememberAuthReduceMotion()
    val focusManager = LocalFocusManager.current

    var tenantCode by rememberSaveable(state.initialTenantCode) { mutableStateOf(state.initialTenantCode) }
    var username by rememberSaveable(state.initialUsername) { mutableStateOf(state.initialUsername) }
    var password by rememberSaveable(state.initialPassword) { mutableStateOf(state.initialPassword) }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    var capsLockOn by remember { mutableStateOf(initialCapsLockOn) }
    var submitAttemptCount by remember { mutableIntStateOf(0) }

    LaunchedEffect(state.initialTenantCode) {
        if (tenantCode.isBlank() && state.initialTenantCode.isNotBlank()) {
            tenantCode = state.initialTenantCode
        }
    }

    val tenantCodeFocusRequester = remember { FocusRequester() }
    val usernameFocusRequester = remember { FocusRequester() }
    val passwordFocusRequester = remember { FocusRequester() }

    val isCashierMode = state.showModeSelector && state.loginMode == LoginMode.CASHIER

    // Fokus otomatis ke kolom salah yang pertama setiap kali tombol Masuk ditekan dan ada error kolom
    LaunchedEffect(
        submitAttemptCount,
        state.tenantCodeError,
        state.usernameError,
        state.passwordError,
    ) {
        if (submitAttemptCount > 0) {
            when {
                isCashierMode && !state.tenantCodeError.isNullOrBlank() ->
                    tenantCodeFocusRequester.requestFocus()
                !state.usernameError.isNullOrBlank() ->
                    usernameFocusRequester.requestFocus()
                !state.passwordError.isNullOrBlank() ->
                    passwordFocusRequester.requestFocus()
            }
        }
    }

    val submitLogin = {
        if (!state.isLoading && !state.isSuccess) {
            submitAttemptCount++
            val validation = if (isCashierMode) {
                LoginValidatorAndErrorMapper.validateCashierInput(tenantCode, username, password)
            } else {
                LoginValidatorAndErrorMapper.validateOwnerInput(username, password)
            }
            if (!validation.isValid) {
                when (validation.firstInvalidField) {
                    LoginFieldKey.TENANT_CODE -> tenantCodeFocusRequester.requestFocus()
                    LoginFieldKey.USERNAME -> usernameFocusRequester.requestFocus()
                    LoginFieldKey.PASSWORD -> passwordFocusRequester.requestFocus()
                    null -> Unit
                }
            } else {
                focusManager.clearFocus()
            }
            if (onSubmitWithMode != null) {
                onSubmitWithMode(state.loginMode, tenantCode, username, password)
            } else {
                onLogin(username, password)
            }
        }
    }

    val alertToast = remember(state.alert) {
        state.alert?.let {
            LoginToastMessage(
                id = it.title.hashCode().toLong() + it.message.hashCode().toLong(),
                message = it.message.ifBlank { it.title },
                tone = if (it.type == AlertType.Success) LoginToastTone.SUCCESS else LoginToastTone.INFO,
            )
        }
    }
    val activeToast = externalToast ?: alertToast
    val dismissToast = {
        if (externalToast != null) {
            onDismissExternalToast()
        } else {
            onAlertDismiss()
        }
    }

    val effectiveFailure = state.failureMessage

    AuthAdaptiveBrandLayout(
        brandHeadline = LOGIN_BRAND_HEADLINE,
        colors = colors,
        toast = activeToast,
        onDismissToast = dismissToast,
        reduceMotion = reduceMotion,
        modifier = modifier,
        footerContent = if (state.showDevServerButton) {
            {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = !state.isLoading, onClick = onDevServerClick)
                            .padding(horizontal = 10.dp)
                            .testTag("login-dev-server-button"),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        DevGearIcon(color = colors.teksKedua)
                        Text(
                            text = "Pengaturan server dev",
                            style = loginTextStyle(
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.teksKedua,
                            ),
                        )
                    }
                }
            }
        } else {
            null
        },
    ) { isTablet ->
        AuthPageHeader(
            title = "Masuk ke akun",
            isTablet = isTablet,
            colors = colors,
            subtitleContent = if (LoginFeatureFlags.ENABLE_SELF_REGISTRATION) {
                {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.testTag("login-register-row"),
                    ) {
                        Text(
                            text = "Belum punya akun?",
                            style = loginTextStyle(
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.Normal,
                                color = colors.teksKedua,
                            ),
                        )
                        Text(
                            text = "Daftar",
                            style = loginTextStyle(
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.tautan,
                            ),
                            modifier = Modifier
                                .clickable(
                                    enabled = !state.isLoading && onRegisterClick != null,
                                    role = Role.Button,
                                    onClick = { onRegisterClick?.invoke() },
                                )
                                .padding(vertical = 2.dp)
                                .testTag("login-register-link"),
                        )
                    }
                }
            } else {
                null
            },
        )

        if (state.showModeSelector) {
            Spacer(modifier = Modifier.height(24.dp))
            LoginRoleSelector(
                selectedMode = state.loginMode,
                enabled = !state.isLoading && !state.isSuccess,
                colors = colors,
                reduceMotion = reduceMotion,
                onModeSelected = onModeSelected,
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        if (isCashierMode) {
            LoginInputField(
                label = "Kode usaha",
                value = tenantCode,
                onValueChange = {
                    tenantCode = it
                    onTenantCodeChanged(it)
                },
                placeholder = "demo",
                errorMessage = state.tenantCodeError,
                enabled = !state.isLoading && !state.isSuccess,
                colors = colors,
                reduceMotion = reduceMotion,
                contentType = ContentType.Username,
                focusRequester = tenantCodeFocusRequester,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Text,
                    imeAction = ImeAction.Next,
                ),
                keyboardActions = KeyboardActions(
                    onNext = { usernameFocusRequester.requestFocus() },
                ),
                testTag = "login-tenant-code-input",
            )
            Spacer(modifier = Modifier.height(LoginDimens.jarakAntarKolom))
        }

        LoginInputField(
            label = if (isCashierMode) "Nama pengguna" else "Email",
            value = username,
            onValueChange = {
                username = it
                onUsernameChanged(it)
            },
            placeholder = if (isCashierMode) "kasir1" else "nama@usaha.id",
            errorMessage = state.usernameError,
            enabled = !state.isLoading && !state.isSuccess,
            colors = colors,
            reduceMotion = reduceMotion,
            contentType = if (isCashierMode) ContentType.Username else ContentType.EmailAddress,
            focusRequester = usernameFocusRequester,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                keyboardType = if (isCashierMode) KeyboardType.Text else KeyboardType.Email,
                imeAction = ImeAction.Next,
            ),
            keyboardActions = KeyboardActions(
                onNext = { passwordFocusRequester.requestFocus() },
            ),
            testTag = "login-username-input",
        )

        Spacer(modifier = Modifier.height(LoginDimens.jarakAntarKolom))

        val showFailureRow = !effectiveFailure.isNullOrBlank()

        LoginInputField(
            label = "Kata sandi",
            value = password,
            onValueChange = {
                password = it
                onPasswordChanged(it)
            },
            placeholder = "",
            errorMessage = state.passwordError,
            enabled = !state.isLoading && !state.isSuccess,
            colors = colors,
            reduceMotion = reduceMotion,
            contentType = ContentType.Password,
            focusRequester = passwordFocusRequester,
            isPassword = true,
            passwordVisible = passwordVisible,
            onTogglePasswordVisibility = { passwordVisible = !passwordVisible },
            showCapsLockWarning = capsLockOn,
            onCapsLockStateChanged = { capsLockOn = it },
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(
                onDone = { submitLogin() },
            ),
            testTag = "login-password-input",
            toggleTestTag = "login-password-toggle",
            bringIntoViewBottomExtra = if (showFailureRow) 120.dp else 88.dp,
        )

        if (showFailureRow) {
            Spacer(modifier = Modifier.height(16.dp))
            AnimatedVisibility(
                visible = true,
                enter = fadeIn(tween(durationMillis = if (reduceMotion) 0 else 150)),
            ) {
                LoginMessageRow(
                    message = effectiveFailure.orEmpty(),
                    color = colors.salah,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    testTag = "login-failure-row",
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        } else {
            Spacer(modifier = Modifier.height(24.dp))
        }

        LoginPrimaryButton(
            text = "Masuk",
            isLoading = state.isLoading,
            loadingText = "Memeriksa…",
            isSuccess = state.isSuccess,
            successText = "Berhasil masuk",
            colors = colors,
            reduceMotion = reduceMotion,
            onClick = submitLogin,
            testTag = "login-submit-button",
        )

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
                        enabled = !state.isLoading && !state.isSuccess,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onForgot,
                    )
                    .padding(horizontal = 12.dp)
                    .testTag("login-forgot-password-link"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Lupa kata sandi?",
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

@Preview(name = "Login - HP Terang (390x844)", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
fun LoginPhoneDesignPreview() {
    DagaraTheme {
        LoginContent(
            state = LoginUiState(loginMode = LoginMode.CASHIER, initialTenantCode = "demo"),
            onLogin = { _, _ -> },
            onForgot = {},
        )
    }
}

@Preview(name = "Login - Tablet Tegak (820x1180)", widthDp = 820, heightDp = 1180, showBackground = true)
@Composable
fun LoginTabletPortraitDesignPreview() {
    DagaraTheme {
        LoginContent(
            state = LoginUiState(loginMode = LoginMode.OWNER),
            onLogin = { _, _ -> },
            onForgot = {},
        )
    }
}

@Preview(name = "Login - Tablet Mendatar (1180x820)", widthDp = 1180, heightDp = 820, showBackground = true)
@Composable
fun LoginTabletDesignPreview() {
    DagaraTheme {
        LoginContent(
            state = LoginUiState(loginMode = LoginMode.OWNER),
            onLogin = { _, _ -> },
            onForgot = {},
        )
    }
}

@Preview(name = "Login - HP Gagal (390x844)", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
fun LoginPhoneAlertErrorPreview() {
    DagaraTheme {
        LoginContent(
            state = LoginUiState(
                loginMode = LoginMode.OWNER,
                initialUsername = "owner@usaha.id",
                initialPassword = "salah",
                failureMessage = LoginValidatorAndErrorMapper.FAILURE_OWNER_CREDENTIALS,
            ),
            onLogin = { _, _ -> },
            onForgot = {},
        )
    }
}

@Preview(name = "Login - HP Salah Isi (390x844)", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
fun LoginPhoneKeyboardErrorPreview() {
    DagaraTheme {
        LoginContent(
            state = LoginUiState(
                loginMode = LoginMode.OWNER,
                initialUsername = "owner@usaha",
                initialPassword = "",
                usernameError = LoginValidatorAndErrorMapper.ERROR_INVALID_EMAIL,
                passwordError = LoginValidatorAndErrorMapper.ERROR_REQUIRED,
            ),
            onLogin = { _, _ -> },
            onForgot = {},
        )
    }
}

@Preview(name = "Login - HP Gelap (390x844)", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
fun LoginPhoneDarkPreview() {
    DagaraTheme(darkTheme = true) {
        LoginContent(
            state = LoginUiState(loginMode = LoginMode.CASHIER, initialTenantCode = "demo"),
            onLogin = { _, _ -> },
            onForgot = {},
        )
    }
}
