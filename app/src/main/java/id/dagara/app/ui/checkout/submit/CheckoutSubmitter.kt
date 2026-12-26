package id.dagara.app.ui.checkout.submit

import id.dagara.app.data.local.checkout.LocalCheckoutLookupService
import id.dagara.app.data.local.receipt.ReceiptNumberFormatter
import id.dagara.app.data.local.receipt.TerminalReceiptSequenceManager
import id.dagara.app.data.local.receipt.TerminalSyncResult
import id.dagara.app.data.model.CheckoutPreview
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.remote.UserFacingErrorMapper
import id.dagara.app.data.repository.CheckoutRepository
import id.dagara.app.data.repository.PosCatalogRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.sync.runSuspendCatching
import id.dagara.app.ui.checkout.CheckoutPreviewDecision
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.CheckoutUncertainOrders
import id.dagara.app.ui.checkout.OnlineCheckoutItemsResult
import id.dagara.app.ui.checkout.OnlineCustomerCheck
import id.dagara.app.ui.checkout.PaymentMethod
import id.dagara.app.ui.checkout.buildPreviewCommand
import id.dagara.app.ui.checkout.canStartCheckout
import id.dagara.app.ui.checkout.checkOnlineCustomer
import id.dagara.app.ui.checkout.detectPriceChangeBeforeSubmit
import id.dagara.app.ui.checkout.hasManualDiscount
import id.dagara.app.ui.checkout.nextStep
import id.dagara.app.ui.checkout.resolveOnlineCheckoutItems
import id.dagara.app.ui.checkout.toCheckoutUiText
import id.dagara.app.ui.checkout.validApproval
import id.dagara.app.ui.checkout.withAuthoritativePreview
import id.dagara.app.ui.common.UiText
import java.math.BigDecimal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val DISCOUNT_NEEDS_SERVER_MESSAGE = "Diskon memerlukan koneksi ke server dan tidak tersedia saat offline."

