package id.dagara.app.ui.laporan

import androidx.compose.runtime.Immutable
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.isCashUncounted
import id.dagara.app.data.repository.v1.AgingParty
import id.dagara.app.data.repository.v1.AgingReport
import id.dagara.app.data.repository.v1.CashSessionReport
import id.dagara.app.data.repository.v1.CategoryReportItem
import id.dagara.app.data.repository.v1.DailySalesMetrics
import id.dagara.app.data.repository.v1.PaymentMethodReportItem
import id.dagara.app.data.repository.v1.SalesReport
import id.dagara.app.data.repository.v1.StockValuationItem
import id.dagara.app.data.repository.v1.StockValuationReport
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.shared.formatDateShort
import id.dagara.app.ui.keuangan.shared.formatDateWithYear
import id.dagara.app.ui.keuangan.shared.monthShortId
import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs

const val LAPORAN_MAX_RANGE_DAYS = 366L
const val LAPORAN_ROLLING_YEAR_DAYS = 365L
const val LAPORAN_TOP_PRODUCTS_LIMIT = 100
const val LAPORAN_DEFAULT_DAILY_LIMIT = 5
const val LAPORAN_DEFAULT_PRODUCT_LIMIT = 5
const val LAPORAN_DEFAULT_STOCK_LIMIT = 8

enum class LaporanTab(val label: String, val key: String) {
    PENJUALAN("Penjualan", "penjualan"),
    PRODUK("Produk", "produk"),
    SHIFT("Shift", "shift"),
    STOK("Stok", "stok"),
    TAGIHAN("Tagihan", "tagihan"),
}

enum class LaporanPeriodOption(val label: String) {
    HARI_INI("Hari ini"),
    MINGGU_INI("Minggu ini"),
    BULAN_INI("Bulan ini"),
    DUA_BELAS_BULAN("12 bulan terakhir"),
    PILIH_TANGGAL("Pilih tanggal"),
}

enum class LaporanTagihanKind(val label: String, val key: String) {
    PIUTANG("Piutang pelanggan", "piutang"),
    HUTANG("Hutang supplier", "hutang"),
}

enum class LaporanBadgeTone { NEUTRAL, GOOD, AMBER, RED }

@Immutable
data class LaporanDateRange(
    val start: LocalDate,
    val end: LocalDate,
) {
    val dayCount: Long get() = ChronoUnit.DAYS.between(start, end) + 1L
}

@Immutable
data class LaporanPrevRange(
    val start: LocalDate,
    val end: LocalDate,
    val label: String,
)

@Immutable
data class LaporanComparison(
    val arrowAndPercent: String = "",
    val suffixText: String = "",
    val tone: LaporanBadgeTone = LaporanBadgeTone.NEUTRAL,
) {
    val isEmpty: Boolean get() = arrowAndPercent.isEmpty() && suffixText.isEmpty()
}

@Immutable
data class LaporanPaymentMethodRow(
    val key: String,
    val label: String,
    val amount: Long,
    val percentText: String,
)

@Immutable
data class LaporanClosedShiftSummary(
    val closedCount: Int,
    val openCount: Int,
    val openingCash: Long,
    val cashSales: Long,
    val cashInReceivable: Long,
    val manualCashIn: Long = 0L,
    val expenses: Long,
    val cashOutReversal: Long,
    val expectedCash: Long,
    val closingCash: Long,
    val difference: Long,
    /** Shift susulan yang uangnya belum dihitung; selisihnya belum diketahui. */
    val uncountedCount: Int = 0,
)

@Immutable
data class LaporanCashierShiftRow(
    val cashierId: String,
    val cashierName: String,
    val sessionCount: Int,
    val devicesLabel: String,
    val closingCash: Long,
    val difference: Long,
    /** Shift susulan yang uangnya belum dihitung; selisihnya belum diketahui. */
    val uncountedCount: Int = 0,
)

