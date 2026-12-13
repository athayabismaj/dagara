package com.tbterminal.app.ui.dashboard.owner

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.tbterminal.app.data.model.Customer
import com.tbterminal.app.ui.auth.AlertType
import com.tbterminal.app.ui.auth.AppAlert
import com.tbterminal.app.ui.components.RefreshableContent
import com.tbterminal.app.ui.components.TopFloatingCapsule
import com.tbterminal.app.ui.customers.CustomerCategoryFilter
import com.tbterminal.app.ui.customers.CustomerListUiState
import com.tbterminal.app.ui.customers.CustomerStatusFilter
import com.tbterminal.app.ui.dashboard.LocalBackofficePageNavigation
import com.tbterminal.app.ui.dashboard.cashier.LocalCashierScreenChrome
import com.tbterminal.app.ui.dashboard.admin.AdminDestination
import com.tbterminal.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import com.tbterminal.app.ui.theme.OwnerLine
import com.tbterminal.app.ui.theme.OwnerPageBg
import com.tbterminal.app.ui.theme.OwnerTabletLine
import com.tbterminal.app.ui.theme.OwnerTabletSheetBg
import com.tbterminal.app.ui.theme.OwnerTextMuted
import com.tbterminal.app.ui.theme.OwnerTextPrimary
import com.tbterminal.app.ui.theme.SurfaceWhite
import com.tbterminal.app.ui.theme.TbterminalappTheme
import java.math.BigDecimal

private val OWNER_PELANGGAN_TABLET_BREAKPOINT = 600.dp

internal fun filterAndSortOwnerCustomers(
    customers: List<Customer>,
    searchQuery: String,
    categoryFilter: CustomerCategoryFilter,
    statusFilter: CustomerStatusFilter,
    sortOrder: CustomerSortOrder
): List<Customer> {
    val trimmedQuery = searchQuery.trim()
    val queryDigits = trimmedQuery.filter(Char::isDigit)

    val filtered = customers
        .asSequence()
        .filter { customer ->
            when (categoryFilter) {
                CustomerCategoryFilter.ALL -> true
                CustomerCategoryFilter.GENERAL -> !customer.isContractor
                CustomerCategoryFilter.CONTRACTOR -> customer.isContractor
            }
        }
        .filter { customer ->
            when (statusFilter) {
                CustomerStatusFilter.ALL -> true
                CustomerStatusFilter.ACTIVE -> customer.isActive
                CustomerStatusFilter.INACTIVE -> !customer.isActive
            }
        }
        .filter { customer ->
            if (trimmedQuery.isEmpty()) {
                true
            } else {
                val matchesName = customer.name.contains(trimmedQuery, ignoreCase = true)
                val matchesCode = customer.code?.contains(trimmedQuery, ignoreCase = true) == true
                val phoneRaw = customer.phone.orEmpty()
                val matchesPhone = phoneRaw.contains(trimmedQuery, ignoreCase = true) ||
                    (queryDigits.isNotEmpty() && phoneRaw.filter(Char::isDigit).contains(queryDigits))
                matchesName || matchesCode || matchesPhone
            }
        }
        .toList()

    return when (sortOrder) {
        CustomerSortOrder.NAME_ASC -> filtered.sortedBy { it.name.lowercase() }
        CustomerSortOrder.NAME_DESC -> filtered.sortedByDescending { it.name.lowercase() }
        CustomerSortOrder.CREDIT_DESC -> filtered.sortedWith(
            compareByDescending<Customer> { it.creditLimit }.thenBy { it.name.lowercase() }
        )
    }
}

