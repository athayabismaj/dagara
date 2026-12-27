package id.dagara.app.data.printer

import android.content.Context
import id.dagara.app.data.model.CustomerDebt
import id.dagara.app.data.model.ReceivablePaymentProof
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Mencetak bukti bayar piutang di printer kasir. Bukti tidak pernah membuka laci; yang dicetak lagi diberi tanda. */
class PaymentProofPrinter(
    private val context: Context,
    private val manager: ThermalPrinterManager,
    private val log: PrintedReceiptLog,
    private val zone: () -> ZoneId,
) {
    suspend fun print(proof: ReceivablePaymentProof, debt: CustomerDebt): PrinterResult = withContext(Dispatchers.IO) {
        val preferences = manager.getPrinterPreferences()
        if (preferences.printerConnectionType == PrinterConnectionType.SYSTEM.name) {
            return@withContext PrinterResult.Error("Cetak lewat jendela cetak Android.", PrinterErrorReason.SYSTEM_ONLY)
        }
        val number = proof.payment.paymentNumber
        val bytes = ReceivablePaymentSlipFormatter.slipBytes(proof, debt, preferences.paperSize, zone(), isReprint(number))
        when (val opened = manager.openConfiguredPrinter(context)) {
            is PrinterOpenResult.Failed -> opened.error
            is PrinterOpenResult.Opened -> {
                log.markSent(number)
                opened.sendOnce(bytes)
            }
        }
    }

    suspend fun isReprint(paymentNumber: String): Boolean = withContext(Dispatchers.IO) {
        log.wasSent(paymentNumber) || context.wasSentToAndroidPrinter(paymentProofJobName(paymentNumber))
    }
}

/** Nama pekerjaan di antrean cetak Android; dipakai lagi untuk mengenali bukti yang sudah pernah dicetak. */
internal fun paymentProofJobName(paymentNumber: String): String = "Bukti-$paymentNumber"
