package id.dagara.app.ui.keuangan

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs

/** Aksi yang dapat dipicu dari halaman Keuangan. */
enum class KeuanganActionId {
    DAILY_CASH,
    REPORTS,
    RECEIVABLES,
    SUPPLIER_DEBTS,
}

/** Izin efektif yang menyaring kartu ringkasan dan baris menu di halaman Keuangan. */
@Immutable
data class KeuanganCapabilities(
    val canViewCashSessions: Boolean = true,
    val canViewReports: Boolean = true,
    val canViewReceivables: Boolean = true,
    val canViewPayables: Boolean = true,
)

@Immutable
data class KeuanganUiState(
    val userName: String = "Pemilik",
    val role: String = "OWNER",
    val storeName: String = "",
    val isPrinterConfigured: Boolean = true,
    val openShiftCount: Int = 0,
    val openCashTotal: Long = 0L,
    /** Setoran terakhir dari shift yang paling akhir ditutup; null bila belum pernah ada shift tutup. */
    val lastClosedDeposit: Long? = null,
    val hasAnyClosedShift: Boolean = false,
    val receivablesOutstanding: Long = 0L,
    val receivablesOverdueCount: Long = 0L,
    val payablesOutstanding: Long = 0L,
    val payablesOverdueCount: Long = 0L,
    val hasLoadedCash: Boolean = false,
    val hasLoadedDashboard: Boolean = false,
    val loading: Boolean = false,
    val error: String? = null,
    val capabilities: KeuanganCapabilities = KeuanganCapabilities(),
) {
    val cashLoading: Boolean get() = loading && !hasLoadedCash
    val debtLoading: Boolean get() = loading && !hasLoadedDashboard
}

@Immutable
internal data class KeuanganMenuRowModel(
    val id: KeuanganActionId,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
)

@Immutable
internal data class KeuanganMenuGroupModel(
    val key: String,
    val title: String,
    val rows: List<KeuanganMenuRowModel>,
)

internal fun buildKeuanganMenuGroups(capabilities: KeuanganCapabilities): List<KeuanganMenuGroupModel> {
    val kasLaporanRows = buildList {
        if (capabilities.canViewCashSessions) {
            add(
                KeuanganMenuRowModel(
                    id = KeuanganActionId.DAILY_CASH,
                    title = "Kas harian",
                    subtitle = "Cek setoran shift dan pengeluaran",
                    icon = KeuanganIcons.ClipCheck,
                )
            )
        }
        if (capabilities.canViewReports) {
            add(
                KeuanganMenuRowModel(
                    id = KeuanganActionId.REPORTS,
                    title = "Laporan",
                    subtitle = "Lihat penjualan, laba, dan stok",
                    icon = KeuanganIcons.ChartUp,
                )
            )
        }
    }
    val tagihanRows = buildList {
        if (capabilities.canViewReceivables) {
            add(
                KeuanganMenuRowModel(
                    id = KeuanganActionId.RECEIVABLES,
                    title = "Piutang pelanggan",
                    subtitle = "Tagih dan catat cicilan pelanggan",
                    icon = KeuanganIcons.Inbox,
                )
            )
        }
        if (capabilities.canViewPayables) {
            add(
                KeuanganMenuRowModel(
                    id = KeuanganActionId.SUPPLIER_DEBTS,
                    title = "Hutang supplier",
                    subtitle = "Catat dan bayar tagihan supplier",
                    icon = KeuanganIcons.Outbox,
                )
            )
        }
    }
    return buildList {
        if (kasLaporanRows.isNotEmpty()) {
            add(KeuanganMenuGroupModel(key = "kas-laporan", title = "Kas & laporan", rows = kasLaporanRows))
        }
        if (tagihanRows.isNotEmpty()) {
            add(KeuanganMenuGroupModel(key = "tagihan", title = "Tagihan", rows = tagihanRows))
        }
    }
}

private val idSymbols = DecimalFormatSymbols(Locale.forLanguageTag("id-ID")).apply {
    groupingSeparator = '.'
    decimalSeparator = ','
}

internal data class CompactRupiahParts(
    val negative: Boolean,
    val number: String,
    val unit: String,
)

/**
 * Format angka ringkasan sesuai `warna.json`:
 * ≥ 1 juta diringkas 2 desimal tanpa nol di belakang ("19,16" + "jt", "1,2" + "jt").
 * < 1 juta ditulis lengkap ("418.500" + "").
 */
