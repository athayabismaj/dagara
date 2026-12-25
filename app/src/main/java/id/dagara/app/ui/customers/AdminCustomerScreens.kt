package id.dagara.app.ui.customers

import id.dagara.app.ui.common.sanitizeWholeRupiahInput

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.model.Customer
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.ui.dashboard.admin.AdminDashboardShell
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.cashier.CashierDestination
import id.dagara.app.ui.dashboard.cashier.CashierOwnerScreenHost
import id.dagara.app.ui.dashboard.isOwnerPersona
import id.dagara.app.ui.dashboard.owner.CustomerSortOrder
import id.dagara.app.ui.dashboard.owner.FilterFooter
import id.dagara.app.ui.dashboard.owner.FilterSection
import id.dagara.app.ui.dashboard.owner.FilterSheetContainer
import id.dagara.app.ui.dashboard.owner.OWNER_FILTER_MAX_PHONE_HEIGHT_FRACTION
import id.dagara.app.ui.dashboard.owner.OWNER_FILTER_TABLET_BREAKPOINT
import id.dagara.app.ui.dashboard.owner.OwnerDetailPelangganRoute
import id.dagara.app.ui.dashboard.owner.OwnerPelangganRoute
import id.dagara.app.ui.dashboard.owner.OwnerTambahPelangganRoute
import id.dagara.app.ui.dashboard.owner.SalesFilterChipOption
import id.dagara.app.ui.dashboard.owner.ownerTextStyle
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.components.RefreshableContent
import id.dagara.app.ui.components.AppConfirmationSpec
import id.dagara.app.ui.components.AppConfirmDialog
import id.dagara.app.ui.components.AppEmptyState
import id.dagara.app.ui.components.AppErrorState
import id.dagara.app.ui.components.SkeletonBox
import id.dagara.app.ui.components.TbMobileControlSheet
import id.dagara.app.ui.components.TbMobileFilterButton
import id.dagara.app.ui.components.TbMobileSheetDoneButton
import id.dagara.app.ui.components.TbPagination
import id.dagara.app.ui.components.TopFloatingCapsule
import id.dagara.app.navigation.AppAccessPolicy
import id.dagara.app.navigation.AppCapability
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale

@Composable

fun AdminCustomerListScreen(
    name: String,
    role: String,
    customerRepository: CustomerRepository,
    onDashboardClick: () -> Unit,
    onProductsClick: () -> Unit,
    onAddProductClick: () -> Unit,
    onProductCategoriesClick: () -> Unit,
    onProductUnitsClick: () -> Unit,
    onCashReconciliationClick: () -> Unit = {},
    onSalesTransactionsClick: () -> Unit = {},
    onReportsClick: () -> Unit = {},
    onPriceManagementClick: () -> Unit = {},
    onStockOpnameClick: () -> Unit,
    onStockOpnameFormClick: () -> Unit,
    onIncomingGoodsClick: () -> Unit,
    onIncomingGoodsFormClick: () -> Unit,
    onSupplierDebtsClick: () -> Unit,
    onReceivablesClick: () -> Unit = {},
    onCustomersClick: () -> Unit,
    onOperationalAuditClick: () -> Unit = {},
    onProfileClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onAddCustomerClick: () -> Unit,
    onEditCustomerClick: (String) -> Unit,
    onCustomerDetailClick: (String) -> Unit,
    onBackToPrevious: (() -> Unit)? = null,
    onLogout: () -> Unit,
    viewModel: CustomerListViewModel = viewModel(
        factory = CustomerListViewModel.factory(customerRepository)
    )
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var customerToDeactivate by remember { mutableStateOf<Customer?>(null) }
    var wasDisplayed by rememberSaveable { mutableStateOf(false) }
    var isSearchExpanded by rememberSaveable { mutableStateOf(false) }
    var showFilterPopup by rememberSaveable { mutableStateOf(false) }
    var showSummaryPopup by rememberSaveable { mutableStateOf(false) }
    val canManage = AppAccessPolicy.can(role, AppCapability.MANAGE_CUSTOMERS)
    val isFiltered = uiState.categoryFilter != CustomerCategoryFilter.ALL || uiState.statusFilter != CustomerStatusFilter.ALL

    LaunchedEffect(viewModel) {
        // Navigation reuses the list entry; refresh edits/deactivations made in a child page on return.
        if (wasDisplayed) viewModel.refresh()
        wasDisplayed = true
    }

    var sortOrder by rememberSaveable { mutableStateOf(CustomerSortOrder.NAME_ASC) }
    val renderCustomers: @Composable () -> Unit = {
        OwnerPelangganRoute(
            uiState = uiState,
            canManage = canManage,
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
            onAddCustomerClick = onAddCustomerClick,
            onCustomerDetailClick = onCustomerDetailClick,
            onRefresh = viewModel::refresh,
            onLoadNextPage = viewModel::nextPage,
            onRetryLoadMore = { page -> viewModel.loadCustomers(page) },
            onBack = onBackToPrevious ?: onDashboardClick,
            onDashboardClick = onDashboardClick,
            onDismissMessage = viewModel::clearMessage,
            loadingContent = { isTablet ->
                CustomerListLoading(compact = !isTablet)
            },
            errorContent = {
                CustomerCenteredError(
                    message = uiState.errorMessage ?: "Pelanggan gagal dimuat. Silakan periksa koneksi atau coba lagi.",
                    onRetry = viewModel::refresh
                )
            }
        )
        if (showFilterPopup) {
            CustomerFilterBottomSheet(
                uiState = uiState,
                onDismiss = { showFilterPopup = false },
                onApply = viewModel::onFilterApplied,
                sortOrder = sortOrder,
                onSortApply = { sortOrder = it }
            )
        }
    }

    if (isOwnerPersona(role)) {
        renderCustomers()
        return
    }

    CashierOwnerScreenHost(
        userName = name,
        role = role,
        activeDestination = CashierDestination.Customers,
        showPhoneBottomBar = true,
        onBack = onBackToPrevious ?: onDashboardClick,
        onLogout = onLogout,
        onDashboardClick = onDashboardClick,
        onReceivablesClick = onReceivablesClick,
        onCustomersClick = {},
    ) {
        renderCustomers()
    }
}

