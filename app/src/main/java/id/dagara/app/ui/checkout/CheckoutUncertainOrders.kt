package id.dagara.app.ui.checkout

import id.dagara.app.data.local.database.PendingSubmissionRecord
import id.dagara.app.data.local.database.PendingSubmissionScopes
import id.dagara.app.data.local.database.PendingSubmissionStatus
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.model.CheckoutSubmitCommand
import id.dagara.app.data.sync.runSuspendCatching
import id.dagara.app.ui.common.UiText
import id.dagara.app.ui.common.parseWholeRupiahInput
import id.dagara.app.ui.common.toWholeRupiahInputText
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID
import kotlinx.serialization.encodeToString

/** Pesanan yang sudah dikirim ke server dan jawabannya belum pasti, lengkap dengan kunci dan nomor notanya. */
internal data class UncertainOrder(
    /** Kosong hanya untuk catatan bentuk lama yang belum dicocokkan dengan keranjangnya. */
    val orderId: String,
    val command: CheckoutSubmitCommand,
    val fingerprint: String,
    val snapshot: PersistedCheckoutPendingSubmission,
    val createdAt: Long,
    val scope: String,
)

/**
 * Catatan pesanan yang belum pasti, satu per pesanan. Ditulis sebelum kiriman pertama berangkat dan baru dihapus
 * setelah hasilnya pasti, jadi tetap ada saat aplikasi ditutup, shift ditutup, kasir keluar, atau aplikasi diperbarui.
 */
internal class CheckoutUncertainOrders(
    private val store: PendingSubmissionStore?,
    private val clockMillis: () -> Long,
) {
    @Volatile
    private var orders: Map<String, UncertainOrder> = emptyMap()

    val all: List<UncertainOrder> get() = orders.values.toList()

    operator fun get(orderId: String): UncertainOrder? = orders[orderId]

    operator fun contains(orderId: String): Boolean = orderId in orders

    /** Catatan yang isinya tidak terbaca saat [load] terakhir: tetap disimpan, dan kasir perlu memeriksa Riwayat. */
    var unreadableCount = 0
        private set

    /** Catatan di HP, termasuk bentuk lama (`orderId` kosong). */
    suspend fun load(): List<UncertainOrder> {
        val records = store?.loadByScopePrefix(PendingSubmissionScopes.CHECKOUT).orEmpty()
            .filter { PendingSubmissionScopes.isCheckout(it.scope) }
        val decoded = records.mapNotNull { it.toUncertainOrderOrNull() }
        val unreadable = records.filter { it.toUncertainOrderOrNull() == null }
        // Setelah tiga hari kasir sudah diberi tahu setiap kali aplikasi dibuka, dan tidak ada lagi yang bisa diperiksa darinya.
        val (forgotten, kept) = unreadable.partition { clockMillis() - it.createdAt > UNREADABLE_KEPT_MILLIS }
        forgotten.forEach { store?.clear(it.scope) }
        unreadableCount = kept.size
        val knownKeys = decoded.filter { it.orderId.isNotEmpty() }.map { it.command.idempotencyKey }.toSet()
        val (duplicates, unique) = decoded.partition { it.orderId.isEmpty() && it.command.idempotencyKey in knownKeys }
        duplicates.forEach { store?.clear(it.scope) }
        return unique.sortedBy { it.createdAt }
    }

    /** Mulai memegang [restored]. Bentuk lama dihapus hanya setelah bentuk barunya tersimpan. */
    suspend fun adopt(restored: List<UncertainOrder>) {
        orders = orders + restored.associateBy { it.orderId }
        restored.filter { it.scope == PendingSubmissionScopes.CHECKOUT }.forEach { legacy ->
            val moved = legacy.copy(scope = PendingSubmissionScopes.checkoutOrder(legacy.orderId))
            if (store?.save(moved.toRecord(PendingSubmissionStatus.AMBIGUOUS)) == true) {
                orders = orders + (moved.orderId to moved)
                store.clear(PendingSubmissionScopes.CHECKOUT)
            }
        }
    }

    /** Dicatat sebelum kirim; `false` bila HP gagal menyimpannya, dan kiriman tidak boleh berangkat. */
    suspend fun begin(orderId: String, command: CheckoutSubmitCommand, fingerprint: String, state: CheckoutUiState): Boolean {
        val order = UncertainOrder(
            orderId = orderId,
            command = command,
            fingerprint = fingerprint,
            snapshot = state.toPendingSnapshot(command),
            createdAt = clockMillis(),
            scope = PendingSubmissionScopes.checkoutOrder(orderId),
        )
        if (store != null && !store.save(order.toRecord(PendingSubmissionStatus.IN_FLIGHT))) return false
        orders = orders + (orderId to order)
        return true
    }

    /** Nomor nota diganti karena nomor lamanya dipakai transaksi lain; kunci kirimannya tetap. */
    suspend fun replaceCommand(orderId: String, command: CheckoutSubmitCommand): UncertainOrder? {
        val current = orders[orderId] ?: return null
        val updated = current.copy(command = command, snapshot = current.snapshot.copy(command = command.toPersisted()))
        orders = orders + (orderId to updated)
        store?.save(updated.toRecord(PendingSubmissionStatus.IN_FLIGHT))
        return updated
    }

    suspend fun markUncertain(orderId: String) {
        orders[orderId]?.let { store?.save(it.toRecord(PendingSubmissionStatus.AMBIGUOUS)) }
    }

    /** Pasti tidak tersimpan: catatannya dilepas. Pesanan yang tersimpan ditutup lewat [OrderClosing]. */
    suspend fun settle(orderId: String) {
        val settled = orders[orderId] ?: return
        orders = orders - orderId
        store?.clear(settled.scope)
    }

    /** Hanya di penyimpanan; [forget] dipanggil setelah transaksinya sah. */
    suspend fun deleteRecord(orderId: String): Boolean {
        val scope = orders[orderId]?.scope ?: return true
        return store?.tryClear(scope) != false
    }

    fun forget(orderId: String) {
        orders = orders - orderId
    }

    suspend fun saveForOwner(ownerUserId: String) {
        all.forEach { store?.saveForOwner(ownerUserId, it.toRecord(PendingSubmissionStatus.AMBIGUOUS)) }
    }

    private companion object {
        const val UNREADABLE_KEPT_MILLIS = 72L * 60L * 60L * 1000L
    }

    private fun UncertainOrder.toRecord(status: PendingSubmissionStatus) = PendingSubmissionRecord(
        scope = scope,
        idempotencyKey = command.idempotencyKey,
        intentJson = fingerprint,
        payloadJson = CheckoutPersistenceJson.encodeToString(snapshot),
        status = status,
        createdAt = createdAt,
        updatedAt = clockMillis(),
    )
}

