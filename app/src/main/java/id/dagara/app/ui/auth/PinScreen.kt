package id.dagara.app.ui.auth

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraSystemBarAppearance
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal const val MaxPinLength = 6
private const val PIN_BRAND_HEADLINE = "Catatan dagang tokomu, rapi setiap hari."
internal const val PIN_CASHIER_FORGOT_TOAST = "Minta pemilik mengatur ulang PIN."
internal const val PIN_LOCKOUT_EXPIRED_TOAST = "Silakan coba lagi."
private const val PIN_LONG_PRESS_CLEAR_MS = 500L
private const val PIN_ERROR_DOTS_DURATION_MS = 600L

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
) {
    val unlockState by viewModel.unlockState.collectAsState()
    val pin by viewModel.pinInput.collectAsState()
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
        if (state.isOwner) {
            onForgotPin()
        } else {
            showToast(PIN_CASHIER_FORGOT_TOAST, LoginToastTone.INFO)
        }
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

@Composable
private fun PinUserChip(
    userName: String,
    initials: String,
    colors: DagaraColorTokens,
    expanded: Boolean,
    reduceMotion: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    val borderColor = if (isPressed || isHovered || expanded) colors.garisHover else colors.garisKolom
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 150),
        label = "chip-chevron-rotation",
    )

    Row(
        modifier = modifier
            .height(40.dp)
            .clip(CircleShape)
            .background(colors.permukaan)
            .border(1.dp, borderColor, CircleShape)
            .hoverable(interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(start = 4.dp, end = 8.dp)
            .semantics { contentDescription = "$userName, ganti pengguna" }
            .testTag("pin-user-chip"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(colors.avatar),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = initials,
                style = loginTextStyle(
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.teks,
                ),
                maxLines = 1,
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        PinChevronDownIcon(
            color = colors.teksKedua,
            modifier = Modifier
                .size(16.dp)
                .graphicsLayer { rotationZ = chevronRotation },
        )
    }
}

@Composable
private fun PinUserDropdownCard(
    userName: String,
    userRoleLabel: String,
    initials: String,
    colors: DagaraColorTokens,
    onSelectCurrentUser: () -> Unit,
    onChooseOtherAccount: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .width(280.dp)
            .shadow(12.dp, RoundedCornerShape(14.dp), clip = false)
            .testTag("pin-user-dropdown"),
        shape = RoundedCornerShape(14.dp),
        color = colors.permukaan,
        border = BorderStroke(1.dp, colors.garis),
    ) {
        Column(modifier = Modifier.padding(6.dp)) {
            Text(
                text = "Ganti pengguna",
                style = loginTextStyle(
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.teksKedua,
                ),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.penggunaTerpilih)
                    .clickable(role = Role.Button, onClick = onSelectCurrentUser)
                    .padding(horizontal = 8.dp, vertical = 8.dp)
                    .semantics { selected = true }
                    .testTag("pin-dropdown-current-user"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(colors.avatar),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = initials,
                        style = loginTextStyle(
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.teks,
                        ),
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = userName,
                        style = loginTextStyle(
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.teks,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = userRoleLabel,
                        style = loginTextStyle(
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.Normal,
                            color = colors.teksKedua,
                        ),
                        maxLines = 1,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                CheckStrokeIcon(
                    color = colors.hijau,
                    size = 18.dp,
                    strokeWidth = 2.1f,
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 4.dp),
                thickness = 1.dp,
                color = colors.garis,
            )

            val otherInteraction = remember { MutableInteractionSource() }
            val otherPressed by otherInteraction.collectIsPressedAsState()
            val otherHovered by otherInteraction.collectIsHoveredAsState()
            val otherBg = if (otherPressed || otherHovered) colors.hover else Color.Transparent

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(otherBg)
                    .hoverable(otherInteraction)
                    .clickable(
                        interactionSource = otherInteraction,
                        indication = null,
                        role = Role.Button,
                        onClick = onChooseOtherAccount,
                    )
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .testTag("pin-switch-account-option"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PinSwitchAccountIcon(
                    color = colors.teksKedua,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Masuk dengan akun lain",
                    style = loginTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.teks,
                    ),
                )
            }
        }
    }
}

