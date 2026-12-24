package id.dagara.app.data.printer.label

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.printer.PrinterConnection
import id.dagara.app.data.printer.PrinterErrorReason
import id.dagara.app.data.printer.PrinterOpenResult
import id.dagara.app.data.printer.PrinterResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Printer palsu yang mencatat SKU tiap label dan bisa gagal pada label tertentu. */
internal class FakeLabelPrinter : LabelPrinter {
    val printed = mutableListOf<String>()
    val imageModes = mutableListOf<Boolean>()
    var failAtLabel: Int? = null
    var openError: PrinterErrorReason? = null
    var gate: CompletableDeferred<Unit>? = null
    var encodes = 0
    var opens = 0
    var closes = 0
    var profile = LabelPrinterProfile("58mm", cutsPaper = true, isSystemOnly = false)

    override suspend fun profile() = profile

    override suspend fun open(): PrinterOpenResult {
        opens++
        openError?.let { return PrinterOpenResult.Failed(PrinterResult.Error("gagal", it)) }
        return PrinterOpenResult.Opened(object : PrinterConnection {
            override suspend fun write(data: ByteArray): PrinterResult {
                gate?.await()
                if (printed.size + 1 == failAtLabel) return PrinterResult.Error("putus", PrinterErrorReason.WRITE_FAILED)
                printed += String(data)
                return PrinterResult.Success
            }

            override suspend fun close() {
                closes++
            }
        })
    }