@Immutable
data class LaporanCapabilities(
    val canOpenKasHarian: Boolean = true,
    val canOpenReceivableDetail: Boolean = true,
    val canOpenPayableDetail: Boolean = true,
)

@Immutable
data class LaporanUiState(
    val activeTab: LaporanTab = LaporanTab.PENJUALAN,
    val period: LaporanPeriodOption = LaporanPeriodOption.BULAN_INI,
    val customStart: LocalDate = LocalDate.now().withDayOfMonth(1),
    val customEnd: LocalDate = LocalDate.now(),
    val today: LocalDate = LocalDate.now(),
    val tagihanKind: LaporanTagihanKind = LaporanTagihanKind.PIUTANG,
    val salesReport: SalesReport? = null,
    val prevSalesReport: SalesReport? = null,
    val isLoadingSales: Boolean = false,
    val salesError: String? = null,
    val cashSessionReport: CashSessionReport? = null,
    val isLoadingShift: Boolean = false,
    val shiftError: String? = null,
    val stockReport: StockValuationReport? = null,
    val isLoadingStock: Boolean = false,
    val stockError: String? = null,
    val stockQuery: String = "",
    val showZeroStock: Boolean = false,
    val receivablesAging: AgingReport? = null,
    val payablesAging: AgingReport? = null,
    val isLoadingAging: Boolean = false,
    val agingError: String? = null,
    val expandDaily: Boolean = false,
    val expandProducts: Boolean = false,
    val expandStock: Boolean = false,
    val capabilities: LaporanCapabilities = LaporanCapabilities(),
) {
    val activeRange: LaporanDateRange
        get() = resolveLaporanDateRange(period, customStart, customEnd, today)

    val isPeriodDisabled: Boolean
        get() = activeTab == LaporanTab.STOK || activeTab == LaporanTab.TAGIHAN

    val periodButtonLabel: String
        get() = if (isPeriodDisabled) "Hari ini" else formatLaporanPeriodButtonLabel(period, customStart, customEnd)

    val periodCaption: String
        get() = formatLaporanRangeCaption(period, customStart, customEnd, today)
}

private val idPercentSymbols = DecimalFormatSymbols(Locale.forLanguageTag("id-ID")).apply {
    groupingSeparator = '.'
    decimalSeparator = ','
}

internal fun resolveLaporanDateRange(
    period: LaporanPeriodOption,
    customStart: LocalDate,
    customEnd: LocalDate,
    today: LocalDate,
): LaporanDateRange = when (period) {
    LaporanPeriodOption.HARI_INI -> LaporanDateRange(today, today)
    LaporanPeriodOption.MINGGU_INI -> LaporanDateRange(today.with(DayOfWeek.MONDAY), today)
    LaporanPeriodOption.BULAN_INI -> LaporanDateRange(today.withDayOfMonth(1), today)
    LaporanPeriodOption.DUA_BELAS_BULAN -> LaporanDateRange(today.minusDays(LAPORAN_ROLLING_YEAR_DAYS - 1L), today)
    LaporanPeriodOption.PILIH_TANGGAL -> {
        val start = if (customStart <= customEnd) customStart else customEnd
        val end = if (customStart <= customEnd) customEnd else customStart
        val maxEnd = start.plusDays(LAPORAN_MAX_RANGE_DAYS - 1L)
        LaporanDateRange(start, if (end.isAfter(maxEnd)) maxEnd else end)
    }
}

internal fun resolveLaporanPreviousRange(
    period: LaporanPeriodOption,
    customStart: LocalDate,
    customEnd: LocalDate,
    today: LocalDate,
): LaporanPrevRange? {
    val active = resolveLaporanDateRange(period, customStart, customEnd, today)
    return when (period) {
        LaporanPeriodOption.HARI_INI -> {
            val y = today.minusDays(1)
            LaporanPrevRange(y, y, "kemarin")
        }
        LaporanPeriodOption.MINGGU_INI -> {
            LaporanPrevRange(active.start.minusDays(7), active.start.minusDays(1), "minggu lalu")
        }
        LaporanPeriodOption.BULAN_INI -> {
            val prevStart = active.start.minusMonths(1)
            val endDay = minOf(active.end.dayOfMonth, prevStart.lengthOfMonth())
            LaporanPrevRange(prevStart, prevStart.withDayOfMonth(endDay), "bulan lalu")
        }
        LaporanPeriodOption.DUA_BELAS_BULAN -> null
        LaporanPeriodOption.PILIH_TANGGAL -> {
            val days = active.dayCount
            LaporanPrevRange(active.start.minusDays(days), active.start.minusDays(1), "periode sebelumnya")
        }
    }
}

