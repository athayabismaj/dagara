package id.dagara.app.ui.products.components

import id.dagara.app.data.model.ProductStock
import id.dagara.app.data.printer.PriceTagItem

internal data class BatchPriceTagEntry(
    val product: ProductStock,
    val copies: Int = 1,
)

internal fun toggleProductInPrintQueue(
    queue: Map<String, BatchPriceTagEntry>,
    product: ProductStock,
): Map<String, BatchPriceTagEntry> {
    return if (product.productId in queue) {
        queue - product.productId
    } else {
        queue + (product.productId to BatchPriceTagEntry(product = product, copies = 1))
    }
}

internal fun updatePrintQueueCopies(
    queue: Map<String, BatchPriceTagEntry>,
    productId: String,
    copies: Int,
): Map<String, BatchPriceTagEntry> {
    val existing = queue[productId] ?: return queue
    val clamped = copies.coerceIn(1, 50)
    return queue + (productId to existing.copy(copies = clamped))
}

internal fun selectAllProductsForPrintQueue(
    queue: Map<String, BatchPriceTagEntry>,
    products: List<ProductStock>,
): Map<String, BatchPriceTagEntry> {
    val next = queue.toMutableMap()
    products.filter { it.isActive }.forEach { product ->
        if (product.productId !in next) {
            next[product.productId] = BatchPriceTagEntry(product = product, copies = 1)
        }
    }
    return next
}

internal fun totalPrintQueueLabels(queue: Map<String, BatchPriceTagEntry>): Int =
    queue.values.sumOf { it.copies.coerceIn(1, 50) }

internal fun applyStockCopiesToPrintQueue(
    queue: Map<String, BatchPriceTagEntry>,
): Map<String, BatchPriceTagEntry> =
    queue.mapValues { (_, entry) ->
        val stockCopies = entry.product.quantity
            .setScale(0, java.math.RoundingMode.CEILING)
            .toInt()
            .coerceIn(1, 50)
        entry.copy(copies = stockCopies)
    }

internal fun toPriceTagItems(
    queue: Map<String, BatchPriceTagEntry>,
    showPrice: Boolean = true,
): List<PriceTagItem> =
    queue.values.map { entry ->
        PriceTagItem(
            productId = entry.product.productId,
            productName = entry.product.productName,
            sku = entry.product.sku,
            barcode = entry.product.sku,
            price = entry.product.priceRetail,
            unitName = entry.product.unitName.ifBlank { "Pcs" },
            copies = entry.copies.coerceIn(1, 50),
            showPrice = showPrice,
        )
    }