@Composable
internal fun OwnerPelangganRoute(
    uiState: CustomerListUiState,
    canManage: Boolean,
    isSearchExpanded: Boolean,
    sortOrder: CustomerSortOrder,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onOpenFilter: () -> Unit,
    onAddCustomerClick: () -> Unit,
    onCustomerDetailClick: (String) -> Unit,
    onRefresh: () -> Unit,
    onLoadNextPage: () -> Unit,
    onRetryLoadMore: (Int) -> Unit,
    onBack: (() -> Unit)?,
    onDashboardClick: () -> Unit,
    onDismissMessage: () -> Unit,
    loadingContent: @Composable (isTablet: Boolean) -> Unit,
    errorContent: @Composable () -> Unit
) {
    val destinationNavigator = LocalAdminDestinationNavigator.current
    val pageBack = LocalBackofficePageNavigation.current.onBack
    val cashierChrome = LocalCashierScreenChrome.current
    val navigateBack: () -> Unit = onBack ?: pageBack ?: cashierChrome?.onBack ?: {
        destinationNavigator?.invoke(AdminDestination.MoreHub) ?: onDashboardClick()
    }

    BackHandler(enabled = isSearchExpanded) {
        onCloseSearch()
    }
    BackHandler(enabled = !isSearchExpanded) {
        navigateBack()
    }

    fun handleNavSelect(destination: DashboardNavDestination) {
        when (destination) {
            DashboardNavDestination.BERANDA ->
                destinationNavigator?.invoke(AdminDestination.Dashboard) ?: onDashboardClick()
            DashboardNavDestination.TRANSAKSI ->
                destinationNavigator?.invoke(AdminDestination.TransactionsHub)
            DashboardNavDestination.KEUANGAN ->
                destinationNavigator?.invoke(AdminDestination.FinanceHub)
            DashboardNavDestination.STOK ->
                destinationNavigator?.invoke(AdminDestination.StockHub)
            DashboardNavDestination.MENU -> navigateBack()
        }
    }

    // Akumulasi halaman dari CustomerListUiState agar mendukung infinite scroll tanpa mengubah ViewModel/Repository
    var accumulatedCustomers by remember { mutableStateOf<List<Customer>>(emptyList()) }
    var lastLoadedPage by remember { mutableIntStateOf(0) }
    var lastLoadedStatusFilter by remember { mutableStateOf(uiState.statusFilter) }

    LaunchedEffect(uiState.customers, uiState.page, uiState.isLoading, uiState.errorMessage, uiState.statusFilter) {
        if (uiState.statusFilter != lastLoadedStatusFilter) {
            accumulatedCustomers = emptyList()
            lastLoadedPage = 0
            lastLoadedStatusFilter = uiState.statusFilter
        }
        if (!uiState.isLoading && uiState.errorMessage == null) {
            if (uiState.page <= 1) {
                accumulatedCustomers = uiState.customers
                lastLoadedPage = 1
            } else if (uiState.page > lastLoadedPage) {
                accumulatedCustomers = (accumulatedCustomers + uiState.customers).distinctBy { it.id }
                lastLoadedPage = uiState.page
            } else if (uiState.page == lastLoadedPage) {
                // Refresh halaman terakhir yang termuat
                val updatedIds = uiState.customers.associateBy { it.id }
                accumulatedCustomers = accumulatedCustomers.map { existing ->
                    updatedIds[existing.id] ?: existing
                }
            }
        }
    }

    val isFiltered = uiState.categoryFilter != CustomerCategoryFilter.ALL ||
        uiState.statusFilter != CustomerStatusFilter.ALL
    val displayedCustomers = remember(
        accumulatedCustomers,
        uiState.searchQuery,
        uiState.categoryFilter,
        uiState.statusFilter,
        sortOrder
    ) {
        filterAndSortOwnerCustomers(
            customers = accumulatedCustomers,
            searchQuery = uiState.searchQuery,
            categoryFilter = uiState.categoryFilter,
            statusFilter = uiState.statusFilter,
            sortOrder = sortOrder
        )
    }

    // TODO: Gunakan angka ringkasan agregat seluruh halaman saat CustomerRepository/CustomerListUiState menyediakannya (saat ini dihitung dari item termuat).
    val summary = remember(accumulatedCustomers, uiState.totalCustomers) {
        PelangganSummaryUiState(
            totalCustomers = uiState.totalCustomers,
            generalCount = accumulatedCustomers.count { !it.isContractor },
            contractorCount = accumulatedCustomers.count { it.isContractor },
            activeCount = accumulatedCustomers.count { it.isActive }
        )
    }

    val hasMorePages = uiState.page < uiState.totalPages
    val footerStatus = when {
        accumulatedCustomers.isEmpty() -> PelangganFooterStatus.NONE
        uiState.isLoading -> PelangganFooterStatus.LOADING
        uiState.errorMessage != null -> PelangganFooterStatus.ERROR
        !hasMorePages -> PelangganFooterStatus.END_OF_LIST
        else -> PelangganFooterStatus.NONE
    }

    val isInitialLoading = uiState.isLoading && accumulatedCustomers.isEmpty()
    val isInitialError = uiState.errorMessage != null && accumulatedCustomers.isEmpty()
    val showEmptyState = !isInitialLoading && !isInitialError && displayedCustomers.isEmpty()
    val emptySpec = emptyStateSpecFor(
        searchQuery = uiState.searchQuery,
        isFiltered = isFiltered
    )

    var addedToastMessage by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        OwnerCustomerToastBridge.consumePendingSuccess()?.let {
            addedToastMessage = it
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        RefreshableContent(
            isRefreshing = uiState.isLoading && accumulatedCustomers.isNotEmpty(),
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize()
        ) {
            if (isInitialLoading || isInitialError || showEmptyState) {
                OwnerPelangganScreen(
                    summary = summary,
                    isSearchExpanded = isSearchExpanded,
                    searchQuery = uiState.searchQuery,
                    isFiltered = isFiltered,
                    onBack = navigateBack,
                    onOpenSearch = onOpenSearch,
                    onCloseSearch = onCloseSearch,
                    onSearchChanged = onSearchChanged,
                    onOpenFilter = onOpenFilter,
                    onNavSelect = ::handleNavSelect,
                    centerPanelContent = showEmptyState || isInitialError,
                    panelContent = { isTablet ->
                        when {
                            isInitialLoading -> loadingContent(isTablet)
                            isInitialError -> errorContent()
                            else -> EmptyState(
                                icon = emptySpec.icon,
                                iconContainerColor = emptySpec.iconContainerColor,
                                iconTint = emptySpec.iconTint,
                                title = emptySpec.title,
                                description = emptySpec.description,
                                showAddButton = canManage,
                                onAddCustomerClick = onAddCustomerClick,
                                modifier = if (isTablet) Modifier.widthIn(max = 360.dp) else Modifier
                            )
                        }
                    }
                )
            } else {
                OwnerPelangganDataScreen(
                    summary = summary,
                    customers = displayedCustomers,
                    sortLabel = sortOrder.label,
                    categoryFilter = uiState.categoryFilter,
                    statusFilter = uiState.statusFilter,
                    footerStatus = footerStatus,
                    hasMorePages = hasMorePages,
                    canManage = canManage,
                    isSearchExpanded = isSearchExpanded,
                    searchQuery = uiState.searchQuery,
                    isFiltered = isFiltered,
                    onBack = navigateBack,
                    onOpenSearch = onOpenSearch,
                    onCloseSearch = onCloseSearch,
                    onSearchChanged = onSearchChanged,
                    onOpenFilter = onOpenFilter,
                    onAddCustomerClick = onAddCustomerClick,
                    onCustomerClick = onCustomerDetailClick,
                    onLoadMore = onLoadNextPage,
                    onRetryLoadMore = { onRetryLoadMore((lastLoadedPage + 1).coerceAtLeast(1)) },
                    onNavSelect = ::handleNavSelect
                )
            }
        }

        TopFloatingCapsule(
            message = uiState.message,
            error = if (accumulatedCustomers.isEmpty() && !isInitialError) uiState.errorMessage else null,
            onDismiss = onDismissMessage,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .zIndex(99f)
        )

        AppAlert(
            type = AlertType.Success,
            title = addedToastMessage.orEmpty(),
            message = "",
            visible = !addedToastMessage.isNullOrBlank(),
            onDismiss = { addedToastMessage = null },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .zIndex(99f)
        )
    }
}

