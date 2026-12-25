package id.dagara.app.ui.auth

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraSystemBarAppearance
import id.dagara.app.ui.theme.rememberDagaraColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal const val MaxPinLength = 6
private const val PIN_BRAND_HEADLINE = "Catatan dagang tokomu, rapi setiap hari."
internal const val PIN_LOCKOUT_EXPIRED_TOAST = "Silakan coba lagi."
internal const val PIN_LONG_PRESS_CLEAR_MS = 500L
internal const val PIN_ERROR_DOTS_DURATION_MS = 600L

internal fun canSubmitPin(pin: String, isVerifying: Boolean): Boolean =
    pin.length == MaxPinLength && pin.all(Char::isDigit) && !isVerifying

internal fun buildPinUserInitials(userName: String): String {
    val parts = userName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    val computed = when {
        parts.size >= 2 -> "${parts[0].first()}${parts[1].first()}"
        parts.size == 1 && parts[0].length >= 2 -> parts[0].take(2)
        parts.size == 1 -> parts[0].take(1)
        else -> "PT"
    }
    return computed.uppercase()
}

@Immutable
data class PinLogoutGuardInfo(
    val openCashSessionsCount: Int = 0,
    val unsyncedDataCount: Int = 0,
    val uncertainOrdersCount: Int = 0,
    val hasTenantIsolationData: Boolean = openCashSessionsCount > 0 || unsyncedDataCount > 0,
)

@Immutable
data class PinUiState(
    val userName: String = "Pemilik Toko",
    val userRoleLabel: String = "Pemilik",
    val isOwner: Boolean = true,
    val initials: String = "PT",
    val pin: String = "",
    val error: String? = null,
    val isLockedOut: Boolean = false,
    val lockoutSecondsRemaining: Long = 0L,
    val lockoutTotalSeconds: Long? = null,
    val isLoading: Boolean = false,
    val isSuccess: Boolean = false,
    val isSendingForgotPin: Boolean = false,
    val forgotPinCooldownSeconds: Long = 0L,
    val alert: LoginAlertState? = null,
    val logoutGuardInfo: PinLogoutGuardInfo = PinLogoutGuardInfo(),
)

@Composable
fun PinScreen(
    viewModel: AuthViewModel,
    userName: String,
    onUnlockSuccess: () -> Unit,
    onBackToLogin: () -> Unit,
    onForgotPin: () -> Unit = {},
    onBiometricClick: (() -> Unit)? = null,
    userRoleLabel: String = "Pemilik",
    isOwner: Boolean = true,
    showBackButton: Boolean = false,
    onBackClick: (() -> Unit)? = null,
    logoutGuardInfo: PinLogoutGuardInfo = PinLogoutGuardInfo(),
    onRefreshLogoutGuard: () -> Unit = {},
    forgotPinEntryState: ForgotPinEntryState = ForgotPinEntryState(),
    onConsumeForgotPinNotice: () -> Unit = {},
) {
    val unlockState by viewModel.unlockState.collectAsState()
    val pin by viewModel.pinInput.collectAsState()
    val pinNotice by viewModel.pinNotice.collectAsState()
    var alertDismissed by remember(unlockState) { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.refreshPersistedLockout()
    }

    LaunchedEffect(unlockState) {
        when (unlockState) {
            is UnlockState.Success -> {
                viewModel.forceClearUnlockState()
                onUnlockSuccess()
            }
            is UnlockState.ForceLogout -> {
                viewModel.forceClearUnlockState()
                onBackToLogin()
            }
            else -> Unit
        }
    }

    val displayName = userName.trim().ifBlank { "Pemilik Toko" }
    val lockedOutState = unlockState as? UnlockState.LockedOut
    val errorState = unlockState as? UnlockState.Error
    val wrongPinState = unlockState as? UnlockState.WrongPin
    val networkAlert = if (!alertDismissed && errorState?.isNetworkError == true) {
        LoginAlertState(
            type = AlertType.Error,
            title = "Tidak dapat terhubung",
            message = errorState.message,
            actionLabel = if (errorState.isOfflineVerifierRequired) null else "Coba lagi",
        )
    } else {
        null
    }

    val pinFieldError = when {
        lockedOutState != null -> null
        wrongPinState != null -> formatWrongPinPolicyMessage(wrongPinState.attemptsLeft)
        errorState != null && !errorState.isNetworkError ->
            if (errorState.isInvalidPinError) "PIN salah." else errorState.message
        else -> null
    }

    val externalToastMessage = pinNotice ?: forgotPinEntryState.noticeMessage
    val externalToastIsSuccess = pinNotice != null
    val externalToastKey = if (pinNotice != null) "pin:$pinNotice" else "forgot:${forgotPinEntryState.noticeId}:${forgotPinEntryState.noticeMessage}"

    PinScreen(
        state = PinUiState(
            userName = displayName,
            userRoleLabel = userRoleLabel,
            isOwner = isOwner,
            initials = buildPinUserInitials(displayName),
            pin = pin,
            error = pinFieldError,
            isLockedOut = lockedOutState != null,
            lockoutSecondsRemaining = lockedOutState?.remainingSeconds ?: 0L,
            lockoutTotalSeconds = lockedOutState?.totalLockoutSeconds,
            isLoading = unlockState is UnlockState.Loading,
            isSuccess = unlockState is UnlockState.Success,
            isSendingForgotPin = forgotPinEntryState.isRequestingCode,
            forgotPinCooldownSeconds = forgotPinEntryState.cooldownRemainingSeconds.toLong(),
            alert = networkAlert,
            logoutGuardInfo = logoutGuardInfo,
        ),
        onDigit = { digit -> viewModel.onDigit(digit) },
        onBackspace = { viewModel.onBackspace() },
        onComplete = { _ -> },
        onSwitchAccount = onBackToLogin,
        onRetry = {
            alertDismissed = false
            viewModel.retryLastPin()
        },
        onForgotPin = onForgotPin,
        onAlertDismiss = { alertDismissed = true },
        onBiometricClick = onBiometricClick,
        showBackButton = showBackButton,
        onBackClick = onBackClick,
        onClearAll = { viewModel.clearPinInput() },
        onResetUserInput = {
            viewModel.clearPinInput()
            viewModel.resetUnlockState()
        },
        onRequestLogoutGuardRefresh = onRefreshLogoutGuard,
        externalNotice = externalToastMessage,
        externalNoticeKey = externalToastKey,
        externalNoticeIsSuccess = externalToastIsSuccess,
        onConsumeExternalNotice = {
            if (pinNotice != null) {
                viewModel.clearPinNotice()
            } else {
                onConsumeForgotPinNotice()
            }
        },
    )
}

