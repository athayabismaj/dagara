package id.dagara.app.ui.receivables

import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.dagara.app.data.model.Customer
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.ui.common.parseWholeRupiahInput
import id.dagara.app.ui.components.AppDatePickerDialog
import id.dagara.app.ui.dashboard.admin.AdminDashboardShell
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.cashier.CashierDestination
import id.dagara.app.ui.dashboard.cashier.CashierOwnerScreenHost
import id.dagara.app.ui.dashboard.isOwnerPersona
import id.dagara.app.ui.dashboard.owner.OwnerSaldoAwalPiutangRoute
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale

private val Brand50 = Color(0xFFF0F7F5)
private val Brand100 = Color(0xFFE1EFEA)
private val Brand200 = Color(0xFFC4DFD6)
private val Brand600 = Color(0xFF256B57)
private val Brand700 = Color(0xFF1D5344)
private val Slate50 = Color(0xFFF8FAFC)
private val Slate100 = Color(0xFFF1F5F9)
private val Slate200 = Color(0xFFE2E8F0)
private val Slate300 = Color(0xFFCBD5E1)
private val Slate400 = Color(0xFF94A3B8)
private val Slate500 = Color(0xFF64748B)
private val Slate600 = Color(0xFF475569)
private val Slate700 = Color(0xFF334155)
private val Slate800 = Color(0xFF1E293B)
private val Slate900 = Color(0xFF0F172A)

private fun formatRupiah(amount: BigDecimal): String {
    val formatter = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("id-ID"))
    return formatter.format(amount).replace("Rp", "Rp ")
}

private fun formatIndoDate(dateStr: String): String {
    return try {
        val date = LocalDate.parse(dateStr)
        val months = arrayOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")
        String.format("%02d %s %d", date.dayOfMonth, months[date.monthValue - 1], date.year)
    } catch (e: Exception) {
        dateStr
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminOpeningReceivableScreen(
    name: String,
    role: String,
    customerId: String? = null,
    viewModel: ReceivableViewModel,
    customerRepository: CustomerRepository,
    onDashboardClick: () -> Unit,
    onProductsClick: () -> Unit,
    onAddProductClick: () -> Unit = onProductsClick,
    onProductCategoriesClick: () -> Unit = onProductsClick,
    onProductUnitsClick: () -> Unit = onProductsClick,
    onStockOpnameClick: () -> Unit = {},
    onStockOpnameFormClick: () -> Unit = onStockOpnameClick,
    onIncomingGoodsClick: () -> Unit = {},
    onIncomingGoodsFormClick: () -> Unit = onIncomingGoodsClick,
    onSupplierDebtsClick: () -> Unit = {},
    onReceivablesClick: () -> Unit = {},
    onCustomersClick: () -> Unit = {},
    onAddCustomerClick: () -> Unit = onCustomersClick,
    onReportsClick: () -> Unit = {},
    onOperationalAuditClick: () -> Unit = {},
    onProfileClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onBackToReceivables: () -> Unit,
    onLogout: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val configuration = LocalConfiguration.current
    val isWideScreen = configuration.screenWidthDp >= 840

    LaunchedEffect(customerId) {
        viewModel.initOpeningBalanceForCustomer(customerId)
    }

    LaunchedEffect(uiState.isOpeningBalanceSaved) {
        if (uiState.isOpeningBalanceSaved) {
            viewModel.resetOpeningBalanceSaved()
            onBackToReceivables()
        }
    }

    val selectedCustomer = uiState.customers.firstOrNull { it.id == uiState.openingCustomerId }
    val customerSummary = uiState.customerSummaries.firstOrNull { it.customerId == uiState.openingCustomerId }

    val debtDate = uiState.openingDebtDateInput
    val dueDate = uiState.openingDueDateInput
    val tenorDays = remember(debtDate, dueDate) {
        try {
            val start = LocalDate.parse(debtDate)
            val end = LocalDate.parse(dueDate)
            ChronoUnit.DAYS.between(start, end).coerceAtLeast(0)
        } catch (e: Exception) {
            30L
        }
    }

    var showDebtDatePicker by remember { mutableStateOf(false) }
    var showDueDatePicker by remember { mutableStateOf(false) }
    var showCustomerPickerDialog by remember { mutableStateOf(false) }

    if (showDebtDatePicker) {
        AppDatePickerDialog(
            initialDate = debtDate,
            title = "Pilih Tanggal Catat",
            subtitle = "Tentukan tanggal pencatatan saldo piutang lama",
            onDismiss = { showDebtDatePicker = false },
            onConfirm = { picked ->
                viewModel.onOpeningDebtDateChanged(picked)
                showDebtDatePicker = false
            }
        )
    }

    if (showDueDatePicker) {
        AppDatePickerDialog(
            initialDate = dueDate,
            title = "Pilih Tanggal Jatuh Tempo",
            subtitle = "Tentukan batas waktu pelunasan saldo piutang",
            onDismiss = { showDueDatePicker = false },
            onConfirm = { picked ->
                viewModel.onOpeningDueDateChanged(picked)
                showDueDatePicker = false
            }
        )
    }

    if (showCustomerPickerDialog) {
        CustomerSelectionDialog(
            customerRepository = customerRepository,
            selectedCustomerId = uiState.openingCustomerId,
            onCustomerSelected = { customer ->
                viewModel.onOpeningCustomerSelected(customer)
                showCustomerPickerDialog = false
            },
            onAddCustomerClick = {
                showCustomerPickerDialog = false
                onAddCustomerClick()
            },
            onDismiss = { showCustomerPickerDialog = false }
        )
    }

    val renderOpeningReceivable: @Composable () -> Unit = {
        OwnerSaldoAwalPiutangRoute(
            uiState = uiState,
            onOpenCustomerPicker = { showCustomerPickerDialog = true },
            onAmountChanged = viewModel::onOpeningAmountChanged,
            onLegacyInvoiceChanged = viewModel::onOpeningLegacyInvoiceChanged,
            onPickDebtDate = { showDebtDatePicker = true },
            onPickDueDate = { showDueDatePicker = true },
            onNotesChanged = viewModel::onOpeningNotesChanged,
            onSubmit = viewModel::submitOpeningBalance,
            onDismissError = viewModel::clearMessage,
            onBack = onBackToReceivables,
            onDashboardClick = onDashboardClick,
            onReceivablesClick = onReceivablesClick
        )
    }

    if (isOwnerPersona(role)) {
        renderOpeningReceivable()
        return
    }

    CashierOwnerScreenHost(
        userName = name,
        role = role,
        activeDestination = CashierDestination.Receivables,
        showPhoneBottomBar = false,
        onBack = onBackToReceivables,
        onLogout = onLogout,
        onDashboardClick = onDashboardClick,
        onReceivablesClick = onReceivablesClick,
        onCustomersClick = onCustomersClick,
    ) {
        renderOpeningReceivable()
    }
}
