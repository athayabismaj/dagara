package id.dagara.app.ui.auth

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import id.dagara.app.ui.common.AppBranding
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.common.displayStoreName
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import id.dagara.app.BuildConfig
import id.dagara.app.R
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.ChipBg
import id.dagara.app.ui.theme.FieldBorder
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.KawanSans
import id.dagara.app.ui.theme.KeyPressedBg
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.RadiusControl
import id.dagara.app.ui.theme.SurfaceWhite
import id.dagara.app.ui.theme.DagaraTheme
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

internal const val MaxPinLength = 6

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
data class PinUiState(
    val userName: String = "Pemilik Toko",
    val initials: String = "PT",
    val pin: String = "",
    val error: String? = null,
    val attemptsLeft: Int? = null,
    val isLockedOut: Boolean = false,
    val lockoutSecondsRemaining: Long = 0L,
    val isLoading: Boolean = false,
    val alert: LoginAlertState? = null
)

@Composable
fun PinScreen(
    viewModel: AuthViewModel,
    userName: String,
    onUnlockSuccess: () -> Unit,
    onBackToLogin: () -> Unit,
    onForgotPin: () -> Unit = {},
    onBiometricClick: (() -> Unit)? = null,
) {
    val unlockState by viewModel.unlockState.collectAsState()
    val pin by viewModel.pinInput.collectAsState()
    var alertDismissed by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.refreshPersistedLockout()
    }

    val isVerifying = unlockState is UnlockState.Loading
    val lockedState = unlockState as? UnlockState.LockedOut
    val wrongPinState = unlockState as? UnlockState.WrongPin
    val isLockedOut = lockedState != null && lockedState.remainingSeconds > 0L
    val errorState = unlockState as? UnlockState.Error
    val rawError = errorState?.message
    val isOfflineVerifierRequired = errorState?.isOfflineVerifierRequired == true
    val isNetworkError = errorState?.isNetworkError == true && !isOfflineVerifierRequired

    LaunchedEffect(unlockState) {
        if (unlockState !is UnlockState.Error) {
            alertDismissed = false
        }
        when (unlockState) {
            UnlockState.Success -> {
                onUnlockSuccess()
                viewModel.forceClearUnlockState()
            }
            is UnlockState.ForceLogout -> {
                onBackToLogin()
            }
            is UnlockState.WrongPin -> {
                delay(3000L)
                viewModel.resetUnlockState()
            }
            is UnlockState.Error -> {
                if (!isNetworkError && !isOfflineVerifierRequired) {
                    delay(3000L)
                    viewModel.resetUnlockState()
                }
            }
            else -> Unit
        }
    }

    val displayName = userName.ifBlank { "Pemilik Toko" }
    val networkAlert = if (!alertDismissed && isNetworkError) {
        LoginAlertState(
            type = AlertType.Error,
            title = "Tidak dapat terhubung",
            message = "Periksa koneksi internet.",
            actionLabel = "Coba lagi"
        )
    } else null

    val pinFieldError = when {
        lockedState != null && isLockedOut -> null
        wrongPinState != null ->
            "PIN salah. Silakan coba lagi."
        rawError != null && !isNetworkError ->
            if (errorState.isInvalidPinError) {
                "PIN salah. Silakan coba lagi."
            } else {
                rawError
            }
        else -> null
    }

    PinScreen(
        state = PinUiState(
            userName = displayName,
            initials = buildPinUserInitials(displayName),
            pin = pin,
            error = pinFieldError,
            attemptsLeft = wrongPinState?.attemptsLeft,
            isLockedOut = isLockedOut,
            lockoutSecondsRemaining = lockedState?.remainingSeconds ?: 0L,
            isLoading = isVerifying,
            alert = networkAlert
        ),
        onDigit = viewModel::onDigit,
        onBackspace = viewModel::onBackspace,
        onComplete = {},
        onSwitchAccount = {
            viewModel.forceClearUnlockState()
            onBackToLogin()
        },
        onForgotPin = {
            viewModel.forceClearUnlockState()
            onForgotPin()
        },
        onRetry = {
            alertDismissed = false
            viewModel.retryLastPin()
        },
        onAlertDismiss = { alertDismissed = true },
        onBiometricClick = onBiometricClick,
    )
}

