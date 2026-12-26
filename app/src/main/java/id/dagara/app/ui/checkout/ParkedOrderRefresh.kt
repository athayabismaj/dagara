package id.dagara.app.ui.checkout

import id.dagara.app.data.model.Customer
import id.dagara.app.data.model.CheckoutDiscount
import id.dagara.app.data.model.ProductPriceTier
import id.dagara.app.domain.pricing.PaymentType
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Perubahan dari toko yang perlu dilihat kasir di kartu barangnya. Bertahan, juga setelah aplikasi ditutup, sampai barangnya
 * diubah atau pesanannya selesai.
 */
data class CartItemNotice(
    /** Harga satuan sebelum toko mengubahnya. */
    val previousUnitPrice: BigDecimal? = null,
    /** Jumlah sebelum dikurangi karena stoknya tidak cukup. */
    val previousQuantity: BigDecimal? = null,
    /** Stok saat jumlahnya dikurangi, dalam satuan dasar. */
    val stockLeft: BigDecimal? = null,
)

/** Harga satu satuan setelah diskon toko. Diskon dari kasir ditulis terpisah. */
internal val CartItem.shownUnitPrice: BigDecimal
    get() {
        val storeDiscount = discountRequest?.value?.takeIf { isMasterDiscountApplied && quantity.signum() > 0 } ?: return unitPrice
        return unitPrice.subtract(storeDiscount.divide(quantity, 0, RoundingMode.HALF_UP)).coerceAtLeast(BigDecimal.ZERO)
    }

/** Tanggal di toko (WIB). */
internal fun storeDate(nowMillis: Long): LocalDate = Instant.ofEpochMilli(nowMillis).atZone(ZoneId.of("Asia/Jakarta")).toLocalDate()

/**
 * Samakan harga keranjang dan transaksi diparkir dengan katalog terbaru, lalu tandai yang berubah. Harga penawaran yang masih
 * berlaku tidak disentuh. Pesanan yang belum pasti atau sedang dikirim dilewati seluruhnya.
 */
internal fun CheckoutUiState.withLatestPrices(latest: Map<String, CartProduct>, today: LocalDate): CheckoutUiState {
    val parked = heldCarts.map { held ->
        if (held.id in uncertainOrderIds) return@map held
        val items = repriced(held.items, held.transactionDiscount, held.customer, latest, today)
        if (items == held.items) held else held.copy(items = items)
    }
    val refreshed = if (parked == heldCarts) this else copy(heldCarts = parked).withParkedTotalsRefreshed()
    if (hasAmbiguousCheckout || isLoading) return refreshed
    val items = repriced(cartItems, transactionDiscount, selectedCustomer, latest, today)
    return if (items == cartItems) refreshed else refreshed.withStoreChange(items)
}

/**
 * Kurangi jumlah yang melebihi stok saat pesanan dimuat lagi. Barang yang stoknya habis dibiarkan supaya tidak hilang diam-diam;
 * kasir melihatnya bertanda kurang. Saat offline stok di HP bukan patokan, jadi tidak ada yang dikurangi.
 */
internal fun CheckoutUiState.withQuantitiesFittedToStock(): CheckoutUiState {
    if (hasAmbiguousCheckout || isLoading || isOfflineMode) return this
    val left = cartProducts.filterValues { it.isStockKnown && it.isActive }.mapValues { it.value.product.stockQty }.toMutableMap()
    val items = cartItems.map { item ->
        val available = left[item.productId] ?: return@map item
        val fitting = fitQuantityToStock(item.quantity, available, item.unitFactor)
        if (fitting.signum() <= 0) return@map item
        left[item.productId] = available.subtract(fitting.multiply(item.unitFactor))
        if (fitting >= item.quantity) return@map item
        val seen = item.notice ?: CartItemNotice()
        item.copy(
            quantity = fitting,
            notice = seen.copy(
                previousQuantity = seen.previousQuantity ?: item.quantity,
                stockLeft = cartProducts[item.productId]?.product?.stockQty,
            ),
        )
    }
    return if (items == cartItems) this else withStoreChange(items)
}

/** Pengaturan toko berubah. Rincian pesanan yang belum pasti boleh terisi, tetapi total dan uang yang sudah terkirim tetap. */
internal fun CheckoutUiState.withStoreSettingsApplied(): CheckoutUiState {
    val recalculated = recalculateCheckoutState(cartItems, transactionDiscount)
    return (if (hasAmbiguousCheckout) recalculated.copy(finalTotal = finalTotal, amountPaidInput = amountPaidInput) else recalculated)
        .withParkedTotalsRefreshed()
}

