package id.dagara.app.ui.checkout.controller

import id.dagara.app.data.model.CheckoutDiscount
import id.dagara.app.data.model.CheckoutPreview
import id.dagara.app.data.model.ManagerApprovalGrant
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.checkout.CheckoutNotices
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.discountRefusalShort
import id.dagara.app.ui.components.notifications.Notif
import id.dagara.app.ui.checkout.DiscountApproval
import id.dagara.app.ui.checkout.DiscountApprovalRequest
import id.dagara.app.ui.checkout.DiscountChange
import id.dagara.app.ui.checkout.DiscountSheet
import id.dagara.app.ui.checkout.DiscountTarget
import id.dagara.app.ui.checkout.OfflineCheckoutPayloadPlanner
import id.dagara.app.ui.checkout.approvalExpiry
import id.dagara.app.ui.checkout.discountBase
import id.dagara.app.ui.checkout.discountFingerprint
import id.dagara.app.ui.checkout.discountOf
import id.dagara.app.ui.checkout.hasManualDiscount
import id.dagara.app.ui.checkout.label
import id.dagara.app.ui.checkout.manualDiscountAmount
import id.dagara.app.ui.checkout.needsApproval
import id.dagara.app.ui.checkout.productKindCount
import id.dagara.app.ui.checkout.toCheckoutUiText
import id.dagara.app.ui.checkout.validateCheckoutDiscount
import id.dagara.app.ui.checkout.withDiscountChange
import id.dagara.app.ui.common.UiText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Memasang diskon, dan meminta izin pemilik bila server menganggapnya melewati batas kasir. */
internal class DiscountApprovalController(
    private val uiState: MutableStateFlow<CheckoutUiState>,
    private val scope: CoroutineScope,
    private val preview: suspend (CheckoutUiState) -> RepositoryResult<CheckoutPreview>,
    /** `false` bila pelanggan offline belum bisa dikirim. */
    private val adoptSyncedCustomer: suspend (onRefused: (UiText) -> Unit, onUnreachable: suspend () -> Unit) -> Boolean,
    private val clockMillis: () -> Long,
    private val allowChange: () -> Boolean,
    private val openPayment: () -> Unit,
    private val setItemNote: (cartItemId: String, note: String?) -> Unit,
    private val notify: (Notif) -> Unit,
) {
    private var requestJob: Job? = null

    /** [initial] berisi diskon yang tadi ditolak pemilik, supaya kasir tinggal mengubahnya. */
    fun openSheet(target: DiscountTarget, initial: CheckoutDiscount? = uiState.value.discountOf(target)) {
        if (allowChange()) uiState.update { it.copy(discountSheet = DiscountSheet(target, initial)) }
    }

    fun closeSheet() {
        requestJob?.cancel()
        uiState.update { it.copy(discountSheet = null) }
    }

    /** Catatan langsung tersimpan; diskonnya menunggu pemilik bila melewati batas. */
    fun saveSheet(discount: CheckoutDiscount?, note: String?) {
        val state = uiState.value
        val target = state.discountSheet?.target ?: return
        if (state.isApprovalLoading || !allowChange()) return
        if (target is DiscountTarget.Item) setItemNote(target.cartItemId, note)
        val current = state.discountOf(target)
        val isSame = if (current == null) discount == null else current.type == discount?.type && current.value.compareTo(discount.value) == 0
        if (isSame && (discount == null || !state.needsApproval(clockMillis()))) return closeSheet()
        apply(DiscountChange(target, discount))
    }

    /** Pemilik menolak atau tidak ada: kembali ke isian diskonnya. `false` bila yang ditolak seluruh nota. */
    fun changeDiscountInstead(request: DiscountApprovalRequest): Boolean {
        dismiss()
        val change = request.change ?: return false
        openSheet(change.target, change.discount)
        return true
    }

    fun apply(change: DiscountChange) {
        val state = uiState.value
        if (change.discount != null && state.isOfflineMode) return fail(OfflineCheckoutPayloadPlanner.MANUAL_DISCOUNT_OFFLINE_MESSAGE, "Diskon perlu internet")
        validateCheckoutDiscount(state.discountBase(change.target).toBigDecimal(), change.discount)?.let { return fail(it, it.removeSuffix(".")) }
        if (!allowChange()) return
        val changed = state.withDiscountChange(change)
        if (change.discount != null && changed.needsApproval(clockMillis())) {
            request(change, opensPayment = false)
        } else {
            uiState.update { it.withDiscountChange(change).copy(discountSheet = null) }
        }
    }

    /** Lanjut ke Pembayaran. Diskon yang butuh izin dimintakan dulu, supaya kasir tidak baru tahu saat menerima uang. */
    fun continueToPayment() {
        val state = uiState.value
        if (state.hasAmbiguousCheckout) return openPayment()
        if (state.isOfflineMode && state.hasManualDiscount()) return fail(OfflineCheckoutPayloadPlanner.MANUAL_DISCOUNT_OFFLINE_MESSAGE, "Diskon perlu internet")
        if (state.needsApproval(clockMillis())) request(change = null, opensPayment = true) else openPayment()
    }

    /** Pratinjau saat membayar ternyata butuh izin. */
    fun requestFor(preview: CheckoutPreview) = uiState.update { it.copy(approvalRequest = it.requestFor(preview, null, opensPayment = false)) }

    fun approve(request: DiscountApprovalRequest, grant: ManagerApprovalGrant) {
        dismiss()
        if (!allowChange()) return
        var isApproved = false
        uiState.update { state ->
            val approved = request.change?.let(state::withDiscountChange) ?: state
            isApproved = approved.discountFingerprint == request.fingerprint && grant.resourceId == request.attemptId
            if (!isApproved) return@update state
            approved.copy(
                discountApproval = DiscountApproval(
                    attemptId = request.attemptId,
                    approvalId = grant.approvalId,
                    fingerprint = request.fingerprint,
                    expiresAtMillis = approvalExpiry(grant, request.attemptExpiresAt, clockMillis()),
                ),
            )
        }
        when {
            !isApproved -> fail(CART_CHANGED_MESSAGE, "Keranjang berubah. Minta lagi")
            request.opensPayment -> openPayment()
        }
    }

    fun dismiss() = uiState.update { it.copy(approvalRequest = null) }

    private fun request(change: DiscountChange?, opensPayment: Boolean) {
        if (uiState.value.isApprovalLoading) return
        uiState.update { it.copy(isApprovalLoading = true) }
        requestJob = scope.launch {
            try {
                if (adoptSyncedCustomer({ report(it, "Pelanggan baru belum terkirim") }) { fail(NEEDS_INTERNET_MESSAGE, "Persetujuan butuh internet") }) askServer(change, opensPayment)
            } finally {
                uiState.update { it.copy(isApprovalLoading = false) }
            }
        }
    }

    private suspend fun askServer(change: DiscountChange?, opensPayment: Boolean) {
        val asked = uiState.value.changedBy(change)
        val answer = preview(asked)
        currentCoroutineContext().ensureActive()
        if (uiState.value.changedBy(change).discountFingerprint != asked.discountFingerprint) return fail(CART_CHANGED_MESSAGE, "Keranjang berubah. Minta lagi")
        when (answer) {
            is RepositoryResult.Success -> when {
                answer.data.approvalRequired ->
                    uiState.update { it.copy(approvalRequest = asked.requestFor(answer.data, change, opensPayment), discountSheet = null) }
                opensPayment -> openPayment()
                else -> uiState.update { it.changedBy(change).copy(discountSheet = null) }
            }
            is RepositoryResult.Error ->
                if (ServerUnavailabilityClassifier.isServerUnavailable(answer)) {
                    fail(NEEDS_INTERNET_MESSAGE, "Persetujuan butuh internet")
                } else {
                    report(answer.toCheckoutUiText(), discountRefusalShort(answer.code))
                }
            is RepositoryResult.Exception -> fail(NEEDS_INTERNET_MESSAGE, "Persetujuan butuh internet")
        }
    }

    private fun CheckoutUiState.changedBy(change: DiscountChange?) = change?.let(::withDiscountChange) ?: this

    private fun CheckoutUiState.requestFor(preview: CheckoutPreview, change: DiscountChange?, opensPayment: Boolean): DiscountApprovalRequest {
        val item = (change?.target as? DiscountTarget.Item)?.let { target -> cartItems.firstOrNull { it.cartItemId == target.cartItemId } }
        return DiscountApprovalRequest(
            attemptId = preview.checkoutAttemptId,
            attemptExpiresAt = preview.expiresAt,
            fingerprint = discountFingerprint.orEmpty(),
            change = change,
            opensPayment = opensPayment,
            title = change?.discount?.label() ?: "Seluruh diskon nota",
            subject = item?.productName ?: "${cartItems.productKindCount()} barang",
            amount = change?.let { manualDiscountAmount(it.target) } ?: localPricing?.manualDiscountTotal ?: 0L,
            limitPct = preview.cashierDiscountLimitPercent,
        )
    }

    private fun fail(message: String, short: String) = report(UiText.DynamicString(message), short)

    /** Selama lembar diskon terbuka, pesannya ditulis di sana; di belakangnya tidak akan terbaca. */
    private fun report(error: UiText, short: String) {
        if (uiState.value.discountSheet == null) return notify(CheckoutNotices.discountNotApplied(short))
        uiState.update { it.copy(discountSheet = it.discountSheet?.copy(error = (error as? UiText.DynamicString)?.value)) }
    }

    private companion object {
        const val NEEDS_INTERNET_MESSAGE = "Persetujuan pemilik butuh internet. Diskonnya belum dipasang."
        const val CART_CHANGED_MESSAGE = "Isi keranjang berubah. Minta persetujuan lagi."
    }
}