internal fun formatPinLockoutMessage(
    lockedUntilEpochMillis: Long,
    remainingSeconds: Long,
    zoneId: ZoneId = ZoneId.of("Asia/Jakarta")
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

@Composable
fun PinScreen(
    state: PinUiState,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onComplete: (String) -> Unit,
    onSwitchAccount: () -> Unit,
    onRetry: () -> Unit = {},
    onAlertDismiss: () -> Unit = {},
    modifier: Modifier = Modifier,
    onForgotPin: (() -> Unit)? = {},
    onBiometricClick: (() -> Unit)? = null,
) {
    BackHandler(enabled = true) {}
    val context = LocalContext.current
    if (!BuildConfig.DEBUG) {
        DisposableEffect(context) {
            val window = (context as? Activity)?.window
            window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            onDispose {
                window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }

    val haptic = LocalHapticFeedback.current
    var wasLockedOut by remember { mutableStateOf(state.isLockedOut) }
    var showUnlockedAnnouncement by remember { mutableStateOf(false) }

    LaunchedEffect(state.isLockedOut, state.pin) {
        if (state.isLockedOut) {
            wasLockedOut = true
            showUnlockedAnnouncement = false
        } else {
            if (wasLockedOut) {
                showUnlockedAnnouncement = true
                wasLockedOut = false
            } else if (state.pin.isNotEmpty()) {
                showUnlockedAnnouncement = false
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Brand)
    ) {
        val isTablet = maxWidth >= 600.dp

        if (isTablet) {
            TabletPinLayout(
                maxWidth = maxWidth,
                state = state,
                showUnlockedAnnouncement = showUnlockedAnnouncement,
                haptic = haptic,
                onDigit = onDigit,
                onBackspace = onBackspace,
                onComplete = onComplete,
                onSwitchAccount = onSwitchAccount,
                onForgotPin = onForgotPin,
                onBiometricClick = onBiometricClick,
            )
        } else {
            PhonePinLayout(
                maxHeight = maxHeight,
                state = state,
                showUnlockedAnnouncement = showUnlockedAnnouncement,
                haptic = haptic,
                onDigit = onDigit,
                onBackspace = onBackspace,
                onComplete = onComplete,
                onSwitchAccount = onSwitchAccount,
                onForgotPin = onForgotPin,
                onBiometricClick = onBiometricClick,
            )
        }

        // Gagal jaringan: AppAlert melayang di atas konten (tidak tampil saat PIN terkunci)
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
                .widthIn(max = 390.dp)
                .padding(start = 16.dp, end = 16.dp, bottom = 72.dp)
        )
    }
}

@Composable
private fun PhonePinLayout(
    maxHeight: Dp,
    state: PinUiState,
    showUnlockedAnnouncement: Boolean,
    haptic: androidx.compose.ui.hapticfeedback.HapticFeedback,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onComplete: (String) -> Unit,
    onSwitchAccount: () -> Unit,
    onForgotPin: (() -> Unit)?,
    onBiometricClick: (() -> Unit)? = null,
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val lockedHeaderTopPadding = maxOf(56.dp, statusBarTop)
        val heroHeight = if (state.isLockedOut) {
            176.dp + (lockedHeaderTopPadding - 56.dp)
        } else {
            188.dp
        }
        val sheetMinHeight = (maxHeight - heroHeight).coerceAtLeast(0.dp)
        val sheetShape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)

        Column(
            modifier = Modifier
                .widthIn(max = 390.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
            // Area atas hijau: motif dekoratif + baris tombol kembali (<) & chip pengguna
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(heroHeight)
                    .clipToBounds()
            ) {
                if (state.isLockedOut) {
                    RingsPattern(
                        radii = listOf(50.dp, 95.dp, 140.dp),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .wrapContentSize(align = Alignment.TopEnd, unbounded = true)
                            .offset(x = 80.dp, y = (-80).dp)
                            .size(300.dp)
                    )

                    DotsPattern(
                        dotRadius = 1.5.dp,
                        step = 20.dp,
                        maskAtBottomRight = true,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(width = 170.dp, height = 90.dp)
                    )

                    PinTopActionBar(
                        initials = state.initials,
                        userName = state.userName,
                        enabled = !state.isLoading,
                        onBackClick = onSwitchAccount,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(start = 16.dp, top = lockedHeaderTopPadding, end = 28.dp)
                    )
                } else {
                    RingsPattern(
                        radii = listOf(48.dp, 92.dp, 136.dp),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .wrapContentSize(align = Alignment.TopEnd, unbounded = true)
                            .offset(x = 80.dp, y = (-80).dp)
                            .size(280.dp)
                    )

                    DotsPattern(
                        dotRadius = 1.5.dp,
                        step = 20.dp,
                        maskAtBottomRight = true,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(width = 160.dp, height = 90.dp)
                    )

                    PinTopActionBar(
                        initials = state.initials,
                        userName = state.userName,
                        enabled = !state.isLoading,
                        onBackClick = onSwitchAccount,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .statusBarsPadding()
                            .padding(start = 16.dp, top = 16.dp, end = 28.dp)
                    )
                }
            }

            if (state.isLockedOut) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = sheetMinHeight)
                        .clip(sheetShape)
                        .background(SurfaceWhite)
                        .navigationBarsPadding()
                        .padding(start = 28.dp, top = 28.dp, end = 28.dp, bottom = 24.dp)
                        .testTag("pin-keypad-sheet"),
                    contentAlignment = Alignment.Center
                ) {
                    LockCountdown(
                        remainingSeconds = state.lockoutSecondsRemaining,
                        applyOpticalOffset = true,
                        onForgotPin = onForgotPin?.let { callback ->
                            {
                                if (!state.isLoading) callback()
                            }
                        }
                    )
                }
            } else {
                // Kontainer putih menyelubungi bulatan PIN, pesan error, Lupa PIN?, dan keypad
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = sheetMinHeight)
                        .clip(sheetShape)
                        .background(SurfaceWhite)
                        .navigationBarsPadding()
                        .padding(start = 28.dp, top = 32.dp, end = 28.dp, bottom = 44.dp)
                        .testTag("pin-keypad-sheet"),
                    propagateMinConstraints = true
                ) {
                    PinInputPanel(
                        state = state,
                        showUnlockedAnnouncement = showUnlockedAnnouncement,
                        haptic = haptic,
                        onDigit = onDigit,
                        onBackspace = onBackspace,
                        onComplete = onComplete,
                        onForgotPin = onForgotPin,
                        onBiometricClick = onBiometricClick,
                    )
                }
            }
        }
    }
}

