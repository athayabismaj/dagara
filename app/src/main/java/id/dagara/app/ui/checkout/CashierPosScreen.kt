package id.dagara.app.ui.checkout

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.window.Dialog
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.DagaraApplication
import id.dagara.app.data.local.database.DevicePreferences
import id.dagara.app.data.model.Customer
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.data.sync.BackendStatus
import id.dagara.app.data.sync.OfflineStatus
import id.dagara.app.navigation.LocalCashierSyncNavigator
import id.dagara.app.ui.barcode.CameraBarcodeScannerDialog
import id.dagara.app.ui.barcode.hardwareBarcodeScanner
import id.dagara.app.ui.checkout.components.MaterialEstimatorDialog
import id.dagara.app.ui.checkout.components.PosFilterChipsRow
import id.dagara.app.ui.checkout.components.PosFilterDialog
import id.dagara.app.ui.checkout.components.PosMetrics
import id.dagara.app.ui.checkout.components.PosMinimalistHeader
import id.dagara.app.ui.checkout.components.PosProductList
import id.dagara.app.ui.checkout.components.PosProductLoadingSkeleton
import id.dagara.app.ui.checkout.components.PosTabletCartPane
import id.dagara.app.ui.checkout.components.PosTypography
import id.dagara.app.ui.checkout.components.ProductCardGrid
import id.dagara.app.ui.checkout.components.ProductErrorState
import id.dagara.app.ui.checkout.components.QuickAddCustomerSheet
import id.dagara.app.ui.checkout.components.formatShiftOpenedTime
import id.dagara.app.ui.common.toRupiahText
import id.dagara.app.ui.components.AppAlertDialog
import id.dagara.app.ui.components.AppModalPrimaryButton
import id.dagara.app.ui.components.AppModalSecondaryButton
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.dashboard.owner.OwnerLightStatusBarIcons
import id.dagara.app.ui.statussinkron.SyncObstacleKind
import id.dagara.app.ui.statussinkron.syncButtonObstacle
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.BrandSoftText
import id.dagara.app.ui.theme.BrandTint
import id.dagara.app.ui.theme.ChipBg
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerAmberBg
import id.dagara.app.ui.theme.OwnerAmberInk
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.OwnerGreenInk
import id.dagara.app.ui.theme.OwnerHeroGreen
import id.dagara.app.ui.theme.OwnerPageBg
import id.dagara.app.ui.theme.OwnerTabletLine
import id.dagara.app.ui.theme.OwnerTextMuted
import id.dagara.app.ui.theme.OwnerTextPrimary
import id.dagara.app.ui.theme.SurfaceWhite
import kotlinx.coroutines.delay
import java.math.BigDecimal

