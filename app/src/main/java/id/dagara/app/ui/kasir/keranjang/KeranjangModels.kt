package id.dagara.app.ui.kasir.keranjang

import androidx.compose.runtime.Immutable
import id.dagara.app.data.model.DiscountType
import id.dagara.app.data.printer.DELIVERY_FEE_OUTSIDE_TOTAL_LABEL
import id.dagara.app.domain.pricing.CalculatedItem
import id.dagara.app.domain.pricing.PricingSource
import id.dagara.app.ui.checkout.CartItem
import id.dagara.app.ui.checkout.CartPricing
import id.dagara.app.ui.checkout.CartProduct
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.DiscountTarget
import id.dagara.app.ui.checkout.discountOf
import id.dagara.app.ui.checkout.hasManualDiscount
import id.dagara.app.ui.checkout.label
import id.dagara.app.ui.checkout.manualDiscountAmount
import id.dagara.app.ui.checkout.needsApproval
import id.dagara.app.ui.checkout.shownUnitPrice
import id.dagara.app.ui.checkout.toQuantityText
import id.dagara.app.ui.checkout.validApproval
import id.dagara.app.ui.common.toRupiahText
import id.dagara.app.ui.kasir.jual.shortTimeText
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/** Hal yang perlu dilihat di satu barang. Yang [isBlocking] merah dan menahan Lanjut bayar; sisanya kuning. */
@Immutable
internal data class KeranjangAlert(val text: String, val isBlocking: Boolean = false)

@Immutable
internal data class KeranjangDiscount(val text: String, val needsApproval: Boolean)

/** Satu kartu barang, sudah menjadi tulisan. */
@Immutable
internal data class KeranjangRow(
    val cartItemId: String,
    val name: String,
    val total: String,
    /** "Rp 58.000 / lembar · harga kontraktor". */
    val price: String,
    /** "2 lembar × Rp 58.000", untuk keranjang yang hanya dibaca. */
    val amount: String,
    val quantity: BigDecimal,
    val unitFactor: BigDecimal,
    val baseUnitName: String,
    val isSecondaryUnit: Boolean,
    /** Satuan dasar dan satuan kedua; `null` bila barangnya hanya punya satu satuan. */
    val units: Pair<String, String>?,
    /** "2 palet = 80 sak". */
    val conversion: String?,
    val discount: KeranjangDiscount?,
    val note: String?,
    val alerts: List<KeranjangAlert>,
)

internal enum class RincianKind { SUBTOTAL, NOTA_DISCOUNT, TAX, ROUNDING, DELIVERY }

/** Satu baris Rincian. [value] kosong berarti diskon nota belum ada. */
@Immutable
internal data class RincianRow(val kind: RincianKind, val label: String, val value: String?, val needsApproval: Boolean = false)

