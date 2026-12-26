package id.dagara.app.ui.kasir.jual

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.dagara.app.data.remote.UserFacingErrorMapper
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.data.repository.ManagerApprovalRepository
import id.dagara.app.navigation.effectiveCapabilitiesFor
import id.dagara.app.ui.checkout.CheckoutEvent
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.CheckoutViewModel
import id.dagara.app.ui.checkout.CustomerModalBottomSheet
import id.dagara.app.ui.checkout.DiscountApprovalHost
import id.dagara.app.ui.checkout.components.HeldCartsSheet
import id.dagara.app.ui.checkout.components.HoldCartDialog
import id.dagara.app.ui.checkout.components.MaterialEstimatorDialog
import id.dagara.app.ui.checkout.components.PriceChangedDialog
import id.dagara.app.ui.checkout.components.QuickAddCustomerSheet
import id.dagara.app.ui.checkout.components.QuickPinLockOverlay
import id.dagara.app.ui.checkout.productKindCount
import id.dagara.app.ui.common.UiText
import id.dagara.app.ui.components.TopFloatingCapsule
import id.dagara.app.ui.kasir.shell.KasirMenu
import id.dagara.app.ui.kasir.shell.KasirShell
import id.dagara.app.ui.kasir.shell.KasirTujuan
import id.dagara.app.ui.kasir.shell.LocalKasirNavigator
import id.dagara.app.ui.kasir.shell.LocalKasirSidebarSignals
import id.dagara.app.ui.kasir.shell.buildKasirSidebar
import id.dagara.app.ui.kasir.shell.hasAnyMark
import id.dagara.app.ui.kasir.shell.rememberKasirDrawerState
import id.dagara.app.ui.produk.shared.OnScreenResumed
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull

internal const val SHIFT_REQUIRED_MESSAGE = "Buka shift dulu untuk mulai berjualan."
internal const val EXIT_MESSAGE = "Tekan sekali lagi untuk keluar. Keranjang tetap tersimpan."