@Composable
private fun TabletPinLayout(
    maxWidth: Dp,
    state: PinUiState,
    showUnlockedAnnouncement: Boolean,
    haptic: androidx.compose.ui.hapticfeedback.HapticFeedback,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onComplete: (String) -> Unit,
    onSwitchAccount: () -> Unit,
    onForgotPin: (() -> Unit)?,
    onBiometricClick: (() -> Unit)? = null,
) {
    val heroWidth = if (maxWidth >= 920.dp) 520.dp else (maxWidth * 0.45f)
    val sheetShape = RoundedCornerShape(topStart = 40.dp, bottomStart = 40.dp)
    val heroPaddingStart = if (maxWidth >= 920.dp) 64.dp else 28.dp
    val heroPaddingEnd = if (maxWidth >= 920.dp) 76.dp else 56.dp
    val heroTitleSize = if (maxWidth >= 920.dp) 44.sp else 32.sp
    val heroSubtitleSize = if (maxWidth >= 920.dp) 17.sp else 15.sp

    Box(modifier = Modifier.fillMaxSize()) {
        // Panel hero hijau di kiri (selaras dengan TabletLoginLayout)
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .width(heroWidth)
                .fillMaxHeight()
                .clipToBounds()
        ) {
            RingsPattern(
                radii = listOf(70.dp, 130.dp, 190.dp),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .wrapContentSize(align = Alignment.TopStart, unbounded = true)
                    .offset(x = (-140).dp, y = (-140).dp)
                    .size(440.dp)
            )

            DotsPattern(
                dotRadius = 1.6.dp,
                step = 22.dp,
                maskAtBottomRight = false,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .size(width = 300.dp, height = 240.dp)
            )

            PinTopActionBar(
                initials = state.initials,
                userName = state.userName,
                enabled = !state.isLoading,
                onBackClick = onSwitchAccount,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(start = 16.dp, top = 24.dp, end = 64.dp)
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = heroPaddingStart, end = heroPaddingEnd),
                verticalArrangement = Arrangement.Center
            ) {
                HeroIconBox(
                    containerSize = 72.dp,
                    cornerRadius = 20.dp,
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.dagara_simbol),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(36.dp),
                    )
                }
                Spacer(modifier = Modifier.height(28.dp))
                HeroTitle(
                    text = LocalStoreIdentity.current.displayStoreName().ifBlank { AppBranding.PRODUCT_NAME },
                    fontSize = heroTitleSize,
                    lineBoxHeight = (heroTitleSize.value * 1.1f).dp
                )
                Spacer(modifier = Modifier.height(10.dp))
                HeroSubtitle(
                    text = "Sistem Kasir & Inventaris",
                    fontSize = heroSubtitleSize,
                    lineBoxHeight = (heroSubtitleSize.value * 1.21f).dp
                )
            }
        }

        // Panel putih di kanan: margin kiri overlap 40dp, radius 40dp kiri atas & bawah
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = heroWidth - 40.dp)
                .clip(sheetShape)
                .background(SurfaceWhite)
                .navigationBarsPadding()
                .padding(start = 40.dp)
                .testTag("pin-keypad-sheet")
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                contentAlignment = Alignment.Center
            ) {
                if (state.isLockedOut) {
                    LockCountdown(
                        remainingSeconds = state.lockoutSecondsRemaining,
                        applyOpticalOffset = false,
                        onForgotPin = onForgotPin?.let { callback ->
                            {
                                if (!state.isLoading) callback()
                            }
                        },
                        modifier = Modifier
                            .padding(horizontal = 28.dp, vertical = 40.dp)
                            .widthIn(max = 380.dp)
                    )
                } else {
                    PinInputPanel(
                        state = state,
                        showUnlockedAnnouncement = showUnlockedAnnouncement,
                        haptic = haptic,
                        onDigit = onDigit,
                        onBackspace = onBackspace,
                        onComplete = onComplete,
                        onForgotPin = onForgotPin,
                        onBiometricClick = onBiometricClick,
                        modifier = Modifier
                            .padding(horizontal = 28.dp, vertical = 40.dp)
                            .widthIn(max = 334.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PinTopActionBar(
    initials: String,
    userName: String,
    enabled: Boolean,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        PinBackButton(
            enabled = enabled,
            onClick = onBackClick,
            modifier = Modifier.testTag("pin-back-button")
        )

        Spacer(modifier = Modifier.width(12.dp))

        AccountChip(
            initials = initials,
            userName = userName,
            modifier = Modifier
                .weight(1f, fill = false)
                .testTag("pin-user-chip")
        )
    }
}

@Composable
private fun PinInputPanel(
    state: PinUiState,
    showUnlockedAnnouncement: Boolean,
    haptic: androidx.compose.ui.hapticfeedback.HapticFeedback,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onComplete: (String) -> Unit,
    onForgotPin: (() -> Unit)?,
    modifier: Modifier = Modifier,
    onBiometricClick: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        PinDotsSection(
            pinLength = state.pin.length,
            errorMessage = state.error,
            unlockStateDescription = if (showUnlockedAnnouncement) "Kunci PIN terbuka" else null
        )

        if (onForgotPin != null) {
            Spacer(modifier = Modifier.height(6.dp))
            ForgotPinLink(
                enabled = !state.isLoading,
                onClick = onForgotPin
            )
            Spacer(modifier = Modifier.height(24.dp))
        } else {
            Spacer(modifier = Modifier.height(32.dp))
        }

        val keypadEnabled = !state.isLoading && !state.isLockedOut
        PinKeypadGrid(
            enabled = keypadEnabled,
            onDigitClick = { digit ->
                if (!keypadEnabled || state.pin.length >= MaxPinLength) return@PinKeypadGrid
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                val nextPin = state.pin + digit
                onDigit(digit)
                if (nextPin.length == MaxPinLength) {
                    onComplete(nextPin)
                }
            },
            onBackspaceClick = {
                if (!keypadEnabled) return@PinKeypadGrid
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onBackspace()
            },
            onBiometricClick = onBiometricClick,
        )
    }
}

@Composable
internal fun AccountChip(
    initials: String,
    userName: String,
    modifier: Modifier = Modifier
) {
    val chipShape = RoundedCornerShape(22.dp)
    Row(
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(chipShape)
            .border(width = 1.dp, color = Color.White.copy(alpha = 0.32f), shape = chipShape)
            .semantics(mergeDescendants = true) {
                contentDescription = "Ganti akun, $userName"
            }
            .padding(start = 6.dp, top = 6.dp, end = 16.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(SurfaceWhite),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initials,
                fontFamily = KawanSans,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = (12f * 1.21f).sp,
                color = Brand,
                maxLines = 1,
                softWrap = false,
                style = TextStyle(
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                    lineHeightStyle = LineHeightStyle(
                        alignment = LineHeightStyle.Alignment.Center,
                        trim = LineHeightStyle.Trim.None
                    )
                )
            )
        }
        Text(
            text = userName,
            fontFamily = KawanSans,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = (14f * 1.21f).sp,
            color = OnBrand,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                platformStyle = PlatformTextStyle(includeFontPadding = false),
                lineHeightStyle = LineHeightStyle(
                    alignment = LineHeightStyle.Alignment.Center,
                    trim = LineHeightStyle.Trim.None
                )
            )
        )
    }
}

