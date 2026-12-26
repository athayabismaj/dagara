package id.dagara.app.ui.kasir.keranjang

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import id.dagara.app.data.model.receiptNumber
import id.dagara.app.data.repository.ManagerApprovalRepository
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.CheckoutViewModel
import id.dagara.app.ui.checkout.DiscountTarget
import id.dagara.app.ui.checkout.PendingReorderConflict
import id.dagara.app.ui.checkout.components.PriceChangedDialog
import id.dagara.app.ui.common.UiText
import id.dagara.app.ui.checkout.components.QuickPinLockOverlay
import id.dagara.app.ui.kasir.pelanggan.PilihPelangganSheet
import id.dagara.app.ui.kasir.pelanggan.TambahPelangganSheet
import id.dagara.app.ui.kasir.shared.KasirFieldNote
import id.dagara.app.ui.kasir.shared.KasirOutlineButton
import id.dagara.app.ui.kasir.shared.KasirSheet
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.rememberDagaraColors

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
    if (state.isScreenLocked) return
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
            customers = state.customers,
            selectedId = state.selectedCustomer?.id,
            query = state.customerPickerQuery,
            isLoading = state.isCustomerLoading,
            error = (state.customerError as? UiText.DynamicString)?.value,
            onQueryChanged = viewModel::onCustomerSearchChanged,
            onSelect = { customer -> if (customer != null) viewModel.selectCustomer(customer) else viewModel.clearSelectedCustomer() },
            onAddCustomer = viewModel::openQuickAddCustomer,
            onRetry = viewModel::loadCustomers,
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
            onNameChanged = viewModel::onQuotationNameChanged,
            onValidDaysChanged = viewModel::onQuotationValidDaysChanged,
            onNotesChanged = viewModel::onQuotationNotesChanged,
            onSave = viewModel::submitQuotation,
            onDismiss = viewModel::dismissSaveQuotationDialog,
        )
    }
    state.pendingReorderConflict?.let { conflict ->
        KeranjangBerisiSheet(
            conflict = conflict,
            onReplace = { viewModel.resolveReorderConflict(replaceExisting = true) },
            onAdd = { viewModel.resolveReorderConflict(replaceExisting = false) },
            onDismiss = viewModel::dismissReorderConflict,
        )
    }
    state.priceChangeNotice?.let { notice ->
        PriceChangedDialog(notice = notice, onConfirm = viewModel::acknowledgePriceChange, onDismiss = viewModel::dismissPriceChange)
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

/** Nota atau penawaran disalin saat keranjang masih berisi. */
@Composable
internal fun KeranjangBerisiSheet(
    conflict: PendingReorderConflict,
    onReplace: () -> Unit,
    onAdd: () -> Unit,
    onDismiss: () -> Unit,
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    KasirSheet(
        title = "Keranjang sudah berisi barang",
        testTag = "salin-nota",
        onDismiss = onDismiss,
        colors = colors,
        footer = {
            KasirOutlineButton("Tambahkan", onAdd, "salin-nota-tambah", colors, Modifier.weight(1f))
            PrimarySheetButton("Ganti keranjang", enabled = true, colors, onReplace, "salin-nota-ganti", modifier = Modifier.weight(1f))
        },
    ) {
        val source = conflict.quotationNumber?.let { "penawaran $it" } ?: "nota ${conflict.receiptNumber}"
        KasirFieldNote(
            "${conflict.plan.items.size} barang dari $source siap dimuat. Ganti keranjang menghapus isi yang sekarang; Tambahkan menggabungkannya.",
            "salin-nota-keterangan",
            colors,
        )
        if (conflict.plan.adjustedItems.isNotEmpty() || conflict.plan.skippedItems.isNotEmpty()) {
            KasirFieldNote(conflict.plan.buildFeedbackMessage(), "salin-nota-penyesuaian", colors)
        }
    }
}

/** Papan PIN di atas layar yang dikunci kasir. */
@Composable
internal fun CheckoutScreenLock(userName: String, state: CheckoutUiState, viewModel: CheckoutViewModel) {
    if (!state.isScreenLocked) return
    Box(modifier = Modifier.fillMaxSize()) {
        QuickPinLockOverlay(
            cashierName = userName,
            pinInput = state.lockPinInput,
            errorMessage = state.lockPinError,
            onPinChange = viewModel::updateLockPinInput,
            onUnlock = { viewModel.unlockScreen() },
            isLoading = state.isUnlockingScreen,
            isLockedOut = state.lockScreenRemainingSeconds > 0L,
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
    onSaveQuotation = viewModel::openSaveQuotationDialog,
    onClear = { viewModel.replaceCart(emptyList()) },
)
