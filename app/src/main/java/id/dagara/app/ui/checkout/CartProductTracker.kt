package id.dagara.app.ui.checkout

import id.dagara.app.data.local.database.ProductLocalDataSource
import id.dagara.app.data.local.entity.LocalProductEntity
import id.dagara.app.data.repository.v1.toProductStock
import java.math.BigDecimal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Stok barang di keranjang, terlepas dari barang yang sedang tampil di daftar. Sumbernya katalog di HP, yang berubah setiap
 * kali stok disegarkan atau barang terjual; barang yang belum ada di sana memakai data saat dimasukkan ke keranjang.
 */
internal class CartProductTracker(
    private val uiState: MutableStateFlow<CheckoutUiState>,
    private val productLocalDataSource: ProductLocalDataSource?,
) {
    private val remembered = mutableMapOf<String, Product>()

    fun remember(product: Product) {
        remembered[product.productId] = product
    }

    fun find(productId: String): Product? = uiState.value.run {
        cartProducts[productId]?.product
            ?: products.firstOrNull { it.productId == productId }
            ?: remembered[productId]
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun startObserving(scope: CoroutineScope) {
        val source = productLocalDataSource ?: return
        scope.launch {
            uiState
                .map { state -> state.cartItems.map { it.productId }.distinct().sorted() }
                .distinctUntilChanged()
                .flatMapLatest { ids -> if (ids.isEmpty()) flowOf(emptyList()) else source.observeByServerIds(ids) }
                .collect { rows ->
                    val live = rows.mapNotNull { row -> row.toCartProductOrNull()?.let { it.product.productId to it } }.toMap()
                    uiState.update { if (it.cartProducts == live) it else it.copy(cartProducts = live) }
                }
        }
    }
}

/** Data terbaru satu barang keranjang menurut katalog di HP. */
data class CartProduct(val product: Product, val isActive: Boolean)

/** `null` bila stoknya belum pernah diterima, supaya angka 0 bawaan tidak dianggap stok habis. */
private fun LocalProductEntity.toCartProductOrNull(): CartProduct? {
    val isStockKnown = stockUpdatedAt != null || stock.toBigDecimal().compareTo(BigDecimal.ZERO) != 0
    if (serverId == null || !isStockKnown) return null
    return CartProduct(toProductStock().toCheckoutProduct(), isActive && deletedAt == null)
}