private val LockoutProgressTiersSeconds = longArrayOf(30L, 60L, 300L, 900L, 1800L)

internal fun resolveLockoutProgressTotalSeconds(
    remainingSeconds: Long,
    maxObservedSeconds: Long
): Long {
    val safeRemaining = remainingSeconds.coerceAtLeast(1L)
    val baseMax = maxOf(safeRemaining, maxObservedSeconds)
    return LockoutProgressTiersSeconds.firstOrNull { it >= baseMax } ?: baseMax
}

@Composable
internal fun LockCountdown(
    remainingSeconds: Long,
    applyOpticalOffset: Boolean,
    modifier: Modifier = Modifier,
    onForgotPin: (() -> Unit)? = null
) {
    val safeSeconds = remainingSeconds.coerceAtLeast(0L)
    val formattedCountdown = remember(safeSeconds) { formatPinLockoutCountdown(safeSeconds) }
    var announcedSeconds by remember { mutableStateOf(safeSeconds) }
    var maxObservedSeconds by remember { mutableLongStateOf(safeSeconds.coerceAtLeast(1L)) }

    if (safeSeconds > maxObservedSeconds) {
        maxObservedSeconds = safeSeconds
    }

    LaunchedEffect(safeSeconds) {
        if (safeSeconds <= 0L || safeSeconds % 10L == 0L || announcedSeconds <= 0L) {
            announcedSeconds = safeSeconds
        }
    }

    val totalSeconds = resolveLockoutProgressTotalSeconds(safeSeconds, maxObservedSeconds)
    val targetProgress = (safeSeconds.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = tween(durationMillis = 350, easing = LinearEasing),
        label = "lockout-progress"
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .then(if (applyOpticalOffset) Modifier.padding(bottom = 24.dp) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        val estimatedCountdownWidth = 170f * fontScale
        val countdownScale = if (maxWidth.value < estimatedCountdownWidth) {
            (maxWidth.value / estimatedCountdownWidth).coerceAtLeast(0.55f)
        } else {
            1f
        }
        val countdownFontSize = (52f * countdownScale).sp
        val countdownLineHeight = (58f * countdownScale).sp
        val useFixedLineBoxes = fontScale <= 1.05f

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics(mergeDescendants = true) {
                        liveRegion = LiveRegionMode.Polite
                        contentDescription = "PIN terkunci, coba lagi dalam $announcedSeconds detik"
                    }
                    .testTag("pin-locked-panel"),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Image(
                    painter = rememberVectorPainter(PinLockClosedIcon),
                    contentDescription = null,
                    modifier = Modifier.size(32.dp)
                )

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "PIN terkunci",
                    fontFamily = KawanSans,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.02).em,
                    lineHeight = 30.sp,
                    color = Ink,
                    textAlign = TextAlign.Center,
                    style = TextStyle(
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                        lineHeightStyle = LineHeightStyle(
                            alignment = LineHeightStyle.Alignment.Center,
                            trim = LineHeightStyle.Trim.None
                        )
                    ),
                    modifier = if (useFixedLineBoxes) {
                        Modifier
                            .height(30.dp)
                            .wrapContentHeight(align = Alignment.CenterVertically, unbounded = true)
                    } else {
                        Modifier
                    }
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "Terlalu banyak percobaan salah",
                    fontFamily = KawanSans,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Normal,
                    lineHeight = 20.sp,
                    color = Muted,
                    textAlign = TextAlign.Center,
                    style = TextStyle(
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                        lineHeightStyle = LineHeightStyle(
                            alignment = LineHeightStyle.Alignment.Center,
                            trim = LineHeightStyle.Trim.None
                        )
                    ),
                    modifier = if (useFixedLineBoxes) {
                        Modifier
                            .height(20.dp)
                            .wrapContentHeight(align = Alignment.CenterVertically, unbounded = true)
                    } else {
                        Modifier
                    }
                )

                Spacer(modifier = Modifier.height(32.dp))

                Text(
                    text = "Coba lagi dalam",
                    fontFamily = KawanSans,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 16.sp,
                    color = Muted,
                    textAlign = TextAlign.Center,
                    style = TextStyle(
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                        lineHeightStyle = LineHeightStyle(
                            alignment = LineHeightStyle.Alignment.Center,
                            trim = LineHeightStyle.Trim.None
                        )
                    ),
                    modifier = if (useFixedLineBoxes) {
                        Modifier
                            .height(16.dp)
                            .wrapContentHeight(align = Alignment.CenterVertically, unbounded = true)
                    } else {
                        Modifier
                    }
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = formattedCountdown,
                    fontFamily = KawanSans,
                    fontSize = countdownFontSize,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.03).em,
                    lineHeight = countdownLineHeight,
                    color = FieldErrorColor,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                    style = TextStyle(
                        fontFeatureSettings = "tnum",
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                        lineHeightStyle = LineHeightStyle(
                            alignment = LineHeightStyle.Alignment.Center,
                            trim = LineHeightStyle.Trim.None
                        )
                    ),
                    modifier = Modifier
                        .then(
                            if (useFixedLineBoxes) {
                                Modifier
                                    .height(58.dp)
                                    .wrapContentHeight(align = Alignment.CenterVertically, unbounded = true)
                            } else {
                                Modifier
                            }
                        )
                        .testTag("pin-locked-countdown")
                )

                Spacer(modifier = Modifier.height(16.dp))

                Box(
                    modifier = Modifier
                        .width(160.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(ChipBg)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(fraction = animatedProgress)
                            .clip(CircleShape)
                            .background(FieldErrorColor)
                    )
                }
            }

            if (onForgotPin != null) {
                Spacer(modifier = Modifier.height(28.dp))
                ForgotPinLink(
                    enabled = true,
                    onClick = onForgotPin
                )
            }
        }
    }
}

