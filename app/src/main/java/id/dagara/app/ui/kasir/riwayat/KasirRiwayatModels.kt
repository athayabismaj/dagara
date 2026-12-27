package id.dagara.app.ui.kasir.riwayat

import androidx.compose.runtime.Immutable
import id.dagara.app.data.model.CashTransaction
import id.dagara.app.data.transactions.PhoneSaleState
import id.dagara.app.data.transactions.UncertainReversal
import id.dagara.app.ui.common.toRupiahText
import id.dagara.app.ui.transaksi.SalesHistorySort
import id.dagara.app.ui.transaksi.riwayat.RiwayatPenjualanUiState
import java.math.BigDecimal
import java.time.Instant
import java.time.OffsetDateTime

@Immutable
internal data class KasirRiwayatUiState(
    val list: RiwayatPenjualanUiState,
    /** Baris yang hanya ada di HP, menurut id barisnya. */
    val phoneRows: Map<String, PhoneSaleState> = emptyMap(),
    /** Penjualan di HP yang tidak ikut dihitung server. */
    val unsentCount: Int = 0,
    val unsentTotal: BigDecimal = BigDecimal.ZERO,
    /** Pembatalan dan refund yang jawabannya belum pasti, dari nota mana pun. */
    val uncertainReversals: List<UncertainReversal> = emptyList(),
    val shiftNote: String? = null,
) {
    /** Yang sudah sampai di server tetapi menunggu keputusan pemilik; bagian dari [unsentCount]. */
    val inReviewCount: Int get() = phoneRows.values.count { it == PhoneSaleState.IN_REVIEW }

    /** Kata cari berlaku untuk semua tanggal; periodenya kembali saat kata carinya dihapus. */
    val isSearchingAllDates: Boolean get() = list.query.isNotBlank()
}

/** Judul dan isi pemberitahuan untuk nota yang belum masuk hitungan server. */
internal fun KasirRiwayatUiState.unsentNotice(): Pair<String, String> {
    val total = if (list.summary == null) "Totalnya ${unsentTotal.toRupiahText()}." else "${unsentTotal.toRupiahText()} belum termasuk di total penjualan."
    return when (inReviewCount) {
        0 -> "$unsentCount transaksi belum terkirim" to total
        unsentCount -> "$unsentCount transaksi menunggu keputusan pemilik" to total
        else -> "$unsentCount transaksi belum tercatat di server" to "$inReviewCount di antaranya menunggu keputusan pemilik. $total"
    }
}

/** Urutan yang sama dengan server, untuk menempatkan nota di HP di antara baris server. */
internal fun SalesHistorySort.isBefore(first: CashTransaction, second: CashTransaction): Boolean = when (this) {
    SalesHistorySort.TERBARU -> {
        val a = first.createdAt.toInstantOrNull()
        val b = second.createdAt.toInstantOrNull()
        a != null && b != null && a >= b
    }
    SalesHistorySort.NOMINAL_TERBESAR -> first.total >= second.total
    SalesHistorySort.NO_STRUK -> first.receiptId.compareTo(second.receiptId, ignoreCase = true) <= 0
}

internal fun SalesHistorySort.sort(sales: List<CashTransaction>): List<CashTransaction> =
    sales.sortedWith { a, b -> if (isBefore(a, b)) { if (isBefore(b, a)) 0 else -1 } else 1 }

private fun String.toInstantOrNull(): Instant? =
    runCatching { OffsetDateTime.parse(trim()).toInstant() }.recoverCatching { Instant.parse(trim()) }.getOrNull()
