package id.dagara.app.data.printer

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID

object BluetoothPrinterDriver {
    private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    fun hasBluetoothPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.BLUETOOTH
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    /** `null` = HP ini tidak punya Bluetooth atau keadaannya tidak bisa dibaca. */
    fun isBluetoothOn(context: Context): Boolean? =
        getBluetoothAdapter(context)?.let { adapter -> runCatching { adapter.isEnabled }.getOrNull() }

    private fun getBluetoothAdapter(context: Context): BluetoothAdapter? = runCatching {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        @Suppress("DEPRECATION")
        manager?.adapter ?: BluetoothAdapter.getDefaultAdapter()
    }.getOrNull()

    @SuppressLint("MissingPermission")
    fun getPairedDevices(context: Context): List<PrinterDeviceItem> {
        if (!hasBluetoothPermission(context)) return emptyList()
        val adapter = getBluetoothAdapter(context) ?: return emptyList()
        val enabled = runCatching { adapter.isEnabled }.getOrDefault(false)
        if (!enabled) return emptyList()

        return runCatching {
            adapter.bondedDevices.orEmpty().mapNotNull { device ->
                val address = runCatching { device.address }.getOrNull()?.takeIf(String::isNotBlank)
                    ?: return@mapNotNull null
                val name = runCatching { device.name }.getOrNull()?.takeIf(String::isNotBlank) ?: address
                PrinterDeviceItem(
                    name = name,
                    address = address,
                    type = PrinterConnectionType.BLUETOOTH
                )
            }.sortedBy { it.name }
        }.getOrDefault(emptyList())
    }

    suspend fun print(context: Context, macAddress: String, data: ByteArray): PrinterResult =
        open(context, macAddress).sendOnce(data)

    @SuppressLint("MissingPermission")
    suspend fun open(context: Context, macAddress: String): PrinterOpenResult = withContext(Dispatchers.IO) {
        if (macAddress.isBlank()) {
            return@withContext failed("Alamat printer Bluetooth belum dipilih.", PrinterErrorReason.NOT_CONFIGURED)
        }
        if (!hasBluetoothPermission(context)) {
            return@withContext failed("Izin Bluetooth belum diberikan pada aplikasi.", PrinterErrorReason.PERMISSION)
        }
        val adapter = getBluetoothAdapter(context)
            ?: return@withContext failed("Perangkat ini tidak memiliki adaptor Bluetooth.", PrinterErrorReason.OTHER)
        if (!runCatching { adapter.isEnabled }.getOrDefault(false)) {
            return@withContext failed("Bluetooth pada perangkat belum diaktifkan.", PrinterErrorReason.BLUETOOTH_OFF)
        }

        var socket: BluetoothSocket? = null
        try {
            socket = adapter.getRemoteDevice(macAddress).createRfcommSocketToServiceRecord(SPP_UUID)
            socket.closedOnCancel { connect() }
            PrinterOpenResult.Opened(BluetoothConnection(socket, macAddress))
        } catch (error: Exception) {
            runCatching { socket?.close() }
            if (error is CancellationException) throw error
            PrinterOpenResult.Failed(errorOf(error, macAddress, PrinterErrorReason.CONNECT_FAILED))
        }
    }

    private class BluetoothConnection(private val socket: BluetoothSocket, private val macAddress: String) : PrinterConnection {
        override suspend fun write(data: ByteArray): PrinterResult = withContext(Dispatchers.IO) {
            try {
                socket.closedOnCancel {
                    outputStream.write(data)
                    outputStream.flush()
                }
                PrinterResult.Success
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                errorOf(error, macAddress, PrinterErrorReason.WRITE_FAILED)
            }
        }

        override suspend fun close() {
            // Jeda singkat supaya byte terakhir sampai ke printer sebelum sambungan ditutup.
            delay(150)
            withContext(Dispatchers.IO) { runCatching { socket.close() } }
        }
    }

    /** `connect` dan `write` menahan benang tanpa batas waktu; satu-satunya cara menghentikannya adalah menutup soket. */
    private suspend fun BluetoothSocket.closedOnCancel(command: BluetoothSocket.() -> Unit) =
        suspendCancellableCoroutine { waiting ->
            waiting.invokeOnCancellation { runCatching { close() } }
            waiting.resumeWith(runCatching { command() })
        }

    private fun failed(message: String, reason: PrinterErrorReason) = PrinterOpenResult.Failed(PrinterResult.Error(message, reason))

    private fun errorOf(error: Exception, macAddress: String, reason: PrinterErrorReason): PrinterResult.Error = when (error) {
        is SecurityException ->
            PrinterResult.Error("Izin akses Bluetooth ditolak sistem: ${error.localizedMessage}", PrinterErrorReason.PERMISSION)
        is IOException -> PrinterResult.Error(
            "Gagal terhubung ke printer Bluetooth ($macAddress). Pastikan printer menyala dan dalam jangkauan.",
            reason,
        )
        else -> PrinterResult.Error("Kesalahan saat mencetak ke Bluetooth: ${error.localizedMessage ?: "Unknown error"}", reason)
    }
}
