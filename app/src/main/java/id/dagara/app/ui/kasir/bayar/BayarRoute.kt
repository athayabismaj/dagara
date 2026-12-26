package id.dagara.app.ui.kasir.bayar

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.dagara.app.data.model.DocumentBusinessProfile
import id.dagara.app.data.repository.ManagerApprovalRepository
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.CheckoutViewModel
import id.dagara.app.ui.common.LocalDocumentProfile
import id.dagara.app.ui.common.LocalReceiptIdentity
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.common.UiText
import id.dagara.app.ui.common.displayStoreName
import id.dagara.app.ui.components.TopFloatingCapsule
import id.dagara.app.ui.kasir.bayar.components.rememberQrisImage
import id.dagara.app.ui.kasir.jual.TapGuard
import id.dagara.app.ui.kasir.keranjang.CheckoutScreenLock
import id.dagara.app.ui.kasir.keranjang.KeranjangSheets
import id.dagara.app.ui.kasir.keranjang.keranjangActions
import id.dagara.app.ui.kasir.shell.KasirMenu
import id.dagara.app.ui.kasir.shell.KasirShell
import id.dagara.app.ui.kasir.shell.KasirTujuan
import id.dagara.app.ui.kasir.shell.LocalKasirNavigator
import id.dagara.app.ui.produk.shared.OnScreenResumed
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull

internal const val SAVING_MESSAGE = "Sedang menyimpan, tunggu sebentar."

@Composable
internal fun BayarRoute(
    userName: String,
    role: String,
    viewModel: CheckoutViewModel,
    managerApprovalRepository: ManagerApprovalRepository,
    onBack: () -> Unit,
    /** Kembali sampai halaman Kasir, tempat "Pembayaran berhasil" tampil. */
    onToKasir: () -> Unit,
    onLogout: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val navigator = LocalKasirNavigator.current
    val identity = LocalReceiptIdentity.current
    val fleetOptions = LocalDocumentProfile.current.effectiveFleetOptions().filter { it != DocumentBusinessProfile.SELF_PICKUP_LABEL }
    val qrisImage by rememberQrisImage(identity.qrisFile)
    var message by remember { mutableStateOf<String?>(null) }
    val taps = remember { TapGuard() }

    OnScreenResumed(viewModel::refreshCashSessionOnResume)
    LaunchedEffect(viewModel) {
        viewModel.errorEvent.filterNotNull().collect { error ->
            // Total yang berubah sudah ditulis di kartunya, lengkap dengan angka lama dan barunya.
            if (viewModel.uiState.value.priceChangeNotice == null) message = (error as UiText.DynamicString).value
            viewModel.clearErrorEvent()
        }
    }
    RefreshTotalEffect(state, viewModel::refreshPaymentPreview)
    LeaveWhenDone(state, onToKasir)

    fun leave(action: () -> Unit) {
        if (viewModel.uiState.value.isLoading) message = SAVING_MESSAGE else action()
    }
    BackHandler { leave(onBack) }

    val actions = remember(viewModel, navigator, fleetOptions, onBack, onToKasir) {
        val openShift = { taps.run { navigator?.invoke(KasirTujuan.KAS_SHIFT) } }
        bayarActions(viewModel, fleetOptions).copy(
            onBack = { leave(onBack) },
            onToKasir = { leave(onToKasir) },
            onPay = { taps.run(viewModel::prepareCheckout) },
            onRecheck = { taps.run { viewModel.recheckOrder(viewModel.uiState.value.activeOrderId) } },
            onOpenShift = openShift,
            cart = keranjangActions(viewModel, onOpenShift = openShift),
        )
    }
    KasirShell(
        userName = userName,
        role = role,
        activeMenu = KasirMenu.KASIR,
        lockKey = "bayar",
        onLogout = onLogout,
        onLockScreen = viewModel::lockScreen,
        canLeave = {
            val isSaving = viewModel.uiState.value.isLoading
            if (isSaving) message = SAVING_MESSAGE
            !isSaving
        },
    ) {
        BayarScreen(
            state = state,
            actions = actions,
            storeName = LocalStoreIdentity.current.displayStoreName().ifBlank { state.storeName },
            fleetOptions = fleetOptions,
            qrisImage = qrisImage,
        )
        TopFloatingCapsule(
            message = message ?: state.quickFeedbackMessage,
            isError = message != null,
            onDismiss = {
                message = null
                viewModel.clearQuickFeedback()
            },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .zIndex(99f),
        )
    }
    KeranjangSheets(state, viewModel, managerApprovalRepository, onOpenCart = onBack)
    CheckoutScreenLock(userName, state, viewModel)
}

/** Total resmi diminta lagi setiap kali isi pesanan atau cara bayarnya berubah. */
@Composable
private fun RefreshTotalEffect(state: CheckoutUiState, onRefresh: () -> Unit) {
    LaunchedEffect(
        state.cartItems,
        state.selectedCustomer?.id,
        state.selectedPaymentMethod,
        state.dpMethod,
        state.mixedPayment.otherMethod,
        state.transactionDiscount,
    ) {
        delay(PREVIEW_DELAY_MILLIS)
        onRefresh()
    }
}

/** Pesanannya sudah selesai, ditahan, atau dipindahkan: kasir kembali ke halaman Kasir. */
@Composable
private fun LeaveWhenDone(state: CheckoutUiState, onToKasir: () -> Unit) {
    var hadItems by remember { mutableStateOf(false) }
    val isEmpty = state.cartItems.isEmpty()
    LaunchedEffect(isEmpty, state.completedSale != null) {
        if (!isEmpty) hadItems = true
        if (state.completedSale != null || (isEmpty && hadItems)) onToKasir()
    }
}

private fun bayarActions(viewModel: CheckoutViewModel, fleetOptions: List<String>) = BayarActions(
    onSelectMethod = viewModel::selectPaymentMethod,
    onAmountChanged = viewModel::onAmountPaidChanged,
    onExactCash = viewModel::useExactCash,
    onPickCustomer = viewModel::openCustomerPicker,
    onDueDateChosen = viewModel::chooseDueDate,
    onDpMethodChosen = viewModel::chooseDpMethod,
    onAccountChosen = viewModel::chooseTransferAccount,
    onReferenceChanged = viewModel::onTransferReferenceChanged,
    onMixedCashChanged = viewModel::onMixedCashChanged,
    onMixedOtherChanged = viewModel::onMixedOtherChanged,
    onMixedMethodChosen = viewModel::chooseMixedOtherMethod,
    onFillMixedRest = viewModel::fillMixedRest,
    onDownloadQris = viewModel::downloadQrisImage,
    delivery = PengirimanActions(
        onToggle = { isOn -> viewModel.toggleDelivery(isOn, fleetOptions) },
        onFleetChosen = viewModel::updateDeliveryFleet,
        onAddressChanged = viewModel::updateDeliveryAddress,
        onPhoneChanged = viewModel::updateDeliveryRecipientPhone,
        onDriverChanged = viewModel::updateDeliveryCourier,
        onPlateChanged = viewModel::updateDeliveryVehiclePlate,
        onFeeChanged = viewModel::updateDeliveryFee,
        onInstructionsChanged = viewModel::updateDeliverySpecialInstructions,
    ),
    onHold = viewModel::openHoldCartDialog,
)

private const val PREVIEW_DELAY_MILLIS = 400L