internal fun formatCompactRupiahParts(amount: Long): CompactRupiahParts {
    val negative = amount < 0L
    val absValue = abs(amount)
    return if (absValue >= 1_000_000L) {
        val formatted = DecimalFormat("0.##", idSymbols).format(absValue / 1_000_000.0)
        CompactRupiahParts(negative = negative, number = formatted, unit = "jt")
    } else {
        val formatted = DecimalFormat("#,##0", idSymbols).format(absValue)
        CompactRupiahParts(negative = negative, number = formatted, unit = "")
    }
}

/** Format rupiah penuh memakai tanda minus U+2212 sesuai desain (`Rp 418.500`, `−Rp 5.000`). */
internal fun formatRupiahFull(amount: Long): String {
    val sign = if (amount < 0L) "−" else ""
    val formatted = DecimalFormat("#,##0", idSymbols).format(abs(amount))
    return "${sign}Rp $formatted"
}

internal fun formatRupiahSpoken(amount: Long): String {
    val parts = formatCompactRupiahParts(amount)
    val prefix = if (parts.negative) "minus " else ""
    return if (parts.unit == "jt") {
        "${prefix}Rp ${parts.number} juta"
    } else {
        "${prefix}Rp ${parts.number}"
    }
}

internal fun cashDrawerCaption(state: KeuanganUiState): String = when {
    state.cashLoading -> "Memuat…"
    !state.hasLoadedCash -> "Gagal dimuat"
    state.openShiftCount > 0 -> "Dari ${state.openShiftCount} shift yang buka"
    state.hasAnyClosedShift && state.lastClosedDeposit != null ->
        "Setoran terakhir ${formatRupiahFull(state.lastClosedDeposit)}"
    else -> "Belum ada setoran"
}

internal fun debtSummaryCaption(outstanding: Long, overdueCount: Long, loaded: Boolean, loading: Boolean): String = when {
    loading -> "Memuat…"
    !loaded -> "Gagal dimuat"
    overdueCount > 0L -> "$overdueCount nota lewat tempo"
    outstanding > 0L -> "Belum ada yang lewat tempo"
    else -> "Tidak ada tagihan"
}

internal object KeuanganDimens {
    val tepiHP = 16.dp
    val tepiTablet = 32.dp
    val jarakBagianHP = 24.dp
    val jarakBagianTablet = 28.dp
    val jarakKartuHP = 12.dp
    val jarakKartuTablet = 16.dp
    val ruangBawahHP = 32.dp
    val isiAtasTablet = 24.dp
    val isiBawahTablet = 48.dp
    val lebarIsiMaks = 880.dp
    val jarakKolomMendatar = 20.dp
    val sudutKartu = 12.dp
    val tinggiBarisHP = 64.dp
    val tinggiBarisTablet = 68.dp
    val ikonBaris = 20.dp
    val titikStatus = 8.dp
    val kerangkaLebar = 56.dp
    val kerangkaTinggi = 28.dp
}

/** Gaya teks Keuangan: Plus Jakarta Sans dengan kotak baris penuh seperti CSS `line-height`. */
internal fun keuanganTextStyle(
    fontSize: TextUnit,
    lineHeight: TextUnit,
    fontWeight: FontWeight = FontWeight.Normal,
    color: Color = Color.Unspecified,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    tabularNumbers: Boolean = false,
): TextStyle = berandaTextStyle(
    fontSize = fontSize,
    lineHeight = lineHeight,
    fontWeight = fontWeight,
    color = color,
    letterSpacing = letterSpacing,
    tabularNumbers = tabularNumbers,
).copy(
    lineHeightStyle = LineHeightStyle(
        alignment = LineHeightStyle.Alignment.Center,
        trim = LineHeightStyle.Trim.None,
    ),
)

internal fun sampleKeuanganUiState(): KeuanganUiState = KeuanganUiState(
    userName = "Hendra Wijaya",
    role = "OWNER",
    storeName = "Toko Bangunan Demo",
    isPrinterConfigured = false,
    openShiftCount = 2,
    openCashTotal = 488_500L,
    lastClosedDeposit = 418_500L,
    hasAnyClosedShift = true,
    receivablesOutstanding = 19_164_971L,
    receivablesOverdueCount = 24L,
    payablesOutstanding = 68_806_800L,
    payablesOverdueCount = 3L,
    hasLoadedCash = true,
    hasLoadedDashboard = true,
    loading = false,
)
