package com.tbterminal.app.data.repository.v1

import com.tbterminal.app.data.model.CashTransaction
import com.tbterminal.app.data.model.CashTransactionDetail
import com.tbterminal.app.data.model.CashTransactionItem
import com.tbterminal.app.data.model.TransactionPaymentDetail
import com.tbterminal.app.data.remote.v1.CashierTransactionDto
import java.math.BigDecimal
import java.util.Locale

/*
 * Transaksi kasir `/api/v1/sales/transactions` → model riwayat/struk yang sudah ada.
 * Semua angka (total, pajak, pembulatan, kembalian) diambil apa adanya dari server — tidak dihitung ulang.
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
            note = item.note,
        )
    },
)