internal fun formatLaporanRangeText(range: LaporanDateRange): String = when {
    range.start == range.end -> formatDateWithYear(range.start)
    range.start.year == range.end.year && range.start.month == range.end.month ->
        "${range.start.dayOfMonth}–${range.end.dayOfMonth} ${monthShortId[range.end.monthValue - 1]} ${range.end.year}"
    range.start.year == range.end.year ->
        "${formatDateShort(range.start)}–${formatDateShort(range.end)} ${range.end.year}"
    else -> "${formatDateWithYear(range.start)}–${formatDateWithYear(range.end)}"
}

internal fun formatLaporanPeriodButtonLabel(
    period: LaporanPeriodOption,
    customStart: LocalDate,
    customEnd: LocalDate,
): String = when (period) {
    LaporanPeriodOption.PILIH_TANGGAL -> {
        val a = if (customStart <= customEnd) customStart else customEnd
        val b = if (customStart <= customEnd) customEnd else customStart
        if (a == b) formatDateShort(a) else "${formatDateShort(a)}–${formatDateShort(b)}"
    }
    else -> period.label
}

internal fun formatLaporanRangeCaption(
    period: LaporanPeriodOption,
    customStart: LocalDate,
    customEnd: LocalDate,
    today: LocalDate,
): String {
    val range = resolveLaporanDateRange(period, customStart, customEnd, today)
    return formatLaporanRangeText(range)
}

internal fun formatLaporanPercent(numerator: Long, denominator: Long): String {
    if (denominator <= 0L) return "0%"
    val value = numerator.toDouble() * 100.0 / denominator.toDouble()
    val formatted = DecimalFormat("0.#", idPercentSymbols).format(value)
    return "$formatted%"
}

internal fun formatLaporanQty(qty: BigDecimal): String {
    val stripped = qty.stripTrailingZeros()
    val pattern = if (stripped.scale() <= 0) "#,##0" else "#,##0.##"
    return DecimalFormat(pattern, idPercentSymbols).format(stripped)
}

internal fun formatLaporanComparison(
    current: Long,
    previous: Long,
    prevLabel: String,
): LaporanComparison {
    if (previous <= 0L) {
        val text = if (prevLabel == "kemarin") {
            "Kemarin tidak ada penjualan"
        } else {
            "Tidak ada penjualan $prevLabel"
        }
        return LaporanComparison(suffixText = text, tone = LaporanBadgeTone.NEUTRAL)
    }
    val deltaPct = (current - previous).toDouble() * 100.0 / previous.toDouble()
    if (abs(deltaPct) < 0.05) {
        return LaporanComparison(suffixText = "Sama dengan $prevLabel", tone = LaporanBadgeTone.NEUTRAL)
    }
    val absFormatted = DecimalFormat("0.#", idPercentSymbols).format(abs(deltaPct))
    val isUp = deltaPct > 0.0
    return LaporanComparison(
        arrowAndPercent = if (isUp) "▲ $absFormatted%" else "▼ $absFormatted%",
        suffixText = " dari $prevLabel",
        tone = if (isUp) LaporanBadgeTone.GOOD else LaporanBadgeTone.RED,
    )
}

internal fun formatMinusRupiah(amount: Long): String =
    if (amount == 0L) formatRupiahFull(0L) else "−${formatRupiahFull(abs(amount))}"

