package com.tbterminal.app.ui.payables


import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tbterminal.app.data.repository.PurchasingRepository
import com.tbterminal.app.ui.dashboard.owner.OwnerDetailHutangRoute
import com.tbterminal.app.ui.dashboard.owner.ReverseSupplierPaymentDialog

private val SurfaceBg = Color(0xFFF8FAF8)
private val Brand50 = Color(0xFFF2F7F4)
private val Brand100 = Color(0xFFE4EFEA)
private val Brand600 = Color(0xFF256B57)
private val Brand700 = Color(0xFF1E5E4E)
private val Slate100 = Color(0xFFF1F5F9)
private val Slate200 = Color(0xFFE2E8F0)
private val Slate400 = Color(0xFF9CA3AF)
private val Slate500 = Color(0xFF6B7280)
private val Slate600 = Color(0xFF4B5563)
private val Slate700 = Color(0xFF334155)
private val Slate800 = Color(0xFF1F2937)
private val Slate900 = Color(0xFF111827)
private val BorderLight = Color(0xFFF3F4F6)
private val BorderDarker = Color(0xFFE5E7EB)
private val Emerald800 = Color(0xFF065F46)

@Composable
internal fun AdminSupplierDebtDetailScreen(
    name: String,
    role: String,
    supplierId: String,
    purchasingRepository: PurchasingRepository,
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
    viewModel: SupplierDebtDetailViewModel = viewModel(
        factory = SupplierDebtDetailViewModel.factory(purchasingRepository, supplierId)
    )
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    OwnerDetailHutangRoute(
        uiState = uiState,
        onRetry = viewModel::load,
        onPayPayable = viewModel::openPayment,
        onDismissMessage = viewModel::clearMessage,
        onBack = onBack,
        onDashboardClick = onDashboardClick,
        onSupplierDebtsClick = onSupplierDebtsClick,
        onReversePayment = viewModel::openReversePayment,
    )

    uiState.selectedPayable?.let { payable ->
        SupplierPaymentDialog(
            payable = payable,
            uiState = uiState.toSupplierDebtUiState(),
            onAmountChanged = viewModel::onPaymentAmountChanged,
            onMethodChanged = viewModel::onPaymentMethodChanged,
            onReferenceChanged = viewModel::onReferenceChanged,
            onNotesChanged = viewModel::onNotesChanged,
            onDismiss = viewModel::closePayment,
            onSubmit = viewModel::submitPayment
        )
    }

    uiState.reversingPayment?.let { target ->
        ReverseSupplierPaymentDialog(
            payment = target,
            reasonInput = uiState.reverseReasonInput,
            isSubmitting = uiState.isReversingPayment,
            errorMessage = uiState.reverseErrorMessage,
            onReasonChange = viewModel::onReverseReasonChanged,
            onDismiss = viewModel::dismissReversePayment,
            onConfirm = viewModel::submitReversePayment,
        )
    }
}