internal fun CheckoutUiState.keranjangRows(nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()): List<KeranjangRow> {
    val approval = approvalMark(nowMillis)
    val needed = cartItems.groupBy { it.productId }
        .mapValues { (_, rows) -> rows.fold(BigDecimal.ZERO) { total, row -> total + row.equivalentBaseQuantityBigDecimal } }
    val stockTime = catalog.syncedAt?.shortTimeText(Instant.ofEpochMilli(nowMillis), zone)
    return cartItems.mapIndexed { index, item ->
        val priced = localPricing?.items?.getOrNull(index)?.takeIf { it.productId == item.productId }
        val unit = item.unitName.lowerUnit()
        KeranjangRow(
            cartItemId = item.cartItemId,
            name = item.productName,
            total = item.netTotal(priced).toRupiahText(),
            price = listOf("${item.shownUnitPrice.toRupiahText()} / $unit").plus(item.priceSources(priced)).joinToString(" · "),
            amount = "${item.quantity.toQuantityText()} $unit × ${item.shownUnitPrice.toRupiahText()}",
            quantity = item.quantity,
            unitFactor = item.unitFactor,
            baseUnitName = item.baseUnitName.lowerUnit(),
            isSecondaryUnit = item.isSecondaryUnit,
            units = if (item.hasSecondaryUnit) item.baseUnitName.unitLabel() to item.secondaryUnitName.orEmpty().ifBlank { "Satuan 2" }.unitLabel() else null,
            conversion = if (item.isSecondaryUnit) {
                "${item.quantity.toQuantityText()} $unit = ${item.equivalentBaseQuantityBigDecimal.toQuantityText()} ${item.baseUnitName.lowerUnit()}"
            } else {
                null
            },
            discount = discountOf(DiscountTarget.Item(item.cartItemId))?.let { discount ->
                val amount = manualDiscountAmount(DiscountTarget.Item(item.cartItemId))
                KeranjangDiscount(listOfNotNull(discount.label(), "−${amount.toRupiahText()}", approval?.text).joinToString(" · "), approval?.isMissing == true)
            },
            note = item.note?.trim()?.takeIf(String::isNotEmpty),
            // Pesanan yang belum pasti sudah terkirim; harga dan stok sekarang tidak lagi menentukan.
            alerts = if (hasAmbiguousCheckout) {
                emptyList()
            } else {
                listOfNotNull(item.stockAlert(cartProducts[item.productId], needed.getValue(item.productId), isOfflineMode, stockTime)) + item.noticeAlerts()
            },
        )
    }
}

internal fun CheckoutUiState.rincianRows(nowMillis: Long): List<RincianRow> = buildList {
    add(RincianRow(RincianKind.SUBTOTAL, "Subtotal", subtotal.subtract(itemDiscountTotal).toRupiahText()))
    val approval = approvalMark(nowMillis)
    add(
        RincianRow(
            kind = RincianKind.NOTA_DISCOUNT,
            label = "Diskon nota",
            value = transactionDiscount?.takeIf { transactionDiscountAmount.signum() > 0 }?.let { discount ->
                val percent = "${discount.value.toQuantityText()}%".takeIf { discount.type == DiscountType.PERCENTAGE }
                listOfNotNull(percent, "−${transactionDiscountAmount.toRupiahText()}").joinToString(" · ")
            },
            needsApproval = approval?.isMissing == true,
        ),
    )
    if (taxEnabled) {
        val name = "${taxLabel.ifBlank { "PPN" }} ${taxRate.toQuantityText()}%"
        val isIncluded = taxMode.equals("INCLUDE", ignoreCase = true)
        add(RincianRow(RincianKind.TAX, if (isIncluded) "Sudah termasuk $name" else name, taxAmount.toRupiahText()))
    }
    if (roundingAmount.signum() != 0) {
        val sign = if (roundingAmount.signum() > 0) "+" else "−"
        add(RincianRow(RincianKind.ROUNDING, "Pembulatan tunai", "$sign${roundingAmount.abs().toRupiahText()}"))
    }
    if (isDeliveryEnabled && deliveryFee.signum() > 0) {
        add(RincianRow(RincianKind.DELIVERY, DELIVERY_FEE_OUTSIDE_TOTAL_LABEL, deliveryFee.toRupiahText()))
    }
}

/** "Rp" tidak boleh tertinggal di baris yang berbeda dari angkanya. */
internal fun String.withUnbrokenRupiah(): String = replace("Rp ", "Rp\u00A0")

/** Isi keranjang boleh diubah: shift terbuka, tidak sedang dikirim, dan pesanannya tidak sedang menunggu kepastian. */
internal val CheckoutUiState.isCartEditable: Boolean
    get() = hasActiveCashSession && !hasAmbiguousCheckout && !isLoading

private class ApprovalMark(val text: String, val isMissing: Boolean)

/** Izin pemilik berlaku untuk seluruh nota, jadi tandanya sama di semua diskon. */
private fun CheckoutUiState.approvalMark(nowMillis: Long): ApprovalMark? = when {
    !hasManualDiscount() || hasAmbiguousCheckout -> null
    validApproval(nowMillis) != null -> ApprovalMark("disetujui pemilik", isMissing = false)
    needsApproval(nowMillis) -> ApprovalMark("perlu persetujuan pemilik", isMissing = true)
    else -> null
}

