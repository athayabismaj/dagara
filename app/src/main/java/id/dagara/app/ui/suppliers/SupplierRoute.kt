package id.dagara.app.ui.suppliers

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.model.Supplier
import id.dagara.app.data.repository.PurchasingRepository
import id.dagara.app.navigation.AppAccessPolicy
import id.dagara.app.navigation.AppCapability
import id.dagara.app.ui.dashboard.owner.OwnerDetailSupplierRoute
import id.dagara.app.ui.dashboard.owner.OwnerSupplierRoute
import id.dagara.app.ui.dashboard.owner.OwnerTambahSupplierRoute

@Composable
fun AdminSupplierScreen(
    name: String,
    role: String,
    purchasingRepository: PurchasingRepository,
    onDashboardClick: () -> Unit,
    onProductsClick: () -> Unit,
    onAddProductClick: () -> Unit,
    onProductCategoriesClick: () -> Unit,
    onProductUnitsClick: () -> Unit,
    onStockOpnameClick: () -> Unit,
    onStockOpnameFormClick: () -> Unit,
    onIncomingGoodsClick: () -> Unit,
    onIncomingGoodsFormClick: () -> Unit,
    onSuppliersClick: () -> Unit,
    onPurchaseHistoryClick: () -> Unit,
    onStockReportClick: () -> Unit,
    onSupplierDebtsClick: () -> Unit,
    onReceivablesClick: () -> Unit,
    onCustomersClick: () -> Unit,
    onReportsClick: () -> Unit,
    onOperationalAuditClick: () -> Unit,
    onAddSupplierClick: () -> Unit,
    onEditSupplierClick: () -> Unit,
    onSupplierDetailClick: (String) -> Unit = {},
    onBackToPrevious: (() -> Unit)? = null,
    onLogout: () -> Unit,
    viewModel: SupplierViewModel = viewModel(factory = SupplierViewModel.factory(purchasingRepository))
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val configuration = LocalConfiguration.current
    val isCompactScreen = configuration.screenWidthDp < 700
    var isSearchExpanded by rememberSaveable { mutableStateOf(false) }
    var showFilterPopup by rememberSaveable { mutableStateOf(false) }
    var showSummaryPopup by rememberSaveable { mutableStateOf(false) }
    var wasDisplayed by rememberSaveable { mutableStateOf(false) }
    val isFiltered = uiState.statusFilter != SupplierStatusFilter.ALL

    LaunchedEffect(viewModel) {
        if (wasDisplayed) viewModel.refresh()
        wasDisplayed = true
    }

    var sortOrder by rememberSaveable { mutableStateOf(SupplierSortOrder.NAME_ASC) }
    OwnerSupplierRoute(
        uiState = uiState,
        canManage = true,
        isSearchExpanded = isSearchExpanded,
        sortOrder = sortOrder,
        onOpenSearch = { isSearchExpanded = true },
        onCloseSearch = {
            isSearchExpanded = false
            if (uiState.searchQuery.isNotEmpty()) {
                viewModel.onSearchChanged("")
            }
        },
        onSearchChanged = viewModel::onSearchChanged,
        onOpenFilter = { showFilterPopup = true },
        onAddSupplierClick = {
            viewModel.cancelEdit()
            onAddSupplierClick()
        },
        onSupplierDetailClick = onSupplierDetailClick,
        onRefresh = viewModel::refresh,
        onLoadNextPage = viewModel::nextPage,
        onRetryLoadMore = { viewModel.loadSuppliers(uiState.page + 1) },
        onBack = onBackToPrevious,
        onDashboardClick = onDashboardClick,
        onDismissMessage = viewModel::clearMessage,
        loadingContent = { SupplierLoadingState() }
    )
    if (showFilterPopup) {
        SupplierFilterSheet(
            statusFilter = uiState.statusFilter,
            onApplyFilter = viewModel::onStatusFilterChanged,
            onDismiss = { showFilterPopup = false },
            sortOrder = sortOrder,
            onSortApply = { sortOrder = it }
        )
    }
}

@Composable
fun AdminSupplierFormScreen(
    name: String,
    role: String,
    viewModel: SupplierViewModel,
    onDashboardClick: () -> Unit,
    onProductsClick: () -> Unit,
    onSuppliersClick: () -> Unit,
    onBackToSuppliers: () -> Unit,
    onLogout: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    OwnerTambahSupplierRoute(
        uiState = uiState,
        onNameChanged = viewModel::onNameChanged,
        onPhoneChanged = viewModel::onPhoneChanged,
        onAddressChanged = viewModel::onAddressChanged,
        onPaymentTermChanged = viewModel::onPaymentTermChanged,
        onSave = viewModel::save,
        onSavedReset = viewModel::resetSavedState,
        onCancel = {
            viewModel.cancelEdit()
            onBackToSuppliers()
        },
        onDashboardClick = onDashboardClick,
        onDismissMessage = viewModel::clearMessage
    )
}

@Composable
fun AdminSupplierDetailScreen(
    name: String,
    role: String,
    purchasingRepository: PurchasingRepository,
    supplierId: String,
    onDashboardClick: () -> Unit,
    onProductsClick: () -> Unit,
    onSuppliersClick: () -> Unit,
    onEditSupplierClick: (Supplier) -> Unit,
    onLogout: () -> Unit,
    viewModel: SupplierDetailViewModel = viewModel(
        factory = SupplierDetailViewModel.factory(purchasingRepository, supplierId)
    )
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val canManage = AppAccessPolicy.can(role, AppCapability.SUPPLIERS)
    var wasDisplayed by rememberSaveable(supplierId) { mutableStateOf(false) }

    LaunchedEffect(viewModel, supplierId) {
        if (wasDisplayed) {
            viewModel.loadDetail()
        }
        wasDisplayed = true
    }

    OwnerDetailSupplierRoute(
        uiState = uiState,
        canManage = canManage,
        onBack = onSuppliersClick,
        onRetry = viewModel::loadDetail,
        onEditSupplierClick = { uiState.supplier?.let(onEditSupplierClick) },
        onDeactivateConfirm = viewModel::deactivate,
        onClearActionError = viewModel::clearActionError,
        onDeactivatedReset = viewModel::resetDeactivatedState,
        onDashboardClick = onDashboardClick,
        onActivateClick = viewModel::activate,
        onUndoActivateClick = viewModel::undoActivate,
        onReactivatedReset = viewModel::resetReactivatedState
    )
}
