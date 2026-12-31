package id.dagara.app.ui.checkout

import java.math.BigDecimal

/**
 * Satu-satunya aturan menjual melebihi stok: dilarang, saat online maupun offline. Batasnya stok terakhir di HP, yang sudah
 * dikurangi penjualan yang belum terkirim. Bila pemilik kelak boleh memilih (dilarang, ditanya dulu, boleh), cukup diubah di sini.
 */
internal object StockLimit {
    /** Paling banyak yang boleh dijual dalam satuan dasar; `null` = stoknya belum pernah dicatat, jadi HP tidak membatasi. */
    fun of(product: Product): BigDecimal? = product.stockQty.coerceAtLeast(BigDecimal.ZERO).takeIf { product.isStockKnown }

    /** Batas saat barang ditambahkan. Server menolak barang tanpa catatan stok, jadi saat online barang itu dianggap habis. */
    fun toAdd(product: Product, isOffline: Boolean): BigDecimal? = of(product) ?: BigDecimal.ZERO.takeIf { !isOffline }

    /** [needed]: jumlah semua satuan barang ini, dalam satuan dasar. */
    fun isExceeded(product: Product, needed: BigDecimal): Boolean = of(product)?.let { needed > it } == true
}

/** Barang pertama di keranjang yang jumlah semua satuannya melebihi stok. Barang nonaktif punya penolakannya sendiri. */
internal fun CheckoutUiState.firstStockShortage(
    find: (productId: String) -> Product? = { id -> cartProducts[id]?.takeIf { it.isActive }?.product },
): Product? = soldBaseQuantities(cartItems).firstNotNullOfOrNull { (productId, needed) ->
    find(productId)?.takeIf { StockLimit.isExceeded(it, needed) }
}
