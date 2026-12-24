package id.dagara.app.ui.produk.mutasi

import id.dagara.app.data.model.StockMutation
import id.dagara.app.data.model.StockMutationPage
import id.dagara.app.data.model.StockMutationSummary
import id.dagara.app.ui.produk.detail.sampleDetailProdukState
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId

/** Contoh dari desain ditambah jenis mutasi lain, untuk preview dan screenshot. */
internal fun sampleMutasiStokState(): MutasiStokUiState {
    val today = LocalDate.of(2026, 12, 19)
    val detail = sampleDetailProdukState().detail
    return MutasiStokUiState(
        period = MutasiPeriod.thisMonth(today),
        today = today,
        zone = ZoneId.of("Asia/Jakarta"),
        canSeeValue = true,
        outletId = "outlet-1",
        product = detail?.product,
        stock = detail?.stock,
        card = StockMutationPage(
            outletId = "outlet-1",
            sku = "ATP-005",
            productName = "Asbes Gelombang Kecil 180x105",
            categoryName = "Atap & Seng",
            unitName = "lembar",
            currentStock = BigDecimal("9"),
            ledgerBalance = BigDecimal("9"),
            reconciled = true,
            mutations = emptyList(),
            total = 12,
            summary = null,
        ),
        mutations = listOf(
            sampleMutation(12, "SALE", "-6", "9", "2026-12-19T17:02", "TRX-19122026-01-077"),
            sampleMutation(11, "SALE", "-4", "15", "2026-12-18T13:24", "TRX-18122026-03-085"),
            sampleMutation(10, "DAMAGE", "-2", "19", "2026-12-16T17:03", "ADJ-16122026-004", "Pecah saat bongkar muat", "Hendra"),
            sampleMutation(9, "PURCHASE", "10", "21", "2026-12-15T14:39", "PBL-15122026-002"),
            sampleMutation(8, "COST_ADJUSTMENT", "0", "11", "2026-12-13T17:01", "PBL-13122026-001"),
            sampleMutation(7, "OPNAME", "0", "11", "2026-12-12T10:59", "ADJ-12122026-001"),
            sampleMutation(6, "REFUND", "1.5", "11", "2026-12-11T10:07", "RFD-11122026-001"),
        ),
        summary = StockMutationSummary(BigDecimal("19"), BigDecimal("48"), BigDecimal("-29"), 12),
        hasMore = true,
        isLoading = false,
    )
}

private fun sampleMutation(
    seq: Long,
    type: String,
    change: String,
    balance: String,
    time: String,
    document: String,
    notes: String? = null,
    by: String? = null,
) = StockMutation(
    id = "m$seq",
    seq = seq,
    type = type,
    change = BigDecimal(change),
    balanceAfter = BigDecimal(balance),
    documentNumber = document,
    notes = notes,
    occurredAt = "$time:00+07:00",
    createdByName = by,
)
