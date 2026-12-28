package id.dagara.app.data.repository.v1

import id.dagara.app.data.model.CashTransaction
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionItem
import id.dagara.app.data.model.TransactionPaymentDetail
import id.dagara.app.data.remote.v1.CashierTransactionDto
import java.math.BigDecimal
import java.util.Locale

/*
 * Transaksi kasir & owner `/api/v1/sales/transactions` → model riwayat/struk.
 * Semua angka (total, pajak, pembulatan, HPP, laba, kembalian) diambil apa adanya dari server — tidak dihitung ulang.
 */

private fun Long.rp(): BigDecimal = BigDecimal.valueOf(this)

private fun CashierTransactionDto.uiPaymentMethods(): List<String> {
    val methods = (payments.map { it.method }.ifEmpty { paymentMethods })
        .map { it.lowercase(Locale.ROOT) }
        .distinct()
    return if (paymentType.equals(CheckoutV1PaymentMapper.CREDIT, ignoreCase = true)) methods + "credit" else methods
}

internal fun CashierTransactionDto.toCashTransaction(): CashTransaction = CashTransaction(
    id = id,
    receiptId = receiptNumber.ifBlank { id },
    originalReceiptId = originalReceiptNumber?.takeIf(String::isNotBlank),
    sessionId = cashSessionId,
    customerId = customerId,
    customerName = customerName,
    cashierId = cashierUserId,
    cashierName = cashierName.takeIf(String::isNotBlank),
    paymentMethods = uiPaymentMethods(),
    type = "SALE",
    status = status,
    total = total.rp(),
    paidAmount = paidAmount.rp(),
    remainingAmount = remainingAmount.rp(),
    createdAt = occurredAt.ifBlank { createdAt }.toDeviceOffsetIso(),
    flags = flags,
)

internal fun CashierTransactionDto.toCashTransactionDetail(): CashTransactionDetail = CashTransactionDetail(
    id = id,
    receiptId = receiptNumber.ifBlank { id },
    originalReceiptId = originalReceiptNumber?.takeIf(String::isNotBlank),
    sessionId = cashSessionId,
    customerId = customerId,
    customerName = customerName,
    userId = cashierUserId,
    cashierName = cashierName.takeIf(String::isNotBlank),
    paymentMethods = uiPaymentMethods(),
    payments = payments.map { payment ->
        TransactionPaymentDetail(
            id = payment.id,
            method = payment.method.lowercase(Locale.ROOT),
            amount = payment.amount.rp(),
            reference = payment.reference,
            paymentSource = if (payment.entryType.equals("SALE", ignoreCase = true)) "CHECKOUT" else payment.entryType,
            paidAt = payment.createdAt.toDeviceOffsetIso(),
            entryType = payment.entryType,
            cashLocation = payment.cashLocation?.takeIf(String::isNotBlank) ?: "NONE",
            cashSessionId = payment.cashSessionId,
        )
    },
    type = "SALE",
    status = status,
    grossSubtotal = grossSubtotal.rp(),
    itemDiscountTotal = itemDiscountTotal.rp(),
    transactionDiscountAmount = transactionDiscountAmount.rp(),
    totalDiscountAmount = totalDiscount.rp(),
    taxEnabled = taxEnabled,
    taxMode = taxMode,
    taxRate = taxRate,
    taxLabel = taxLabel,
    taxableBase = taxableBase.rp(),
    taxAmount = taxAmount.rp(),
    roundingAmount = roundingAmount.rp(),
    total = total.rp(),
    paidAmount = paidAmount.rp(),
    amountTendered = amountTendered.rp(),
    changeAmount = changeAmount.rp(),
    createdAt = occurredAt.ifBlank { createdAt }.toDeviceOffsetIso(),
    voidedAt = void?.createdAt?.toDeviceOffsetIso(),
    voidedByName = void?.voidedByName,
    voidReason = void?.reason,
    notes = notes,
    items = items.map { item ->
        CashTransactionItem(
            productId = item.productId,
            productName = item.productName,
            unitId = item.unitId,
            unitName = item.unitSymbol.takeIf(String::isNotBlank),
            quantity = item.quantity,
            priceAtTransaction = item.unitPrice.rp(),
            subtotal = item.subtotal.rp(),
            discountAmount = item.discountAmount.rp(),
            note = item.note,
            unitCost = item.unitCost?.rp(),
            cogsSubtotal = item.cogsSubtotal?.rp(),
            grossProfit = item.grossProfit?.rp(),
            baseQuantity = item.baseQuantity.takeIf { it.signum() > 0 },
        )
    },
    totalCogs = totalCogs?.rp(),
    grossProfit = grossProfit?.rp(),
    flags = flags,
    receivableId = receivable?.id,
    receivableStatus = receivable?.status ?: receivableStatus,
    receivableTotal = receivable?.amount?.rp(),
    receivablePaidAmount = receivable?.paidAmount?.rp(),
    receivableRemainingAmount = receivable?.remainingAmount?.rp(),
    receivableDueDate = receivable?.dueDate,
    voidNumber = void?.voidNumber,
    refundNumber = refund?.refundNumber,
    refundedAmount = refund?.refundedAmount?.rp(),
    refundDisposition = refund?.returnDisposition,
    refundReason = refund?.reason,
    refundRequestedByName = refund?.requestedByName,
    refundedAt = refund?.createdAt?.toDeviceOffsetIso(),
)