@Composable
internal fun OwnerPelangganScreen(
    summary: PelangganSummaryUiState,
    isSearchExpanded: Boolean,
    searchQuery: String,
    isFiltered: Boolean,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onOpenFilter: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    centerPanelContent: Boolean,
    panelContent: @Composable (isTablet: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    autoFocusSearch: Boolean = true,
    initialPhoneHeaderCollapsed: Boolean = false
) {
    OwnerSecondaryEmptyScaffold(
        title = "Pelanggan",
        topBar = {
            PelangganTopBar(
                isSearchExpanded = isSearchExpanded,
                searchQuery = searchQuery,
                isFiltered = isFiltered,
                showCollapsedAddCta = false,
                onBack = onBack,
                onOpenSearch = onOpenSearch,
                onCloseSearch = onCloseSearch,
                onSearchChanged = onSearchChanged,
                onOpenFilter = onOpenFilter,
                onAddCustomerClick = {},
                autoFocusSearch = autoFocusSearch
            )
        },
        summaryContent = { isTablet ->
            SummaryStats(summary = summary, isTablet = isTablet)
        },
        statsContent = { isTablet ->
            PelangganBreakdownCard(summary = summary, isTablet = isTablet)
        },
        onNavSelect = onNavSelect,
        centerPanelContent = centerPanelContent,
        initialPhoneHeaderCollapsed = initialPhoneHeaderCollapsed,
        panelContent = panelContent,
        modifier = modifier
    )
}

@Composable
internal fun OwnerPelangganDataScreen(
    summary: PelangganSummaryUiState,
    customers: List<Customer>,
    sortLabel: String,
    statusFilter: CustomerStatusFilter = CustomerStatusFilter.ALL,
    footerStatus: PelangganFooterStatus,
    hasMorePages: Boolean,
    canManage: Boolean,
    isSearchExpanded: Boolean,
    searchQuery: String,
    isFiltered: Boolean,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onOpenFilter: () -> Unit,
    onAddCustomerClick: () -> Unit,
    onCustomerClick: (String) -> Unit,
    onLoadMore: () -> Unit,
    onRetryLoadMore: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    autoFocusSearch: Boolean = true,
    listState: LazyListState = rememberLazyListState(),
    initialPhoneHeaderCollapsed: Boolean = false,
    categoryFilter: CustomerCategoryFilter = CustomerCategoryFilter.ALL
) {
    LaunchedEffect(listState, customers.size, hasMorePages, footerStatus) {
        snapshotFlow {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            val totalItems = listState.layoutInfo.totalItemsCount
            lastVisible >= (totalItems - 3).coerceAtLeast(0) && totalItems > 1
        }.collect { nearBottom ->
            if (nearBottom && hasMorePages && footerStatus == PelangganFooterStatus.NONE) {
                onLoadMore()
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(SurfaceWhite)
    ) {
        val isTablet = maxWidth >= OWNER_PELANGGAN_TABLET_BREAKPOINT
        if (isTablet) {
            TabletPelangganDataLayout(
                summary = summary,
                customers = customers,
                sortLabel = sortLabel,
                categoryFilter = categoryFilter,
                statusFilter = statusFilter,
                footerStatus = footerStatus,
                canManage = canManage,
                isSearchExpanded = isSearchExpanded,
                searchQuery = searchQuery,
                isFiltered = isFiltered,
                listState = listState,
                onBack = onBack,
                onOpenSearch = onOpenSearch,
                onCloseSearch = onCloseSearch,
                onSearchChanged = onSearchChanged,
                onOpenFilter = onOpenFilter,
                onAddCustomerClick = onAddCustomerClick,
                onCustomerClick = onCustomerClick,
                onRetryLoadMore = onRetryLoadMore,
                onNavSelect = onNavSelect,
                autoFocusSearch = autoFocusSearch
            )
        } else {
            PhonePelangganDataLayout(
                summary = summary,
                customers = customers,
                sortLabel = sortLabel,
                categoryFilter = categoryFilter,
                statusFilter = statusFilter,
                footerStatus = footerStatus,
                canManage = canManage,
                isSearchExpanded = isSearchExpanded,
                searchQuery = searchQuery,
                isFiltered = isFiltered,
                listState = listState,
                onBack = onBack,
                onOpenSearch = onOpenSearch,
                onCloseSearch = onCloseSearch,
                onSearchChanged = onSearchChanged,
                onOpenFilter = onOpenFilter,
                onAddCustomerClick = onAddCustomerClick,
                onCustomerClick = onCustomerClick,
                onRetryLoadMore = onRetryLoadMore,
                autoFocusSearch = autoFocusSearch,
                initialHeaderCollapsed = initialPhoneHeaderCollapsed
            )
        }
    }
}

@Composable
private fun PelangganListSectionTitleRow(
    sortLabel: String,
    categoryFilter: CustomerCategoryFilter,
    statusFilter: CustomerStatusFilter,
    isTablet: Boolean,
    modifier: Modifier = Modifier
) {
    val sectionTitle = when (categoryFilter) {
        CustomerCategoryFilter.ALL -> when (statusFilter) {
            CustomerStatusFilter.ALL -> "Semua pelanggan"
            CustomerStatusFilter.ACTIVE -> "Pelanggan aktif"
            CustomerStatusFilter.INACTIVE -> "Pelanggan nonaktif"
        }
        CustomerCategoryFilter.GENERAL -> when (statusFilter) {
            CustomerStatusFilter.ALL -> "Pelanggan umum"
            CustomerStatusFilter.ACTIVE -> "Umum \u00B7 aktif"
            CustomerStatusFilter.INACTIVE -> "Umum \u00B7 nonaktif"
        }
        CustomerCategoryFilter.CONTRACTOR -> when (statusFilter) {
            CustomerStatusFilter.ALL -> "Pelanggan kontraktor"
            CustomerStatusFilter.ACTIVE -> "Kontraktor \u00B7 aktif"
            CustomerStatusFilter.INACTIVE -> "Kontraktor \u00B7 nonaktif"
        }
    }

    OwnerSecondarySectionHeaderRow(
        sectionTitle = sectionTitle,
        sortLabel = sortLabel,
        sortTestTag = "pelanggan-sort-label",
        isTablet = isTablet,
        modifier = modifier
    )
}

@Composable
private fun PelangganListHeaderSection(
    sortLabel: String,
    categoryFilter: CustomerCategoryFilter,
    statusFilter: CustomerStatusFilter,
    canManage: Boolean,
    isTablet: Boolean,
    onAddCustomerClick: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        if (canManage) {
            PelangganPrimaryAddButton(onClick = onAddCustomerClick)
            Spacer(modifier = Modifier.height(24.dp))
        }

        PelangganListSectionTitleRow(
            sortLabel = sortLabel,
            categoryFilter = categoryFilter,
            statusFilter = statusFilter,
            isTablet = isTablet
        )
    }
}

@Composable
private fun PhonePelangganDataLayout(
    summary: PelangganSummaryUiState,
    customers: List<Customer>,
    sortLabel: String,
    categoryFilter: CustomerCategoryFilter,
    statusFilter: CustomerStatusFilter = CustomerStatusFilter.ALL,
    footerStatus: PelangganFooterStatus,
    canManage: Boolean,
    isSearchExpanded: Boolean,
    searchQuery: String,
    isFiltered: Boolean,
    listState: LazyListState,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onOpenFilter: () -> Unit,
    onAddCustomerClick: () -> Unit,
    onCustomerClick: (String) -> Unit,
    onRetryLoadMore: () -> Unit,
    autoFocusSearch: Boolean,
    initialHeaderCollapsed: Boolean = false
) {
    GreenCollapsingLazyHeader(
        expandedTitle = "Pelanggan",
        collapsedTitle = "Pelanggan",
        avatar = {},
        customTopBar = {
            PelangganTopBar(
                isSearchExpanded = isSearchExpanded,
                searchQuery = searchQuery,
                isFiltered = isFiltered,
                showCollapsedAddCta = false,
                onBack = onBack,
                onOpenSearch = onOpenSearch,
                onCloseSearch = onCloseSearch,
                onSearchChanged = onSearchChanged,
                onOpenFilter = onOpenFilter,
                onAddCustomerClick = onAddCustomerClick,
                autoFocusSearch = autoFocusSearch
            )
        },
        heroTopPadding = 12.dp,
        heroBottomPadding = 28.dp,
        sheetBackgroundColor = OwnerPageBg,
        listState = listState,
        listTestTag = "owner-pelanggan-lazy-list",
        initialCollapsed = initialHeaderCollapsed,
        summaryContent = {
            SummaryStats(summary = summary, isTablet = false)
        },
        statsContent = {
            PelangganBreakdownCard(summary = summary, isTablet = false)
        },
        floatingAction = if (canManage) {
            {
                OwnerSecondaryFloatingAddPill(
                    visible = !isSearchExpanded,
                    label = "Tambah",
                    contentDescription = "Tambah pelanggan",
                    testTag = "pelanggan-floating-cta",
                    onClick = onAddCustomerClick
                )
            }
        } else {
            null
        }
    ) {
        item(key = "pelanggan-section-header") {
            PelangganListSectionTitleRow(
                sortLabel = sortLabel,
                categoryFilter = categoryFilter,
                statusFilter = statusFilter,
                isTablet = false,
                modifier = Modifier.padding(horizontal = 21.dp)
            )
        }

        itemsIndexed(
            items = customers,
            key = { _, customer -> customer.id }
        ) { index, customer ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 21.dp)
            ) {
                CustomerRow(
                    customer = customer,
                    onClick = { onCustomerClick(customer.id) },
                    dotBorderColor = OwnerPageBg
                )
                if (index < customers.lastIndex) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 52.dp)
                            .height(1.dp)
                            .background(OwnerLine)
                    )
                }
            }
        }

        item(key = "pelanggan-footer") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 21.dp, top = 8.dp, end = 21.dp)
            ) {
                ListFooterState(
                    status = footerStatus,
                    onRetry = onRetryLoadMore
                )
            }
        }
    }
}

