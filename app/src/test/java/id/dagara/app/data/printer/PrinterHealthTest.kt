package id.dagara.app.data.printer

import id.dagara.app.data.local.database.DevicePreferences
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrinterHealthTest {
    private val printer = DevicePreferences(printerBluetoothAddress = "AA:BB")
    private val health = PrinterHealth()

    private class Printer(private val result: PrinterResult) : PrinterConnection {
        override suspend fun write(data: ByteArray): PrinterResult = result
        override suspend fun close() = Unit
    }

    private suspend fun print(result: PrinterResult) =
        health.watch(PrinterOpenResult.Opened(Printer(result)), printer).sendOnce(byteArrayOf(1))

    private fun refuse(reason: PrinterErrorReason) =
        health.watch(PrinterOpenResult.Failed(PrinterResult.Error("gagal", reason)), printer)

    @Test
    fun `failure is remembered until the printer works again`() = runTest {
        refuse(PrinterErrorReason.BLUETOOTH_OFF)
        assertEquals(PrinterErrorReason.BLUETOOTH_OFF, health.problem.value?.reason)
        print(PrinterResult.Success)
        assertNull(health.problem.value)
        print(PrinterResult.Error("putus", PrinterErrorReason.WRITE_FAILED))
        assertEquals(PrinterErrorReason.WRITE_FAILED, health.problem.value?.reason)
    }

    @Test
    fun `problem belongs to the printer that failed`() {
        refuse(PrinterErrorReason.CONNECT_FAILED)
        val problem = health.problem.value!!
        assertTrue(problem.isAbout(printer.copy(paperSize = "80mm")))
        assertFalse(problem.isAbout(printer.copy(printerBluetoothAddress = "CC:DD")))
        assertFalse(problem.isAbout(printer.copy(printerConnectionType = "USB")))
    }

    @Test
    fun `android printer is not a broken printer`() {
        refuse(PrinterErrorReason.SYSTEM_ONLY)
        assertNull(health.problem.value)
    }
}
