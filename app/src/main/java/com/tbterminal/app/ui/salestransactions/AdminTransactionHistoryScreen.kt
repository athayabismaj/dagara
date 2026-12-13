package com.tbterminal.app.ui.salestransactions

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tbterminal.app.data.local.dao.TransactionDao
import com.tbterminal.app.data.model.CashTransaction
import com.tbterminal.app.data.repository.CashReconciliationRepository
import com.tbterminal.app.data.sync.v1.OfflineSyncActions
import com.tbterminal.app.ui.dashboard.DashboardBrandGreenDark
import com.tbterminal.app.ui.dashboard.DashboardTextSecondary
import com.tbterminal.app.ui.dashboard.DashboardWarningOrange
import com.tbterminal.app.ui.dashboard.owner.OwnerRiwayatPenjualanRoute
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun AdminTransactionHistoryScreen(
    name: String,
    role: String,
    cashReconciliationRepository: CashReconciliationRepository,
    transactionDao: TransactionDao? = null,
    offlineSyncActions: OfflineSyncActions? = null,
    onDashboardClick: () -> Unit,
    onProductsClick: () -> Unit,
    onAddProductClick: () -> Unit,
    onProductCategoriesClick: () -> Unit,
    onProductUnitsClick: () -> Unit,
    onCashReconciliationClick: () -> Unit,
    onSalesTransactionsClick: () -> Unit,
    onReportsClick: () -> Unit,
    onPriceManagementClick: () -> Unit,
    onStockOpnameClick: () -> Unit,
    onStockOpnameFormClick: () -> Unit,
    onIncomingGoodsClick: () -> Unit,
    onIncomingGoodsFormClick: () -> Unit,
    onSupplierDebtsClick: () -> Unit,
    onReceivablesClick: () -> Unit,
    onCustomersClick: () -> Unit,
    onOperationalAuditClick: () -> Unit,
    onProfileClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onReceiptClick: (String) -> Unit,
    onLogout: () -> Unit,
    onBack: (() -> Unit)? = null,
    onNewTransactionClick: () -> Unit = {},
    onQuotationsClick: () -> Unit = {},
    viewModel: AdminTransactionHistoryViewModel = viewModel(
        factory = AdminTransactionHistoryViewModel.factory(
            repository = cashReconciliationRepository,
            transactionDao = transactionDao,
            offlineSyncActions = offlineSyncActions,
        ),
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var isSearchExpanded by rememberSaveable { mutableStateOf(false) }
    var showFilterPopup by remember { mutableStateOf(false) }
    var showSummaryPopup by rememberSaveable { mutableStateOf(false) }

    val todayStr = remember { LocalDate.now(WIB_ZONE).toString() }
    val isDateFiltered = uiState.selectedPreset != "Hari ini" ||
        ((uiState.startDate != null && uiState.startDate != todayStr) || (uiState.endDate != null && uiState.endDate != todayStr))
    val isStatusFiltered = uiState.statusFilter != "Semua"
    val isPaymentFiltered = uiState.paymentMethodFilter != "Semua"
    val isSortFiltered = uiState.sortOrder != SalesSortOrder.Newest
    val isFlagFiltered = uiState.selectedFlags.isNotEmpty()
    val isFiltered = isDateFiltered || isStatusFiltered || isPaymentFiltered || isSortFiltered || isFlagFiltered

    LaunchedEffect(Unit) { viewModel.loadTransactions(page = 1) }

    OwnerRiwayatPenjualanRoute(
        uiState = uiState,
        isSearchExpanded = isSearchExpanded,
        showFilterPopup = showFilterPopup,
        onOpenSearch = { isSearchExpanded = true },
        onCloseSearch = {
            isSearchExpanded = false
            if (uiState.query.isNotEmpty()) {
                viewModel.updateSearchQuery("")
            }
        },
        onSearchChanged = viewModel::updateSearchQuery,
        onOpenFilter = { showFilterPopup = true },
        onDismissFilter = { showFilterPopup = false },
        onApplyFilter = viewModel::applyFilters,
        onApplyFilterWithFlags = { status, payment, start, end, preset, sortOrder, flags ->
            viewModel.applyFilters(
                status = status,
                paymentMethod = payment,
                startDateStr = start,
                endDateStr = end,
                preset = preset,
                sortOrder = sortOrder,
                selectedFlags = flags,
            )
        },
        onResetAllFilters = {
            val today = LocalDate.now(WIB_ZONE).toString()
            viewModel.updateSearchQuery("")
            viewModel.applyFilters(
                status = "Semua",
                paymentMethod = "Semua",
                startDateStr = today,
                endDateStr = today,
                preset = "Hari ini",
                sortOrder = SalesSortOrder.Newest,
                selectedFlags = emptyList(),
            )
        },
        onSyncClick = viewModel::syncLocalTransaction,
        onSyncAllClick = viewModel::syncAllLocalTransactions,
        onRefresh = viewModel::refresh,
        onLoadNextPage = viewModel::nextPage,
        onRetryLoadMore = { page -> viewModel.loadTransactions(page) },
        onReceiptClick = onReceiptClick,
        onBack = onBack,
        onDashboardClick = onDashboardClick,
        onProductsClick = onProductsClick,
        onReceivablesClick = onReceivablesClick,
        onSettingsClick = onSettingsClick,
        onDismissError = viewModel::clearError
    )
}

internal fun CashTransaction.receiptNumber(): String = receiptId

internal fun BigDecimal.moneyText(): String {
    val formatter = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("id-ID"))
    formatter.maximumFractionDigits = 0
    return formatter.format(this).replace(" ", "")
}