@Composable
private fun TabletPelangganDataLayout(
    summary: PelangganSummaryUiState,
    customers: List<Customer>,
    sortLabel: String,
    categoryFilter: CustomerCategoryFilter,
    statusFilter: CustomerStatusFilter = CustomerStatusFilter.ALL,
    footerStatus: PelangganFooterStatus,
    canManage: Boolean,
    isSearchExpanded: Boolean,
    searchQuery: String,
    isFiltered: Boolean,
    listState: LazyListState,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onOpenFilter: () -> Unit,
    onAddCustomerClick: () -> Unit,
    onCustomerClick: (String) -> Unit,
    onRetryLoadMore: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    autoFocusSearch: Boolean
) {
    GreenTabletSplitScaffold(
        navRail = {
            OwnerTabletNavRail(
                activeDestination = DashboardNavDestination.MENU,
                onNavSelect = onNavSelect
            )
        },
        title = "Pelanggan",
        avatar = {},
        customTopBar = {
            PelangganTopBar(
                isSearchExpanded = isSearchExpanded,
                searchQuery = searchQuery,
                isFiltered = isFiltered,
                showCollapsedAddCta = false,
                onBack = onBack,
                onOpenSearch = onOpenSearch,
                onCloseSearch = onCloseSearch,
                onSearchChanged = onSearchChanged,
                onOpenFilter = onOpenFilter,
                onAddCustomerClick = onAddCustomerClick,
                autoFocusSearch = autoFocusSearch
            )
        },
        summaryAtBottom = true,
        summaryContent = {
            SummaryStats(summary = summary, isTablet = true)
        },
        statsContent = {
            PelangganBreakdownCard(summary = summary, isTablet = true)
        },
        sheetBackgroundColor = OwnerTabletSheetBg,
        sheetTopPadding = 36.dp,
        customSheetContent = { contentPadding ->
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("owner-pelanggan-lazy-list"),
                contentPadding = contentPadding
            ) {
                item(key = "pelanggan-top-controls") {
                    PelangganListHeaderSection(
                        sortLabel = sortLabel,
                        categoryFilter = categoryFilter,
                        statusFilter = statusFilter,
                        canManage = canManage,
                        isTablet = true,
                        onAddCustomerClick = onAddCustomerClick
                    )
                }

                itemsIndexed(
                    items = customers,
                    key = { _, customer -> customer.id }
                ) { index, customer ->
                    Column(modifier = Modifier.fillMaxWidth()) {
                        CustomerRow(
                            customer = customer,
                            onClick = { onCustomerClick(customer.id) },
                            dotBorderColor = OwnerTabletSheetBg
                        )
                        if (index < customers.lastIndex) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 52.dp)
                                    .height(1.dp)
                                    .background(OwnerTabletLine)
                            )
                        }
                    }
                }

                item(key = "pelanggan-footer") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                    ) {
                        ListFooterState(
                            status = footerStatus,
                            onRetry = onRetryLoadMore
                        )
                    }
                }
            }
        }
    )
}

