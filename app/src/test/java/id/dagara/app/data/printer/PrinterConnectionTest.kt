package id.dagara.app.data.printer

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrinterConnectionTest {
    private class FakeConnection(var fails: Boolean = false) : PrinterConnection {
        val writes = mutableListOf<ByteArray>()
        var isClosed = false

        override suspend fun write(data: ByteArray): PrinterResult {
            if (fails) return PrinterResult.Error("putus", PrinterErrorReason.WRITE_FAILED)
            writes += data
            return PrinterResult.Success
        }

        override suspend fun close() {
            isClosed = true
        }
    }

    @Test
    fun `partial usb transfers continue until everything is sent`() {
        val received = mutableListOf<IntRange>()
        val complete = UsbPrinterDriver.sendAll(40_000) { offset, length ->
            minOf(length, 10_000).also { received += offset until offset + it }
        }
        assertTrue(complete)
        assertEquals((0 until 40_000).toList(), received.flatten())
    }

    @Test
    fun `usb transfer that stops halfway is a failure`() {
        assertFalse(UsbPrinterDriver.sendAll(40_000) { offset, length -> if (offset == 0) length else -1 })
        assertFalse(UsbPrinterDriver.sendAll(10) { _, _ -> 0 })
        assertTrue(UsbPrinterDriver.sendAll(0) { _, _ -> error("tidak ada yang dikirim") })
    }

    @Test
    fun `connection is closed after success and failure`() = runTest {
        for (fails in listOf(false, true)) {
            val connection = FakeConnection(fails)
            val result = PrinterOpenResult.Opened(connection).sendOnce(byteArrayOf(1))
            assertEquals(!fails, result is PrinterResult.Success)
            assertTrue(connection.isClosed)
        }
    }

    @Test
    fun `next print after an interrupted label starts by filling the unfinished picture once`() = runTest {
        val receipt = byteArrayOf(0x1B, 0x40, 0x41)
        val before = FakeConnection()
        PrinterRecovery.guard(PrinterOpenResult.Opened(before)).sendOnce(receipt)
        assertArrayEquals(receipt, before.writes.single())

        PrinterRecovery.markInterrupted()
        val failing = FakeConnection(fails = true)
        PrinterRecovery.guard(PrinterOpenResult.Opened(failing)).sendOnce(receipt)
        val next = FakeConnection()
        PrinterRecovery.guard(PrinterOpenResult.Opened(next)).sendOnce(receipt)
        assertArrayEquals(ByteArray(PrinterRecovery.MAX_PENDING_BYTES) + receipt, next.writes.single())

        val after = FakeConnection()
        PrinterRecovery.guard(PrinterOpenResult.Opened(after)).sendOnce(receipt)
        assertArrayEquals(receipt, after.writes.single())
    }
}