internal fun formatWrongPinPolicyMessage(attemptsLeft: Int?): String =
    if (attemptsLeft != null && attemptsLeft in 1..2) {
        "PIN salah. Sisa $attemptsLeft percobaan."
    } else {
        "PIN salah."
    }

internal fun formatPinLockoutMessage(
    lockedUntilEpochMillis: Long,
    remainingSeconds: Long,
    zoneId: ZoneId = ZoneId.of("Asia/Jakarta"),
): String {
    val countdown = formatPinLockoutCountdown(remainingSeconds)
    if (lockedUntilEpochMillis <= 0L) {
        return "Terlalu banyak percobaan · $countdown"
    }
    val timeText = Instant.ofEpochMilli(lockedUntilEpochMillis)
        .atZone(zoneId)
        .toLocalTime()
        .format(DateTimeFormatter.ofPattern("HH:mm:ss"))
    return "PIN terkunci hingga $timeText · $countdown"
}

internal fun formatPinLockoutCountdown(seconds: Long): String {
    val safeSeconds = seconds.coerceAtLeast(0L)
    val mins = safeSeconds / 60L
    val secs = safeSeconds % 60L
    return String.format(java.util.Locale.US, "%02d:%02d", mins, secs)
}

private val LockoutProgressTiersSeconds = longArrayOf(30L, 60L, 300L, 900L, 1800L)

internal fun resolveLockoutProgressTotalSeconds(
    remainingSeconds: Long,
    maxObservedSeconds: Long,
): Long {
    val safeRemaining = remainingSeconds.coerceAtLeast(1L)
    val baseMax = maxOf(safeRemaining, maxObservedSeconds)
    return LockoutProgressTiersSeconds.firstOrNull { it >= baseMax } ?: baseMax
}

