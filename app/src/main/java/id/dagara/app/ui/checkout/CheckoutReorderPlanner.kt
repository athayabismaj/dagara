package id.dagara.app.ui.checkout

import id.dagara.app.data.model.CashTransactionItem
import id.dagara.app.ui.checkout.controller.plusRow
import java.math.BigDecimal

data class ReorderResolvedProduct(
    val product: Product,
    val isActive: Boolean = true,
)

data class CheckoutReorderPlan(
    val items: List<CartItem>,
    val skippedItems: List<String> = emptyList(),
    val adjustedItems: List<String> = emptyList(),
    val priceUpdatedItems: List<String> = emptyList(),
    /** Ada barang yang dilewati atau dikurangi karena stoknya. */
    val isStockShort: Boolean = false,
) {
    /** Kalimat untuk setiap barang yang tidak dimuat atau jumlahnya berubah. */
    val problems: List<String> get() = skippedItems + adjustedItems
}

internal fun buildCheckoutReorderPlan(
    transactionItems: List<CashTransactionItem>,
    resolvedProducts: Map<String, ReorderResolvedProduct>,
    /** Harga RAB per produk dan satuan; kosong untuk beli lagi dari nota. */
    quotationPrices: Map<Pair<String, String>, QuotationLinePrice> = emptyMap(),
    isOffline: Boolean = false,
): CheckoutReorderPlan {
    if (transactionItems.isEmpty()) {
        return CheckoutReorderPlan(items = emptyList())
    }

    val remainingStockByProduct = mutableMapOf<String, BigDecimal?>()
    var isStockShort = false
    val resultItems = mutableListOf<CartItem>()
    val skipped = mutableListOf<String>()
    val adjusted = mutableListOf<String>()
    val priceUpdated = mutableListOf<String>()
    val seenCartIds = mutableSetOf<String>()

    transactionItems.forEachIndexed { index, txItem ->
        val displayName = txItem.productName.ifBlank { "Produk" }
        val resolved = resolvedProducts[txItem.productId]
        if (resolved == null) {
            skipped += "$displayName: sudah tidak ada, tidak dimuat"
            return@forEachIndexed
        }
        if (!resolved.isActive) {
            skipped += "${resolved.product.name}: nonaktif, tidak dimuat"
            return@forEachIndexed
        }

        val product = resolved.product
        val availableStock = remainingStockByProduct.getOrPut(product.productId) {
            StockLimit.toAdd(product, isOffline)
        }
        val secondaryFactor = product.secondaryUnitFactor?.takeIf {
            it > BigDecimal.ONE && !product.secondaryUnitId.isNullOrBlank() && txItem.unitId == product.secondaryUnitId
        }
        val isSecondary = secondaryFactor != null
        val unitFactor = secondaryFactor ?: BigDecimal.ONE
        val requestedQty = txItem.quantity.takeIf { it.signum() > 0 }?.asCartQuantity() ?: BigDecimal.ONE
        val acceptedQty = if (availableStock == null) requestedQty else fitQuantityToStock(requestedQty, availableStock, unitFactor)
        if (acceptedQty < requestedQty) isStockShort = true
        if (acceptedQty.signum() <= 0) {
            skipped += "${product.name}: stok habis, tidak dimuat"
            return@forEachIndexed
        }

        if (acceptedQty < requestedQty) {
            val unit = txItem.unitName.orEmpty().trim()
            adjusted += "${product.name}: ${requestedQty.toQuantityText()} → ${"${acceptedQty.toQuantityText()} $unit".trim()} (stok tidak cukup)"
        }
        remainingStockByProduct[product.productId] = availableStock?.subtract(acceptedQty.multiply(unitFactor))

        val quotedPrice = quotationPrices[txItem.productId to txItem.unitId]?.copy(isSecondaryUnit = isSecondary)
        val catalogUnitPrice = product.unitPrice.unitPriceFor(unitFactor)
        if (quotedPrice == null && txItem.priceAtTransaction.compareTo(catalogUnitPrice) != 0) {
            priceUpdated += product.name
        }

        val cleanNote = txItem.note?.trim()?.takeIf { it.isNotBlank() }
        val existingSameIdx = resultItems.indexOfFirst {
            // Server menolak pasangan produk+satuan ganda: gabungkan baris walau catatannya beda.
            it.productId == product.productId && it.isSecondaryUnit == isSecondary
        }
        if (existingSameIdx >= 0) {
            val prev = resultItems[existingSameIdx]
            val mergedNote = listOfNotNull(prev.note, cleanNote).distinct().joinToString("; ").takeIf(String::isNotBlank)
            resultItems[existingSameIdx] = prev.copy(quantity = (prev.quantity + acceptedQty).asCartQuantity(), note = mergedNote)
        } else {
            val cartItemId = if (isSecondary) "${product.productId}__sec" else product.productId
            val candidateId = if (seenCartIds.add(cartItemId)) {
                cartItemId
            } else {
                "${product.productId}__reorder_$index"
            }
            seenCartIds.add(candidateId)
            resultItems += CartItem(
                productId = product.productId,
                productName = product.name,
                unitPrice = catalogUnitPrice,
                quantity = acceptedQty,
                sku = product.sku,
                unitName = if (isSecondary) product.secondaryUnitName?.ifBlank { null } ?: "Satuan 2" else product.unitName,
                note = cleanNote,
                cartItemId = candidateId,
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
                quotationPrice = quotedPrice,
            )
        }
    }

    return CheckoutReorderPlan(
        items = resultItems,
        skippedItems = skipped.distinct(),
        adjustedItems = adjusted,
        priceUpdatedItems = priceUpdated.distinct(),
        isStockShort = isStockShort,
    )
}

