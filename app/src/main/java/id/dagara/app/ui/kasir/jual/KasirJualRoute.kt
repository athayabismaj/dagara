package id.dagara.app.ui.kasir.jual

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.dagara.app.data.hours.ShopHours
import id.dagara.app.data.repository.ManagerApprovalRepository
import id.dagara.app.navigation.effectiveCapabilitiesFor
import id.dagara.app.ui.checkout.CheckoutEvent
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.CheckoutViewModel
import id.dagara.app.ui.checkout.CompletedSale
import id.dagara.app.ui.components.notifications.LocalNotifCenter
import id.dagara.app.ui.components.notifications.Notif
import id.dagara.app.ui.components.notifications.NotifKind
import id.dagara.app.ui.components.notifications.NotifOnce
import id.dagara.app.ui.kasir.keranjang.KeranjangSheets
import id.dagara.app.ui.kasir.keranjang.keranjangActions
import id.dagara.app.ui.kasir.kunci.LocalKasirTerkunci
import id.dagara.app.ui.kasir.shared.isTabletWidth
import id.dagara.app.ui.kasir.shell.KasirMenu
import id.dagara.app.ui.kasir.shell.KasirShell
import id.dagara.app.ui.kasir.shell.KasirTujuan
import id.dagara.app.ui.kasir.shell.LocalKasirNavigator
import id.dagara.app.ui.kasir.shell.LocalKasirSidebarSignals
import id.dagara.app.ui.kasir.shell.buildKasirSidebar
import id.dagara.app.ui.kasir.shell.hasAnyMark
import id.dagara.app.ui.kasir.shell.rememberKasirDrawerState
import id.dagara.app.ui.kasir.shift.rememberPastClosing
import id.dagara.app.ui.produk.shared.OnScreenResumed
import kotlinx.coroutines.delay

internal val SHIFT_REQUIRED_NOTIF = Notif(NotifKind.TERTAHAN, "Shift belum dibuka", "Buka shift dulu untuk mulai berjualan")
internal val EXIT_NOTIF = Notif(NotifKind.INFO, "Tekan sekali lagi untuk keluar", "Keranjang tetap tersimpan")

