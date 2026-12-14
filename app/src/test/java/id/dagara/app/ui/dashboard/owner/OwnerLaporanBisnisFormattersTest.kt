package id.dagara.app.ui.dashboard.owner

import id.dagara.app.data.remote.DailySalesSummaryDto
import id.dagara.app.data.remote.SalesReceivableSummaryDto
import id.dagara.app.data.remote.SalesReportRangeDto
import id.dagara.app.data.remote.SalesReportResponseDto
import id.dagara.app.data.remote.SalesReportTotalsDto
import java.math.BigDecimal
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class OwnerLaporanBisnisFormattersTest {

    private val today = LocalDate.of(2026, 11, 20)

    @Test
    fun detectLaporanPresetIdentifiesBuiltInAndCustomRanges() {
        assertEquals(
            LaporanPeriodPreset.HARI_INI,
            detectLaporanPreset("2026-11-20", "2026-11-20", today)
        )
        assertEquals(
            LaporanPeriodPreset.TUJUH_HARI,
            detectLaporanPreset("2026-11-14", "2026-11-20", today)
        )
        assertEquals(
            LaporanPeriodPreset.TIGA_PULUH_HARI,
            detectLaporanPreset("2026-10-22", "2026-11-20", today)
        )
        assertEquals(
            LaporanPeriodPreset.BULAN_INI,
            detectLaporanPreset("2026-11-01", "2026-11-20", today)
        )
        assertEquals(
            LaporanPeriodPreset.KUSTOM,
            detectLaporanPreset("2026-11-10", "2026-11-15", today)
        )
    }

    @Test
    fun detectLaporanPresetPrefersHariIniOnFirstDayOfMonth() {
        val firstOfMonth = LocalDate.of(2026, 11, 1)
        assertEquals(
            LaporanPeriodPreset.HARI_INI,
            detectLaporanPreset("2026-11-01", "2026-11-01", firstOfMonth)
        )
    }

    @Test
    fun formatLaporanPeriodChipLabelHandlesSameMonthCrossMonthAndCrossYear() {
        assertEquals("Hari ini", formatLaporanPeriodChipLabel("2026-11-20", "2026-11-20", today))
        assertEquals("7 hari", formatLaporanPeriodChipLabel("2026-11-14", "2026-11-20", today))
        assertEquals("Bulan ini", formatLaporanPeriodChipLabel("2026-11-01", "2026-11-20", today))
        assertEquals("14 Nov", formatLaporanPeriodChipLabel("2026-11-14", "2026-11-14", today))
        assertEquals("10\u201315 Nov", formatLaporanPeriodChipLabel("2026-11-10", "2026-11-15", today))
        assertEquals("28 Okt\u20133 Nov", formatLaporanPeriodChipLabel("2026-10-28", "2026-11-03", today))
        assertEquals("28 Des '25\u20133 Jan '26", formatLaporanPeriodChipLabel("2025-12-28", "2026-01-03", today))
    }

    @Test
    fun formatLaporanRangeTextFormatsHumanReadableIndonesianDates() {
        assertEquals("20 Nov 2026", formatLaporanRangeText("2026-11-20", "2026-11-20"))
        assertEquals("14 \u2013 20 Nov 2026", formatLaporanRangeText("2026-11-14", "2026-11-20"))
        assertEquals("28 Okt \u2013 3 Nov 2026", formatLaporanRangeText("2026-10-28", "2026-11-03"))
        assertEquals("28 Des 2025 \u2013 3 Jan 2026", formatLaporanRangeText("2025-12-28", "2026-01-03"))
    }

    @Test
    fun formatLaporanShortCurrencyPreservesTwoDecimalPrecisionForMillions() {
        assertEquals("Rp 6,91 jt", formatLaporanShortCurrency(BigDecimal("6910000")))
        assertEquals("Rp 1,79 jt", formatLaporanShortCurrency(BigDecimal("1790000")))
        assertEquals("Rp 4,5 jt", formatLaporanShortCurrency(BigDecimal("4500000")))
        assertEquals("Rp 1,25 M", formatLaporanShortCurrency(BigDecimal("1250000000")))
        assertEquals("Rp 550.000", formatLaporanShortCurrency(BigDecimal("550000")))
    }

    @Test
    fun percentageMarginAndAovCalculationsWorkAcrossEdgeCases() {
        assertEquals("70,2%", formatLaporanPercent(BigDecimal("4850000"), BigDecimal("6910000")))
        assertEquals("0%", formatLaporanPercent(BigDecimal("100"), BigDecimal.ZERO))

        val report = SalesReportResponseDto(
            range = SalesReportRangeDto("2026-11-14", "2026-11-20"),
            totals = SalesReportTotalsDto(
                transactionCount = 74,
                grossRevenue = BigDecimal("7460000"),
                paidAmount = BigDecimal("6910000"),
                outstandingAmount = BigDecimal("550000"),
                grossProfit = BigDecimal("1790000")
            ),
            receivables = SalesReceivableSummaryDto(
                createdReceivableAmount = BigDecimal.ZERO,
                paidAmount = BigDecimal.ZERO,
                remainingAmount = BigDecimal.ZERO,
                receivableCount = 0
            )
        )
        assertEquals("Margin 24%", formatLaporanGrossMarginText(report))
        assertEquals(
            BigDecimal("100811"),
            computeLaporanAverageOrderValue(BigDecimal("7460000"), 74)
        )
        assertEquals(BigDecimal.ZERO, computeLaporanAverageOrderValue(BigDecimal("7460000"), 0))
    }

    @Test
    fun weekdayAndDailyAverageFormatting() {
        assertEquals("Jum, 20 Nov", formatLaporanWeekdayShortDate("2026-11-20"))
        assertEquals("Kam, 19 Nov", formatLaporanWeekdayShortDate("2026-11-19"))

        val daily = listOf(
            DailySalesSummaryDto("2026-11-20", 24, BigDecimal("2450000"), BigDecimal.ZERO),
            DailySalesSummaryDto("2026-11-19", 31, BigDecimal("3120000"), BigDecimal.ZERO),
            DailySalesSummaryDto("2026-11-18", 19, BigDecimal("1890000"), BigDecimal.ZERO)
        )
        assertEquals(BigDecimal("2486667"), computeLaporanAverageDailyRevenue(daily))
        assertEquals(BigDecimal.ZERO, computeLaporanAverageDailyRevenue(emptyList()))
    }

    @Test
    fun `computeLaporanBarFraction computes bounded proportions`() {
        assertEquals(0.25f, computeLaporanBarFraction(BigDecimal("250"), BigDecimal("1000")), 0.0001f)
        assertEquals(1f, computeLaporanBarFraction(BigDecimal("1500"), BigDecimal("1000")), 0.0001f)
        assertEquals(0f, computeLaporanBarFraction(BigDecimal.ZERO, BigDecimal("1000")), 0.0001f)
        assertEquals(0f, computeLaporanBarFraction(BigDecimal("100"), BigDecimal.ZERO), 0.0001f)
        assertEquals(0f, computeLaporanBarFraction(BigDecimal("-50"), BigDecimal("1000")), 0.0001f)
    }

    @Test
    fun paymentMethodLabelAndIconMappingMatchesEachPaymentChannel() {
        assertEquals("Tunai", toLaporanPaymentMethodLabel("CASH"))
        assertEquals("Tunai", toLaporanPaymentMethodLabel(" tunai "))
        assertEquals("QRIS", toLaporanPaymentMethodLabel("QRIS"))
        assertEquals("QRIS", toLaporanPaymentMethodLabel("qr"))
        assertEquals("Transfer bank", toLaporanPaymentMethodLabel("TRANSFER"))
        assertEquals("Transfer bank", toLaporanPaymentMethodLabel("bank_transfer"))
        assertEquals("Hutang", toLaporanPaymentMethodLabel("CREDIT"))
        assertEquals("DP", toLaporanPaymentMethodLabel("partial"))

        assertEquals(OwnerIcons.Banknote, laporanPaymentMethodIcon("CASH"))
        assertEquals(OwnerIcons.Banknote, laporanPaymentMethodIcon("tunai"))
        assertEquals(OwnerIcons.Qris, laporanPaymentMethodIcon("QRIS"))
        assertEquals(OwnerIcons.Qris, laporanPaymentMethodIcon("qr"))
        assertEquals(OwnerIcons.BankTransfer, laporanPaymentMethodIcon("TRANSFER"))
        assertEquals(OwnerIcons.BankTransfer, laporanPaymentMethodIcon("bank_transfer"))
        assertEquals(OwnerIcons.Wallet, laporanPaymentMethodIcon("DP"))
        assertEquals(OwnerIcons.Receipt, laporanPaymentMethodIcon("DEBT"))
        assertEquals(OwnerIcons.Receipt, laporanPaymentMethodIcon("hutang"))
        assertEquals(OwnerIcons.CreditCard, laporanPaymentMethodIcon("kartu_debit"))
    }
}
