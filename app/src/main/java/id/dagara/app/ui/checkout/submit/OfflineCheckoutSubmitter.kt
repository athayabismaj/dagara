package id.dagara.app.ui.checkout.submit

import id.dagara.app.data.local.checkout.LocalCheckoutResult
import id.dagara.app.data.local.checkout.LocalCheckoutService
import id.dagara.app.data.local.database.AtomicLocalWrite
import id.dagara.app.data.local.receipt.ReceiptNumberFormatter
import id.dagara.app.data.model.CheckoutSubmitCommand
import id.dagara.app.data.sync.runSuspendCatching
import id.dagara.app.ui.checkout.CheckoutLocalCommandAssembler
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.CompletedSale
import id.dagara.app.ui.checkout.LocalCheckoutCommandBuildResult
import id.dagara.app.ui.checkout.OrderClosing
import id.dagara.app.ui.checkout.PreAllocatedLocalReceipt
import id.dagara.app.ui.checkout.UncertainOrder
import id.dagara.app.ui.checkout.hasManualDiscount
import id.dagara.app.ui.checkout.soldOrder
import id.dagara.app.ui.checkout.toCompletedSale
import id.dagara.app.ui.components.notifications.Notif
import kotlinx.coroutines.flow.MutableStateFlow

/** Menyimpan pesanan di keranjang sebagai penjualan offline yang dikirim belakangan. */
internal class OfflineCheckoutSubmitter(
    private val uiState: MutableStateFlow<CheckoutUiState>,
    private val service: LocalCheckoutService?,
    private val commandBuilder: CheckoutLocalCommandAssembler,
    private val orderClosing: OrderClosing,
    private val atomicLocalWrite: AtomicLocalWrite,
    private val onActiveOrderClosed: () -> Unit,
    private val onSold: (CompletedSale) -> Unit,
    private val requestSync: suspend () -> Unit,
    /** Pemberitahuan bila keranjang melebihi stok di HP saat ini. Pesanan yang sudah tersimpan tidak pernah diperiksa. */
    val stockShortage: suspend () -> Notif? = { null },
) {
    /** Sebabnya bila tidak tersimpan; `null` berarti tersimpan. */
    suspend fun submit(): String? = when (val built = commandBuilder.build(uiState.value)) {
        is LocalCheckoutCommandBuildResult.Failed -> built.reason
        is LocalCheckoutCommandBuildResult.Success -> {
            val service = service ?: return "Penjualan belum bisa disimpan di HP ini. Nyalakan internet, lalu coba lagi."
            (save(service, built) as? LocalCheckoutResult.Failed)?.reason
        }
    }

    /**
     * Kiriman pertama yang belum pernah berangkat disimpan dengan kunci dan nomor nota yang sama. Catatan daringnya dilepas
     * dalam transaksi yang sama, jadi penjualannya tidak terkirim dua kali.
     */
    suspend fun saveInstead(command: CheckoutSubmitCommand): Boolean {
        if (uiState.value.hasManualDiscount()) return false
        val receiptNumber = command.receiptNumber?.takeIf(String::isNotBlank) ?: return false
        val service = service ?: return false
        val preAllocated = PreAllocatedLocalReceipt(
            clientGeneratedId = command.clientGeneratedId ?: command.idempotencyKey,
            receiptNumber = receiptNumber,
            occurredAtMillis = ReceiptNumberFormatter.parseWibIsoToMillis(command.receiptIssuedAt),
        )
        val built = commandBuilder.build(uiState.value, preAllocated) as? LocalCheckoutCommandBuildResult.Success ?: return false
        return save(service, built) is LocalCheckoutResult.Success
    }

    /**
     * Kiriman ini ternyata sudah menjadi penjualan offline dengan antreannya sendiri. Mengirimnya lagi bertemu nomor nota yang
     * sama dan berakhir sebagai nota kedua, jadi pesanannya cukup ditutup.
     */
    suspend fun closeIfSold(order: UncertainOrder): Boolean {
        val service = service ?: return false
        val key = order.command.clientGeneratedId ?: order.command.idempotencyKey
        if (runSuspendCatching { service.isSaved(key) }.getOrDefault(false).not()) return false
        val sale = runSuspendCatching { service.findSaved(key) }.getOrNull()?.toCompletedSale(order.orderId, order.soldOrder())
        if (order.orderId == uiState.value.activeOrderId) onActiveOrderClosed()
        orderClosing.closeOrFalse(order.orderId) { writeRest -> atomicLocalWrite.run { writeRest(sale) } }
        return true
    }

    private suspend fun save(service: LocalCheckoutService, sale: LocalCheckoutCommandBuildResult.Success): LocalCheckoutResult {
        val orderId = uiState.value.activeOrderId
        val sold = uiState.value.soldOrder()
        var result: LocalCheckoutResult = LocalCheckoutResult.Failed("")
        var completed: CompletedSale? = null
        val isSaved = orderClosing.close(orderId) { writeRest ->
            result = service.saveCheckout(sale.command) { saved ->
                writeRest(saved.toCompletedSale(orderId, sold, sale.warning).also { completed = it })
            }
            result is LocalCheckoutResult.Success
        }
        if (isSaved) {
            onActiveOrderClosed()
            completed?.let(onSold)
            requestSync()
        }
        return result
    }
}