internal fun sampleReferenceCustomers(): List<Customer> = listOf(
    Customer(
        id = "c1",
        name = "Pelanggan Contoh",
        phone = "081234567890",
        address = null,
        isContractor = true,
        creditLimit = BigDecimal("5000000"),
        paymentTermDays = 14,
        isActive = true,
        createdAt = "2026-01-01T00:00:00Z",
        updatedAt = "2026-01-01T00:00:00Z"
    ),
    Customer(
        id = "c2",
        name = "CV Maju Bangun",
        phone = "082155667788",
        address = null,
        isContractor = true,
        creditLimit = BigDecimal("10000000"),
        paymentTermDays = 30,
        isActive = true,
        createdAt = "2026-01-01T00:00:00Z",
        updatedAt = "2026-01-01T00:00:00Z"
    ),
    Customer(
        id = "c3",
        name = "Dewi Wulandari",
        phone = "083822114455",
        address = null,
        isContractor = false,
        creditLimit = BigDecimal.ZERO,
        paymentTermDays = 0,
        isActive = false,
        createdAt = "2026-01-01T00:00:00Z",
        updatedAt = "2026-01-01T00:00:00Z"
    ),
    Customer(
        id = "c4",
        name = "Hendra Kurniawan",
        phone = null,
        address = null,
        isContractor = false,
        creditLimit = BigDecimal.ZERO,
        paymentTermDays = 0,
        isActive = true,
        createdAt = "2026-01-01T00:00:00Z",
        updatedAt = "2026-01-01T00:00:00Z"
    ),
    Customer(
        id = "c5",
        name = "Jagad",
        phone = "08915454644",
        address = null,
        isContractor = false,
        creditLimit = BigDecimal.ZERO,
        paymentTermDays = 0,
        isActive = true,
        createdAt = "2026-01-01T00:00:00Z",
        updatedAt = "2026-01-01T00:00:00Z"
    ),
    Customer(
        id = "c6",
        name = "Siti Aminah",
        phone = "085711223344",
        address = null,
        isContractor = false,
        creditLimit = BigDecimal.ZERO,
        paymentTermDays = 0,
        isActive = true,
        createdAt = "2026-01-01T00:00:00Z",
        updatedAt = "2026-01-01T00:00:00Z"
    )
)