private val WIB_ZONE = ZoneId.of("Asia/Jakarta")

private fun parseToWib(raw: String): ZonedDateTime? {
    val trimmed = raw.trim()
    return runCatching { OffsetDateTime.parse(trimmed).atZoneSameInstant(WIB_ZONE) }.getOrNull()
        ?: runCatching { Instant.parse(trimmed).atZone(WIB_ZONE) }.getOrNull()
        ?: runCatching { LocalDateTime.parse(trimmed).atZone(WIB_ZONE) }.getOrNull()
        ?: runCatching { LocalDate.parse(trimmed.take(10)).atStartOfDay(WIB_ZONE) }.getOrNull()
}

internal fun String.displayDateTime(): String = runCatching {
    parseToWib(this)?.format(
        DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm", Locale.forLanguageTag("id-ID")),
    ) ?: this
}.getOrDefault(this)

internal fun String.displayDate(): String = runCatching {
    parseToWib(this)?.format(
        DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.forLanguageTag("id-ID")),
    ) ?: "-"
}.getOrDefault("-")

internal fun String.displayTime(): String = runCatching {
    parseToWib(this)?.format(DateTimeFormatter.ofPattern("HH:mm", Locale.forLanguageTag("id-ID"))) ?: "-"
}.getOrDefault("-")

internal fun String.displayShortDateTime(): String = runCatching {
    parseToWib(this)?.format(
        DateTimeFormatter.ofPattern("dd MMM, HH:mm", Locale.forLanguageTag("id-ID"))
    ) ?: "${displayDate().take(6)}, ${displayTime()}"
}.getOrDefault("-")

internal fun String.statusColor(): Color = when (lowercase()) {
    "lunas", "paid", "success", "completed" -> DashboardBrandGreenDark
    "dp", "partial" -> DashboardWarningOrange
    "hutang", "unpaid" -> Color(0xFFEF4444)
    "voided" -> Color(0xFF7F1D1D)
    "refunded", "refund" -> Color(0xFFE11D48)
    else -> DashboardTextSecondary
}

internal fun String.formatDisplayDate(): String = runCatching {
    LocalDate.parse(this).format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
}.getOrDefault(this)