@Composable
fun AdminCustomerFormScreen(
    name: String,
    role: String,
    customerRepository: CustomerRepository,
    customerId: String?,
    onDashboardClick: () -> Unit,
    onProductsClick: () -> Unit,
    onAddProductClick: () -> Unit,
    onProductCategoriesClick: () -> Unit,
    onProductUnitsClick: () -> Unit,
    onCashReconciliationClick: () -> Unit = {},
    onSalesTransactionsClick: () -> Unit = {},
    onReportsClick: () -> Unit = {},
    onPriceManagementClick: () -> Unit = {},
    onStockOpnameClick: () -> Unit,
    onStockOpnameFormClick: () -> Unit,
    onIncomingGoodsClick: () -> Unit,
    onIncomingGoodsFormClick: () -> Unit,
    onSupplierDebtsClick: () -> Unit,
    onReceivablesClick: () -> Unit = {},
    onCustomersClick: () -> Unit,
    onOperationalAuditClick: () -> Unit = {},
    onProfileClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onBackToCustomers: () -> Unit,
    onLogout: () -> Unit,
    viewModel: CustomerFormViewModel = viewModel(
        factory = CustomerFormViewModel.factory(customerRepository, customerId)
    )
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val renderCustomerForm: @Composable () -> Unit = {
        OwnerTambahPelangganRoute(
            uiState = uiState,
            onInputChanged = viewModel::onInputChanged,
            onSave = viewModel::save,
            onSavedReset = viewModel::resetSavedState,
            onBack = onBackToCustomers,
            onDashboardClick = onDashboardClick,
            canSetContractorAndCredit = AppAccessPolicy.can(role, AppCapability.EDIT_CUSTOMERS)
        )
    }

    if (isOwnerPersona(role)) {
        renderCustomerForm()
        return
    }

    CashierOwnerScreenHost(
        userName = name,
        role = role,
        activeDestination = CashierDestination.Customers,
        showPhoneBottomBar = false,
        onBack = onBackToCustomers,
        onLogout = onLogout,
        onDashboardClick = onDashboardClick,
        onReceivablesClick = onReceivablesClick,
        onCustomersClick = onCustomersClick,
    ) {
        renderCustomerForm()
    }
}

