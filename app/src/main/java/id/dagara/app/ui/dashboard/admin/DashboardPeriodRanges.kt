package id.dagara.app.ui.dashboard.admin

import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** Jenis periode kartu "Penjualan bersih" di beranda pemilik. */
internal enum class DashboardPeriodKind {
    DAY,
    WEEK,
    MONTH,
    CUSTOM;

    companion object {
        /**
         * Sama dengan pemetaan `toDashboardUiState`: 7 = Minggu, 30 = Bulan,
         * 0 + rentang = Kustom, selain itu Hari.
         */
        fun from(periodDays: Int, hasCustomRange: Boolean): DashboardPeriodKind = when {
            periodDays == 0 && hasCustomRange -> CUSTOM
            periodDays == 7 -> WEEK
            periodDays == 30 -> MONTH
            else -> DAY
        }
    }
}

/** Rentang tanggal bisnis (inklusif) dalam zona waktu usaha. */
internal data class BusinessDateRange(val start: LocalDate, val end: LocalDate) {
    init {
        require(!end.isBefore(start)) { "end ($end) sebelum start ($start)" }
    }

    val dayCount: Long get() = ChronoUnit.DAYS.between(start, end) + 1L

    fun covers(date: LocalDate): Boolean = !date.isBefore(start) && !date.isAfter(end)
}

internal data class DashboardPeriodRanges(
    val kind: DashboardPeriodKind,
    val current: BusinessDateRange,
    val previous: BusinessDateRange,
)

/**
 * Rencana panggilan `/reports/sales` untuk satu periode.
 *
 * - [reportRange]: laporan periode (ringkasan & rincian). Untuk Hari, rentangnya seri tren 7 hari
 *   karena angka kartu diambil dari `dashboard.today` dan pembanding dari seri harian (kemarin).
 * - [trendRange]: seri tren grafik bila [reportRange] tidak mencakupnya; `null` bila tidak perlu.
 * - [previousRange]: rentang pembanding bila perlu panggilan sendiri; `null` untuk Hari.
 */
internal data class DashboardFetchPlan(
    val ranges: DashboardPeriodRanges,
    val reportRange: BusinessDateRange,
    val trendRange: BusinessDateRange?,
    val previousRange: BusinessDateRange?,
) {
    val kind: DashboardPeriodKind get() = ranges.kind
}

internal object DashboardPeriodRules {
    /** Jendela seri grafik tren beranda (tidak berubah): hari ini dan 6 hari sebelumnya. */
    private const val TREND_WINDOW_DAYS = 7L

    /**
     * Tanggal bisnis "hari ini" menurut zona waktu USAHA, bukan zona HP.
     * Utama: `businessDate` dari server. Cadangan: jam [clock] di zona [timezone] usaha.
     * Zona [clock] hanya dipakai bila zona usaha juga tidak valid.
     */
    fun resolveBusinessToday(businessDate: String, timezone: String, clock: Clock): LocalDate {
        runCatching { LocalDate.parse(businessDate.trim().take(10)) }
            .getOrNull()
            ?.let { return it }
        val zone = runCatching { ZoneId.of(timezone.trim()) }.getOrNull() ?: clock.zone
        return LocalDate.now(clock.withZone(zone))
    }

    fun trendRange(today: LocalDate): BusinessDateRange =
        BusinessDateRange(today.minusDays(TREND_WINDOW_DAYS - 1L), today)

    fun ranges(
        kind: DashboardPeriodKind,
        today: LocalDate,
        customStart: LocalDate? = null,
        customEnd: LocalDate? = null,
    ): DashboardPeriodRanges = when (kind) {
        DashboardPeriodKind.DAY -> {
            val yesterday = today.minusDays(1)
            DashboardPeriodRanges(
                kind = kind,
                current = BusinessDateRange(today, today),
                previous = BusinessDateRange(yesterday, yesterday),
            )
        }
        DashboardPeriodKind.WEEK -> {
            val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            DashboardPeriodRanges(
                kind = kind,
                current = BusinessDateRange(monday, today),
                previous = BusinessDateRange(monday.minusWeeks(1), today.minusWeeks(1)),
            )
        }
        DashboardPeriodKind.MONTH -> {
            val firstOfMonth = today.withDayOfMonth(1)
            DashboardPeriodRanges(
                kind = kind,
                current = BusinessDateRange(firstOfMonth, today),
                // minusMonths memotong ke akhir bulan lalu bila bulan lalu lebih pendek (31 Mar -> 28/29 Feb).
                previous = BusinessDateRange(firstOfMonth.minusMonths(1), today.minusMonths(1)),
            )
        }
        DashboardPeriodKind.CUSTOM -> {
            requireNotNull(customStart) { "customStart wajib untuk periode kustom" }
            requireNotNull(customEnd) { "customEnd wajib untuk periode kustom" }
            val current = BusinessDateRange(minOf(customStart, customEnd), maxOf(customStart, customEnd))
            val previousEnd = current.start.minusDays(1)
            DashboardPeriodRanges(
                kind = kind,
                current = current,
                previous = BusinessDateRange(previousEnd.minusDays(current.dayCount - 1L), previousEnd),
            )
        }
    }

    fun fetchPlan(
        kind: DashboardPeriodKind,
        today: LocalDate,
        customStart: LocalDate? = null,
        customEnd: LocalDate? = null,
    ): DashboardFetchPlan {
        val ranges = ranges(kind, today, customStart, customEnd)
        val trend = trendRange(today)
        return when (kind) {
            DashboardPeriodKind.DAY -> DashboardFetchPlan(
                ranges = ranges,
                reportRange = trend,
                trendRange = null,
                previousRange = null,
            )
            DashboardPeriodKind.WEEK, DashboardPeriodKind.MONTH -> DashboardFetchPlan(
                ranges = ranges,
                reportRange = ranges.current,
                trendRange = if (ranges.current.covers(trend.start)) null else trend,
                previousRange = ranges.previous,
            )
            // Grafik kustom tetap memakai seri laporan kustom (perilaku lama).
            DashboardPeriodKind.CUSTOM -> DashboardFetchPlan(
                ranges = ranges,
                reportRange = ranges.current,
                trendRange = null,
                previousRange = ranges.previous,
            )
        }
    }
}
