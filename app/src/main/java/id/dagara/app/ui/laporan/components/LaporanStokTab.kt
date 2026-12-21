package id.dagara.app.ui.laporan.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.keuangan.shared.EmptyStateBlock
import id.dagara.app.ui.keuangan.shared.ListCard
import id.dagara.app.ui.keuangan.shared.SkeletonCard
import id.dagara.app.ui.keuangan.shared.SummaryOneRow
import id.dagara.app.ui.keuangan.shared.formatDateWithYear
import id.dagara.app.ui.laporan.LAPORAN_DEFAULT_STOCK_LIMIT
import id.dagara.app.ui.laporan.LaporanUiState
import id.dagara.app.ui.laporan.filterStockItems
import id.dagara.app.ui.laporan.formatLaporanQty
import id.dagara.app.ui.laporan.positiveStockProductCount
import id.dagara.app.ui.laporan.zeroStockProductCount
import id.dagara.app.ui.theme.DagaraColorTokens
import java.math.BigDecimal

@Composable
internal fun LaporanStokTab(
    state: LaporanUiState,
    isTablet: Boolean,
    gutter: Dp,
    reduceMotion: Boolean,
    colors: DagaraColorTokens,
    onQueryChange: (String) -> Unit,
    onToggleShowZero: () -> Unit,
    onToggleExpandStock: () -> Unit,
    onRetry: () -> Unit,
) {
    val positionCaption = "Posisi ${formatDateWithYear(state.today)}"
    if (state.isLoadingStock && state.stockReport == null) {
        Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
            SummaryOneRow(
                leftLabel = "Nilai stok",
                leftSub = positionCaption,
                rightAmount = "",
                rightSub = "",
                gutter = gutter,
                colors = colors,
                testTag = "laporan-stok-summary",
                isLoading = true,
                leftSubIsLoading = false,
                reduceMotion = reduceMotion,
            )
            SkeletonCard(count = 5, gutter = gutter, colors = colors, reduceMotion = reduceMotion)
        }
        return
    }

    val error = state.stockError
    if (error != null && state.stockReport == null) {
        Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
            SummaryOneRow(
                leftLabel = "Nilai stok",
                leftSub = positionCaption,
                rightAmount = formatRupiahFull(0L),
                rightSub = "Gagal dimuat",
                gutter = gutter,
                colors = colors,
                testTag = "laporan-stok-summary",
            )
            EmptyStateBlock(
                icon = KeuanganIcons.Alert,
                title = "Nilai stok gagal dimuat",
                message = error,
                actionLabel = "Coba lagi",
                onAction = onRetry,
                colors = colors,
                actionTestTag = "laporan-stok-error",
            )
        }
        return
    }

    val report = state.stockReport
    val allItems = report?.items.orEmpty()
    val positiveCount = positiveStockProductCount(allItems)
    val zeroCount = report?.zeroStockCount?.toInt() ?: zeroStockProductCount(allItems)
    val totalValuation = report?.totalValuation ?: 0L

    Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
        SummaryOneRow(
            leftLabel = "Nilai stok",
            leftSub = positionCaption,
            rightAmount = formatRupiahFull(totalValuation),
            rightSub = if (allItems.isNotEmpty()) "$positiveCount produk · harga modal" else "Belum ada produk",
            gutter = gutter,
            colors = colors,
            testTag = "laporan-stok-summary",
        )

        if (allItems.isEmpty()) {
            EmptyStateBlock(
                icon = KeuanganIcons.Box,
                title = "Belum ada stok",
                message = "Nilai stok muncul setelah produk dan stoknya dicatat.",
                actionLabel = null,
                onAction = null,
                colors = colors,
                actionTestTag = "laporan-stok-empty",
            )
            return@Column
        }

        Column {
            StockSearchField(
                query = state.stockQuery,
                gutter = gutter,
                colors = colors,
                onQueryChange = onQueryChange,
            )

            val filtered = filterStockItems(
                items = allItems,
                query = state.stockQuery,
                includeZero = state.showZeroStock,
            )
            if (filtered.isEmpty()) {
                EmptyStateBlock(
                    icon = KeuanganIcons.Search,
                    title = "Tidak ada produk \"${state.stockQuery.trim()}\"",
                    message = "Periksa ejaannya atau cari dengan kata lain.",
                    actionLabel = null,
                    onAction = null,
                    colors = colors,
                    actionTestTag = "laporan-stok-no-match",
                )
            } else {
                val isSearching = state.stockQuery.isNotBlank()
                val shown = if (isSearching || state.expandStock) {
                    filtered
                } else {
                    filtered.take(LAPORAN_DEFAULT_STOCK_LIMIT)
                }
                Box(modifier = Modifier.padding(horizontal = gutter)) {
                    ListCard(colors = colors) {
                        shown.forEachIndexed { index, item ->
                            if (index > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis)
                            val qtyLabel = "${formatLaporanQty(item.quantity)} ${item.baseUnitSymbol}".trim()
                            LaporanTwoColumnRow(
                                title = item.productName,
                                subtitle = "${item.sku} · $qtyLabel × ${formatRupiahFull(item.avgCost)}",
                                amount = formatRupiahFull(item.valuation),
                                statusText = if (item.quantity <= BigDecimal.ZERO) "Stok habis" else "",
                                isTablet = isTablet,
                                colors = colors,
                                testTag = "laporan-stock-row-${item.productId}",
                            )
                        }
                        if (!isSearching && filtered.size > LAPORAN_DEFAULT_STOCK_LIMIT) {
                            LaporanMoreButton(
                                text = if (state.expandStock) {
                                    "Tampilkan lebih sedikit"
                                } else {
                                    "Lihat semua (${filtered.size})"
                                },
                                colors = colors,
                                onClick = onToggleExpandStock,
                                testTag = "laporan-stock-more",
                            )
                        }
                    }
                }
            }

            if (zeroCount > 0) {
                val toggleInteraction = remember { MutableInteractionSource() }
                val togglePressed by toggleInteraction.collectIsPressedAsState()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (state.showZeroStock) {
                            "Sembunyikan $zeroCount produk dengan stok 0"
                        } else {
                            "Tampilkan $zeroCount produk dengan stok 0"
                        },
                        style = keuanganTextStyle(
                            14.sp,
                            20.sp,
                            FontWeight.SemiBold,
                            if (togglePressed) colors.teks else colors.teksKedua,
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (togglePressed) colors.disentuh else Color.Transparent)
                            .clickable(
                                interactionSource = toggleInteraction,
                                indication = null,
                                role = Role.Button,
                                onClick = onToggleShowZero,
                            )
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("laporan-stock-toggle-zero"),
                    )
                }
            }
        }
    }
}