    override fun encoder(profile: LabelPrinterProfile, asImage: Boolean) = object : LabelEncoder {
        init {
            imageModes += asImage
        }

        override fun encode(content: LabelContent): ByteArray = content.sku.toByteArray().also { encodes++ }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class LabelPrintJobTest {
    private val preferences = ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("test", Context.MODE_PRIVATE)
    private var now = 1_000_000_000_000L
    private val store = PreferencesLabelQueueStore(preferences) { now }
    private val printer = FakeLabelPrinter()
    private val owner = LabelOwner("usaha-1", "pemilik-1")

    private fun queue(vararg copies: Int, sent: Int = 0) = LabelQueue(
        id = "q",
        createdAtMillis = now,
        storeName = "Toko",
        asImage = true,
        items = copies.mapIndexed { index, count -> LabelQueueItem("p$index", "Produk $index", "S$index", "sak", 1_000, copies = count) },
        sent = sent,
    )

    private fun expected(queue: LabelQueue) = queue.items.flatMap { item -> List(item.copies) { item.sku } }

    private fun TestScope.job() = LabelPrintJob(printer, store, backgroundScope)

    @Test
    fun `every label is sent once and equal labels are encoded once`() = runTest {
        val job = job()
        val queue = queue(3, 1, 99)
        assertTrue(job.start(owner, queue))
        runCurrent()
        assertEquals(expected(queue), printer.printed)
        assertEquals(3, printer.encodes)
        assertEquals(LabelJobStatus.FINISHED, job.state.value?.status)
        assertEquals(103, job.state.value?.queue?.sent)
        assertEquals(1, printer.closes)
        assertNull(store.load(owner))
    }

    @Test
    fun `failure at any label continues without a duplicate or a gap`() = runTest {
        val queue = queue(3, 2, 4)
        for (failing in 1..queue.total) {
            printer.printed.clear()
            printer.failAtLabel = failing
            val job = job()
            job.start(owner, queue)
            runCurrent()
            val stopped = job.state.value!!
            assertEquals(LabelJobStatus.STOPPED, stopped.status)
            assertEquals(PrinterErrorReason.WRITE_FAILED, stopped.error)
            assertEquals(failing - 1, stopped.queue.sent)
            assertEquals(failing - 1, store.load(owner)?.sent)

            printer.failAtLabel = null
            assertTrue(job.start(owner, stopped.queue))
            runCurrent()
            assertEquals(expected(queue), printer.printed)
            assertEquals(LabelJobStatus.FINISHED, job.state.value?.status)
        }
    }

    @Test
    fun `double tap starts a single print`() = runTest {
        val job = job()
        printer.gate = CompletableDeferred()
        assertTrue(job.start(owner, queue(2)))
        assertFalse(job.start(owner, queue(2)))
        runCurrent()
        assertFalse(job.start(owner, queue(2)))
        printer.gate?.complete(Unit)
        runCurrent()
        assertEquals(2, printer.printed.size)
        assertEquals(1, printer.opens)
    }

    @Test
    fun `stop finishes the label being sent and keeps the rest`() = runTest {
        val job = job()
        printer.gate = CompletableDeferred()
        job.start(owner, queue(5))
        runCurrent()
        job.stop()
        assertEquals(true, job.state.value?.isStopping)
        printer.gate?.complete(Unit)
        runCurrent()
        assertEquals(1, printer.printed.size)
        assertEquals(LabelJobStatus.STOPPED, job.state.value?.status)
        assertNull(job.state.value?.error)
        assertEquals(1, job.state.value?.queue?.sent)
    }

    @Test
    fun `printer that cannot be opened keeps the whole queue`() = runTest {
        for (reason in listOf(PrinterErrorReason.PERMISSION, PrinterErrorReason.BLUETOOTH_OFF, PrinterErrorReason.CONNECT_FAILED)) {
            printer.openError = reason
            val job = job()
            job.start(owner, queue(2))
            runCurrent()
            assertEquals(reason, job.state.value?.error)
            assertEquals(0, store.load(owner)?.sent)
        }
    }

    @Test
    fun `unfinished print returns after the app was closed until a day later`() = runTest {
        printer.failAtLabel = 3
        job().apply { start(owner, queue(2, 2)) }
        runCurrent()

        val reopened = job().apply { restore(owner) }
        assertEquals(LabelJobStatus.STOPPED, reopened.state.value?.status)
        assertEquals(2, reopened.state.value?.queue?.sent)
        assertEquals("S1", reopened.state.value?.queue?.positionOf(3)?.item?.sku)

        now += 25L * 60 * 60 * 1000
        assertNull(job().apply { restore(owner) }.state.value)
        assertTrue(preferences.all.isEmpty())
    }

    @Test
    fun `queues are separate per business and user and removed on sign out`() = runTest {
        val others = listOf(LabelOwner("usaha-2", "pemilik-1"), LabelOwner("usaha-1", "pemilik-2"))
        store.printsAsImage = false
        store.save(owner, queue(2, sent = 1))
        for (other in others) assertNull(job().apply { restore(other) }.state.value)
        store.save(others[0], queue(7))
        assertEquals(1, store.load(owner)?.sent)
        assertEquals(7, store.load(others[0])?.total)

        val job = job().apply { restore(owner) }
        job.onSignedOut()
        assertNull(job.state.value)
        assertNull(store.load(owner))
        assertNull(store.load(others[0]))
        assertFalse(store.printsAsImage)
    }

    @Test
    fun `signing out while printing stops and leaves nothing behind`() = runTest {
        val job = job()
        printer.gate = CompletableDeferred()
        job.start(owner, queue(5))
        runCurrent()
        job.onSignedOut()
        printer.gate?.complete(Unit)
        runCurrent()
        assertEquals(1, printer.printed.size)
        assertNull(job.state.value)
        assertTrue(preferences.all.isEmpty())
    }

    @Test
    fun `switching business stops the print and keeps it for that business`() = runTest {
        val job = job()
        printer.gate = CompletableDeferred()
        job.start(owner, queue(5))
        runCurrent()
        job.onOwnerChanged(LabelOwner("usaha-2", "pemilik-1"))
        printer.gate?.complete(Unit)
        runCurrent()
        assertNull(job.state.value)
        assertEquals(1, printer.printed.size)
        assertEquals(1, store.load(owner)?.sent)
    }

    @Test
    fun `text mode keeps the queue and its progress`() = runTest {
        printer.failAtLabel = 3
        val job = job()
        job.start(owner, queue(2, 2))
        runCurrent()
        printer.failAtLabel = null
        job.start(owner, job.state.value!!.queue.copy(asImage = false))
        runCurrent()
        assertEquals(listOf(true, false), printer.imageModes)
        assertEquals(listOf("S0", "S0", "S1", "S1"), printer.printed)
    }

    @Test
    fun `sent copies tell which products already have labels`() {
        assertEquals(listOf(3, 1, 0), queue(3, 2, 4, sent = 4).sentCopies().map { it.second })
        assertNotNull(queue(3).positionOf(3))
        assertNull(queue(3).positionOf(4))
    }
}