/** Uang yang sudah diketik kasir tidak tertimpa; hanya isian yang memang mengikuti total ikut berubah. */
private fun CheckoutUiState.withStoreChange(items: List<CartItem>): CheckoutUiState {
    val followedTotal = amountPaidInput == recalculateCheckoutState(cartItems, transactionDiscount).amountPaidInput
    val changed = recalculateCheckoutState(items, transactionDiscount).copy(errorEvent = errorEvent)
    return if (followedTotal) changed else changed.copy(amountPaidInput = amountPaidInput)
}

private fun CheckoutUiState.repriced(
    items: List<CartItem>,
    discount: CheckoutDiscount?,
    customer: Customer?,
    latest: Map<String, CartProduct>,
    today: LocalDate,
): List<CartItem> {
    val updated = items.map { it.withCatalog(latest[it.productId]?.product, today) }
    if (updated == items) return items
    val priced = CartPricing.price(
        items = updated,
        transactionDiscount = discount,
        customerId = customer?.id,
        isContractor = customer?.isContractor == true,
        paymentType = PaymentType.PAID,
        hasCashPayment = false,
        settings = CartPricing.settingsOf(this),
    )?.items ?: return items
    return priced.zip(items) { now, before -> now.withPriceNoticeSince(before) }
}

/** Yang dibandingkan harga terlama yang belum dilihat kasir; bila harganya kembali seperti semula, tandanya hilang. */
private fun CartItem.withPriceNoticeSince(before: CartItem): CartItem {
    if (shownUnitPrice.compareTo(before.shownUnitPrice) == 0) return this
    val firstSeen = before.notice?.previousUnitPrice ?: before.shownUnitPrice
    val previous = firstSeen.takeIf { it.compareTo(shownUnitPrice) != 0 }
    val updated = (before.notice ?: CartItemNotice()).copy(previousUnitPrice = previous)
    return copy(notice = updated.takeIf { it != CartItemNotice() })
}

private fun CartItem.withCatalog(product: Product?, today: LocalDate): CartItem {
    val current = if (quotationPrice?.validUntil?.isBefore(today) == true) copy(quotationPrice = null) else this
    if (product == null || product.unitPrice.signum() <= 0) return current
    val factor = product.secondaryUnitFactor?.takeIf { it > BigDecimal.ONE } ?: secondaryUnitFactor
    val secondaryName = product.secondaryUnitName?.ifBlank { null } ?: secondaryUnitName
    val baseName = product.unitName.ifBlank { baseUnitName }
    return current.copy(
        productName = product.name.ifBlank { productName },
        sku = product.sku.ifBlank { sku },
        unitName = if (isSecondaryUnit) secondaryName ?: unitName else baseName,
        baseUnitName = baseName,
        baseUnitId = product.baseUnitId ?: baseUnitId,
        secondaryUnitId = product.secondaryUnitId ?: secondaryUnitId,
        secondaryUnitName = secondaryName,
        secondaryUnitFactor = factor.orSame(secondaryUnitFactor),
        retailBaseUnitPrice = product.unitPrice.orSame(retailBaseUnitPrice),
        contractorBaseUnitPrice = product.contractorPrice.orSame(contractorBaseUnitPrice),
        priceTiers = product.priceTiers.takeUnless { it.isSameAs(priceTiers) } ?: priceTiers,
        masterUnitDiscount = product.masterDiscount.orSame(masterUnitDiscount),
        catalogDiscountType = product.catalogDiscountType,
        catalogDiscountValue = product.catalogDiscountValue?.orSame(catalogDiscountValue),
    )
}

/** Angka yang sama dengan penulisan berbeda (70000 dan 70000.00) bukan perubahan. */
private fun <T : BigDecimal?> T.orSame(old: T): T = if (this != null && old != null && this.compareTo(old) == 0) old else this

private fun List<ProductPriceTier>.isSameAs(other: List<ProductPriceTier>): Boolean = size == other.size &&
    zip(other).all { (a, b) -> a.minQty.compareTo(b.minQty) == 0 && a.unitPrice.compareTo(b.unitPrice) == 0 }
