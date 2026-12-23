package id.dagara.app.ui.produk.detail

import id.dagara.app.data.model.CatalogEffectivePrice
import id.dagara.app.data.model.CatalogStockStatus
import id.dagara.app.data.model.ProductCatalogDetail
import id.dagara.app.data.model.ProductStock
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.shared.formatDateWithYear
import id.dagara.app.ui.keuangan.shared.parseLocalDateTime
import id.dagara.app.ui.produk.shared.formatProdukQty
import id.dagara.app.ui.produk.shared.formatProdukQtyUnit
import id.dagara.app.ui.settings.ProfileToastState
import java.math.BigDecimal
import java.math.RoundingMode

/** Apa yang boleh dilakukan pengguna di Detail; sumbernya sama dengan penjaga halaman tujuan. */
internal data class DetailProdukAccess(
    val canSeeCost: Boolean,
    val canManage: Boolean,
    val canOpenStockCard: Boolean,
)

internal data class DetailProdukUiState(
    val detail: ProductCatalogDetail? = null,
    val access: DetailProdukAccess = DetailProdukAccess(canSeeCost = false, canManage = false, canOpenStockCard = false),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isOffline: Boolean = false,
    /** Data dari penyimpanan perangkat: harga beli dan margin tidak tersimpan di sana. */
    val isFromCache: Boolean = false,
    /** Keterangan umur data saat tidak tersambung. */
    val note: String? = null,
    val error: String? = null,
    /** Posisi sakelar yang sedang disimpan; `null` bila tidak ada perubahan berjalan. */
    val pendingActive: Boolean? = null,
    val toast: ProfileToastState? = null,
) {
    val isActive: Boolean get() = pendingActive ?: (detail?.product?.isActive == true)
    val costDisplay: CostDisplay
        get() = when {
            !access.canSeeCost -> CostDisplay.HIDDEN
            isFromCache || detail?.stock == null -> CostDisplay.UNAVAILABLE
            else -> CostDisplay.SHOWN
        }
}

/** [HIDDEN] = pengguna tidak berhak; [UNAVAILABLE] = berhak, tetapi angkanya hanya ada di server. */
internal enum class CostDisplay { SHOWN, UNAVAILABLE, HIDDEN }

internal enum class DetailTone { NORMAL, MUTED, WARNING, DANGER }

internal data class DetailRow(
    val label: String,
    val value: String,
    /** Harga sebelum diskon, ditulis dicoret di depan [value]. */
    val struckValue: String? = null,
    val margin: String? = null,
    val marginTone: DetailTone = DetailTone.MUTED,
    val muted: Boolean = false,
)

internal data class DetailHero(
    val priceLabel: String,
    val price: String,
    val priceNote: String?,
    val priceNoteTone: DetailTone,
    val quantity: String,
    val unit: String,
    val stockNote: String,
    val stockTone: DetailTone,
)

private fun rupiah(value: BigDecimal): String = formatRupiahFull(value.setScale(0, RoundingMode.HALF_UP).toLong())

private fun hasDiscount(product: ProductStock): Boolean = product.discount.signum() > 0

private fun discountText(product: ProductStock): String {
    val value = product.catalogDiscountValue
    return if (product.catalogDiscountType == "PERCENTAGE" && value != null) "diskon ${formatProdukQty(value)}%"
    else "diskon ${rupiah(product.discount)}"
}

/** `null` bila server tidak mengirim margin (tanpa harga beli). */
private fun marginOf(price: CatalogEffectivePrice?): Pair<String, DetailTone>? {
    // Harga neto 0 dengan harga beli terisi: persentasenya tidak terdefinisi, tetapi pasti rugi.
    val margin = price?.marginPct ?: return if (price?.lowMargin == true) "Rugi" to DetailTone.DANGER else null
    val percent = margin.setScale(0, RoundingMode.HALF_UP).toInt()
    return when {
        margin.signum() >= 0 -> "Margin $percent%" to DetailTone.MUTED
        percent == 0 -> "Rugi" to DetailTone.DANGER
        else -> "Rugi ${-percent}%" to DetailTone.DANGER
    }
}

private fun priceRow(label: String, price: BigDecimal, effective: CatalogEffectivePrice?, cost: CostDisplay): DetailRow {
    val margin = if (cost == CostDisplay.SHOWN) marginOf(effective) else null
    return DetailRow(
        label = label,
        value = rupiah(price),
        margin = margin?.first?.replaceFirstChar(Char::lowercase),
        marginTone = margin?.second ?: DetailTone.MUTED,
    )
}

private fun costOf(detail: ProductCatalogDetail): Long = detail.stock?.avgCost ?: 0L