@Composable
private fun PinEntrySection(
    state: PinUiState,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    reduceMotion: Boolean,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onClearAll: () -> Unit,
    onForgotPin: () -> Unit,
    onBiometricClick: (() -> Unit)?,
) {
    var errorDotsActive by remember { mutableStateOf(false) }
    var shakeTrigger by remember { mutableIntStateOf(0) }

    LaunchedEffect(state.error, state.pin, state.isLoading, state.isSuccess) {
        if (!state.error.isNullOrBlank() && state.pin.isEmpty() && !state.isLoading && !state.isSuccess) {
            errorDotsActive = true
            shakeTrigger += 1
            delay(PIN_ERROR_DOTS_DURATION_MS)
            errorDotsActive = false
        } else {
            errorDotsActive = false
        }
    }

    val keypadEnabled = !state.isLoading && !state.isSuccess && !state.isLockedOut

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "Masukkan PIN",
            style = loginTextStyle(
                fontSize = if (isTablet) 28.sp else 24.sp,
                lineHeight = if (isTablet) 36.sp else 32.sp,
                fontWeight = FontWeight.Bold,
                color = colors.teks,
                letterSpacing = (-0.02).em,
            ),
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag("pin-title"),
        )

        Spacer(modifier = Modifier.height(32.dp))

        PinScreenDots(
            pinLength = state.pin.length,
            isError = errorDotsActive,
            isSuccess = state.isSuccess,
            shakeTrigger = shakeTrigger,
            reduceMotion = reduceMotion,
            colors = colors,
        )

        Spacer(modifier = Modifier.height(16.dp))

        PinMessageRow(
            isLoading = state.isLoading,
            isSuccess = state.isSuccess,
            errorMessage = state.error,
            colors = colors,
        )

        Spacer(modifier = Modifier.height(16.dp))

        PinForgotLink(
            enabled = keypadEnabled,
            colors = colors,
            onClick = onForgotPin,
            modifier = Modifier.testTag("pin-forgot-link"),
        )

        Spacer(modifier = Modifier.height(24.dp))

        PinScreenKeypad(
            enabled = keypadEnabled,
            isLoading = state.isLoading,
            isTablet = isTablet,
            colors = colors,
            onDigitClick = onDigit,
            onBackspaceClick = onBackspace,
            onClearAllClick = onClearAll,
            onBiometricClick = onBiometricClick,
        )
    }
}

@Composable
private fun PinScreenDots(
    pinLength: Int,
    isError: Boolean,
    isSuccess: Boolean,
    shakeTrigger: Int,
    reduceMotion: Boolean,
    colors: DagaraColorTokens,
) {
    val shakeOffset = remember { Animatable(0f) }

    LaunchedEffect(shakeTrigger, reduceMotion) {
        if (shakeTrigger > 0 && !reduceMotion) {
            shakeOffset.snapTo(0f)
            shakeOffset.animateTo(
                targetValue = 0f,
                animationSpec = keyframes {
                    durationMillis = 320
                    0f at 0
                    (-6f) at 55
                    6f at 110
                    (-5f) at 165
                    5f at 220
                    (-2f) at 270
                    0f at 320
                },
            )
        } else {
            shakeOffset.snapTo(0f)
        }
    }

    Row(
        modifier = Modifier
            .offset { IntOffset(shakeOffset.value.dp.roundToPx(), 0) }
            .semantics {
                contentDescription = "$pinLength dari $MaxPinLength digit terisi"
                liveRegion = LiveRegionMode.Polite
            }
            .testTag("pin-dots-row"),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(MaxPinLength) { index ->
            val filled = index < pinLength
            val dotScale by animateFloatAsState(
                targetValue = if (!reduceMotion && (filled || isError || isSuccess)) 1.0f else 1f,
                animationSpec = tween(durationMillis = if (reduceMotion) 0 else 120),
                label = "pin-dot-scale-$index",
            )
            val fillColor by animateColorAsState(
                targetValue = when {
                    isSuccess -> colors.hijau
                    isError -> colors.merah
                    filled -> colors.teks
                    else -> Color.Transparent
                },
                animationSpec = tween(durationMillis = if (reduceMotion) 0 else 120),
                label = "pin-dot-fill-$index",
            )
            val borderColor = when {
                isSuccess || isError || filled -> fillColor
                else -> colors.titikKosong
            }
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .graphicsLayer {
                        scaleX = dotScale
                        scaleY = dotScale
                    }
                    .clip(CircleShape)
                    .background(fillColor)
                    .border(width = 1.5.dp, color = borderColor, shape = CircleShape)
                    .testTag("pin-dot-$index"),
            )
        }
    }
}

