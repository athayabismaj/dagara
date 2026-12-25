package id.dagara.app.ui.dashboard.cashier

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.DagaraApplication
import id.dagara.app.data.auth.PinUnlockService
import id.dagara.app.ui.auth.LocalPinUnlockService
import id.dagara.app.ui.auth.LocalQuickPinLockClockConfig
import id.dagara.app.ui.auth.QuickPinLockController
import id.dagara.app.ui.auth.QuickPinLockUiState
import id.dagara.app.ui.auth.QuickPinLockViewModel

enum class CashierDestination {
    Dashboard,
    Pos,
    CashSession,
    TransactionHistory,
    Customers,
    Receivables,
    ReceivablePayments,
    SyncData,
    Menu,
    Profile,
    Settings
}

internal class CashierQuickPinLockHostState(
    val uiState: QuickPinLockUiState,
    val onLock: () -> Unit,
    val onPinChange: (String) -> Unit,
    val onUnlock: () -> Unit,
)

@Composable
internal fun rememberCashierQuickPinLockHostState(
    keySuffix: String,
    onLockScreen: (() -> Unit)? = null,
    pinUnlockService: PinUnlockService? = null,
): CashierQuickPinLockHostState {
    val context = LocalContext.current
    val appContainer = (context.applicationContext as? DagaraApplication)?.appContainer
    val effectivePinUnlockService = pinUnlockService ?: LocalPinUnlockService.current ?: appContainer?.pinUnlockService
    val clockConfig = LocalQuickPinLockClockConfig.current
    val viewModelStoreOwner = LocalViewModelStoreOwner.current
    val lockViewModel = if (onLockScreen == null && viewModelStoreOwner != null) {
        viewModel<QuickPinLockViewModel>(
            viewModelStoreOwner = viewModelStoreOwner,
            key = "cashier_quick_pin_lock_$keySuffix",
            factory = QuickPinLockViewModel.factory(
                pinUnlockService = effectivePinUnlockService,
                clockMillis = clockConfig.clockMillis,
                elapsedRealtimeMillis = clockConfig.elapsedRealtimeMillis,
                lockoutTickIntervalMillis = clockConfig.lockoutTickIntervalMillis,
            ),
        )
    } else {
        null
    }
    val fallbackScope = rememberCoroutineScope()
    val fallbackController = if (onLockScreen == null && lockViewModel == null) {
        remember(effectivePinUnlockService, clockConfig) {
            QuickPinLockController(
                scope = fallbackScope,
                pinUnlockService = effectivePinUnlockService,
                clockMillis = clockConfig.clockMillis,
                elapsedRealtimeMillis = clockConfig.elapsedRealtimeMillis,
                lockoutTickIntervalMillis = clockConfig.lockoutTickIntervalMillis,
            )
        }
    } else {
        null
    }
    if (fallbackController != null) {
        DisposableEffect(fallbackController) {
            onDispose { fallbackController.clear() }
        }
    }
    val quickPinLockState by (
        lockViewModel?.uiState ?: fallbackController?.uiState
        )?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(QuickPinLockUiState()) }

    val lifecycleOwner = LocalLifecycleOwner.current
    if (onLockScreen == null && quickPinLockState.isScreenLocked) {
        DisposableEffect(lifecycleOwner, lockViewModel, fallbackController) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    lockViewModel?.refreshLockout() ?: fallbackController?.refreshLockout()
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
            }
        }
    }

    return CashierQuickPinLockHostState(
        uiState = quickPinLockState,
        onLock = {
            if (onLockScreen != null) {
                onLockScreen()
            } else {
                lockViewModel?.lockScreen() ?: fallbackController?.lockScreen()
            }
        },
        onPinChange = { pin ->
            lockViewModel?.updatePinInput(pin) ?: fallbackController?.updatePinInput(pin)
        },
        onUnlock = {
            lockViewModel?.unlockScreen() ?: fallbackController?.unlockScreen()
        },
    )
}

@Composable
internal fun CashierQuickPinLockHostOverlay(
    userName: String,
    enabled: Boolean,
    lockHost: CashierQuickPinLockHostState,
) {
    if (enabled && lockHost.uiState.isScreenLocked) {
        id.dagara.app.ui.checkout.components.QuickPinLockOverlay(
            cashierName = userName,
            pinInput = lockHost.uiState.pinInput,
            errorMessage = lockHost.uiState.errorMessage,
            onPinChange = lockHost.onPinChange,
            onUnlock = lockHost.onUnlock,
            isLoading = lockHost.uiState.isUnlocking,
            isLockedOut = lockHost.uiState.isLockedOut,
        )
    }
}
