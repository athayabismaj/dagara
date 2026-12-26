package id.dagara.app.ui.checkout.controller

import id.dagara.app.data.model.CheckoutDiscount
import id.dagara.app.data.model.DiscountType
import id.dagara.app.data.validation.ServerTextLimit
import id.dagara.app.data.validation.limitChars
import id.dagara.app.ui.barcode.BarcodeFeedbackHelper
import id.dagara.app.ui.checkout.CartItem
import id.dagara.app.ui.checkout.CartPricing
import id.dagara.app.ui.checkout.CartProductTracker
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.OfflineCheckoutPayloadPlanner
import id.dagara.app.ui.checkout.Product
import id.dagara.app.ui.checkout.asCartQuantity
import id.dagara.app.ui.checkout.estimateCheckoutTotals
import id.dagara.app.ui.checkout.fitQuantityToStock
import id.dagara.app.ui.checkout.hasValidBaseQuantity
import id.dagara.app.ui.checkout.recalculateCheckoutState
import id.dagara.app.ui.checkout.toQuantityText
import id.dagara.app.ui.checkout.validateCheckoutDiscount
import id.dagara.app.ui.checkout.withEmptyCart
import id.dagara.app.ui.common.UiText
import java.math.BigDecimal
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** Mengisi dan mengubah keranjang: tambah, jumlah, satuan, diskon, dan catatan. */
internal class CartController(
    private val uiState: MutableStateFlow<CheckoutUiState>,
    private val productTracker: CartProductTracker,
    /** Isi keranjang akan diganti seluruhnya; jawaban pindaian yang masih ditunggu tidak boleh masuk. */
    private val onCartReplaced: () -> Unit,
    /** `false` bila pesanan di keranjang terkunci; alasannya sudah ditampilkan. */
    private val allowChange: () -> Boolean,
    private val setError: (UiText) -> Unit,
) {
    fun replaceCart(items: List<CartItem>) {
        if (!allowChange()) return
        onCartReplaced()
        uiState.update { state ->
            state.withCart(items)
        }
    }

    /**
     * Stok lokal hanya membatasi saat online. Saat offline penjualan tetap jalan meski stok tampilan
     * habis/minus; konflik stok diputuskan server saat sync (IN_REVIEW).
     */
    private fun enforcesLocalStock(): Boolean = !uiState.value.isOfflineMode

    /** `false` bila aturan stok atau checkout yang belum pasti menolaknya; alasannya sudah ditampilkan. */
    fun tryAddProduct(product: Product, isSecondary: Boolean = false): Boolean {
        if (enforcesLocalStock() && product.stockQty <= BigDecimal.ZERO) {
            BarcodeFeedbackHelper.playErrorBeep()
            setError(UiText.DynamicString("Stok ${product.name} kosong."))
            return false
        }

        val factor = if (isSecondary && product.secondaryUnitFactor != null) product.secondaryUnitFactor else BigDecimal.ONE
        val targetCartItemId = if (isSecondary) "${product.productId}__sec" else product.productId

        val currentConsumedBaseQty = uiState.value.cartItems
            .filter { it.productId == product.productId }
            .fold(BigDecimal.ZERO) { acc, item -> acc.add(item.equivalentBaseQuantityBigDecimal) }

        val neededBaseQty = currentConsumedBaseQty.add(factor)
        if (enforcesLocalStock() && neededBaseQty > product.stockQty) {
            val sisa = product.stockQty.subtract(currentConsumedBaseQty).coerceAtLeast(BigDecimal.ZERO)
            BarcodeFeedbackHelper.playErrorBeep()
            setError(
                UiText.DynamicString(
                    "Stok ${product.name} tidak cukup (tersedia ${sisa.stripTrailingZeros().toPlainString()} ${product.unitName})."
                )
            )
            return false
        }

        if (!allowChange()) return false
        productTracker.remember(product)
        uiState.update { state ->
            val existingItem = state.cartItems.firstOrNull { item ->
                item.cartItemId == targetCartItemId
            }
            val updatedItems = if (existingItem == null) {
                val effectiveUnitPrice = if (isSecondary && product.secondaryUnitFactor != null) {
                    product.unitPrice.multiply(product.secondaryUnitFactor)
                } else {
                    product.unitPrice
                }
                val effectiveUnitName = if (isSecondary) {
                    product.secondaryUnitName?.ifBlank { "Satuan 2" } ?: "Satuan 2"
                } else {
                    product.unitName
                }
                state.cartItems + CartItem(
                    productId = product.productId,
                    productName = product.name,
                    unitPrice = effectiveUnitPrice,
                    quantity = BigDecimal.ONE,
                    sku = product.sku,
                    unitName = effectiveUnitName,
                    cartItemId = targetCartItemId,
                    baseUnitPrice = product.unitPrice,
                    baseUnitName = product.unitName,
                    secondaryUnitId = product.secondaryUnitId,
                    secondaryUnitName = product.secondaryUnitName,
                    secondaryUnitFactor = product.secondaryUnitFactor,
                    isSecondaryUnit = isSecondary,
                    retailBaseUnitPrice = product.unitPrice,
                    contractorBaseUnitPrice = product.contractorPrice,
                    priceTiers = product.priceTiers,
                    masterUnitDiscount = product.masterDiscount,
                    baseUnitId = product.baseUnitId,
                    catalogDiscountType = product.catalogDiscountType,
                    catalogDiscountValue = product.catalogDiscountValue,
                )
            } else {
                state.cartItems.map { item ->
                    if (item.cartItemId == existingItem.cartItemId) {
                        item.copy(quantity = (item.quantity + BigDecimal.ONE).asCartQuantity())
                    } else {
                        item
                    }
                }
            }

            state.withCart(updatedItems)
        }
        return true
    }

    fun updateQuantity(cartItemId: String, quantity: BigDecimal) {
        val item = itemOf(cartItemId) ?: return
        val product = productTracker.find(item.productId)
        if (quantity > item.quantity && product != null && enforcesLocalStock()) {
            val available = availableFor(item, product)
            if (quantity.multiply(item.unitFactor) > available) {
                val left = "${available.coerceAtLeast(BigDecimal.ZERO).toQuantityText()} ${product.unitName}"
                setError(UiText.DynamicString("Stok ${product.name} tidak cukup (tersedia $left)."))
                return
            }
        }
        if (!allowChange()) return
        putQuantity(cartItemId, quantity)
    }

    /**
     * Jumlah yang sedang diketik langsung dihitung, juga bila melebihi stok: barangnya tampil kurang dan belum bisa dibayar
     * sampai [finishTypingQuantity].
     */
    fun typeQuantity(cartItemId: String, quantity: BigDecimal) {
        val item = itemOf(cartItemId) ?: return
        if (quantity.signum() <= 0 || quantity.compareTo(item.quantity) == 0 || !quantity.hasValidBaseQuantity(item.unitFactor)) return
        if (allowChange()) putQuantity(cartItemId, quantity)
    }

    /** Selesai mengetik: yang melebihi stok dikurangi sampai muat. Stok yang sudah habis dibiarkan bertanda kurang. */
    fun finishTypingQuantity(cartItemId: String) {
        val item = itemOf(cartItemId) ?: return
        val product = productTracker.find(item.productId)
        if (product == null || !enforcesLocalStock() || uiState.value.hasAmbiguousCheckout) return
        val fitting = fitQuantityToStock(item.quantity, availableFor(item, product), item.unitFactor)
        if (fitting.signum() <= 0 || fitting >= item.quantity || !allowChange()) return
        putQuantity(cartItemId, fitting)
        setError(UiText.DynamicString("Stok ${item.productName} hanya cukup untuk ${fitting.toQuantityText()} ${item.unitName}."))
    }

    private fun itemOf(cartItemId: String): CartItem? = uiState.value.cartItems.firstOrNull { it.cartItemId == cartItemId }

    /** Sisa stok dalam satuan dasar setelah baris lain dari produk yang sama. */
    private fun availableFor(item: CartItem, product: Product): BigDecimal = uiState.value.cartItems
        .filter { it.productId == item.productId && it.cartItemId != item.cartItemId }
        .fold(product.stockQty) { left, other -> left.subtract(other.equivalentBaseQuantityBigDecimal) }

    private fun putQuantity(cartItemId: String, quantity: BigDecimal) = uiState.update { state ->
        state.withCart(
            if (quantity.signum() <= 0) {
                state.cartItems.filterNot { it.cartItemId == cartItemId }
            } else {
                state.cartItems.map { if (it.cartItemId == cartItemId) it.copy(quantity = quantity.asCartQuantity()) else it }
            },
        )
    }

    /** Angkanya tetap, satuannya berganti: 2 sak menjadi 2 palet. Ditolak bila stoknya tidak cukup. */
    fun changeUnit(cartItemId: String, toSecondary: Boolean) {
        val item = itemOf(cartItemId) ?: return
        if (item.isSecondaryUnit == toSecondary || (toSecondary && !item.hasSecondaryUnit)) return
        val changed = item.inUnit(toSecondary)
        val product = productTracker.find(item.productId)
        if (enforcesLocalStock() && product != null) {
            val available = availableFor(item, product)
            if (changed.equivalentBaseQuantityBigDecimal > available) {
                val fitting = fitQuantityToStock(changed.quantity, available, changed.unitFactor)
                setError(
                    UiText.DynamicString(
                        if (fitting.signum() > 0) {
                            "Stok hanya cukup untuk ${fitting.toQuantityText()} ${changed.unitName}."
                        } else {
                            "Stok tidak cukup untuk 1 ${changed.unitName}."
                        },
                    ),
                )
                return
            }
        }
        if (!changed.quantity.hasValidBaseQuantity(changed.unitFactor)) {
            setError(UiText.DynamicString("${changed.quantity.toQuantityText()} ${changed.unitName} tidak bisa dihitung. Ubah dulu jumlahnya."))
            return
        }
        if (!allowChange()) return
        val hasTarget = uiState.value.cartItems.any { it.cartItemId == changed.cartItemId }
        uiState.update { state ->
            state.withCart(
                if (hasTarget) {
                    state.cartItems.filterNot { it.cartItemId == cartItemId }
                        .map { if (it.cartItemId == changed.cartItemId) it.plusRow(item) else it }
                } else {
                    state.cartItems.map { if (it.cartItemId == cartItemId) changed else it }
                },
            )
        }
        val lostDiscount = CartPricing.manualDiscountOf(item) != null && (hasTarget || CartPricing.manualDiscountOf(changed) == null)
        if (lostDiscount) setError(UiText.DynamicString("Diskon ${item.productName} dihapus karena satuannya diganti."))
    }

    fun setItemDiscount(cartItemId: String, discount: CheckoutDiscount?) {
        val item = uiState.value.cartItems.firstOrNull { it.cartItemId == cartItemId }
            ?: return
        if (discount != null && uiState.value.isOfflineMode) {
            setError(UiText.DynamicString(OfflineCheckoutPayloadPlanner.MANUAL_DISCOUNT_OFFLINE_MESSAGE))
            return
        }
        val lineGross = item.unitPrice.multiply(item.quantity)
        validateCheckoutDiscount(lineGross, discount)?.let { message ->
            setError(UiText.DynamicString(message))
            return
        }
        if (!allowChange()) return
        uiState.update { state ->
            state.withCart(
                state.cartItems.map { cartItem ->
                    if (cartItem.cartItemId == cartItemId) {
                        cartItem.copy(
                            discountRequest = discount,
                            hasManualDiscountOverride = true,
                            isMasterDiscountApplied = false,
                        )
                    } else {
                        cartItem
                    }
                },
            )
        }
    }

    fun setTransactionDiscount(discount: CheckoutDiscount?) {
        if (discount != null && uiState.value.isOfflineMode) {
            setError(UiText.DynamicString(OfflineCheckoutPayloadPlanner.MANUAL_DISCOUNT_OFFLINE_MESSAGE))
            return
        }
        val itemTotals = estimateCheckoutTotals(uiState.value.cartItems, null)
        val afterItem = itemTotals.grossSubtotal.subtract(itemTotals.itemDiscountTotal)
        validateCheckoutDiscount(afterItem, discount)?.let { message ->
            setError(UiText.DynamicString(message))
            return
        }
        if (!allowChange()) return
        uiState.update { state -> state.withTransactionDiscount(discount) }
    }

    fun setItemNote(cartItemId: String, note: String?) {
        if (!allowChange()) return
        val cleaned = note?.trim()?.limitChars(ServerTextLimit.ITEM_NOTE)?.takeIf { it.isNotEmpty() }
        uiState.update { state ->
            val updatedItems = state.cartItems.map { item ->
                if (item.cartItemId == cartItemId) item.copy(note = cleaned) else item
            }
            state.withCart(updatedItems)
        }
    }
}