@Composable
fun PinScreen(
    state: PinUiState,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onComplete: (String) -> Unit,
    onSwitchAccount: () -> Unit,
    onRetry: () -> Unit = {},
    onForgotPin: () -> Unit = {},
    onAlertDismiss: () -> Unit = {},
    onBiometricClick: (() -> Unit)? = null,
    showBackButton: Boolean = false,
    onBackClick: (() -> Unit)? = null,
    onClearAll: (() -> Unit)? = null,
    onResetUserInput: (() -> Unit)? = null,
    onRequestLogoutGuardRefresh: () -> Unit = {},
    initialDropdownExpanded: Boolean = false,
    initialShowSwitchConfirm: Boolean = false,
    isReduceMotionEnabled: Boolean = false,
    externalNotice: String? = null,
    externalNoticeKey: String = "",
    externalNoticeIsSuccess: Boolean = false,
    onConsumeExternalNotice: () -> Unit = {},
) {
    val colors = rememberDagaraColors()
    val reduceMotion = rememberAuthReduceMotion() || isReduceMotionEnabled

    DagaraSystemBarAppearance(
        lightStatusBars = !colors.isDark,
        lightNavigationBars = !colors.isDark,
    )

    var toast by remember { mutableStateOf<LoginToastMessage?>(null) }
    var toastSeq by remember { mutableLongStateOf(0L) }
    var dropdownExpanded by remember { mutableStateOf(initialDropdownExpanded) }
    var showSwitchConfirmDialog by remember { mutableStateOf(initialShowSwitchConfirm) }
    var wasLockedOut by remember { mutableStateOf(state.isLockedOut) }

    fun showToast(message: String, tone: LoginToastTone = LoginToastTone.INFO) {
        toastSeq += 1L
        toast = LoginToastMessage(id = toastSeq, message = message, tone = tone)
    }

    LaunchedEffect(externalNotice, externalNoticeKey) {
        val msg = externalNotice?.takeIf(String::isNotBlank) ?: return@LaunchedEffect
        showToast(msg, if (externalNoticeIsSuccess) LoginToastTone.SUCCESS else LoginToastTone.INFO)
        onConsumeExternalNotice()
    }

    LaunchedEffect(state.isLockedOut) {
        if (wasLockedOut && !state.isLockedOut && !state.isSuccess) {
            showToast(PIN_LOCKOUT_EXPIRED_TOAST, LoginToastTone.INFO)
        }
        wasLockedOut = state.isLockedOut
    }

    LaunchedEffect(state.isLockedOut, state.isSuccess) {
        if (state.isLockedOut || state.isSuccess) {
            dropdownExpanded = false
        }
    }

    val handleForgotPin: () -> Unit = {
        onForgotPin()
    }

    val handleClearAll: () -> Unit = {
        if (onClearAll != null) {
            onClearAll()
        } else {
            repeat(state.pin.length) { onBackspace() }
        }
    }

    val handleDigitEntry: (String) -> Unit = { digit ->
        if (!state.isLockedOut && !state.isLoading && !state.isSuccess && state.pin.length < MaxPinLength) {
            onDigit(digit)
            val nextPin = state.pin + digit
            if (nextPin.length == MaxPinLength) {
                onComplete(nextPin)
            }
        }
    }

    BackHandler(enabled = true) {
        when {
            showSwitchConfirmDialog -> showSwitchConfirmDialog = false
            dropdownExpanded -> dropdownExpanded = false
            showBackButton && onBackClick != null -> onBackClick()
        }
    }

    val rootFocusRequester = remember { FocusRequester() }
    LaunchedEffect(state.isLockedOut, dropdownExpanded, showSwitchConfirmDialog) {
        if (!dropdownExpanded && !showSwitchConfirmDialog) {
            runCatching { rootFocusRequester.requestFocus() }
        }
    }

    val keyHandlerModifier = Modifier
        .focusRequester(rootFocusRequester)
        .focusable()
        .onPreviewKeyEvent { keyEvent ->
            if (keyEvent.type != KeyEventType.KeyDown || showSwitchConfirmDialog || state.alert != null) {
                return@onPreviewKeyEvent false
            }
            if (keyEvent.key == Key.Escape && dropdownExpanded) {
                dropdownExpanded = false
                return@onPreviewKeyEvent true
            }
            if (state.isLockedOut || state.isLoading || state.isSuccess) {
                return@onPreviewKeyEvent false
            }
            val mappedDigit = mapHardwareKeyToDigit(keyEvent.key)
            if (mappedDigit != null) {
                handleDigitEntry(mappedDigit)
                return@onPreviewKeyEvent true
            }
            if (keyEvent.key == Key.Backspace || keyEvent.key == Key.Delete) {
                onBackspace()
                return@onPreviewKeyEvent true
            }
            false
        }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .then(keyHandlerModifier)
            .testTag("pin-screen-root"),
    ) {
        val isTablet = maxWidth >= LoginDimens.batasTablet
        val isLandscape = maxWidth > maxHeight

        if (isTablet) {
            TabletPinLayout(
                state = state,
                colors = colors,
                reduceMotion = reduceMotion,
                isLandscape = isLandscape,
                toast = toast,
                onDismissToast = { toast = null },
                showBackButton = showBackButton,
                onBackClick = onBackClick,
                dropdownExpanded = dropdownExpanded,
                onToggleDropdown = {
                    if (!dropdownExpanded) onRequestLogoutGuardRefresh()
                    dropdownExpanded = !dropdownExpanded
                },
                onDismissDropdown = { dropdownExpanded = false },
                onSelectCurrentUser = {
                    dropdownExpanded = false
                    if (onResetUserInput != null) {
                        onResetUserInput()
                    } else {
                        handleClearAll()
                    }
                },
                onChooseOtherAccount = {
                    dropdownExpanded = false
                    onRequestLogoutGuardRefresh()
                    showSwitchConfirmDialog = true
                },
                onDigit = handleDigitEntry,
                onBackspace = onBackspace,
                onClearAll = handleClearAll,
                onForgotPin = handleForgotPin,
                onBiometricClick = if (!state.isLockedOut) onBiometricClick else null,
            )
        } else {
            PhonePinLayout(
                state = state,
                colors = colors,
                reduceMotion = reduceMotion,
                toast = toast,
                onDismissToast = { toast = null },
                showBackButton = showBackButton,
                onBackClick = onBackClick,
                dropdownExpanded = dropdownExpanded,
                onToggleDropdown = {
                    if (!dropdownExpanded) onRequestLogoutGuardRefresh()
                    dropdownExpanded = !dropdownExpanded
                },
                onDismissDropdown = { dropdownExpanded = false },
                onSelectCurrentUser = {
                    dropdownExpanded = false
                    if (onResetUserInput != null) {
                        onResetUserInput()
                    } else {
                        handleClearAll()
                    }
                },
                onChooseOtherAccount = {
                    dropdownExpanded = false
                    onRequestLogoutGuardRefresh()
                    showSwitchConfirmDialog = true
                },
                onDigit = handleDigitEntry,
                onBackspace = onBackspace,
                onClearAll = handleClearAll,
                onForgotPin = handleForgotPin,
                onBiometricClick = if (!state.isLockedOut) onBiometricClick else null,
            )
        }

        val alert = state.alert
        AppAlert(
            type = alert?.type ?: AlertType.Error,
            title = alert?.title.orEmpty(),
            message = alert?.message.orEmpty(),
            actionLabel = alert?.actionLabel,
            onAction = onRetry,
            onDismiss = onAlertDismiss,
            visible = alert != null && !state.isLockedOut,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 16.dp),
        )
    }

    if (showSwitchConfirmDialog) {
        PinSwitchAccountConfirmDialog(
            colors = colors,
            guardInfo = state.logoutGuardInfo,
            onDismiss = { showSwitchConfirmDialog = false },
            onConfirmLogout = {
                showSwitchConfirmDialog = false
                onSwitchAccount()
            },
        )
    }
}

