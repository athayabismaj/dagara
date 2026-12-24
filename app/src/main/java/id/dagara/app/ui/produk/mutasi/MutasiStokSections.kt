package id.dagara.app.ui.produk.mutasi

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.CatalogStockStatus
import id.dagara.app.data.model.StockMutation
import id.dagara.app.data.model.StockMutationPage
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.shared.KeuanganDateTile
import id.dagara.app.ui.keuangan.shared.ListCard
import id.dagara.app.ui.produk.detail.ProdukTile
import id.dagara.app.ui.produk.produkTextStyle
import id.dagara.app.ui.produk.shared.ProdukDropdownButton
import id.dagara.app.ui.produk.shared.ProdukListRow
import id.dagara.app.ui.produk.shared.ProdukSummaryRow
import id.dagara.app.ui.produk.shared.RowStatus
import id.dagara.app.ui.produk.shared.formatProdukQty
import id.dagara.app.ui.produk.shared.formatProdukQtyUnit
import id.dagara.app.ui.produk.stok.stockStatusLabel
import id.dagara.app.ui.settings.ProfileModalSheetOrDialog
import id.dagara.app.ui.theme.DagaraColorTokens
import java.time.ZoneId

@Composable
internal fun MutasiProductHead(state: MutasiStokUiState, card: StockMutationPage, colors: DagaraColorTokens) = Row(
    modifier = Modifier.fillMaxWidth().padding(top = 4.dp).testTag("mutasi-stok-produk"),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    ProdukTile(photoUrl = state.product?.photoUrl, isLarge = true, colors = colors)
    Column(modifier = Modifier.weight(1f)) {
        Text(
            text = card.productName,
            style = produkTextStyle(17.sp, 24.sp, FontWeight.Bold, colors.teks),
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = listOf(card.sku, card.categoryName).filter(String::isNotBlank).joinToString(" · "),
            style = produkTextStyle(13.sp, 18.sp, color = colors.teksKedua),
        )
        if (state.product?.isActive == false) {
            Text(
                text = "Nonaktif, tidak tampil di kasir",
                style = produkTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teksKedua),
            )
        }
    }
}

/** Posisi stok sekarang, tidak mengikuti periode; harga beli dan nilai hanya untuk pemilik. */
@Composable
internal fun StockNowCard(
    state: MutasiStokUiState,
    card: StockMutationPage,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
) = ListCard(colors = colors, modifier = modifier) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .testTag("mutasi-stok-saat-ini")
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val secondary = produkTextStyle(13.sp, 18.sp, color = colors.teksKedua, tabularNumbers = true)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(text = "Stok saat ini", style = secondary, modifier = Modifier.weight(1f))
            state.stock?.let { StockStatusText(it.status, colors) }
        }
        Row {
            Text(
                text = formatProdukQty(card.currentStock),
                style = produkTextStyle(
                    fontSize = if (isTablet) 28.sp else 26.sp,
                    lineHeight = if (isTablet) 36.sp else 34.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.teks,
                    tabularNumbers = true,
                ),
                modifier = Modifier.alignByBaseline(),
            )
            Text(
                text = state.unitName,
                style = produkTextStyle(15.sp, 22.sp, FontWeight.Medium, colors.teksKedua),
                modifier = Modifier.padding(start = 4.dp).alignByBaseline(),
            )
        }
        stockNote(state)?.let { Text(text = it, style = secondary) }
        unitCostText(state, ::formatRupiahFull)?.let { cost ->
            Text(text = cost, style = secondary, modifier = Modifier.testTag("mutasi-stok-harga-beli"))
        }
    }
}

@Composable
private fun StockStatusText(status: CatalogStockStatus, colors: DagaraColorTokens) {
    val color = when (status) {
        CatalogStockStatus.OUT -> colors.merah
        CatalogStockStatus.LOW -> colors.kuning
        CatalogStockStatus.SAFE -> null
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (color != null) Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(color))
        Text(
            text = stockStatusLabel(status).text,
            style = produkTextStyle(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = if (color != null) FontWeight.SemiBold else FontWeight.Normal,
                color = color ?: colors.teksKedua,
            ),
        )
    }
}

