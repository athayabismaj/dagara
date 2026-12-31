package id.dagara.app.ui.checkout.controller

import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CheckoutDiscount
import id.dagara.app.data.model.QuotationDetail
import id.dagara.app.data.model.QuotationStatus
import id.dagara.app.data.model.receiptNumber
import id.dagara.app.ui.checkout.CartProductTracker
import id.dagara.app.ui.checkout.CheckoutNotices
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.components.notifications.Notif
import id.dagara.app.ui.checkout.LoadedOrderNotice
import id.dagara.app.ui.checkout.PendingReorderConflict
import id.dagara.app.ui.checkout.QuotationCartSource
import id.dagara.app.ui.checkout.mergeReorderItemsIntoCart
import id.dagara.app.ui.checkout.recalculateCheckoutState
import id.dagara.app.ui.checkout.withActiveOrderParked
import id.dagara.app.ui.checkout.withEmptyCart
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Memuat nota lama atau penawaran ke keranjang. Keranjang yang sedang berisi ditahan, tidak pernah dibuang. */
internal class QuotationController(
    private val uiState: MutableStateFlow<CheckoutUiState>,
    private val scope: CoroutineScope,
    private val loader: OrderSourceLoader,
    private val heldCarts: HeldCartController,
    private val productTracker: CartProductTracker,
    private val clockMillis: () -> Long,
    /** Isi keranjang akan diganti seluruhnya; jawaban pindaian yang masih ditunggu tidak boleh masuk. */
    private val onCartReplaced: () -> Unit,
    /** `false` bila pesanan di keranjang terkunci; alasannya sudah ditampilkan. */
    private val allowChange: () -> Boolean,
    private val saveDraft: () -> Unit,
    /** Menunggu keranjang selesai dibaca dari HP; sebelum itu keranjang tampak kosong. */
    private val awaitRestored: suspend () -> Unit,
    private val notify: (Notif) -> Unit,
    /** Gagal memuat: ditulis menetap di halaman Kasir. */
    private val fail: (String) -> Unit,
) {
    fun reorderFromTransaction(transaction: CashTransactionDetail) {
        if (transaction.items.isEmpty()) {
            notify(CheckoutNotices.NOTHING_TO_COPY)
            return
        }
        load {
            val order = loader.load(transaction.items, transaction.customerId, transaction.customerName)
            when {
                order == null -> fail("Barangnya belum bisa dimuat. Periksa internet, lalu coba lagi.")
                order.plan.items.isEmpty() -> showNothingLoaded("Tidak ada barang yang bisa disalin", order)
                uiState.value.cartItems.isEmpty() -> put(order, order.receiptTitle())
                else -> uiState.update {
                    it.copy(pendingReorderConflict = PendingReorderConflict(transaction.receiptNumber(), order))
                }
            }
        }
    }

    fun reorderFromQuotation(quotation: QuotationDetail) {
        val refusal = when {
            quotation.items.isEmpty() -> "Tidak ada barangnya"
            quotation.status == QuotationStatus.CONVERTED -> "Sudah jadi penjualan"
            quotation.status == QuotationStatus.CANCELLED -> "Sudah dibatalkan"
            else -> null
        }
        if (refusal != null) {
            notify(CheckoutNotices.quotationRefused(refusal))
            return
        }
        load {
            if (openExisting(quotation)) return@load
            val source = QuotationCartSource(quotation, clockMillis())
            val order = loader.load(source.items, quotation.customerId, quotation.customerName, source.prices)
            when {
                order == null -> fail("Penawaran belum bisa dimuat. Periksa internet, lalu coba lagi. Keranjangmu tidak berubah.")
                order.plan.items.isEmpty() -> showNothingLoaded("Penawaran tidak bisa dimuat", order)
                else -> put(
                    order = order,
                    title = "Penawaran ${quotation.quotationNumber} dimuat",
                    quotation = quotation,
                    transactionDiscount = source.transactionDiscount,
                    extraNote = "Masa berlakunya sudah habis. Harga dan diskon mengikuti hari ini.".takeIf { source.isExpired },
                )
            }
        }
    }

    private fun load(block: suspend () -> Unit) {
        if (uiState.value.isReordering) return
        uiState.update { it.copy(isReordering = true, loadedOrderNotice = null) }
        scope.launch {
            try {
                awaitRestored()
                if (heldCarts.canSwitchOrder()) block()
            } finally {
                uiState.update { it.copy(isReordering = false) }
            }
        }
    }

    /** Satu penawaran hanya bisa jadi satu penjualan, jadi yang sudah ada di keranjang atau parkiran dibuka lagi. */
    private fun openExisting(quotation: QuotationDetail): Boolean {
        val state = uiState.value
        if (state.activeQuotationId == quotation.id && state.cartItems.isNotEmpty()) {
            notify(CheckoutNotices.quotationAlreadyInCart(quotation.quotationNumber))
            return true
        }
        val parked = state.heldCarts.firstOrNull { it.quotationId == quotation.id } ?: return false
        if (parked.id in state.uncertainOrderIds) {
            heldCarts.openHeldCartsSheet()
            notify(CheckoutNotices.QUOTATION_UNCERTAIN)
        } else {
            val isStockShort = heldCarts.resumeHeldCart(parked.id)
            if (!isStockShort) notify(CheckoutNotices.quotationReopened(quotation.quotationNumber))
        }
        return true
    }

    /** [holdCurrent] menahan keranjang yang sekarang; bila tidak, barangnya digabung. */
    fun resolveReorderConflict(holdCurrent: Boolean) {
        val conflict = uiState.value.pendingReorderConflict ?: return
        if (!(if (holdCurrent) heldCarts.canSwitchOrder() else allowChange())) return
        uiState.update { it.copy(pendingReorderConflict = null) }
        if (holdCurrent) put(conflict.order, conflict.order.receiptTitle()) else merge(conflict)
    }

    private fun merge(conflict: PendingReorderConflict) {
        val order = conflict.order
        val merged = mergeReorderItemsIntoCart(uiState.value.cartItems, order.plan.items, order.products, uiState.value.isOfflineMode)
        order.products.values.forEach { productTracker.remember(it.product) }
        uiState.update { state ->
            val customer = state.selectedCustomer ?: order.customer
            state.copy(
                selectedCustomer = customer,
                customerSearchQuery = customer?.name ?: state.customerSearchQuery,
                loadedOrderNotice = LoadedOrderNotice(
                    title = "Barang ditambahkan",
                    problems = order.plan.problems + merged.cappedItems.map { "$it: dibatasi stok yang tersedia" },
                    note = state.stockNote(order.plan.isStockShort || merged.cappedItems.isNotEmpty()),
                ).takeIf { it.problems.isNotEmpty() },
            ).recalculateCheckoutState(items = merged.items, discount = state.transactionDiscount)
        }
    }

    fun dismissReorderConflict() = uiState.update { it.copy(pendingReorderConflict = null) }

    fun dismissLoadedOrderNotice() = uiState.update { it.copy(loadedOrderNotice = null) }

    fun openParkedFromNotice() {
        dismissLoadedOrderNotice()
        heldCarts.openHeldCartsSheet()
    }

    private fun LoadedOrder.receiptTitle() =
        if (plan.priceUpdatedItems.isEmpty()) "Barang dari struk dimuat" else "Barang dari struk dimuat dengan harga hari ini"

    /** Server menolak penawarannya saat dibayar, misalnya karena sudah jadi penjualan. Kasir memilih kelanjutannya. */
    fun onRefusedAtPayment() = uiState.update {
        if (it.activeQuotationId == null) it else it.copy(isQuotationRefused = true, failure = null)
    }

    fun dismissRefusal() = uiState.update { it.copy(isQuotationRefused = false) }

    /** Barangnya tetap di keranjang, tetapi harga dan diskon dari penawaran dilepas. */
    fun continueWithoutQuotation() {
        dismissRefusal()
        if (!allowChange()) return
        uiState.update { state ->
            state.copy(activeQuotationId = null, activeQuotationNumber = null, checkoutPreview = null, discountApproval = null)
                .recalculateCheckoutState(items = state.cartItems.map { it.copy(quotationPrice = null) }, discount = null)
        }
        saveDraft()
    }

    fun discardRefusedOrder() {
        dismissRefusal()
        if (!allowChange()) return
        onCartReplaced()
        uiState.update { it.withEmptyCart() }
        saveDraft()
    }

    private fun showNothingLoaded(title: String, order: LoadedOrder) = uiState.update {
        it.copy(loadedOrderNotice = LoadedOrderNotice(title, order.plan.problems, note = it.stockNote(order.plan.isStockShort, "Keranjangmu tidak berubah.")))
    }

    /** [other] ditambah cara memperbarui stok bila barangnya kurang saat offline. */
    private fun CheckoutUiState.stockNote(isStockShort: Boolean, other: String? = null): String? =
        listOfNotNull(other, "${CheckoutNotices.REFRESH_STOCK}.".takeIf { isStockShort && isOfflineMode }).joinToString(" ").ifEmpty { null }

    /** Pesanan baru dengan identitas sendiri. Yang sedang di keranjang diparkir apa adanya, juga yang belum pasti. */
    private fun put(
        order: LoadedOrder,
        title: String,
        quotation: QuotationDetail? = null,
        transactionDiscount: CheckoutDiscount? = null,
        extraNote: String? = null,
    ) {
        if (!heldCarts.canSwitchOrder()) return
        onCartReplaced()
        order.products.values.forEach { productTracker.remember(it.product) }
        uiState.update { state ->
            val parked = state.withActiveOrderParked("")
            val parkedNote = parked.heldCarts.lastOrNull()?.note?.takeIf { parked.heldCarts.size > state.heldCarts.size }
            val notice = LoadedOrderNotice(
                title = title,
                problems = order.plan.problems + listOfNotNull(order.customerProblem),
                note = state.stockNote(order.plan.isStockShort, extraNote),
                parkedNote = parkedNote,
            )
            // Bila satu-satunya kabar adalah keranjang lama yang diparkir, cukup pop up.
            val isOnlyParked = notice.problems.isEmpty() && notice.note == null
            val popup = when {
                !isOnlyParked -> null
                parkedNote != null -> CheckoutNotices.swapped(quotation?.quotationNumber ?: "nota lama")
                quotation != null -> CheckoutNotices.quotationLoaded(quotation.quotationNumber)
                order.plan.priceUpdatedItems.isNotEmpty() -> CheckoutNotices.pricesUpdated(order.plan.items.size)
                else -> null
            }
            parked.withEmptyCart().copy(
                activeQuotationId = quotation?.id,
                activeQuotationNumber = quotation?.quotationNumber,
                selectedCustomer = order.customer,
                customerSearchQuery = order.customer?.name.orEmpty(),
                customerError = null,
                deliveryAddress = order.customer?.address.orEmpty().trim(),
                deliveryRecipientPhone = order.customer?.phone.orEmpty().trim(),
                loadedOrderNotice = notice.takeUnless { isOnlyParked },
                notice = popup,
            ).recalculateCheckoutState(items = order.plan.items, discount = transactionDiscount)
        }
        saveDraft()
    }
}
