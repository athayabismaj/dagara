package id.dagara.app.data.printer

import id.dagara.app.data.local.database.DevicePreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Printer yang gagal pada pemakaian terakhirnya. */
data class PrinterProblem(val connectionType: String, val address: String, val reason: PrinterErrorReason) {
    /** Setelah printernya diganti di Pengaturan, masalah printer lama tidak berlaku lagi. */
    fun isAbout(preferences: DevicePreferences): Boolean =
        connectionType == preferences.printerConnectionType && address == preferences.printerBluetoothAddress
}

/**
 * Keadaan printer menurut pemakaian terakhir (struk, label, slip, uji cetak, atau laci). Tidak pernah menghubungi printer
 * hanya untuk memeriksa, karena itu akan menahan cetakan yang sedang menunggu.
 */
internal class PrinterHealth {
    private val _problem = MutableStateFlow<PrinterProblem?>(null)
    val problem: StateFlow<PrinterProblem?> = _problem.asStateFlow()

    fun watch(opened: PrinterOpenResult, preferences: DevicePreferences): PrinterOpenResult = when (opened) {
        is PrinterOpenResult.Failed -> opened.also { report(it.error, preferences) }
        is PrinterOpenResult.Opened -> PrinterOpenResult.Opened(Watched(opened.connection, preferences))
    }

    private fun report(result: PrinterResult, preferences: DevicePreferences) {
        _problem.value = (result as? PrinterResult.Error)
            ?.takeIf { it.reason != PrinterErrorReason.SYSTEM_ONLY }
            ?.let { PrinterProblem(preferences.printerConnectionType, preferences.printerBluetoothAddress, it.reason) }
    }

    private inner class Watched(
        private val connection: PrinterConnection,
        private val preferences: DevicePreferences,
    ) : PrinterConnection by connection {
        override suspend fun write(data: ByteArray): PrinterResult = connection.write(data).also { report(it, preferences) }
    }
}
