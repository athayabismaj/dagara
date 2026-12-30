package id.dagara.app.data.printer

import android.content.Context

/** Membuka sambungan ke printer yang dipilih di Pengaturan. */
fun interface PrinterDriver {
    suspend fun open(context: Context, connectionType: String, address: String): PrinterOpenResult
}

/** Printer sungguhan: Bluetooth atau USB. */
object ThermalPrinterDriver : PrinterDriver {
    override suspend fun open(context: Context, connectionType: String, address: String): PrinterOpenResult = when (connectionType) {
        "BLUETOOTH" -> if (address.isBlank()) {
            failed("Printer Bluetooth belum dipilih. Silakan pilih printer di menu Pengaturan.", PrinterErrorReason.NOT_CONFIGURED)
        } else {
            BluetoothPrinterDriver.open(context, address)
        }
        "USB" -> {
            // Tanpa pilihan, pakai printer USB pertama yang terpasang.
            val target = address.ifBlank { UsbPrinterDriver.getConnectedUsbPrinters(context).firstOrNull()?.address }
            if (target == null) {
                failed("Tidak ada printer USB yang terdeteksi. Pastikan kabel OTG terhubung.", PrinterErrorReason.NOT_CONFIGURED)
            } else {
                UsbPrinterDriver.open(context, target)
            }
        }
        "SYSTEM" -> failed(
            "Pencetakan label / slip thermal membutuhkan printer Bluetooth atau USB.",
            PrinterErrorReason.SYSTEM_ONLY,
        )
        else -> failed("Pengaturan printer belum lengkap. Pilih printer lagi.", PrinterErrorReason.OTHER)
    }

    private fun failed(message: String, reason: PrinterErrorReason) = PrinterOpenResult.Failed(PrinterResult.Error(message, reason))
}