@Composable
fun AdminCustomerDetailScreen(
    name: String,
    role: String,
    customerRepository: CustomerRepository,
    customerId: String,
    onDashboardClick: () -> Unit,
    onProductsClick: () -> Unit,
    onAddProductClick: () -> Unit,
    onProductCategoriesClick: () -> Unit,
    onProductUnitsClick: () -> Unit,
    onCashReconciliationClick: () -> Unit = {},
    onSalesTransactionsClick: () -> Unit = {},
    onReportsClick: () -> Unit = {},
    onPriceManagementClick: () -> Unit = {},
    onStockOpnameClick: () -> Unit,
    onStockOpnameFormClick: () -> Unit,
    onIncomingGoodsClick: () -> Unit,
    onIncomingGoodsFormClick: () -> Unit,
    onSupplierDebtsClick: () -> Unit,
    onReceivablesClick: () -> Unit = {},
    onCustomersClick: () -> Unit,
    onOperationalAuditClick: () -> Unit = {},
    onProfileClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onEditCustomerClick: (String) -> Unit,
    onLogout: () -> Unit,
    viewModel: CustomerDetailViewModel = viewModel(
        factory = CustomerDetailViewModel.factory(customerRepository, customerId)
    )
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val canManage = AppAccessPolicy.can(role, AppCapability.EDIT_CUSTOMERS)
    var wasDisplayed by rememberSaveable(customerId) { mutableStateOf(false) }

    LaunchedEffect(viewModel, customerId) {
        if (wasDisplayed) viewModel.loadDetail()
        wasDisplayed = true
    }

    val renderCustomerDetail: @Composable () -> Unit = {
        OwnerDetailPelangganRoute(
            uiState = uiState,
            canManage = canManage,
            onBack = onCustomersClick,
            onRetry = viewModel::loadDetail,
            onEditCustomerClick = onEditCustomerClick,
            onDeactivateConfirm = viewModel::deactivate,
            onClearActionError = viewModel::clearActionError,
            onDeactivatedReset = viewModel::resetDeactivatedState,
            onDashboardClick = onDashboardClick,
            onActivateClick = viewModel::activate,
            onUndoActivateClick = viewModel::undoActivate,
            onReactivatedReset = viewModel::resetReactivatedState
        )
    }

    if (isOwnerPersona(role)) {
        renderCustomerDetail()
        return
    }

    CashierOwnerScreenHost(
        userName = name,
        role = role,
        activeDestination = CashierDestination.Customers,
        showPhoneBottomBar = false,
        onBack = onCustomersClick,
        onLogout = onLogout,
        onDashboardClick = onDashboardClick,
        onReceivablesClick = onReceivablesClick,
        onCustomersClick = onCustomersClick,
    ) {
        renderCustomerDetail()
    }
}

