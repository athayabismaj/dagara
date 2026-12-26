package id.dagara.app.data.printer

/**
 * Printer yang kirimannya terputus di tengah gambar masih menunggu sisa gambarnya, sehingga awal cetakan
 * berikutnya (label atau struk) bisa tercetak sebagai bercak. Karena itu sambungan berikutnya diawali byte nol
 * sepanjang gambar yang terputus: bila gambarnya memang terputus, sisanya jadi putih; bila tidak, printer
 * mengabaikannya.
 */
internal object PrinterRecovery {
    /** Potongan gambar terbesar yang dikirim sekaligus: 64 baris kertas 80 mm, ditambah kepala perintahnya. */
    const val MAX_PENDING_BYTES = 64 * 72 + 8

    /** Byte gambar yang mungkin masih ditunggu printer; 0 bila cetakan terakhir utuh. */
    @Volatile
    private var pendingBytes = 0

    fun markInterrupted() = markPending(MAX_PENDING_BYTES)

    /** Kiriman [data] terputus. Tanpa gambar di dalamnya, printer tidak menunggu apa pun. */
    fun markInterrupted(data: ByteArray) = markPending(largestPicture(data))

    private fun markPending(bytes: Int) {
        pendingBytes = maxOf(pendingBytes, bytes)
    }

    fun guard(result: PrinterOpenResult): PrinterOpenResult =
        if (result is PrinterOpenResult.Opened && pendingBytes > 0) PrinterOpenResult.Opened(Flushing(result.connection)) else result

    /** Panjang perintah gambar `GS v 0` terbesar di [data], beserta kepala perintahnya. */
    private fun largestPicture(data: ByteArray): Int {
        fun number(at: Int) = (data[at].toInt() and 0xFF) + (data[at + 1].toInt() and 0xFF) * 256
        var largest = 0
        var at = 0
        while (at < data.size - 8) {
            if (data[at] == 0x1D.toByte() && data[at + 1] == 0x76.toByte() && data[at + 2] == 0x30.toByte()) {
                val length = minOf(number(at + 4).toLong() * number(at + 6) + 8, (data.size - at).toLong()).toInt()
                largest = maxOf(largest, length)
                at += length
            } else {
                at++
            }
        }
        return largest
    }

    private class Flushing(private val connection: PrinterConnection) : PrinterConnection by connection {
        override suspend fun write(data: ByteArray): PrinterResult {
            val pending = pendingBytes
            if (pending == 0) return connection.write(data)
            val result = connection.write(ByteArray(pending) + data)
            if (result is PrinterResult.Success) pendingBytes = 0
            return result
        }
    }
}