@Suppress("UNUSED_PARAMETER")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CashierPosScreen(
    state: CheckoutUiState,
    onSearchChanged: (String) -> Unit,
    onRefreshProducts: () -> Unit,
    onProductPageChanged: (Int) -> Unit = {},
    onLoadMoreProducts: () -> Unit = {},
    onProductClick: (Product) -> Unit,
    onCustomerSearchChanged: (String) -> Unit,
    onSelectCustomer: (Customer) -> Unit,
    onClearCustomer: () -> Unit,
    onUseCustomerName: () -> Unit,
    onRefreshCustomers: () -> Unit,
    onUpdateQty: (String, Int) -> Unit,
    onToggleUnit: (String, Boolean) -> Unit = { _, _ -> },
    onSelectPayment: (PaymentMethod) -> Unit,
    onAmountPaidChanged: (String) -> Unit,
    onStartingCashChanged: (String) -> Unit,
    onOpenCashSession: () -> Unit,
    onRefreshCashSession: () -> Unit,
    onCashSessionClick: () -> Unit = {},
    onCheckout: () -> Unit,
    onNavigateToCart: () -> Unit,
    onNavigateToPayment: () -> Unit = onNavigateToCart,
    customerRepository: CustomerRepository? = null,
    onOpenQuickAddCustomer: () -> Unit = {},
    onDismissQuickAddCustomer: () -> Unit = {},
    onQuickCreateCustomer: (String, String, String, Boolean) -> Unit = { _, _, _, _ -> },
    onScanBarcode: (String) -> Unit = {},
    onSubmitSearch: () -> Unit = {},
    onClearScanNotification: () -> Unit = {},
    onOpenHoldCartDialog: () -> Unit = {},
    onOpenHeldCarts: () -> Unit = {},
    onOpenPettyCashDialog: () -> Unit = {},
    onLockScreen: () -> Unit = {},
    isSearchExpanded: Boolean = false,
    onToggleSearch: () -> Unit = {},
    selectedCategory: String = "Semua Kategori",
    onCategorySelected: (String) -> Unit = {},
    onlyInStock: Boolean = false,
    onToggleOnlyInStock: (Boolean) -> Unit = {},
    showFilterDialog: Boolean = false,
    onDismissFilterDialog: () -> Unit = {},
    showMaterialEstimator: Boolean = false,
    onDismissMaterialEstimator: () -> Unit = {},
    onApplyMaterialSearch: (String) -> Unit = {},
    onOpenMaterialEstimator: () -> Unit = {},
    onPrinterClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    cashierName: String = "",
) {
    var showCameraScanner by remember { mutableStateOf(false) }
    var localShowFilterDialog by remember { mutableStateOf(false) }
    var showPrinterInfoDialog by rememberSaveable { mutableStateOf(false) }
    var showCustomerPickerDialog by rememberSaveable { mutableStateOf(false) }
    var localSearchExpanded by rememberSaveable { mutableStateOf(false) }
    val effectiveSearchExpanded = isSearchExpanded || localSearchExpanded || state.searchQuery.isNotEmpty()
    val openSearch: () -> Unit = {
        localSearchExpanded = true
        if (!isSearchExpanded) onToggleSearch()
    }
    val closeSearch: () -> Unit = {
        localSearchExpanded = false
        if (isSearchExpanded) onToggleSearch()
        if (state.searchQuery.isNotEmpty()) onSearchChanged("")
    }
    BackHandler(enabled = effectiveSearchExpanded) {
        closeSearch()
    }

    OwnerLightStatusBarIcons()

    val context = LocalContext.current
    val app = context.applicationContext as? DagaraApplication
    val appContainer = app?.appContainer
    val offlineStatusFlow = remember(appContainer) { appContainer?.offlineStatusRepository?.status }
    val offlineStatus by (offlineStatusFlow?.collectAsState(initial = OfflineStatus())
        ?: remember { mutableStateOf(OfflineStatus()) })
    var devicePreferences by remember { mutableStateOf(DevicePreferences()) }
    LaunchedEffect(appContainer) {
        devicePreferences = appContainer?.localAppSettingsDataSource?.getDevicePreferences()
            ?: DevicePreferences()
    }

    val isOnline = offlineStatus.isInternetOnline && offlineStatus.backendStatus == BackendStatus.CONNECTED
    val syncPendingCount = offlineStatus.totalSyncBadgeCount
    val otherUsersPendingCount = offlineStatus.otherUsersPendingSyncCount
    val isPrinterReady = devicePreferences.printerBluetoothAddress.isNotBlank()
    val cashierSyncNavigator = LocalCashierSyncNavigator.current

    val allCategory = "Semua Kategori"
    val categories = remember(state.products) {
        listOf(allCategory) + state.products.map { it.categoryName }.filter { it.isNotBlank() }.distinct()
    }
    LaunchedEffect(categories, selectedCategory) {
        if (selectedCategory !in categories && selectedCategory != allCategory) {
            onCategorySelected(allCategory)
        }
    }

    val filteredProducts = remember(selectedCategory, onlyInStock, state.products) {
        state.products
            .filter { selectedCategory == allCategory || it.categoryName == selectedCategory }
            .filter { !onlyInStock || it.stockQty > BigDecimal.ZERO }
    }
    val isFiltered = selectedCategory != allCategory || onlyInStock
    val activeFilterCount = (if (selectedCategory != allCategory) 1 else 0) + (if (onlyInStock) 1 else 0)

    val cartItemCount = state.cartItems.sumOf { it.quantity }
    val cartSubtotal = state.cartItems.fold(BigDecimal.ZERO) { acc, item ->
        acc.add(item.unitPrice.multiply(item.quantity.toBigDecimal()))
    }

    val shiftSubtitle = remember(state.hasActiveCashSession, state.activeCashSession, cashierName) {
        if (!state.hasActiveCashSession) {
            null
        } else {
            val openedTime = state.activeCashSession?.openedAt?.let { formatShiftOpenedTime(it) }
            val prefix = if (cashierName.isNotBlank()) "Shift $cashierName" else "Shift aktif"
            listOfNotNull(
                prefix,
                state.activeCashSession?.sessionNumber?.takeIf(String::isNotBlank),
                openedTime?.takeIf(String::isNotBlank),
            ).joinToString(" · ")
        }
    }

    val guardedScan: (String) -> Unit = { barcode ->
        if (state.hasActiveCashSession) onScanBarcode(barcode)
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .hardwareBarcodeScanner(
                enabled = !state.isScreenLocked,
                onScannedInField = { barcode ->
                    // Kolom cari berisi kode ini saja, bukan sambungan dari teks sebelumnya.
                    onSearchChanged(cleanBarcode(barcode))
                    guardedScan(barcode)
                },
                onBarcodeScanned = guardedScan,
            ),
        containerColor = OwnerPageBg,
        contentWindowInsets = WindowInsets(0.dp)
    ) { paddingValues ->
        BoxWithConstraints(
            modifier = Modifier
                .padding(paddingValues)
                .fillMaxSize()
        ) {
            val compact = maxWidth < 600.dp
            val isTabletSplit = maxWidth >= 720.dp
            val phoneListState = rememberLazyListState()
            val isHeaderCollapsed by remember(isTabletSplit) {
                derivedStateOf {
                    !isTabletSplit && (
                        phoneListState.firstVisibleItemIndex > 0 ||
                            phoneListState.firstVisibleItemScrollOffset > 48
                        )
                }
            }

            val showNoSessionBanner = !state.isCashSessionLoading && !state.hasActiveCashSession
            val guardedProductClick: (Product) -> Unit = { product ->
                if (state.hasActiveCashSession) onProductClick(product)
            }
            val guardedUpdateQty: (String, Int) -> Unit = { id, qty ->
                if (state.hasActiveCashSession) onUpdateQty(id, qty)
            }
            val guardedToggleUnit: (String, Boolean) -> Unit = { id, useLarge ->
                if (state.hasActiveCashSession) onToggleUnit(id, useLarge)
            }
            val guardedNavigateToCart: () -> Unit = {
                if (state.hasActiveCashSession) onNavigateToCart()
            }
            val guardedNavigateToPayment: () -> Unit = {
                if (state.hasActiveCashSession) onNavigateToPayment()
            }
            val guardedOpenCustomerPicker: () -> Unit = {
                if (state.hasActiveCashSession) showCustomerPickerDialog = true
            }
            val guardedHoldCartDialog: () -> Unit = {
                if (state.hasActiveCashSession) onOpenHoldCartDialog()
            }
            val catalogPane: @Composable (Modifier) -> Unit = { paneModifier ->
                Column(modifier = paneModifier) {
                    PosFilterChipsRow(
                        categories = categories,
                        selectedCategory = selectedCategory,
                        onCategorySelected = onCategorySelected,
                        activeFilterCount = activeFilterCount,
                        onOpenFilter = { localShowFilterDialog = true }
                    )
                    Spacer(modifier = Modifier.height(PosMetrics.SmallGap))

                    val sectionTitle = if (selectedCategory == allCategory) {
                        "Semua produk"
                    } else {
                        selectedCategory
                    }
                    val displayedCount = if (!isFiltered && state.searchQuery.isBlank() && state.productTotal > 0) {
                        state.productTotal
                    } else {
                        filteredProducts.size.toLong()
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = PosMetrics.SmallGap),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = sectionTitle,
                            style = PosTypography.section(OwnerTextPrimary),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = if (state.isProductLoading) "Memuat\u2026" else "$displayedCount produk",
                            style = PosTypography.supporting(OwnerTextMuted),
                            maxLines = 1
                        )
                    }

                    state.scanNotification?.let { notification ->
                        LaunchedEffect(notification) {
                            delay(2500)
                            onClearScanNotification()
                        }
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = PosMetrics.SmallGap),
                            shape = RoundedCornerShape(PosMetrics.ControlRadius),
                            color = BrandTint,
                            shadowElevation = 0.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = OwnerIcons.CheckCircle,
                                    contentDescription = null,
                                    tint = OwnerGreenInk,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = notification,
                                    style = PosTypography.caption(OwnerGreenInk, FontWeight.SemiBold)
                                )
                            }
                        }
                    }

                    val productError = state.productError
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .clipToBounds()
                    ) {
                        when {
                            state.isProductLoading -> {
                                PosProductLoadingSkeleton(
                                    isTabletSplit = isTabletSplit,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            productError != null -> {
                                ProductErrorState(
                                    message = productError.toMessage(),
                                    onRetry = onRefreshProducts,
                                    modifier = Modifier.align(Alignment.Center)
                                )
                            }

                            state.products.isEmpty() -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(rememberScrollState()),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(PosMetrics.CardRadius),
                                        color = SurfaceWhite,
                                        shadowElevation = 0.dp,
                                        modifier = Modifier.padding(24.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .clip(CircleShape)
                                                    .background(ChipBg),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = OwnerIcons.Box,
                                                    contentDescription = null,
                                                    tint = OwnerTextMuted,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                            Text(
                                                text = "Katalog produk kosong",
                                                style = PosTypography.section(OwnerTextPrimary)
                                            )
                                            Text(
                                                text = "Belum ada produk yang terdaftar di toko.",
                                                style = PosTypography.supporting(OwnerTextMuted)
                                            )
                                        }
                                    }
                                }
                            }

                            isTabletSplit -> {
                                ProductCardGrid(
                                    products = filteredProducts,
                                    cartItems = state.cartItems,
                                    onProductClick = guardedProductClick,
                                    onUpdateQty = guardedUpdateQty,
                                    isLoadingMore = state.isLoadingMoreProducts,
                                    canLoadMore = state.productPage < state.productTotalPages,
                                    onLoadMore = onLoadMoreProducts,
                                    sellWithoutStock = state.isOfflineMode,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            else -> {
                                PosProductList(
                                    products = filteredProducts,
                                    cartItems = state.cartItems,
                                    onProductClick = guardedProductClick,
                                    listState = phoneListState,
                                    isLoadingMore = state.isLoadingMoreProducts,
                                    canLoadMore = state.productPage < state.productTotalPages,
                                    onLoadMore = onLoadMoreProducts,
                                    sellWithoutStock = state.isOfflineMode,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }
            }

            val sheetShape = RoundedCornerShape(
                topStart = PosMetrics.SheetRadius,
                topEnd = if (isTabletSplit) 0.dp else PosMetrics.SheetRadius
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(OwnerHeroGreen)
            ) {
                Box(modifier = Modifier.syncButtonObstacle(SyncObstacleKind.HEADER)) {
                    PosMinimalistHeader(
                        isTabletSplit = isTabletSplit,
                        searchQuery = state.searchQuery,
                        onSearchChanged = onSearchChanged,
                        onSubmitSearch = { if (state.hasActiveCashSession) onSubmitSearch() },
                        onOpenCameraScanner = { showCameraScanner = true },
                        heldCartsCount = state.heldCarts.size,
                        cartItemCount = cartItemCount,
                        onOpenHeldCarts = onOpenHeldCarts,
                        onOpenHoldCartDialog = guardedHoldCartDialog,
                        onOpenMaterialEstimator = onOpenMaterialEstimator,
                        isOnline = isOnline,
                        pendingSyncCount = syncPendingCount,
                        otherUsersPendingSyncCount = otherUsersPendingCount,
                        isPrinterReady = isPrinterReady,
                        onStatusClick = cashierSyncNavigator,
                        onPrinterClick = { showPrinterInfoDialog = true },
                        shiftSubtitle = shiftSubtitle,
                        isCollapsed = isHeaderCollapsed,
                        isSearchExpanded = effectiveSearchExpanded,
                        onOpenSearch = openSearch,
                        onCloseSearch = closeSearch,
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(
                            color = OwnerPageBg,
                            shape = sheetShape
                        )
                ) {
                    if (isTabletSplit) {
                        Row(
                            modifier = Modifier.fillMaxSize()
                        ) {
                            catalogPane(
                                Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .padding(horizontal = 20.dp)
                                    .padding(top = 14.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .width(1.dp)
                                    .background(OwnerTabletLine)
                            )
                            PosTabletCartPane(
                                state = state,
                                cartItemCount = cartItemCount,
                                cartSubtotal = cartSubtotal,
                                onUpdateQty = guardedUpdateQty,
                                onToggleUnit = guardedToggleUnit,
                                onClearCustomer = { if (state.hasActiveCashSession) onClearCustomer() },
                                onOpenCustomerPicker = guardedOpenCustomerPicker,
                                onOpenHoldCartDialog = guardedHoldCartDialog,
                                onNavigateToPayment = guardedNavigateToPayment,
                                modifier = Modifier
                                    .widthIn(min = 320.dp, max = 350.dp)
                                    .fillMaxHeight()
                                    .syncButtonObstacle(SyncObstacleKind.CONTENT_END)
                            )
                        }
                    } else {
                        Box(modifier = Modifier.fillMaxSize()) {
                            catalogPane(
                                Modifier
                                    .fillMaxSize()
                                    .padding(
                                        horizontal = if (compact) {
                                            PosMetrics.PhoneHorizontalPadding
                                        } else {
                                            20.dp
                                        }
                                    )
                                    .padding(top = 14.dp)
                            )

                            if (cartItemCount > 0) {
                                PosBottomCartDock(
                                    cartItemCount = cartItemCount,
                                    cartSubtotal = cartSubtotal,
                                    onNavigateToCart = guardedNavigateToCart,
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(
                                            horizontal = if (compact) {
                                                PosMetrics.PhoneHorizontalPadding
                                            } else {
                                                20.dp
                                            },
                                            vertical = 10.dp
                                        )
                                        .syncButtonObstacle(SyncObstacleKind.BOTTOM_BAR)
                                )
                            }
                        }
                    }
                }
            }

            if (showNoSessionBanner) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF0F172A).copy(alpha = 0.28f))
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        }
                        .padding(horizontal = if (compact) 16.dp else 24.dp)
                        .testTag("pos-no-cash-session-scrim"),
                    contentAlignment = Alignment.Center
                ) {
                    PosNoActiveSessionBanner(
                        canOpenCashSession = state.canOpenCashSession,
                        onNavigateToCashSession = onCashSessionClick,
                        compactLayout = compact,
                    )
                }
            }
        }
    }

    if (showCameraScanner) {
        CameraBarcodeScannerDialog(
            onDismissRequest = { showCameraScanner = false },
            onBarcodeScanned = { barcode ->
                showCameraScanner = false
                guardedScan(barcode)
            }
        )
    }

    if (showMaterialEstimator) {
        MaterialEstimatorDialog(
            onDismiss = onDismissMaterialEstimator,
            onApplySearchQuery = onApplyMaterialSearch
        )
    }

    if (showFilterDialog || localShowFilterDialog) {
        PosFilterDialog(
            categories = categories,
            selectedCategory = selectedCategory,
            onlyInStock = onlyInStock,
            onApplyFilter = { cat, stockOnly ->
                onCategorySelected(cat)
                onToggleOnlyInStock(stockOnly)
                localShowFilterDialog = false
                onDismissFilterDialog()
            },
            onResetFilter = {
                onCategorySelected(allCategory)
                onToggleOnlyInStock(false)
                localShowFilterDialog = false
                onDismissFilterDialog()
            },
            onDismiss = {
                localShowFilterDialog = false
                onDismissFilterDialog()
            }
        )
    }

    if (showPrinterInfoDialog) {
        PosPrinterNotConnectedDialog(
            hasSettingsAction = onPrinterClick != null,
            onOpenSettings = {
                showPrinterInfoDialog = false
                onPrinterClick?.invoke()
            },
            onDismiss = { showPrinterInfoDialog = false },
        )
    }

    if (showCustomerPickerDialog) {
        CustomerModalBottomSheet(
            customerRepository = customerRepository,
            initialCustomers = state.customers,
            currentSelectedCustomer = state.selectedCustomer,
            onCustomerSelected = { customer ->
                if (customer != null) {
                    onSelectCustomer(customer)
                } else {
                    onClearCustomer()
                }
                showCustomerPickerDialog = false
            },
            onAddNewCustomerClick = {
                showCustomerPickerDialog = false
                onOpenQuickAddCustomer()
            },
            onDismiss = { showCustomerPickerDialog = false }
        )
    }

    if (state.isQuickAddCustomerOpen) {
        QuickAddCustomerSheet(
            isSubmitting = state.isQuickCustomerSubmitting,
            onDismiss = onDismissQuickAddCustomer,
            onSubmit = onQuickCreateCustomer
        )
    }
}

