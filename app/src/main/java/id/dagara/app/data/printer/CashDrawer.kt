package id.dagara.app.data.printer

import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.sync.runSuspendCatching
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import java.math.BigDecimal

/**
 * Laci uang yang tersambung ke printer. Terbuka hanya saat uang tunai masuk atau keluar, tidak pernah ikut cetakan.
 * [kick] mengembalikan `null` bila toko tidak memakai laci. Uangnya sudah tercatat, jadi laci yang macet cukup dikabarkan.
 */
class CashDrawer(private val scope: CoroutineScope, private val kick: suspend () -> PrinterResult?) {
    private val stuck = Channel<PrinterErrorReason>(capacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** Laci yang gagal dibuka, untuk dikabarkan sekali. */
    val failures: Flow<PrinterErrorReason> = stuck.receiveAsFlow()

    fun open() {
        scope.launch {
            val result = runSuspendCatching { kick() }.getOrElse { PrinterResult.Error("", PrinterErrorReason.OTHER) }
            if (result is PrinterResult.Error) stuck.trySend(result.reason)
        }
    }
}

/**
 * Uang tunai yang diterima saat penjualan, dan harus dikembalikan dari laci bila notanya dibatalkan atau direfund. Cicilan
 * piutang tidak ikut: server hanya membalik pembayaran saat penjualan, dan cicilan yang masih berlaku menolak pembatalannya.
 */
internal fun CashTransactionDetail.hasCashReceived(): Boolean = payments.any {
    it.amount > BigDecimal.ZERO &&
        (it.method.equals("CASH", ignoreCase = true) || it.method.equals("TUNAI", ignoreCase = true)) &&
        it.paymentSource.equals("CHECKOUT", ignoreCase = true)
}
