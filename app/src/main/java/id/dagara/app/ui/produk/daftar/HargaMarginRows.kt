package id.dagara.app.ui.produk.daftar

import androidx.compose.runtime.Composable
import id.dagara.app.data.model.CatalogPriceCondition
import id.dagara.app.data.model.CatalogPricingSummary
import id.dagara.app.data.model.ProductCatalogItem
import id.dagara.app.data.model.ProductCatalogSummary
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.produk.shared.ProdukShortcutRow
import id.dagara.app.ui.produk.shared.ProdukSummaryRow
import id.dagara.app.ui.produk.shared.RowStatus
import id.dagara.app.ui.produk.shared.RowTone
import id.dagara.app.ui.produk.shared.formatProdukCount
import id.dagara.app.ui.produk.shared.formatProdukQty
import id.dagara.app.ui.produk.shared.marginText
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.transaksi.formatCountId
import java.math.RoundingMode

/** Rata-rata dihitung server dari harga retail setelah diskon, hanya produk yang harga belinya terisi. */
@Composable
internal fun HargaMarginSummary(
    summary: ProductCatalogSummary,
    pricing: CatalogPricingSummary,
    colors: DagaraColorTokens,
) = ProdukSummaryRow(
    title = "Margin rata-rata",
    caption = if (pricing.costedCount > 0L) {
        "Dari ${formatCountId(pricing.costedCount)} produk dengan harga beli"
    } else {
        "Belum ada harga beli"
    },
    value = averageMarginText(pricing),
    unit = null,
    note = formatProdukCount(summary.totalCount),
    colors = colors,
)

internal fun averageMarginText(pricing: CatalogPricingSummary): String {
    val rounded = pricing.avgMarginPct?.setScale(0, RoundingMode.HALF_UP)?.toInt() ?: return "—"
    return if (rounded > 0) "+$rounded%" else "$rounded%"
}

@Composable
internal fun PriceShortcutRow(shortcut: PriceShortcut, colors: DagaraColorTokens, onClick: () -> Unit) {
    val noCost = shortcut.condition == CatalogPriceCondition.NO_COST
    ProdukShortcutRow(
        title = if (noCost) "Tanpa harga beli" else "Margin di bawah 10%",
        description = if (noCost) "Margin dan nilai stok belum bisa dihitung" else "Cek lagi harga jualnya",
        count = shortcut.count,
        actionLabel = if (noCost) "Tampilkan produk tanpa harga beli" else "Tampilkan produk bermargin rendah",
        testTag = "daftar-produk-pintasan-harga",
        colors = colors,
        onClick = onClick,
    )
}

/** Baris tab Harga & margin: harga beli, diskon, dan grosir di kiri; harga retail dan margin di kanan. */
@Composable
internal fun HargaMarginRow(
    item: ProductCatalogItem,
    isFirst: Boolean,
    isLast: Boolean,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
) = ProductRow(
    item = item,
    caption = priceCaption(item),
    status = marginLabel(item),
    clickLabel = "Edit harga",
    isFirst = isFirst,
    isLast = isLast,
    isTablet = isTablet,
    colors = colors,
    onClick = onClick,
)

internal fun priceCaption(item: ProductCatalogItem): String {
    // Harga beli tidak disimpan di perangkat; saat offline tidak boleh ditulis "belum diisi".
    val cost = item.stock?.avgCost ?: return skuAndCategory(item)
    val product = item.product
    return buildList {
        add(if (cost > 0L) "Harga beli ${formatRupiahFull(cost)}" else "Harga beli belum diisi")
        if (product.priceTiers.isNotEmpty()) add("grosir ${product.priceTiers.size} tingkat")
        val discount = product.catalogDiscountValue
        if (discount != null && discount.signum() > 0) {
            add(
                if (product.catalogDiscountType == "PERCENTAGE") "diskon ${formatProdukQty(discount)}%"
                else "diskon ${formatRupiahFull(discount.setScale(0, RoundingMode.HALF_UP).toLong())}",
            )
        }
    }.joinToString(" · ")
}

internal fun marginLabel(item: ProductCatalogItem): RowStatus? {
    val cost = item.stock?.avgCost ?: return null
    if (cost <= 0L) return RowStatus("Tanpa HPP", RowTone.WARNING)
    val retail = item.effectiveRetail
    val isLow = retail?.lowMargin == true
    val margin = marginText(retail?.marginPct, soldForNothing = isLow, signed = true) ?: return null
    return RowStatus(margin.text, if (isLow || margin.isLoss) RowTone.DANGER else RowTone.MUTED)
}