@Composable
private fun PosPrinterNotConnectedDialog(
    hasSettingsAction: Boolean,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    AppAlertDialog(
        title = "Printer belum terhubung",
        message = "Printer struk belum diatur atau tersambung. Atur printer terlebih dahulu agar dapat mencetak struk langsung.",
        onDismiss = onDismiss,
        confirmText = if (hasSettingsAction) "Atur Printer" else "Mengerti",
        onConfirm = if (hasSettingsAction) onOpenSettings else onDismiss,
        dismissText = if (hasSettingsAction) "Tutup" else null,
        icon = OwnerIcons.PrinterOff,
        iconTint = OwnerAmberInk,
        iconBackgroundColor = OwnerAmberBg,
        dialogTestTag = "pos-printer-info-dialog",
        customActions = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (hasSettingsAction) {
                    AppModalPrimaryButton(
                        text = "Atur Printer",
                        onClick = onOpenSettings,
                        height = 48.dp,
                        cornerRadius = 14.dp,
                        fontSize = 15.sp,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "pos-printer-info-settings-btn"
                    )
                    AppModalSecondaryButton(
                        text = "Tutup",
                        onClick = onDismiss,
                        height = 48.dp,
                        cornerRadius = 14.dp,
                        fontSize = 15.sp,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "pos-printer-info-dismiss-btn"
                    )
                } else {
                    AppModalPrimaryButton(
                        text = "Mengerti",
                        onClick = onDismiss,
                        height = 48.dp,
                        cornerRadius = 14.dp,
                        fontSize = 15.sp,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "pos-printer-info-dismiss-btn"
                    )
                }
            }
        }
    )
}

