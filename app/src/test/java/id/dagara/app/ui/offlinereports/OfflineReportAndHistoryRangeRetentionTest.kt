package id.dagara.app.ui.offlinereports

import id.dagara.app.data.local.database.decorateOfflineHistoryLabelForRange
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OfflineReportAndHistoryRangeRetentionTest {
    private val fixedToday = LocalDate.of(2026, 11, 29)

    @Test
    fun decorateOfflineHistoryLabelForRange_appends30DayNoteOnlyForWideRanges() {
        val nowMillis = fixedToday.atStartOfDay(ZoneId.of("Asia/Jakarta")).toInstant().toEpochMilli()
        val base = "Data offline per 29 Nov 10:00"

        assertEquals(
            base,
            decorateOfflineHistoryLabelForRange(
                baseLabel = base,
                selectedPreset = "Hari ini",
                startDate = fixedToday.toString(),
                nowMillis = nowMillis,
            )
        )
        assertEquals(
            "$base · Maks. 30 hari terakhir",
            decorateOfflineHistoryLabelForRange(
                baseLabel = base,
                selectedPreset = "Semua",
                startDate = null,
                nowMillis = nowMillis,
            )
        )
        assertEquals(
            "$base · Maks. 30 hari terakhir",
            decorateOfflineHistoryLabelForRange(
                baseLabel = base,
                selectedPreset = "Custom",
                startDate = fixedToday.minusDays(40).toString(),
                nowMillis = nowMillis,
            )
        )
        assertNull(
            decorateOfflineHistoryLabelForRange(
                baseLabel = null,
                selectedPreset = "Semua",
                startDate = null,
                nowMillis = nowMillis,
            )
        )
    }
}
