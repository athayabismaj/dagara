package id.dagara.app.data.printer

import android.content.Context
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

object UsbPrinterDriver {

    fun getConnectedUsbPrinters(context: Context): List<PrinterDeviceItem> = runCatching {
        val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager ?: return emptyList()
        val deviceList = usbManager.deviceList ?: return emptyList()

        val results = mutableListOf<PrinterDeviceItem>()
        for ((name, device) in deviceList) {
            val isPrinter = runCatching {
                (0 until device.interfaceCount).any { i ->
                    val iface = device.getInterface(i)
                    iface.interfaceClass == UsbConstants.USB_CLASS_PRINTER || iface.interfaceClass == 7
                }
            }.getOrDefault(false)
            if (isPrinter || device.vendorId != 0) {
                val productName = runCatching { device.productName }.getOrNull()?.takeIf(String::isNotBlank)
                val fallbackName = runCatching { device.deviceName }.getOrNull()?.takeIf(String::isNotBlank)
                val displayName = productName
                    ?: fallbackName
                    ?: "USB Printer (VID:${device.vendorId})"
                results.add(
                    PrinterDeviceItem(
                        name = displayName,
                        address = name,
                        type = PrinterConnectionType.USB
                    )
                )
            }
        }
        results
    }.getOrDefault(emptyList())

    suspend fun print(context: Context, deviceName: String, data: ByteArray): PrinterResult =
        open(context, deviceName).sendOnce(data)

    suspend fun open(context: Context, deviceName: String): PrinterOpenResult = withContext(Dispatchers.IO) {
        val usbManager = runCatching { context.getSystemService(Context.USB_SERVICE) as? UsbManager }.getOrNull()
            ?: return@withContext failed("Layanan USB tidak tersedia pada perangkat.")
        val deviceList = runCatching { usbManager.deviceList }.getOrNull()
            ?: return@withContext failed("Perangkat USB belum terbaca. Cabut, pasang lagi, lalu coba lagi.")
        val device = deviceList[deviceName]
            ?: deviceList.values.firstOrNull { device ->
                runCatching { device.deviceName }.getOrNull() == deviceName ||
                    runCatching { device.productName }.getOrNull() == deviceName
            }
            ?: return@withContext failed("Printer USB ($deviceName) tidak ditemukan. Periksa kabel USB.")
        if (!runCatching { usbManager.hasPermission(device) }.getOrDefault(false)) {
            return@withContext failed("Izinkan aplikasi memakai printer USB, lalu coba lagi.", PrinterErrorReason.PERMISSION)
        }
        val (usbInterface, endpoint) = runCatching { bulkOut(device) }.getOrNull()
            ?: return@withContext failed("Interface transfer data printer USB tidak ditemukan.")

        val connection = try {
            usbManager.openDevice(device)
        } catch (error: SecurityException) {
            return@withContext failed("Izinkan aplikasi memakai printer USB, lalu coba lagi.", PrinterErrorReason.PERMISSION)
        } catch (error: Exception) {
            return@withContext failed("Printer USB belum bisa dibuka. Cabut, pasang lagi, lalu coba lagi.")
        } ?: return@withContext failed("Printer USB belum bisa dibuka. Cabut, pasang lagi, lalu coba lagi.")

        if (!runCatching { connection.claimInterface(usbInterface, true) }.getOrDefault(false)) {
            runCatching { connection.close() }
            return@withContext failed("Gagal mengklaim interface printer USB.")
        }
        PrinterOpenResult.Opened(UsbConnection(connection, usbInterface, endpoint))
    }

    private fun bulkOut(device: UsbDevice): Pair<UsbInterface, UsbEndpoint>? {
        for (i in 0 until device.interfaceCount) {
            val usbInterface = device.getInterface(i)
            for (j in 0 until usbInterface.endpointCount) {
                val endpoint = usbInterface.getEndpoint(j)
                if (endpoint.direction == UsbConstants.USB_DIR_OUT && endpoint.type == UsbConstants.USB_ENDPOINT_XFER_BULK) {
                    return usbInterface to endpoint
                }
            }
        }
        return null
    }

    private class UsbConnection(
        private val connection: UsbDeviceConnection,
        private val usbInterface: UsbInterface,
        private val endpoint: UsbEndpoint,
    ) : PrinterConnection {
        override suspend fun write(data: ByteArray): PrinterResult = withContext(Dispatchers.IO) {
            try {
                val complete = sendAll(data.size) { offset, length ->
                    ensureActive()
                    connection.bulkTransfer(endpoint, data, offset, length, TRANSFER_TIMEOUT_MILLIS)
                }
                if (complete) {
                    PrinterResult.Success
                } else {
                    PrinterResult.Error(
                        "Struk belum terkirim ke printer. Periksa kabelnya, lalu coba lagi.",
                        PrinterErrorReason.WRITE_FAILED,
                    )
                }
            } catch (error: SecurityException) {
                PrinterResult.Error("Izinkan aplikasi memakai printer USB, lalu coba lagi.", PrinterErrorReason.PERMISSION)
            } catch (error: IllegalArgumentException) {
                PrinterResult.Error("Belum berhasil mencetak. Periksa printer, lalu coba lagi.", PrinterErrorReason.WRITE_FAILED)
            }
        }

        override suspend fun close() {
            withContext(Dispatchers.IO) {
                runCatching { connection.releaseInterface(usbInterface) }
                runCatching { connection.close() }
            }
        }
    }

    /**
     * Mengirim per potongan sampai habis. Printer boleh menerima sebagian; sisanya dikirim lagi, dan kiriman yang
     * berhenti di tengah dilaporkan gagal.
     */
    internal inline fun sendAll(size: Int, transfer: (offset: Int, length: Int) -> Int): Boolean {
        var offset = 0
        while (offset < size) {
            val sent = transfer(offset, minOf(size - offset, CHUNK_BYTES))
            if (sent <= 0) return false
            offset += sent
        }
        return true
    }

    private fun failed(message: String, reason: PrinterErrorReason = PrinterErrorReason.CONNECT_FAILED) =
        PrinterOpenResult.Failed(PrinterResult.Error(message, reason))

    internal const val CHUNK_BYTES = 16_384
    private const val TRANSFER_TIMEOUT_MILLIS = 5_000
}
