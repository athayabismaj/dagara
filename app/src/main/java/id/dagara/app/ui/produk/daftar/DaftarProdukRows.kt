package id.dagara.app.ui.produk.daftar

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.testTag
import id.dagara.app.data.model.CatalogStockStatus
import id.dagara.app.data.model.ProductCatalogItem
import id.dagara.app.data.model.ProductCatalogSummary
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.produk.shared.ProdukListRow
import id.dagara.app.ui.produk.shared.ProdukSummaryRow
import id.dagara.app.ui.produk.shared.RowStatus
import id.dagara.app.ui.produk.shared.RowTone
import id.dagara.app.ui.produk.shared.formatProdukQtyUnit
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.transaksi.formatCountId
import java.math.RoundingMode

/** Ringkasan tanpa kartu; angkanya mengikuti filter dan pencarian. */
@Composable
internal fun DaftarProdukSummary(summary: ProductCatalogSummary, colors: DagaraColorTokens) = ProdukSummaryRow(
    title = "Total produk",
    caption = "${formatCountId(summary.categoryCount)} kategori",
    value = formatCountId(summary.totalCount),
    unit = "produk",
    note = "${formatCountId(summary.activeCount)} aktif · ${formatCountId(summary.inactiveCount)} nonaktif",
    colors = colors,
)

/** Baris tab Semua produk: SKU dan kategori di kiri, harga retail dan stok di kanan. */
@Composable
internal fun DaftarProdukRow(
    item: ProductCatalogItem,
    isFirst: Boolean,
    isLast: Boolean,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
) = ProductRow(
    item = item,
    caption = skuAndCategory(item),
    status = stockLabel(item),
    clickLabel = "Buka detail",
    isFirst = isFirst,
    isLast = isLast,
    isTablet = isTablet,
    colors = colors,
    onClick = onClick,
)

internal fun skuAndCategory(item: ProductCatalogItem): String =
    listOf(item.product.sku, item.product.categoryName).filter(String::isNotBlank).joinToString(" · ")

private fun stockLabel(item: ProductCatalogItem): RowStatus {
    val stock = item.stock
    return when {
        !item.product.isActive -> RowStatus("Nonaktif")
        stock == null -> RowStatus("Stok belum diketahui")
        stock.status == CatalogStockStatus.OUT -> RowStatus("Habis", RowTone.DANGER)
        stock.status == CatalogStockStatus.LOW ->
            RowStatus(formatProdukQtyUnit(stock.quantity, item.product.unitName), RowTone.WARNING)
        else -> RowStatus(formatProdukQtyUnit(stock.quantity, item.product.unitName))
    }
}

/** Baris produk dengan harga retail di kanan; dipakai kedua tab Daftar produk. */
@Composable
internal fun ProductRow(
    item: ProductCatalogItem,
    caption: String,
    status: RowStatus?,
    clickLabel: String,
    isFirst: Boolean,
    isLast: Boolean,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
) = ProdukListRow(
    title = item.product.productName,
    caption = caption,
    value = formatRupiahFull(item.product.priceRetail.setScale(0, RoundingMode.HALF_UP).toLong()),
    status = status,
    isMuted = !item.product.isActive,
    clickLabel = clickLabel,
    testTag = "daftar-produk-baris-${item.id}",
    isFirst = isFirst,
    isLast = isLast,
    isTablet = isTablet,
    colors = colors,
    onClick = onClick,
)