private fun PendingSubmissionRecord.toUncertainOrderOrNull(): UncertainOrder? {
    val raw = payloadJson?.takeIf(String::isNotBlank) ?: return null
    val snapshot = runSuspendCatching {
        CheckoutPersistenceJson.decodeFromString<PersistedCheckoutPendingSubmission>(raw)
    }.getOrNull() ?: return null
    val command = snapshot.command.toDomainOrNull(expectedKey = idempotencyKey) ?: return null
    return UncertainOrder(
        orderId = PendingSubmissionScopes.checkoutOrderId(scope),
        command = command,
        fingerprint = intentJson,
        snapshot = snapshot,
        createdAt = createdAt,
        scope = scope,
    )
}

internal fun CheckoutUiState.toPendingSnapshot(command: CheckoutSubmitCommand) = PersistedCheckoutPendingSubmission(
    command = command.toPersisted(),
    cartItems = cartItems.map { it.toPersistedDraft() },
    customer = selectedCustomer?.toPersistedSnapshot(),
    customerSearchQuery = customerSearchQuery,
    transactionDiscountType = transactionDiscount?.type?.name,
    transactionDiscountValue = transactionDiscount?.value?.stripTrailingZeros()?.toPlainString(),
    selectedPaymentMethod = selectedPaymentMethod.name,
    amountPaidInput = amountPaidInput,
    dpMethod = dpMethod.name,
    mixedCash = mixedPayment.cashInput,
    mixedOther = mixedPayment.otherInput,
    mixedOtherMethod = mixedPayment.otherMethod.name,
    transferAccountId = transferAccount?.id,
    transferReference = transferReference,
    isDeliveryEnabled = isDeliveryEnabled,
    deliveryFee = deliveryFee.toPlainString(),
    deliveryFeeInput = deliveryFeeInput,
    deliveryAddress = deliveryAddress,
    deliveryCourier = deliveryCourier,
    deliveryFleet = deliveryFleet,
    deliveryRecipientPhone = deliveryRecipientPhone,
    deliveryVehiclePlate = deliveryVehiclePlate,
    deliverySpecialInstructions = deliverySpecialInstructions,
    activeQuotationId = activeQuotationId,
    activeQuotationNumber = activeQuotationNumber,
    dueDate = dueDate?.toString(),
)

