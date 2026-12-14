package id.dagara.app.ui.receivables

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Description

import androidx.compose.ui.graphics.Color
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.repository.ReceivableRepository
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.navigation.AppAccessPolicy
import id.dagara.app.navigation.AppCapability
import id.dagara.app.ui.dashboard.admin.AdminDashboardShell
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.cashier.CashierDestination
import id.dagara.app.ui.dashboard.cashier.CashierOwnerScreenHost
import id.dagara.app.ui.dashboard.isOwnerPersona
import id.dagara.app.ui.dashboard.owner.OwnerPembayaranPiutangRoute
import id.dagara.app.ui.dashboard.owner.OwnerPiutangPelangganRoute
import id.dagara.app.ui.dashboard.owner.ownerTextStyle
import id.dagara.app.ui.receivablepayments.ReceivablePaymentHistoryViewModel
import id.dagara.app.ui.receivablepayments.ReceivablePaymentReceiptDialog
import id.dagara.app.ui.components.RefreshableContent
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.OwnerGreenInk
import id.dagara.app.ui.theme.OwnerPageBg
import id.dagara.app.ui.theme.OwnerTextMuted
import id.dagara.app.ui.theme.SurfaceWhite

private enum class CashierReceivableTab { BILLS, PAYMENTS }

@Composable
fun AdminReceivableScreen(
    name: String,
    role: String,
    receivableRepository: ReceivableRepository,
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
    onReceivablesClick: () -> Unit,
    onCustomersClick: () -> Unit = {},
    onReceivablePaymentsClick: (() -> Unit)? = null,
    onOperationalAuditClick: () -> Unit = {},
    onProfileClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onBack: () -> Unit = {},
    onCustomerDetailClick: (String) -> Unit = {},
    onAddOpeningBalanceClick: () -> Unit = {},
    onAddAdjustmentClick: () -> Unit = {},
    onLogout: () -> Unit,
    viewModel: ReceivableViewModel = viewModel(
        factory = ReceivableViewModel.factory(receivableRepository, customerRepository, role)
    )
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var wasDisplayed by rememberSaveable { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(viewModel) {
        if (wasDisplayed) {
            viewModel.refresh()
        }
        wasDisplayed = true
    }
    var isSearchExpanded by rememberSaveable { mutableStateOf(false) }
    var showFilterPopup by remember { mutableStateOf(false) }
    var showSummaryPopup by rememberSaveable { mutableStateOf(false) }
    var showQuickBillSheet by rememberSaveable { mutableStateOf(false) }

    val isAnyPopupOpen = uiState.selectedReceivable != null ||
        uiState.isOpeningBalanceOpen ||
        uiState.isAdjustmentOpen ||
        uiState.lastPaymentReceipt != null ||
        showFilterPopup ||
        showSummaryPopup ||
        showQuickBillSheet
    val popupBlurRadius by animateDpAsState(
        targetValue = if (isAnyPopupOpen) 16.dp else 0.dp,
        label = "receivable_route_blur"
    )

    val isFiltered = uiState.statusFilter != ReceivableStatusFilter.All ||
        uiState.sortOrder != ReceivableSortOrder.NearestDueDate ||
        uiState.dueFilter != ReceivableDueFilter.All

    val isCashier = !isOwnerPersona(role)
    var activeCashierTab by rememberSaveable { mutableStateOf(CashierReceivableTab.BILLS) }
    val renderReceivables: @Composable () -> Unit = {
        OwnerPiutangPelangganRoute(
            uiState = uiState,
            canAdjust = canManageReceivableAdjustment(role),
            isSearchExpanded = isSearchExpanded,
            showFilterPopup = showFilterPopup,
            onOpenSearch = { isSearchExpanded = true },
            onCloseSearch = {
                isSearchExpanded = false
                if (uiState.searchQuery.isNotEmpty()) {
                    viewModel.onSearchChanged("")
                }
            },
            onSearchChanged = viewModel::onSearchChanged,
            onOpenFilter = { showFilterPopup = true },
            onDismissFilter = { showFilterPopup = false },
            onApplyFilter = viewModel::applyFilters,
            onRefresh = viewModel::refresh,
            onLoadNextPage = viewModel::loadNextPage,
            onRetryLoadMore = viewModel::retryLoadMore,
            onAddOpeningBalance = onAddOpeningBalanceClick,
            onAddAdjustment = onAddAdjustmentClick,
            onQuickBillClick = { showQuickBillSheet = true },
            onCustomerDetailClick = onCustomerDetailClick,
            onBack = if (isCashier) onBack else null,
            onDashboardClick = onDashboardClick,
            onDismissMessage = viewModel::clearMessage,
            canAddOpeningBalance = !isCashier,
            topContent = if (isCashier) {
                {
                    CashierReceivableTabBar(
                        activeTab = activeCashierTab,
                        onSelectTab = { activeCashierTab = it },
                    )
                }
            } else {
                null
            },
        )
    }

    if (!isCashier) {
        renderReceivables()
    } else {
        CashierOwnerScreenHost(
            userName = name,
            role = role,
            activeDestination = CashierDestination.Receivables,
            showPhoneBottomBar = true,
            onBack = onBack,
            onLogout = onLogout,
            onDashboardClick = onDashboardClick,
            onReceivablesClick = { activeCashierTab = CashierReceivableTab.BILLS },
            onCustomersClick = onCustomersClick,
            onReceivablePaymentsClick = { activeCashierTab = CashierReceivableTab.PAYMENTS },
        ) {
            if (activeCashierTab == CashierReceivableTab.BILLS) {
                renderReceivables()
            } else {
                val paymentHistoryViewModel: ReceivablePaymentHistoryViewModel = viewModel(
                    factory = ReceivablePaymentHistoryViewModel.factory(receivableRepository)
                )
                val paymentState by paymentHistoryViewModel.uiState.collectAsStateWithLifecycle()
                var paymentSearchExpanded by rememberSaveable { mutableStateOf(false) }
                var showPaymentFilterPopup by remember { mutableStateOf(false) }
                OwnerPembayaranPiutangRoute(
                    uiState = paymentState,
                    canReverse = AppAccessPolicy.can(role, AppCapability.REVERSE_RECEIVABLE_PAYMENTS),
                    isSearchExpanded = paymentSearchExpanded,
                    showFilterPopup = showPaymentFilterPopup,
                    onOpenSearch = { paymentSearchExpanded = true },
                    onCloseSearch = {
                        paymentSearchExpanded = false
                        if (paymentState.searchQuery.isNotEmpty()) {
                            paymentHistoryViewModel.onSearchChanged("")
                        }
                    },
                    onSearchChanged = paymentHistoryViewModel::onSearchChanged,
                    onOpenFilter = { showPaymentFilterPopup = true },
                    onDismissFilter = { showPaymentFilterPopup = false },
                    onApplyFilter = { method, status, preset, dateFrom, dateTo ->
                        paymentHistoryViewModel.applyOwnerFilter(method, status, preset, dateFrom, dateTo)
                    },
                    onRefresh = paymentHistoryViewModel::refresh,
                    onLoadNextPage = paymentHistoryViewModel::loadNextPage,
                    onRetryLoadMore = paymentHistoryViewModel::retryLoadMore,
                    onShowDetail = paymentHistoryViewModel::showDetail,
                    onDismissDetail = paymentHistoryViewModel::dismissDetail,
                    onOpenReversal = paymentHistoryViewModel::openReversal,
                    onReversalReasonChanged = paymentHistoryViewModel::onReversalReasonChanged,
                    onDismissReversal = paymentHistoryViewModel::dismissReversal,
                    onSubmitReversal = paymentHistoryViewModel::submitReversal,
                    onDismissReversalReceipt = paymentHistoryViewModel::dismissReversalReceipt,
                    onBack = { activeCashierTab = CashierReceivableTab.BILLS },
                    onDashboardClick = onDashboardClick,
                    onFinanceClick = { activeCashierTab = CashierReceivableTab.BILLS },
                    onDismissFeedback = paymentHistoryViewModel::clearFeedback,
                    topContent = {
                        CashierReceivableTabBar(
                            activeTab = activeCashierTab,
                            onSelectTab = { activeCashierTab = it },
                        )
                    },
                    showBackButton = false,
                )
            }
        }
    }



    uiState.selectedReceivable?.let { receivable ->
        ReceivablePaymentDialog(
            receivable = receivable,
            uiState = uiState,
            onAmountChanged = viewModel::onPaymentAmountChanged,
            onMethodChanged = viewModel::onPaymentMethodChanged,
            onReferenceChanged = viewModel::onReferenceChanged,
            onNotesChanged = viewModel::onNotesChanged,
            onDismiss = viewModel::closePayment,
            onSubmit = viewModel::submitPayment
        )
    }

    if (uiState.isOpeningBalanceOpen) {
        OpeningReceivableDialog(
            customerRepository = customerRepository,
            uiState = uiState,
            onCustomerChanged = viewModel::onOpeningCustomerChanged,
            onCustomerSelected = viewModel::onOpeningCustomerSelected,
            onAmountChanged = viewModel::onOpeningAmountChanged,
            onDebtDateChanged = viewModel::onOpeningDebtDateChanged,
            onDueDateChanged = viewModel::onOpeningDueDateChanged,
            onLegacyInvoiceChanged = viewModel::onOpeningLegacyInvoiceChanged,
            onNotesChanged = viewModel::onOpeningNotesChanged,
            onDismiss = viewModel::closeOpeningBalance,
            onSubmit = viewModel::submitOpeningBalance
        )
    }

    if (uiState.isAdjustmentOpen) {
        AdjustmentReceivableDialog(
            customerRepository = customerRepository,
            uiState = uiState,
            onCustomerChanged = viewModel::onAdjustmentCustomerChanged,
            onCustomerSelected = viewModel::onAdjustmentCustomerSelected,
            onAmountChanged = viewModel::onAdjustmentAmountChanged,
            onDebtDateChanged = viewModel::onAdjustmentDebtDateChanged,
            onDueDateChanged = viewModel::onAdjustmentDueDateChanged,
            onReferenceChanged = viewModel::onAdjustmentReferenceChanged,
            onReasonChanged = viewModel::onAdjustmentReasonChanged,
            onDismiss = viewModel::closeAdjustment,
            onSubmit = viewModel::submitAdjustment
        )
    }

    uiState.lastPaymentReceipt?.let { receipt ->
        ReceivablePaymentReceiptDialog(
            receipt = receipt,
            onDismiss = viewModel::dismissPaymentReceipt
        )
    }

    if (showQuickBillSheet) {
        QuickBillBottomSheet(
            uiState = uiState,
            onDismiss = { showQuickBillSheet = false }
        )
    }
}

@Composable
private fun CashierReceivableTabBar(
    activeTab: CashierReceivableTab,
    onSelectTab: (CashierReceivableTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(OwnerPageBg)
            .border(1.dp, OwnerBorder, RoundedCornerShape(12.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        CashierReceivableTabPill(
            label = "Tagihan",
            selected = activeTab == CashierReceivableTab.BILLS,
            onClick = { onSelectTab(CashierReceivableTab.BILLS) },
            testTag = "cashier-receivable-tab-bills",
            modifier = Modifier.weight(1f),
        )
        CashierReceivableTabPill(
            label = "Riwayat Bayar",
            selected = activeTab == CashierReceivableTab.PAYMENTS,
            onClick = { onSelectTab(CashierReceivableTab.PAYMENTS) },
            testTag = "cashier-receivable-tab-payments",
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun CashierReceivableTabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .heightIn(min = 38.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) SurfaceWhite else androidx.compose.ui.graphics.Color.Transparent)
            .then(
                if (selected) Modifier.border(1.dp, OwnerBorder, RoundedCornerShape(9.dp))
                else Modifier
            )
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.material3.Text(
            text = label,
            style = ownerTextStyle(
                fontSize = 13.sp,
                lineHeight = 16.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) OwnerGreenInk else OwnerTextMuted,
            ),
            maxLines = 1,
        )
    }
}
