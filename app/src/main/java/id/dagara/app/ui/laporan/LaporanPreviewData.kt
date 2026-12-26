package id.dagara.app.ui.laporan

import id.dagara.app.data.model.CashSession
import id.dagara.app.data.repository.v1.AgingBuckets
import id.dagara.app.data.repository.v1.AgingParty
import id.dagara.app.data.repository.v1.AgingReport
import id.dagara.app.data.repository.v1.CashSessionReport
import id.dagara.app.data.repository.v1.CashSessionReportSummary
import id.dagara.app.data.repository.v1.CategoryReportItem
import id.dagara.app.data.repository.v1.DailySalesMetrics
import id.dagara.app.data.repository.v1.PaymentMethodReportItem
import id.dagara.app.data.repository.v1.SalesPeriodMetrics
import id.dagara.app.data.repository.v1.SalesReport
import id.dagara.app.data.repository.v1.StockValuationItem
import id.dagara.app.data.repository.v1.StockValuationReport
import id.dagara.app.data.repository.v1.TopProductReportItem
import java.math.BigDecimal
import java.time.LocalDate

internal val sampleLaporanToday: LocalDate = LocalDate.of(2026, 12, 19)

internal fun sampleLaporanSalesReport(): SalesReport = SalesReport(
    startDate = "2026-12-01",
    endDate = "2026-12-19",
    timezone = "Asia/Jakarta",
    summary = SalesPeriodMetrics(
        transactionCount = 37L,
        grossSales = 24_720_000L,
        discounts = 580_000L,
        netSales = 24_140_000L,
        tax = 2_635_050L,
        rounding = 0L,
        totalBilled = 26_590_050L,
        cogs = 20_180_000L,
        grossProfit = 3_960_000L,
        refunds = 185_000L,
        refundCount = 1L,
        refundTaxableBase = 166_667L,
        refundCogsReturned = 140_000L,
        netSalesAfterRefunds = 23_973_333L,
        grossProfitAfterRefunds = 3_933_333L,
    ),
    daily = listOf(
        DailySalesMetrics("2026-12-19", SalesPeriodMetrics(transactionCount = 3, netSalesAfterRefunds = 1_450_000L, grossProfitAfterRefunds = 245_000L)),
        DailySalesMetrics("2026-12-10", SalesPeriodMetrics(transactionCount = 2, netSalesAfterRefunds = 798_500L, grossProfitAfterRefunds = 132_000L)),
        DailySalesMetrics("2026-12-06", SalesPeriodMetrics(transactionCount = 6, netSalesAfterRefunds = 4_810_000L, grossProfitAfterRefunds = 768_000L, refundCount = 1)),
        DailySalesMetrics("2026-12-05", SalesPeriodMetrics(transactionCount = 4, netSalesAfterRefunds = 2_577_000L, grossProfitAfterRefunds = 418_000L)),
        DailySalesMetrics("2026-12-04", SalesPeriodMetrics(transactionCount = 6, netSalesAfterRefunds = 4_044_500L, grossProfitAfterRefunds = 665_000L)),
        DailySalesMetrics("2026-12-03", SalesPeriodMetrics(transactionCount = 7, netSalesAfterRefunds = 4_439_000L, grossProfitAfterRefunds = 720_000L)),
    ),
    byPaymentMethod = listOf(
        PaymentMethodReportItem("CASH", 22, 13_480_000L),
        PaymentMethodReportItem("TRANSFER", 9, 4_760_000L),
        PaymentMethodReportItem("QRIS", 6, 575_000L),
    ),
    byCashier = emptyList(),
    topProducts = listOf(
        TopProductReportItem("p1", "SMN-001", "Semen Tiga Roda 50kg", "Semen & Perekat", "sak", BigDecimal("60"), 3_840_000L, 3_340_800L, 499_200L),
        TopProductReportItem("p2", "SMN-003", "Mortar Utama MU-380 Perekat Bata Ringan", "Semen & Perekat", "sak", BigDecimal("33"), 2_880_000L, 2_485_440L, 394_560L),
        TopProductReportItem("p3", "BSI-003", "Besi Beton Ulir 13mm SNI 12m", "Besi & Baja", "batang", BigDecimal("20"), 2_640_000L, 2_246_640L, 393_360L),
        TopProductReportItem("p4", "PSR-001", "Pasir Cor", "Pasir & Agregat", "m³", BigDecimal("8"), 2_400_000L, 1_920_000L, 480_000L),
        TopProductReportItem("p5", "PPA-004", "Pipa PVC Rucika D 4 Inch 4m", "Pipa & Fitting", "batang", BigDecimal("11"), 1_920_000L, 1_539_840L, 380_160L),
        TopProductReportItem("p6", "KYU-001", "Triplek Meranti 9mm", "Kayu & Triplek", "lembar", BigDecimal("14"), 1_680_000L, 1_417_920L, 262_080L),
    ),
    byCategory = listOf(
        CategoryReportItem("c1", "Semen & Perekat", BigDecimal("93"), 6_720_000L, 5_826_240L, 893_760L),
        CategoryReportItem("c2", "Besi & Baja", BigDecimal("20"), 2_640_000L, 2_246_640L, 393_360L),
        CategoryReportItem("c3", "Pasir & Agregat", BigDecimal("8"), 2_400_000L, 1_920_000L, 480_000L),
    ),
)