/** Tombol bayar: menghitung total resmi, meminta persetujuan bila perlu, lalu mengirim atau menyimpan di HP. */
internal class CheckoutSubmitter(
    private val uiState: MutableStateFlow<CheckoutUiState>,
    private val scope: CoroutineScope,
    private val checkoutRepository: CheckoutRepository,
    private val uncertainOrders: CheckoutUncertainOrders,
    private val online: OnlineCheckoutSubmitter,
    private val offline: OfflineCheckoutSubmitter,
    private val connection: CheckoutConnection,
    private val receipts: TerminalReceiptSequenceManager?,
    private val localLookup: LocalCheckoutLookupService?,
    private val posCatalog: PosCatalogRepository?,
    private val clockMillis: () -> Long,
    /** Pesanan yang belum pasti dari sebelum aplikasi ditutup harus termuat dulu. */
    private val awaitRestored: suspend () -> Unit,
    private val requestApproval: suspend (CheckoutPreview) -> Unit,
) {
    fun pay(paymentMethod: PaymentMethod, amountPaid: BigDecimal) {
        val initialState = uiState.value
        if (initialState.hasAmbiguousCheckout) return recheck(initialState.activeOrderId)
        if (initialState.cartItems.isEmpty()) return setError("Keranjang masih kosong.")
        if (initialState.checkingOrderId != null) {
            return setError("Tunggu pemeriksaan transaksi diparkir selesai, lalu bayar lagi.")
        }
        if (!initialState.canStartCheckout()) return
        if (!initialState.hasActiveCashSession) {
            return setError("Buka sesi kasir untuk akun ini terlebih dahulu sebelum bertransaksi.")
        }
        // Ditandai sebelum dijalankan, jadi dua ketukan beruntun tidak bisa memulai dua kiriman.
        uiState.update { it.copy(isLoading = true, isPreviewLoading = true, errorEvent = null) }
        scope.launch {
            awaitRestored()
            val uncertain = uncertainOrders[uiState.value.activeOrderId]
            if (uncertain != null) {
                uiState.update { it.copy(isPreviewLoading = false) }
                online.recheck(uncertain)
            } else if (connection.isOffline()) {
                saveOffline()
            } else {
                payOnline(paymentMethod, amountPaid)
            }
        }
    }

    private suspend fun payOnline(paymentMethod: PaymentMethod, amountPaid: BigDecimal) {
        terminalProblem(isOffline = false)?.let { return fail(UiText.DynamicString(it)) }
        if (!adoptSyncedCustomer()) return
        val items = when (val resolution = resolveOnlineCheckoutItems(uiState.value.cartItems)) {
            is OnlineCheckoutItemsResult.Success -> resolution.items
            is OnlineCheckoutItemsResult.Error -> return refuse(UiText.DynamicString(resolution.message))
        }
        val shownTotal = uiState.value.finalTotal
        when (val result = checkoutRepository.previewCheckout(uiState.value.buildPreviewCommand(items, paymentMethod))) {
            is RepositoryResult.Success -> submitPreviewed(paymentMethod, amountPaid, shownTotal, result.data)
            is RepositoryResult.Error ->
                if (ServerUnavailabilityClassifier.isServerUnavailable(result)) {
                    saveOfflineInstead(result.toCheckoutUiText())
                } else {
                    refuse(result.toCheckoutUiText())
                }
            is RepositoryResult.Exception ->
                if (ServerUnavailabilityClassifier.isServerUnavailable(result)) {
                    saveOfflineInstead(UiText.DynamicString("Preview checkout gagal karena koneksi bermasalah. Coba lagi."))
                } else {
                    refuse(UiText.DynamicString(UserFacingErrorMapper.message()))
                }
        }
    }

    private suspend fun submitPreviewed(method: PaymentMethod, amountPaid: BigDecimal, shownTotal: BigDecimal, fresh: CheckoutPreview) {
        uiState.update { it.withAuthoritativePreview(fresh) }
        detectPriceChangeBeforeSubmit(shownTotal, fresh)?.let { change ->
            online.forgetAttempt()
            uiState.update { it.copy(isLoading = false, isPreviewLoading = false, priceChangeNotice = change) }
            return
        }
        val needsApproval = fresh.nextStep() == CheckoutPreviewDecision.MANAGER_APPROVAL
        val approval = if (needsApproval) uiState.value.validApproval(clockMillis()) else null
        if (needsApproval && approval == null) {
            uiState.update { it.copy(isLoading = false, isPreviewLoading = false) }
            requestApproval(fresh)
        } else {
            online.submit(method, fallbackAmount = amountPaid, preview = fresh, approval = approval)
        }
    }

    /** Server tidak terjangkau sebelum ada yang terkirim. Pesanan yang belum pasti tidak pernah dijual lagi secara offline. */
    private suspend fun saveOfflineInstead(serverProblem: UiText) {
        connection.markServerUnreachable()
        if (uiState.value.activeOrderId in uncertainOrders) return fail(serverProblem)
        saveOffline()
    }

    private suspend fun saveOffline() {
        terminalProblem(isOffline = true)?.let { return fail(UiText.DynamicString(it)) }
        if (uiState.value.hasManualDiscount()) return fail(UiText.DynamicString(DISCOUNT_NEEDS_SERVER_MESSAGE))
        uiState.update { it.copy(isPreviewLoading = false) }
        offline.submit()?.let { reason -> fail(UiText.DynamicString(reason)) }
    }

    /** Tidak pernah mengirim isi keranjang yang sekarang; hanya memastikan kiriman yang dibekukan. */
    fun recheck(orderId: String) {
        val state = uiState.value
        if (orderId !in state.uncertainOrderIds || state.checkingOrderId == orderId) return
        if (!state.canStartCheckout()) return setError("Tunggu sebentar, kiriman lain masih diproses.")
        uiState.update { it.copy(checkingOrderId = orderId, isLoading = orderId == it.activeOrderId, errorEvent = null) }
        scope.launch {
            awaitRestored()
            uncertainOrders[orderId]?.let { online.recheck(it) }
            uiState.update { it.copy(checkingOrderId = null) }
        }
    }

    /** Total resmi saat halaman bayar dibuka atau pesanan berubah. Hanya tampilan; tidak pernah mengirim penjualan. */
    fun refreshPreview() {
        val state = uiState.value
        if (state.cartItems.isEmpty() || !state.canStartCheckout() || state.activeOrderId in uncertainOrders) return
        scope.launch {
            if (connection.isOffline()) return@launch
            if (checkOnlineCustomer(state.selectedCustomer, localLookup) is OnlineCustomerCheck.PendingSync) return@launch
            val result = preview(state)
            if (result is RepositoryResult.Success) {
                uiState.update { if (it.isStillPreviewedBy(state) && it.canStartCheckout()) it.withAuthoritativePreview(result.data) else it }
            }
        }
    }

    /** Jawaban untuk cara bayar atau isi yang lama tidak boleh menimpa total yang sekarang. */
    private fun CheckoutUiState.isStillPreviewedBy(asked: CheckoutUiState): Boolean = cartItems == asked.cartItems &&
        buildPreviewCommand(emptyList(), selectedPaymentMethod) == asked.buildPreviewCommand(emptyList(), asked.selectedPaymentMethod)

    suspend fun preview(state: CheckoutUiState): RepositoryResult<CheckoutPreview> =
        when (val items = resolveOnlineCheckoutItems(state.cartItems)) {
            is OnlineCheckoutItemsResult.Success ->
                checkoutRepository.previewCheckout(state.buildPreviewCommand(items.items, state.selectedPaymentMethod))
            is OnlineCheckoutItemsResult.Error -> RepositoryResult.Error("ITEMS_UNRESOLVED", items.message)
        }

    /** Kasir menyetujui total baru setelah PRICE_CHANGED: tarik katalog terbaru lalu preview ulang. */
    fun acknowledgePriceChange() {
        uiState.update { it.copy(priceChangeNotice = null, checkoutPreview = null) }
        scope.launch {
            posCatalog?.let { source -> runSuspendCatching { source.refresh() } }
            refreshPreview()
        }
    }

    /** Tukar pelanggan offline ke id server; `false` (dengan pesan) bila belum tersinkron. */
    suspend fun adoptSyncedCustomer(): Boolean = when (val check = checkOnlineCustomer(uiState.value.selectedCustomer, localLookup)) {
        is OnlineCustomerCheck.Ready -> {
            uiState.update { it.copy(selectedCustomer = check.customer) }
            true
        }
        is OnlineCustomerCheck.PendingSync -> {
            fail(UiText.DynamicString(check.message))
            false
        }
    }

    private suspend fun terminalProblem(isOffline: Boolean): String? {
        val manager = receipts ?: return null
        if (manager.hasTerminalCode()) return null
        if (isOffline) return TerminalReceiptSequenceManager.TERMINAL_NOT_REGISTERED_MESSAGE
        return when (val synced = manager.syncFromServer()) {
            is TerminalSyncResult.Synced -> null
            is TerminalSyncResult.Unregistered -> TerminalReceiptSequenceManager.TERMINAL_NOT_REGISTERED_MESSAGE
            is TerminalSyncResult.Inactive -> synced.message
            is TerminalSyncResult.Failed -> TerminalReceiptSequenceManager.TERMINAL_NOT_REGISTERED_MESSAGE.takeIf { !manager.hasTerminalCode() }
        }
    }

    private suspend fun TerminalReceiptSequenceManager.hasTerminalCode(): Boolean =
        ReceiptNumberFormatter.isValidTerminalCode(getCachedTerminalConfig().terminalCode)

    private fun refuse(reason: UiText) {
        online.forgetAttempt()
        fail(reason)
    }

    private fun fail(reason: UiText) = uiState.update { it.copy(isLoading = false, isPreviewLoading = false, errorEvent = reason) }

    private fun setError(message: String) = uiState.update { it.copy(errorEvent = UiText.DynamicString(message)) }
}