internal fun detailHero(detail: ProductCatalogDetail, cost: CostDisplay): DetailHero {
    val product = detail.product
    val discounted = hasDiscount(product)
    val margin = marginOf(detail.retail)
    val stock = detail.stock
    val (note, tone) = when {
        cost != CostDisplay.SHOWN -> (if (discounted) "Setelah diskon" else null) to DetailTone.MUTED
        costOf(detail) <= 0L -> "Tanpa HPP" to DetailTone.WARNING
        margin == null -> null to DetailTone.MUTED
        else -> (margin.first + if (discounted) " · setelah diskon" else "") to margin.second
    }
    return DetailHero(
        priceLabel = if (product.unitName.isBlank()) "Harga jual" else "Harga jual per ${product.unitName.trim()}",
        price = rupiah(product.priceRetail - product.discount),
        priceNote = note,
        priceNoteTone = tone,
        quantity = stock?.let { formatProdukQty(it.quantity) } ?: "—",
        unit = if (stock == null) "" else product.unitName.trim(),
        stockNote = when (stock?.status) {
            null -> "Belum diketahui"
            CatalogStockStatus.OUT -> "Habis"
            CatalogStockStatus.LOW -> "Menipis"
            CatalogStockStatus.SAFE -> "Aman"
        },
        stockTone = when (stock?.status) {
            CatalogStockStatus.OUT -> DetailTone.DANGER
            CatalogStockStatus.LOW -> DetailTone.WARNING
            else -> DetailTone.MUTED
        },
    )
}

internal fun detailPriceRows(detail: ProductCatalogDetail, cost: CostDisplay): List<DetailRow> = buildList {
    val product = detail.product
    if (hasDiscount(product)) {
        add(DetailRow("Harga retail", discountText(product), struckValue = rupiah(product.priceRetail)))
    } else {
        add(priceRow("Harga retail", product.priceRetail, detail.retail, cost))
    }
    if (product.priceContractor.signum() > 0) {
        add(priceRow("Harga kontraktor", product.priceContractor, detail.contractor, cost))
    } else {
        add(DetailRow("Harga kontraktor", "Ikut harga retail", muted = true))
    }
    when (cost) {
        CostDisplay.HIDDEN -> Unit
        CostDisplay.UNAVAILABLE -> add(DetailRow("Harga beli (HPP)", "Butuh internet", muted = true))
        CostDisplay.SHOWN -> {
            val value = costOf(detail)
            add(
                if (value > 0L) DetailRow("Harga beli (HPP)", formatRupiahFull(value))
                else DetailRow("Harga beli (HPP)", "Belum diisi", muted = true),
            )
        }
    }
    product.priceTiers.sortedBy { it.minQty }.forEach { tier ->
        add(
            priceRow(
                label = "Grosir mulai ${formatProdukQtyUnit(tier.minQty, product.unitName)}",
                price = tier.unitPrice,
                effective = detail.tiers.firstOrNull { it.minQty.compareTo(tier.minQty) == 0 }?.effective,
                cost = cost,
            ),
        )
    }
}

/** Keterangan di bawah kartu Harga; kosong bila tidak ada yang perlu dijelaskan. */
internal fun detailPriceNotes(product: ProductStock): List<String> = buildList {
    val hasContractor = product.priceContractor.signum() > 0
    val hasTiers = product.priceTiers.isNotEmpty()
    if (hasDiscount(product) && (hasContractor || hasTiers)) {
        val others = listOfNotNull("kontraktor".takeIf { hasContractor }, "grosir".takeIf { hasTiers })
        add("Diskon juga berlaku untuk harga ${others.joinToString(" dan ")}.")
    }
    if (hasContractor && hasTiers) add("Pelanggan kontraktor memakai harga kontraktor, bukan harga grosir.")
}

internal fun detailStockRows(detail: ProductCatalogDetail, cost: CostDisplay, isFromCache: Boolean): List<DetailRow> =
    buildList {
        val product = detail.product
        val unit = product.unitName.trim()
        add(DetailRow("Stok minimum", formatProdukQtyUnit(product.minStock, unit)))
        val stockValue = detail.stock?.stockValue
        when (cost) {
            CostDisplay.HIDDEN -> Unit
            CostDisplay.UNAVAILABLE -> add(DetailRow("Nilai stok", "Butuh internet", muted = true))
            CostDisplay.SHOWN -> add(
                if (costOf(detail) > 0L && stockValue != null) DetailRow("Nilai stok", formatRupiahFull(stockValue))
                else DetailRow("Nilai stok", "Butuh harga beli", muted = true),
            )
        }
        add(DetailRow("Satuan", unit.replaceFirstChar(Char::uppercase).ifEmpty { "Belum diisi" }, muted = unit.isEmpty()))
        val factor = product.secondaryUnitFactor
        val secondary = product.secondaryUnitName?.trim().orEmpty()
        if (secondary.isNotEmpty() && factor != null && factor.signum() > 0) {
            add(DetailRow("Satuan kedua", "1 $secondary = ${formatProdukQtyUnit(factor, unit)}"))
        }
        if (!isFromCache) {
            val counted = parseLocalDateTime(detail.stock?.lastCountedAt)?.toLocalDate()
            add(
                if (counted != null) DetailRow("Terakhir dihitung", formatDateWithYear(counted))
                else DetailRow("Terakhir dihitung", "Belum pernah", muted = true),
            )
        }
    }

internal const val ACTIVE_HINT = "Matikan supaya produk tidak muncul di kasir. Stok dan riwayatnya tetap ada."
internal const val INACTIVE_HINT =
    "Produk nonaktif, jadi kasir tidak bisa menjualnya. Stok dan riwayatnya tetap ada. Nyalakan untuk menjual lagi."
internal const val ACTIVATED_MESSAGE = "Produk aktif lagi dan tampil di kasir."
internal const val DEACTIVATED_MESSAGE =
    "Produk dinonaktifkan dan tidak tampil di kasir. Stok dan riwayatnya tetap ada."
