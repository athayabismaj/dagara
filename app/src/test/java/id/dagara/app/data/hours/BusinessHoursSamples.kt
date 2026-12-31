package id.dagara.app.data.hours

import id.dagara.app.data.remote.v1.BusinessDayDto
import id.dagara.app.data.remote.v1.BusinessHoursDto
import id.dagara.app.data.remote.v1.ShiftPermitDto
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

val JAKARTA: ZoneId = ZoneId.of("Asia/Jakarta")

/** Jam yang sama setiap hari kecuali hari libur; padanan `weekHours` di test server. */
fun weekHours(
    open: String,
    close: String,
    vararg closedDays: DayOfWeek,
    zone: ZoneId = JAKARTA,
    isEnabled: Boolean = true,
) = BusinessHours(
    outletId = "outlet-1",
    isEnabled = isEnabled,
    zone = zone,
    days = DayOfWeek.entries.map { day ->
        if (day in closedDays) {
            BusinessDay(day, isClosed = true)
        } else {
            BusinessDay(day, isClosed = false, open = LocalTime.parse(open), close = LocalTime.parse(close))
        }
    },
)

/** `2027-01-01` adalah hari Jumat. */
fun jakarta(raw: String): Instant = LocalDateTime.parse(raw.replace(' ', 'T')).atZone(JAKARTA).toInstant()

fun hoursDto(
    enabled: Boolean = true,
    open: String = "08:00",
    close: String = "21:00",
    outletId: String = "outlet-1",
    permit: ShiftPermitDto? = null,
) = BusinessHoursDto(
    outletId = outletId,
    enabled = enabled,
    timezone = "Asia/Jakarta",
    days = DayOfWeek.entries.map { BusinessDayDto(it.name, closed = false, openTime = open, closeTime = close) },
    updatedAt = "2027-01-01T03:00:00Z",
    activePermit = permit,
)