@Composable
internal fun KasirJualRoute(
    userName: String,
    role: String,
    viewModel: CheckoutViewModel,
    customerRepository: CustomerRepository,
    managerApprovalRepository: ManagerApprovalRepository,
    onCartClick: () -> Unit,
    onPayClick: () -> Unit,
    onNavigateToReceipt: (String) -> Unit,
    onLogout: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val navigator = LocalKasirNavigator.current
    val sidebarSignals = LocalKasirSidebarSignals.current
    val capabilities = effectiveCapabilitiesFor(role)
    val drawer = rememberKasirDrawerState()
    var message by remember { mutableStateOf<String?>(null) }
    var isSearchOpen by rememberSaveable { mutableStateOf(false) }
    var isCalculatorOpen by rememberSaveable { mutableStateOf(false) }
    var isCustomerPickerOpen by rememberSaveable { mutableStateOf(false) }

    OnScreenResumed {
        viewModel.refreshCashSessionOnResume()
        viewModel.refreshProductsIfDue()
    }
    LaunchedEffect(state.isOfflineMode) { if (!state.isOfflineMode) viewModel.refreshProductsIfDue() }
    LaunchedEffect(viewModel) {
        viewModel.errorEvent.filterNotNull().collect { error ->
            val text = (error as UiText.DynamicString).value
            val current = viewModel.uiState.value
            // Kegagalan pindaian sudah tampil di lembar pindai.
            if (!current.isCameraScannerOpen || current.lastScan?.problem != text) message = text
            viewModel.clearErrorEvent()
        }
    }
    LaunchedEffect(viewModel, onNavigateToReceipt) {
        viewModel.checkoutEvents.collect { event ->
            when (event) {
                is CheckoutEvent.NavigateToReceipt -> onNavigateToReceipt(event.transactionId)
                CheckoutEvent.OpenPayment -> onPayClick()
            }
        }
    }
    LaunchedEffect(state.isCameraScannerOpen, state.scanNotification) {
        if (state.isCameraScannerOpen && state.scanNotification != null) viewModel.clearScanNotification()
    }

    fun closeSearch() {
        isSearchOpen = false
        if (viewModel.uiState.value.searchQuery.isNotEmpty()) viewModel.onSearchChanged("")
    }

    fun requireShift(action: () -> Unit) {
        if (state.hasActiveCashSession) action() else message = shiftRequiredMessage(state)
    }

    val isExitArmed = rememberExitGuard(state.cartItems.isNotEmpty())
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
        onShiftRequired = { message = shiftRequiredMessage(state) },
        onScan = { code -> viewModel.onScanBarcode(code, context) },
        onOpenScanner = { requireShift(viewModel::openCameraScanner) },
        onCloseScanner = viewModel::dismissCameraScanner,
        onOpenHeldCarts = viewModel::openHeldCartsSheet,
        onHoldCart = { requireShift(viewModel::openHoldCartDialog) },
        onOpenCalculator = { isCalculatorOpen = true },
        onUpdateQty = viewModel::updateCartQuantity,
        onToggleUnit = viewModel::toggleCartItemUnit,
        onPickCustomer = { isCustomerPickerOpen = true },
        onClearCustomer = viewModel::clearSelectedCustomer,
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
        lockKey = "kasir",
        onLogout = onLogout,
        drawer = drawer,
        onLockScreen = viewModel::lockScreen,
    ) {
        KasirJualScreen(
            state = state,
            signals = KasirJualSignals(
                hasMenuMark = remember(capabilities, sidebarSignals) { buildKasirSidebar(capabilities, sidebarSignals).hasAnyMark() },
                isPrinterMissing = sidebarSignals.isPrinterConfigured == false,
                otherUsersUnsentCount = sidebarSignals.otherUsersUnsentCount,
            ),
            isSearchOpen = isSearchOpen,
            actions = actions,
        )
        val shownError = message
        val canRetry = shownError != null && UserFacingErrorMapper.isNetworkOrServerMessage(shownError)
        TopFloatingCapsule(
            message = shownError ?: state.quickFeedbackMessage ?: EXIT_MESSAGE.takeIf { isExitArmed } ?: state.scanNotification,
            isError = shownError != null,
            actionLabel = if (canRetry) "Coba lagi" else null,
            onAction = if (canRetry) viewModel::refreshProducts else null,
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

    KasirJualDialogs(state, viewModel)
    DiscountApprovalHost(state.approvalRequest, viewModel, managerApprovalRepository, onChangeDiscount = { onCartClick() })
    if (isCalculatorOpen) {
        MaterialEstimatorDialog(
            onDismiss = { isCalculatorOpen = false },
            onApplySearchQuery = { query ->
                isCalculatorOpen = false
                isSearchOpen = true
                viewModel.onSearchChanged(query)
            },
        )
    }
    if (isCustomerPickerOpen) {
        CustomerModalBottomSheet(
            customerRepository = customerRepository,
            initialCustomers = state.customers,
            currentSelectedCustomer = state.selectedCustomer,
            onCustomerSelected = { customer ->
                isCustomerPickerOpen = false
                if (customer != null) viewModel.selectCustomer(customer) else viewModel.clearSelectedCustomer()
            },
            onAddNewCustomerClick = {
                isCustomerPickerOpen = false
                viewModel.openQuickAddCustomer()
            },
            onDismiss = { isCustomerPickerOpen = false },
        )
    }
    if (state.isScreenLocked) {
        Box(modifier = Modifier.fillMaxSize()) {
            QuickPinLockOverlay(
                cashierName = userName,
                pinInput = state.lockPinInput,
                errorMessage = state.lockPinError,
                onPinChange = viewModel::updateLockPinInput,
                onUnlock = { viewModel.unlockScreen() },
                isLoading = state.isUnlockingScreen,
                isLockedOut = state.lockScreenRemainingSeconds > 0L,
            )
        }
    }
}

/** Pop up yang keadaannya ada di ViewModel, jadi tetap terbuka setelah layar diputar. */
@Composable
private fun KasirJualDialogs(state: CheckoutUiState, viewModel: CheckoutViewModel) {
    if (state.isHoldCartDialogOpen) {
        HoldCartDialog(
            itemCount = state.cartItems.productKindCount(),
            defaultNote = state.selectedCustomer?.name?.let { "Pesanan $it" } ?: "",
            onDismiss = viewModel::dismissHoldCartDialog,
            onConfirm = viewModel::holdCurrentCart,
        )
    }
    if (state.isHeldCartsSheetOpen) {
        HeldCartsSheet(
            heldCarts = state.heldCarts,
            uncertainOrderIds = state.uncertainOrderIds,
            checkingOrderId = state.checkingOrderId,
            onRecheck = viewModel::recheckOrder,
            onDismiss = viewModel::dismissHeldCartsSheet,
            onResumeCart = viewModel::resumeHeldCart,
            onDeleteCart = viewModel::deleteHeldCart,
        )
    }
    if (state.isQuickAddCustomerOpen) {
        QuickAddCustomerSheet(
            isSubmitting = state.isQuickCustomerSubmitting,
            errorMessage = (state.customerError as? UiText.DynamicString)?.value,
            onDismiss = viewModel::dismissQuickAddCustomer,
            onSubmit = viewModel::quickCreateCustomer,
        )
    }
    state.priceChangeNotice?.let { notice ->
        PriceChangedDialog(notice = notice, onConfirm = viewModel::acknowledgePriceChange, onDismiss = viewModel::dismissPriceChange)
    }
}

private fun shiftRequiredMessage(state: CheckoutUiState): String = when {
    state.isCashSessionLoading -> "Shift masih diperiksa. Coba lagi sebentar."
    state.canOpenCashSession -> SHIFT_REQUIRED_MESSAGE
    else -> "Shift belum dibuka. Hanya kasir yang bisa membuka shift."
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
