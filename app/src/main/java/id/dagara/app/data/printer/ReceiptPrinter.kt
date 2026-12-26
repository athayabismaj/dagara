package id.dagara.app.data.printer

import android.content.Context
import android.print.PrintJob
import android.print.PrintManager
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.receiptNumber
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Mencetak struk dan mengingat yang sudah pernah dikirim. Struk yang dicetak lagi oleh kasir diberi tanda "Cetak ulang";
 * cetakan pemilik tidak pernah diberi tanda.
 */
class ReceiptPrinter(
    private val context: Context,
    private val manager: ThermalPrinterManager,
    private val log: PrintedReceiptLog,
    private val isCashier: () -> Boolean,
) {
    /** Struk yang diminta sekarang baru keluar setelah label yang sedang dicetak selesai. */
    val isWaitingForLabels: Boolean get() = manager.isPrintingLabels.value

    suspend fun print(transaction: CashTransactionDetail): PrinterResult = withContext(Dispatchers.IO) {
        if (manager.getPrinterPreferences().printerConnectionType == PrinterConnectionType.SYSTEM.name) {
            return@withContext PrinterResult.Error("Cetak lewat jendela cetak Android.", PrinterErrorReason.SYSTEM_ONLY)
        }
        val bytes = bytesOf(transaction)
        when (val opened = manager.openConfiguredPrinter(context)) {
            is PrinterOpenResult.Failed -> opened.error
            is PrinterOpenResult.Opened -> {
                log.markSent(transaction)
                opened.sendOnce(bytes)
            }
        }
    }

    /** Untuk sambungan yang sudah dibuka, misalnya setelah membuka laci. */
    internal suspend fun printTo(connection: PrinterConnection, transaction: CashTransactionDetail): PrinterResult {
        val bytes = bytesOf(transaction)
        log.markSent(transaction)
        return connection.write(bytes)
    }

    suspend fun isReprint(transaction: CashTransactionDetail): Boolean = withContext(Dispatchers.IO) {
        isCashier() && (log.wasSent(transaction) || wasSentToAndroid(transaction))
    }

    private suspend fun bytesOf(transaction: CashTransactionDetail) = manager.receiptBytes(transaction, isReprint = isReprint(transaction))

    /** Jendela cetak Android tidak mengabari aplikasi, tetapi daftar pekerjaannya bisa dibaca. */
    private fun wasSentToAndroid(transaction: CashTransactionDetail): Boolean {
        val name = androidPrintJobName(transaction)
        val jobs = runCatching { (context.getSystemService(Context.PRINT_SERVICE) as? PrintManager)?.printJobs }.getOrNull().orEmpty()
        return jobs.any { it.wasSent() && it.info.label == name }
    }

    private fun PrintJob.wasSent(): Boolean = isQueued || isStarted || isBlocked || isCompleted || isFailed
}

/** Nama pekerjaan di antrean cetak Android; dipakai lagi untuk mengenali struk yang sudah pernah dicetak. */
internal fun androidPrintJobName(transaction: CashTransactionDetail): String =
    "${if (transaction.status.equals("voided", true)) "Void" else "Faktur"}-${transaction.receiptNumber()}"
