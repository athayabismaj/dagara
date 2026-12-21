package id.dagara.app.ui.hutang

import id.dagara.app.data.model.BatchReversalBlockerItem
import id.dagara.app.data.model.SupplierPayable
import id.dagara.app.data.repository.v1.AgingBuckets
import id.dagara.app.data.repository.v1.AgingReport
import id.dagara.app.data.session.SessionUser
import id.dagara.app.navigation.ServerCapability
import id.dagara.app.ui.keuangan.shared.FifoNotePreviewStatus
import id.dagara.app.ui.keuangan.shared.TagihanDueFilter
import id.dagara.app.ui.keuangan.shared.TagihanDueTone
import id.dagara.app.ui.keuangan.shared.TagihanPaymentMethodFilter
import id.dagara.app.ui.keuangan.shared.TagihanPaymentSort
import id.dagara.app.ui.keuangan.shared.TagihanPaymentStatusFilter
import id.dagara.app.ui.keuangan.shared.TagihanSort
import id.dagara.app.ui.keuangan.shared.TagihanStatusFilter
import id.dagara.app.ui.keuangan.shared.computeFifoAllocationPreview
import id.dagara.app.ui.keuangan.shared.formatBlockingItemsMessage
import id.dagara.app.ui.keuangan.shared.toAgingCardBuckets
import java.math.BigDecimal
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HutangModelsTest {

    private val today = LocalDate.of(2026, 12, 19)

    @Test
    fun agingBucketsMergeDays61To90AndOver90IntoOver60() {
        val report = AgingReport(
            asOfDate = "2026-12-19",
            timezone = "Asia/Jakarta",
            totals = AgingBuckets(
                current = 10_000_000L,
                days1To30 = 5_000_000L,
                days31To60 = 3_000_000L,
                days61To90 = 2_000_000L,
                over90 = 1_500_000L,
                totalOutstanding = 21_500_000L,
                documentCount = 7L,
            ),
            parties = emptyList(),
        )
        val buckets = report.toAgingCardBuckets()
        assertEquals(10_000_000L, buckets.current)
        assertEquals(5_000_000L, buckets.days1To30)
        assertEquals(3_000_000L, buckets.days31To60)
        assertEquals(3_500_000L, buckets.over60)
        assertEquals(21_500_000L, buckets.total)
    }

    @Test
    fun filterAndSortTagihanSuppliersWorkByStatusDueQueryAndSort() {
        val suppliers = sampleHutangSuppliers()

        val overdue = filterTagihanSuppliers(
            suppliers,
            HutangTagihanFilterState(due = TagihanDueFilter.LEWAT_TEMPO),
            "",
            today,
        )
        assertEquals(listOf("sup-1"), overdue.map { it.supplierId })
        assertEquals(TagihanDueTone.RED, supplierDueBadge(overdue.single(), today).tone)

        val partial = filterTagihanSuppliers(
            suppliers,
            HutangTagihanFilterState(status = TagihanStatusFilter.SEBAGIAN),
            "",
            today,
        )
        assertEquals(listOf("sup-1", "sup-2"), partial.map { it.supplierId })

        val byCode = filterTagihanSuppliers(suppliers, HutangTagihanFilterState(), "SUP-0003", today)
        assertEquals(listOf("sup-3"), byCode.map { it.supplierId })

        val byName = filterTagihanSuppliers(
            suppliers,
            HutangTagihanFilterState(sort = TagihanSort.NAMA_AZ),
            "",
            today,
        )
        assertEquals(listOf("sup-2", "sup-1", "sup-3"), byName.map { it.supplierId })
    }

    @Test
    fun filterAndSortPaymentsHandleBatchReversedMethodActorAndQuery() {
        val payments = sampleHutangPayments()

        val cancelled = filterSupplierPayments(
            payments,
            HutangPaymentFilterState(status = TagihanPaymentStatusFilter.DIBATALKAN),
            "",
        )
        assertEquals(listOf("sp-3"), cancelled.map { it.id })

        val byActor = filterSupplierPayments(
            payments,
            HutangPaymentFilterState(actorUserId = "usr-1"),
            "",
        )
        assertEquals(listOf("sp-batch-1", "sp-2"), byActor.map { it.id })

        val byMethod = filterSupplierPayments(
            payments,
            HutangPaymentFilterState(method = TagihanPaymentMethodFilter.TRANSFER),
            "",
        )
        assertEquals("3 nota", supplierPaymentDocumentLabel(byMethod.single()))

        val largest = filterSupplierPayments(
            payments,
            HutangPaymentFilterState(sort = TagihanPaymentSort.NOMINAL_TERBESAR),
            "",
        )
        assertEquals(listOf("sp-batch-1", "sp-2", "sp-3"), largest.map { it.id })

        val byDocNo = filterSupplierPayments(payments, HutangPaymentFilterState(), "OBP-01122026-002")
        assertEquals(listOf("sp-2"), byDocNo.map { it.id })
    }

    @Test
    fun sortPayablesFifoMatchesServerOrderAndPreviewComputesAllocations() {
        val pLate = SupplierPayable(
            id = "p-c", supplierId = "s", supplierName = "S", purchaseId = "1",
            amount = BigDecimal("1000"), paidAmount = BigDecimal.ZERO, remainingAmount = BigDecimal("1000"),
            dueDate = "2026-12-20", debtDate = "2026-12-01", status = "belum_lunas", createdAt = "",
        )
        val pEarlyB = pLate.copy(id = "p-b", dueDate = "2026-12-10", debtDate = "2026-12-02", remainingAmount = BigDecimal("500"))
        val pEarlyA = pLate.copy(id = "p-a", dueDate = "2026-12-10", debtDate = "2026-12-01", remainingAmount = BigDecimal("400"))

        val sorted = sortPayablesFifo(listOf(pLate, pEarlyB, pEarlyA))
        assertEquals(listOf("p-a", "p-b", "p-c"), sorted.map { it.id })

        val preview = computeFifoAllocationPreview(
            unpaidSorted = sorted.map { it.toFifoNoteInput() },
            selectedIds = setOf("p-a", "p-b", "p-c"),
            enteredAmount = 600L,
            today = today,
        )
        assertEquals(400L, preview.allocatedById["p-a"])
        assertEquals(FifoNotePreviewStatus.LUNAS, preview.statusById["p-a"])
        assertEquals(200L, preview.allocatedById["p-b"])
        assertEquals(FifoNotePreviewStatus.SEBAGIAN, preview.statusById["p-b"])
        assertEquals(0L, preview.allocatedById["p-c"])
        assertEquals(FifoNotePreviewStatus.BELUM_TERBAYAR, preview.statusById["p-c"])
        assertEquals(900L, preview.overdueSelectedRemaining)
        assertEquals(1300L, preview.remainingAfterPayment)
    }

    @Test
    fun blockingItemsMessageIsSimpleIndonesian() {
        val single = formatBlockingItemsMessage(
            listOf(
                BatchReversalBlockerItem(
                    payableId = "p-1",
                    documentNumber = "PO-01122026-001",
                    latestPaymentId = "pmt-2",
                    latestPaymentNumber = "SPY-21122026-002",
                )
            )
        )
        assertTrue(single.contains("PO-01122026-001"))
        assertTrue(single.contains("SPY-21122026-002"))
    }

    @Test
    fun capabilitiesAllowOwnerAndBlockCashier() {
        val owner = SessionUser(
            userId = "u-1", name = "Hendra", role = "OWNER", isActive = true,
            capabilities = ServerCapability.OWNER_DEFAULT_SET,
        )
        val cashier = SessionUser(
            userId = "u-2", name = "Rina", role = "KASIR", isActive = true,
            capabilities = ServerCapability.KASIR_DEFAULT_SET,
        )
        val ownerCaps = HutangCapabilities.fromUser(owner)
        val cashierCaps = HutangCapabilities.fromUser(cashier)

        assertTrue(ownerCaps.canManagePayables)
        assertTrue(ownerCaps.canLoadMembers)
        assertFalse(cashierCaps.canManagePayables)
        assertFalse(cashierCaps.canLoadMembers)
    }
}