internal data class MergeReorderResult(
    val items: List<CartItem>,
    val cappedItems: List<String> = emptyList(),
)

internal fun mergeReorderItemsIntoCart(
    existingItems: List<CartItem>,
    incomingItems: List<CartItem>,
    resolvedProducts: Map<String, ReorderResolvedProduct>,
    isOffline: Boolean = false,
): MergeReorderResult {
    val merged = existingItems.toMutableList()
    val capped = mutableListOf<String>()

    incomingItems.forEach { incoming ->
        val stockLimit = resolvedProducts[incoming.productId]?.product?.let { StockLimit.toAdd(it, isOffline) }
        val currentlyConsumedBase = merged
            .filter { it.productId == incoming.productId }
            .fold(BigDecimal.ZERO) { acc, item -> acc.add(item.equivalentBaseQuantityBigDecimal) }

        val addQty = if (stockLimit != null) {
            fitQuantityToStock(
                requested = incoming.quantity,
                availableBase = stockLimit.subtract(currentlyConsumedBase),
                unitFactor = incoming.secondaryUnitFactor?.takeIf { incoming.isSecondaryUnit } ?: BigDecimal.ONE,
            )
        } else {
            incoming.quantity
        }
        if (addQty.signum() <= 0) {
            capped += incoming.productName
            return@forEach
        }
        if (addQty < incoming.quantity) {
            capped += incoming.productName
        }

        val matchIdx = merged.indexOfFirst {
            it.productId == incoming.productId && it.isSecondaryUnit == incoming.isSecondaryUnit
        }
        if (matchIdx >= 0) {
            val prev = merged[matchIdx]
            merged[matchIdx] = prev.plusRow(incoming.copy(quantity = addQty)).copy(
                unitPrice = incoming.unitPrice,
                baseUnitPrice = incoming.baseUnitPrice,
                quotationPrice = incoming.quotationPrice ?: prev.quotationPrice,
            )
        } else {
            val existingIds = merged.mapTo(mutableSetOf()) { it.cartItemId }
            var cartId = incoming.cartItemId
            var suffix = 1
            while (cartId in existingIds) {
                cartId = "${incoming.productId}__merge_$suffix"
                suffix++
            }
            merged += incoming.copy(cartItemId = cartId, quantity = addQty)
        }
    }

    return MergeReorderResult(items = merged, cappedItems = capped.distinct())
}
