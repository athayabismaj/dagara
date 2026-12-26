package id.dagara.app.ui.kasir.keranjang

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.dagara.app.data.repository.ManagerApprovalRepository
import id.dagara.app.ui.checkout.CheckoutEvent
import id.dagara.app.ui.checkout.CheckoutViewModel
import id.dagara.app.ui.common.UiText
import id.dagara.app.ui.components.TopFloatingCapsule
import id.dagara.app.ui.kasir.jual.SHIFT_REQUIRED_MESSAGE
import id.dagara.app.ui.kasir.jual.TapGuard
import id.dagara.app.ui.kasir.shared.isTabletWidth
import id.dagara.app.ui.kasir.shell.KasirMenu
import id.dagara.app.ui.kasir.shell.KasirShell
import id.dagara.app.ui.kasir.shell.KasirTujuan
import id.dagara.app.ui.kasir.shell.LocalKasirNavigator
import id.dagara.app.ui.produk.shared.OnScreenResumed
import kotlinx.coroutines.flow.filterNotNull

/** Halaman Keranjang di HP. Di tablet keranjang sudah ada di samping daftar produk, jadi halaman ini langsung kembali ke sana. */
@Composable
internal fun KeranjangRoute(
    userName: String,
    role: String,
    viewModel: CheckoutViewModel,
    managerApprovalRepository: ManagerApprovalRepository,
    onBack: () -> Unit,
    onNavigateToPayment: () -> Unit,
    onNavigateToReceipt: (String) -> Unit,
    onLogout: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val navigator = LocalKasirNavigator.current
    var message by remember { mutableStateOf<String?>(null) }
    val taps = remember { TapGuard() }

    val isTablet = isTabletWidth()
    LaunchedEffect(isTablet) { if (isTablet) onBack() }
    OnScreenResumed {
        viewModel.refreshCashSessionOnResume()
        viewModel.refreshProductsIfDue()
    }
    LaunchedEffect(viewModel) {
        viewModel.errorEvent.filterNotNull().collect { error ->
            message = (error as UiText.DynamicString).value
            viewModel.clearErrorEvent()
        }
    }
    LaunchedEffect(state.completedSale) {
        val receiptId = state.completedSale?.receiptId ?: return@LaunchedEffect
        viewModel.startNewSale()
        onNavigateToReceipt(receiptId)
    }
    LaunchedEffect(viewModel) {
        viewModel.checkoutEvents.collect { event ->
            when (event) {
                CheckoutEvent.OpenPayment -> onNavigateToPayment()
            }
        }
    }

    val actions = remember(viewModel, navigator) {
        keranjangActions(viewModel, onOpenShift = { navigator?.invoke(KasirTujuan.KAS_SHIFT) }).run {
            copy(onPay = { taps.run(onPay) }, onRecheck = { taps.run(onRecheck) }, onOpenShift = { taps.run(onOpenShift) })
        }
    }
    KasirShell(
        userName = userName,
        role = role,
        activeMenu = KasirMenu.KASIR,
        lockKey = "keranjang",
        onLogout = onLogout,
        onLockScreen = viewModel::lockScreen,
    ) {
        KeranjangScreen(
            state = state,
            actions = actions,
            onBack = onBack,
            onScan = { code ->
                if (state.hasActiveCashSession) viewModel.onScanBarcode(code, context) else message = SHIFT_REQUIRED_MESSAGE
            },
        )
        TopFloatingCapsule(
            message = message ?: state.quickFeedbackMessage ?: state.scanNotification,
            isError = message != null,
            onDismiss = {
                message = null
                viewModel.clearQuickFeedback()
                viewModel.clearScanNotification()
            },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .zIndex(99f),
        )
    }
    KeranjangSheets(state, viewModel, managerApprovalRepository, onOpenCart = {})
    CheckoutScreenLock(userName, state, viewModel)
}
