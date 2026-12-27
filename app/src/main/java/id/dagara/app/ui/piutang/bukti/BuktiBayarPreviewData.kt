package id.dagara.app.ui.piutang.bukti

import id.dagara.app.data.model.CustomerDebt
import id.dagara.app.data.model.ReceivablePaymentAllocation
import id.dagara.app.data.model.ReceivablePaymentHistory
import id.dagara.app.data.model.ReceivablePaymentProof
import java.math.BigDecimal

private fun note(order: Int, number: String, paid: Long, remaining: Long) = ReceivablePaymentAllocation(
    id = "a-$order", allocationOrder = order, receivableId = "n-$order", receivableNumber = number, receivableSource = "SALE",
    transactionId = null, transactionReceiptNumber = number, debtDate = "2026-11-12", dueDate = "2026-12-26",
    amount = BigDecimal(paid), balanceBefore = BigDecimal(paid + remaining), balanceAfter = BigDecimal(remaining),
    statusAfter = if (remaining == 0L) "PAID" else "PARTIAL",
)

internal fun samplePaymentProof() = ReceivablePaymentProof(
    payment = ReceivablePaymentHistory(
        id = "p-1", paymentNumber = "RCP-27122026-01-001", receivableId = "", customerId = "cust-1", customerName = "Pak Budi",
        transactionId = null, source = "SALE", amount = BigDecimal(200_000), method = "tunai", reference = null, notes = null,
        // 07.30 UTC = 14.30 WIB.
        paidAt = "2026-12-27T07:30:00Z", paymentDate = "2026-12-27", entryType = "PAYMENT", reversedPaymentId = null,
        receivedBy = "k-1", receivedByName = "Sari", balanceBefore = BigDecimal(250_000), balanceAfter = BigDecimal(50_000),
        isReversed = false, receivableStatus = "PARTIAL", receivableRemainingAmount = BigDecimal(50_000), isBatch = true, allocationCount = 2,
        allocations = listOf(note(1, "TRX-12112026-02-002", 100_000, 0), note(2, "TRX-14112026-01-001", 100_000, 50_000)),
    ),
    storeName = "Toko Dagara", outletName = "Toko Pusat", address = "Jl. Merdeka 10, Bandung", phone = "0812-0000-1111",
    header = null, footer = "Terima kasih", customerPhone = "0812-3456-7890",
)

/** Selain dua nota tadi, pelanggan ini masih punya nota lain Rp 75.000. */
internal fun sampleCustomerDebt() = CustomerDebt(BigDecimal(125_000), "2026-12-30")

internal fun sampleBuktiBayarUiState() = BuktiBayarUiState(paymentId = "p-1", proof = samplePaymentProof(), debt = sampleCustomerDebt())
