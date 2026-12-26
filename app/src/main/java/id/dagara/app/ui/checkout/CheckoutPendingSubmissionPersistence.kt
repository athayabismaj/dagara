package id.dagara.app.ui.checkout

import id.dagara.app.data.model.CheckoutPaymentLine
import id.dagara.app.data.model.CheckoutSubmitCommand
import id.dagara.app.data.model.CheckoutSubmitItem
import java.math.BigDecimal
import kotlinx.serialization.Serializable

@Serializable
internal data class PersistedCheckoutSubmitItem(
    val productId: String,
    val quantity: String,
    val discountType: String? = null,
    val discountValue: String? = null,
    val note: String? = null,
    val unitId: String? = null,
)

@Serializable
internal data class PersistedCheckoutPaymentLine(
    val method: String,
    val amount: String,
    val reference: String? = null
)

@Serializable
internal data class PersistedCheckoutSubmitCommand(
    val idempotencyKey: String,
    val items: List<PersistedCheckoutSubmitItem>,
    val paymentMethod: String,
    val amountPaid: String,
    val payments: List<PersistedCheckoutPaymentLine>? = null,
    val customerId: String? = null,
    val notes: String? = null,
    /** 0 = lunas. Bawaan 30 untuk catatan versi lama, yang harus terkirim lagi dengan angka yang sama. */
    val dueDays: Int = 30,
    val transactionDiscountType: String? = null,
    val transactionDiscountValue: String? = null,
    val checkoutAttemptId: String? = null,
    val managerApprovalId: String? = null,
    val receiptNumber: String? = null,
    val receiptIssuedAt: String? = null,
    val deviceId: String? = null,
    val clientGeneratedId: String? = null,
    val expectedTotal: Long? = null,
    val quotationId: String? = null,
)

@Serializable
internal data class PersistedCheckoutPendingSubmission(
    val command: PersistedCheckoutSubmitCommand,
    val cartItems: List<PersistedCartItemDraft> = emptyList(),
    val customer: PersistedCustomerSnapshot? = null,
    val customerSearchQuery: String = "",
    val transactionDiscountType: String? = null,
    val transactionDiscountValue: String? = null,
    val selectedPaymentMethod: String = PaymentMethod.TUNAI.name,
    val amountPaidInput: String = "",
    val dpMethod: String? = null,
    val mixedCash: String = "",
    val mixedOther: String = "",
    val mixedOtherMethod: String? = null,
    val transferAccountId: String? = null,
    val transferReference: String = "",
    // Tiga kolom ini hanya dibaca, dari catatan versi lama yang membayar dengan sampai lima baris.
    val isSplitPaymentEnabled: Boolean = false,
    val isSplitDpMode: Boolean = false,
    val splitPaymentLines: List<PersistedSplitPaymentLine> = emptyList(),
    val isDeliveryEnabled: Boolean = false,
    val deliveryFee: String = "0",
    val deliveryFeeInput: String = "",
    val deliveryAddress: String = "",
    val deliveryCourier: String = "",
    val deliveryFleet: String = "",
    val deliveryRecipientPhone: String = "",
    val deliveryVehiclePlate: String = "",
    val deliverySpecialInstructions: String = "",
    val activeQuotationId: String? = null,
    val activeQuotationNumber: String? = null,
    val dueDate: String? = null,
)

internal fun CheckoutSubmitCommand.toPersisted(): PersistedCheckoutSubmitCommand {
    return PersistedCheckoutSubmitCommand(
        idempotencyKey = idempotencyKey,
        items = items.map { item ->
            PersistedCheckoutSubmitItem(
                productId = item.productId,
                quantity = item.quantity.stripTrailingZeros().toPlainString(),
                discountType = item.discountRequest?.type?.name,
                discountValue = item.discountRequest?.value?.stripTrailingZeros()?.toPlainString(),
                note = item.note,
                unitId = item.unitId,
            )
        },
        paymentMethod = paymentMethod,
        amountPaid = amountPaid,
        payments = payments?.map { line ->
            PersistedCheckoutPaymentLine(
                method = line.method,
                amount = line.amount,
                reference = line.reference
            )
        },
        customerId = customerId,
        notes = notes,
        dueDays = dueDays ?: 0,
        transactionDiscountType = transactionDiscount?.type?.name,
        transactionDiscountValue = transactionDiscount?.value?.stripTrailingZeros()?.toPlainString(),
        checkoutAttemptId = checkoutAttemptId,
        managerApprovalId = managerApprovalId,
        receiptNumber = receiptNumber,
        receiptIssuedAt = receiptIssuedAt,
        deviceId = deviceId,
        clientGeneratedId = clientGeneratedId,
        expectedTotal = expectedTotal,
        quotationId = quotationId,
    )
}

internal fun PersistedCheckoutSubmitCommand.toDomainOrNull(expectedKey: String): CheckoutSubmitCommand? {
    if (idempotencyKey.isBlank() || idempotencyKey != expectedKey || items.isEmpty()) {
        return null
    }
    if (amountPaid.toBigDecimalOrNull() == null) return null

    val domainItems = items.map { item ->
        val qty = item.quantity.toBigDecimalOrNull()?.takeIf { it > BigDecimal.ZERO } ?: return null
        val itemDiscount = parseDiscountPair(item.discountType, item.discountValue)
        if (item.discountType != null && itemDiscount == null) return null
        CheckoutSubmitItem(
            productId = item.productId,
            quantity = qty,
            discountRequest = itemDiscount,
            note = item.note,
            unitId = item.unitId,
        )
    }

    val txDiscount = parseDiscountPair(transactionDiscountType, transactionDiscountValue)
    if (transactionDiscountType != null && txDiscount == null) return null

    val domainPayments = payments?.map { line ->
        if (line.amount.toBigDecimalOrNull() == null) return null
        CheckoutPaymentLine(
            method = line.method,
            amount = line.amount,
            reference = line.reference
        )
    }

    return CheckoutSubmitCommand(
        idempotencyKey = idempotencyKey,
        items = domainItems,
        paymentMethod = paymentMethod,
        amountPaid = amountPaid,
        payments = domainPayments,
        customerId = customerId,
        notes = notes,
        dueDays = dueDays.takeIf { it > 0 },
        transactionDiscount = txDiscount,
        checkoutAttemptId = checkoutAttemptId,
        managerApprovalId = managerApprovalId,
        receiptNumber = receiptNumber,
        receiptIssuedAt = receiptIssuedAt,
        deviceId = deviceId,
        clientGeneratedId = clientGeneratedId,
        expectedTotal = expectedTotal,
        quotationId = quotationId,
    )
}