private fun CartItem.netTotal(priced: CalculatedItem?): BigDecimal =
    priced?.let { BigDecimal.valueOf(it.subtotal) } ?: shownUnitPrice.multiply(quantity).setScale(0, RoundingMode.HALF_UP)

private fun CartItem.priceSources(priced: CalculatedItem?): List<String> {
    if (priced?.pricingSource == PricingSource.QUOTATION) return listOf("harga penawaran")
    return listOfNotNull(
        when {
            isContractorPriceApplied -> "harga kontraktor"
            appliedPriceTierMinQty != null -> "harga grosir"
            else -> null
        },
        storeDiscountText().takeIf { isMasterDiscountApplied && CartPricing.manualDiscountOf(this) == null },
    )
}

private fun CartItem.storeDiscountText(): String =
    if (catalogDiscountType.equals("PERCENTAGE", ignoreCase = true) && catalogDiscountValue != null) {
        "diskon toko ${catalogDiscountValue.toQuantityText()}%"
    } else {
        "diskon toko"
    }

private fun CartItem.stockAlert(known: CartProduct?, needed: BigDecimal, isOffline: Boolean, stockTime: String?): KeranjangAlert? {
    if (known == null) return null
    if (!known.isActive) return KeranjangAlert("Sudah tidak dijual. Hapus dari keranjang.", isBlocking = true)
    val stock = known.product.stockQty
    if (!known.isStockKnown || needed <= stock) return null
    val left = if (stock.signum() <= 0) null else stockLeftText(stock)
    if (!isOffline) return KeranjangAlert(left?.let { "Stok kurang, tinggal $it" } ?: "Stok habis. Hapus dari keranjang.", isBlocking = true)
    val source = stockTime?.let { "Stok per $it" } ?: "Stok terakhir"
    return KeranjangAlert(left?.let { "$source tinggal $it" } ?: "$source habis")
}

/** Sisa stok dalam satuan yang dipilih; bila tidak pas, isi sebenarnya ikut ditulis: "1 palet (79 sak)". */
private fun CartItem.stockLeftText(stock: BigDecimal): String {
    val base = "${stock.toQuantityText()} ${baseUnitName.lowerUnit()}"
    if (!isSecondaryUnit) return base
    val whole = stock.divide(unitFactor, 0, RoundingMode.DOWN)
    return when {
        whole.signum() <= 0 -> base
        whole.multiply(unitFactor).compareTo(stock) == 0 -> "${whole.toQuantityText()} ${unitName.lowerUnit()}"
        else -> "${whole.toQuantityText()} ${unitName.lowerUnit()} ($base)"
    }
}

/** "Harga berubah, dari Rp 56.000 jadi Rp 58.000"; harga barunya sama dengan harga di kartu. */
internal fun CartItem.priceChangeText(): String? =
    notice?.previousUnitPrice?.let { "Harga berubah, dari ${it.toRupiahText()} jadi ${shownUnitPrice.toRupiahText()}" }

/** Yang diubah toko sejak barangnya masuk keranjang. */
private fun CartItem.noticeAlerts(): List<KeranjangAlert> = listOfNotNull(
    priceChangeText(),
    notice?.previousQuantity?.let { previous ->
        val left = notice.stockLeft?.let { ", stok tinggal ${it.toQuantityText()} ${baseUnitName.lowerUnit()}" }.orEmpty()
        "Jumlah ${previous.toQuantityText()} jadi ${quantity.toQuantityText()}$left"
    },
).map { KeranjangAlert(it) }

private fun String.lowerUnit(): String = trim().lowercase(IndonesianLocale).ifEmpty { "satuan" }

private fun String.unitLabel(): String = lowerUnit().replaceFirstChar { it.titlecase(IndonesianLocale) }

private val IndonesianLocale: Locale = Locale.forLanguageTag("id-ID")
