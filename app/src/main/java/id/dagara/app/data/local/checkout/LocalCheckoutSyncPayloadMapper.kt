package id.dagara.app.data.local.checkout

import id.dagara.app.data.local.receipt.ReceiptNumberFormatter
import id.dagara.app.data.remote.v1.CheckoutDiscountDto
import id.dagara.app.data.remote.v1.CheckoutPaymentRequestDto
import id.dagara.app.data.remote.v1.SyncCheckoutItemRequestDto
import id.dagara.app.data.remote.v1.SyncCheckoutRequestDto
import id.dagara.app.data.remote.v1.SyncCheckoutTotalsDto
import id.dagara.app.data.remote.v1.SyncEntityRefDto
import id.dagara.app.data.repository.v1.CheckoutV1PaymentMapper
import id.dagara.app.data.sync.v1.SyncPayloads
import id.dagara.app.data.sync.v1.SyncSettlementCalculator
import id.dagara.app.data.validation.requireWholeRupiah
import id.dagara.app.domain.pricing.PricingEngine
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId

/**
 * Body `/api/v1/sync/checkouts` untuk satu checkout offline. Dibuat SEKALI saat transaksi disimpan
 * lalu dibekukan di `sync_queue.payloadJson`.
 */
internal object LocalCheckoutSyncPayloadMapper {
    const val DISCOUNT_NONE = "NONE"
    const val DISCOUNT_CATALOG = "CATALOG"
    const val DISCOUNT_MANUAL = "MANUAL"

    fun build(
        command: LocalCheckoutCommand,
        clientGeneratedId: String,
        receiptNumber: String,
        occurredAtMillis: Long,
        sessionRef: SyncEntityRefDto,
        customerRef: SyncEntityRefDto?,
        zone: ZoneId = ReceiptNumberFormatter.WIB_ZONE,
    ): SyncCheckoutRequestDto {
        val data = command.v1 ?: fallbackData(command)
        return SyncCheckoutRequestDto(
            clientGeneratedId = clientGeneratedId,
            sessionRef = sessionRef,
            receiptNumber = receiptNumber,
            occurredAt = SyncPayloads.isoInstant(occurredAtMillis),
            customerRef = data.customerRef ?: customerRef,
            items = data.items,
            transactionDiscount = data.transactionDiscount,
            paymentType = data.paymentType,
            payments = data.payments,
            totals = data.totals,
            dueDays = data.dueDate?.let { dueDate ->
                val issuedOn = Instant.ofEpochMilli(occurredAtMillis).atZone(zone).toLocalDate()
                require(isDueDateAllowed(dueDate, issuedOn)) { DUE_DATE_IN_PAST_MESSAGE }
                dueDays(dueDate, issuedOn)
            },
            notes = (data.notes ?: command.note)?.trim()?.takeIf(String::isNotEmpty),
        )
    }

    /**
     * Pemetaan dari angka [LocalCheckoutCommand] bila pemanggil tidak menyertakan [OfflineCheckoutV1Data]
     * (mis. pengujian lama). Diskon baris dikirim sebagai MANUAL nominal tetap; server tetap memvalidasi.
     */
    fun fallbackData(command: LocalCheckoutCommand): OfflineCheckoutV1Data {
        val items = command.items.map { item ->
            val gross = PricingEngine.roundRupiahHalfUp(item.priceAtTransaction.multiply(item.quantity))
            val discount = item.discount.requireWholeRupiah()
            SyncCheckoutItemRequestDto(
                productId = item.productServerId?.trim()?.takeIf(String::isNotEmpty)
                    ?: throw IllegalArgumentException("Data ${item.productNameSnapshot} belum lengkap di HP ini. Nyalakan internet, lalu muat ulang daftar produk."),
                productName = SyncPayloads.productName(item.productNameSnapshot),
                unitId = item.unitServerId?.trim()?.takeIf(String::isNotEmpty),
                qty = item.quantity.stripTrailingZeros(),
                discountSource = if (discount > 0) DISCOUNT_MANUAL else DISCOUNT_NONE,
                discount = if (discount > 0) CheckoutDiscountDto("FIXED_AMOUNT", BigDecimal.valueOf(discount)) else null,
                grossAmount = gross,
                discountAmount = discount,
                subtotal = item.subtotal.requireWholeRupiah(),
                note = item.note?.trim()?.takeIf(String::isNotEmpty),
            )
        }
        val paymentType = CheckoutV1PaymentMapper.paymentType(command.paymentMethod)
        val payments = if (paymentType == CheckoutV1PaymentMapper.CREDIT) {
            emptyList()
        } else {
            val lines = command.payments.orEmpty().filter { it.amount > BigDecimal.ZERO }
            if (lines.isNotEmpty()) {
                lines.map { line ->
                    CheckoutPaymentRequestDto(
                        method = CheckoutV1PaymentMapper.method(line.method) ?: line.method.trim().uppercase(),
                        amount = line.amount.requireWholeRupiah(),
                        reference = line.reference?.trim()?.takeIf(String::isNotEmpty),
                    )
                }
            } else if (command.paidAmount > BigDecimal.ZERO) {
                val method = if (paymentType == CheckoutV1PaymentMapper.DOWN_PAYMENT) {
                    CheckoutV1PaymentMapper.CASH
                } else {
                    CheckoutV1PaymentMapper.method(command.paymentMethod) ?: CheckoutV1PaymentMapper.CASH
                }
                listOf(CheckoutPaymentRequestDto(method = method, amount = command.paidAmount.requireWholeRupiah()))
            } else {
                emptyList()
            }
        }
        val grossSubtotal = items.sumOf { it.grossAmount }
        val itemDiscountTotal = items.sumOf { it.discountAmount }
        val total = command.total.requireWholeRupiah()
        val settlement = SyncSettlementCalculator.settle(paymentType, payments, total).getOrThrow()
        return OfflineCheckoutV1Data(
            items = items,
            paymentType = paymentType,
            payments = payments,
            totals = SyncCheckoutTotalsDto(
                grossSubtotal = grossSubtotal,
                itemDiscountTotal = itemDiscountTotal,
                transactionDiscountAmount = (command.discount.requireWholeRupiah() - itemDiscountTotal).coerceAtLeast(0),
                taxableBase = command.taxableBase.requireWholeRupiah(),
                taxAmount = command.taxAmount.requireWholeRupiah(),
                roundingAmount = command.roundingAmount.requireWholeRupiah(),
                total = total,
                paidAmount = settlement.paidAmount,
                changeAmount = settlement.changeAmount,
                remainingAmount = settlement.remainingAmount,
            ),
            notes = command.note,
        )
    }
}
