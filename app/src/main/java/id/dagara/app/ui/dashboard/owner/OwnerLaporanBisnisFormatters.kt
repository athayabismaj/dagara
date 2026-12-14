package id.dagara.app.ui.dashboard.owner

import id.dagara.app.data.remote.DailySalesSummaryDto
import id.dagara.app.data.remote.SalesReportResponseDto
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.Locale

internal enum class LaporanBisnisTab(val label: String) {
    RINGKASAN("Ringkasan"),
    PRODUK_KASIR("Produk & Kasir"),
    TRANSAKSI("Transaksi")
}

internal enum class LaporanPeriodPreset(
    val label: String,
    val chipLabel: String,
    val description: String
) {
    HARI_INI("Hari ini", "Hari ini", "Ringkasan penjualan hari ini"),
    TUJUH_HARI("7 hari terakhir", "7 hari", "Ringkasan 7 hari terakhir"),
    TIGA_PULUH_HARI("30 hari terakhir", "30 hari", "Ringkasan 30 hari terakhir"),
    BULAN_INI("Bulan ini", "Bulan ini", "Dari tanggal 1 hingga hari ini"),
    KUSTOM("Rentang tanggal", "Kustom", "Pilih 1 hari atau rentang tanggal")
}

private val laporanNumberSymbols = DecimalFormatSymbols(Locale.forLanguageTag("id-ID")).apply {
    groupingSeparator = '.'
    decimalSeparator = ','
}

private val LAPORAN_WIB_ZONE: ZoneId = ZoneId.of("Asia/Jakarta")

internal fun detectLaporanPreset(
    startDate: String,
    endDate: String,
    today: LocalDate = LocalDate.now()
): LaporanPeriodPreset {
    val start = parseIsoLocalDateOrNull(startDate) ?: return LaporanPeriodPreset.KUSTOM
    val end = parseIsoLocalDateOrNull(endDate) ?: return LaporanPeriodPreset.KUSTOM
    return when {
        start == today && end == today -> LaporanPeriodPreset.HARI_INI
        start == today.minusDays(6) && end == today -> LaporanPeriodPreset.TUJUH_HARI
        start == today.minusDays(29) && end == today -> LaporanPeriodPreset.TIGA_PULUH_HARI
        start == today.withDayOfMonth(1) && end == today -> LaporanPeriodPreset.BULAN_INI
        else -> LaporanPeriodPreset.KUSTOM
    }
}

internal fun formatLaporanPeriodChipLabel(
    startDate: String,
    endDate: String,
    today: LocalDate = LocalDate.now()
): String {
    return when (detectLaporanPreset(startDate, endDate, today)) {
        LaporanPeriodPreset.HARI_INI -> "Hari ini"
        LaporanPeriodPreset.TUJUH_HARI -> "7 hari"
        LaporanPeriodPreset.TIGA_PULUH_HARI -> "30 hari"
        LaporanPeriodPreset.BULAN_INI -> "Bulan ini"
        LaporanPeriodPreset.KUSTOM -> {
            val start = parseIsoLocalDateOrNull(startDate)
            val end = parseIsoLocalDateOrNull(endDate)
            when {
                start == null || end == null -> "Kustom"
                start == end -> {
                    val base = "${start.dayOfMonth} ${indonesianShortMonth(start.monthValue)}"
                    if (start.year != today.year) "$base '${(start.year % 100).toString().padStart(2, '0')}" else base
                }
                start.year == end.year && start.monthValue == end.monthValue -> {
                    val base = "${start.dayOfMonth}\u2013${end.dayOfMonth} ${indonesianShortMonth(end.monthValue)}"
                    if (end.year != today.year) "$base '${(end.year % 100).toString().padStart(2, '0')}" else base
                }
                start.year == end.year -> {
                    "${start.dayOfMonth} ${indonesianShortMonth(start.monthValue)}\u2013${end.dayOfMonth} ${indonesianShortMonth(end.monthValue)}"
                }
                else -> {
                    val startYr = (start.year % 100).toString().padStart(2, '0')
                    val endYr = (end.year % 100).toString().padStart(2, '0')
                    "${start.dayOfMonth} ${indonesianShortMonth(start.monthValue)} '$startYr\u2013${end.dayOfMonth} ${indonesianShortMonth(end.monthValue)} '$endYr"
                }
            }
        }
    }
}

