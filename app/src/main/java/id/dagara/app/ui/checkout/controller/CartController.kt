package id.dagara.app.ui.checkout.controller

import id.dagara.app.data.model.CheckoutDiscount
import id.dagara.app.data.validation.ServerTextLimit
import id.dagara.app.data.validation.limitChars
import id.dagara.app.ui.barcode.BarcodeFeedbackHelper
import id.dagara.app.ui.checkout.CartItem
import id.dagara.app.ui.checkout.CartProductTracker
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.OfflineCheckoutPayloadPlanner
import id.dagara.app.ui.checkout.Product
import id.dagara.app.ui.checkout.asCartQuantity
import id.dagara.app.ui.checkout.estimateCheckoutTotals
import id.dagara.app.ui.checkout.recalculateCheckoutState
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

    fun updateQuantity(
        cartItemId: String,
        quantity: BigDecimal
    ) {
        val currentItem = uiState.value.cartItems.firstOrNull { it.cartItemId == cartItemId }
            ?: return
        val product = productTracker.find(currentItem.productId)

        if (quantity > currentItem.quantity && product != null) {
            val otherItemsConsumedBaseQty = uiState.value.cartItems
                .filter { it.productId == currentItem.productId && it.cartItemId != cartItemId }
                .fold(BigDecimal.ZERO) { acc, item -> acc.add(item.equivalentBaseQuantityBigDecimal) }
            val thisItemFactor = if (currentItem.isSecondaryUnit && currentItem.secondaryUnitFactor != null) {
                currentItem.secondaryUnitFactor
            } else {
                BigDecimal.ONE
            }
            val newThisItemBaseQty = quantity.multiply(thisItemFactor)
            val totalNeededBaseQty = otherItemsConsumedBaseQty.add(newThisItemBaseQty)

            if (enforcesLocalStock() && totalNeededBaseQty > product.stockQty) {
                val sisa = product.stockQty.subtract(otherItemsConsumedBaseQty).coerceAtLeast(BigDecimal.ZERO)
                setError(
                    UiText.DynamicString(
                        "Stok ${product.name} tidak cukup (tersedia ${sisa.stripTrailingZeros().toPlainString()} ${product.unitName})."
                    )
                )
                return
            }
        }

        if (!allowChange()) return
        uiState.update { state ->
            val updatedItems = if (quantity.signum() <= 0) {
                state.cartItems.filterNot { item ->
                    item.cartItemId == cartItemId
                }
            } else {
                state.cartItems.map { item ->
                    if (item.cartItemId == cartItemId) {
                        item.copy(quantity = quantity.asCartQuantity())
                    } else {
                        item
                    }
                }
            }

            state.withCart(updatedItems)
        }
    }

    fun changeUnit(cartItemId: String, toSecondary: Boolean) {
        val currentItem = uiState.value.cartItems.firstOrNull { it.cartItemId == cartItemId }
            ?: return
        if (currentItem.isSecondaryUnit == toSecondary) return
        val factor = currentItem.secondaryUnitFactor
        if (toSecondary && (factor == null || factor <= BigDecimal.ONE)) return

        val product = productTracker.find(currentItem.productId)
        val newFactor = if (toSecondary) (factor ?: BigDecimal.ONE) else BigDecimal.ONE
        val otherItemsConsumedBaseQty = uiState.value.cartItems
            .filter { it.productId == currentItem.productId && it.cartItemId != cartItemId }
            .fold(BigDecimal.ZERO) { acc, item -> acc.add(item.equivalentBaseQuantityBigDecimal) }
        val newThisItemBaseQty = currentItem.quantity.multiply(newFactor)
        val totalNeeded = otherItemsConsumedBaseQty.add(newThisItemBaseQty)

        if (enforcesLocalStock() && product != null && totalNeeded > product.stockQty) {
            val sisa = product.stockQty.subtract(otherItemsConsumedBaseQty).coerceAtLeast(BigDecimal.ZERO)
            setError(
                UiText.DynamicString(
                    "Stok ${currentItem.productName} tidak cukup untuk beralih satuan (tersedia ${sisa.stripTrailingZeros().toPlainString()} ${currentItem.baseUnitName})."
                )
            )
            return
        }

        if (!allowChange()) return

        val targetCartItemId = if (toSecondary) "${currentItem.productId}__sec" else currentItem.productId
        val newUnitPrice = if (toSecondary) {
            currentItem.baseUnitPrice.multiply(factor ?: BigDecimal.ONE)
        } else {
            currentItem.baseUnitPrice
        }
        val newUnitName = if (toSecondary) {
            currentItem.secondaryUnitName?.ifBlank { "Satuan 2" } ?: "Satuan 2"
        } else {
            currentItem.baseUnitName
        }

        uiState.update { state ->
            val existingTarget = state.cartItems.firstOrNull { it.cartItemId == targetCartItemId }
            val updatedItems = if (existingTarget != null) {
                state.cartItems
                    .filterNot { it.cartItemId == cartItemId }
                    .map { item ->
                        if (item.cartItemId == targetCartItemId) {
                            item.copy(quantity = (item.quantity + currentItem.quantity).asCartQuantity())
                        } else {
                            item
                        }
                    }
            } else {
                state.cartItems.map { item ->
                    if (item.cartItemId == cartItemId) {
                        item.copy(
                            cartItemId = targetCartItemId,
                            unitPrice = newUnitPrice,
                            unitName = newUnitName,
                            isSecondaryUnit = toSecondary,
                            discountRequest = null,
                            hasManualDiscountOverride = false,
                            isMasterDiscountApplied = false,
                        )
                    } else {
                        item
                    }
                }
            }

            state.withCart(updatedItems)
        }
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
