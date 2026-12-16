package id.dagara.app.ui.dashboard.admin

import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DashboardPeriodRangesTest {

    private fun d(iso: String): LocalDate = LocalDate.parse(iso)

    private fun range(start: String, end: String) = BusinessDateRange(d(start), d(end))

    private fun ranges(kind: DashboardPeriodKind, today: String) =
        DashboardPeriodRules.ranges(kind, d(today))

    // ── Hari ────────────────────────────────────────────────────────────────

    @Test
    fun dayComparesTodayWithYesterday() {
        val r = ranges(DashboardPeriodKind.DAY, "2026-12-16")
        assertEquals(range("2026-12-16", "2026-12-16"), r.current)
        assertEquals(range("2026-12-15", "2026-12-15"), r.previous)
    }

    @Test
    fun dayOnFirstOfMonthComparesWithLastDayOfPreviousMonth() {
        val r = ranges(DashboardPeriodKind.DAY, "2026-03-01")
        assertEquals(range("2026-02-28", "2026-02-28"), r.previous)
    }

    @Test
    fun dayOnLeapMarchFirstComparesWithFebruary29() {
        val r = ranges(DashboardPeriodKind.DAY, "2028-03-01")
        assertEquals(range("2028-02-29", "2028-02-29"), r.previous)
    }

    @Test
    fun dayOnJanuaryFirstComparesWithDecember31OfPreviousYear() {
        val r = ranges(DashboardPeriodKind.DAY, "2027-01-01")
        assertEquals(range("2027-01-01", "2027-01-01"), r.current)
        assertEquals(range("2026-12-31", "2026-12-31"), r.previous)
    }

    // ── Minggu ──────────────────────────────────────────────────────────────

    @Test
    fun weekStartsOnMondayAndComparesWithSameWeekdaySpanLastWeek() {
        // 16 Des 2026 = Rabu
        val r = ranges(DashboardPeriodKind.WEEK, "2026-12-16")
        assertEquals(range("2026-12-14", "2026-12-16"), r.current)
        assertEquals(range("2026-12-07", "2026-12-09"), r.previous)
    }

    @Test
    fun weekOnMondayIsSingleDayComparedWithLastMonday() {
        val r = ranges(DashboardPeriodKind.WEEK, "2026-12-14")
        assertEquals(range("2026-12-14", "2026-12-14"), r.current)
        assertEquals(range("2026-12-07", "2026-12-07"), r.previous)
    }

    @Test
    fun weekOnSundayCoversFullWeek() {
        val r = ranges(DashboardPeriodKind.WEEK, "2026-12-20")
        assertEquals(range("2026-12-14", "2026-12-20"), r.current)
        assertEquals(range("2026-12-07", "2026-12-13"), r.previous)
    }

    @Test
    fun weekCrossingNewYearStartsOnMondayOfPreviousYear() {
        // 1 Jan 2027 = Jumat; Senin minggu ini = 28 Des 2026
        val r = ranges(DashboardPeriodKind.WEEK, "2027-01-01")
        assertEquals(range("2026-12-28", "2027-01-01"), r.current)
        assertEquals(range("2026-12-21", "2026-12-25"), r.previous)
    }

    @Test
    fun weekCrossingLeapDayKeepsSevenDayOffset() {
        // 1 Mar 2028 = Rabu; Senin = 28 Feb 2028
        val r = ranges(DashboardPeriodKind.WEEK, "2028-03-01")
        assertEquals(range("2028-02-28", "2028-03-01"), r.current)
        assertEquals(range("2028-02-21", "2028-02-23"), r.previous)
    }

    // ── Bulan ───────────────────────────────────────────────────────────────

    @Test
    fun monthIsFirstOfMonthToTodayComparedWithSameDaysLastMonth() {
        val r = ranges(DashboardPeriodKind.MONTH, "2026-12-16")
        assertEquals(range("2026-12-01", "2026-12-16"), r.current)
        assertEquals(range("2026-11-01", "2026-11-16"), r.previous)
    }

    @Test
    fun monthOnFirstDayComparesWithFirstDayOfLastMonth() {
        val r = ranges(DashboardPeriodKind.MONTH, "2026-12-01")
        assertEquals(range("2026-12-01", "2026-12-01"), r.current)
        assertEquals(range("2026-11-01", "2026-11-01"), r.previous)
    }

    @Test
    fun march31ComparesWithWholeFebruaryInNonLeapYear() {
        val r = ranges(DashboardPeriodKind.MONTH, "2027-03-31")
        assertEquals(range("2027-03-01", "2027-03-31"), r.current)
        assertEquals(range("2027-02-01", "2027-02-28"), r.previous)
    }

    @Test
    fun march31ComparesWithWholeFebruaryInLeapYear() {
        val r = ranges(DashboardPeriodKind.MONTH, "2028-03-31")
        assertEquals(range("2028-02-01", "2028-02-29"), r.previous)
    }

    @Test
    fun march30And29AreCutAtEndOfShortFebruary() {
        assertEquals(range("2027-02-01", "2027-02-28"), ranges(DashboardPeriodKind.MONTH, "2027-03-30").previous)
        assertEquals(range("2027-02-01", "2027-02-28"), ranges(DashboardPeriodKind.MONTH, "2027-03-29").previous)
        assertEquals(range("2028-02-01", "2028-02-29"), ranges(DashboardPeriodKind.MONTH, "2028-03-29").previous)
    }

    @Test
    fun leapDayFebruary29ComparesWithJanuary1To29() {
        val r = ranges(DashboardPeriodKind.MONTH, "2028-02-29")
        assertEquals(range("2028-02-01", "2028-02-29"), r.current)
        assertEquals(range("2028-01-01", "2028-01-29"), r.previous)
    }

    @Test
    fun monthOnJanuaryFirstComparesWithDecemberFirstOfPreviousYear() {
        val r = ranges(DashboardPeriodKind.MONTH, "2027-01-01")
        assertEquals(range("2027-01-01", "2027-01-01"), r.current)
        assertEquals(range("2026-12-01", "2026-12-01"), r.previous)
    }

    // ── Kustom ──────────────────────────────────────────────────────────────

    @Test
    fun customComparesWithEqualLengthRangeRightBeforeStart() {
        val r = DashboardPeriodRules.ranges(
            DashboardPeriodKind.CUSTOM,
            today = d("2026-12-16"),
            customStart = d("2026-12-05"),
            customEnd = d("2026-12-10"),
        )
        assertEquals(range("2026-12-05", "2026-12-10"), r.current)
        assertEquals(range("2026-11-29", "2026-12-04"), r.previous)
    }

    @Test
    fun customSingleDayAndReversedInputAreNormalized() {
        val single = DashboardPeriodRules.ranges(
            DashboardPeriodKind.CUSTOM, d("2026-12-16"), d("2027-01-01"), d("2027-01-01"),
        )
        assertEquals(range("2026-12-31", "2026-12-31"), single.previous)

        val reversed = DashboardPeriodRules.ranges(
            DashboardPeriodKind.CUSTOM, d("2026-12-16"), d("2028-03-02"), d("2028-02-28"),
        )
        assertEquals(range("2028-02-28", "2028-03-02"), reversed.current)
        assertEquals(range("2028-02-24", "2028-02-27"), reversed.previous)
    }

    // ── Jenis periode & rencana panggilan ───────────────────────────────────

    @Test
    fun periodKindFollowsDashboardMapping() {
        assertEquals(DashboardPeriodKind.DAY, DashboardPeriodKind.from(1, hasCustomRange = false))
        assertEquals(DashboardPeriodKind.WEEK, DashboardPeriodKind.from(7, hasCustomRange = false))
        assertEquals(DashboardPeriodKind.MONTH, DashboardPeriodKind.from(30, hasCustomRange = false))
        assertEquals(DashboardPeriodKind.CUSTOM, DashboardPeriodKind.from(0, hasCustomRange = true))
        assertEquals(DashboardPeriodKind.DAY, DashboardPeriodKind.from(0, hasCustomRange = false))
    }

    @Test
    fun dayPlanUsesSevenDayTrendReportAndNoExtraCalls() {
        val plan = DashboardPeriodRules.fetchPlan(DashboardPeriodKind.DAY, d("2026-12-16"))
        assertEquals(range("2026-12-10", "2026-12-16"), plan.reportRange)
        assertNull(plan.trendRange)
        assertNull(plan.previousRange)
    }

    @Test
    fun weekPlanFetchesSeparateTrendUnlessReportCoversLastSevenDays() {
        val midweek = DashboardPeriodRules.fetchPlan(DashboardPeriodKind.WEEK, d("2026-12-16"))
        assertEquals(range("2026-12-14", "2026-12-16"), midweek.reportRange)
        assertEquals(range("2026-12-07", "2026-12-09"), midweek.previousRange)
        assertEquals(range("2026-12-10", "2026-12-16"), midweek.trendRange)

        val sunday = DashboardPeriodRules.fetchPlan(DashboardPeriodKind.WEEK, d("2026-12-20"))
        assertNull(sunday.trendRange)
    }

    @Test
    fun monthPlanFetchesSeparateTrendOnlyInFirstSixDays() {
        val early = DashboardPeriodRules.fetchPlan(DashboardPeriodKind.MONTH, d("2027-01-01"))
        assertEquals(range("2027-01-01", "2027-01-01"), early.reportRange)
        assertEquals(range("2026-12-26", "2027-01-01"), early.trendRange)

        assertEquals(
            range("2026-11-30", "2026-12-06"),
            DashboardPeriodRules.fetchPlan(DashboardPeriodKind.MONTH, d("2026-12-06")).trendRange,
        )
        assertNull(DashboardPeriodRules.fetchPlan(DashboardPeriodKind.MONTH, d("2026-12-07")).trendRange)
    }

    @Test
    fun customPlanKeepsChartOnCustomReport() {
        val plan = DashboardPeriodRules.fetchPlan(
            DashboardPeriodKind.CUSTOM, d("2026-12-16"), d("2026-11-01"), d("2026-11-03"),
        )
        assertEquals(range("2026-11-01", "2026-11-03"), plan.reportRange)
        assertNull(plan.trendRange)
        assertEquals(range("2026-10-29", "2026-10-31"), plan.previousRange)
    }

    // ── Zona waktu usaha ────────────────────────────────────────────────────

    @Test
    fun businessDateFromServerWinsOverDeviceClock() {
        // HP masih 31 Mar (New York), server sudah 1 Apr (zona usaha Jakarta)
        val clock = Clock.fixed(Instant.parse("2026-03-31T18:00:00Z"), ZoneId.of("America/New_York"))
        assertEquals(
            d("2026-04-01"),
            DashboardPeriodRules.resolveBusinessToday("2026-04-01", "Asia/Jakarta", clock),
        )
    }

    @Test
    fun fallbackUsesBusinessTimezoneNotDeviceTimezone() {
        val instant = Instant.parse("2026-03-31T18:00:00Z")
        val deviceClock = Clock.fixed(instant, ZoneId.of("America/New_York"))
        // Zona HP: 31 Mar 14.00; zona usaha (WIB): 1 Apr 01.00
        assertEquals(d("2026-04-01"), DashboardPeriodRules.resolveBusinessToday("", "Asia/Jakarta", deviceClock))
        assertEquals(d("2026-04-01"), DashboardPeriodRules.resolveBusinessToday("bukan-tanggal", "Asia/Jakarta", deviceClock))

        // Sebaliknya: HP di Jakarta sudah 1 Jan, usaha di Los Angeles masih 31 Des
        val jakartaClock = Clock.fixed(Instant.parse("2026-12-31T18:30:00Z"), ZoneId.of("Asia/Jakarta"))
        assertEquals(d("2026-12-31"), DashboardPeriodRules.resolveBusinessToday("", "America/Los_Angeles", jakartaClock))
    }

    @Test
    fun invalidBusinessTimezoneFallsBackToClockZone() {
        val clock = Clock.fixed(Instant.parse("2026-03-31T18:00:00Z"), ZoneId.of("America/New_York"))
        assertEquals(d("2026-03-31"), DashboardPeriodRules.resolveBusinessToday("", "", clock))
        assertEquals(d("2026-03-31"), DashboardPeriodRules.resolveBusinessToday("", "Bukan/Zona", clock))
    }
}
