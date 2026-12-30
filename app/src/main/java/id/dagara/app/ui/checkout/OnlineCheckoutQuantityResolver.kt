package id.dagara.app.ui.checkout

import id.dagara.app.data.local.checkout.exceedsMaxBaseQuantityScale
import id.dagara.app.data.local.checkout.hasTooPreciseUnitFactor
import id.dagara.app.data.local.checkout.normalizeExactDecimal
import id.dagara.app.data.local.checkout.secondUnitNotSellable
import id.dagara.app.data.model.CheckoutDiscount
import id.dagara.app.data.model.CheckoutPaymentLine
import id.dagara.app.data.model.CheckoutSubmitItem
import java.math.BigDecimal
import java.time.LocalDate

sealed interface OnlineCheckoutItemsResult {
    data class Success(val items: List<CheckoutSubmitItem>) : OnlineCheckoutItemsResult
    data class Error(val message: String) : OnlineCheckoutItemsResult
}

/**
 * Baris keranjang → item `/sales/checkout[/preview]`: qty dalam satuan yang dipilih kasir dan
 * `unitId` satuan sekunder (null = satuan dasar). Produk sama boleh 2 baris bila satuannya beda;
 * server menghitung tier dari total qty dasar per produk.
 */
internal fun resolveOnlineCheckoutItems(cartItems: List<CartItem>): OnlineCheckoutItemsResult {
    val seenProductUnits = mutableSetOf<Pair<String, Boolean>>()
    val resolvedItems = mutableListOf<CheckoutSubmitItem>()

    for (item in cartItems) {
        val secondary = item.isSecondaryUnit
        if (!seenProductUnits.add(item.productId.trim().lowercase() to secondary)) {
            return OnlineCheckoutItemsResult.Error(
                "Satu barang dengan satuan yang sama tidak boleh dua baris di keranjang."
            )
        }
        val unitId = if (secondary) {
            val factor = item.secondaryUnitFactor?.takeIf { it > BigDecimal.ZERO }
            item.secondaryUnitId?.trim()?.takeIf { it.isNotEmpty() && factor != null }
                ?: return OnlineCheckoutItemsResult.Error(
                    "Satuan kedua ${item.productName} belum ada. Muat ulang daftar produk."
                )
        } else {
            null
        }
        val qty = normalizeExactDecimal(item.quantity)
        if (qty <= BigDecimal.ZERO) {
            return OnlineCheckoutItemsResult.Error("Jumlah ${item.productName} belum benar.")
        }
        if (qty.scale() > CART_QUANTITY_SCALE) {
            return OnlineCheckoutItemsResult.Error("Jumlah ${item.productName} maksimal 2 angka di belakang koma.")
        }
        val baseQty = normalizeExactDecimal(qty.multiply(item.unitFactor))
        if (exceedsMaxBaseQuantityScale(baseQty)) {
            if (hasTooPreciseUnitFactor(item.unitFactor)) {
                return OnlineCheckoutItemsResult.Error(secondUnitNotSellable(item.productName))
            }
            return OnlineCheckoutItemsResult.Error(
                "Jumlah ${item.productName} paling banyak 2 angka di belakang koma. Ubah jumlahnya."
            )
        }

        resolvedItems += CheckoutSubmitItem(
            productId = item.productId,
            quantity = qty,
            // Diskon katalog diterapkan server (discountSource CATALOG); mengirimnya sebagai diskon
            // manual akan salah dihitung sebagai override kasir dan memicu persetujuan owner.
            discountRequest = CartPricing.manualDiscountOf(item),
            note = item.note,
            unitId = unitId,
        )
    }

    return OnlineCheckoutItemsResult.Success(resolvedItems)
}

internal fun buildOnlineCheckoutIdempotencyFingerprint(
    items: List<CartItem>,
    paymentMethod: PaymentMethod,
    amountPaid: BigDecimal,
    paymentLines: List<CheckoutPaymentLine>?,
    customerId: String?,
    notes: String?,
    transactionDiscount: CheckoutDiscount?,
    checkoutAttemptId: String?,
    managerApprovalId: String?,
    dueDate: LocalDate? = null,
): String = buildString {
    append(paymentMethod.apiValue()).append('|').append(amountPaid.toPlainString()).append('|')
    paymentLines.orEmpty().forEach { line ->
        append(line.method).append(':').append(line.amount).append(':').append(line.reference.orEmpty()).append(',')
    }
    append('|')
    append(customerId.orEmpty()).append('|').append(notes.orEmpty()).append('|')
    append(checkoutAttemptId.orEmpty()).append('|').append(managerApprovalId.orEmpty()).append('|')
    append(transactionDiscount.fingerprintPart()).append('|')
    dueDate?.let { append(it).append('|') }
    items.sortedBy(CartItem::cartItemId).forEach { item ->
        append(item.cartItemId).append(':').append(item.quantity.asCartQuantity().toPlainString()).append(':')
            .append(item.discountRequest.fingerprintPart()).append(':')
            .append(item.isSecondaryUnit).append(':')
            .append(item.secondaryUnitFactor?.let(::normalizeExactDecimal)?.toPlainString().orEmpty()).append(':')
            .append(item.note.orEmpty()).append(';')
    }
}

private fun CheckoutDiscount?.fingerprintPart(): String = this?.let { discount ->
    "${discount.type.name}:${discount.value.stripTrailingZeros().toPlainString()}"
}.orEmpty()
