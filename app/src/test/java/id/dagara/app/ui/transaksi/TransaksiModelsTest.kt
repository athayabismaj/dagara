package id.dagara.app.ui.transaksi

import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.DocumentBusinessProfile
import id.dagara.app.data.model.HistoryDailyTotal
import id.dagara.app.data.model.HistoryListSummary
import id.dagara.app.ui.keuangan.shared.KeuanganPeriodPreset
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.transaksi.components.FilterPreviewState
import id.dagara.app.ui.transaksi.components.resolveFilterApplyButton
import id.dagara.app.ui.transaksi.detail.buildReceiptWhatsAppMessage
import id.dagara.app.ui.transaksi.detail.components.buildInfoRows
import id.dagara.app.ui.transaksi.detail.components.buildPaymentRows
import id.dagara.app.ui.transaksi.detail.components.formatMarginPercent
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
    fun voidedPurchaseIsStruckThroughEvenWithRemainingAndPastDueDate() {
        val voided = resolvePurchaseStatusDisplay(
            status = "VOIDED",
            remainingAmount = BigDecimal("500000"),
            dueDate = "2026-12-10",
            today = today,
            colors = colors,
        )
        assertEquals("Dibatalkan", voided.label)
        assertEquals(colors.teksKedua, voided.color)
        assertTrue(voided.isStruckThrough)
        assertEquals("VOIDED", PurchaseStatusFilter.DIBATALKAN.apiValue)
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

    @Test
    fun filterDraftsTrackActiveChipsDirtyStateAndChipRemoval() {
        val emptySales = SalesHistoryFilterDraft()
        assertFalse(emptySales.hasActiveNonPeriodFilter)
        assertFalse(emptySales.isDirty)
        assertTrue(emptySales.activeChips().isEmpty())

        val dirtySales = SalesHistoryFilterDraft(
            status = SalesStatusFilter.DP,
            paymentMethod = SalesPaymentMethodFilter.TEMPO,
            reviewFlag = SalesReviewFlagFilter.CREDIT_LIMIT_EXCEEDED_OFFLINE,
            sort = SalesHistorySort.NO_STRUK,
        )
        assertTrue(dirtySales.hasActiveNonPeriodFilter)
        assertTrue(dirtySales.isDirty)
        assertEquals(3, dirtySales.activeChips().size)
        assertEquals(SalesPaymentMethodFilter.SEMUA, dirtySales.removeChip("method").paymentMethod)
        assertEquals(SalesStatusFilter.SEMUA, dirtySales.removeChip("status").status)
        assertEquals(SalesReviewFlagFilter.SEMUA, dirtySales.removeChip("flag").reviewFlag)

        val dirtyPurchase = PurchaseHistoryFilterDraft(
            status = PurchaseStatusFilter.SEBAGIAN,
            supplierId = "sup-1",
            supplierName = "PT Sumber Makmur",
            sort = PurchaseHistorySort.TEMPO_TERDEKAT,
        )
        assertTrue(dirtyPurchase.hasActiveNonPeriodFilter)
        assertTrue(dirtyPurchase.isDirty)
        assertEquals(listOf("status" to "Sebagian", "supplier" to "PT Sumber Makmur"), dirtyPurchase.activeChips())
        assertNull(dirtyPurchase.removeChip("supplier").supplierId)
    }

    @Test
    fun paymentRowsInfoRowsAndMarginPercentMatchDetailSpec() {
        val tx = sampleDetail(
            taxEnabled = true,
            taxLabel = "PPN",
            taxRate = BigDecimal("12"),
            taxMode = "EXCLUDE",
            taxAmount = BigDecimal("12000"),
        ).copy(
            grossSubtotal = BigDecimal("110000"),
            totalDiscountAmount = BigDecimal("10000"),
            roundingAmount = BigDecimal("200"),
            total = BigDecimal("112200"),
            paidAmount = BigDecimal("112200"),
            amountTendered = BigDecimal("120000"),
            changeAmount = BigDecimal("7800"),
            paymentMethods = listOf("CASH"),
            cashierName = "Rina",
        )
        val (rows, emphasized) = buildPaymentRows(tx)
        val map = rows.toMap()
        assertEquals("Rp 110.000", map["Subtotal"])
        assertEquals("−Rp 10.000", map["Diskon"])
        assertEquals("Rp 100.000", map["DPP"])
        assertEquals("Rp 12.000", map["PPN 12%"])
        assertEquals("+Rp 200", map["Pembulatan tunai"])
        assertEquals("Rp 112.200", map["Total"])
        assertEquals("Rp 120.000", map["Uang diterima"])
        assertEquals("Rp 7.800", map["Kembalian"])
        assertEquals(setOf("Total"), emphasized)

        val lateInfo = buildInfoRows(
            tx.copy(flags = listOf("OUTSIDE_BUSINESS_HOURS", "OUTSIDE_HOURS_NO_PERMIT", "PRODUCT_INACTIVE_OFFLINE")),
            today,
        ).toMap()
        assertEquals("Di luar jam buka", lateInfo["Waktu jual"])
        assertEquals("Produk nonaktif", lateInfo["Perlu ditinjau"])

        val voidInfo = buildInfoRows(
            tx.copy(status = "VOIDED", voidNumber = "VD-1", voidedByName = "Pemilik", voidReason = "Salah input"),
            today,
        ).toMap()
        assertEquals("VD-1", voidInfo["No. pembatalan"])
        assertEquals("Pemilik", voidInfo["Dibatalkan oleh"])
        assertEquals("Salah input", voidInfo["Alasan pembatalan"])

        assertNull(voidInfo["No. lama"])
        val replaced = tx.copy(receiptId = "TRX-1-S1", originalReceiptId = "TRX-1")
        assertEquals("TRX-1", buildInfoRows(replaced, today).toMap()["No. lama"])
        val message = buildReceiptWhatsAppMessage(replaced, DocumentBusinessProfile())
        assertTrue(message.contains("Struk TRX-1-S1\nNo. lama: TRX-1\n"))
        assertFalse(buildReceiptWhatsAppMessage(tx, DocumentBusinessProfile()).contains("No. lama"))

        val refundInfo = buildInfoRows(
            tx.copy(status = "REFUNDED", refundNumber = "RF-1", refundRequestedByName = "Rina", refundReason = "Rusak"),
            today,
        ).toMap()
        assertEquals("RF-1", refundInfo["No. refund"])
        assertEquals("Rina", refundInfo["Direfund oleh"])
        assertEquals("Rusak", refundInfo["Alasan refund"])

        assertEquals("20%", formatMarginPercent(BigDecimal("20000"), BigDecimal("100000")))
        assertNull(formatMarginPercent(BigDecimal("20000"), BigDecimal.ZERO))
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