private fun mapHardwareKeyToDigit(key: Key): String? = when (key) {
    Key.Zero, Key.NumPad0 -> "0"
    Key.One, Key.NumPad1 -> "1"
    Key.Two, Key.NumPad2 -> "2"
    Key.Three, Key.NumPad3 -> "3"
    Key.Four, Key.NumPad4 -> "4"
    Key.Five, Key.NumPad5 -> "5"
    Key.Six, Key.NumPad6 -> "6"
    Key.Seven, Key.NumPad7 -> "7"
    Key.Eight, Key.NumPad8 -> "8"
    Key.Nine, Key.NumPad9 -> "9"
    else -> null
}

@Composable
private fun PhonePinLayout(
    state: PinUiState,
    colors: DagaraColorTokens,
    reduceMotion: Boolean,
    toast: LoginToastMessage?,
    onDismissToast: () -> Unit,
    showBackButton: Boolean,
    onBackClick: (() -> Unit)?,
    dropdownExpanded: Boolean,
    onToggleDropdown: () -> Unit,
    onDismissDropdown: () -> Unit,
    onSelectCurrentUser: () -> Unit,
    onChooseOtherAccount: () -> Unit,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onClearAll: () -> Unit,
    onForgotPin: () -> Unit,
    onBiometricClick: (() -> Unit)?,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.latar)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            PinTopBar(
                userName = state.userName,
                userRoleLabel = state.userRoleLabel,
                initials = state.initials,
                colors = colors,
                reduceMotion = reduceMotion,
                showBackButton = showBackButton,
                onBackClick = onBackClick,
                dropdownExpanded = dropdownExpanded,
                onToggleDropdown = onToggleDropdown,
                onDismissDropdown = onDismissDropdown,
                onSelectCurrentUser = onSelectCurrentUser,
                onChooseOtherAccount = onChooseOtherAccount,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (state.isLockedOut) {
                    PinLockedView(
                        remainingSeconds = state.lockoutSecondsRemaining,
                        totalLockoutSeconds = state.lockoutTotalSeconds,
                        isTablet = false,
                        colors = colors,
                        reduceMotion = reduceMotion,
                        onForgotPin = onForgotPin,
                        isSendingForgotPin = state.isSendingForgotPin,
                        forgotPinCooldownSeconds = state.forgotPinCooldownSeconds,
                    )
                } else {
                    PinEntrySection(
                        state = state,
                        isTablet = false,
                        colors = colors,
                        reduceMotion = reduceMotion,
                        onDigit = onDigit,
                        onBackspace = onBackspace,
                        onClearAll = onClearAll,
                        onForgotPin = onForgotPin,
                        onBiometricClick = onBiometricClick,
                    )
                }
            }
        }

        LoginFloatingToast(
            toast = toast,
            isTablet = false,
            colors = colors,
            reduceMotion = reduceMotion,
            onDismiss = onDismissToast,
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }
}