internal fun sampleLaporanPrevSalesReport(): SalesReport = SalesReport(
    startDate = "2026-11-01",
    endDate = "2026-11-19",
    timezone = "Asia/Jakarta",
    summary = SalesPeriodMetrics(
        transactionCount = 32L,
        netSalesAfterRefunds = 21_178_000L,
        grossProfitAfterRefunds = 3_382_000L,
    ),
    daily = emptyList(),
    byPaymentMethod = emptyList(),
    byCashier = emptyList(),
    topProducts = emptyList(),
    byCategory = emptyList(),
)

internal fun sampleLaporanCashSessionReport(): CashSessionReport = CashSessionReport(
    startDate = "2026-12-01",
    endDate = "2026-12-19",
    timezone = "Asia/Jakarta",
    summary = CashSessionReportSummary(sessionCount = 4, openCount = 1, closedCount = 3),
    byCashierTerminal = emptyList(),
    sessions = listOf(
        CashSession(
            id = "s1",
            userId = "u1",
            userName = "Rina Kartika",
            openedAt = "2026-12-06T07:00:00Z",
            closedAt = "2026-12-06T15:00:00Z",
            terminalCode = "02",
            openingCash = BigDecimal(500_000),
            systemCash = BigDecimal(3_290_000),
            closingCash = BigDecimal(3_285_000),
            difference = BigDecimal(-5_000),
            totalCashSales = BigDecimal(2_975_000),
            totalReceivableCash = BigDecimal.ZERO,
            totalExpenses = BigDecimal.ZERO,
            totalCashOutReversal = BigDecimal(185_000),
            notes = null,
            status = "CLOSED",
        ),
        CashSession(
            id = "s2",
            userId = "u2",
            userName = "Dedi Kurniawan",
            openedAt = "2026-12-04T07:00:00Z",
            closedAt = "2026-12-04T15:00:00Z",
            terminalCode = "01",
            openingCash = BigDecimal(300_000),
            systemCash = BigDecimal(1_388_000),
            closingCash = BigDecimal(1_388_000),
            difference = BigDecimal.ZERO,
            totalCashSales = BigDecimal(1_077_000),
            totalReceivableCash = BigDecimal(51_000),
            totalExpenses = BigDecimal(40_000),
            totalCashOutReversal = BigDecimal.ZERO,
            notes = null,
            status = "CLOSED",
        ),
        CashSession(
            id = "s3",
            userId = "u2",
            userName = "Dedi Kurniawan",
            openedAt = "2026-12-10T07:00:00Z",
            closedAt = "2026-12-10T15:00:00Z",
            terminalCode = "03",
            openingCash = BigDecimal(200_000),
            systemCash = BigDecimal(418_500),
            closingCash = BigDecimal(418_500),
            difference = BigDecimal.ZERO,
            totalCashSales = BigDecimal(258_500),
            totalReceivableCash = BigDecimal.ZERO,
            totalExpenses = BigDecimal(40_000),
            totalCashOutReversal = BigDecimal.ZERO,
            notes = null,
            status = "CLOSED",
        ),
        CashSession(
            id = "s4",
            userId = "u3",
            userName = "Agus Pratama",
            openedAt = "2026-12-19T07:40:00Z",
            closedAt = null,
            terminalCode = "01",
            openingCash = BigDecimal(300_000),
            systemCash = BigDecimal(488_500),
            closingCash = null,
            difference = null,
            totalExpenses = BigDecimal.ZERO,
            notes = null,
            status = "OPEN",
        ),
    ),
)