internal fun formatLaporanRangeText(
    startDate: String,
    endDate: String
): String {
    val start = parseIsoLocalDateOrNull(startDate)
    val end = parseIsoLocalDateOrNull(endDate)
    if (start == null || end == null) {
        val startFallback = formatLaporanShortDate(startDate)
        val endFallback = formatLaporanShortDate(endDate)
        return if (startDate.trim() == endDate.trim()) endFallback else "$startFallback \u2013 $endFallback"
    }
    return when {
        start == end -> "${start.dayOfMonth} ${indonesianShortMonth(start.monthValue)} ${start.year}"
        start.year == end.year && start.monthValue == end.monthValue ->
            "${start.dayOfMonth} \u2013 ${end.dayOfMonth} ${indonesianShortMonth(end.monthValue)} ${end.year}"
        start.year == end.year ->
            "${start.dayOfMonth} ${indonesianShortMonth(start.monthValue)} \u2013 ${end.dayOfMonth} ${indonesianShortMonth(end.monthValue)} ${end.year}"
        else ->
            "${start.dayOfMonth} ${indonesianShortMonth(start.monthValue)} ${start.year} \u2013 ${end.dayOfMonth} ${indonesianShortMonth(end.monthValue)} ${end.year}"
    }
}

internal fun formatLaporanShortDate(rawDate: String): String {
    val date = parseIsoLocalDateOrNull(rawDate) ?: return rawDate.ifBlank { "-" }
    return "${date.dayOfMonth} ${indonesianShortMonth(date.monthValue)}"
}

internal fun formatLaporanWeekdayShortDate(rawDate: String): String {
    val date = parseIsoLocalDateOrNull(rawDate) ?: return rawDate.ifBlank { "-" }
    val weekday = when (date.dayOfWeek) {
        DayOfWeek.MONDAY -> "Sen"
        DayOfWeek.TUESDAY -> "Sel"
        DayOfWeek.WEDNESDAY -> "Rab"
        DayOfWeek.THURSDAY -> "Kam"
        DayOfWeek.FRIDAY -> "Jum"
        DayOfWeek.SATURDAY -> "Sab"
        DayOfWeek.SUNDAY -> "Min"
    }
    return "$weekday, ${date.dayOfMonth} ${indonesianShortMonth(date.monthValue)}"
}

internal fun formatLaporanTimestamp(rawTimestamp: String): String {
    val trimmed = rawTimestamp.trim()
    if (trimmed.isEmpty()) return "-"
    val zoned = runCatching { OffsetDateTime.parse(trimmed).atZoneSameInstant(LAPORAN_WIB_ZONE) }
        .recoverCatching { Instant.parse(trimmed).atZone(LAPORAN_WIB_ZONE) }
        .getOrNull()
    if (zoned != null) {
        val hh = zoned.hour.toString().padStart(2, '0')
        val mm = zoned.minute.toString().padStart(2, '0')
        return "${zoned.dayOfMonth} ${indonesianShortMonth(zoned.monthValue)}, $hh:$mm"
    }
    return formatLaporanShortDate(trimmed.substringBefore("T"))
}