@Composable
private fun PinDotsSection(
    pinLength: Int,
    errorMessage: String?,
    unlockStateDescription: String? = null
) {
    PinDots(
        pinLength = pinLength,
        errorMessage = errorMessage,
        unlockStateDescription = unlockStateDescription
    )
}

@Composable
internal fun PinDots(
    pinLength: Int,
    errorMessage: String?,
    modifier: Modifier = Modifier,
    totalDigits: Int = MaxPinLength,
    shakeTrigger: Int = 0,
    errorFontSize: TextUnit = 12.sp,
    errorLineHeight: TextUnit = 16.sp,
    errorTopSpacing: Dp = 8.dp,
    unlockStateDescription: String? = null
) {
    val hasError = !errorMessage.isNullOrBlank()
    val shakeOffset = remember { Animatable(0f) }

    LaunchedEffect(errorMessage, shakeTrigger) {
        if (!errorMessage.isNullOrBlank() || shakeTrigger > 0) {
            shakeOffset.snapTo(0f)
            shakeOffset.animateTo(
                targetValue = 0f,
                animationSpec = keyframes {
                    durationMillis = 300
                    0f at 0
                    (-8f) at 60
                    8f at 120
                    (-6f) at 180
                    6f at 240
                    0f at 300
                }
            )
        } else {
            shakeOffset.snapTo(0f)
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier
                .offset { IntOffset(shakeOffset.value.dp.roundToPx(), 0) }
                .semantics {
                    contentDescription = "$pinLength dari $totalDigits digit terisi"
                    if (!unlockStateDescription.isNullOrBlank()) {
                        stateDescription = unlockStateDescription
                    }
                    liveRegion = LiveRegionMode.Polite
                }
                .testTag("pin-dots-row"),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(totalDigits) { index ->
                val filled = index < pinLength
                val dotModifier = when {
                    hasError -> Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(FieldErrorColor)
                    filled -> Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(Brand)
                    else -> Modifier
                        .size(16.dp)
                        .border(width = 1.5.dp, color = FieldBorder, shape = CircleShape)
                }
                Box(modifier = dotModifier.testTag("pin-dot-$index"))
            }
        }

        Spacer(modifier = Modifier.height(errorTopSpacing))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 18.dp),
            contentAlignment = Alignment.Center
        ) {
            if (hasError) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { liveRegion = LiveRegionMode.Assertive }
                        .testTag("pin-error-text"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = errorMessage!!,
                        fontFamily = KawanSans,
                        fontSize = errorFontSize,
                        fontWeight = FontWeight.Normal,
                        lineHeight = errorLineHeight,
                        color = FieldErrorColor,
                        textAlign = TextAlign.Center,
                        style = TextStyle(
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                            lineHeightStyle = LineHeightStyle(
                                alignment = LineHeightStyle.Alignment.Center,
                                trim = LineHeightStyle.Trim.None
                            )
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun PinKeypadGrid(
    enabled: Boolean,
    onDigitClick: (String) -> Unit,
    onBackspaceClick: () -> Unit,
    onBiometricClick: (() -> Unit)? = null,
) {
    PinKeypad(
        enabled = enabled,
        onDigitClick = onDigitClick,
        onBackspaceClick = onBackspaceClick,
        buttonHeight = 64.dp,
        spacing = 12.dp,
        enableHaptics = false,
        onBiometricClick = onBiometricClick,
    )
}

@Composable
internal fun PinKeypad(
    enabled: Boolean,
    onDigitClick: (String) -> Unit,
    onBackspaceClick: () -> Unit,
    modifier: Modifier = Modifier,
    buttonHeight: Dp = 64.dp,
    spacing: Dp = 12.dp,
    digitFontSize: TextUnit = 24.sp,
    backspaceIconSize: Dp = 26.dp,
    enableHaptics: Boolean = false,
    onBiometricClick: (() -> Unit)? = null,
) {
    val hapticFeedback = LocalHapticFeedback.current
    fun triggerDigit(digit: String) {
        if (enableHaptics) {
            hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        onDigitClick(digit)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(spacing)
    ) {
        listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9")
        ).forEach { rowDigits ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing)
            ) {
                rowDigits.forEach { digit ->
                    PinKeyButton(
                        enabled = enabled,
                        buttonHeight = buttonHeight,
                        onClick = { triggerDigit(digit) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pin-key-$digit")
                    ) {
                        Text(
                            text = digit,
                            fontFamily = KawanSans,
                            fontSize = digitFontSize,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = (digitFontSize.value * 1.21f).sp,
                            color = Ink,
                            style = TextStyle(
                                fontFeatureSettings = "tnum",
                                platformStyle = PlatformTextStyle(includeFontPadding = false),
                                lineHeightStyle = LineHeightStyle(
                                    alignment = LineHeightStyle.Alignment.Center,
                                    trim = LineHeightStyle.Trim.None
                                )
                            )
                        )
                    }
                }
            }
        }

        // Baris bawah: biometrik (khusus owner jika aktif) / slot kosong, 0, hapus
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing)
        ) {
            if (onBiometricClick != null) {
                PinKeyButton(
                    enabled = enabled,
                    buttonHeight = buttonHeight,
                    onClick = onBiometricClick,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { contentDescription = "Buka kunci dengan biometrik" }
                        .testTag("pin-biometric-button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Fingerprint,
                        contentDescription = null,
                        tint = Brand,
                        modifier = Modifier.size(26.dp)
                    )
                }
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }
            PinKeyButton(
                enabled = enabled,
                buttonHeight = buttonHeight,
                onClick = { triggerDigit("0") },
                modifier = Modifier
                    .weight(1f)
                    .testTag("pin-key-0")
            ) {
                Text(
                    text = "0",
                    fontFamily = KawanSans,
                    fontSize = digitFontSize,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = (digitFontSize.value * 1.21f).sp,
                    color = Ink,
                    style = TextStyle(
                        fontFeatureSettings = "tnum",
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                        lineHeightStyle = LineHeightStyle(
                            alignment = LineHeightStyle.Alignment.Center,
                            trim = LineHeightStyle.Trim.None
                        )
                    )
                )
            }
            PinKeyButton(
                enabled = enabled,
                buttonHeight = buttonHeight,
                onClick = {
                    if (enableHaptics) {
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onBackspaceClick()
                },
                modifier = Modifier
                    .weight(1f)
                    .semantics { contentDescription = "Hapus digit" }
                    .testTag("pin-key-backspace")
            ) {
                PinBackspaceIcon(modifier = Modifier.size(backspaceIconSize))
            }
        }
    }
}

@Composable
private fun PinKeyButton(
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    buttonHeight: Dp = 64.dp,
    content: @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val containerColor = if (isPressed) KeyPressedBg else ChipBg

    Box(
        modifier = modifier
            .height(buttonHeight)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(RoundedCornerShape(RadiusControl))
            .background(containerColor)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun PinBackButton(
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(48.dp)
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .semantics { contentDescription = "Kembali ke login" },
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = rememberVectorPainter(PinChevronLeftIcon),
            contentDescription = null,
            modifier = Modifier.size(24.dp)
        )
    }
}

private val PinChevronLeftIcon: ImageVector by lazy {
    buildPinStrokeIcon(
        name = "PinChevronLeft",
        paths = listOf("M15 5l-7 7 7 7"),
        color = OnBrand
    )
}

private val PinLockClosedIcon: ImageVector by lazy {
    buildPinStrokeIcon(
        name = "PinLockClosed",
        paths = listOf(
            "M7.5,10 L16.5,10 A2.5,2.5 0 0,1 19,12.5 L19,17.5 A2.5,2.5 0 0,1 16.5,20 L7.5,20 A2.5,2.5 0 0,1 5,17.5 L5,12.5 A2.5,2.5 0 0,1 7.5,10 Z",
            "M8 10V7.5a4 4 0 0 1 8 0V10",
            "M12 14.5v2"
        ),
        color = FieldErrorColor
    )
}

private fun buildPinStrokeIcon(
    name: String,
    paths: List<String>,
    color: Color,
    strokeWidth: Float = 1.8f
): ImageVector {
    val builder = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    )
    val brush = SolidColor(color)
    paths.forEach { d ->
        builder.addPath(
            pathData = PathParser().parsePathString(d).toNodes(),
            fill = null,
            stroke = brush,
            strokeLineWidth = strokeWidth,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        )
    }
    return builder.build()
}