/**
 * Pesanan di layar yang dimaksud catatan ini. Catatan bentuk lama tidak menyimpan identitas, jadi dicocokkan dari isinya:
 * keranjang aktif dulu, lalu daftar parkir; bila tidak ada yang cocok, dibuatkan identitas baru.
 */
internal fun UncertainOrder.orderIdIn(state: CheckoutUiState): String {
    if (orderId.isNotEmpty()) return orderId
    val contents = snapshot.cartItems.mapNotNull { it.toFallbackCartItemOrNull() }.contentKey(snapshot.customer?.id)
    if (state.cartItems.isNotEmpty() && state.cartItems.contentKey(state.selectedCustomer?.id) == contents) {
        return state.activeOrderId
    }
    return state.heldCarts.firstOrNull { it.items.contentKey(it.customer?.id) == contents }?.id
        ?: UUID.randomUUID().toString()
}

private fun List<CartItem>.contentKey(customerId: String?): Pair<List<Triple<String, BigDecimal, String>>, String?> =
    map { Triple(it.cartItemId, it.quantity, "${it.discountRequest?.type}:${it.discountRequest?.value?.toPlainString()}") }
        .sortedBy { it.first } to customerId

/** Kunci pesanan yang belum pasti di layar; yang keranjangnya tidak ikut tersimpan dipulihkan dari catatannya. */
internal fun CheckoutUiState.withUncertainOrders(orders: List<UncertainOrder>): CheckoutUiState =
    orders.fold(this) { state, order ->
        val placed = when {
            state.activeOrderId == order.orderId -> state.withPaymentOf(order)
            state.heldCarts.any { it.id == order.orderId } -> state.copy(
                heldCarts = state.heldCarts.map { if (it.id == order.orderId) it.withSentTotal(order) else it },
            )
            state.cartItems.isEmpty() -> state.withOrderFrom(order)
            else -> state.copy(heldCarts = state.heldCarts + order.toHeldCart())
        }
        placed.copy(uncertainOrderIds = placed.uncertainOrderIds + order.orderId)
    }

/** Pesanan [orderId] tetap terkunci; keranjang aktif lain tidak ikut berhenti memuat. */
internal fun CheckoutUiState.withOrderUncertain(orderId: String, message: UiText): CheckoutUiState {
    val isActive = orderId == activeOrderId
    return copy(
        isLoading = isLoading && !isActive,
        isPreviewLoading = isPreviewLoading && !isActive,
        uncertainOrderIds = uncertainOrderIds + orderId,
        errorEvent = message,
    )
}

/** Totalnya sudah terkirim, jadi tidak ikut dihitung ulang dengan harga atau pajak yang sekarang. */
private fun HeldCart.withSentTotal(order: UncertainOrder): HeldCart =
    order.command.expectedTotal?.toBigDecimal()?.let { copy(finalTotal = it) } ?: this

private fun CheckoutUiState.withPaymentOf(order: UncertainOrder): CheckoutUiState {
    val saved = order.snapshot
    val restored = copy(
        selectedPaymentMethod = saved.paymentMethod(),
        dpMethod = parsePaymentMethodOrDefault(saved.dpMethod),
        mixedPayment = saved.mixedPayment(),
        chosenAccountId = saved.transferAccountId,
        transferReference = saved.transferReference,
        chosenDueDate = saved.dueDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: order.command.issuedDueDate(),
    ).recalculateCheckoutState(cartItems, transactionDiscount)
    return restored.copy(
        finalTotal = order.command.expectedTotal?.toBigDecimal() ?: restored.finalTotal,
        amountPaidInput = saved.downPaymentOfOldLines() ?: saved.amountPaidInput.ifBlank { restored.amountPaidInput },
        // Ketikan kasir, supaya tidak tertimpa bila pesanannya ternyata ditolak.
        isExactCash = saved.amountPaidInput.toLongOrNull().let { it == null || it == order.command.expectedTotal },
    )
}

