package id.dagara.app.ui.produk.daftar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.CatalogStockStatus
import id.dagara.app.data.model.ProductCatalogItem
import id.dagara.app.data.model.ProductCatalogSummary
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.produk.ProdukIcons
import id.dagara.app.ui.produk.produkTextStyle
import id.dagara.app.ui.produk.shared.cardSegment
import id.dagara.app.ui.produk.shared.formatProdukCount
import id.dagara.app.ui.produk.shared.formatProdukQtyUnit
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.transaksi.formatCountId
import java.math.RoundingMode

/** Ringkasan tanpa kartu; angkanya mengikuti filter dan pencarian. */
@Composable
internal fun DaftarProdukSummary(summary: ProductCatalogSummary, colors: DagaraColorTokens) = SummaryRow(
    title = "Total produk",
    caption = "${formatCountId(summary.categoryCount)} kategori",
    value = formatCountId(summary.totalCount),
    unit = "produk",
    note = "${formatCountId(summary.activeCount)} aktif · ${formatCountId(summary.inactiveCount)} nonaktif",
    colors = colors,
)

@Composable
internal fun SummaryRow(
    title: String,
    caption: String,
    value: String,
    unit: String?,
    note: String,
    colors: DagaraColorTokens,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .semantics(mergeDescendants = true) {}
            .testTag("daftar-produk-ringkasan"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = produkTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks),
            )
            Text(
                text = caption,
                style = produkTextStyle(13.sp, 18.sp, color = colors.teksKedua),
            )
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row {
                Text(
                    text = value,
                    style = produkTextStyle(22.sp, 28.sp, FontWeight.Bold, colors.teks, tabularNumbers = true),
                    modifier = Modifier.alignByBaseline(),
                )
                if (unit != null) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = unit,
                        style = produkTextStyle(14.sp, 20.sp, FontWeight.Medium, colors.teks),
                        modifier = Modifier.alignByBaseline(),
                    )
                }
            }
            Text(
                text = note,
                style = produkTextStyle(13.sp, 18.sp, color = colors.teksKedua),
            )
        }
    }
}

/** Pintasan di bawah ringkasan ke produk yang perlu diperhatikan. */
@Composable
internal fun DaftarProdukShortcut(
    title: String,
    description: String,
    count: Long,
    actionLabel: String,
    testTag: String,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Column(modifier = Modifier.fillMaxWidth().padding(top = 14.dp)) {
        HorizontalDivider(thickness = 1.dp, color = colors.garis)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .background(if (pressed) colors.disentuh else Color.Transparent)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClickLabel = actionLabel,
                    onClick = onClick,
                )
                .padding(horizontal = 4.dp, vertical = 12.dp)
                .testTag(testTag),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = produkTextStyle(14.sp, 20.sp, FontWeight.Medium, colors.teks),
                )
                Text(
                    text = description,
                    style = produkTextStyle(12.sp, 16.sp, color = colors.teksKedua),
                )
            }
            Text(
                text = formatProdukCount(count),
                style = produkTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks, tabularNumbers = true),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = ProdukIcons.ChevronRight,
                contentDescription = null,
                tint = colors.teksKedua,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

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

internal enum class RowTone { MUTED, WARNING, DANGER }

/** Tulisan kecil di kanan bawah baris; [RowTone.WARNING] dan [RowTone.DANGER] diberi titik. */
internal data class RowStatus(val text: String, val tone: RowTone = RowTone.MUTED)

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

/**
 * Satu baris produk. Kartu daftar digambar per baris (bukan satu kartu besar) supaya daftar panjang
 * tetap ringan; [isFirst]/[isLast] menentukan sudut kartunya.
 */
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
) {
    val product = item.product
    val mainColor = if (product.isActive) colors.teks else colors.teksKedua
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .cardSegment(isFirst, isLast, if (pressed) colors.disentuh else colors.permukaan, colors.garis)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClickLabel = clickLabel,
                onClick = onClick,
            )
            .heightIn(min = 68.dp)
            .padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 12.dp)
            .testTag("daftar-produk-baris-${item.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = product.productName,
                style = produkTextStyle(15.sp, 22.sp, FontWeight.SemiBold, mainColor),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = caption,
                style = produkTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = formatRupiahFull(product.priceRetail.setScale(0, RoundingMode.HALF_UP).toLong()),
                style = produkTextStyle(15.sp, 22.sp, FontWeight.SemiBold, mainColor, tabularNumbers = true),
                maxLines = 1,
            )
            if (status != null) RowStatusLabel(status, colors)
        }
    }
}

@Composable
private fun RowStatusLabel(status: RowStatus, colors: DagaraColorTokens) {
    val color = when (status.tone) {
        RowTone.MUTED -> null
        RowTone.WARNING -> colors.kuning
        RowTone.DANGER -> colors.merah
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (color != null) Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(color))
        Text(
            text = status.text,
            style = produkTextStyle(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = if (color != null) FontWeight.SemiBold else FontWeight.Normal,
                color = color ?: colors.teksKedua,
                tabularNumbers = true,
            ),
            maxLines = 1,
        )
    }
}
