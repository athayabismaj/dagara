package id.dagara.app.ui.checkout

import java.math.BigDecimal

/** Qty dasar terjual per produk dari keranjang (satuan sekunder dikonversi dengan faktornya). */
internal fun soldBaseQuantities(items: List<CartItem>): Map<String, BigDecimal> =
    items.groupBy { it.productId }.mapValues { (_, lines) ->
        lines.fold(BigDecimal.ZERO) { acc, line -> acc.add(line.equivalentBaseQuantityBigDecimal) }
    }

/**
 * Daftar produk setelah [items] terjual. Katalog di HP dipotong bersama penyimpanan notanya dan menyiarkan angka barunya
 * sendiri, jadi daftar yang dibaca dari sana tidak dipotong lagi di sini.
 */
internal fun CheckoutUiState.productsAfterSaleOf(items: List<CartItem>): List<Product> =
    if (catalog.isLocal) products else products.withSoldStockDeducted(soldBaseQuantities(items))

/** Kurangi stok tampilan POS segera setelah checkout. Bisa minus bila server masih punya stok yang belum sampai ke HP. */
internal fun List<Product>.withSoldStockDeducted(sold: Map<String, BigDecimal>): List<Product> {
    if (sold.isEmpty()) return this
    return map { product ->
        val qty = sold[product.productId] ?: return@map product
        product.copy(stockQty = product.stockQty.subtract(qty))
    }
}
