package id.dagara.app.ui.kasir.penawaran

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import id.dagara.app.data.model.QuotationDetail
import id.dagara.app.data.model.QuotationStatus
import id.dagara.app.data.model.QuotationSummary
import id.dagara.app.ui.kasir.shared.PagedState
import id.dagara.app.ui.keuangan.shared.KeuanganPeriodPreset
import id.dagara.app.ui.keuangan.shared.resolvePeriodRange
import id.dagara.app.ui.theme.DagaraColorTokens
import java.time.LocalDate

/** Status yang berlaku menurut server hari ini. Kedaluwarsa bukan status tersimpan, tetapi bisa disaring server. */
internal enum class PenawaranStatus(val label: String) {
    DRAFT("Draf"),
    SENT("Terkirim"),
    EXPIRED("Kedaluwarsa"),
    CONVERTED("Jadi penjualan"),
    CANCELLED("Dibatalkan"),
    ;

    /** Masih bisa dimuat ke keranjang dan dibatalkan. */
    val isOpen: Boolean get() = this == DRAFT || this == SENT || this == EXPIRED

    fun color(colors: DagaraColorTokens): Color = when (this) {
        DRAFT -> colors.teksPeringatan
        SENT -> colors.tautan
        EXPIRED -> colors.merah
        CONVERTED -> colors.hijau
        CANCELLED -> colors.teksKedua
    }
}

private fun effectiveStatus(status: QuotationStatus, isExpired: Boolean): PenawaranStatus = when {
    isExpired -> PenawaranStatus.EXPIRED
    else -> PenawaranStatus.valueOf(status.name)
}

internal val QuotationSummary.effectiveStatus: PenawaranStatus get() = effectiveStatus(status, isExpired)
internal val QuotationDetail.effectiveStatus: PenawaranStatus get() = effectiveStatus(status, isExpired)

internal enum class PenawaranSort(val label: String) {
    NEWEST("Terbaru"),
    OLDEST("Terlama"),
    HIGHEST("Nilai terbesar"),
}

@Immutable
internal data class PenawaranFilter(
    val status: PenawaranStatus? = null,
    val period: KeuanganPeriodPreset = KeuanganPeriodPreset.SEMUA,
    val start: LocalDate? = null,
    val end: LocalDate? = null,
    val sort: PenawaranSort = PenawaranSort.NEWEST,
) {
    fun range(today: LocalDate): Pair<LocalDate?, LocalDate?> = resolvePeriodRange(period, start ?: today, end ?: today, today)
}

@Immutable
internal data class PenawaranDetail(
    val id: String,
    val quotation: QuotationDetail? = null,
    val isLoading: Boolean = true,
    val error: String? = null,
    /** Ubah status atau berbagi yang gagal; tetap tertulis walau detailnya dimuat ulang. */
    val actionError: String? = null,
    /** Status sedang dikirim ke server. */
    val isChanging: Boolean = false,
    val isConfirmingCancel: Boolean = false,
)

@Immutable
internal data class PenawaranUiState(
    val query: String = "",
    val filter: PenawaranFilter = PenawaranFilter(),
    val list: PagedState<QuotationSummary> = PagedState(),
    val detail: PenawaranDetail? = null,
    /** Kegagalan di daftar, mis. penawarannya sudah tidak ada; menetap sampai ditutup. */
    val failure: String? = null,
)