@Composable
internal fun CustomerFilterBottomSheet(
    uiState: CustomerListUiState,
    onDismiss: () -> Unit,
    onApply: (CustomerCategoryFilter, CustomerStatusFilter) -> Unit,
    sortOrder: CustomerSortOrder? = null,
    onSortApply: ((CustomerSortOrder) -> Unit)? = null,
) {
    var selectedCategory by remember(uiState.categoryFilter) { mutableStateOf(uiState.categoryFilter) }
    var selectedStatus by remember(uiState.statusFilter) { mutableStateOf(uiState.statusFilter) }
    var selectedSort by remember(sortOrder) { mutableStateOf(sortOrder ?: CustomerSortOrder.NAME_ASC) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTablet = maxWidth >= OWNER_FILTER_TABLET_BREAKPOINT
        val availableHeight = maxHeight

        FilterSheetContainer(
            title = "Filter pelanggan",
            isTablet = isTablet,
            availableHeight = availableHeight,
            onDismiss = onDismiss,
            sheetTestTag = "customer-filter-sheet",
            closeTestTag = "customer-filter-close",
            maxPhoneHeightFraction = OWNER_FILTER_MAX_PHONE_HEIGHT_FRACTION,
            footer = {
                FilterFooter(
                    isTablet = isTablet,
                    onReset = {
                        selectedCategory = CustomerCategoryFilter.ALL
                        selectedStatus = CustomerStatusFilter.ALL
                        selectedSort = CustomerSortOrder.NAME_ASC
                        onApply(CustomerCategoryFilter.ALL, CustomerStatusFilter.ALL)
                        onSortApply?.invoke(CustomerSortOrder.NAME_ASC)
                        onDismiss()
                    },
                    onApply = {
                        onApply(selectedCategory, selectedStatus)
                        onSortApply?.invoke(selectedSort)
                        onDismiss()
                    },
                    resetTestTag = "customer-filter-reset",
                    applyTestTag = "customer-filter-apply"
                )
            }
        ) {
            val sectionSpacing = if (isTablet) 24.dp else 28.dp

            FilterSection(
                label = "Tipe pelanggan",
                columns = 3,
                options = listOf(
                    SalesFilterChipOption(
                        id = CustomerCategoryFilter.ALL.name,
                        label = "Semua",
                        selected = selectedCategory == CustomerCategoryFilter.ALL,
                        testTag = "customer-filter-category-all",
                        onClick = { selectedCategory = CustomerCategoryFilter.ALL }
                    ),
                    SalesFilterChipOption(
                        id = CustomerCategoryFilter.GENERAL.name,
                        label = "Umum",
                        selected = selectedCategory == CustomerCategoryFilter.GENERAL,
                        testTag = "customer-filter-category-general",
                        onClick = { selectedCategory = CustomerCategoryFilter.GENERAL }
                    ),
                    SalesFilterChipOption(
                        id = CustomerCategoryFilter.CONTRACTOR.name,
                        label = "Kontraktor",
                        selected = selectedCategory == CustomerCategoryFilter.CONTRACTOR,
                        testTag = "customer-filter-category-contractor",
                        onClick = { selectedCategory = CustomerCategoryFilter.CONTRACTOR }
                    )
                )
            )

            Spacer(modifier = Modifier.height(sectionSpacing))

            FilterSection(
                label = "Status pelanggan",
                columns = 3,
                options = listOf(
                    SalesFilterChipOption(
                        id = CustomerStatusFilter.ALL.name,
                        label = CustomerStatusFilter.ALL.chipLabel,
                        selected = selectedStatus == CustomerStatusFilter.ALL,
                        testTag = "customer-filter-status-all",
                        onClick = { selectedStatus = CustomerStatusFilter.ALL }
                    ),
                    SalesFilterChipOption(
                        id = CustomerStatusFilter.ACTIVE.name,
                        label = CustomerStatusFilter.ACTIVE.chipLabel,
                        selected = selectedStatus == CustomerStatusFilter.ACTIVE,
                        testTag = "customer-filter-status-active",
                        onClick = { selectedStatus = CustomerStatusFilter.ACTIVE }
                    ),
                    SalesFilterChipOption(
                        id = CustomerStatusFilter.INACTIVE.name,
                        label = CustomerStatusFilter.INACTIVE.chipLabel,
                        selected = selectedStatus == CustomerStatusFilter.INACTIVE,
                        testTag = "customer-filter-status-inactive",
                        onClick = { selectedStatus = CustomerStatusFilter.INACTIVE }
                    )
                )
            )

            if (sortOrder != null && onSortApply != null) {
                Spacer(modifier = Modifier.height(sectionSpacing))

                FilterSection(
                    label = "Urutkan",
                    columns = 3,
                    options = CustomerSortOrder.entries.map { order ->
                        SalesFilterChipOption(
                            id = order.name,
                            label = order.label,
                            selected = selectedSort == order,
                            testTag = "customer-filter-sort-${order.name.lowercase(Locale.ROOT)}",
                            onClick = { selectedSort = order }
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun CustomerListLoading(compact: Boolean) {
    if (compact) {
        Column(
            modifier = Modifier.fillMaxWidth().testTag("customer-card-skeleton-list"),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            repeat(4) { CustomerCardSkeleton() }
        }
    } else {
        Surface(
            modifier = Modifier.fillMaxWidth().testTag("customer-table-skeleton"),
            color = CustomerSurface,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, CustomerLine.copy(alpha = 0.8f)),
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp)) {
                SkeletonBox(Modifier.fillMaxWidth(0.32f).height(14.dp))
                Spacer(Modifier.height(14.dp))
                repeat(5) { index ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 13.dp),
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SkeletonBox(Modifier.weight(2.5f).height(16.dp))
                        SkeletonBox(Modifier.weight(1.5f).height(14.dp))
                        SkeletonBox(Modifier.weight(1.3f).height(28.dp))
                        SkeletonBox(Modifier.weight(1.6f).height(14.dp))
                        SkeletonBox(Modifier.weight(1f).height(14.dp))
                    }
                    if (index < 4) HorizontalDivider(color = CustomerLine.copy(alpha = 0.45f))
                }
            }
        }
    }
}

@Composable
private fun CustomerCardSkeleton() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = CustomerSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, CustomerLine.copy(alpha = 0.85f)),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SkeletonBox(Modifier.size(44.dp))
                SkeletonBox(Modifier.weight(1f).height(15.dp))
                SkeletonBox(Modifier.width(70.dp).height(24.dp))
                SkeletonBox(Modifier.size(40.dp))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(2) { index ->
                    Column(modifier = Modifier.weight(1f).heightIn(min = 64.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            SkeletonBox(Modifier.size(30.dp))
                            SkeletonBox(Modifier.fillMaxWidth(0.48f).height(9.dp))
                        }
                        SkeletonBox(
                            Modifier
                                .padding(start = 38.dp, top = 5.dp)
                                .fillMaxWidth(if (index == 0) 0.72f else 1f)
                                .height(12.dp),
                        )
                    }
                }
            }
            HorizontalDivider(color = CustomerLine.copy(alpha = 0.45f))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                SkeletonBox(Modifier.weight(1f).height(28.dp))
                SkeletonBox(Modifier.weight(1f).height(28.dp))
            }
        }
    }
}

@Composable
private fun CustomerCenteredError(message: String, onRetry: () -> Unit) {
    AppErrorState(message = message, onRetry = onRetry, modifier = Modifier.height(220.dp))
}