@Preview(
    name = "OwnerPelangganEmptyPhone",
    showBackground = true,
    widthDp = 390,
    heightDp = 844
)
@Composable
internal fun OwnerPelangganEmptyPhonePreview() {
    TbterminalappTheme {
        val spec = emptyStateSpecFor(searchQuery = "", isFiltered = false)
        OwnerPelangganScreen(
            summary = PelangganSummaryUiState(),
            isSearchExpanded = false,
            searchQuery = "",
            isFiltered = false,
            onBack = {},
            onOpenSearch = {},
            onCloseSearch = {},
            onSearchChanged = {},
            onOpenFilter = {},
            onNavSelect = {},
            centerPanelContent = true,
            panelContent = { isTablet ->
                EmptyState(
                    icon = spec.icon,
                    iconContainerColor = spec.iconContainerColor,
                    iconTint = spec.iconTint,
                    title = spec.title,
                    description = spec.description,
                    showAddButton = true,
                    onAddCustomerClick = {},
                    modifier = if (isTablet) Modifier.widthIn(max = 360.dp) else Modifier
                )
            }
        )
    }
}

@Preview(
    name = "OwnerPelangganEmptyTablet",
    showBackground = true,
    widthDp = 1024,
    heightDp = 768
)
@Composable
internal fun OwnerPelangganEmptyTabletPreview() {
    TbterminalappTheme {
        val spec = emptyStateSpecFor(searchQuery = "", isFiltered = false)
        OwnerPelangganScreen(
            summary = PelangganSummaryUiState(),
            isSearchExpanded = false,
            searchQuery = "",
            isFiltered = false,
            onBack = {},
            onOpenSearch = {},
            onCloseSearch = {},
            onSearchChanged = {},
            onOpenFilter = {},
            onNavSelect = {},
            centerPanelContent = true,
            panelContent = { isTablet ->
                EmptyState(
                    icon = spec.icon,
                    iconContainerColor = spec.iconContainerColor,
                    iconTint = spec.iconTint,
                    title = spec.title,
                    description = spec.description,
                    showAddButton = true,
                    onAddCustomerClick = {},
                    modifier = if (isTablet) Modifier.widthIn(max = 360.dp) else Modifier
                )
            }
        )
    }
}

