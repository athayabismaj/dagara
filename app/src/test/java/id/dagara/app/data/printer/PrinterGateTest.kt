package id.dagara.app.data.printer

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PrinterGateTest {
    /** Mencatat urutan perintah yang benar-benar sampai ke printer. */
    private val log = mutableListOf<String>()

    private inner class Printer(
        val name: String,
        val writeMillis: Long = 100,
        val write: suspend (ByteArray) -> PrinterResult = { PrinterResult.Success },
    ) : PrinterConnection {
        override suspend fun write(data: ByteArray): PrinterResult {
            log += "$name mulai"
            delay(writeMillis)
            return write.invoke(data).also { log += "$name selesai" }
        }

        override suspend fun close() {
            log += "$name tutup"
        }
    }

    private fun TestScope.gate() = PrinterGate(CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler)))

    @After
    fun tearDown() = runTest {
        // Tanda "gambar terputus" berlaku untuk seluruh aplikasi; dibersihkan supaya tidak terbawa ke test lain.
        PrinterRecovery.guard(PrinterOpenResult.Opened(Printer("bersih"))).sendOnce(ByteArray(0))
    }

    @Test
    fun `receipt label and slip wait for their turn`() = runTest {
        val gate = gate()
        val label = async {
            val connection = (gate.open { PrinterOpenResult.Opened(Printer("label")) } as PrinterOpenResult.Opened).connection
            repeat(2) { connection.write(byteArrayOf(1)); delay(50) }
            connection.close()
        }
        runCurrent()
        val receipt = async { gate.open { PrinterOpenResult.Opened(Printer("struk")) }.sendOnce(byteArrayOf(2)) }
        val slip = async { gate.open { PrinterOpenResult.Opened(Printer("slip")) }.sendOnce(byteArrayOf(3)) }
        label.await()
        assertEquals(PrinterResult.Success, receipt.await())
        assertEquals(PrinterResult.Success, slip.await())
        assertEquals(
            listOf(
                "label mulai", "label selesai", "label mulai", "label selesai", "label tutup",
                "struk mulai", "struk selesai", "struk tutup",
                "slip mulai", "slip selesai", "slip tutup",
            ),
            log,
        )
    }

    @Test
    fun `printer that never connects is given up and the next print goes on`() = runTest {
        val gate = gate()
        val stuck = gate.open { awaitCancellation() } as PrinterOpenResult.Failed
        assertEquals(PrinterErrorReason.CONNECT_FAILED, stuck.error.reason)
        assertFalse(stuck.error.mayHavePrinted)
        assertEquals(15_000, currentTime)
        assertEquals(PrinterResult.Success, gate.open { PrinterOpenResult.Opened(Printer("struk")) }.sendOnce(byteArrayOf(1)))
    }

    @Test
    fun `connection that opens too late is closed without printing`() = runTest {
        val gate = gate()
        val opened = gate.open {
            // Seperti `connect` sungguhan: pembatalan tidak langsung menghentikannya.
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { delay(20_000) }
            PrinterOpenResult.Opened(Printer("telat"))
        }
        assertTrue(opened is PrinterOpenResult.Failed)
        advanceTimeBy(10_000)
        assertFalse(log.contains("telat mulai"))
    }

    @Test
    fun `printer that stops answering may have printed and frees its turn`() = runTest {
        val gate = gate()
        val result = gate.open { PrinterOpenResult.Opened(Printer("macet", writeMillis = Long.MAX_VALUE)) }.sendOnce(ByteArray(3_000))
        assertEquals(PrinterErrorReason.WRITE_FAILED, (result as PrinterResult.Error).reason)
        assertTrue(result.mayHavePrinted)
        assertEquals(22_000, currentTime)
        assertEquals(PrinterResult.Success, gate.open { PrinterOpenResult.Opened(Printer("struk")) }.sendOnce(byteArrayOf(1)))
    }

    @Test
    fun `errors thrown by the printer are results, never crashes`() = runTest {
        val gate = gate()
        val opening = gate.open { error("rusak") } as PrinterOpenResult.Failed
        assertFalse(opening.error.mayHavePrinted)
        val writing = gate.open { PrinterOpenResult.Opened(Printer("rusak") { error("rusak") }) }.sendOnce(byteArrayOf(1))
        assertTrue((writing as PrinterResult.Error).mayHavePrinted)
        assertEquals(PrinterResult.Success, gate.open { PrinterOpenResult.Opened(Printer("struk")) }.sendOnce(byteArrayOf(1)))
    }

    @Test
    fun `leaving the screen does not cut a print that has started`() = runTest {
        val gate = gate()
        val print = launch { gate.open { PrinterOpenResult.Opened(Printer("struk", writeMillis = 1_000)) }.sendOnce(byteArrayOf(1)) }
        advanceTimeBy(500)
        print.cancelAndJoin()
        assertEquals(listOf("struk mulai", "struk selesai", "struk tutup"), log)
    }

    @Test
    fun `leaving while waiting does not keep the turn`() = runTest {
        val gate = gate()
        val first = launch { gate.open { PrinterOpenResult.Opened(Printer("satu")) }.sendOnce(byteArrayOf(1)) }
        runCurrent()
        val second = launch { gate.open { PrinterOpenResult.Opened(Printer("dua")) }.sendOnce(byteArrayOf(1)) }
        runCurrent()
        second.cancelAndJoin()
        first.join()
        gate.open { PrinterOpenResult.Opened(Printer("tiga")) }.sendOnce(byteArrayOf(1))
        assertEquals(listOf("satu mulai", "satu selesai", "satu tutup", "tiga mulai", "tiga selesai", "tiga tutup"), log)
    }

    @Test
    fun `interrupted picture is filled before the next print, interrupted text needs nothing`() = runTest {
        val gate = gate()
        val received = mutableListOf<ByteArray>()
        suspend fun print(data: ByteArray, fails: Boolean) = gate.open {
            PrinterRecovery.guard(
                PrinterOpenResult.Opened(
                    Printer("struk") {
                        received += it
                        if (fails) PrinterResult.Error("putus", PrinterErrorReason.WRITE_FAILED) else PrinterResult.Success
                    },
                ),
            )
        }.sendOnce(data)
        val text = "Struk".toByteArray()
        print(text, fails = true)
        print(text, fails = false)
        assertArrayEquals(text, received.last())

        // Gambar 16 x 1.000 titik = 2.000 byte + 8 byte kepala perintah.
        val picture = byteArrayOf(0x1D, 0x76, 0x30, 0, 2, 0, 0xE8.toByte(), 3) + ByteArray(2_000) { 1 }
        print(text + picture + text, fails = true)
        print(text, fails = false)
        assertArrayEquals(ByteArray(2_008) + text, received.last())
        print(text, fails = false)
        assertArrayEquals(text, received.last())
    }
}
