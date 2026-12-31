package id.dagara.app.ui.kasir.jual

import androidx.compose.runtime.Immutable
import id.dagara.app.data.sync.catalog.DeltaSyncPolicy
import id.dagara.app.ui.checkout.CartItem
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.PosCatalogUiState
import id.dagara.app.ui.checkout.Product
import id.dagara.app.ui.checkout.StockLimit
import id.dagara.app.ui.checkout.productKindCount
import id.dagara.app.ui.checkout.toQuantityText
import id.dagara.app.ui.transaksi.barangmasuk.parseInstant
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Jumlah satu produk di keranjang: [circleText] di lingkaran kartu, [amountText] lengkap dengan satuannya. */
@Immutable
internal data class CartBadge(val circleText: String, val amountText: String) {
    val description: String get() = "Di keranjang: ${amountText.replace(" + ", " dan ")}"
}

/** Satu produk bisa punya dua baris (satuan dasar dan satuan kedua); keduanya ditulis, tidak dijumlahkan. */
internal fun cartBadges(items: List<CartItem>): Map<String, CartBadge> =
    items.groupBy { it.productId }.mapValues { (_, rows) ->
        val parts = rows.sortedBy { it.isSecondaryUnit }
        CartBadge(
            circleText = parts.joinToString(" + ") { row ->
                if (row.isSecondaryUnit) row.amountWithUnit() else row.quantity.toQuantityText()
            },
            amountText = parts.joinToString(" + ") { it.amountWithUnit() },
        )
    }

private fun CartItem.amountWithUnit(): String = "${quantity.toQuantityText()} ${unitName.lowercase(IndonesianLocale)}".trim()

/** Barang di keranjang yang tidak bisa dibayar sebelum diperbaiki. */
@Immutable
internal data class CartProblem(val productId: String, val message: String, val isShortage: Boolean = true)

/**
 * Barang yang sudah dinonaktifkan pemilik, dan barang yang jumlahnya melebihi [StockLimit], juga saat offline. Barang yang
 * datanya belum dikenal HP diperiksa oleh server.
 */
internal fun CheckoutUiState.cartProblems(): List<CartProblem> =
    cartItems.groupBy { it.productId }.mapNotNull { (productId, rows) ->
        val known = cartProducts[productId] ?: return@mapNotNull null
        val name = rows.first().productName
        val needed = rows.fold(BigDecimal.ZERO) { total, row -> total + row.equivalentBaseQuantityBigDecimal }
        val stock = known.product.stockQty
        when {
            !known.isActive -> CartProblem(productId, "$name sudah tidak dijual. Hapus dari keranjang.", isShortage = false)
            !StockLimit.isExceeded(known.product, needed) -> null
            stock.signum() <= 0 -> CartProblem(productId, "Stok $name habis. Hapus dari keranjang.")
            else -> CartProblem(
                productId,
                "Stok $name tinggal ${stock.toQuantityText()} ${known.product.unitName.lowercase(IndonesianLocale)}".trim() +
                    ". Kurangi jumlahnya.",
            )
        }
    }

/** Satu kalimat untuk semua masalah, atau `null` bila keranjang bisa dibayar. */
internal fun List<CartProblem>.summary(): String? = when (size) {
    0 -> null
    1 -> first().message
    else -> "${first().message} Ada ${size - 1} barang lain yang juga bermasalah."
}

/** Tulisan pendek pengganti total di kaki Keranjang; rinciannya ada di kartu barangnya. */
internal fun List<CartProblem>.shortLabel(): String? = when {
    isEmpty() -> null
    all { it.isShortage } -> "Stok $size barang kurang"
    else -> "$size barang perlu diperbaiki"
}

/** Bilah bawah Kasir di HP; di tablet isinya sama di kaki panel keranjang. */
@Immutable
internal sealed interface KasirPayBar {
    data object Hidden : KasirPayBar

    data class NeedShift(
        val canOpen: Boolean,
        /** Siapa yang menutup shift sebelumnya dan kapan; `null` bila bukan orang lain. */
        val closedText: String? = null,
        val hasCart: Boolean = false,
    ) : KasirPayBar

    data class Pay(
        val kindCount: Int,
        val total: BigDecimal,
        val problem: String?,
        val isPayEnabled: Boolean,
        /** Pesanan ini belum pasti tersimpan: tombolnya memeriksa ke server, bukan membayar lagi. */
        val isUncertain: Boolean,
        val isBusy: Boolean,
        val problemLabel: String? = null,
    ) : KasirPayBar
}