@Composable
internal fun PosNoActiveSessionBanner(
    canOpenCashSession: Boolean,
    onNavigateToCashSession: () -> Unit,
    modifier: Modifier = Modifier,
    compactLayout: Boolean = true,
) {
    val description = if (canOpenCashSession) {
        "Buka shift untuk mulai transaksi."
    } else {
        "Hanya kasir yang dapat membuka sesi kas."
    }

    Surface(
        shape = RoundedCornerShape(PosMetrics.CardRadius),
        color = SurfaceWhite,
        border = BorderStroke(1.dp, OwnerBorder),
        shadowElevation = 6.dp,
        modifier = modifier
            .widthIn(max = if (compactLayout) 380.dp else 440.dp)
            .fillMaxWidth()
            .testTag("pos-no-cash-session-banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(OwnerAmberBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = OwnerIcons.LockClosed,
                    contentDescription = null,
                    tint = OwnerAmberInk,
                    modifier = Modifier.size(17.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Shift kasir belum dibuka",
                    style = PosTypography.bodyMedium(OwnerTextPrimary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = description,
                    style = PosTypography.supporting(OwnerTextMuted),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (canOpenCashSession) {
                Button(
                    onClick = onNavigateToCashSession,
                    shape = RoundedCornerShape(PosMetrics.ControlRadius),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Brand,
                        contentColor = OnBrand
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                    modifier = Modifier.testTag("pos-open-cash-session-nav-button")
                ) {
                    Text(
                        text = "Buka Shift",
                        style = PosTypography.caption(OnBrand, FontWeight.SemiBold),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
private fun PosBottomCartDock(
    cartItemCount: Int,
    cartSubtotal: BigDecimal,
    onNavigateToCart: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onNavigateToCart,
        shape = RoundedCornerShape(PosMetrics.CardRadius),
        color = Brand,
        shadowElevation = 4.dp,
        modifier = modifier
            .fillMaxWidth()
            .height(PosMetrics.CartBarHeight)
            .testTag("pos-bottom-cart-dock")
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.Center) {
                Text(
                    text = "$cartItemCount item",
                    style = PosTypography.caption(BrandSoftText)
                )
                Text(
                    text = cartSubtotal.toRupiahText(),
                    style = PosTypography.price(OnBrand)
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Bayar",
                    style = PosTypography.section(OnBrand)
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                    contentDescription = "Lanjut ke Keranjang",
                    tint = OnBrand,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

private fun id.dagara.app.ui.common.UiText.toMessage(): String {
    return when (this) {
        is id.dagara.app.ui.common.UiText.DynamicString -> value
    }
}
