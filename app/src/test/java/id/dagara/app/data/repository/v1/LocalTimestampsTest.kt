package id.dagara.app.data.repository.v1

import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class LocalTimestampsTest {
    private val jakarta = ZoneId.of("Asia/Jakarta")

    @Test
    fun utcTimestampIsShiftedToDeviceOffsetKeepingInstant() {
        assertEquals("2026-12-10T00:22:00+07:00", "2026-12-09T17:22:00Z".toDeviceOffsetIso(jakarta))
        assertEquals("2026-12-10T00:22:00.123+07:00", "2026-12-09T17:22:00.123Z".toDeviceOffsetIso(jakarta))
    }

    @Test
    fun unparseableOrBlankIsReturnedAsIs() {
        assertEquals("", "".toDeviceOffsetIso(jakarta))
        assertEquals("bukan-waktu", "bukan-waktu".toDeviceOffsetIso(jakarta))
    }
}