@Preview(
    name = "OwnerPelangganSearchNotFoundPhone",
    showBackground = true,
    widthDp = 390,
    heightDp = 844
)
@Composable
internal fun OwnerPelangganSearchNotFoundPhonePreview() {
    TbterminalappTheme {
        val query = "Contoh"
        val spec = emptyStateSpecFor(searchQuery = query, isFiltered = false)
        OwnerPelangganScreen(
            summary = PelangganSummaryUiState(),
            isSearchExpanded = true,
            searchQuery = query,
            isFiltered = false,
            onBack = {},
            onOpenSearch = {},
            onCloseSearch = {},
            onSearchChanged = {},
            onOpenFilter = {},
            onNavSelect = {},
            centerPanelContent = true,
            autoFocusSearch = false,
            panelContent = { isTablet ->
                EmptyState(
                    icon = spec.icon,
                    iconContainerColor = spec.iconContainerColor,
                    iconTint = spec.iconTint,
                    title = spec.title,
                    description = spec.description,
                    showAddButton = true,
                    onAddCustomerClick = {},
                    modifier = if (isTablet) Modifier.widthIn(max = 360.dp) else Modifier
                )
            }
        )
    }
}

@Preview(
    name = "OwnerPelangganDataPhone",
    showBackground = true,
    widthDp = 412,
    heightDp = 915
)
@Composable
internal fun OwnerPelangganDataPhonePreview() {
    TbterminalappTheme {
        OwnerPelangganDataScreen(
            summary = PelangganSummaryUiState(
                totalCustomers = 6L,
                generalCount = 4,
                contractorCount = 2,
                activeCount = 5
            ),
            customers = sampleReferenceCustomers(),
            sortLabel = CustomerSortOrder.NAME_ASC.label,
            footerStatus = PelangganFooterStatus.LOADING,
            hasMorePages = true,
            canManage = true,
            isSearchExpanded = false,
            searchQuery = "",
            isFiltered = false,
            onBack = {},
            onOpenSearch = {},
            onCloseSearch = {},
            onSearchChanged = {},
            onOpenFilter = {},
            onAddCustomerClick = {},
            onCustomerClick = {},
            onLoadMore = {},
            onRetryLoadMore = {},
            onNavSelect = {}
        )
    }
}