@Composable
private fun StockSearchField(
    query: String,
    gutter: Dp,
    colors: DagaraColorTokens,
    onQueryChange: (String) -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = gutter, end = gutter, bottom = 12.dp)
            .height(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.permukaan)
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) colors.fokus else colors.garis,
                shape = RoundedCornerShape(10.dp),
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = KeuanganIcons.Search,
            contentDescription = null,
            tint = colors.teksKedua,
            modifier = Modifier.padding(start = 12.dp).size(20.dp),
        )
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            interactionSource = interactionSource,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            textStyle = keuanganTextStyle(16.sp, 24.sp, FontWeight.Medium, colors.teks),
            cursorBrush = SolidColor(colors.fokus),
            modifier = Modifier
                .weight(1f)
                .padding(start = 10.dp, end = if (query.isEmpty()) 14.dp else 4.dp)
                .testTag("laporan-stock-search-input"),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            text = "Cari nama produk atau SKU",
                            style = keuanganTextStyle(16.sp, 24.sp, color = colors.teksContoh),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    inner()
                }
            },
        )
        if (query.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .padding(end = 2.dp)
                    .size(36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button) { onQueryChange("") }
                    .semantics { contentDescription = "Hapus pencarian" }
                    .testTag("laporan-stock-search-clear"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = KeuanganIcons.Close,
                    contentDescription = null,
                    tint = colors.teksKedua,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
