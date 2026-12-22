package id.dagara.app.ui.laporan.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.shared.EmptyStateBlock
import id.dagara.app.ui.keuangan.shared.ListCard
import id.dagara.app.ui.keuangan.shared.SkeletonCard
import id.dagara.app.ui.keuangan.shared.SummaryOneRow
import id.dagara.app.ui.laporan.LAPORAN_DEFAULT_PRODUCT_LIMIT
import id.dagara.app.ui.laporan.LaporanUiState
import id.dagara.app.ui.laporan.formatLaporanPercent
import id.dagara.app.ui.laporan.formatLaporanQty
import id.dagara.app.ui.laporan.formatTopProductsCountLabel
import id.dagara.app.ui.laporan.totalCategorySales
import id.dagara.app.ui.theme.DagaraColorTokens

@Composable
internal fun LaporanProdukTab(
    state: LaporanUiState,
    isTablet: Boolean,
    gutter: Dp,
    reduceMotion: Boolean,
    colors: DagaraColorTokens,
    onRetry: () -> Unit,
    onShowThisMonth: () -> Unit,
    onToggleExpandProducts: () -> Unit,
) {
    if (state.isLoadingSales && state.salesReport == null) {
        Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
            SummaryOneRow(
                leftLabel = "Produk terjual",
                leftSub = "",
                rightAmount = "",
                rightSub = "",
                gutter = gutter,
                colors = colors,
                testTag = "laporan-produk-summary",
                isLoading = true,
                reduceMotion = reduceMotion,
            )
            SkeletonCard(count = 5, gutter = gutter, colors = colors, reduceMotion = reduceMotion)
        }
        return
    }

    val error = state.salesError
    if (error != null && state.salesReport == null) {
        Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
            SummaryOneRow(
                leftLabel = "Produk terjual",
                leftSub = state.periodCaption,
                rightAmount = "0 produk",
                rightSub = "Gagal dimuat",
                gutter = gutter,
                colors = colors,
                testTag = "laporan-produk-summary",
            )
            EmptyStateBlock(
                icon = KeuanganIcons.Alert,
                title = "Laporan produk gagal dimuat",
                message = error,
                actionLabel = "Coba lagi",
                onAction = onRetry,
                colors = colors,
                actionTestTag = "laporan-produk-error",
            )
        }
        return
    }

    val products = state.salesReport?.topProducts.orEmpty()
    val categories = state.salesReport?.byCategory.orEmpty()
    val catTotal = totalCategorySales(categories)

    Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
        SummaryOneRow(
            leftLabel = "Produk terjual",
            leftSub = state.periodCaption,
            rightAmount = formatTopProductsCountLabel(products.size, state.salesReport?.totalProductsSold),
            rightSub = if (products.isNotEmpty()) "Dari ${categories.size} kategori" else "Belum ada",
            gutter = gutter,
            colors = colors,
            testTag = "laporan-produk-summary",
        )

        if (products.isEmpty()) {
            LaporanEmptyState(
                icon = KeuanganIcons.Box,
                title = "Belum ada produk terjual",
                body = "Produk terlaris dan kategori muncul setelah ada penjualan.",
                period = state.period,
                colors = colors,
                onShowThisMonth = onShowThisMonth,
                testTag = "laporan-produk-empty",
            )
            return@Column
        }

        Column {
            LaporanSectionHeader(
                title = "Produk terlaris",
                trailing = "Urut penjualan",
                gutter = gutter,
                colors = colors,
            )
            val shown = if (state.expandProducts) products else products.take(LAPORAN_DEFAULT_PRODUCT_LIMIT)
            Box(modifier = Modifier.padding(horizontal = gutter)) {
                ListCard(colors = colors) {
                    shown.forEachIndexed { index, item ->
                        if (index > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis)
                        val qtyText = "${formatLaporanQty(item.quantitySold)} ${item.baseUnitSymbol}".trim()
                        LaporanTwoColumnRow(
                            title = item.productName,
                            subtitle = "$qtyText · Laba ${formatRupiahFull(item.grossProfit)}",
                            amount = formatRupiahFull(item.sales),
                            statusText = "Margin ${formatLaporanPercent(item.grossProfit, item.sales)}",
                            isTablet = isTablet,
                            colors = colors,
                            testTag = "laporan-product-row-${item.productId}",
                        )
                    }
                    if (products.size > LAPORAN_DEFAULT_PRODUCT_LIMIT) {
                        LaporanMoreButton(
                            text = if (state.expandProducts) {
                                "Tampilkan lebih sedikit"
                            } else {
                                "Lihat semua (${products.size})"
                            },
                            colors = colors,
                            onClick = onToggleExpandProducts,
                            testTag = "laporan-products-more",
                        )
                    }
                }
            }
        }

        if (categories.isNotEmpty()) {
            Column {
                LaporanSectionHeader(
                    title = "Per kategori",
                    trailing = "${categories.size} kategori",
                    gutter = gutter,
                    colors = colors,
                )
                Box(modifier = Modifier.padding(horizontal = gutter)) {
                    ListCard(colors = colors) {
                        categories.forEachIndexed { index, cat ->
                            if (index > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis)
                            LaporanTwoColumnRow(
                                title = cat.categoryName,
                                subtitle = "Laba ${formatRupiahFull(cat.grossProfit)}",
                                amount = formatRupiahFull(cat.sales),
                                statusText = "${formatLaporanPercent(cat.sales, catTotal)} dari penjualan",
                                isTablet = isTablet,
                                colors = colors,
                                testTag = "laporan-category-row-${cat.categoryId}",
                            )
                        }
                    }
                }
            }
        }
    }
}
