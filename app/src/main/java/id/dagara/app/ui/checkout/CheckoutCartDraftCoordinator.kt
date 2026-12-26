package id.dagara.app.ui.checkout

import id.dagara.app.data.local.database.CheckoutDraftStore
import id.dagara.app.data.model.CheckoutDiscount
import id.dagara.app.data.model.Customer
import java.math.BigDecimal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal data class RestoredCheckoutDraft(
    val activeOrderId: String,
    val activeItems: List<CartItem>,
    val selectedCustomer: Customer?,
    val customerSearchQuery: String,
    val transactionDiscount: CheckoutDiscount?,
    val selectedPaymentMethod: PaymentMethod,
    val isDeliveryEnabled: Boolean,
    val deliveryFee: BigDecimal,
    val deliveryFeeInput: String,
    val deliveryAddress: String,
    val deliveryCourier: String,
    val deliveryFleet: String,
    val deliveryRecipientPhone: String,
    val deliveryVehiclePlate: String,
    val deliverySpecialInstructions: String,
    val activeQuotationId: String?,
    val activeQuotationNumber: String?,
    val heldCarts: List<HeldCart>,
    /** Katalog terbaru untuk barang di atas; harganya disamakan setelah pesanan yang belum pasti dikenali. */
    val latestProducts: Map<String, CartProduct> = emptyMap(),
)

@OptIn(FlowPreview::class)
internal class CheckoutCartDraftCoordinator(
    private val store: CheckoutDraftStore,
    private val restorer: CheckoutCartDraftRestorer,
    private val debounceMillis: Long = DEFAULT_DEBOUNCE_MILLIS
) {
    private var lastSavedPair: Pair<String?, String?>? = null
    private var observeJob: Job? = null
    private val writeLock = Mutex()
    @Volatile
    private var stoppedForLogout: Boolean = false

    suspend fun restore(): RestoredCheckoutDraft? {
        val record = store.load() ?: run {
            lastSavedPair = null to null
            return null
        }

        val activeRaw = record.activeCartJson
        val heldRaw = record.heldCartsJson
        val decodedActive = CheckoutCartDraftCodec.decodeActiveCart(activeRaw)
        val decodedHeld = CheckoutCartDraftCodec.decodeHeldCarts(heldRaw)

        val hadCorruptActive = !activeRaw.isNullOrBlank() && decodedActive == null
        val hadCorruptHeld = !heldRaw.isNullOrBlank() && decodedHeld == null
        val sanitizedPair = Pair(
            if (hadCorruptActive) null else activeRaw,
            if (hadCorruptHeld) null else heldRaw
        )
        if (hadCorruptActive || hadCorruptHeld) {
            store.save(sanitizedPair.first, sanitizedPair.second)
        }
        lastSavedPair = sanitizedPair

        if (decodedActive == null && decodedHeld.isNullOrEmpty()) {
            return null
        }

        val savedItems = decodedActive?.items.orEmpty() + decodedHeld.orEmpty().flatMap { it.items }
        val latest = restorer.latestProducts(savedItems.map { it.productId })
        val activeItems = restorer.restoreCartItems(decodedActive?.items.orEmpty(), latest)
        val activeCustomer = decodedActive?.customer?.let { restorer.restoreCustomer(it) }
        val heldCarts = decodedHeld?.let { restorer.restoreHeldCarts(it, latest) }.orEmpty()

        return RestoredCheckoutDraft(
            activeOrderId = decodedActive?.orderId.orEmpty(),
            activeItems = activeItems,
            selectedCustomer = activeCustomer,
            customerSearchQuery = decodedActive?.customerSearchQuery.orEmpty(),
            transactionDiscount = decodedActive?.parsedTransactionDiscount(),
            selectedPaymentMethod = parsePaymentMethodOrDefault(decodedActive?.selectedPaymentMethod),
            isDeliveryEnabled = decodedActive?.isDeliveryEnabled ?: false,
            deliveryFee = decodedActive?.parsedDeliveryFee() ?: BigDecimal.ZERO,
            deliveryFeeInput = decodedActive?.deliveryFeeInput.orEmpty(),
            deliveryAddress = decodedActive?.deliveryAddress.orEmpty(),
            deliveryCourier = decodedActive?.deliveryCourier.orEmpty(),
            deliveryFleet = decodedActive?.deliveryFleet.orEmpty(),
            deliveryRecipientPhone = decodedActive?.deliveryRecipientPhone.orEmpty(),
            deliveryVehiclePlate = decodedActive?.deliveryVehiclePlate.orEmpty(),
            deliverySpecialInstructions = decodedActive?.deliverySpecialInstructions.orEmpty(),
            activeQuotationId = decodedActive?.activeQuotationId,
            activeQuotationNumber = decodedActive?.activeQuotationNumber,
            heldCarts = heldCarts,
            latestProducts = latest,
        )
    }

    fun startObserving(scope: CoroutineScope, uiState: StateFlow<CheckoutUiState>) {
        stoppedForLogout = false
        observeJob?.cancel()
        observeJob = scope.launch {
            val mapped = uiState
                .map { state -> encodePair(state) }
                .distinctUntilChanged()
            val debounced = if (debounceMillis > 0L) {
                mapped.debounce(debounceMillis)
            } else {
                mapped
            }
            debounced.collect { flushNow { uiState.value } }
        }
    }

    /** `false` bila HP gagal menyimpannya; pemanggil tidak boleh menghapus catatan pesanan yang belum pasti. */
    suspend fun flushNow(state: () -> CheckoutUiState): Boolean = writeLock.withLock { persistIfChanged(encodePair(state())) }

    /**
     * Menutup pesanan: [commit] menulis drafnya di dalam transaksi penyimpanan dan menjawab apakah transaksinya sah. Selama
     * itu draf lain menunggu, dan yang menyusul selalu menulis keadaan terbaru, jadi keranjang lama tidak bisa tertulis lagi.
     */
    suspend fun whileClosingOrder(commit: suspend (writeDraft: suspend (CheckoutUiState) -> Boolean) -> Boolean): Boolean =
        writeLock.withLock {
            commit { state -> persistIfChanged(encodePair(state)) }.also { committed -> if (!committed) lastSavedPair = null }
        }

    fun stopForLogout() {
        stoppedForLogout = true
        observeJob?.cancel()
        observeJob = null
    }

    /** Menunggu penyimpanan yang sedang berjalan, supaya keranjang yang baru terjual tidak ditulis lagi saat keluar. */
    suspend fun flushForOwner(ownerUserId: String, state: () -> CheckoutUiState, alongside: suspend () -> Unit) {
        stopForLogout()
        writeLock.withLock {
            val pair = encodePair(state())
            lastSavedPair = pair
            store.saveForOwner(ownerUserId, pair.first, pair.second)
            alongside()
        }
    }

    fun stop() {
        observeJob?.cancel()
        observeJob = null
    }

    private fun encodePair(state: CheckoutUiState): Pair<String?, String?> {
        return CheckoutCartDraftCodec.encodeActiveCart(state) to
            CheckoutCartDraftCodec.encodeHeldCarts(state.heldCarts)
    }

    private suspend fun persistIfChanged(pair: Pair<String?, String?>): Boolean = when {
        stoppedForLogout -> false
        lastSavedPair == pair -> true
        else -> store.save(pair.first, pair.second).also { saved -> if (saved) lastSavedPair = pair }
    }

    companion object {
        const val DEFAULT_DEBOUNCE_MILLIS: Long = 400L
    }
}
