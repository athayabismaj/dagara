package id.dagara.app.ui.checkout

import id.dagara.app.data.local.checkout.SavedOfflineSale
import id.dagara.app.data.model.CheckoutReceipt
import id.dagara.app.data.repository.v1.CheckoutV1PaymentMapper
import id.dagara.app.data.sync.v1.SyncSettlementCalculator
import java.math.BigDecimal
import kotlinx.serialization.Serializable

/**
 * Penjualan yang baru selesai, untuk layar "Pembayaran berhasil". Disimpan bersama penjualannya, jadi kembaliannya masih bisa
 * dibaca setelah layar diputar atau aplikasi ditutup, sampai kasir memulai transaksi baru.
 */
@Serializable
data class CompletedSale(
    val orderId: String,
    val receiptNumber: String,
    /** Untuk membuka struknya; kosong bila notanya ada di server tetapi tidak bisa dibuka dari akun ini. */
    val receiptId: String? = null,
    /** Tersimpan di HP dan belum terkirim. */
    val isOffline: Boolean,
    /** `PAID`, `DOWN_PAYMENT`, atau `CREDIT`. */
    val paymentType: String,
    val payments: List<CompletedPayment> = emptyList(),
    val total: Long,
    val change: Long = 0,
    val remaining: Long = 0,
    val customerName: String? = null,
    val dueDate: String? = null,
    val hasDelivery: Boolean = false,
    val deliveryFee: Long = 0,
    val warning: String? = null,
) {
    val received: Long get() = payments.sumOf { it.amount }

    /** Tunai, DP tunai, atau bagian tunai bayar campur: uangnya masuk ke laci. */
    val hasCash: Boolean get() = payments.any { it.method == CheckoutV1PaymentMapper.CASH && it.amount > 0 }
}

/** [method] memakai nama server: `CASH`, `TRANSFER`, `QRIS`. Untuk tunai, [amount] adalah uang yang diterima. */
@Serializable
data class CompletedPayment(val method: String, val amount: Long, val reference: String? = null)

/** Angka dari kiriman yang disimpan server; kembaliannya dari jawaban server bila jawabannya sampai. */
internal fun UncertainOrder.toCompletedSale(transactionId: String?, answer: CheckoutReceipt?): CompletedSale {
    val total = command.expectedTotal ?: 0L
    val plan = CheckoutV1PaymentMapper.plan(command.paymentMethod, command.amountPaid, command.payments, command.expectedTotal).getOrNull()
    val settlement = plan?.let { SyncSettlementCalculator.settle(it.paymentType, it.payments, total).getOrNull() }
    return CompletedSale(
        orderId = orderId,
        receiptNumber = answer?.receiptNumber?.takeIf(String::isNotBlank) ?: command.receiptNumber.orEmpty(),
        receiptId = transactionId,
        isOffline = false,
        paymentType = plan?.paymentType ?: CheckoutV1PaymentMapper.PAID,
        payments = plan?.payments.orEmpty().map { CompletedPayment(it.method, it.amount, it.reference) },
        total = total,
        change = answer?.changeAmount?.toBigDecimalOrNull()?.toLong() ?: settlement?.changeAmount ?: 0L,
        remaining = settlement?.remainingAmount ?: 0L,
        customerName = snapshot.customer?.name,
        dueDate = command.issuedDueDate()?.takeIf { settlement != null && settlement.remainingAmount > 0 }?.toString(),
        hasDelivery = snapshot.isDeliveryEnabled,
        deliveryFee = snapshot.deliveryFee.toBigDecimalOrNull()?.takeIf { snapshot.isDeliveryEnabled }?.toLong() ?: 0L,
    )
}

internal fun SavedOfflineSale.toCompletedSale(orderId: String, sold: SoldOrder, warning: String? = null) = CompletedSale(
    orderId = orderId,
    receiptNumber = payload.receiptNumber,
    receiptId = routeId,
    isOffline = true,
    paymentType = payload.paymentType,
    payments = payload.payments.map { CompletedPayment(it.method, it.amount, it.reference) },
    total = payload.totals.total,
    change = payload.totals.changeAmount,
    remaining = payload.totals.remainingAmount,
    customerName = sold.customerName,
    dueDate = dueDate?.toString(),
    hasDelivery = sold.hasDelivery,
    deliveryFee = sold.deliveryFee,
    warning = warning,
)

/** Bagian pesanan yang tampil di layar berhasil tetapi tidak ada sebagai angka di kirimannya. */
internal data class SoldOrder(val customerName: String?, val hasDelivery: Boolean, val deliveryFee: Long)

internal fun CheckoutUiState.soldOrder() =
    SoldOrder(selectedCustomer?.name, isDeliveryEnabled, if (isDeliveryEnabled) deliveryFee.toLong() else 0L)

internal fun UncertainOrder.soldOrder() = SoldOrder(
    customerName = snapshot.customer?.name,
    hasDelivery = snapshot.isDeliveryEnabled,
    deliveryFee = if (snapshot.isDeliveryEnabled) (snapshot.deliveryFee.toBigDecimalOrNull() ?: BigDecimal.ZERO).toLong() else 0L,
)