internal fun CheckoutUiState.needShift() = KasirPayBar.NeedShift(canOpenCashSession, shiftClosedText, hasCart = cartItems.isNotEmpty())

/** Totalnya selalu [CheckoutUiState.finalTotal], angka yang sama dengan Keranjang dan Pembayaran. */
internal fun CheckoutUiState.payBar(): KasirPayBar {
    if (!hasActiveCashSession && !isCashSessionLoading) return needShift()
    if (cartItems.isEmpty()) return KasirPayBar.Hidden
    val isBusy = isLoading || isApprovalLoading || (hasAmbiguousCheckout && checkingOrderId == activeOrderId)
    // Pesanan yang belum pasti sudah terkirim; stok sekarang tidak lagi menentukan.
    val problems = if (hasAmbiguousCheckout) emptyList() else cartProblems()
    return KasirPayBar.Pay(
        kindCount = cartItems.productKindCount(),
        total = finalTotal,
        problem = problems.summary(),
        problemLabel = problems.shortLabel(),
        isPayEnabled = hasActiveCashSession && !isBusy && problems.isEmpty(),
        isUncertain = hasAmbiguousCheckout,
        isBusy = isBusy,
    )
}

internal enum class StockLevel { AVAILABLE, LOW, EMPTY }

internal fun Product.stockLevel(): StockLevel = when {
    stockQty.signum() <= 0 -> StockLevel.EMPTY
    minStock.signum() > 0 && stockQty <= minStock -> StockLevel.LOW
    else -> StockLevel.AVAILABLE
}

internal fun Product.isSoldOut(isOffline: Boolean): Boolean = StockLimit.toAdd(this, isOffline)?.signum() == 0

/** "Stok 40", atau "Habis" bila tidak bisa dijual. Barang yang stoknya belum pernah dicatat tetap bisa dijual saat offline. */
internal fun Product.stockText(isOffline: Boolean): String =
    if (isSoldOut(isOffline)) "Habis" else "Stok ${stockQty.coerceAtLeast(BigDecimal.ZERO).toQuantityText()}"

/** Tulisan umur data; hanya tampil bila HP offline atau sinkron terakhir gagal. */
internal fun PosCatalogUiState.freshnessText(isOffline: Boolean, now: Instant, zone: ZoneId): String? {
    if (!isLocal || syncedAt == null || !(isOffline || refreshFailed)) return null
    return "Harga dan stok per ${syncedAt.shortTimeText(now, zone)}"
}

/** "09.12" untuk hari ini, "18 Des, 09.12" untuk hari lain. */
internal fun Instant.shortTimeText(now: Instant, zone: ZoneId): String {
    val time = atZone(zone)
    return if (time.toLocalDate() == now.atZone(zone).toLocalDate()) time.format(TimeFormat) else time.format(DateTimeFormat)
}

/** Tanggal shift yang dibuka sebelum hari ini dan belum ditutup, mis. "18 Des". */
internal fun CheckoutUiState.unclosedShiftDate(now: Instant, zone: ZoneId): String? {
    if (!hasActiveCashSession) return null
    val opened = activeCashSession?.openedAt?.toLocalDateOrNull(zone) ?: return null
    return opened.takeIf { it < now.atZone(zone).toLocalDate() }?.format(DateFormat)
}

private fun String.toLocalDateOrNull(zone: ZoneId): LocalDate? =
    DeltaSyncPolicy.parseInstant(this)?.atZone(zone)?.toLocalDate()
        ?: runCatching { LocalDateTime.parse(trim()).toLocalDate() }.getOrNull()

private val IndonesianLocale: Locale = Locale.forLanguageTag("id-ID")
private val ShortMonths = listOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")
private val TimeFormat = DateTimeFormatter.ofPattern("HH.mm", IndonesianLocale)

// Nama bulan ditulis sendiri karena singkatannya berbeda antarversi Android.
private val DateFormat = java.time.format.DateTimeFormatterBuilder()
    .appendPattern("d ")
    .appendText(java.time.temporal.ChronoField.MONTH_OF_YEAR, ShortMonths.withIndex().associate { (it.index + 1L) to it.value })
    .toFormatter(IndonesianLocale)
private val DateTimeFormat = java.time.format.DateTimeFormatterBuilder()
    .append(DateFormat).appendPattern(", HH.mm").toFormatter(IndonesianLocale)
