package id.dagara.app.ui.kasir.keranjang

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.dagara.app.data.repository.ManagerApprovalRepository
import id.dagara.app.ui.components.notifications.LocalNotifCenter
import id.dagara.app.ui.components.notifications.NotifOnce
import id.dagara.app.ui.checkout.CheckoutEvent
import id.dagara.app.ui.checkout.CheckoutViewModel
import id.dagara.app.ui.kasir.jual.SHIFT_REQUIRED_NOTIF
import id.dagara.app.ui.kasir.jual.TapGuard
import id.dagara.app.ui.kasir.shared.isTabletWidth
import id.dagara.app.ui.kasir.shell.KasirMenu
import id.dagara.app.ui.kasir.shell.KasirShell
import id.dagara.app.ui.kasir.shell.KasirTujuan
import id.dagara.app.ui.kasir.shell.LocalKasirNavigator
import id.dagara.app.ui.produk.shared.OnScreenResumed

/** Halaman Keranjang di HP. Di tablet keranjang sudah ada di samping daftar produk, jadi halaman ini langsung kembali ke sana. */
@Composable
internal fun KeranjangRoute(
    userName: String,
    role: String,
    viewModel: CheckoutViewModel,
    managerApprovalRepository: ManagerApprovalRepository,
    onBack: () -> Unit,
    onNavigateToPayment: () -> Unit,
    onLogout: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val navigator = LocalKasirNavigator.current
    val notifCenter = LocalNotifCenter.current
    val taps = remember { TapGuard() }

    val isTablet = isTabletWidth()
    LaunchedEffect(isTablet) { if (isTablet) onBack() }
    OnScreenResumed {
        viewModel.refreshCashSessionOnResume()
        viewModel.refreshProductsIfDue()
    }
    NotifOnce(state.notice, viewModel::clearNotice) { it }
    // Pesanan yang belum pasti ternyata tersimpan: lembar berhasilnya tampil di halaman Kasir.
    LaunchedEffect(state.completedSale != null) { if (state.completedSale != null) onBack() }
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
        onLogout = onLogout,
    ) {
        KeranjangScreen(
            state = state,
            actions = actions,
            onBack = onBack,
            onScan = { code ->
                if (state.hasActiveCashSession) viewModel.onScanBarcode(code, context) else notifCenter?.show(SHIFT_REQUIRED_NOTIF)
            },
        )
    }
    KeranjangSheets(state, viewModel, managerApprovalRepository, onOpenCart = {})
}
