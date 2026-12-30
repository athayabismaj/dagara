package id.dagara.app.ui.kasir.keranjang

import androidx.compose.runtime.Composable
import id.dagara.app.data.repository.ManagerApprovalRepository
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.CheckoutViewModel
import id.dagara.app.ui.checkout.DiscountTarget
import id.dagara.app.ui.common.UiText
import id.dagara.app.ui.kasir.kunci.LocalKasirTerkunci
import id.dagara.app.ui.kasir.pelanggan.PilihPelangganSheet
import id.dagara.app.ui.kasir.pelanggan.TambahPelangganSheet
import id.dagara.app.ui.kasir.shell.KasirTujuan
import id.dagara.app.ui.kasir.shell.LocalKasirNavigator

/**
 * Semua pop up pesanan, sama untuk Kasir, Keranjang, dan Pembayaran. Keadaannya ada di ViewModel, jadi tetap terbuka setelah
 * layar diputar. [onOpenCart] membuka keranjang bila kasir ingin mengubah diskon yang sudah tersebar di beberapa barang.
 */
@Composable
internal fun KeranjangSheets(
    state: CheckoutUiState,
    viewModel: CheckoutViewModel,
    managerApprovalRepository: ManagerApprovalRepository,
    onOpenCart: () -> Unit,
) {
    // Pop up berada di jendela sendiri, jadi akan tetap tampil di atas kunci layar.
    if (LocalKasirTerkunci.current) return
    val navigator = LocalKasirNavigator.current
    state.discountSheet?.let { sheet ->
        DiskonSheet(sheet, state, onSave = viewModel::saveDiscountSheet, onDismiss = viewModel::dismissDiscountSheet)
    }
    if (state.isHoldCartDialogOpen) {
        TahanTransaksiSheet(state, onHold = viewModel::holdCurrentCart, onDismiss = viewModel::dismissHoldCartDialog)
    }
    if (state.isHeldCartsSheetOpen) {
        TransaksiDiparkirSheet(
            heldCarts = state.heldCarts,
            uncertainOrderIds = state.uncertainOrderIds,
            checkingOrderId = state.checkingOrderId,
            onResume = viewModel::resumeHeldCart,
            onDelete = viewModel::deleteHeldCart,
            onRecheck = viewModel::recheckOrder,
            onDismiss = viewModel::dismissHeldCartsSheet,
        )
    }
    if (state.isCustomerPickerOpen) {
        PilihPelangganSheet(
            list = state.customerList,
            selectedId = state.selectedCustomer?.id,
            query = state.customerPickerQuery,
            onQueryChanged = viewModel::onCustomerSearchChanged,
            onSelect = { customer -> if (customer != null) viewModel.selectCustomer(customer) else viewModel.clearSelectedCustomer() },
            onAddCustomer = viewModel::openQuickAddCustomer,
            onRetry = viewModel::retryCustomers,
            onLoadMore = viewModel::loadMoreCustomers,
            onDismiss = viewModel::dismissCustomerPicker,
        )
    }
    if (state.isQuickAddCustomerOpen) {
        TambahPelangganSheet(
            initialQuery = state.customerPickerQuery,
            isSaving = state.isQuickCustomerSubmitting,
            error = (state.customerError as? UiText.DynamicString)?.value,
            onSave = viewModel::quickCreateCustomer,
            onDismiss = viewModel::dismissQuickAddCustomer,
        )
    }
    if (state.isSaveQuotationDialogOpen) {
        SimpanPenawaranSheet(
            state = state,
            onNameChanged = viewModel.quotationSaving::onNameChanged,
            onValidDaysChanged = viewModel.quotationSaving::onValidDaysChanged,
            onNotesChanged = viewModel.quotationSaving::onNotesChanged,
            onSave = viewModel.quotationSaving::submit,
            onDismiss = viewModel.quotationSaving::dismiss,
            onOpenList = {
                viewModel.quotationSaving.onListOpened()
                navigator?.invoke(KasirTujuan.PENAWARAN)
            },
        )
    }
    state.pendingReorderConflict?.let { conflict ->
        KeranjangBerisiSheet(
            conflict = conflict,
            onHold = { viewModel.quotations.resolveReorderConflict(holdCurrent = true) },
            onAdd = { viewModel.quotations.resolveReorderConflict(holdCurrent = false) },
            onDismiss = viewModel.quotations::dismissReorderConflict,
        )
    }
    state.loadedOrderNotice?.let { notice ->
        PesananDimuatSheet(
            notice = notice,
            onOpenParked = viewModel.quotations::openParkedFromNotice,
            onDismiss = viewModel.quotations::dismissLoadedOrderNotice,
        )
    }
    if (state.isQuotationRefused) {
        PenawaranDitolakSheet(
            quotationNumber = state.activeQuotationNumber,
            onUseTodayPrices = viewModel.quotations::continueWithoutQuotation,
            onEmptyCart = viewModel.quotations::discardRefusedOrder,
            onDismiss = viewModel.quotations::dismissRefusal,
        )
    }
    state.approvalRequest?.let { request ->
        PersetujuanPemilikDialog(
            request = request,
            repository = managerApprovalRepository,
            onApproved = { grant -> viewModel.approveDiscount(request, grant) },
            onChangeDiscount = { if (!viewModel.changeDiscountInstead(request)) onOpenCart() },
            onDismiss = viewModel::dismissDiscountApproval,
        )
    }
}

/** Aksi Keranjang yang dijalankan ViewModel, sama untuk HP dan panel tablet. */
internal fun keranjangActions(viewModel: CheckoutViewModel, onOpenShift: () -> Unit) = KeranjangActions(
    onPickCustomer = viewModel::openCustomerPicker,
    onStepQuantity = viewModel::stepCartQuantity,
    onTypeQuantity = viewModel::typeCartQuantity,
    onQuantityTyped = viewModel::finishTypingCartQuantity,
    onChangeUnit = viewModel::toggleCartItemUnit,
    onOpenDiscount = { target: DiscountTarget -> viewModel.openDiscountSheet(target) },
    onHold = viewModel::openHoldCartDialog,
    onPay = viewModel::continueToPayment,
    onRecheck = { viewModel.recheckOrder(viewModel.uiState.value.activeOrderId) },
    onOpenShift = onOpenShift,
    onOpenParked = viewModel::openHeldCartsSheet,
    onSaveQuotation = viewModel.quotationSaving::open,
    onClear = { viewModel.replaceCart(emptyList()) },
    onCloseFailure = viewModel::dismissFailure,
    onRetryShift = viewModel::loadCashSession,
    onCloseUnreadable = viewModel::dismissUnreadableOrder,
)