private fun CheckoutUiState.withOrderFrom(order: UncertainOrder): CheckoutUiState {
    val saved = order.snapshot
    return copy(
        activeOrderId = order.orderId,
        selectedCustomer = saved.customer?.toFallbackCustomerOrNull(),
        customerSearchQuery = saved.customerSearchQuery,
        isDeliveryEnabled = saved.isDeliveryEnabled,
        deliveryFee = saved.parsedDeliveryFee(),
        deliveryFeeInput = saved.deliveryFeeInput,
        deliveryAddress = saved.deliveryAddress,
        deliveryCourier = saved.deliveryCourier,
        deliveryFleet = saved.deliveryFleet,
        deliveryRecipientPhone = saved.deliveryRecipientPhone,
        deliveryVehiclePlate = saved.deliveryVehiclePlate,
        deliverySpecialInstructions = saved.deliverySpecialInstructions,
        activeQuotationId = saved.activeQuotationId,
        activeQuotationNumber = saved.activeQuotationNumber,
        cartItems = order.cartItems(),
        transactionDiscount = parseDiscountPair(saved.transactionDiscountType, saved.transactionDiscountValue),
    ).withPaymentOf(order)
}

private fun UncertainOrder.toHeldCart(): HeldCart {
    val saved = snapshot
    val customer = saved.customer?.toFallbackCustomerOrNull()
    val items = cartItems()
    val total = command.expectedTotal?.toBigDecimal()
        ?: items.fold(BigDecimal.ZERO) { sum, item -> sum + item.unitPrice.unitPriceFor(item.quantity) }
    return HeldCart(
        id = orderId,
        note = customer?.name?.let { "Pesanan $it" } ?: "Pesanan belum pasti",
        customer = customer,
        items = items,
        transactionDiscount = parseDiscountPair(saved.transactionDiscountType, saved.transactionDiscountValue),
        deliveryFee = saved.parsedDeliveryFee(),
        deliveryAddress = saved.deliveryAddress,
        deliveryCourier = saved.deliveryCourier,
        deliveryFleet = saved.deliveryFleet,
        deliveryRecipientPhone = saved.deliveryRecipientPhone,
        deliveryVehiclePlate = saved.deliveryVehiclePlate,
        deliverySpecialInstructions = saved.deliverySpecialInstructions,
        isDeliveryEnabled = saved.isDeliveryEnabled,
        subtotal = total,
        finalTotal = total,
        createdAt = createdAt,
        quotationId = saved.activeQuotationId,
        quotationNumber = saved.activeQuotationNumber,
    )
}

private fun PersistedCheckoutPendingSubmission.paymentMethod(): PaymentMethod = when {
    !isSplitPaymentEnabled -> parsePaymentMethodOrDefault(selectedPaymentMethod)
    isSplitDpMode -> PaymentMethod.DP
    else -> PaymentMethod.CAMPUR
}

/** Baris dari versi lama diringkas menjadi dua bagian; yang dikirim ulang tetap kiriman aslinya. */
private fun PersistedCheckoutPendingSubmission.mixedPayment(): MixedPayment {
    if (!isSplitPaymentEnabled) {
        return MixedPayment(mixedCash, mixedOther, mixedOtherMethod?.let(::parsePaymentMethodOrDefault) ?: PaymentMethod.TRANSFER)
    }
    val (cash, other) = splitPaymentLines.partition { parsePaymentMethodOrDefault(it.method) == PaymentMethod.TUNAI }
    return MixedPayment(cash.sumText(), other.sumText(), other.firstOrNull()?.let { parsePaymentMethodOrDefault(it.method) } ?: PaymentMethod.TRANSFER)
}

private fun PersistedCheckoutPendingSubmission.downPaymentOfOldLines(): String? =
    if (isSplitPaymentEnabled && isSplitDpMode) splitPaymentLines.sumText() else null

private fun List<PersistedSplitPaymentLine>.sumText(): String =
    sumOf { parseWholeRupiahInput(it.amountInput) ?: BigDecimal.ZERO }.toWholeRupiahInputText()

private fun PersistedCheckoutPendingSubmission.parsedDeliveryFee(): BigDecimal =
    deliveryFee.toBigDecimalOrNull()?.coerceAtLeast(BigDecimal.ZERO) ?: BigDecimal.ZERO

/** Isi keranjang catatan ini; bila rinciannya tidak terbaca, barangnya diambil dari kiriman supaya pesanan tetap terlihat. */
private fun UncertainOrder.cartItems(): List<CartItem> =
    snapshot.cartItems.mapNotNull { it.toFallbackCartItemOrNull() }.ifEmpty {
        command.items.map {
            CartItem(
                productId = it.productId,
                productName = "Barang",
                unitPrice = BigDecimal.ZERO,
                quantity = it.quantity.asCartQuantity(),
                cartItemId = it.productId + it.unitId.orEmpty(),
            )
        }
    }
