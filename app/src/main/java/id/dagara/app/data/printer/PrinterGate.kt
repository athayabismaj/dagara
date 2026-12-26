package id.dagara.app.data.printer

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** Batas tunggu printer yang tidak menjawab. */
data class PrinterLimits(
    val open: Duration = 15.seconds,
    val write: Duration = 20.seconds,
    /** Tambahan untuk [write], karena gambar besar memang lama dikirim ke printer Bluetooth. */
    val writePerKilobyte: Duration = 1.seconds,
    val close: Duration = 6.seconds,
) {
    fun writeOf(bytes: Int): Duration = write + writePerKilobyte * (bytes / 1024)
}

/**
 * Satu printer, satu pekerjaan: giliran dipegang sejak sambungan dibuka sampai ditutup, sehingga struk, label, dan
 * slip tidak pernah bercampur. Pekerjaan lain menunggu menurut urutan datangnya.
 *
 * Perintah ke printer berjalan di [worker], jadi printer yang diam hanya menahan benangnya sendiri. Kiriman yang
 * gagal atau melewati batas waktu ditandai [PrinterResult.Error.mayHavePrinted], sebab sebagian byte mungkin sudah
 * diterima printer.
 */
internal class PrinterGate(
    private val worker: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val limits: PrinterLimits = PrinterLimits(),
) {
    private val turn = Mutex()
    private val _isPrintingLabels = MutableStateFlow(false)

    /** Giliran sedang dipegang cetakan label, yang bisa berlangsung lama. Label yang masih menunggu giliran tidak dihitung. */
    val isPrintingLabels: StateFlow<Boolean> = _isPrintingLabels.asStateFlow()

    suspend fun open(isLabel: Boolean = false, open: suspend () -> PrinterOpenResult): PrinterOpenResult {
        turn.lock()
        _isPrintingLabels.value = isLabel
        var isHandedOver = false
        try {
            val opening = worker.async { open() }
            val result = try {
                withTimeoutOrNull(limits.open) { opening.await() } ?: NOT_ANSWERING.also { abandon(opening) }
            } catch (error: CancellationException) {
                abandon(opening)
                throw error
            } catch (error: Exception) {
                PrinterOpenResult.Failed(
                    PrinterResult.Error("Printer tidak bisa dibuka: ${error.localizedMessage}", PrinterErrorReason.CONNECT_FAILED),
                )
            }
            if (result !is PrinterOpenResult.Opened) return result
            isHandedOver = true
            return PrinterOpenResult.Opened(Turn(result.connection))
        } finally {
            if (!isHandedOver) release()
        }
    }

    private fun release() {
        _isPrintingLabels.value = false
        turn.unlock()
    }

    /** Sambungan yang baru terbuka setelah tidak ditunggu lagi langsung ditutup. */
    private fun abandon(opening: Deferred<PrinterOpenResult>) {
        worker.launch {
            opening.cancel()
            val late = runCatching { opening.await() }.getOrNull()
            if (late is PrinterOpenResult.Opened) late.connection.close()
        }
    }

    private inner class Turn(private val connection: PrinterConnection) : PrinterConnection {
        private val isClosed = AtomicBoolean(false)

        /** Kiriman yang sudah dimulai diselesaikan walau layarnya ditinggalkan, supaya kertas tidak terpotong. */
        override suspend fun write(data: ByteArray): PrinterResult = withContext(NonCancellable) {
            val result = answered(limits.writeOf(data.size)) { connection.write(data) }.getOrElse { error ->
                PrinterResult.Error("Kesalahan saat mencetak: ${error.localizedMessage}", PrinterErrorReason.WRITE_FAILED)
            } ?: PrinterResult.Error("Printer tidak menjawab saat mencetak.", PrinterErrorReason.WRITE_FAILED)
            if (result is PrinterResult.Error) {
                PrinterRecovery.markInterrupted(data)
                result.copy(mayHavePrinted = true)
            } else {
                result
            }
        }

        override suspend fun close() {
            if (!isClosed.compareAndSet(false, true)) return
            withContext(NonCancellable) {
                try {
                    answered(limits.close) { connection.close() }
                } finally {
                    release()
                }
            }
        }
    }

    /** `null` bila tidak menjawab sampai [limit]; perintahnya dihentikan lebih dulu sebelum giliran berikutnya. */
    private suspend fun <T> answered(limit: Duration, command: suspend () -> T): Result<T?> {
        val running = worker.async { runCatching { command() } }
        val answer = withTimeoutOrNull(limit) { running.await() }
        if (answer != null) return answer
        val stopping = worker.launch { running.cancel() }
        withTimeoutOrNull(limits.close) {
            stopping.join()
            running.join()
        }
        return Result.success(null)
    }

    private companion object {
        val NOT_ANSWERING = PrinterOpenResult.Failed(
            PrinterResult.Error(
                "Printer tidak menjawab. Pastikan printer menyala dan dalam jangkauan.",
                PrinterErrorReason.CONNECT_FAILED,
            ),
        )
    }
}
