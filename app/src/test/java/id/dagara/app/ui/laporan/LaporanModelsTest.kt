package id.dagara.app.ui.laporan

import id.dagara.app.data.model.CashSession
import id.dagara.app.data.remote.v1.AgingPartyV1Dto
import id.dagara.app.data.remote.v1.SalesReportV1Dto
import id.dagara.app.data.remote.v1.StockValuationReportV1Dto
import id.dagara.app.data.repository.v1.AgingBuckets
import id.dagara.app.data.repository.v1.AgingParty
import id.dagara.app.data.repository.v1.PaymentMethodReportItem
import id.dagara.app.data.repository.v1.StockValuationItem
import java.math.BigDecimal
import java.time.LocalDate
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LaporanModelsTest {

    private val today = LocalDate.of(2026, 12, 19)

    @Test
    fun resolveDateRange_duaBelasBulan_uses365DaysInclusive() {
        val range = resolveLaporanDateRange(LaporanPeriodOption.DUA_BELAS_BULAN, today, today, today)
        assertEquals(365L, range.dayCount)
        assertEquals(today.minusDays(364L), range.start)
        assertEquals(today, range.end)
        assertEquals("12 bulan terakhir", LaporanPeriodOption.DUA_BELAS_BULAN.label)
        assertNull(resolveLaporanPreviousRange(LaporanPeriodOption.DUA_BELAS_BULAN, today, today, today))
    }

    @Test
    fun resolvePreviousRange_bulanIni_clampsShorterPreviousMonth() {
        val march31 = LocalDate.of(2026, 3, 31)
        val prev = resolveLaporanPreviousRange(LaporanPeriodOption.BULAN_INI, march31, march31, march31)
        assertEquals(LocalDate.of(2026, 2, 1), prev?.start)
        assertEquals(LocalDate.of(2026, 2, 28), prev?.end)
        assertEquals("bulan lalu", prev?.label)
    }

    @Test
    fun resolvePreviousRange_hariMingguDanPilihTanggal() {
        val hari = resolveLaporanPreviousRange(LaporanPeriodOption.HARI_INI, today, today, today)
        assertEquals(LocalDate.of(2026, 12, 18), hari?.start)
        assertEquals("kemarin", hari?.label)

        val minggu = resolveLaporanPreviousRange(LaporanPeriodOption.MINGGU_INI, today, today, today)
        // 2026-12-19 is Saturday -> Monday is 2026-12-14 -> prev is 2026-12-07..2026-12-13
        assertEquals(LocalDate.of(2026, 12, 7), minggu?.start)
        assertEquals(LocalDate.of(2026, 12, 13), minggu?.end)
        assertEquals("minggu lalu", minggu?.label)

        val custom = resolveLaporanPreviousRange(
            LaporanPeriodOption.PILIH_TANGGAL,
            LocalDate.of(2026, 12, 10),
            LocalDate.of(2026, 12, 14),
            today,
        )
        assertEquals(LocalDate.of(2026, 12, 5), custom?.start)
        assertEquals(LocalDate.of(2026, 12, 9), custom?.end)
        assertEquals("periode sebelumnya", custom?.label)
    }

    @Test
    fun formatComparison_handlesUpDownFlatAndZeroPrevious() {
        val up = formatLaporanComparison(113_200L, 100_000L, "bulan lalu")
        assertEquals("▲ 13,2%", up.arrowAndPercent)
        assertEquals(" dari bulan lalu", up.suffixText)
        assertEquals(LaporanBadgeTone.GOOD, up.tone)

        val down = formatLaporanComparison(90_000L, 100_000L, "kemarin")
        assertEquals("▼ 10%", down.arrowAndPercent)
        assertEquals(LaporanBadgeTone.RED, down.tone)

        val flat = formatLaporanComparison(100_000L, 100_000L, "minggu lalu")
        assertEquals("", flat.arrowAndPercent)
        assertEquals("Sama dengan minggu lalu", flat.suffixText)

        val zeroYesterday = formatLaporanComparison(50_000L, 0L, "kemarin")
        assertEquals("Kemarin tidak ada penjualan", zeroYesterday.suffixText)

        val zeroMonth = formatLaporanComparison(50_000L, 0L, "bulan lalu")
        assertEquals("Tidak ada penjualan bulan lalu", zeroMonth.suffixText)
    }

    @Test
    fun buildPaymentMethodRows_hidesTempoWhenAbsentAndShowsWhenPresent() {
        val withoutTempo = buildPaymentMethodRows(
            listOf(
                PaymentMethodReportItem("CASH", 2, 750_000L),
                PaymentMethodReportItem("TRANSFER", 1, 250_000L),
            )
        )
        assertEquals(listOf("Tunai", "Transfer", "QRIS"), withoutTempo.map { it.label })
        assertEquals("75%", withoutTempo[0].percentText)
        assertEquals("25%", withoutTempo[1].percentText)
        assertEquals("0%", withoutTempo[2].percentText)

        val withTempo = buildPaymentMethodRows(
            listOf(
                PaymentMethodReportItem("CASH", 2, 500_000L),
                PaymentMethodReportItem("TEMPO", 1, 500_000L),
            )
        )
        assertEquals(listOf("Tunai", "Transfer", "QRIS", "Tempo"), withTempo.map { it.label })
        assertEquals("50%", withTempo[0].percentText)
        assertEquals("50%", withTempo[3].percentText)
    }

    @Test
    fun formatTopProductsCountLabel_usesTotalProductsSoldOr100PlusFallback() {
        assertEquals("12 produk", formatTopProductsCountLabel(12))
        assertEquals("100+ produk", formatTopProductsCountLabel(100))
        assertEquals("142 produk", formatTopProductsCountLabel(100, totalProductsSold = 142L))
    }

    @Test
    fun reportsV1Dtos_parseTempoUnknownMethodAndNullableGapFields() {
        val json = Json { ignoreUnknownKeys = true }
        val salesDto = json.decodeFromString(
            SalesReportV1Dto.serializer(),
            """
            {
              "startDate": "2026-12-01",
              "endDate": "2026-12-19",
              "totalProductsSold": 142,
              "byPaymentMethod": [
                {"method": "CASH", "transactionCount": 5, "amount": 500000},
                {"method": "TEMPO", "transactionCount": 2, "amount": 300000},
                {"method": "EWALLET", "transactionCount": 1, "amount": 200000}
              ]
            }
            """.trimIndent(),
        )
        assertEquals(142L, salesDto.totalProductsSold)
        assertEquals(listOf("CASH", "TEMPO", "EWALLET"), salesDto.byPaymentMethod.map { it.method })

        val rows = buildPaymentMethodRows(
            salesDto.byPaymentMethod.map { PaymentMethodReportItem(it.method, it.transactionCount, it.amount) }
        )
        assertEquals(listOf("Tunai", "Transfer", "QRIS", "Tempo", "Ewallet"), rows.map { it.label })
        assertEquals("30%", rows.first { it.key == "TEMPO" }.percentText)

        val stockDto = json.decodeFromString(
            StockValuationReportV1Dto.serializer(),
            """{"totalValuation": 100000, "zeroStockCount": 5}""",
        )
        assertEquals(5L, stockDto.zeroStockCount)

        val stockWithoutField = json.decodeFromString(
            StockValuationReportV1Dto.serializer(),
            """{"totalValuation": 100000}""",
        )
        assertNull(stockWithoutField.zeroStockCount)

        val agingDto = json.decodeFromString(
            AgingPartyV1Dto.serializer(),
            """{"partyId": "c1", "partyName": "UD A", "earliestDueDate": "2026-11-26", "maxDaysOverdue": 23}""",
        )
        assertEquals("2026-11-26", agingDto.earliestDueDate)
        assertEquals(23, agingDto.maxDaysOverdue)
    }

    @Test
    fun aggregateShifts_separatesOpenSessionsAndGroupsCashierDevices() {
        val sessions = listOf(
            CashSession(
                id = "s1", userId = "u1", userName = "Budi",
                openedAt = "2026-12-01T07:00:00Z", closedAt = "2026-12-01T15:00:00Z",
                terminalCode = "03",
                openingCash = BigDecimal(200_000), systemCash = BigDecimal(500_000),
                closingCash = BigDecimal(500_000), difference = BigDecimal.ZERO,
                totalExpenses = BigDecimal.ZERO, totalCashSales = BigDecimal(300_000),
                notes = null, status = "CLOSED",
            ),
            CashSession(
                id = "s2", userId = "u1", userName = "Budi",
                openedAt = "2026-12-02T07:00:00Z", closedAt = "2026-12-02T15:00:00Z",
                terminalCode = "01",
                openingCash = BigDecimal(300_000), systemCash = BigDecimal(700_000),
                closingCash = BigDecimal(695_000), difference = BigDecimal(-5_000),
                totalExpenses = BigDecimal.ZERO, totalCashSales = BigDecimal(400_000),
                notes = null, status = "CLOSED",
            ),
            CashSession(
                id = "s3", userId = "u2", userName = "Rina",
                openedAt = "2026-12-19T07:40:00Z", closedAt = null,
                terminalCode = "02",
                openingCash = BigDecimal(500_000), systemCash = BigDecimal(800_000),
                closingCash = null, difference = null,
                totalExpenses = BigDecimal.ZERO, notes = null, status = "OPEN",
            ),
        )
        val summary = aggregateClosedShiftSummary(sessions)
        assertEquals(2, summary.closedCount)
        assertEquals(1, summary.openCount)
        assertEquals(500_000L, summary.openingCash)
        assertEquals(1_195_000L, summary.closingCash)
        assertEquals(-5_000L, summary.difference)

        val rows = aggregateCashierShiftRows(sessions)
        assertEquals(1, rows.size)
        assertEquals("Budi", rows[0].cashierName)
        assertEquals(2, rows[0].sessionCount)
        assertEquals("Perangkat 01, 03", rows[0].devicesLabel)
        assertEquals(-5_000L, rows[0].difference)

        val uncounted = sessions.first { it.status == "CLOSED" }.copy(difference = BigDecimal.ZERO, isRecovered = true, isCashCounted = false)
        assertEquals(1, aggregateClosedShiftSummary(listOf(uncounted)).uncountedCount)
        val row = aggregateCashierShiftRows(listOf(uncounted)).single()
        assertEquals("Uang belum dihitung", shiftDifferenceBadge(row.difference, row.uncountedCount).first)
        assertEquals("Kas cocok", shiftDifferenceBadge(0L, 0).first)
    }

    @Test
    fun filterStockItems_filtersZeroAndMatchesNameOrSku() {
        val items = listOf(
            StockValuationItem("1", "SMN-001", "Semen Tiga Roda", "c", "Semen", "sak", BigDecimal(10), 50_000L, 500_000L),
            StockValuationItem("2", "CAT-001", "Cat Avian", "c", "Cat", "pail", BigDecimal(5), 200_000L, 1_000_000L),
            StockValuationItem("3", "CAT-007", "Kuas Cat", "c", "Cat", "buah", BigDecimal.ZERO, 10_000L, 0L),
        )
        assertEquals(1, zeroStockProductCount(items))
        assertEquals(2, positiveStockProductCount(items))

        val noZero = filterStockItems(items, query = "", includeZero = false)
        assertEquals(listOf("2", "1"), noZero.map { it.productId })

        val skuMatch = filterStockItems(items, query = "smn", includeZero = false)
        assertEquals(listOf("1"), skuMatch.map { it.productId })

        val withZero = filterStockItems(items, query = "cat", includeZero = true)
        assertTrue(withZero.any { it.productId == "3" })
    }

    @Test
    fun agingPartyStatusBadge_usesMaxDaysOverdueWhenPresentElseOldestBucket() {
        val exact = AgingParty(
            "p1", "C1", "PT A",
            AgingBuckets(days1To30 = 100_000L, totalOutstanding = 100_000L, documentCount = 1),
            maxDaysOverdue = 23,
        )
        assertEquals("Lewat 23 hari" to LaporanBadgeTone.RED, agingPartyStatusBadge(exact))

        val fallbackOver90 = AgingParty(
            "p2", "C2", "PT B",
            AgingBuckets(days1To30 = 50_000L, over90 = 10_000L, totalOutstanding = 60_000L, documentCount = 2),
        )
        assertEquals("Lewat >90 hari" to LaporanBadgeTone.RED, agingPartyStatusBadge(fallbackOver90))

        val currentOnly = AgingParty(
            "p3", "C3", "PT C",
            AgingBuckets(current = 50_000L, totalOutstanding = 50_000L, documentCount = 1),
        )
        assertEquals("Belum jatuh tempo" to LaporanBadgeTone.NEUTRAL, agingPartyStatusBadge(currentOnly))
    }

    @Test
    fun productMarginUsesNetSalesFromServer_includingLoss() {
        assertEquals("-5,7%", formatLaporanPercent(-2_919L, 51_081L))
        assertEquals("16,7%", formatLaporanPercent(5_000L, 30_000L))
    }
}