/** Barang terakhir hilang berarti pesanan selesai: pembeli berikutnya mulai dari keranjang yang bersih. */
internal fun CheckoutUiState.withCart(items: List<CartItem>): CheckoutUiState =
    if (items.isEmpty()) withEmptyCart() else recalculateCheckoutState(items, transactionDiscount)

internal fun CheckoutUiState.withTransactionDiscount(discount: CheckoutDiscount?): CheckoutUiState =
    recalculateCheckoutState(cartItems, discount)

/** Diskon persen ikut dihitung ulang di satuan baru; potongan rupiah dilepas karena dihitung untuk satuan lama. */
private fun CartItem.inUnit(toSecondary: Boolean): CartItem {
    val isRupiahDiscount = CartPricing.manualDiscountOf(this)?.type == DiscountType.FIXED_AMOUNT
    val changed = copy(
        cartItemId = if (toSecondary) "${productId}__sec" else productId,
        isSecondaryUnit = toSecondary,
        unitName = if (toSecondary) secondaryUnitName?.ifBlank { null } ?: "Satuan 2" else baseUnitName,
        discountRequest = discountRequest.takeUnless { isRupiahDiscount },
        hasManualDiscountOverride = hasManualDiscountOverride && !isRupiahDiscount,
    )
    return changed.copy(unitPrice = baseUnitPrice.multiply(changed.unitFactor))
}

/** Dua baris yang satuannya menjadi sama. Server menolak produk dan satuan yang sama dua kali dalam satu transaksi. */
internal fun CartItem.plusRow(other: CartItem): CartItem = copy(
    quantity = (quantity + other.quantity).asCartQuantity(),
    note = listOfNotNull(note, other.note).distinct().joinToString("; ").limitChars(ServerTextLimit.ITEM_NOTE).takeIf(String::isNotBlank),
)
