package id.dagara.app.ui.produk.mutasi

import androidx.compose.runtime.Immutable
import id.dagara.app.data.model.CatalogStock
import id.dagara.app.data.model.ProductStock
import id.dagara.app.data.model.StockMutation
import id.dagara.app.data.model.StockMutationPage
import id.dagara.app.data.model.StockMutationSummary
import id.dagara.app.ui.keuangan.shared.KeuanganPeriodPreset
import id.dagara.app.ui.keuangan.shared.formatDateWithYear
import id.dagara.app.ui.keuangan.shared.resolvePeriodRange
import id.dagara.app.ui.produk.shared.formatProdukQty
import id.dagara.app.ui.produk.shared.formatProdukQtyUnit
import id.dagara.app.ui.produk.shared.formatRupiahRingkas
import id.dagara.app.ui.transaksi.formatCountId
import id.dagara.app.ui.transaksi.formatPeriodButtonLabel
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId

/** Periode mutasi; tanggal memakai zona waktu usaha, sama dengan saringan server. */
@Immutable
internal data class MutasiPeriod(
    val preset: KeuanganPeriodPreset = KeuanganPeriodPreset.BULAN_INI,
    val customStart: LocalDate,
    val customEnd: LocalDate,
) {
    fun range(today: LocalDate): Pair<LocalDate?, LocalDate?> = resolvePeriodRange(preset, customStart, customEnd, today)

    fun label(today: LocalDate): String = formatPeriodButtonLabel(preset, customStart, customEnd, today)

    companion object {
        fun thisMonth(today: LocalDate) = MutasiPeriod(customStart = today.withDayOfMonth(1), customEnd = today)
    }
}

@Immutable
internal data class MutasiStokUiState(
    val period: MutasiPeriod,
    val today: LocalDate,
    val zone: ZoneId,
    val canSeeValue: Boolean = false,
    val outletId: String? = null,
    /** Foto, satuan, minimum, dan nilai stok di outlet yang sama; `null` bila gagal dimuat. */
    val product: ProductStock? = null,
    val stock: CatalogStock? = null,
    /** Posisi stok dan pencocokan saldo dari jawaban terakhir; daftar mutasinya ada di [mutations]. */
    val card: StockMutationPage? = null,
    val mutations: List<StockMutation> = emptyList(),
    /** Total masuk dan keluar seluruh periode, dari server. */
    val summary: StockMutationSummary? = null,
    val hasMore: Boolean = false,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val loadMoreError: String? = null,
    val error: String? = null,
    val note: String? = null,
    /** Naik setiap periode atau outlet diganti; daftar digulir ke atas. */
    val contentToken: Int = 0,
) {
    val unitName: String get() = product?.unitName?.takeIf(String::isNotBlank) ?: card?.unitName.orEmpty()
    val effectiveOutletId: String? get() = outletId ?: card?.outletId
}

/** Istilah semua jenis mutasi server. Jenis yang belum dikenal tetap tampil, tidak disembunyikan. */
internal fun mutationLabel(type: String): String = when (type) {
    "SALE" -> "Penjualan"
    "VOID" -> "Pembatalan penjualan"
    "REFUND" -> "Refund"
    "PURCHASE" -> "Barang masuk"
    "PURCHASE_VOID" -> "Pembatalan pembelian"
    "OPNAME" -> "Opname"
    "CORRECTION" -> "Koreksi"
    "DAMAGE" -> "Rusak atau retur"
    "OPENING_BALANCE" -> "Saldo awal"
    "COST_ADJUSTMENT" -> "Koreksi harga beli"
    "LEGACY_IMPORT" -> "Data lama"
    else -> "Perubahan stok"
}

/** "+10 lembar", "−2,5 lembar", atau keterangan bila jumlahnya tidak berubah. */
internal fun mutationChangeText(mutation: StockMutation, unitName: String): String =
    if (mutation.change.signum() == 0) {
        when (mutation.type) {
            "COST_ADJUSTMENT" -> "Stok tetap"
            "OPNAME", "CORRECTION" -> "Sesuai"
            // Barang sudah dihitung ulang setelah pembelian itu, jadi pembatalan tidak menariknya.
            "PURCHASE_VOID" -> "Tidak ditarik"
            else -> "Tidak berubah"
        }
    } else {
        signedQtyUnit(mutation.change, unitName)
    }

