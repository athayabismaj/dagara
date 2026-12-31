package id.dagara.app.data.hours

import java.time.DayOfWeek
import java.time.DayOfWeek.SUNDAY
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Contoh yang sama dengan `internal/entity/business_hours_test.go` di server. */
class BusinessHoursTest {
    private val regular = weekHours("08:00", "21:00", SUNDAY)
    private val overnight = weekHours("18:00", "02:00", SUNDAY)
    private val midnight = weekHours("00:00", "10:00", SUNDAY)

    @Test
    fun `boleh buka shift sama dengan server`() {
        val cases = listOf(
            Triple(regular, "2027-01-01 07:29:59", false),
            Triple(regular, "2027-01-01 07:30:00", true),
            Triple(regular, "2027-01-01 20:59:59", true),
            Triple(regular, "2027-01-01 21:00:00", false),
            Triple(regular, "2027-01-03 12:00:00", false),
            Triple(overnight, "2027-01-02 01:59:59", true),
            Triple(overnight, "2027-01-02 02:00:00", false),
            Triple(overnight, "2027-01-03 01:00:00", true),
            Triple(overnight, "2027-01-04 01:00:00", false),
            Triple(midnight, "2027-01-03 23:30:00", true),
            Triple(midnight, "2027-01-03 23:29:59", false),
            Triple(midnight, "2027-01-02 23:45:00", false),
        )
        cases.forEach { (hours, at, expected) ->
            assertEquals(at, expected, hours.allowsShiftOpenAt(jakarta(at)))
        }
    }

    @Test
    fun `jam buka berikutnya sama dengan server`() {
        val everyDay = weekHours("08:00", "21:00")
        val onlySunday = weekHours("08:00", "21:00", *DayOfWeek.entries.minus(SUNDAY).toTypedArray())

        assertEquals(jakarta("2027-01-01 08:00:00"), everyDay.nextOpenAfter(jakarta("2027-01-01 05:00:00")))
        assertEquals(jakarta("2027-01-02 08:00:00"), everyDay.nextOpenAfter(jakarta("2027-01-01 21:00:00")))
        assertEquals(jakarta("2027-01-04 08:00:00"), regular.nextOpenAfter(jakarta("2027-01-02 22:00:00")))
        assertEquals(jakarta("2027-01-10 08:00:00"), onlySunday.nextOpenAfter(jakarta("2027-01-03 21:00:00")))
        assertNull(weekHours("08:00", "21:00", *DayOfWeek.entries.toTypedArray()).nextOpenAfter(jakarta("2027-01-01 12:00:00")))
    }

    @Test
    fun `memakai zona waktu toko`() {
        val at = Instant.parse("2027-01-01T13:30:00Z")

        assertTrue(weekHours("08:00", "21:00").allowsShiftOpenAt(at))
        assertFalse(weekHours("08:00", "21:00", zone = ZoneId.of("Asia/Makassar")).allowsShiftOpenAt(at))
    }

    @Test
    fun `jam buka yang mati tidak membatasi apa pun`() {
        val off = weekHours("08:00", "09:00", isEnabled = false)

        assertTrue(off.allowsShiftOpenAt(jakarta("2027-01-01 23:00:00")))
        assertFalse(off.isPastClosingFor(jakarta("2027-01-01 08:00:00"), jakarta("2027-01-01 23:00:00")))
    }

    @Test
    fun `lewat jam tutup hanya untuk shift yang dibuka sebelum tutup`() {
        val opened = jakarta("2027-01-01 08:00:00")

        assertFalse(regular.isPastClosingFor(opened, jakarta("2027-01-01 20:59:59")))
        assertTrue(regular.isPastClosingFor(opened, jakarta("2027-01-01 21:00:00")))
        assertTrue(regular.isPastClosingFor(opened, jakarta("2027-01-02 01:00:00")))
        assertFalse("toko buka lagi", regular.isPastClosingFor(opened, jakarta("2027-01-02 07:30:00")))
        assertFalse(
            "dibuka setelah tutup",
            regular.isPastClosingFor(jakarta("2027-01-01 22:00:00"), jakarta("2027-01-01 23:00:00")),
        )
        assertTrue(overnight.isPastClosingFor(jakarta("2027-01-01 18:00:00"), jakarta("2027-01-02 02:00:00")))
    }
}
