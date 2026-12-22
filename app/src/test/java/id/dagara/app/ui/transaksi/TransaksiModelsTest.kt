package id.dagara.app.ui.transaksi

import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.HistoryDailyTotal
import id.dagara.app.data.model.HistoryListSummary
import id.dagara.app.ui.keuangan.shared.KeuanganPeriodPreset
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.transaksi.components.FilterPreviewState
import id.dagara.app.ui.transaksi.components.resolveFilterApplyButton
import java.math.BigDecimal
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TransaksiModelsTest {

    private val colors = LightDagaraColors
    private val today = LocalDate.of(2026, 12, 22)

    @Test
    fun saleStatusDisplaysMatchIndonesianTermsAndStrikethrough() {
        val paid = resolveSaleStatusDisplay("PAID", colors)
        assertEquals("Lunas", paid.label)
        assertFalse(paid.showDot)
        assertFalse(paid.isStruckThrough)

        val partial = resolveSaleStatusDisplay("PARTIAL", colors)
        assertEquals("DP", partial.label)
        assertTrue(partial.showDot)
        assertEquals(colors.teksPeringatan, partial.color)

        val unpaid = resolveSaleStatusDisplay("UNPAID", colors)
        assertEquals("Belum lunas", unpaid.label)
        assertTrue(unpaid.showDot)

        val voided = resolveSaleStatusDisplay("VOIDED", colors)
        assertEquals("Dibatalkan", voided.label)
        assertTrue(voided.isStruckThrough)

        val refunded = resolveSaleStatusDisplay("REFUNDED", colors)
        assertEquals("Direfund", refunded.label)
        assertEquals(colors.merah, refunded.color)
        assertTrue(refunded.isStruckThrough)
    }

    @Test
    fun purchaseStatusDetectsOverduePartialUnpaidAndPaid() {
        val overdue = resolvePurchaseStatusDisplay(
            status = "UNPAID",
            remainingAmount = BigDecimal("500000"),
            dueDate = "2026-12-10",
            today = today,
            colors = colors,
        )
        assertEquals("Lewat tempo", overdue.label)
        assertEquals(colors.merah, overdue.color)
        assertTrue(overdue.showDot)

        val partialFuture = resolvePurchaseStatusDisplay(
            status = "PARTIAL",
            remainingAmount = BigDecimal("200000"),
            dueDate = "2026-12-30",
            today = today,
            colors = colors,
        )
        assertEquals("Sebagian", partialFuture.label)
        assertEquals(colors.teksPeringatan, partialFuture.color)

        val unpaidNoDue = resolvePurchaseStatusDisplay(
            status = "UNPAID",
            remainingAmount = BigDecimal("350000"),
            dueDate = null,
            today = today,
            colors = colors,
        )
        assertEquals("Belum lunas", unpaidNoDue.label)

        val paid = resolvePurchaseStatusDisplay(
            status = "PAID",
            remainingAmount = BigDecimal.ZERO,
            dueDate = "2026-12-01",
            today = today,
            colors = colors,
        )
        assertEquals("Lunas", paid.label)
        assertFalse(paid.isStruckThrough)
    }

    @Test
    fun dynamicTaxLabelUsesSnapshotValuesWithoutHardcoding11Percent() {
        val excludeTax = sampleDetail(
            taxEnabled = true,
            taxLabel = "PPN",
            taxRate = BigDecimal("12.00"),
            taxMode = "EXCLUDE",
            taxAmount = BigDecimal("12000"),
        )
        assertEquals("PPN 12%", formatDynamicTaxLabel(excludeTax))

        val includeTax = sampleDetail(
            taxEnabled = true,
            taxLabel = "PB1",
            taxRate = BigDecimal("10.5"),
            taxMode = "INCLUDE",
            taxAmount = BigDecimal("10500"),
        )
        assertEquals("PB1 10,5% (sudah termasuk)", formatDynamicTaxLabel(includeTax))

        val disabled = sampleDetail(
            taxEnabled = false,
            taxLabel = "PPN",
            taxRate = BigDecimal("11"),
            taxMode = "EXCLUDE",
            taxAmount = BigDecimal("11000"),
        )
        assertNull(formatDynamicTaxLabel(disabled))

        val zeroTax = sampleDetail(
            taxEnabled = true,
            taxLabel = "PPN",
            taxRate = BigDecimal("11"),
            taxMode = "EXCLUDE",
            taxAmount = BigDecimal.ZERO,
            taxableBase = BigDecimal.ZERO,
        )
        assertNull(formatDynamicTaxLabel(zeroTax))
    }

    @Test
    fun historySubtitleIncludesVoidedCountOnlyWhenPositive() {
        assertEquals("14 transaksi", formatHistoryCountSubtitle(14, "transaksi", voidedCount = 0))
        assertEquals("14 transaksi · 2 dibatalkan", formatHistoryCountSubtitle(14, "transaksi", voidedCount = 2))
        assertEquals("1.234 nota · 1 dibatalkan", formatHistoryCountSubtitle(1234, "nota", voidedCount = 1))
    }

    @Test
    fun summaryAndDailyTotalsHideAmountsWhenNullOrOffline() {
        val summary = HistoryListSummary(
            totalAmount = 1_250_000L,
            transactionCount = 10L,
            voidedCount = 1L,
            unpaidAmount = 200_000L,
            unpaidCount = 2L,
        )
        assertEquals("Rp 1.250.000", formatSummaryAmountOrHidden(summary, isOffline = false, isHidden = false))
        assertEquals("Rp •••••", formatSummaryAmountOrHidden(summary, isOffline = false, isHidden = true))
        assertNull(formatSummaryAmountOrHidden(null, isOffline = false, isHidden = false))
        assertNull(formatSummaryAmountOrHidden(summary, isOffline = true, isHidden = false))

        val daily = HistoryDailyTotal(
            date = "2026-12-22",
            totalAmount = 500_000L,
            transactionCount = 5L,
            voidedCount = 1L,
        )
        assertEquals("5 transaksi · 1 dibatalkan · Rp 500.000", formatDailyHeaderTrailing(daily, "transaksi", isOffline = false))
        assertEquals("", formatDailyHeaderTrailing(daily, "transaksi", isOffline = true))
        assertEquals("", formatDailyHeaderTrailing(null, "transaksi", isOffline = false))
    }

    @Test
    fun filterApplyButtonUsesCountOrFallsBackHonestly() {
        assertEquals("Tampilkan 24 transaksi" to true, resolveFilterApplyButton(FilterPreviewState.Count(24), "transaksi"))
        assertEquals("Tidak ada yang cocok" to false, resolveFilterApplyButton(FilterPreviewState.Count(0), "transaksi"))
        assertEquals("Terapkan filter" to true, resolveFilterApplyButton(FilterPreviewState.Unavailable, "transaksi"))
        assertEquals("Terapkan filter" to true, resolveFilterApplyButton(FilterPreviewState.Loading, "nota"))
        assertEquals("Terapkan filter" to true, resolveFilterApplyButton(FilterPreviewState.Idle, "nota"))
    }

    @Test
    fun periodLabelDisplaysSemuaWithoutRangeCap() {
        assertEquals("Semua", formatPeriodButtonLabel(KeuanganPeriodPreset.SEMUA, today, today, today))
    }

    private fun sampleDetail(
        taxEnabled: Boolean,
        taxLabel: String?,
        taxRate: BigDecimal,
        taxMode: String?,
        taxAmount: BigDecimal,
        taxableBase: BigDecimal = BigDecimal("100000"),
    ) = CashTransactionDetail(
        id = "tx-1",
        receiptId = "STR-001",
        sessionId = "s-1",
        customerId = null,
        customerName = null,
        type = "SALE",
        status = "PAID",
        taxEnabled = taxEnabled,
        taxMode = taxMode,
        taxRate = taxRate,
        taxLabel = taxLabel,
        taxableBase = taxableBase,
        taxAmount = taxAmount,
        total = BigDecimal("112000"),
        paidAmount = BigDecimal("112000"),
        amountTendered = BigDecimal("120000"),
        changeAmount = BigDecimal("8000"),
        createdAt = "2026-12-22T09:00:00+07:00",
        items = emptyList(),
    )
}