internal fun sampleLaporanStockReport(): StockValuationReport = StockValuationReport(
    outletId = "out-1",
    outletName = "Toko Utama",
    totalSkuCount = 11,
    totalQuantity = BigDecimal("1140"),
    totalValuation = 109_215_500L,
    items = listOf(
        StockValuationItem("1", "ATP-002", "Spandek Pasir 0.35mm 4m Merah", "c1", "Atap", "lembar", BigDecimal("80"), 198_000L, 15_840_000L),
        StockValuationItem("2", "SMN-001", "Semen Tiga Roda 50kg", "c2", "Semen", "sak", BigDecimal("271"), 57_500L, 15_582_500L),
        StockValuationItem("3", "ATP-001", "Spandek Galvalum 0.30mm 3m", "c1", "Atap", "lembar", BigDecimal("138"), 108_000L, 14_904_000L),
        StockValuationItem("4", "BSI-003", "Besi Beton Ulir 13mm SNI 12m", "c3", "Besi", "batang", BigDecimal("129"), 115_000L, 14_835_000L),
        StockValuationItem("5", "BSI-002", "Besi Beton Ulir 10mm SNI 12m", "c3", "Besi", "batang", BigDecimal("213"), 69_500L, 14_803_500L),
        StockValuationItem("6", "BSI-004", "Baja Ringan Kanal C75 0.75mm 6m", "c3", "Besi", "batang", BigDecimal("174"), 85_000L, 14_790_000L),
        StockValuationItem("7", "KYU-003", "Multiplek Cor 18mm", "c4", "Kayu", "lembar", BigDecimal("71"), 208_000L, 14_768_000L),
        StockValuationItem("8", "CAT-001", "Cat Tembok Avian 25kg", "c5", "Cat", "pail", BigDecimal("22"), 470_000L, 10_340_000L),
        StockValuationItem("9", "PPA-004", "Pipa PVC Rucika D 4 Inch 4m", "c6", "Pipa", "batang", BigDecimal("64"), 146_000L, 9_344_000L),
        StockValuationItem("10", "CAT-007", "Kuas Cat 3 Inch", "c5", "Cat", "buah", BigDecimal.ZERO, 9_500L, 0L),
        StockValuationItem("11", "BSI-011", "Kawat Bendrat 1kg", "c3", "Besi", "rol", BigDecimal.ZERO, 21_000L, 0L),
    ),
)

internal fun sampleLaporanReceivablesAging(): AgingReport = AgingReport(
    asOfDate = "2026-12-19",
    timezone = "Asia/Jakarta",
    totals = AgingBuckets(
        current = 4_250_000L,
        days1To30 = 8_910_000L,
        days31To60 = 3_420_000L,
        days61To90 = 1_584_971L,
        over90 = 1_000_000L,
        totalOutstanding = 19_164_971L,
        documentCount = 45L,
    ),
    parties = listOf(
        AgingParty("c1", "CUS-001", "PT Bangun Persada Properti", AgingBuckets(current = 1_200_000L, days1To30 = 3_200_000L, days31To60 = 1_500_000L, totalOutstanding = 5_900_000L, documentCount = 6)),
        AgingParty("c2", "CUS-002", "CV Karya Mandiri", AgingBuckets(current = 0L, days1To30 = 2_400_000L, over90 = 1_000_000L, totalOutstanding = 3_400_000L, documentCount = 4)),
        AgingParty("c3", "CUS-003", "UD Sinar Abadi", AgingBuckets(current = 3_050_000L, totalOutstanding = 3_050_000L, documentCount = 3)),
    ),
)

internal fun sampleLaporanPayablesAging(): AgingReport = AgingReport(
    asOfDate = "2026-12-19",
    timezone = "Asia/Jakarta",
    totals = AgingBuckets(
        current = 40_000_000L,
        days1To30 = 28_806_800L,
        totalOutstanding = 68_806_800L,
        documentCount = 5L,
    ),
    parties = listOf(
        AgingParty("s1", "SUP-001", "PT Semen Nusantara", AgingBuckets(current = 40_000_000L, days1To30 = 28_806_800L, totalOutstanding = 68_806_800L, documentCount = 5)),
    ),
)

internal fun sampleLaporanUiState(
    tab: LaporanTab = LaporanTab.PENJUALAN,
): LaporanUiState = LaporanUiState(
    activeTab = tab,
    period = LaporanPeriodOption.BULAN_INI,
    customStart = LocalDate.of(2026, 12, 1),
    customEnd = sampleLaporanToday,
    today = sampleLaporanToday,
    salesReport = sampleLaporanSalesReport(),
    prevSalesReport = sampleLaporanPrevSalesReport(),
    cashSessionReport = sampleLaporanCashSessionReport(),
    stockReport = sampleLaporanStockReport(),
    receivablesAging = sampleLaporanReceivablesAging(),
    payablesAging = sampleLaporanPayablesAging(),
)
