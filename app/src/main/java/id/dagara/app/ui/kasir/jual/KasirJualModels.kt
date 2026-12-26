package id.dagara.app.ui.kasir.jual

import androidx.compose.runtime.Immutable
import id.dagara.app.data.sync.catalog.DeltaSyncPolicy
import id.dagara.app.ui.checkout.CartItem
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.PosCatalogUiState
import id.dagara.app.ui.checkout.Product
import id.dagara.app.ui.checkout.productKindCount
import id.dagara.app.ui.checkout.toQuantityText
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
internal data class CartProblem(val productId: String, val message: String)

/**
 * Barang yang sudah dinonaktifkan pemilik, dan barang yang jumlahnya melebihi stok. Saat offline stok di HP bukan
 * patokan, jadi hanya yang nonaktif yang menghalangi. Barang yang datanya belum dikenal HP diperiksa oleh server.
 */
internal fun CheckoutUiState.cartProblems(): List<CartProblem> =
    cartItems.groupBy { it.productId }.mapNotNull { (productId, rows) ->
        val known = cartProducts[productId] ?: return@mapNotNull null
        val name = rows.first().productName
        val needed = rows.fold(BigDecimal.ZERO) { total, row -> total + row.equivalentBaseQuantityBigDecimal }
        val stock = known.product.stockQty
        when {
            !known.isActive -> CartProblem(productId, "$name sudah tidak dijual. Hapus dari keranjang.")
            isOfflineMode || !known.isStockKnown || needed <= stock -> null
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

/** Bilah bawah Kasir di HP; di tablet isinya sama di kaki panel keranjang. */
@Immutable
internal sealed interface KasirPayBar {
    data object Hidden : KasirPayBar

    data class NeedShift(val canOpen: Boolean) : KasirPayBar

    data class Pay(
        val kindCount: Int,
        val total: BigDecimal,
        val problem: String?,
        val isPayEnabled: Boolean,
        /** Pesanan ini belum pasti tersimpan: tombolnya memeriksa ke server, bukan membayar lagi. */
        val isUncertain: Boolean,
        val isBusy: Boolean,
    ) : KasirPayBar
}

/** Totalnya selalu [CheckoutUiState.finalTotal], angka yang sama dengan Keranjang dan Pembayaran. */
internal fun CheckoutUiState.payBar(): KasirPayBar {
    if (!hasActiveCashSession && !isCashSessionLoading) return KasirPayBar.NeedShift(canOpenCashSession)
    if (cartItems.isEmpty()) return KasirPayBar.Hidden
    val isBusy = isLoading || (hasAmbiguousCheckout && checkingOrderId == activeOrderId)
    // Pesanan yang belum pasti sudah terkirim; stok sekarang tidak lagi menentukan.
    val problem = if (hasAmbiguousCheckout) null else cartProblems().summary()
    return KasirPayBar.Pay(
        kindCount = cartItems.productKindCount(),
        total = finalTotal,
        problem = problem,
        isPayEnabled = hasActiveCashSession && !isBusy && problem == null,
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

/** "Stok 40", atau "Habis" bila tidak bisa dijual. Saat offline stok 0 tetap bisa dijual. */
internal fun Product.stockText(isOffline: Boolean): String =
    if (stockLevel() == StockLevel.EMPTY && !isOffline) "Habis" else "Stok ${stockQty.toQuantityText()}"

/** Tulisan umur data; hanya tampil bila HP offline atau sinkron terakhir gagal. */
internal fun PosCatalogUiState.freshnessText(isOffline: Boolean, now: Instant, zone: ZoneId): String? {
    if (!isLocal || syncedAt == null || !(isOffline || refreshFailed)) return null
    val synced = syncedAt.atZone(zone)
    val isToday = synced.toLocalDate() == now.atZone(zone).toLocalDate()
    return "Harga dan stok per " + if (isToday) synced.format(TimeFormat) else synced.format(DateTimeFormat)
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
