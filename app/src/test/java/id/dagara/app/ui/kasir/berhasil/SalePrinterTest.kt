package id.dagara.app.ui.kasir.berhasil

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.database.DevicePreferences
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.entity.AppSettingEntity
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.printer.PrintedReceiptLog
import id.dagara.app.data.printer.PrinterConnection
import id.dagara.app.data.printer.PrinterErrorReason
import id.dagara.app.data.printer.PrinterLimits
import id.dagara.app.data.printer.PrinterOpenResult
import id.dagara.app.data.printer.PrinterResult
import id.dagara.app.data.printer.ReceiptPrinter
import id.dagara.app.data.printer.ThermalPrinterManager
import id.dagara.app.ui.checkout.CompletedPayment
import id.dagara.app.ui.checkout.CompletedSale
import java.io.IOException
import java.util.Collections
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** Laci dan struk setelah pembayaran, dengan setelan dan ingatan cetak sungguhan; hanya printernya tiruan. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SalePrinterTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val db = Room.inMemoryDatabaseBuilder(context, TbTerminalDatabase::class.java).allowMainThreadQueries().build()
    private val settings = LocalAppSettingsDataSource(db.appSettingDao())
    private val scopes = mutableListOf<CoroutineScope>()

    /** Yang sampai ke printer, menurut urutannya. */
    private val log: MutableList<String> = Collections.synchronizedList(mutableListOf())
    private var open: suspend () -> PrinterOpenResult = { PrinterOpenResult.Opened(Connection()) }
    private var receipt: suspend () -> CashTransactionDetail? = { sampleReceiptDetail() }

    private inner class Connection(private val write: suspend (String) -> PrinterResult = { PrinterResult.Success }) : PrinterConnection {
        override suspend fun write(data: ByteArray): PrinterResult {
            val text = String(data, Charsets.ISO_8859_1)
            val name = when {
                text.contains("\u001Bp") -> "laci"
                text.contains("Cetak ulang") -> "struk ulang"
                text.contains("No. Struk") -> "struk"
                else -> text
            }
            log += name
            return write(name)
        }

        override suspend fun close() {
            log += "tutup"
        }
    }

    private lateinit var manager: ThermalPrinterManager

    /** Pencetak baru di atas ingatan yang sama = aplikasi dibuka lagi. */
    private fun openApp(): SalePrinter {
        scopes.forEach { it.cancel() }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also(scopes::add)
        val printed = PrintedReceiptLog(context) { "usaha-1" }
        val limits = PrinterLimits(open = 300.milliseconds, write = 300.milliseconds, close = 300.milliseconds)
        manager = ThermalPrinterManager(settings, driver = { _, _, _ -> open() }, limits = limits)
        val receipts = ReceiptPrinter(context, manager, printed, isCashier = { true })
        return SalePrinter(context, manager, receipts, printed, scope, loadTimeout = 300.milliseconds) { receipt() }
    }

    private suspend fun usePrinter(autoPrint: Boolean = true, drawer: Boolean = true, type: String = "BLUETOOTH") = settings.setDevicePreferences(
        DevicePreferences(autoPrintReceipt = autoPrint, openCashDrawer = drawer, printerConnectionType = type, printerBluetoothAddress = "00:11"),
    )

    /** Hasil setelah semua yang otomatis selesai. */
    private suspend fun SalePrinter.settled(orderId: String = "1"): SalePrint = withTimeout(10.seconds) {
        prints.first { it[orderId]?.status?.isBusy == false }.getValue(orderId)
    }

    private suspend fun waitForLog(vararg expected: String) {
        withTimeoutOrNull(5.seconds) { while (log.size < expected.size) kotlinx.coroutines.delay(5) }
        assertEquals(expected.toList(), log.toList())
    }

    private fun sold(vararg methods: String, orderId: String = "1", type: String = "PAID") =
        soldCash.copy(orderId = orderId, paymentType = type, payments = methods.map { CompletedPayment(it, 100_000) })

    @After fun tearDown() {
        scopes.forEach { it.cancel() }
        db.close()
        context.getSharedPreferences("printed_receipts", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test fun `bawaannya mati, juga di HP yang dulu menyimpan nilai menyala`() = runBlocking<Unit> {
        db.appSettingDao().upsert(AppSettingEntity("device_auto_print_receipt", "true", 1))
        db.appSettingDao().upsert(AppSettingEntity("device_printer_bluetooth_address", "00:11", 1))
        val printer = openApp()
        printer.onSold(sold("CASH"), isActive = true)
        assertEquals(PrintStatus.Idle, printer.settled().status)
        assertTrue(log.isEmpty())
    }

    @Test fun `satu nota tercetak otomatis paling banyak sekali`() = runBlocking<Unit> {
        usePrinter()
        var printer = openApp()
        printer.watch(soldCash)
        repeat(3) { printer.onSold(sold("CASH"), isActive = true) }
        assertEquals(PrintStatus.Printed, printer.settled().status)
        waitForLog("laci", "struk", "tutup")

        // Aplikasi dibuka lagi lalu pesanan yang sama dipastikan sekali lagi.
        printer = openApp()
        printer.onSold(sold("CASH"), isActive = true)
        printer.watch(soldCash)
        assertEquals(PrintStatus.Idle, printer.settled().status)
        withTimeout(5.seconds) { printer.prints.first { it["1"]?.wasSent == true } }
        assertEquals(listOf("laci", "struk", "tutup"), log.toList())
        // Yang ditekan kasir setelahnya diberi tanda.
        printer.print(soldCash, sampleReceiptDetail())
        waitForLog("laci", "struk", "tutup", "struk ulang", "tutup")
    }

    @Test fun `laci terbuka hanya untuk tunai, sekali, dan tidak saat dicetak ulang`() = runBlocking<Unit> {
        val cases = mapOf(
            sold("CASH", orderId = "tunai") to true,
            sold("TRANSFER", orderId = "transfer") to false,
            sold("QRIS", orderId = "qris") to false,
            sold(orderId = "tempo", type = "CREDIT") to false,
            sold("CASH", orderId = "dp-tunai", type = "DOWN_PAYMENT") to true,
            sold("TRANSFER", orderId = "dp-transfer", type = "DOWN_PAYMENT") to false,
            sold("CASH", "QRIS", orderId = "campur") to true,
        )
        for (autoPrint in listOf(false, true)) {
            usePrinter(autoPrint = autoPrint)
            for ((base, opensDrawer) in cases) {
                val sale = base.copy(orderId = "${base.orderId}-$autoPrint")
                val detail = sampleReceiptDetail().copy(receiptId = sale.orderId)
                receipt = { detail }
                log.clear()
                val printer = openApp()
                printer.onSold(sale, isActive = true)
                printer.settled(sale.orderId)
                val first = listOfNotNull("laci".takeIf { opensDrawer }, "struk".takeIf { autoPrint })
                waitForLog(*(if (first.isEmpty()) first else first + "tutup").toTypedArray())
                log.clear()
                printer.print(sale, detail)
                waitForLog(if (autoPrint) "struk ulang" else "struk", "tutup")
            }
        }
    }

    @Test fun `setelan laci mati, laci tidak pernah dibuka`() = runBlocking<Unit> {
        usePrinter(drawer = false)
        openApp().onSold(sold("CASH"), isActive = true)
        waitForLog("struk", "tutup")
    }

    @Test fun `pesanan parkir yang baru dipastikan membuka laci tanpa mencetak`() = runBlocking<Unit> {
        usePrinter()
        openApp().onSold(sold("CASH"), isActive = false)
        waitForLog("laci", "tutup")
    }

    @Test fun `printer yang macet, gagal, atau rusak berakhir gagal dan tidak dicoba lagi sendiri`() = runBlocking<Unit> {
        usePrinter(drawer = false)
        val broken = mapOf<String, Pair<suspend () -> PrinterOpenResult, PrintStatus>>(
            "tidak tersambung" to (suspend { awaitCancellation() } to PrintStatus.Failed(PrinterErrorReason.CONNECT_FAILED)),
            "rusak saat dibuka" to (suspend { throw IOException("rusak") } to PrintStatus.Failed(PrinterErrorReason.CONNECT_FAILED)),
            "belum diatur" to (
                suspend { PrinterOpenResult.Failed(PrinterResult.Error("", PrinterErrorReason.NOT_CONFIGURED)) } to PrintStatus.NotConfigured
                ),
            "diam saat dikirim" to (
                suspend { PrinterOpenResult.Opened(Connection { awaitCancellation() }) } to PrintStatus.Failed(PrinterErrorReason.WRITE_FAILED, true)
                ),
            "rusak saat dikirim" to (
                suspend { PrinterOpenResult.Opened(Connection { error("rusak") }) } to PrintStatus.Failed(PrinterErrorReason.WRITE_FAILED, true)
                ),
        )
        for ((name, case) in broken) {
            var opened = 0
            open = { opened++; case.first() }
            val printer = openApp()
            val sale = sold("CASH", orderId = name)
            printer.onSold(sale, isActive = true)
            val print = printer.settled(name)
            assertEquals(name, case.second, print.status)
            assertEquals(name, (case.second as? PrintStatus.Failed)?.mayHavePrinted == true, print.wasSent)
            assertEquals("$name: hanya dicoba sekali", 1, opened)
            assertNull("lembarnya masih terbuka", withTimeoutOrNull(50) { printer.notices.first() })
        }
    }

    @Test fun `gagal setelah Transaksi baru dikabarkan dengan nota yang benar dan bisa dicetak ulang`() = runBlocking<Unit> {
        usePrinter()
        val gate = CompletableDeferred<Unit>()
        open = { gate.await(); PrinterOpenResult.Failed(PrinterResult.Error("", PrinterErrorReason.BLUETOOTH_OFF)) }
        val printer = openApp()
        printer.onSold(soldCash, isActive = true)
        printer.onLeft(soldCash.orderId)
        gate.complete(Unit)
        val notice = withTimeout(5.seconds) { printer.notices.first() }
        assertEquals(soldCash.receiptNumber, notice.sale.receiptNumber)
        assertEquals("Struk gagal dicetak dan laci tidak terbuka", notice.print.problemText()?.title)
        open = { PrinterOpenResult.Opened(Connection()) }
        printer.printAgain(notice.sale)
        waitForLog("struk", "tutup")
    }

    @Test fun `isi struk yang tidak bisa dimuat tidak menahan printer dan tidak mengirim kertas kosong`() = runBlocking<Unit> {
        usePrinter()
        receipt = { awaitCancellation() }
        val printer = openApp()
        printer.onSold(sold("CASH"), isActive = true)
        assertEquals(PrintStatus.ReceiptMissing, printer.settled().status)
        waitForLog("laci", "tutup")
    }

    @Test fun `sambungan yang putus saat membuka laci tidak dilanjutkan dengan struk`() = runBlocking<Unit> {
        usePrinter()
        open = { PrinterOpenResult.Opened(Connection { PrinterResult.Error("", PrinterErrorReason.WRITE_FAILED) }) }
        val printer = openApp()
        printer.onSold(sold("CASH"), isActive = true)
        val print = printer.settled()
        assertEquals(PrintStatus.Failed(PrinterErrorReason.WRITE_FAILED), print.status)
        assertEquals(PrinterErrorReason.WRITE_FAILED, print.drawerProblem)
        waitForLog("laci", "tutup")
    }

    @Test fun `dua ketukan hanya mencetak sekali`() = runBlocking<Unit> {
        usePrinter(autoPrint = false, drawer = false)
        val printer = openApp()
        repeat(2) { printer.print(soldCash, sampleReceiptDetail()) }
        assertEquals(PrintStatus.Printed, printer.settled().status)
        waitForLog("struk", "tutup")
    }

    @Test fun `struk otomatis menunggu label dan slip yang sedang dicetak`() = runBlocking<Unit> {
        usePrinter()
        val printer = openApp()
        val label = (manager.openConfiguredPrinter(context, isLabel = true) as PrinterOpenResult.Opened).connection
        label.write("label 1".toByteArray())
        printer.onSold(sold("CASH"), isActive = true)
        withTimeout(5.seconds) { printer.prints.first { it["1"]?.isWaitingForLabels == true } }
        label.write("label 2".toByteArray())
        label.close()
        assertFalse(printer.settled().isWaitingForLabels)
        assertEquals(PrinterResult.Success, manager.printCustomBytes(context, "slip".toByteArray()))
        waitForLog("label 1", "label 2", "tutup", "laci", "struk", "tutup", "slip", "tutup")
    }

    @Test fun `struk yang dicetak kasir juga menunggu label, tetapi tidak menyebut label bila yang ditunggu slip`() = runBlocking<Unit> {
        usePrinter(autoPrint = false, drawer = false)
        val printer = openApp()
        val label = (manager.openConfiguredPrinter(context, isLabel = true) as PrinterOpenResult.Opened).connection
        printer.print(soldCash, sampleReceiptDetail())
        withTimeout(5.seconds) { printer.prints.first { it["1"]?.isWaitingForLabels == true } }
        label.close()
        assertEquals(PrintStatus.Printed, printer.settled().status)

        val slip = (manager.openConfiguredPrinter(context) as PrinterOpenResult.Opened).connection
        printer.print(soldCash, sampleReceiptDetail())
        kotlinx.coroutines.delay(100)
        assertEquals(PrintStatus.Printing to false, printer.prints.value.getValue("1").let { it.status to it.isWaitingForLabels })
        slip.close()
        printer.settled()
    }

    @Test fun `printer bawaan Android tidak pernah otomatis dan dibuka lewat jendelanya`() = runBlocking<Unit> {
        usePrinter(type = "SYSTEM")
        val printer = openApp()
        printer.onSold(sold("CASH"), isActive = true)
        assertEquals(SalePrint(isSold = true), printer.settled())
        printer.print(soldCash, sampleReceiptDetail())
        val print = withTimeout(5.seconds) { printer.prints.first { it["1"]?.androidPrint != null }.getValue("1") }
        assertFalse(print.androidPrint!!.isReprint)
        printer.onAndroidPrintOpened("1")
        assertNull(printer.prints.value["1"]?.androidPrint)
        assertTrue(log.isEmpty())
    }

    @Test fun `akun yang keluar tidak meninggalkan kabar cetak untuk akun berikutnya`() = runBlocking<Unit> {
        usePrinter()
        val gate = CompletableDeferred<Unit>()
        open = { gate.await(); PrinterOpenResult.Failed(PrinterResult.Error("", PrinterErrorReason.CONNECT_FAILED)) }
        val printer = openApp()
        printer.onSold(soldCash, isActive = true)
        printer.onLeft(soldCash.orderId)
        printer.onSignedOut()
        gate.complete(Unit)
        assertNull(withTimeoutOrNull(200) { printer.notices.first() })
        assertNotNull(printer.prints.value)
        assertTrue(printer.prints.value.isEmpty())
    }
}
