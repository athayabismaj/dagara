package id.dagara.app.ui.keuangan.shared

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Preset periode bersama untuk filter Kas harian, Pembayaran piutang, dan Hutang supplier. */
enum class KeuanganPeriodPreset(val label: String) {
    HARI_INI("Hari ini"),
    MINGGU_INI("Minggu ini"),
    BULAN_INI("Bulan ini"),
    SEMUA("Semua tanggal"),
    PILIH_TANGGAL("Pilih tanggal"),
}

internal fun resolvePeriodRange(
    period: KeuanganPeriodPreset,
    customStart: LocalDate,
    customEnd: LocalDate,
    today: LocalDate,
): Pair<LocalDate?, LocalDate?> = when (period) {
    KeuanganPeriodPreset.HARI_INI -> today to today
    KeuanganPeriodPreset.MINGGU_INI -> today.with(DayOfWeek.MONDAY) to today
    KeuanganPeriodPreset.BULAN_INI -> today.withDayOfMonth(1) to today
    KeuanganPeriodPreset.SEMUA -> null to null
    KeuanganPeriodPreset.PILIH_TANGGAL -> {
        val a = if (customStart <= customEnd) customStart else customEnd
        val b = if (customStart <= customEnd) customEnd else customStart
        a to b
    }
}

internal val monthShortId = arrayOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")
private val dayNamesId = arrayOf("Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu")

internal fun formatDateShort(date: LocalDate): String =
    "${date.dayOfMonth} ${monthShortId[date.monthValue - 1]}"

internal fun formatDateWithYear(date: LocalDate): String =
    "${date.dayOfMonth} ${monthShortId[date.monthValue - 1]} ${date.year}"

internal fun formatDateRangeLabel(
    period: KeuanganPeriodPreset,
    customStart: LocalDate,
    customEnd: LocalDate,
    today: LocalDate,
): String {
    val (start, end) = resolvePeriodRange(period, customStart, customEnd, today)
    if (start == null || end == null) return "Semua tanggal"
    return when {
        start == end -> formatDateWithYear(start)
        start.year == end.year && start.month == end.month ->
            "${start.dayOfMonth}–${end.dayOfMonth} ${monthShortId[end.monthValue - 1]} ${end.year}"
        start.year == end.year ->
            "${formatDateShort(start)}–${formatDateShort(end)} ${end.year}"
        else -> "${formatDateWithYear(start)}–${formatDateWithYear(end)}"
    }
}

internal fun formatPeriodChipLabel(
    period: KeuanganPeriodPreset,
    customStart: LocalDate,
    customEnd: LocalDate,
): String = when (period) {
    KeuanganPeriodPreset.PILIH_TANGGAL -> {
        val a = if (customStart <= customEnd) customStart else customEnd
        val b = if (customStart <= customEnd) customEnd else customStart
        if (a == b) formatDateShort(a) else "${formatDateShort(a)}–${formatDateShort(b)}"
    }
    else -> period.label
}

internal fun formatDayHeading(date: LocalDate, today: LocalDate): String {
    val diff = ChronoUnit.DAYS.between(date, today)
    return when (diff) {
        0L -> "Hari ini"
        1L -> "Kemarin"
        else -> "${dayNamesId[date.dayOfWeek.value - 1]}, ${formatDateShort(date)}"
    }
}

internal fun parseLocalDateTime(iso: String?, zone: ZoneId = ZoneId.systemDefault()): LocalDateTime? {
    if (iso.isNullOrBlank()) return null
    val trimmed = iso.trim()
    return runCatching {
        OffsetDateTime.parse(trimmed).atZoneSameInstant(zone).toLocalDateTime()
    }.recoverCatching {
        Instant.parse(trimmed).atZone(zone).toLocalDateTime()
    }.recoverCatching {
        LocalDateTime.parse(trimmed.take(19), DateTimeFormatter.ISO_LOCAL_DATE_TIME)
    }.recoverCatching {
        LocalDate.parse(trimmed.take(10)).atStartOfDay()
    }.getOrNull()
}

internal fun parseLocalDate(raw: String?): LocalDate? {
    if (raw.isNullOrBlank()) return null
    val trimmed = raw.trim()
    return runCatching { LocalDate.parse(trimmed.take(10)) }
        .recoverCatching { parseLocalDateTime(trimmed)?.toLocalDate() }
        .getOrNull()
}

/** Tanggal kejadian di [zone]. Tanggal tanpa jam (jatuh tempo) tidak digeser. */
internal fun dateIn(zone: ZoneId, raw: String?): LocalDate? =
    if (raw != null && raw.trim().length > DATE_LENGTH) parseLocalDateTime(raw, zone)?.toLocalDate() else parseLocalDate(raw)

private const val DATE_LENGTH = 10

internal fun formatTimeDot(iso: String?, zone: ZoneId = ZoneId.systemDefault()): String {
    val dt = parseLocalDateTime(iso, zone) ?: return "-"
    return "%02d.%02d".format(dt.hour, dt.minute)
}

internal fun formatRelativeDateTime(iso: String?, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): String {
    val dt = parseLocalDateTime(iso, zone) ?: return "-"
    val dateLabel = if (dt.toLocalDate() == today) "Hari ini" else formatDateShort(dt.toLocalDate())
    return "$dateLabel, ${"%02d.%02d".format(dt.hour, dt.minute)}"
}

internal fun formatDurationId(startIso: String, endIso: String?): String {
    val start = parseLocalDateTime(startIso) ?: return "-"
    val end = parseLocalDateTime(endIso) ?: LocalDateTime.now()
    val minutes = ChronoUnit.MINUTES.between(start, end).coerceAtLeast(0L)
    val hours = minutes / 60L
    val rem = minutes % 60L
    return buildString {
        if (hours > 0L) append("$hours jam")
        if (hours > 0L && rem > 0L) append(" ")
        if (rem > 0L || hours == 0L) append("$rem menit")
    }
}

internal fun nameInitials(name: String?): String {
    val parts = name.orEmpty().trim().split(Regex("\\s+")).filter(String::isNotBlank)
    if (parts.isEmpty()) return "?"
    return parts.take(2).joinToString("") { it.first().uppercaseChar().toString() }
}
