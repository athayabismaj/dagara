package id.dagara.app.ui.kasir.kunci

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.auth.PinUnlockService
import id.dagara.app.ui.auth.ForgotPinEntryState
import id.dagara.app.ui.auth.LocalQuickPinLockClockConfig
import id.dagara.app.ui.auth.LogoutConfirmation
import id.dagara.app.ui.auth.QuickPinLockViewModel
import id.dagara.app.ui.auth.pin.PinPageActions
import id.dagara.app.ui.checkout.components.LocalUncertainOrders
import id.dagara.app.ui.components.TopFloatingCapsule
import id.dagara.app.ui.theme.rememberDagaraColors
import kotlinx.coroutines.delay

/** Mengunci layar kasir dari menu sidebar; `null` di pratinjau dan test tampilan. */
internal val LocalKasirLock = staticCompositionLocalOf<(() -> Unit)?> { null }

/** Layar kasir sedang terkunci: pemindai berhenti dan pop up tidak ditampilkan. */
internal val LocalKasirTerkunci = compositionLocalOf { false }

/** Pesan sesaat di layar kunci, misalnya setelah PIN baru tersimpan atau kode gagal dikirim. */
internal data class KasirLockNotice(val message: String, val isError: Boolean, val onShown: () -> Unit)

/**
 * Satu layar kunci untuk semua halaman kasir. Halaman di bawahnya tidak ditutup, jadi keranjang, isian, dan pesanan
 * yang belum pasti tetap ada setelah PIN dimasukkan. Tampil di jendela sendiri supaya menutup lembar yang masih terbuka.
 * [userKey] memisahkan hitungan kunci tiap kasir di HP yang dipakai bergantian.
 */
@Composable
internal fun KasirLockHost(
    userName: String,
    userKey: String,
    pinUnlockService: PinUnlockService?,
    onForgotPin: () -> Unit,
    onLogout: () -> Unit,
    forgotPin: ForgotPinEntryState = ForgotPinEntryState(),
    notice: KasirLockNotice? = null,
) {
    val clock = LocalQuickPinLockClockConfig.current
    val viewModel = viewModel<QuickPinLockViewModel>(
        key = "kasir_kunci:$userKey",
        factory = QuickPinLockViewModel.factory(
            pinUnlockService = pinUnlockService,
            clockMillis = clock.clockMillis,
            elapsedRealtimeMillis = clock.elapsedRealtimeMillis,
            lockoutTickIntervalMillis = clock.lockoutTickIntervalMillis,
        ),
    )
    val lock by viewModel.uiState.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    val colors = rememberDagaraColors()
    var isLoggingOut by remember { mutableStateOf(false) }
    var windowNumber by remember { mutableIntStateOf(0) }

    LaunchedEffect(viewModel) { viewModel.lockScreen() }
    DisposableEffect(viewModel) {
        onDispose { if (activity?.isChangingConfigurations != true) viewModel.onScreenClosed() }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshLockout() }

    key(windowNumber) {
        Dialog(
            onDismissRequest = { activity?.moveTaskToBack(true) },
            properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            StayOnTop(isPaused = isLoggingOut, onCovered = { windowNumber++ })
            KasirLockScreen(
                userName = userName,
                lock = lock,
                actions = PinPageActions(
                    onDigit = viewModel::appendDigit,
                    onDelete = viewModel::deleteDigit,
                    onClear = { viewModel.updatePinInput("") },
                    onForgotPin = onForgotPin,
                    onSwitchAccount = { isLoggingOut = true },
                    onLogout = { isLoggingOut = true },
                ),
                forgotPin = forgotPin,
                colors = colors,
                systemBars = { hasDarkStatusIcons -> PlainWindow(hasDarkStatusIcons, hasDarkNavigationIcons = !colors.isDark) },
                notice = {
                    TopFloatingCapsule(
                        message = notice?.message,
                        isError = notice?.isError == true,
                        onDismiss = { notice?.onShown?.invoke() },
                        preferLocalRender = true,
                        modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                },
            )
            if (isLoggingOut) {
                // Pesanan yang belum pasti hanya bisa diperiksa setelah PIN dimasukkan, jadi di sini cukup diingatkan.
                CompositionLocalProvider(LocalUncertainOrders provides LocalUncertainOrders.current.copy(canCheck = false)) {
                    LogoutConfirmation(onDismiss = { isLoggingOut = false }, onLogout = onLogout, colors = colors)
                }
            }
        }
    }
}

/** Tanpa animasi dan peredup, jadi isi halaman tidak terlihat memudar di balik layar kunci. */
@Composable
private fun PlainWindow(hasDarkStatusIcons: Boolean, hasDarkNavigationIcons: Boolean) {
    val view = LocalView.current
    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
        window.setDimAmount(0f)
        window.setWindowAnimations(0)
        WindowCompat.getInsetsController(window, view).run {
            isAppearanceLightStatusBars = hasDarkStatusIcons
            isAppearanceLightNavigationBars = hasDarkNavigationIcons
        }
    }
}

/**
 * Lembar yang baru terbuka setelah layar dikunci, misalnya struk pembayaran yang baru selesai, muncul di atas jendela ini.
 * Jendelanya dibuat ulang satu kali supaya kembali paling atas.
 */
@Composable
private fun StayOnTop(isPaused: Boolean, onCovered: () -> Unit) {
    val isFocused = LocalWindowInfo.current.isWindowFocused
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentOnCovered by rememberUpdatedState(onCovered)
    var wasFocused by remember { mutableStateOf(false) }
    LaunchedEffect(isFocused, isPaused) {
        if (isFocused) wasFocused = true
        if (isFocused || isPaused || !wasFocused) return@LaunchedEffect
        delay(REFOCUS_DELAY_MILLIS)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) currentOnCovered()
    }
}

private const val REFOCUS_DELAY_MILLIS = 250L