@Preview(
    name = "OwnerPelangganDataPhoneScrolled",
    showBackground = true,
    widthDp = 412,
    heightDp = 915
)
@Composable
internal fun OwnerPelangganDataPhoneScrolledPreview() {
    TbterminalappTheme {
        OwnerPelangganDataScreen(
            summary = PelangganSummaryUiState(
                totalCustomers = 6L,
                generalCount = 4,
                contractorCount = 2,
                activeCount = 5
            ),
            customers = sampleReferenceCustomers(),
            sortLabel = CustomerSortOrder.NAME_ASC.label,
            footerStatus = PelangganFooterStatus.LOADING,
            hasMorePages = true,
            canManage = true,
            isSearchExpanded = false,
            searchQuery = "",
            isFiltered = false,
            onBack = {},
            onOpenSearch = {},
            onCloseSearch = {},
            onSearchChanged = {},
            onOpenFilter = {},
            onAddCustomerClick = {},
            onCustomerClick = {},
            onLoadMore = {},
            onRetryLoadMore = {},
            onNavSelect = {},
            initialPhoneHeaderCollapsed = true
        )
    }
}

@Preview(
    name = "OwnerPelangganDataTablet",
    showBackground = true,
    widthDp = 1024,
    heightDp = 768
)
@Composable
internal fun OwnerPelangganDataTabletPreview() {
    TbterminalappTheme {
        OwnerPelangganDataScreen(
            summary = PelangganSummaryUiState(
                totalCustomers = 6L,
                generalCount = 4,
                contractorCount = 2,
                activeCount = 5
            ),
            customers = sampleReferenceCustomers(),
            sortLabel = CustomerSortOrder.NAME_ASC.label,
            footerStatus = PelangganFooterStatus.LOADING,
            hasMorePages = true,
            canManage = true,
            isSearchExpanded = false,
            searchQuery = "",
            isFiltered = false,
            onBack = {},
            onOpenSearch = {},
            onCloseSearch = {},
            onSearchChanged = {},
            onOpenFilter = {},
            onAddCustomerClick = {},
            onCustomerClick = {},
            onLoadMore = {},
            onRetryLoadMore = {},
            onNavSelect = {}
        )
    }
}
