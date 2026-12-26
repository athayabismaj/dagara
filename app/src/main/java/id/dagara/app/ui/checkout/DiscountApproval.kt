package id.dagara.app.ui.checkout

import id.dagara.app.data.model.CheckoutDiscount
import id.dagara.app.data.model.DiscountType
import id.dagara.app.data.model.ManagerApprovalGrant
import id.dagara.app.ui.checkout.controller.withTransactionDiscount
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime

/** Yang didiskon: satu baris barang atau seluruh nota. */
sealed interface DiscountTarget {
    data class Item(val cartItemId: String) : DiscountTarget
    data object Nota : DiscountTarget
}

/** Lembar diskon yang sedang terbuka. [error] adalah sebab diskonnya belum bisa dipasang. */
data class DiscountSheet(val target: DiscountTarget, val initial: CheckoutDiscount? = null, val error: String? = null)

data class DiscountChange(val target: DiscountTarget, val discount: CheckoutDiscount?)

/**
 * Persetujuan pemilik untuk isi keranjang [fingerprint]. Hanya ada di memori: tidak masuk draf, dan gugur begitu barang,
 * jumlah, satuan, harga, diskon, atau pelanggan berubah. Cara bayar tidak ikut, sama seperti sidik di server.
 */
data class DiscountApproval(
    val attemptId: String,
    val approvalId: String,
    val fingerprint: String,
    val expiresAtMillis: Long,
)

/** Persetujuan yang sedang diminta. [change] kosong berarti diskon yang sudah ada di keranjang. */
data class DiscountApprovalRequest(
    val attemptId: String,
    val attemptExpiresAt: String,
    val fingerprint: String,
    val change: DiscountChange?,
    val opensPayment: Boolean,
    val title: String,
    val subject: String,
    val amount: Long,
    val limitPct: BigDecimal,
)

internal val CheckoutUiState.discountFingerprint: String? get() = localPricing?.discountFingerprint

internal fun CheckoutUiState.validApproval(nowMillis: Long): DiscountApproval? =
    discountApproval?.takeIf { it.fingerprint == discountFingerprint && nowMillis < it.expiresAtMillis }

/** Perkiraan HP; keputusan akhirnya dari pratinjau server. */
internal fun CheckoutUiState.needsApproval(nowMillis: Long): Boolean =
    localPricing?.approvalRequired == true && validApproval(nowMillis) == null

/** Pratinjau server minta izin pemilik, dan belum ada izin untuk isi keranjang ini. */
internal val CheckoutUiState.isAwaitingApproval: Boolean
    get() = checkoutPreview?.approvalRequired == true && discountApproval?.fingerprint != discountFingerprint

internal fun CheckoutUiState.hasManualDiscount(): Boolean = OfflineCheckoutPayloadPlanner.hasManualDiscount(this)

internal fun CartItem.withManualDiscount(discount: CheckoutDiscount?): CartItem = copy(
    discountRequest = discount,
    hasManualDiscountOverride = true,
    isMasterDiscountApplied = false,
    notice = null,
)

internal fun CheckoutUiState.withDiscountChange(change: DiscountChange): CheckoutUiState = when (val target = change.target) {
    DiscountTarget.Nota -> withTransactionDiscount(change.discount)
    is DiscountTarget.Item -> recalculateCheckoutState(
        items = cartItems.map { if (it.cartItemId == target.cartItemId) it.withManualDiscount(change.discount) else it },
        discount = transactionDiscount,
    )
}

/**
 * Sisa rupiah yang masih boleh didiskon tanpa pemilik untuk [target]. Batas toko berlaku untuk seluruh nota, jadi diskon manual
 * lain yang sudah ada mengurangi sisanya.
 */
internal fun CheckoutUiState.remainingDiscountWithoutApproval(target: DiscountTarget): Long {
    val others = withDiscountChange(DiscountChange(target, null)).localPricing ?: return 0L
    val allowed = BigDecimal.valueOf(others.grossSubtotal).multiply(cashierDiscountLimitPct)
        .divide(BigDecimal("100"), 0, RoundingMode.DOWN).toLong()
    return (allowed - others.manualDiscountTotal).coerceAtLeast(0L)
}

/** Nilai yang didiskon untuk [target], sebelum diskonnya. */
internal fun CheckoutUiState.discountBase(target: DiscountTarget): Long {
    val pricing = localPricing ?: return 0L
    return when (target) {
        DiscountTarget.Nota -> pricing.grossSubtotal - pricing.itemDiscountTotal
        is DiscountTarget.Item ->
            cartItems.indexOfFirst { it.cartItemId == target.cartItemId }.takeIf { it >= 0 }?.let { pricing.items[it].grossAmount } ?: 0L
    }
}

/** Potongan manual yang sedang berlaku untuk [target]. */
internal fun CheckoutUiState.manualDiscountAmount(target: DiscountTarget): Long {
    val pricing = localPricing ?: return 0L
    return when (target) {
        DiscountTarget.Nota -> pricing.transactionDiscountAmount
        is DiscountTarget.Item ->
            cartItems.indexOfFirst { it.cartItemId == target.cartItemId }.takeIf { it >= 0 }?.let { pricing.items[it].manualDiscountAmt } ?: 0L
    }
}

internal fun CheckoutUiState.discountOf(target: DiscountTarget): CheckoutDiscount? = when (target) {
    DiscountTarget.Nota -> transactionDiscount
    is DiscountTarget.Item -> cartItems.firstOrNull { it.cartItemId == target.cartItemId }?.let(CartPricing::manualDiscountOf)
}

/** "Diskon 15%" atau "Potongan harga". */
internal fun CheckoutDiscount.label(): String =
    if (type == DiscountType.PERCENTAGE) "Diskon ${value.toQuantityText()}%" else "Potongan harga"

/**
 * Batas waktu menurut jam HP. Lamanya dihitung dari waktu di jawaban server, jadi jam HP yang salah tidak membuat persetujuan
 * langsung dianggap kedaluwarsa. Yang lebih dulu habis, izin pemilik atau pratinjaunya, yang dipakai.
 */
internal fun approvalExpiry(grant: ManagerApprovalGrant, attemptExpiresAt: String, nowMillis: Long): Long {
    val issued = parseInstant(grant.createdAt)
    val ends = listOfNotNull(parseInstant(grant.expiresAt), parseInstant(attemptExpiresAt))
    if (issued == null || ends.isEmpty()) return nowMillis + DEFAULT_APPROVAL_MILLIS
    return nowMillis + Duration.between(issued, ends.min()).toMillis()
}

private fun parseInstant(text: String): Instant? = runCatching { OffsetDateTime.parse(text).toInstant() }.getOrNull()

private const val DEFAULT_APPROVAL_MILLIS = 5 * 60_000L