@Composable
private fun TabletPinLayout(
    state: PinUiState,
    colors: DagaraColorTokens,
    reduceMotion: Boolean,
    isLandscape: Boolean,
    toast: LoginToastMessage?,
    onDismissToast: () -> Unit,
    showBackButton: Boolean,
    onBackClick: (() -> Unit)?,
    dropdownExpanded: Boolean,
    onToggleDropdown: () -> Unit,
    onDismissDropdown: () -> Unit,
    onSelectCurrentUser: () -> Unit,
    onChooseOtherAccount: () -> Unit,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onClearAll: () -> Unit,
    onForgotPin: () -> Unit,
    onBiometricClick: (() -> Unit)?,
) {
    if (isLandscape) {
        Row(modifier = Modifier.fillMaxSize()) {
            AuthBrandPanel(
                headline = PIN_BRAND_HEADLINE,
                isPortraitBand = false,
                colors = colors,
                modifier = Modifier
                    .fillMaxHeight()
                    .weight(LoginDimens.PANEL_MEREK_MENDATAR_FRACTION),
            )

            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .weight(1f - LoginDimens.PANEL_MEREK_MENDATAR_FRACTION)
                    .background(colors.latar)
                    .statusBarsPadding()
                    .navigationBarsPadding(),
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    PinTopBar(
                        userName = state.userName,
                        userRoleLabel = state.userRoleLabel,
                        initials = state.initials,
                        colors = colors,
                        reduceMotion = reduceMotion,
                        showBackButton = showBackButton,
                        onBackClick = onBackClick,
                        dropdownExpanded = dropdownExpanded,
                        onToggleDropdown = onToggleDropdown,
                        onDismissDropdown = onDismissDropdown,
                        onSelectCurrentUser = onSelectCurrentUser,
                        onChooseOtherAccount = onChooseOtherAccount,
                        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp),
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 32.dp, vertical = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(modifier = Modifier.widthIn(max = LoginDimens.lebarFormulirTabletMendatar)) {
                            if (state.isLockedOut) {
                                PinLockedView(
                                    remainingSeconds = state.lockoutSecondsRemaining,
                                    totalLockoutSeconds = state.lockoutTotalSeconds,
                                    isTablet = true,
                                    colors = colors,
                                    reduceMotion = reduceMotion,
                                    onForgotPin = onForgotPin,
                                    isSendingForgotPin = state.isSendingForgotPin,
                                    forgotPinCooldownSeconds = state.forgotPinCooldownSeconds,
                                )
                            } else {
                                PinEntrySection(
                                    state = state,
                                    isTablet = true,
                                    colors = colors,
                                    reduceMotion = reduceMotion,
                                    onDigit = onDigit,
                                    onBackspace = onBackspace,
                                    onClearAll = onClearAll,
                                    onForgotPin = onForgotPin,
                                    onBiometricClick = onBiometricClick,
                                )
                            }
                        }
                    }
                }

                LoginFloatingToast(
                    toast = toast,
                    isTablet = true,
                    colors = colors,
                    reduceMotion = reduceMotion,
                    onDismiss = onDismissToast,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            }
        }
    } else {
        Column(modifier = Modifier.fillMaxSize()) {
            AuthBrandPanel(
                headline = PIN_BRAND_HEADLINE,
                isPortraitBand = true,
                colors = colors,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(LoginDimens.PITA_MEREK_TEGAK_FRACTION),
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f - LoginDimens.PITA_MEREK_TEGAK_FRACTION)
                    .background(colors.latar)
                    .navigationBarsPadding(),
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    PinTopBar(
                        userName = state.userName,
                        userRoleLabel = state.userRoleLabel,
                        initials = state.initials,
                        colors = colors,
                        reduceMotion = reduceMotion,
                        showBackButton = showBackButton,
                        onBackClick = onBackClick,
                        dropdownExpanded = dropdownExpanded,
                        onToggleDropdown = onToggleDropdown,
                        onDismissDropdown = onDismissDropdown,
                        onSelectCurrentUser = onSelectCurrentUser,
                        onChooseOtherAccount = onChooseOtherAccount,
                        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp),
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 32.dp, vertical = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(modifier = Modifier.widthIn(max = LoginDimens.lebarFormulirTabletTegak)) {
                            if (state.isLockedOut) {
                                PinLockedView(
                                    remainingSeconds = state.lockoutSecondsRemaining,
                                    totalLockoutSeconds = state.lockoutTotalSeconds,
                                    isTablet = true,
                                    colors = colors,
                                    reduceMotion = reduceMotion,
                                    onForgotPin = onForgotPin,
                                    isSendingForgotPin = state.isSendingForgotPin,
                                    forgotPinCooldownSeconds = state.forgotPinCooldownSeconds,
                                )
                            } else {
                                PinEntrySection(
                                    state = state,
                                    isTablet = true,
                                    colors = colors,
                                    reduceMotion = reduceMotion,
                                    onDigit = onDigit,
                                    onBackspace = onBackspace,
                                    onClearAll = onClearAll,
                                    onForgotPin = onForgotPin,
                                    onBiometricClick = onBiometricClick,
                                )
                            }
                        }
                    }
                }

                LoginFloatingToast(
                    toast = toast,
                    isTablet = true,
                    colors = colors,
                    reduceMotion = reduceMotion,
                    onDismiss = onDismissToast,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            }
        }
    }
}

