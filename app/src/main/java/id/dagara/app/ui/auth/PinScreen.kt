package id.dagara.app.ui.auth

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import id.dagara.app.ui.auth.pin.PinPage
import id.dagara.app.ui.auth.pin.PinPageActions
import id.dagara.app.ui.auth.pin.PinPageMessage
import id.dagara.app.ui.auth.pin.PinPageState
import id.dagara.app.ui.auth.pin.pinErrorMessage
import id.dagara.app.ui.auth.pin.wrongPinMessage
import id.dagara.app.ui.checkout.components.LocalUncertainOrders
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraSystemBarAppearance
import id.dagara.app.ui.theme.rememberDagaraColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal const val MaxPinLength = 6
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

/** Halaman PIN pemilik. Menu pengguna membuka konfirmasi keluar yang sama dengan menu lain di aplikasi. */
@Composable
fun PinScreen(
    viewModel: AuthViewModel,
    userName: String,
    onUnlockSuccess: () -> Unit,
    onBackToLogin: () -> Unit,
    roleLabel: String = "Pemilik",
    onForgotPin: () -> Unit = {},
    onBiometricClick: (() -> Unit)? = null,
    forgotPinEntryState: ForgotPinEntryState = ForgotPinEntryState(),
    onConsumeForgotPinNotice: () -> Unit = {},
) {
    val unlockState by viewModel.unlockState.collectAsState()
    val pin by viewModel.pinInput.collectAsState()
    val pinNotice by viewModel.pinNotice.collectAsState()
    val colors = rememberDagaraColors()
    val reduceMotion = rememberAuthReduceMotion()
    var isLoggingOut by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { viewModel.refreshPersistedLockout() }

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

    // Tombol kembali tidak menutup halaman PIN; di dalam PinPage ia hanya menutup menu.
    BackHandler {}
    PinPage(
        state = PinPageState(
            userName = userName.trim().ifBlank { "Pemilik Toko" },
            roleLabel = roleLabel,
            filled = pin.length,
            message = unlockState.pageMessage(),
            lockedSeconds = (unlockState as? UnlockState.LockedOut)?.remainingSeconds ?: 0L,
            isChecking = unlockState is UnlockState.Loading,
            isUnlocked = unlockState is UnlockState.Success,
            isSendingCode = forgotPinEntryState.isRequestingCode,
            codeCooldownSeconds = forgotPinEntryState.cooldownRemainingSeconds,
        ),
        actions = PinPageActions(
            onDigit = { viewModel.onDigit(it.toString()) },
            onDelete = viewModel::onBackspace,
            onClear = viewModel::clearPinInput,
            onForgotPin = onForgotPin,
            onSwitchAccount = { isLoggingOut = true },
            onLogout = { isLoggingOut = true },
            onBiometric = onBiometricClick,
        ),
        colors = colors,
        reduceMotion = reduceMotion,
        systemBars = { hasDarkStatusIcons ->
            DagaraSystemBarAppearance(lightStatusBars = hasDarkStatusIcons, lightNavigationBars = !colors.isDark)
        },
        notice = { isTablet ->
            PinNoticeToast(
                savedPinMessage = pinNotice,
                forgotPin = forgotPinEntryState,
                isTablet = isTablet,
                colors = colors,
                reduceMotion = reduceMotion,
                onSavedPinShown = viewModel::clearPinNotice,
                onForgotPinShown = onConsumeForgotPinNotice,
            )
        },
    )
    if (isLoggingOut) {
        // Pesanan yang belum pasti hanya bisa diperiksa setelah PIN dimasukkan, jadi di sini cukup diingatkan.
        CompositionLocalProvider(
            LocalSignOut provides onBackToLogin,
            LocalUncertainOrders provides LocalUncertainOrders.current.copy(canCheck = false),
        ) {
            LogoutConfirmation(onDismiss = { isLoggingOut = false }, onLogout = onBackToLogin, colors = colors)
        }
    }
}

private fun UnlockState.pageMessage(): PinPageMessage? = when (this) {
    is UnlockState.WrongPin -> wrongPinMessage(attemptsLeft)
    is UnlockState.Error -> pinErrorMessage(code, message)
    else -> null
}

/** Pemberitahuan yang sudah ada: PIN baru tersimpan, atau kode Lupa PIN gagal dikirim. */
@Composable
private fun BoxScope.PinNoticeToast(
    savedPinMessage: String?,
    forgotPin: ForgotPinEntryState,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    reduceMotion: Boolean,
    onSavedPinShown: () -> Unit,
    onForgotPinShown: () -> Unit,
) {
    var toast by remember { mutableStateOf<LoginToastMessage?>(null) }
    var shownCount by remember { mutableLongStateOf(0L) }
    LaunchedEffect(savedPinMessage, forgotPin.noticeId, forgotPin.noticeMessage) {
        val message = (savedPinMessage ?: forgotPin.noticeMessage)?.takeIf(String::isNotBlank) ?: return@LaunchedEffect
        shownCount += 1L
        toast = LoginToastMessage(shownCount, message, if (savedPinMessage != null) LoginToastTone.SUCCESS else LoginToastTone.INFO)
        if (savedPinMessage != null) onSavedPinShown() else onForgotPinShown()
    }
    LoginFloatingToast(
        toast = toast,
        isTablet = isTablet,
        colors = colors,
        reduceMotion = reduceMotion,
        onDismiss = { toast = null },
        modifier = Modifier.align(Alignment.TopCenter),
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