internal fun buildPaymentMethodRows(items: List<PaymentMethodReportItem>): List<LaporanPaymentMethodRow> {
    val grouped = items.groupBy { it.method.trim().uppercase(Locale.ROOT) }
        .mapValues { (_, list) -> list.sumOf { it.amount } }
    val ordered = mutableListOf<Pair<String, String>>(
        "CASH" to "Tunai",
        "TRANSFER" to "Transfer",
        "QRIS" to "QRIS",
    )
    if (grouped.containsKey("TEMPO")) {
        ordered.add("TEMPO" to "Tempo")
    }
    val knownKeys = ordered.map { it.first }.toSet()
    grouped.keys.filter { it.isNotBlank() && it !in knownKeys }.sorted().forEach { extra ->
        val label = extra.lowercase(Locale.ROOT).replaceFirstChar { it.uppercaseChar() }
        ordered.add(extra to label)
    }
    val total = ordered.sumOf { (key, _) -> grouped[key] ?: 0L }
    return ordered.map { (key, label) ->
        val amount = grouped[key] ?: 0L
        LaporanPaymentMethodRow(
            key = key,
            label = label,
            amount = amount,
            percentText = formatLaporanPercent(amount, total),
        )
    }
}

internal fun filterActiveDailyRows(daily: List<DailySalesMetrics>): List<DailySalesMetrics> =
    daily
        .filter { it.metrics.transactionCount > 0L || it.metrics.refundCount > 0L }
        .sortedByDescending { it.date }

internal fun formatTopProductsCountLabel(count: Int, totalProductsSold: Long? = null): String = when {
    totalProductsSold != null -> "$totalProductsSold produk"
    count >= LAPORAN_TOP_PRODUCTS_LIMIT -> "$LAPORAN_TOP_PRODUCTS_LIMIT+ produk"
    else -> "$count produk"
}

internal fun totalCategorySales(categories: List<CategoryReportItem>): Long =
    categories.sumOf { it.sales.coerceAtLeast(0L) }

internal fun aggregateClosedShiftSummary(sessions: List<CashSession>): LaporanClosedShiftSummary {
    val openCount = sessions.count { it.status.equals("OPEN", ignoreCase = true) }
    val closed = sessions.filter { !it.status.equals("OPEN", ignoreCase = true) }
    return LaporanClosedShiftSummary(
        closedCount = closed.size,
        openCount = openCount,
        openingCash = closed.sumOf { it.openingCash.toLong() },
        cashSales = closed.sumOf { it.totalCashSales.toLong() },
        cashInReceivable = closed.sumOf { it.totalReceivableCash.toLong() },
        manualCashIn = closed.sumOf { it.totalManualCashIn.toLong() },
        expenses = closed.sumOf { it.totalExpenses.toLong() },
        cashOutReversal = closed.sumOf { it.totalCashOutReversal.toLong() },
        expectedCash = closed.sumOf { it.systemCash?.toLong() ?: 0L },
        closingCash = closed.sumOf { it.closingCash?.toLong() ?: 0L },
        difference = closed.sumOf { it.difference?.toLong() ?: 0L },
        uncountedCount = closed.count { it.isCashUncounted },
    )
}

internal fun aggregateCashierShiftRows(sessions: List<CashSession>): List<LaporanCashierShiftRow> {
    val closed = sessions.filter { !it.status.equals("OPEN", ignoreCase = true) }
    return closed
        .groupBy { it.userId.ifBlank { it.userName.orEmpty() } }
        .map { (id, list) ->
            val codes = list.mapNotNull { it.terminalCode?.trim()?.takeIf(String::isNotBlank) }
                .distinct()
                .sorted()
            val devicesLabel = if (codes.isEmpty()) {
                "Perangkat kasir"
            } else {
                "Perangkat ${codes.joinToString(", ")}"
            }
            LaporanCashierShiftRow(
                cashierId = id,
                cashierName = list.first().userName?.takeIf(String::isNotBlank) ?: "Kasir",
                sessionCount = list.size,
                devicesLabel = devicesLabel,
                closingCash = list.sumOf { it.closingCash?.toLong() ?: 0L },
                difference = list.sumOf { it.difference?.toLong() ?: 0L },
                uncountedCount = list.count { it.isCashUncounted },
            )
        }
        .sortedByDescending { it.closingCash }
}

