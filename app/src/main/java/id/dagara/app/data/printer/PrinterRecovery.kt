package id.dagara.app.data.printer

/**
 * Printer yang kirimannya terputus di tengah gambar masih menunggu sisa gambarnya, sehingga awal cetakan
 * berikutnya (label atau struk) bisa tercetak sebagai bercak. Karena itu sambungan berikutnya diawali byte nol
 * sepanjang satu potongan gambar: bila gambarnya memang terputus, sisanya jadi putih; bila tidak, printer
 * mengabaikannya.
 */
internal object PrinterRecovery {
    /** Potongan gambar terbesar yang dikirim sekaligus: 64 baris kertas 80 mm, ditambah kepala perintahnya. */
    const val MAX_PENDING_BYTES = 64 * 72 + 8

    @Volatile
    private var isInterrupted = false

    fun markInterrupted() {
        isInterrupted = true
    }

    fun guard(result: PrinterOpenResult): PrinterOpenResult =
        if (result is PrinterOpenResult.Opened && isInterrupted) PrinterOpenResult.Opened(Flushing(result.connection)) else result

    private class Flushing(private val connection: PrinterConnection) : PrinterConnection by connection {
        override suspend fun write(data: ByteArray): PrinterResult {
            if (!isInterrupted) return connection.write(data)
            val result = connection.write(ByteArray(MAX_PENDING_BYTES) + data)
            if (result is PrinterResult.Success) isInterrupted = false
            return result
        }
    }
}
