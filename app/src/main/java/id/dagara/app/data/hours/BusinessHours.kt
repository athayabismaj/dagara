package id.dagara.app.data.hours

import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** Jam satu hari menurut zona waktu toko. Hari libur tidak punya jam. */
data class BusinessDay(
    val day: DayOfWeek,
    val isClosed: Boolean,
    val open: LocalTime? = null,
    val close: LocalTime? = null,
) {
    /** Jam tutup yang lebih kecil dari jam buka berakhir besoknya. */
    val isOvernight: Boolean get() = !isClosed && open != null && close != null && close < open
}

enum class ShiftPermitDuration { ONE_HOUR, TWO_HOURS, UNTIL_SHIFT_CLOSED }

/** Izin dari akun pemilik supaya kasir bisa membuka shift di luar jam buka. */
data class ShiftPermit(
    val id: String,
    val duration: ShiftPermitDuration,
    val expiresAt: Instant,
    val grantedByName: String,
) {
    fun isActiveAt(at: Instant): Boolean = at < expiresAt
}

/**
 * Jam buka toko. Hitungannya sama persis dengan `internal/entity/business_hours_window.go` di server; server tetap yang
 * memutuskan, hitungan di sini hanya untuk memberi tahu.
 */
data class BusinessHours(
    val outletId: String,
    val isEnabled: Boolean,
    val zone: ZoneId,
    /** Senin sampai Minggu, atau kosong bila belum pernah diatur. */
    val days: List<BusinessDay>,
    val activePermit: ShiftPermit? = null,
) {
    /** Boleh membuka shift: sejak 30 menit sebelum jam buka sampai tepat sebelum jam tutup. */
    fun allowsShiftOpenAt(at: Instant): Boolean = !isEnabled || windowsAround(at).any { window ->
        at >= window.open.minus(SHIFT_OPEN_LEAD) && at < window.close
    }

    /** Jam buka berikutnya yang shift-nya belum boleh dibuka; `null` bila semua hari libur. */
    fun nextOpenAfter(at: Instant): Instant? {
        val today = at.atZone(zone).toLocalDate()
        return (0L..NEXT_OPEN_SEARCH_DAYS).firstNotNullOfOrNull { offset ->
            windowOn(today.plusDays(offset))?.open?.takeIf { it.minus(SHIFT_OPEN_LEAD) > at }
        }
    }

    /**
     * Shift yang dibuka sebelum jam tutup terakhir masih berjalan, sedangkan toko sudah tutup. Shift yang memang dibuka
     * setelah tutup tidak dihitung lewat jam tutup.
     */
    fun isPastClosingFor(openedAt: Instant, at: Instant): Boolean {
        if (!isEnabled || allowsShiftOpenAt(at)) return false
        val lastClose = lastCloseBefore(at) ?: return false
        return openedAt < lastClose
    }

    private fun lastCloseBefore(at: Instant): Instant? {
        val today = at.atZone(zone).toLocalDate()
        return (0L..NEXT_OPEN_SEARCH_DAYS).firstNotNullOfOrNull { offset ->
            windowOn(today.minusDays(offset))?.close?.takeIf { it <= at }
        }
    }

    private fun windowsAround(at: Instant): List<Window> {
        val today = at.atZone(zone).toLocalDate()
        return listOfNotNull(windowOn(today.minusDays(1)), windowOn(today), windowOn(today.plusDays(1)))
    }

    private fun windowOn(date: LocalDate): Window? {
        val day = days.firstOrNull { it.day == date.dayOfWeek && !it.isClosed } ?: return null
        val open = day.open ?: return null
        val close = day.close ?: return null
        val closeDate = if (day.isOvernight) date.plusDays(1) else date
        return Window(
            open = ZonedDateTime.of(date, open, zone).toInstant(),
            close = ZonedDateTime.of(closeDate, close, zone).toInstant(),
        )
    }

    private data class Window(val open: Instant, val close: Instant)

    companion object {
        val SHIFT_OPEN_LEAD: Duration = Duration.ofMinutes(30)
        private const val NEXT_OPEN_SEARCH_DAYS = 8L
    }
}

/** Jawaban server bahwa toko sedang tutup. Kedua waktu `null` bila semua hari libur. */
data class ShopClosedRefusal(
    val nextOpenAt: Instant?,
    val shiftOpenFrom: Instant?,
) {
    /** Shift berikutnya sudah boleh dibuka, jadi penolakan ini tidak berlaku lagi. */
    fun isOverAt(at: Instant): Boolean = (shiftOpenFrom ?: nextOpenAt)?.let { at >= it } == true
}