@Composable
internal fun KasirJualRoute(
    userName: String,
    role: String,
    viewModel: CheckoutViewModel,
    managerApprovalRepository: ManagerApprovalRepository,
    shopHours: ShopHours,
    onCartClick: () -> Unit,
    onPayClick: () -> Unit,
    onLogout: () -> Unit,
    /** Kata cari dari Notifikasi atau Kalkulator, sekali pakai. */
    requestedSearch: String? = null,
    onSearchOpened: () -> Unit = {},
    /** Lembar "Pembayaran berhasil"; penjualannya sudah tersimpan. */
    completedSale: @Composable (CompletedSale) -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val navigator = LocalKasirNavigator.current
    val sidebarSignals = LocalKasirSidebarSignals.current
    val capabilities = effectiveCapabilitiesFor(role)
    val drawer = rememberKasirDrawerState()
    val notifCenter = LocalNotifCenter.current
    var isSearchOpen by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(requestedSearch) {
        val query = requestedSearch ?: return@LaunchedEffect
        isSearchOpen = true
        viewModel.searchAllProducts(query)
        onSearchOpened()
    }
    OnScreenResumed {
        viewModel.refreshCashSessionOnResume()
        viewModel.refreshProductsIfDue()
    }
    LaunchedEffect(state.isOfflineMode) { if (!state.isOfflineMode) viewModel.refreshProductsIfDue() }
    NotifOnce(state.notice, viewModel::clearNotice) { notice ->
        // Kegagalan pindaian sudah tampil di lembar pindai.
        notice.takeUnless { state.isCameraScannerOpen && state.lastScan?.problem != null }
    }
    LaunchedEffect(viewModel) {
        viewModel.checkoutEvents.collect { event ->
            when (event) {
                CheckoutEvent.OpenPayment -> onPayClick()
            }
        }
    }
    fun closeSearch() {
        isSearchOpen = false
        if (viewModel.uiState.value.searchQuery.isNotEmpty()) viewModel.onSearchChanged("")
    }

    fun requireShift(action: () -> Unit) {
        if (state.hasActiveCashSession) action() else notifCenter?.show(shiftRequiredNotif(state))
    }

    val isExitArmed = rememberExitGuard(state.cartItems.isNotEmpty())
    LaunchedEffect(isExitArmed) { if (isExitArmed) notifCenter?.show(EXIT_NOTIF) }
    // Didaftarkan setelah penjaga keluar, jadi pencarian ditutup lebih dulu.
    BackHandler(enabled = isSearchOpen || state.searchQuery.isNotEmpty(), onBack = ::closeSearch)

    val actions = KasirJualActions(
        onMenuClick = drawer::open,
        onPrinterClick = { navigator?.invoke(KasirTujuan.PRINTER) },
        onSearchOpenChange = { isOpen -> if (isOpen) isSearchOpen = true else closeSearch() },
        onSearchChanged = viewModel::onSearchChanged,
        onSubmitSearch = { requireShift { viewModel.submitSearch(context) } },
        onCategorySelected = { categoryId ->
            closeSearch()
            viewModel.selectCategory(categoryId)
        },
        onFilterApplied = viewModel::setProductFilter,
        onRefresh = viewModel::refreshProducts,
        onLoadMore = viewModel::loadMoreProducts,
        onProductClick = viewModel::addProduct,
        onShiftRequired = { notifCenter?.show(shiftRequiredNotif(state)) },
        onScan = { code -> viewModel.onScanBarcode(code, context) },
        onOpenScanner = { requireShift(viewModel::openCameraScanner) },
        onCloseScanner = viewModel::dismissCameraScanner,
        onOpenHeldCarts = viewModel::openHeldCartsSheet,
        onHoldCart = { requireShift(viewModel::openHoldCartDialog) },
        onOpenCalculator = { navigator?.invoke(KasirTujuan.KALKULATOR) },
        cart = keranjangActions(viewModel, onOpenShift = { navigator?.invoke(KasirTujuan.KAS_SHIFT) }),
        onCartClick = onCartClick,
        onPayClick = { requireShift(viewModel::continueToPayment) },
        onRecheckClick = { viewModel.recheckOrder(state.activeOrderId) },
        onOpenShift = { navigator?.invoke(KasirTujuan.KAS_SHIFT) },
        onCloseShift = { navigator?.invoke(KasirTujuan.KAS_SHIFT) },
        onOtherUsersUnsentClick = { navigator?.invoke(KasirTujuan.SINKRON) },
    )

    KasirShell(
        userName = userName,
        role = role,
        activeMenu = KasirMenu.KASIR,
        onLogout = onLogout,
        drawer = drawer,
    ) {
        KasirJualScreen(
            state = state,
            signals = KasirJualSignals(
                hasMenuMark = remember(capabilities, sidebarSignals) { buildKasirSidebar(capabilities, sidebarSignals).hasAnyMark() },
                isPrinterMissing = sidebarSignals.isPrinterConfigured == false,
                isPrinterFailing = sidebarSignals.isPrinterFailing,
                otherUsersUnsentCount = sidebarSignals.otherUsersUnsentCount,
                isPastClosing = rememberPastClosing(shopHours, state.activeCashSession?.openedAt),
            ),
            isSearchOpen = isSearchOpen,
            actions = actions,
        )
    }

    val hasCartPane = isTabletWidth()
    KeranjangSheets(state, viewModel, managerApprovalRepository, onOpenCart = { if (!hasCartPane) onCartClick() })
    // Lembarnya jendela tersendiri, jadi tidak ditampilkan di atas layar yang dikunci.
    state.completedSale?.takeIf { !LocalKasirTerkunci.current }?.let { completedSale(it) }
}

internal fun shiftRequiredNotif(state: CheckoutUiState): Notif = when {
    state.isCashSessionLoading -> Notif(NotifKind.TERTAHAN, "Shift masih diperiksa", "Coba lagi sebentar")
    state.shiftClosedText != null && state.canOpenCashSession ->
        Notif(NotifKind.TERTAHAN, "Shift sudah ditutup", "Buka shift baru untuk berjualan lagi")
    state.canOpenCashSession -> SHIFT_REQUIRED_NOTIF
    else -> Notif(NotifKind.TERTAHAN, "Shift belum dibuka", "Hanya kasir yang bisa membuka shift")
}

/** Saat keranjang berisi, tombol kembali pertama hanya memberi tahu; yang kedua dalam dua detik baru keluar. */
@Composable
internal fun rememberExitGuard(hasCart: Boolean): Boolean {
    var isArmed by remember { mutableStateOf(false) }
    BackHandler(enabled = hasCart && !isArmed) { isArmed = true }
    LaunchedEffect(isArmed) {
        if (isArmed) {
            delay(EXIT_WINDOW_MILLIS)
            isArmed = false
        }
    }
    return isArmed
}

private const val EXIT_WINDOW_MILLIS = 2_000L

/** Mencari di semua barang: kategori dan "hanya yang ada stok" bisa menyembunyikan barang yang dicari. Keranjang tetap. */
internal fun CheckoutViewModel.searchAllProducts(query: String) {
    selectCategory(null)
    setProductFilter(false, uiState.value.catalog.sort)
    onSearchChanged(query)
}
