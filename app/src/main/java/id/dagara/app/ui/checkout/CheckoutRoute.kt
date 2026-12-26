package id.dagara.app.ui.checkout

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.dagara.app.data.repository.ManagerApprovalRepository
import id.dagara.app.ui.checkout.components.CheckoutPaymentPreviewEffect
import id.dagara.app.ui.checkout.components.QrisPaymentDialog
import id.dagara.app.ui.common.LocalReceiptIdentity
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.common.UiText
import id.dagara.app.ui.common.displayStoreName
import id.dagara.app.ui.components.TopFloatingCapsule
import id.dagara.app.ui.kasir.keranjang.CheckoutScreenLock
import id.dagara.app.ui.kasir.keranjang.KeranjangSheets
import kotlinx.coroutines.flow.filterNotNull

@Composable
private fun RefreshCashSessionOnResume(
    onResume: () -> Unit,
) {
    val currentOnResume by rememberUpdatedState(onResume)
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                currentOnResume()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CheckoutQrisDialog(uiState: CheckoutUiState, viewModel: CheckoutViewModel) {
    if (!uiState.isQrisDialogOpen) return
    QrisPaymentDialog(
        amount = uiState.finalTotal,
        storeName = LocalStoreIdentity.current.displayStoreName().ifBlank { uiState.storeName },
        imageFile = LocalReceiptIdentity.current.qrisFile,
        isDownloading = uiState.isQrisImageDownloading,
        onDownload = viewModel::downloadQrisImage,
        onConfirmPayment = viewModel::confirmQrisPayment,
        onDismissRequest = viewModel::dismissQrisDialog,
    )
}

@Composable
internal fun CashierPaymentRoute(
    name: String,
    role: String,
    viewModel: CheckoutViewModel,
    managerApprovalRepository: ManagerApprovalRepository,
    onBackToCart: () -> Unit,
    onLogout: () -> Unit = {},
    onNavigateToReceipt: (String) -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    RefreshCashSessionOnResume { viewModel.refreshCashSessionOnResume() }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(viewModel.errorEvent) {
        viewModel.errorEvent
            .filterNotNull()
            .collect { error ->
                feedbackMessage = error.message()
                viewModel.clearErrorEvent()
            }
    }

    LaunchedEffect(uiState.completedSale) {
        val receiptId = uiState.completedSale?.receiptId ?: return@LaunchedEffect
        viewModel.startNewSale()
        onNavigateToReceipt(receiptId)
    }
    LaunchedEffect(viewModel.checkoutEvents) {
        viewModel.checkoutEvents.collect { event ->
            when (event) {
                CheckoutEvent.OpenPayment -> Unit
            }
        }
    }

    CheckoutPaymentPreviewEffect(state = uiState, onRefreshPreview = viewModel::refreshPaymentPreview)

    Box(modifier = Modifier.fillMaxSize()) {
        CashierPaymentScreen(
            name = name,
            role = role,
            state = uiState,
            onOpenCustomerPicker = viewModel::openCustomerPicker,
            onOpenNotaDiscount = { viewModel.openDiscountSheet(DiscountTarget.Nota) },
            onSelectPayment = viewModel::selectPaymentMethod,
            onAmountPaidChanged = viewModel::onAmountPaidChanged,
            onToggleSplitPayment = viewModel::toggleSplitPayment,
            onSplitDpModeChanged = viewModel::setSplitDpMode,
            onAddSplitLine = viewModel::addSplitPaymentLine,
            onRemoveSplitLine = viewModel::removeSplitPaymentLine,
            onSplitLineMethodChanged = viewModel::updateSplitPaymentLineMethod,
            onSplitLineAmountChanged = viewModel::updateSplitPaymentLineAmount,
            onSplitLineReferenceChanged = viewModel::updateSplitPaymentLineReference,
            onCheckout = {
                viewModel.prepareCheckout(uiState.selectedPaymentMethod, uiState.finalTotal)
            },
            onBackToCart = onBackToCart,
            onToggleDelivery = viewModel::toggleDelivery,
            onDeliveryFeeChanged = viewModel::updateDeliveryFee,
            onDeliveryAddressChanged = viewModel::updateDeliveryAddress,
            onDeliveryCourierChanged = viewModel::updateDeliveryCourier,
            onDeliveryFleetChanged = viewModel::updateDeliveryFleet,
            onDeliveryRecipientPhoneChanged = viewModel::updateDeliveryRecipientPhone,
            onDeliveryVehiclePlateChanged = viewModel::updateDeliveryVehiclePlate,
            onDeliverySpecialInstructionsChanged = viewModel::updateDeliverySpecialInstructions,
            onLogout = onLogout,
            onOpenQrisDialog = viewModel::openQrisDialog,
            onLockScreen = viewModel::lockScreen
        )

        TopFloatingCapsule(
            message = feedbackMessage ?: uiState.quickFeedbackMessage,
            isError = feedbackMessage != null,
            onDismiss = {
                feedbackMessage = null
                viewModel.clearQuickFeedback()
            },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .zIndex(99f),
        )
    }

    CheckoutQrisDialog(uiState, viewModel)
    KeranjangSheets(uiState, viewModel, managerApprovalRepository, onOpenCart = onBackToCart)
    CheckoutScreenLock(name, uiState, viewModel)
}

private fun UiText.message(): String {
    return when (this) {
        is UiText.DynamicString -> value
    }
}
