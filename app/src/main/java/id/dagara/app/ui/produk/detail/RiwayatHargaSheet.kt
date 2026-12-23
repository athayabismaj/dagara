package id.dagara.app.ui.produk.detail

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.shared.AdaptiveSheetContainer
import id.dagara.app.ui.keuangan.shared.EmptyStateBlock
import id.dagara.app.ui.keuangan.shared.FilterChipPill
import id.dagara.app.ui.keuangan.shared.SkeletonCard
import id.dagara.app.ui.produk.ProdukIcons
import id.dagara.app.ui.produk.produkTextStyle
import id.dagara.app.ui.produk.shared.ProdukHeaderIconButton
import id.dagara.app.ui.produk.shared.cardSegment
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.transaksi.riwayat.RiwayatLoadMoreFooter

internal data class RiwayatHargaActions(
    val onDismiss: () -> Unit = {},
    val onFilter: (RiwayatHargaFilter) -> Unit = {},
    val onLoadNextPage: () -> Unit = {},
    val onRetry: () -> Unit = {},
)

internal data class RiwayatHargaProduct(val name: String, val sku: String, val unitName: String, val photoUrl: String?)

/** Lembar bawah di HP, dialog di tablet. */
@Composable
internal fun RiwayatHargaSheet(
    state: RiwayatHargaUiState,
    product: RiwayatHargaProduct,
    actions: RiwayatHargaActions,
    isTablet: Boolean,
    reduceMotion: Boolean,
    colors: DagaraColorTokens,
) {
    if (!state.isOpen) return
    AdaptiveSheetContainer(
        isTablet = isTablet,
        fillHeight = false,
        colors = colors,
        onDismiss = actions.onDismiss,
        testTag = "riwayat-harga-lembar",
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Riwayat harga",
                style = produkTextStyle(17.sp, 24.sp, FontWeight.Bold, colors.teks),
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            ProdukHeaderIconButton(
                icon = KeuanganIcons.Close,
                description = "Tutup",
                colors = colors,
                onClick = actions.onDismiss,
                testTag = "riwayat-harga-tutup",
            )
        }
        ProductHead(product, colors)
        FilterRow(state.filter, colors, actions.onFilter)
        HistoryList(
            state = state,
            unitName = product.unitName,
            actions = actions,
            reduceMotion = reduceMotion,
            colors = colors,
            modifier = Modifier.weight(1f, fill = false).navigationBarsPadding(),
        )
    }
}

@Composable
private fun ProductHead(product: RiwayatHargaProduct, colors: DagaraColorTokens) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ProdukTile(photoUrl = product.photoUrl, isLarge = false, colors = colors)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = product.name,
                style = produkTextStyle(17.sp, 24.sp, FontWeight.Bold, colors.teks),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(text = product.sku, style = produkTextStyle(13.sp, 18.sp, color = colors.teksKedua))
        }
    }
}

@Composable
private fun FilterRow(selected: RiwayatHargaFilter, colors: DagaraColorTokens, onFilter: (RiwayatHargaFilter) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 24.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RiwayatHargaFilter.entries.forEach { filter ->
            FilterChipPill(
                label = filter.label,
                count = null,
                selected = filter == selected,
                leadingDotColor = null,
                showCheckIcon = false,
                colors = colors,
                onClick = { onFilter(filter) },
                testTag = "riwayat-harga-filter-${filter.name.lowercase()}",
            )
        }
    }
}

@Composable
private fun HistoryList(
    state: RiwayatHargaUiState,
    unitName: String,
    actions: RiwayatHargaActions,
    reduceMotion: Boolean,
    colors: DagaraColorTokens,
    modifier: Modifier,
) {
    val listState = rememberLazyListState()
    val nearEnd by remember(listState) {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: return@derivedStateOf false
            last >= info.totalItemsCount - 3
        }
    }
    LaunchedEffect(nearEnd, state.items.size, state.hasMore) {
        if (nearEnd && state.hasMore && state.loadMoreError == null) actions.onLoadNextPage()
    }
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 16.dp),
        modifier = modifier.fillMaxWidth().testTag("riwayat-harga-daftar"),
    ) {
        when {
            state.isLoading -> item(key = "loading") {
                Box(modifier = Modifier.testTag("riwayat-harga-kerangka")) {
                    SkeletonCard(count = 3, gutter = 0.dp, colors = colors, reduceMotion = reduceMotion)
                }
            }
            state.error != null -> item(key = "error") {
                EmptyStateBlock(
                    icon = ProdukIcons.PriceTag,
                    title = "Riwayat belum bisa dimuat",
                    message = state.error,
                    actionLabel = "Coba lagi",
                    onAction = actions.onRetry,
                    colors = colors,
                    actionTestTag = "riwayat-harga-coba-lagi",
                )
            }
            state.items.isEmpty() -> item(key = "empty") {
                EmptyStateBlock(
                    icon = ProdukIcons.PriceTag,
                    title = "Belum ada perubahan harga",
                    message = if (state.filter == RiwayatHargaFilter.ALL) "Perubahan harga produk ini akan tercatat di sini."
                    else "Belum ada perubahan untuk ${state.filter.label.lowercase()}.",
                    actionLabel = null,
                    onAction = null,
                    colors = colors,
                    actionTestTag = "riwayat-harga-kosong",
                )
            }
            else -> {
                itemsIndexed(state.items, key = { _, item -> "${item.field}-${item.id}" }) { index, change ->
                    HistoryRow(change.toRow(unitName), index == 0, index == state.items.lastIndex, colors)
                }
                item(key = "footer") {
                    RiwayatLoadMoreFooter(
                        isLoadingMore = state.isLoadingMore,
                        loadMoreError = state.loadMoreError,
                        hasMore = state.hasMore,
                        loadedCount = state.items.size,
                        unitLabel = "perubahan",
                        gutter = 0.dp,
                        reduceMotion = reduceMotion,
                        colors = colors,
                        onRetry = actions.onLoadNextPage,
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryRow(row: RiwayatHargaRow, isFirst: Boolean, isLast: Boolean, colors: DagaraColorTokens) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .cardSegment(isFirst, isLast, colors.permukaan, colors.garis)
            .semantics(mergeDescendants = true) {}
            .heightIn(min = 68.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val small = produkTextStyle(13.sp, 18.sp, color = colors.teksKedua)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = row.title, style = produkTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks))
            row.origin?.let { Text(text = it, style = small) }
            Text(text = row.meta, style = small, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = row.value,
                style = produkTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks, tabularNumbers = true),
            )
            Text(text = row.previous, style = small)
        }
    }
}