internal fun signedQtyUnit(quantity: BigDecimal, unitName: String): String =
    signOf(quantity) + formatProdukQtyUnit(quantity.abs(), unitName)

internal fun signedQty(quantity: BigDecimal): String = signOf(quantity) + formatProdukQty(quantity.abs())

private fun signOf(quantity: BigDecimal): String = when (quantity.signum()) {
    1 -> "+"
    -1 -> "−"
    else -> ""
}

/** Waktu kejadian di zona usaha; `null` bila tidak terbaca. */
internal fun mutationTime(occurredAt: String, zone: ZoneId): LocalDateTime? =
    runCatching { OffsetDateTime.parse(occurredAt).atZoneSameInstant(zone).toLocalDateTime() }.getOrNull()

private fun clock(time: LocalDateTime): String = "%02d.%02d".format(time.hour, time.minute)

/** "17.02 · TRX-19122026-01"; nomor tidak ada pada data lama. */
internal fun mutationCaption(mutation: StockMutation, zone: ZoneId): String =
    listOfNotNull(mutationTime(mutation.occurredAt, zone)?.let(::clock), mutation.documentNumber)
        .joinToString(" · ")
        .ifEmpty { "Tanpa nomor" }

internal fun stockNote(state: MutasiStokUiState): String? {
    val product = state.product ?: return null
    val value = state.stock?.stockValue?.takeIf { state.canSeeValue }
    return listOfNotNull(
        "Minimum ${formatProdukQtyUnit(product.minStock, state.unitName)}",
        value?.let { "nilai ${formatRupiahRingkas(it)}" },
    ).joinToString(" · ")
}

/** Harga beli per satuan; kosong tidak ditulis Rp 0. `null` bila tidak berhak atau tidak diketahui. */
internal fun unitCostText(state: MutasiStokUiState, format: (Long) -> String): String? {
    val cost = state.stock?.avgCost?.takeIf { state.canSeeValue } ?: return null
    return if (cost <= 0L) "Harga beli (HPP) belum diisi" else "Harga beli (HPP) ${format(cost)} per ${state.unitName.ifEmpty { "satuan" }}"
}

internal data class LedgerCheck(val text: String, val isMatched: Boolean)

/** Saldo buku dibandingkan server untuk seluruh riwayat, bukan hanya periode yang tampil. */
internal fun ledgerCheck(state: MutasiStokUiState): LedgerCheck? {
    val card = state.card ?: return null
    val count = "${formatCountId(state.summary?.count ?: card.total)} catatan"
    return if (card.reconciled) {
        LedgerCheck("$count, saldo buku cocok dengan stok sistem.", isMatched = true)
    } else {
        val ledger = formatProdukQtyUnit(card.ledgerBalance, state.unitName)
        LedgerCheck(
            "$count. Saldo buku $ledger berbeda dari stok sistem. Hitung ulang barang ini lewat Sesuaikan stok.",
            isMatched = false,
        )
    }
}

/** Rincian satu mutasi: label dan isinya, tanpa baris yang tidak diketahui. */
internal fun mutationDetails(mutation: StockMutation, unitName: String, zone: ZoneId): List<Pair<String, String>> {
    val before = mutation.balanceAfter - mutation.change
    return listOfNotNull(
        mutationTime(mutation.occurredAt, zone)?.let { "Waktu" to "${formatDateWithYear(it.toLocalDate())}, ${clock(it)}" },
        mutation.documentNumber?.let { "Nomor" to it },
        "Stok sebelum" to formatProdukQtyUnit(before, unitName),
        "Perubahan" to mutationChangeText(mutation, unitName),
        "Stok sesudah" to formatProdukQtyUnit(mutation.balanceAfter, unitName),
        mutation.createdByName?.let { "Oleh" to it },
        mutation.notes?.let { "Catatan" to it },
    )
}
