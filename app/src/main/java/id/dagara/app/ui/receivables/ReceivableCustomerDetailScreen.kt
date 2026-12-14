package id.dagara.app.ui.receivables

import id.dagara.app.ui.components.TbPagination

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.R
import id.dagara.app.data.model.Receivable
import id.dagara.app.data.model.ReceivablePaymentHistory
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.data.repository.ReceivableRepository
import id.dagara.app.ui.components.SkeletonBox
import id.dagara.app.ui.dashboard.cashier.CashierDestination
import id.dagara.app.ui.dashboard.cashier.CashierOwnerScreenHost
import id.dagara.app.ui.dashboard.isOwnerPersona
import id.dagara.app.ui.dashboard.owner.OwnerDetailPiutangRoute
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale

// Palette matching HTML mockup & TB Terminal brand design
private val SurfaceBg = Color(0xFFF8FAFC)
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

private val BrandGreen = Color(0xFF10533C)
private val BrandDark = Color(0xFF0C3E2D)
private val BrandLight = Color(0xFFE8F3EF)
private val BrandAccent = Color(0xFF059669)

private val Amber50 = Color(0xFFFFFBEB)
private val Amber200 = Color(0xFFFDE68A)
private val Amber500 = Color(0xFFF59E0B)
private val Amber700 = Color(0xFFB45309)

private val Emerald50 = Color(0xFFECFDF5)
private val Emerald200 = Color(0xFFA7F3D0)
private val Emerald500 = Color(0xFF10B981)
private val Emerald700 = Color(0xFF047857)
private val Emerald800 = Color(0xFF065F46)

private val Blue50 = Color(0xFFEFF6FF)
private val Blue100 = Color(0xFFDBEAFE)
private val Blue900 = Color(0xFF1E3A8A)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AdminReceivableCustomerDetailScreen(
    name: String,
    role: String,
    customerId: String,
    receivableRepository: ReceivableRepository,
    customerRepository: CustomerRepository? = null,
    onDashboardClick: () -> Unit,
    onProductsClick: () -> Unit,
    onStockOpnameClick: () -> Unit,
    onIncomingGoodsClick: () -> Unit,
    onSupplierDebtsClick: () -> Unit,
    onReceivablesClick: () -> Unit,
    onCustomersClick: () -> Unit,
    onReportsClick: () -> Unit,
    onOperationalAuditClick: () -> Unit,
    onBack: () -> Unit,
    onLogout: () -> Unit,
    viewModel: ReceivableCustomerDetailViewModel = viewModel(
        factory = ReceivableCustomerDetailViewModel.factory(
            receivableRepository,
            customerId,
            customerRepository
        )
    )
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showPaymentHistory by remember { mutableStateOf(false) }
    var showQuickBillSheet by remember { mutableStateOf(false) }

    if (uiState.isPayAllOpen) {
        val unpaidReceivables = uiState.receivables.filter { it.remainingAmount > BigDecimal.ZERO }
        ReceivableDedicatedPaymentScreen(
            customerName = uiState.customerName,
            unpaidReceivables = unpaidReceivables,
            selectedInvoiceIds = uiState.selectedPayAllInvoiceIds,
            paymentAmountInput = uiState.paymentAmountInput,
            paymentMethod = uiState.paymentMethod,
            referenceInput = uiState.referenceInput,
            notesInput = uiState.notesInput,
            isSubmittingPayment = uiState.isSubmittingPayment,
            errorMessage = uiState.paymentErrorMessage,
            onToggleInvoice = viewModel::togglePayAllInvoice,
            onSelectAllInvoices = viewModel::selectAllPayAllInvoices,
            onAmountChanged = viewModel::onPaymentAmountChanged,
            onMethodChanged = viewModel::onPaymentMethodChanged,
            onReferenceChanged = viewModel::onReferenceChanged,
            onNotesChanged = viewModel::onNotesChanged,
            onBack = viewModel::closePayment,
            onSubmit = viewModel::submitPayment
        )
        return
    }

    val renderDetail: @Composable () -> Unit = {
        OwnerDetailPiutangRoute(
            uiState = uiState,
            onRetry = viewModel::load,
            onPayAllClick = viewModel::openPayAll,
            onPayReceivable = viewModel::openPayment,
            onQuickBillClick = { showQuickBillSheet = true },
            onDismissMessage = viewModel::clearMessage,
            onBack = onBack,
            onDashboardClick = onDashboardClick,
            onReceivablesClick = onReceivablesClick
        )
        if (showQuickBillSheet) {
            QuickBillCustomerBottomSheet(
                customerId = customerId,
                customerName = uiState.customerName,
                customerPhone = uiState.customerPhone,
                receivables = uiState.receivables,
                onDismiss = { showQuickBillSheet = false }
            )
        }
    }

    if (isOwnerPersona(role)) {
        renderDetail()
        return
    }

    CashierOwnerScreenHost(
        userName = name,
        role = role,
        activeDestination = CashierDestination.Receivables,
        showPhoneBottomBar = false,
        onBack = onBack,
        onLogout = onLogout,
        onDashboardClick = onDashboardClick,
        onReceivablesClick = onReceivablesClick,
        onCustomersClick = onCustomersClick,
    ) {
        renderDetail()
    }
}