@Composable
private fun ForgotPinLink(
    enabled: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .height(48.dp)
            .clip(RoundedCornerShape(RadiusControl))
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 12.dp)
            .testTag("pin-forgot-pin"),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "Lupa PIN?",
            fontFamily = KawanSans,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = (14f * 1.21f).sp,
            color = Brand,
            style = TextStyle(
                platformStyle = PlatformTextStyle(includeFontPadding = false),
                lineHeightStyle = LineHeightStyle(
                    alignment = LineHeightStyle.Alignment.Center,
                    trim = LineHeightStyle.Trim.None
                )
            )
        )
    }
}

@Composable
private fun PinBackspaceIcon(modifier: Modifier = Modifier) {
    val bodyPath = remember {
        PathParser().parsePathString("M9 5h11a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1H9l-6-7z").toPath()
    }
    val cross1Path = remember { PathParser().parsePathString("M12.5 9.5l5 5").toPath() }
    val cross2Path = remember { PathParser().parsePathString("M17.5 9.5l-5 5").toPath() }

    Canvas(modifier = modifier) {
        val scale = size.width / 24f
        val stroke = Stroke(
            width = 1.8f,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
        withTransform({ scale(scale, scale, Offset.Zero) }) {
            drawPath(path = bodyPath, color = Muted, style = stroke)
            drawPath(path = cross1Path, color = Muted, style = stroke)
            drawPath(path = cross2Path, color = Muted, style = stroke)
        }
    }
}

@Preview(name = "PIN - Kosong (390x844)", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
fun PinEmptyDesignPreview() {
    DagaraTheme {
        PinScreen(
            state = PinUiState(),
            onDigit = {},
            onBackspace = {},
            onComplete = {},
            onSwitchAccount = {}
        )
    }
}

@Preview(name = "PIN - 3 Digit Terisi (390x844)", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
fun PinFilled3DesignPreview() {
    DagaraTheme {
        PinScreen(
            state = PinUiState(pin = "123"),
            onDigit = {},
            onBackspace = {},
            onComplete = {},
            onSwitchAccount = {}
        )
    }
}

@Preview(name = "PIN - Tablet (1024x768)", widthDp = 1024, heightDp = 768, showBackground = true)
@Composable
fun PinTabletDesignPreview() {
    DagaraTheme {
        PinScreen(
            state = PinUiState(pin = "123"),
            onDigit = {},
            onBackspace = {},
            onComplete = {},
            onSwitchAccount = {}
        )
    }
}

@Preview(name = "PIN - Error PIN Salah (390x844)", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
fun PinErrorDesignPreview() {
    DagaraTheme {
        PinScreen(
            state = PinUiState(error = "PIN salah. Silakan coba lagi."),
            onDigit = {},
            onBackspace = {},
            onComplete = {},
            onSwitchAccount = {}
        )
    }
}

@Preview(name = "PIN - Terkunci Ponsel (390x844)", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
fun PinLockedPhoneDesignPreview() {
    DagaraTheme {
        PinScreen(
            state = PinUiState(
                userName = "kasir1",
                initials = "K1",
                isLockedOut = true,
                lockoutSecondsRemaining = 26L
            ),
            onDigit = {},
            onBackspace = {},
            onComplete = {},
            onSwitchAccount = {}
        )
    }
}

@Preview(name = "PIN - Terkunci Tablet (1024x768)", widthDp = 1024, heightDp = 768, showBackground = true)
@Composable
fun PinLockedTabletDesignPreview() {
    DagaraTheme {
        PinScreen(
            state = PinUiState(
                userName = "kasir1",
                initials = "K1",
                isLockedOut = true,
                lockoutSecondsRemaining = 26L
            ),
            onDigit = {},
            onBackspace = {},
            onComplete = {},
            onSwitchAccount = {}
        )
    }
}

@Preview(name = "PIN - Terkunci Tablet Portrait (800x1280)", widthDp = 800, heightDp = 1280, showBackground = true)
@Composable
fun PinLockedTabletPortraitDesignPreview() {
    DagaraTheme {
        PinScreen(
            state = PinUiState(
                userName = "kasir1",
                initials = "K1",
                isLockedOut = true,
                lockoutSecondsRemaining = 26L
            ),
            onDigit = {},
            onBackspace = {},
            onComplete = {},
            onSwitchAccount = {}
        )
    }
}

@Preview(name = "PIN - AppAlert Error (390x844)", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
fun PinAlertErrorDesignPreview() {
    DagaraTheme {
        PinScreen(
            state = PinUiState(
                alert = LoginAlertState(
                    type = AlertType.Error,
                    title = "Tidak dapat terhubung",
                    message = "Periksa koneksi internet.",
                    actionLabel = "Coba lagi"
                )
            ),
            onDigit = {},
            onBackspace = {},
            onComplete = {},
            onSwitchAccount = {}
        )
    }
}
