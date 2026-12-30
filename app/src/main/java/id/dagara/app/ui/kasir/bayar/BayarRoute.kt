package id.dagara.app.ui.kasir.bayar

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.dagara.app.data.model.DocumentBusinessProfile
import id.dagara.app.data.repository.ManagerApprovalRepository
import id.dagara.app.ui.checkout.CheckoutNotices
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.components.notifications.LocalNotifCenter
import id.dagara.app.ui.components.notifications.NotifOnce
import id.dagara.app.ui.checkout.CheckoutViewModel
import id.dagara.app.ui.common.LocalDocumentProfile
import id.dagara.app.ui.common.LocalReceiptIdentity
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.common.displayStoreName
import id.dagara.app.ui.kasir.bayar.components.rememberQrisImage
import id.dagara.app.ui.kasir.jual.TapGuard
import id.dagara.app.ui.kasir.keranjang.KeranjangSheets
import id.dagara.app.ui.kasir.keranjang.keranjangActions
import id.dagara.app.ui.kasir.shell.KasirMenu
import id.dagara.app.ui.kasir.shell.KasirShell
import id.dagara.app.ui.kasir.shell.KasirTujuan
import id.dagara.app.ui.kasir.shell.LocalKasirNavigator
import id.dagara.app.ui.produk.shared.OnScreenResumed
import kotlinx.coroutines.delay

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
    val notifCenter = LocalNotifCenter.current
    val taps = remember { TapGuard() }

    OnScreenResumed(viewModel::refreshCashSessionOnResume)
    NotifOnce(state.notice, viewModel::clearNotice) { it }
    RefreshTotalEffect(state, viewModel::refreshPaymentPreview)
    LeaveWhenDone(state, onToKasir)

    fun leave(action: () -> Unit) {
        if (viewModel.uiState.value.isLoading) notifCenter?.show(CheckoutNotices.SAVING) else action()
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
        onLogout = onLogout,
        canLeave = {
            val isSaving = viewModel.uiState.value.isLoading
            if (isSaving) notifCenter?.show(CheckoutNotices.SAVING)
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
    }
    KeranjangSheets(state, viewModel, managerApprovalRepository, onOpenCart = onBack)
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
