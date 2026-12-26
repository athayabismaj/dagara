package id.dagara.app.ui.checkout

import id.dagara.app.data.local.database.ProductLocalDataSource
import id.dagara.app.data.local.entity.LocalProductEntity
import id.dagara.app.data.repository.v1.toProductStock
import java.math.BigDecimal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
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
    private val clockMillis: () -> Long,
) {
    private val remembered = mutableMapOf<String, Product>()

    fun remember(product: Product) {
        remembered[product.productId] = product
    }

    fun find(productId: String): Product? = uiState.value.run {
        cartProducts[productId]?.takeIf { it.isStockKnown }?.product
            ?: products.firstOrNull { it.productId == productId }
            ?: remembered[productId]
    }

    /**
     * Ikuti katalog untuk barang di keranjang dan di daftar parkir. Harganya ikut disamakan begitu salinan katalog di HP lengkap;
     * sebelum itu isinya bisa lebih lama daripada produk yang baru saja diambil dari server.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun startObserving(scope: CoroutineScope) {
        val source = productLocalDataSource ?: return
        scope.launch {
            val live = uiState.map { it.orderedProductIds() }.distinctUntilChanged()
                .flatMapLatest { ids -> if (ids.isEmpty()) flowOf(emptyList()) else source.observeByServerIds(ids) }
            // Pesanan yang tadinya terkunci atau sedang dikirim disamakan begitu dilepas.
            val adjustable = uiState.map { Triple(it.catalog.isLocal, it.isLoading, it.uncertainOrderIds) }.distinctUntilChanged()
            combine(live, adjustable) { rows, _ -> rows.toCartProducts() }.collect(::apply)
        }
    }

    /** Baca sekarang juga, tanpa menunggu pemberitahuan perubahan dari basis data. */
    suspend fun reload() {
        val ids = uiState.value.orderedProductIds()
        if (ids.isNotEmpty()) productLocalDataSource?.observeByServerIds(ids)?.first()?.let { apply(it.toCartProducts()) }
    }

    private fun apply(live: Map<String, CartProduct>) = uiState.update { state ->
        val known = if (state.cartProducts == live) state else state.copy(cartProducts = live)
        if (known.catalog.isLocal) known.withLatestPrices(live.filterValues { it.isActive }, storeDate(clockMillis())) else known
    }
}

private fun CheckoutUiState.orderedProductIds(): List<String> =
    (cartItems + heldCarts.flatMap { it.items }).map { it.productId }.distinct().sorted()

/** Data terbaru satu barang keranjang menurut katalog di HP. */
data class CartProduct(
    val product: Product,
    val isActive: Boolean,
    /** `false` bila stoknya belum pernah diterima, supaya angka 0 bawaan tidak dianggap stok habis. */
    val isStockKnown: Boolean = true,
)

private fun List<LocalProductEntity>.toCartProducts(): Map<String, CartProduct> =
    filter { it.serverId != null }.associate { it.serverId.orEmpty() to it.toCartProduct() }

internal fun LocalProductEntity.toCartProduct() = CartProduct(
    product = toProductStock().toCheckoutProduct(),
    isActive = isActive && deletedAt == null,
    isStockKnown = stockUpdatedAt != null || stock.toBigDecimal().compareTo(BigDecimal.ZERO) != 0,
)