/** Selisih bersih, masuk, dan keluar seluruh periode menurut server; bukan jumlah baris yang tampil. */
@Composable
internal fun MutationSummary(state: MutasiStokUiState, colors: DagaraColorTokens, onPickPeriod: () -> Unit) {
    val summary = state.summary
    val period = state.period.label(state.today)
    ProdukSummaryRow(
        title = "Riwayat mutasi",
        caption = period,
        value = summary?.let { signedQty(it.netQty) }.orEmpty(),
        unit = state.unitName.takeIf { summary != null },
        note = summary?.let { "Masuk ${formatProdukQty(it.inQty)} · keluar ${formatProdukQty(it.outQty)}" }.orEmpty(),
        colors = colors,
        testTag = "mutasi-stok-ringkasan",
        captionSlot = {
            ProdukDropdownButton(
                label = period,
                description = "Ubah periode, sekarang $period",
                testTag = "mutasi-stok-periode",
                colors = colors,
                isFlush = true,
                onClick = onPickPeriod,
            )
        },
    )
}

@Composable
internal fun LedgerCheckLine(state: MutasiStokUiState, colors: DagaraColorTokens) {
    if (state.isLoading) return
    val check = ledgerCheck(state) ?: return
    val color = if (check.isMatched) colors.teksKedua else colors.kuning
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 8.dp).testTag("mutasi-stok-saldo-buku"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = if (check.isMatched) KeuanganIcons.Check else KeuanganIcons.Alert,
            contentDescription = null,
            tint = color,
            modifier = Modifier.padding(top = 1.dp).size(16.dp),
        )
        Text(
            text = check.text,
            style = produkTextStyle(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = if (check.isMatched) FontWeight.Normal else FontWeight.SemiBold,
                color = color,
            ),
        )
    }
}

@Composable
internal fun MutationRow(
    mutation: StockMutation,
    state: MutasiStokUiState,
    isFirst: Boolean,
    isLast: Boolean,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
) = ProdukListRow(
    title = mutationLabel(mutation.type),
    caption = mutationCaption(mutation, state.zone),
    value = mutationChangeText(mutation, state.unitName),
    status = RowStatus("Sisa ${formatProdukQtyUnit(mutation.balanceAfter, state.unitName)}"),
    isMuted = false,
    clickLabel = "Lihat rincian",
    testTag = "mutasi-stok-baris-${mutation.id}",
    isFirst = isFirst,
    isLast = isLast,
    isTablet = isTablet,
    colors = colors,
    wrapsLargeText = true,
    leading = {
        KeuanganDateTile(date = mutationTime(mutation.occurredAt, state.zone)?.toLocalDate(), today = state.today, colors = colors)
    },
    onClick = onClick,
)

@Composable
internal fun MutationDetailSheet(
    mutation: StockMutation,
    unitName: String,
    zone: ZoneId,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onDismiss: () -> Unit,
) = ProfileModalSheetOrDialog(
    isTablet = isTablet,
    dismissEnabled = true,
    colors = colors,
    onDismiss = onDismiss,
    testTag = "mutasi-stok-rincian",
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = mutationLabel(mutation.type),
            style = produkTextStyle(18.sp, 26.sp, FontWeight.Bold, colors.teks),
            modifier = Modifier.padding(bottom = 8.dp).semantics { heading() },
        )
        val details = mutationDetails(mutation, unitName, zone)
        details.forEachIndexed { index, (label, value) ->
            Row(
                modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(text = label, style = produkTextStyle(14.sp, 20.sp, color = colors.teksKedua))
                Text(
                    text = value,
                    style = produkTextStyle(14.sp, 20.sp, FontWeight.SemiBold, colors.teks, tabularNumbers = true)
                        .copy(textAlign = TextAlign.End),
                    modifier = Modifier.weight(1f),
                )
            }
            if (index < details.lastIndex) HorizontalDivider(thickness = 1.dp, color = colors.garis)
        }
    }
}
