package id.dagara.app.data.printer

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

enum class PrinterConnectionType(val label: String) {
    BLUETOOTH("Bluetooth"),
    USB("USB OTG"),
    SYSTEM("Android Print Dialog")
}

data class PrinterDeviceItem(
    val name: String,
    val address: String,
    val type: PrinterConnectionType
)

/** Sebab gagal, supaya layar tidak menebak dari teks pesan. */
enum class PrinterErrorReason {
    /** Belum ada printer yang dipilih atau terdeteksi. */
    NOT_CONFIGURED,
    PERMISSION,
    BLUETOOTH_OFF,
    CONNECT_FAILED,

    /** Tersambung, tetapi data tidak terkirim utuh. */
    WRITE_FAILED,

    /** Printer dipilih lewat dialog cetak Android; tidak bisa menerima perintah thermal. */
    SYSTEM_ONLY,
    OTHER,
}

sealed class PrinterResult {
    data object Success : PrinterResult()
    data class Error(
        val message: String,
        val reason: PrinterErrorReason = PrinterErrorReason.OTHER,
        /** Kiriman sudah dimulai, jadi kertasnya mungkin sudah keluar walau hasilnya gagal. */
        val mayHavePrinted: Boolean = false,
    ) : PrinterResult()
}

/** Sambungan terbuka ke satu printer. [write] berhasil hanya bila semua byte sudah diterima printer. */
interface PrinterConnection {
    suspend fun write(data: ByteArray): PrinterResult
    suspend fun close()
}

sealed interface PrinterOpenResult {
    data class Opened(val connection: PrinterConnection) : PrinterOpenResult
    data class Failed(val error: PrinterResult.Error) : PrinterOpenResult
}

/** Mengirim [data] lalu selalu menutup sambungannya. */
internal suspend fun PrinterOpenResult.sendOnce(data: ByteArray): PrinterResult = when (this) {
    is PrinterOpenResult.Failed -> error
    is PrinterOpenResult.Opened -> try {
        connection.write(data)
    } finally {
        withContext(NonCancellable) { connection.close() }
    }
}