internal fun formatLaporanShortCurrency(amount: BigDecimal): String {
    val abs = amount.abs()
    val sign = if (amount.signum() < 0) "-" else ""
    val billion = BigDecimal("1000000000")
    val million = BigDecimal("1000000")
    return when {
        abs >= billion -> {
            val scaled = abs.divide(billion, 2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
            "${sign}Rp ${scaled.replace('.', ',')} M"
        }
        abs >= million -> {
            val scaled = abs.divide(million, 2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
            "${sign}Rp ${scaled.replace('.', ',')} jt"
        }
        else -> formatRupiahWhole(amount)
    }
}

internal fun formatLaporanChartCompact(amount: BigDecimal): String {
    val abs = amount.abs()
    val sign = if (amount.signum() < 0) "-" else ""
    val billion = BigDecimal("1000000000")
    val million = BigDecimal("1000000")
    val thousand = BigDecimal("1000")
    return when {
        abs >= billion -> "${sign}${abs.divide(billion, 2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString().replace('.', ',')} M"
        abs >= million -> "${sign}${abs.divide(million, 2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString().replace('.', ',')} jt"
        abs >= thousand -> "${sign}${abs.divide(thousand, 0, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()} rb"
        else -> "${sign}${abs.setScale(0, RoundingMode.HALF_UP).toPlainString()}"
    }
}

internal fun formatLaporanPercent(part: BigDecimal, whole: BigDecimal): String {
    if (whole.signum() <= 0 || part.signum() <= 0) return "0%"
    val pct = part
        .multiply(BigDecimal("100"))
        .divide(whole, 1, RoundingMode.HALF_UP)
        .stripTrailingZeros()
        .toPlainString()
        .replace('.', ',')
    return "$pct%"
}

internal fun computeLaporanBarFraction(part: BigDecimal, whole: BigDecimal): Float {
    if (whole.signum() <= 0 || part.signum() <= 0) return 0f
    return part.divide(whole, 4, RoundingMode.HALF_UP).toFloat().coerceIn(0f, 1f)
}

internal fun formatLaporanGrossMarginText(report: SalesReportResponseDto): String {
    val denominator = if (report.totals.netRevenue.signum() > 0) {
        report.totals.netRevenue
    } else {
        report.totals.grossRevenue
    }
    if (denominator.signum() <= 0) return "Margin 0%"
    return "Margin ${formatLaporanPercent(report.totals.grossProfit, denominator)}"
}

internal fun computeLaporanAverageOrderValue(
    totalRevenue: BigDecimal,
    transactionCount: Long
): BigDecimal {
    if (transactionCount <= 0L || totalRevenue.signum() <= 0) return BigDecimal.ZERO
    return totalRevenue.divide(BigDecimal.valueOf(transactionCount), 0, RoundingMode.HALF_UP)
}

internal fun computeLaporanAverageDailyRevenue(
    dailySales: List<DailySalesSummaryDto>
): BigDecimal {
    if (dailySales.isEmpty()) return BigDecimal.ZERO
    val total = dailySales.fold(BigDecimal.ZERO) { acc, item -> acc.add(item.totalRevenue) }
    return total.divide(BigDecimal.valueOf(dailySales.size.toLong()), 0, RoundingMode.HALF_UP)
}

internal fun formatLaporanCount(count: Long, unit: String): String {
    val formatted = DecimalFormat("#,##0", laporanNumberSymbols).format(count.coerceAtLeast(0L))
    return "$formatted $unit"
}

internal fun formatLaporanNumber(count: Long): String =
    DecimalFormat("#,##0", laporanNumberSymbols).format(count.coerceAtLeast(0L))

internal fun toLaporanStatusLabel(status: String): String = when (status.lowercase()) {
    "paid", "lunas", "completed", "success" -> "Lunas"
    "debt", "hutang", "unpaid" -> "Hutang"
    "dp", "partial" -> "DP"
    "cancelled", "canceled", "void", "voided", "batal" -> "Batal"
    else -> status.replaceFirstChar { it.uppercase() }
}

internal fun toLaporanPaymentMethodLabel(method: String): String = when (method.trim().lowercase()) {
    "cash", "tunai" -> "Tunai"
    "transfer", "bank_transfer", "bank", "transfer bank" -> "Transfer bank"
    "qris", "qr" -> "QRIS"
    "debt", "hutang", "credit", "piutang" -> "Hutang"
    "dp", "partial" -> "DP"
    else -> method.trim().replaceFirstChar { it.uppercase() }
}

internal fun parseIsoLocalDateOrNull(raw: String): LocalDate? =
    runCatching { LocalDate.parse(raw.trim().substringBefore("T")) }.getOrNull()