internal fun filterStockItems(
    items: List<StockValuationItem>,
    query: String,
    includeZero: Boolean,
): List<StockValuationItem> {
    val normalized = query.trim().lowercase(Locale.ROOT)
    return items
        .filter { item ->
            val qtyOk = includeZero || item.quantity > BigDecimal.ZERO
            val queryOk = normalized.isEmpty() ||
                item.productName.lowercase(Locale.ROOT).contains(normalized) ||
                item.sku.lowercase(Locale.ROOT).contains(normalized)
            qtyOk && queryOk
        }
        .sortedWith(compareByDescending<StockValuationItem> { it.valuation }.thenBy { it.productName.lowercase(Locale.ROOT) })
}

internal fun zeroStockProductCount(items: List<StockValuationItem>): Int =
    items.count { it.quantity <= BigDecimal.ZERO }

internal fun positiveStockProductCount(items: List<StockValuationItem>): Int =
    items.count { it.quantity > BigDecimal.ZERO }

internal fun agingPartyOverdueAmount(party: AgingParty): Long =
    party.buckets.days1To30 + party.buckets.days31To60 + party.buckets.days61To90 + party.buckets.over90

internal fun agingPartyStatusBadge(party: AgingParty): Pair<String, LaporanBadgeTone> {
    val exactDays = party.maxDaysOverdue
    if (exactDays != null) {
        return when {
            exactDays > 0 -> "Lewat $exactDays hari" to LaporanBadgeTone.RED
            exactDays == 0 -> "Tempo hari ini" to LaporanBadgeTone.AMBER
            else -> "Belum jatuh tempo" to LaporanBadgeTone.NEUTRAL
        }
    }
    val b = party.buckets
    return when {
        b.over90 > 0L -> "Lewat >90 hari" to LaporanBadgeTone.RED
        b.days61To90 > 0L -> "Lewat 61–90 hari" to LaporanBadgeTone.RED
        b.days31To60 > 0L -> "Lewat 31–60 hari" to LaporanBadgeTone.RED
        b.days1To30 > 0L -> "Lewat 1–30 hari" to LaporanBadgeTone.RED
        else -> "Belum jatuh tempo" to LaporanBadgeTone.NEUTRAL
    }
}

internal fun shiftDifferenceBadge(diff: Long, uncountedCount: Int = 0): Pair<String, LaporanBadgeTone> = when {
    diff == 0L && uncountedCount > 0 -> "Uang belum dihitung" to LaporanBadgeTone.AMBER
    diff == 0L -> "Kas cocok" to LaporanBadgeTone.NEUTRAL
    diff < 0L -> "Kurang ${formatRupiahFull(abs(diff))}" to LaporanBadgeTone.RED
    else -> "Lebih ${formatRupiahFull(diff)}" to LaporanBadgeTone.AMBER
}

internal fun activeAgingReport(state: LaporanUiState): AgingReport? =
    if (state.tagihanKind == LaporanTagihanKind.PIUTANG) state.receivablesAging else state.payablesAging

internal fun shortDayNameId(date: LocalDate): String = when (date.dayOfWeek) {
    DayOfWeek.MONDAY -> "Sen"
    DayOfWeek.TUESDAY -> "Sel"
    DayOfWeek.WEDNESDAY -> "Rab"
    DayOfWeek.THURSDAY -> "Kam"
    DayOfWeek.FRIDAY -> "Jum"
    DayOfWeek.SATURDAY -> "Sab"
    DayOfWeek.SUNDAY -> "Min"
}

internal fun dailyHeadingLabel(date: LocalDate, today: LocalDate): String =
    if (date == today) "Hari ini" else shortDayNameId(date)
