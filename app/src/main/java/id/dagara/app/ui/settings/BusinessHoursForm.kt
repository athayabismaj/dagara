package id.dagara.app.ui.settings

import id.dagara.app.data.hours.BusinessDay
import id.dagara.app.data.hours.BusinessHours
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.util.Locale

internal data class BusinessHoursForm(
    val isEnabled: Boolean = false,
    val days: List<BusinessDay> = DayOfWeek.entries.map { BusinessDay(it, isClosed = false, DEFAULT_OPEN, DEFAULT_CLOSE) },
) {
    val isEveryDayClosed: Boolean get() = days.all(BusinessDay::isClosed)

    fun withDay(changed: BusinessDay) = copy(days = days.map { if (it.day == changed.day) changed else it })

    /** Hari libur tidak ikut berubah. */
    fun withSameHoursOnOpenDays(source: BusinessDay) = withDay(source).let { form ->
        form.copy(days = form.days.map { if (it.isClosed) it else it.copy(open = source.open, close = source.close) })
    }

    companion object {
        val DEFAULT_OPEN: LocalTime = LocalTime.of(8, 0)
        val DEFAULT_CLOSE: LocalTime = LocalTime.of(21, 0)
    }
}

internal fun BusinessHours.toForm() = if (days.isEmpty()) BusinessHoursForm(isEnabled) else BusinessHoursForm(isEnabled, days)

/** Isian satu hari. Jam ditulis dengan empat angka, misalnya `0800`. */
internal data class BusinessDayInput(
    val day: DayOfWeek,
    val isClosed: Boolean,
    val open: String,
    val close: String,
) {
    val openError: String? get() = clockError(open)
    val closeError: String?
        get() = clockError(close) ?: "Jam tutup tidak boleh sama dengan jam buka.".takeIf { open == close }

    /** `null` selama jamnya belum benar. */
    fun toDayOrNull(): BusinessDay? = when {
        isClosed -> BusinessDay(day, isClosed = true)
        openError != null || closeError != null -> null
        else -> BusinessDay(day, isClosed = false, parseClock(open), parseClock(close))
    }

    companion object {
        const val CLOCK_DIGITS = 4

        fun of(day: BusinessDay) = BusinessDayInput(
            day = day.day,
            isClosed = day.isClosed,
            open = (day.open ?: BusinessHoursForm.DEFAULT_OPEN).format(DIGITS),
            close = (day.close ?: BusinessHoursForm.DEFAULT_CLOSE).format(DIGITS),
        )

        fun digitsOf(typed: String): String = typed.filter { it in '0'..'9' }.take(CLOCK_DIGITS)

        // Tanpa STRICT, 2400 terbaca sebagai 00.00.
        private val DIGITS = DateTimeFormatter.ofPattern("HHmm", Locale.ROOT).withResolverStyle(ResolverStyle.STRICT)

        private fun parseClock(digits: String): LocalTime? =
            digits.takeIf { it.length == CLOCK_DIGITS }?.let { runCatching { LocalTime.parse(it, DIGITS) }.getOrNull() }

        private fun clockError(digits: String): String? = when {
            digits.length < CLOCK_DIGITS -> "Isi empat angka, misalnya 0800."
            parseClock(digits) == null -> "Jam harus antara 00.00 dan 23.59."
            else -> null
        }
    }
}

private val DAY_NAMES = listOf("Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu")
private val CLOCK_LABEL = DateTimeFormatter.ofPattern("HH.mm", Locale.ROOT)

internal val DayOfWeek.indonesianName: String get() = DAY_NAMES[ordinal]

internal fun LocalTime.clockLabel(): String = format(CLOCK_LABEL)

/** "08.00–21.00", "18.00–02.00 sampai besok", atau "Libur". */
internal fun BusinessDay.hoursLabel(): String {
    val open = open
    val close = close
    if (isClosed || open == null || close == null) return "Libur"
    return "${open.clockLabel()}–${close.clockLabel()}" + if (isOvernight) " sampai besok" else ""
}
