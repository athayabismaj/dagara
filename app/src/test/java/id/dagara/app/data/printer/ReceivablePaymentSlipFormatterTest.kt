package id.dagara.app.data.printer

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.database.DevicePreferences
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.model.CustomerDebt
import id.dagara.app.data.model.ReceivablePaymentProof
import id.dagara.app.ui.piutang.bukti.sampleCustomerDebt
import id.dagara.app.ui.piutang.bukti.samplePaymentProof
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private val PRINTER_COMMANDS = Regex("\u001B@|\u001B[aEJd].|\u001DV.", RegexOption.DOT_MATCHES_ALL)
private val WIB = ZoneId.of("Asia/Jakarta")

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ReceivablePaymentSlipFormatterTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val db = Room.inMemoryDatabaseBuilder(context, TbTerminalDatabase::class.java).allowMainThreadQueries().build()
    private val settings = LocalAppSettingsDataSource(db.appSettingDao())
    private val papers = mutableListOf<String>()

    @After fun tearDown() {
        db.close()
        context.getSharedPreferences("printed_receipts", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun slip(proof: ReceivablePaymentProof = samplePaymentProof(), debt: CustomerDebt = sampleCustomerDebt(), paper: String = "58mm", zone: ZoneId = WIB, isReprint: Boolean = false) =
        String(ReceivablePaymentSlipFormatter.slipBytes(proof, debt, paper, zone, isReprint, Instant.parse("2026-12-27T08:00:00Z")), Charsets.ISO_8859_1)

    private fun whatsApp(proof: ReceivablePaymentProof = samplePaymentProof(), debt: CustomerDebt = sampleCustomerDebt()) =
        ReceivablePaymentSlipFormatter.whatsAppText(proof, debt, WIB)

    private fun String.flat() = replace(PRINTER_COMMANDS, "").replace(Regex("[*:]"), "").replace(Regex("\\s+"), " ")

    @Test fun `kertas 58 mm, 80 mm, dan WhatsApp berisi data dan angka yang sama`() = listOf(slip(), slip(paper = "80mm"), whatsApp()).forEach { text ->
        listOf(
            "Toko Dagara", "Bukti bayar piutang", "Nomor RCP-27122026-01-001", "Waktu 27 Des 2026, 14.30", "Pelanggan Pak Budi", "Diterima oleh Sari", "Cara bayar Tunai",
            "TRX-12112026-02-002 Rp 100.000 Sisa nota Lunas", "TRX-14112026-01-001 Rp 100.000 Sisa nota Rp 50.000",
            "Total dibayar Rp 200.000", "Sisa piutang saat ini Rp 125.000", "Tempo terdekat 30 Des 2026", "Terima kasih",
        ).forEach { assertTrue("$it\n$text", it in text.flat()) }
    }

    @Test fun `tidak ada baris yang melebihi lebar kertas`() {
        val long = samplePaymentProof().let { it.copy(payment = it.payment.copy(customerName = "PT Sumber Makmur Jaya Abadi Bangunan Sentosa", notes = "titipan dari proyek gudang belakang pasar", reference = "BCA-0011223344556677889900112233445566")) }
        listOf("58mm" to 32, "80mm" to 48).forEach { (paper, width) ->
            // Perintah printer dibuang supaya yang dihitung hanya hurufnya.
            slip(long, paper = paper).replace(PRINTER_COMMANDS, "").lines()
                .forEach { assertTrue("$paper [$it]", it.trimEnd('\u0000').length <= width) }
        }
    }

    @Test fun `waktu mengikuti zona usaha dan tempo tidak bergeser`() {
        val wit = slip(zone = ZoneId.of("Asia/Jayapura")).flat()
        assertTrue(wit, "Waktu 27 Des 2026, 16.30" in wit)
        assertTrue(wit, "Tempo terdekat 30 Des 2026" in wit)
    }

    @Test fun `cetak ulang dan pembayaran yang dibatalkan ditandai`() {
        assertFalse(REPRINT_MARK in slip())
        assertTrue(REPRINT_MARK in slip(isReprint = true))
        val reversed = samplePaymentProof().let { it.copy(payment = it.payment.copy(isReversed = true, reversalReason = "salah nominal")) }
        listOf(slip(reversed), whatsApp(reversed)).forEach {
            assertTrue("DIBATALKAN" in it)
            assertTrue("Alasan salah nominal" in it.flat())
            assertFalse("Sisa saat dibayar sudah tidak berlaku", "Sisa nota" in it)
        }
    }

    @Test fun `piutang yang sudah lunas tidak menyebut tempo`() {
        val text = slip(debt = CustomerDebt(BigDecimal.ZERO, null)).flat()
        assertTrue("Sisa piutang saat ini Rp 0" in text)
        assertFalse("Tempo" in text)
    }

    private fun printer(open: suspend () -> PrinterOpenResult = { PrinterOpenResult.Opened(Paper()) }) = PaymentProofPrinter(
        context,
        ThermalPrinterManager(settings, driver = { _, _, _ -> open() }),
        PrintedReceiptLog(context) { "usaha-1" },
        zone = { WIB },
    )

    private inner class Paper : PrinterConnection {
        override suspend fun write(data: ByteArray): PrinterResult = PrinterResult.Success.also { papers += String(data, Charsets.ISO_8859_1) }
        override suspend fun close() = Unit
    }

    @Test fun `cetakan kedua ditandai, juga setelah aplikasi dibuka ulang, dan laci tidak dibuka`() = runBlocking<Unit> {
        settings.setDevicePreferences(DevicePreferences(openCashDrawer = true, printerConnectionType = "BLUETOOTH", printerBluetoothAddress = "00:11"))
        val failed = printer { PrinterOpenResult.Failed(PrinterResult.Error("", PrinterErrorReason.CONNECT_FAILED)) }
        failed.print(samplePaymentProof(), sampleCustomerDebt())
        repeat(2) { assertEquals(PrinterResult.Success, printer().print(samplePaymentProof(), sampleCustomerDebt())) }
        assertEquals("Yang tidak pernah sampai ke printer tidak dihitung", listOf(false, true), papers.map { REPRINT_MARK in it })
        assertFalse("Laci", papers.any { "\u001Bp" in it })
    }
}