@Composable
private fun PinTopBar(
    userName: String,
    userRoleLabel: String,
    initials: String,
    colors: DagaraColorTokens,
    reduceMotion: Boolean,
    showBackButton: Boolean,
    onBackClick: (() -> Unit)?,
    dropdownExpanded: Boolean,
    onToggleDropdown: () -> Unit,
    onDismissDropdown: () -> Unit,
    onSelectCurrentUser: () -> Unit,
    onChooseOtherAccount: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val dropdownOffsetPx = with(density) { 48.dp.roundToPx() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp),
    ) {
        if (showBackButton && onBackClick != null) {
            PinBackCircleButton(
                colors = colors,
                onClick = onBackClick,
                modifier = Modifier.align(Alignment.CenterStart),
            )
        }

        Box(modifier = Modifier.align(Alignment.CenterEnd)) {
            PinUserChip(
                userName = userName,
                initials = initials,
                colors = colors,
                expanded = dropdownExpanded,
                reduceMotion = reduceMotion,
                onClick = onToggleDropdown,
            )

            if (dropdownExpanded) {
                Popup(
                    alignment = Alignment.TopEnd,
                    offset = IntOffset(0, dropdownOffsetPx),
                    onDismissRequest = onDismissDropdown,
                    properties = PopupProperties(focusable = true),
                ) {
                    PinUserDropdownCard(
                        userName = userName,
                        userRoleLabel = userRoleLabel,
                        initials = initials,
                        colors = colors,
                        onSelectCurrentUser = onSelectCurrentUser,
                        onChooseOtherAccount = onChooseOtherAccount,
                    )
                }
            }
        }
    }
}

@Composable
private fun PinBackCircleButton(
    colors: DagaraColorTokens,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    val bgColor = when {
        isPressed || isHovered -> colors.hover
        else -> Color.Transparent
    }

    Box(
        modifier = modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(bgColor)
            .hoverable(interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = "Kembali" }
            .testTag("pin-back-button"),
        contentAlignment = Alignment.Center,
    ) {
        PinBackArrowIcon(color = colors.teks)
    }
}