@Composable
private fun PinMessageRow(
    isLoading: Boolean,
    isSuccess: Boolean,
    errorMessage: String?,
    colors: DagaraColorTokens,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            isLoading -> {
                Row(
                    modifier = Modifier
                        .semantics { liveRegion = LiveRegionMode.Polite }
                        .testTag("pin-verifying-message"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = colors.teksKedua,
                    )
                    Text(
                        text = "Memeriksa…",
                        style = loginTextStyle(
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.teksKedua,
                        ),
                    )
                }
            }
            isSuccess -> {
                Row(
                    modifier = Modifier
                        .semantics { liveRegion = LiveRegionMode.Polite }
                        .testTag("pin-success-message"),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PinCircleCheckIcon(color = colors.hijau)
                    Text(
                        text = "PIN benar",
                        style = loginTextStyle(
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.hijau,
                        ),
                    )
                }
            }
            !errorMessage.isNullOrBlank() -> {
                Row(
                    modifier = Modifier
                        .semantics { liveRegion = LiveRegionMode.Assertive }
                        .testTag("pin-error-text"),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    WarningStrokeIcon(color = colors.merah)
                    Text(
                        text = errorMessage,
                        style = loginTextStyle(
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.merah,
                        ),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun PinScreenKeypad(
    enabled: Boolean,
    isLoading: Boolean,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onDigitClick: (String) -> Unit,
    onBackspaceClick: () -> Unit,
    onClearAllClick: () -> Unit,
    onBiometricClick: (() -> Unit)?,
) {
    val hapticFeedback = LocalHapticFeedback.current
    val keySize = if (isTablet) 76.dp else 72.dp
    val colGap = if (isTablet) 32.dp else 28.dp
    val rowGap = 16.dp
    val keypadAlpha = if (isLoading) 0.45f else 1f

    fun triggerDigit(digit: String) {
        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onDigitClick(digit)
    }

    Column(
        modifier = Modifier
            .alpha(keypadAlpha)
            .testTag("pin-keypad"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(rowGap),
    ) {
        listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
        ).forEach { rowDigits ->
            Row(horizontalArrangement = Arrangement.spacedBy(colGap)) {
                rowDigits.forEach { digit ->
                    PinCircularKeyButton(
                        enabled = enabled,
                        size = keySize,
                        colors = colors,
                        onClick = { triggerDigit(digit) },
                        modifier = Modifier.testTag("pin-key-$digit"),
                    ) {
                        Text(
                            text = digit,
                            style = loginTextStyle(
                                fontSize = 28.sp,
                                lineHeight = 32.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.teks,
                                tabularNumbers = true,
                            ),
                        )
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(colGap)) {
            if (onBiometricClick != null) {
                PinCircularKeyButton(
                    enabled = enabled,
                    size = keySize,
                    colors = colors,
                    onClick = onBiometricClick,
                    modifier = Modifier
                        .semantics { contentDescription = "Buka kunci dengan biometrik" }
                        .testTag("pin-biometric-button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Fingerprint,
                        contentDescription = null,
                        tint = colors.tautan,
                        modifier = Modifier.size(28.dp),
                    )
                }
            } else {
                Spacer(modifier = Modifier.size(keySize))
            }

            PinCircularKeyButton(
                enabled = enabled,
                size = keySize,
                colors = colors,
                onClick = { triggerDigit("0") },
                modifier = Modifier.testTag("pin-key-0"),
            ) {
                Text(
                    text = "0",
                    style = loginTextStyle(
                        fontSize = 28.sp,
                        lineHeight = 32.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.teks,
                        tabularNumbers = true,
                    ),
                )
            }

            PinBackspaceCircleButton(
                enabled = enabled,
                size = keySize,
                colors = colors,
                onBackspace = {
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onBackspaceClick()
                },
                onClearAll = {
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                    onClearAllClick()
                },
            )
        }
    }
}

@Composable
private fun PinCircularKeyButton(
    enabled: Boolean,
    size: Dp,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    val bgColor = when {
        isPressed && enabled -> colors.tombolAngkaSorot
        isHovered && enabled -> colors.hover
        else -> Color.Transparent
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(bgColor)
            .hoverable(interactionSource, enabled = enabled)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun PinBackspaceCircleButton(
    enabled: Boolean,
    size: Dp,
    colors: DagaraColorTokens,
    onBackspace: () -> Unit,
    onClearAll: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    var isPressed by remember { mutableStateOf(false) }
    val currentOnBackspace by rememberUpdatedState(onBackspace)
    val currentOnClearAll by rememberUpdatedState(onClearAll)
    val currentEnabled by rememberUpdatedState(enabled)

    val bgColor = when {
        isPressed && enabled -> colors.tombolAngkaSorot
        isHovered && enabled -> colors.hover
        else -> Color.Transparent
    }

    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(bgColor)
            .hoverable(interactionSource, enabled = enabled)
            .pointerInput(enabled) {
                if (!enabled) {
                    isPressed = false
                    return@pointerInput
                }
                coroutineScope {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (!currentEnabled) return@awaitEachGesture
                        isPressed = true
                        var longPressTriggered = false
                        val timerJob = launch {
                            delay(PIN_LONG_PRESS_CLEAR_MS)
                            longPressTriggered = true
                            currentOnClearAll()
                        }
                        val up = waitForUpOrCancellation()
                        timerJob.cancel()
                        isPressed = false
                        if (up != null && !longPressTriggered && currentEnabled) {
                            if (up.uptimeMillis - down.uptimeMillis >= PIN_LONG_PRESS_CLEAR_MS) {
                                currentOnClearAll()
                            } else {
                                currentOnBackspace()
                            }
                        }
                    }
                }
            }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = "Hapus"
                if (enabled) {
                    onClick(label = "Hapus") {
                        currentOnBackspace()
                        true
                    }
                    onLongClick(label = "Hapus semua") {
                        currentOnClearAll()
                        true
                    }
                }
            }
            .testTag("pin-key-backspace"),
        contentAlignment = Alignment.Center,
    ) {
        PinDeleteIcon(color = colors.teks, modifier = Modifier.size(24.dp))
    }
}

@Composable
private fun PinForgotLink(
    enabled: Boolean,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()

    Box(
        modifier = modifier
            .heightIn(min = 40.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(RoundedCornerShape(8.dp))
            .background(if (isPressed || isHovered) colors.hover else Color.Transparent)
            .hoverable(interactionSource, enabled = enabled)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "Lupa PIN?",
            style = loginTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.tautan,
            ),
        )
    }
}

@Composable
internal fun PinLockedView(
    remainingSeconds: Long,
    totalLockoutSeconds: Long?,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    reduceMotion: Boolean,
    onForgotPin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val safeSeconds = remainingSeconds.coerceAtLeast(0L)
    val formattedCountdown = remember(safeSeconds) { formatPinLockoutCountdown(safeSeconds) }
    var maxObservedSeconds by remember { mutableLongStateOf(safeSeconds.coerceAtLeast(1L)) }
    if (safeSeconds > maxObservedSeconds) {
        maxObservedSeconds = safeSeconds
    }

    val totalSeconds = if (totalLockoutSeconds != null && totalLockoutSeconds > 0L) {
        maxOf(totalLockoutSeconds, maxObservedSeconds, safeSeconds, 1L)
    } else {
        resolveLockoutProgressTotalSeconds(safeSeconds, maxObservedSeconds)
    }

    var lastAnnouncedSeconds by remember { mutableLongStateOf(-1L) }
    var announcedText by remember { mutableStateOf("") }
    LaunchedEffect(safeSeconds) {
        if (safeSeconds > 0L && (lastAnnouncedSeconds == -1L || safeSeconds % 15L == 0L)) {
            lastAnnouncedSeconds = safeSeconds
            announcedText = "PIN terkunci. Coba lagi dalam $safeSeconds detik."
        }
    }

    val targetProgress = (safeSeconds.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = tween(
            durationMillis = if (reduceMotion) 0 else 250,
            easing = LinearEasing,
        ),
        label = "pin-lock-progress",
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("pin-locked-panel"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(colors.latarMerah),
            contentAlignment = Alignment.Center,
        ) {
            PinLockIcon(color = colors.merah, modifier = Modifier.size(28.dp))
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "PIN terkunci",
            style = loginTextStyle(
                fontSize = if (isTablet) 28.sp else 24.sp,
                lineHeight = if (isTablet) 36.sp else 32.sp,
                fontWeight = FontWeight.Bold,
                color = colors.teks,
                letterSpacing = (-0.02).em,
            ),
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag("pin-locked-title"),
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Terlalu banyak percobaan salah.",
            style = loginTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Normal,
                color = colors.teksKedua,
            ),
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(32.dp))

        Text(
            text = "Coba lagi dalam",
            style = loginTextStyle(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
                color = colors.teksKedua,
            ),
        )

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = formattedCountdown,
            style = loginTextStyle(
                fontSize = 40.sp,
                lineHeight = 44.sp,
                fontWeight = FontWeight.Bold,
                color = colors.teks,
                letterSpacing = (-0.03).em,
                tabularNumbers = true,
            ),
            modifier = Modifier.testTag("pin-lockout-countdown"),
        )

        Box(
            modifier = Modifier
                .size(1.dp)
                .semantics {
                    liveRegion = LiveRegionMode.Polite
                    contentDescription = announcedText
                }
                .testTag("pin-lockout-live-region"),
        )

        Spacer(modifier = Modifier.height(16.dp))

        Box(
            modifier = Modifier
                .size(width = 160.dp, height = 4.dp)
                .clip(CircleShape)
                .background(colors.jalurBilah)
                .testTag("pin-lockout-progress"),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedProgress)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(colors.hijau),
            )
        }

        Spacer(modifier = Modifier.height(32.dp))

        PinForgotLink(
            enabled = true,
            colors = colors,
            onClick = onForgotPin,
            modifier = Modifier.testTag("pin-locked-forgot-link"),
        )
    }
}

@Composable
private fun PinSwitchAccountConfirmDialog(
    colors: DagaraColorTokens,
    guardInfo: PinLogoutGuardInfo,
    onDismiss: () -> Unit,
    onConfirmLogout: () -> Unit,
) {
    val hasWarnings = guardInfo.openCashSessionsCount > 0 || guardInfo.unsyncedDataCount > 0

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                .testTag("pin-switch-account-dialog"),
            shape = RoundedCornerShape(16.dp),
            color = colors.permukaan,
            border = BorderStroke(1.dp, colors.garis),
            shadowElevation = 12.dp,
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = "Keluar dan masuk dengan akun lain?",
                    style = loginTextStyle(
                        fontSize = 18.sp,
                        lineHeight = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.teks,
                    ),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Sesi akun saat ini akan diakhiri dan Anda akan diarahkan ke halaman masuk.",
                    style = loginTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Normal,
                        color = colors.teksKedua,
                    ),
                )

                if (hasWarnings) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.latarKuning)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (guardInfo.openCashSessionsCount > 0) {
                            val shiftMessage = if (guardInfo.openCashSessionsCount == 1) {
                                "• Masih ada 1 shift kasir yang sedang terbuka."
                            } else {
                                "• Masih ada ${guardInfo.openCashSessionsCount} shift kasir yang sedang terbuka."
                            }
                            Text(
                                text = shiftMessage,
                                style = loginTextStyle(
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.teksPeringatan,
                                ),
                            )
                        }
                        if (guardInfo.unsyncedDataCount > 0) {
                            Text(
                                text = "• Terdapat ${guardInfo.unsyncedDataCount} data offline yang belum tersinkron ke server. Data lokal tetap aman.",
                                style = loginTextStyle(
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.teksPeringatan,
                                ),
                            )
                        }
                        if (guardInfo.hasTenantIsolationData) {
                            Text(
                                text = "• Isolasi usaha tetap memisahkan data lokal jika Anda masuk ke toko berbeda.",
                                style = loginTextStyle(
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    fontWeight = FontWeight.Normal,
                                    color = colors.teksPeringatan,
                                ),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(LoginDimens.sudutTombol),
                        border = BorderStroke(1.dp, colors.garisKolom),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = colors.teks,
                            containerColor = Color.Transparent,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("pin-switch-account-cancel"),
                    ) {
                        Text(
                            text = "Batal",
                            style = loginTextStyle(
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.teks,
                            ),
                        )
                    }

                    Button(
                        onClick = onConfirmLogout,
                        shape = RoundedCornerShape(LoginDimens.sudutTombol),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.tombol,
                            contentColor = colors.teksTombol,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("pin-switch-account-confirm"),
                    ) {
                        Text(
                            text = if (hasWarnings) "Tetap keluar" else "Keluar",
                            style = loginTextStyle(
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.teksTombol,
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PinBackArrowIcon(
    color: Color,
    modifier: Modifier = Modifier,
) {
    val shaft = remember { PathParser().parsePathString("M19 12H5").toPath() }
    val head = remember { PathParser().parsePathString("M12 19L5 12L12 5").toPath() }
    Canvas(modifier = modifier.size(24.dp)) {
        val scale = size.width / 24f
        val stroke = Stroke(width = 1.8f * scale, cap = StrokeCap.Round, join = StrokeJoin.Round)
        withTransform({ scale(scale, scale, Offset.Zero) }) {
            drawPath(path = shaft, color = color, style = Stroke(1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(path = head, color = color, style = Stroke(1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
private fun PinChevronDownIcon(
    color: Color,
    modifier: Modifier = Modifier,
) {
    val chevron = remember { PathParser().parsePathString("M6 9L12 15L18 9").toPath() }
    Canvas(modifier = modifier) {
        val scale = size.width / 24f
        val stroke = Stroke(width = 1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        withTransform({ scale(scale, scale, Offset.Zero) }) {
            drawPath(path = chevron, color = color, style = stroke)
        }
    }
}

@Composable
private fun PinSwitchAccountIcon(
    color: Color,
    modifier: Modifier = Modifier,
) {
    val outline = remember {
        PathParser().parsePathString("M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4").toPath()
    }
    val arrow = remember { PathParser().parsePathString("M16 17l5-5-5-5").toPath() }
    val line = remember { PathParser().parsePathString("M21 12H9").toPath() }
    Canvas(modifier = modifier) {
        val scale = size.width / 24f
        val stroke = Stroke(width = 1.7f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        withTransform({ scale(scale, scale, Offset.Zero) }) {
            drawPath(path = outline, color = color, style = stroke)
            drawPath(path = arrow, color = color, style = stroke)
            drawPath(path = line, color = color, style = stroke)
        }
    }
}

@Composable
private fun PinCircleCheckIcon(
    color: Color,
    modifier: Modifier = Modifier,
) {
    val checkPath = remember { PathParser().parsePathString("M8.25 12.25L10.75 14.75L15.75 9.75").toPath() }
    Canvas(modifier = modifier.size(LoginDimens.ikonPesan)) {
        val scale = size.width / 24f
        val stroke = Stroke(width = 1.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        withTransform({ scale(scale, scale, Offset.Zero) }) {
            drawCircle(
                color = color,
                radius = 9.25f,
                center = Offset(12f, 12f),
                style = stroke,
            )
            drawPath(path = checkPath, color = color, style = stroke)
        }
    }
}

@Composable
private fun PinDeleteIcon(
    color: Color,
    modifier: Modifier = Modifier,
) {
    val bodyPath = remember {
        PathParser().parsePathString("M9 5h11a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1H9l-6-7z").toPath()
    }
    val cross1Path = remember { PathParser().parsePathString("M12.5 9.5l5 5").toPath() }
    val cross2Path = remember { PathParser().parsePathString("M17.5 9.5l-5 5").toPath() }

    Canvas(modifier = modifier) {
        val scale = size.width / 24f
        val stroke = Stroke(width = 1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        withTransform({ scale(scale, scale, Offset.Zero) }) {
            drawPath(path = bodyPath, color = color, style = stroke)
            drawPath(path = cross1Path, color = color, style = stroke)
            drawPath(path = cross2Path, color = color, style = stroke)
        }
    }
}

@Composable
private fun PinLockIcon(
    color: Color,
    modifier: Modifier = Modifier,
) {
    val shacklePath = remember {
        PathParser().parsePathString("M7 11V7a5 5 0 0 1 10 0v4").toPath()
    }
    Canvas(modifier = modifier) {
        val scale = size.width / 24f
        val stroke = Stroke(width = 1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        withTransform({ scale(scale, scale, Offset.Zero) }) {
            drawRoundRect(
                color = color,
                topLeft = Offset(5f, 11f),
                size = Size(14f, 10f),
                cornerRadius = CornerRadius(2f, 2f),
                style = stroke,
            )
            drawPath(path = shacklePath, color = color, style = stroke)
            drawCircle(color = color, radius = 1.2f, center = Offset(12f, 16f))
        }
    }
}

@Preview(name = "PIN - HP Terang (390x844)", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
fun PinEmptyDesignPreview() {
    DagaraTheme(darkTheme = false) {
        PinScreen(
            state = PinUiState(userName = "Hendra Wijaya", initials = "HW", pin = "123"),
            onDigit = {},
            onBackspace = {},
            onComplete = {},
            onSwitchAccount = {},
        )
    }
}

@Preview(name = "PIN - HP Gelap (390x844)", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
fun PinDarkPhonePreview() {
    DagaraTheme(darkTheme = true) {
        PinScreen(
            state = PinUiState(userName = "Hendra Wijaya", initials = "HW", pin = "123"),
            onDigit = {},
            onBackspace = {},
            onComplete = {},
            onSwitchAccount = {},
        )
    }
}

@Preview(name = "PIN - Tablet Terang (1180x820)", widthDp = 1180, heightDp = 820, showBackground = true)
@Composable
fun PinTabletDesignPreview() {
    DagaraTheme(darkTheme = false) {
        PinScreen(
            state = PinUiState(userName = "Hendra Wijaya", initials = "HW", pin = "123"),
            onDigit = {},
            onBackspace = {},
            onComplete = {},
            onSwitchAccount = {},
        )
    }
}

@Preview(name = "PIN - Error PIN Salah (390x844)", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
fun PinErrorDesignPreview() {
    DagaraTheme(darkTheme = false) {
        PinScreen(
            state = PinUiState(userName = "Hendra Wijaya", initials = "HW", error = "PIN salah. Sisa 2 percobaan."),
            onDigit = {},
            onBackspace = {},
            onComplete = {},
            onSwitchAccount = {},
        )
    }
}

@Preview(name = "PIN - Terkunci Ponsel (390x844)", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
fun PinLockedPhoneDesignPreview() {
    DagaraTheme(darkTheme = false) {
        PinScreen(
            state = PinUiState(
                userName = "Rani Putri",
                userRoleLabel = "Kasir",
                isOwner = false,
                initials = "RP",
                isLockedOut = true,
                lockoutSecondsRemaining = 45L,
                lockoutTotalSeconds = 60L,
            ),
            onDigit = {},
            onBackspace = {},
            onComplete = {},
            onSwitchAccount = {},
        )
    }
}

@Preview(name = "PIN - Terkunci Tablet (1180x820)", widthDp = 1180, heightDp = 820, showBackground = true)
@Composable
fun PinLockedTabletDesignPreview() {
    DagaraTheme(darkTheme = true) {
        PinScreen(
            state = PinUiState(
                userName = "Rani Putri",
                userRoleLabel = "Kasir",
                isOwner = false,
                initials = "RP",
                isLockedOut = true,
                lockoutSecondsRemaining = 45L,
                lockoutTotalSeconds = 60L,
            ),
            onDigit = {},
            onBackspace = {},
            onComplete = {},
            onSwitchAccount = {},
        )
    }
}

@Preview(name = "PIN - AppAlert Error (390x844)", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
fun PinAlertErrorDesignPreview() {
    DagaraTheme(darkTheme = false) {
        PinScreen(
            state = PinUiState(
                alert = LoginAlertState(
                    type = AlertType.Error,
                    title = "Tidak dapat terhubung",
                    message = "Periksa koneksi internet.",
                    actionLabel = "Coba lagi",
                ),
            ),
            onDigit = {},
            onBackspace = {},
            onComplete = {},
            onSwitchAccount = {},
        )
    }
}
