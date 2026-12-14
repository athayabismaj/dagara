package id.dagara.app.ui.checkout

import java.math.BigDecimal

/** Qty dasar terjual per produk dari keranjang (satuan sekunder dikonversi dengan faktornya). */
internal fun soldBaseQuantities(items: List<CartItem>): Map<String, BigDecimal> =
    items.groupBy { it.productId }.mapValues { (_, lines) ->
        lines.fold(BigDecimal.ZERO) { acc, line -> acc.add(line.equivalentBaseQuantityBigDecimal) }
    }

/**
 * Kurangi stok tampilan POS segera setelah checkout. Boleh negatif saat offline (server yang
 * memutuskan konflik stok lewat IN_REVIEW); tampilan menahan di 0 dengan tanda peringatan.
 */
internal fun List<Product>.withSoldStockDeducted(sold: Map<String, BigDecimal>): List<Product> {
    if (sold.isEmpty()) return this
    return map { product ->
        val qty = sold[product.productId] ?: return@map product
        product.copy(stockQty = product.stockQty.subtract(qty))
    }
}
