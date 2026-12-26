package id.dagara.app.data.printer

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.database.DevicePreferences
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.database.ReceiptIdentityExtras
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.media.ReceiptMediaKind
import id.dagara.app.data.media.ReceiptMediaLocalCache
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionItem
import id.dagara.app.data.model.DocumentBusinessProfile
import id.dagara.app.data.model.StoreSettings
import id.dagara.app.data.model.TransactionPaymentDetail
import id.dagara.app.data.printer.label.ImageLabelEncoder
import id.dagara.app.data.printer.label.LabelContent
import id.dagara.app.data.printer.label.LabelRenderer
import id.dagara.app.data.printer.label.TextLabelEncoder
import id.dagara.app.domain.pricing.LabelPrice
import id.dagara.app.ui.transaksi.suratjalan.SuratJalanDraft
import id.dagara.app.ui.transaksi.suratjalan.buildSuratJalanData
import id.dagara.app.ui.transaksi.suratjalan.buildSuratJalanThermalBytes
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.math.BigDecimal
import java.nio.file.Files
import java.security.MessageDigest
import java.time.LocalDateTime

/**
 * Isi kertas tidak boleh berubah tanpa sengaja. Byte yang dikirim ke printer dibandingkan dengan salinan di
 * `src/test/resources/cetakan`; baris pertama tiap salinan adalah panjang dan sidik seluruh byte.
 *
 * Bila isi kertas memang diubah, perbarui salinannya dengan `DAGARA_PERBARUI_CETAKAN=1` lalu periksa bedanya.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class PrintedPaperTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val db = Room.inMemoryDatabaseBuilder(context, TbTerminalDatabase::class.java).allowMainThreadQueries().build()
    private val mediaDir: File = Files.createTempDirectory("cetakan").toFile()
    private val settings = LocalAppSettingsDataSource(db.appSettingDao())
    private val media = ReceiptMediaLocalCache(mediaDir)
    private val sent = mutableListOf<ByteArray>()

    private inner class Recorder(private val result: PrinterResult = PrinterResult.Success) : PrinterConnection {
        override suspend fun write(data: ByteArray): PrinterResult = result.also { sent += data }
        override suspend fun close() = Unit
    }

    private var opening: () -> PrinterOpenResult = { PrinterOpenResult.Opened(Recorder()) }
    private val manager = ThermalPrinterManager(settings, media, tenantIdProvider = { "usaha-1" }, driver = { _, _, _ -> opening() })

    @After
    fun tearDown() {
        db.close()
        mediaDir.deleteRecursively()
    }

    private suspend fun usePrinter(paperSize: String, cuts: Boolean = true, drawer: Boolean = false) = settings.setDevicePreferences(
        DevicePreferences(
            paperSize = paperSize,
            printerConnectionType = "BLUETOOTH",
            printerBluetoothAddress = "00:11:22:33:44:55",
            autoCutPaper = cuts,
            openCashDrawer = drawer,
        ),
    )

    private val log = PrintedReceiptLog(context) { "usaha-1" }
    private val ownerPrinter = ReceiptPrinter(context, manager, log, isCashier = { false })
    private val cashierPrinter = ReceiptPrinter(context, manager, log, isCashier = { true })

    /** Dicetak pemilik dari Riwayat, dengan profil toko yang tersimpan di HP. */
    private suspend fun printed(transaction: CashTransactionDetail, printer: ReceiptPrinter = ownerPrinter): ByteArray {
        sent.clear()
        assertEquals(PrinterResult.Success, printer.print(transaction))
        return sent.single()
    }

    private suspend fun printedSlip(data: ByteArray): ByteArray {
        sent.clear()
        assertEquals(PrinterResult.Success, manager.printCustomBytes(context, data))
        return sent.single()
    }

    @Test
    fun `receipts keep their contents on both paper sizes`() = runBlocking<Unit> {
        usePrinter("58mm", cuts = false)
        sameAsBefore("struk-profil-kosong-58mm", printed(RECEIPTS.getValue("tunai")))
        settings.setCachedStoreConfig(STORE)
        for (paperSize in listOf("58mm", "80mm")) {
            usePrinter(paperSize)
            for ((name, transaction) in RECEIPTS) sameAsBefore("struk-$name-$paperSize", printed(transaction))
        }
        usePrinter("58mm", cuts = false)
        sameAsBefore("struk-tanpa-potong-58mm", printed(RECEIPTS.getValue("tunai")))
    }

    @Test
    fun `receipts with logo qris and bank accounts keep their contents`() = runBlocking<Unit> {
        settings.setCachedStoreConfig(STORE)
        settings.setReceiptIdentityExtras(
            ReceiptIdentityExtras(
                outletId = "cabang-1",
                showLogoOnReceipt = true,
                receiptLogoUrl = "/logo",
                qrisUrl = "/qris",
                bankAccountsJson = """[{"id":"r1","bankName":"BCA","accountNumber":"1234567890","accountHolder":"Toko Dagara","sortOrder":1}]""",
            ),
        )
        media.save("usaha-1", "cabang-1", ReceiptMediaKind.LOGO, picture())
        media.save("usaha-1", "cabang-1", ReceiptMediaKind.QRIS, picture())
        for (paperSize in listOf("58mm", "80mm")) {
            usePrinter(paperSize)
            sameAsBefore("struk-bergambar-$paperSize", printed(RECEIPTS.getValue("tunai")))
        }
    }

    @Test
    fun `receipts never carry the drawer pulse, whatever the setting`() = runBlocking<Unit> {
        for (transaction in RECEIPTS.values) {
            usePrinter("58mm", drawer = false)
            val plain = printed(transaction)
            usePrinter("58mm", drawer = true)
            assertArrayEquals(plain, printed(transaction))
            assertFalse(readable(plain).contains("<1B 70"))
        }
    }

    @Test
    fun `only a receipt printed again by a cashier is marked, everything else stays the same`() = runBlocking<Unit> {
        usePrinter("58mm")
        val sale = RECEIPTS.getValue("tunai")
        val first = printed(sale, cashierPrinter)
        assertArrayEquals(first, printed(sale, ownerPrinter))
        val again = readable(printed(sale, cashierPrinter)).substringAfter('\n')
        val mark = "<1B 45 01>Cetak ulang\n<1B 45 00>"
        assertTrue(again.contains("================================\n$mark<1B 61 00>No. Struk"))
        assertEquals(readable(first).substringAfter('\n'), again.replace(mark, ""))

        // Nomor yang diganti server tetap nota yang sama; nota lain tidak ikut ditandai.
        assertTrue(readable(printed(RECEIPTS.getValue("refund-nomor-lama"), cashierPrinter)).contains("Cetak ulang"))
        assertFalse(readable(printed(sale.copy(receiptId = "TRX-14122026-01-002"), cashierPrinter)).contains("Cetak ulang"))
    }

    @Test
    fun `receipt that never reached the printer is not marked, one that may have is`() = runBlocking<Unit> {
        usePrinter("58mm")
        val sale = RECEIPTS.getValue("qris")
        opening = { PrinterOpenResult.Failed(PrinterResult.Error("mati", PrinterErrorReason.CONNECT_FAILED)) }
        assertFalse((cashierPrinter.print(sale) as PrinterResult.Error).mayHavePrinted)
        opening = { PrinterOpenResult.Opened(Recorder(PrinterResult.Error("putus", PrinterErrorReason.WRITE_FAILED))) }
        assertTrue((cashierPrinter.print(sale) as PrinterResult.Error).mayHavePrinted)
        assertFalse("sambungan pertama tidak pernah terbuka", readable(sent.single()).contains("Cetak ulang"))
        opening = { PrinterOpenResult.Opened(Recorder()) }
        assertTrue(readable(printed(sale, cashierPrinter)).contains("Cetak ulang"))
    }

    @Test
    fun `drawer opens with its own pulse, only when the shop uses one`() = runBlocking<Unit> {
        usePrinter("58mm", drawer = false)
        assertNull(manager.openCashDrawer(context))
        settings.setDevicePreferences(DevicePreferences(printerConnectionType = "SYSTEM", openCashDrawer = true))
        assertNull(manager.openCashDrawer(context))
        usePrinter("58mm", drawer = true)
        assertEquals(PrinterResult.Success, manager.openCashDrawer(context))
        assertEquals("<1B 40><1B 70 00 19 FA><1B 70 01 19 FA>", readable(sent.single()).substringAfter('\n'))
        sent.clear()
        assertEquals(PrinterResult.Success, manager.printTestReceipt(context))
        assertFalse(readable(sent.single()).contains("<1B 70"))
    }

    @Test
    fun `labels keep their contents`() = runBlocking<Unit> {
        val renderer = LabelRenderer.create(context)
        for (paperSize in listOf("58mm", "80mm")) {
            usePrinter(paperSize)
            val labels = mapOf(
                "gambar" to ImageLabelEncoder(renderer, paperSize, cutsPaper = true).encode(LABEL),
                "teks" to TextLabelEncoder(paperSize, cutsPaper = true) { LocalDateTime.of(2026, 12, 26, 9, 30) }.encode(LABEL),
            )
            for ((name, bytes) in labels) {
                sent.clear()
                (manager.openConfiguredPrinter(context) as PrinterOpenResult.Opened).connection.run { write(bytes); write(bytes); close() }
                assertEquals(2, sent.size)
                sent.forEach { sameAsBefore("label-$name-$paperSize", it) }
            }
        }
    }

    @Test
    fun `shift slip and delivery note keep their contents`() = runBlocking<Unit> {
        for (paperSize in listOf("58mm", "80mm")) {
            usePrinter(paperSize)
            val slip = printedSlip(CashSessionSummaryFormatter.buildShiftSettlementBytes(SHIFT, "Toko Dagara", paperSize))
            sameAsBefore("slip-shift-$paperSize", withoutPrintTime(slip))
            val delivery = buildSuratJalanData(
                RECEIPTS.getValue("tempo"),
                DocumentBusinessProfile(storeName = "Toko Dagara", branchLabel = "Pusat", address = "Jl. Raya 1", phone = "0812", fleetOptions = listOf("Pick-up toko")),
                SuratJalanDraft(
                    recipientName = "Budi", recipientPhone = "0813", address = "Jl. Melati 5", selectedFleet = "Pick-up toko",
                    driverName = "Udin", vehiclePlate = "D 1 A", deliveryFeeInput = "25000", instructions = "Hubungi dulu",
                ),
            )
            sameAsBefore("surat-jalan-$paperSize", printedSlip(buildSuratJalanThermalBytes(delivery, paperSize)))
        }
    }

    private fun sameAsBefore(name: String, bytes: ByteArray) {
        val actual = readable(bytes)
        val file = File("src/test/resources/cetakan/$name.txt")
        if (System.getenv("DAGARA_PERBARUI_CETAKAN") == "1") file.writeText(actual)
        assertTrue("Salinan $name belum ada", file.exists())
        assertEquals(name, file.readText(), actual)
    }

    /** Jam cetak di slip selalu berubah. */
    private fun withoutPrintTime(bytes: ByteArray): ByteArray = String(bytes, Charsets.ISO_8859_1)
        .replace(Regex("""Dicetak: \d\d/\d\d/\d{4} \d\d:\d\d:\d\d"""), "Dicetak: (jam)")
        .toByteArray(Charsets.ISO_8859_1)

    private fun picture(): ByteArray {
        val bitmap = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        for (i in 4 until 28) {
            bitmap.setPixel(i, 4, Color.BLACK)
            bitmap.setPixel(4, i, Color.BLACK)
        }
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    companion object {
        /** Huruf ditulis apa adanya, perintah printer sebagai `<1B 40>`, gambar cukup ukuran dan sidiknya. */
        fun readable(bytes: ByteArray): String = buildString {
            appendLine("${bytes.size} byte, sidik ${fingerprint(bytes)}")
            val command = mutableListOf<Byte>()
            fun flush() {
                if (command.isNotEmpty()) append(command.joinToString(" ", "<", ">") { "%02X".format(it) })
                command.clear()
            }
            var at = 0
            while (at < bytes.size) {
                val byte = bytes[at]
                if (byte == 0x1D.toByte() && bytes.getOrNull(at + 1) == 0x76.toByte()) {
                    flush()
                    fun number(offset: Int) = (bytes[at + offset].toInt() and 0xFF) + (bytes[at + offset + 1].toInt() and 0xFF) * 256
                    val size = number(4) * number(6)
                    appendLine("[gambar ${number(4) * 8} x ${number(6)}, sidik ${fingerprint(bytes.copyOfRange(at + 8, at + 8 + size))}]")
                    at += 8 + size
                    continue
                }
                when {
                    byte == 0x0A.toByte() -> { flush(); appendLine() }
                    // Angka dan huruf di belakang ESC/GS adalah bagian perintahnya.
                    byte in 0x20..0x7E && command.isEmpty() -> append(byte.toInt().toChar())
                    byte == 0x1B.toByte() || byte == 0x1D.toByte() -> {
                        val length = when (bytes.getOrNull(at + 1)?.toInt()) {
                            0x40 -> 2
                            0x70 -> 5
                            else -> 3
                        }
                        for (i in at until minOf(at + length, bytes.size)) command += bytes[i]
                        flush()
                        at += length
                        continue
                    }
                    else -> { command += byte; flush() }
                }
                at++
            }
            flush()
        }

        private fun fingerprint(bytes: ByteArray) =
            MessageDigest.getInstance("SHA-256").digest(bytes).take(8).joinToString("") { "%02x".format(it) }

        private fun rupiah(amount: Long) = BigDecimal.valueOf(amount)

        private val STORE = StoreSettings(
            storeName = "Toko Dagara", address = "Jl. Raya No. 1", phone = "0812-3456", receiptHeader = "Lengkap dan murah",
            receiptFooter = "Terima kasih", outletId = "cabang-1",
        )

        private fun payment(method: String, amount: Long, reference: String? = null, source: String = "CHECKOUT") =
            TransactionPaymentDetail("b-$method", method, rupiah(amount), reference, source, "2026-12-14T10:00:00Z")

        private val CASH_SALE = CashTransactionDetail(
            id = "tx-1",
            receiptId = "TRX-14122026-01-001",
            sessionId = "ses-1",
            customerId = null,
            customerName = null,
            cashierName = "Rina",
            paymentMethods = listOf("CASH"),
            payments = listOf(payment("CASH", 155_000)),
            type = "SALE",
            status = "COMPLETED",
            total = rupiah(155_000),
            paidAmount = rupiah(155_000),
            amountTendered = rupiah(200_000),
            changeAmount = rupiah(45_000),
            createdAt = "2026-12-14T10:00:00Z",
            items = listOf(
                CashTransactionItem("p1", "Semen Gresik 40kg", "u1", "sak", rupiah(2), rupiah(65_000), rupiah(130_000)),
                CashTransactionItem("p2", "Paku kayu 5cm", "u2", "kg", BigDecimal("1.25"), rupiah(20_000), rupiah(25_000)),
            ),
        )

        val RECEIPTS: Map<String, CashTransactionDetail> = mapOf(
            "tunai" to CASH_SALE,
            "campur" to CASH_SALE.copy(
                paymentMethods = listOf("CASH", "TRANSFER"),
                payments = listOf(payment("CASH", 55_000), payment("TRANSFER", 100_000, "BCA 1234567890 | Ref 998877")),
                amountTendered = rupiah(155_000),
                changeAmount = BigDecimal.ZERO,
            ),
            "qris" to CASH_SALE.copy(
                paymentMethods = listOf("QRIS"), payments = listOf(payment("QRIS", 155_000)),
                amountTendered = BigDecimal.ZERO, changeAmount = BigDecimal.ZERO,
            ),
            "dp" to CASH_SALE.copy(
                customerId = "c1", customerName = "Budi", status = "PARTIAL", paymentMethods = listOf("DP"),
                payments = listOf(payment("CASH", 55_000)), paidAmount = rupiah(55_000), amountTendered = rupiah(55_000), changeAmount = BigDecimal.ZERO,
            ),
            "tempo" to CASH_SALE.copy(
                customerId = "c1", customerName = "Budi", status = "UNPAID", paymentMethods = listOf("TEMPO"), payments = emptyList(),
                paidAmount = BigDecimal.ZERO, amountTendered = BigDecimal.ZERO, changeAmount = BigDecimal.ZERO,
            ),
            "dibatalkan" to CASH_SALE.copy(
                status = "VOIDED", voidedAt = "2026-12-14T11:00:00Z", voidReason = "Salah barang",
                payments = listOf(payment("CASH", 155_000), payment("CASH", 155_000, source = "VOID_REVERSAL")),
            ),
            "refund-nomor-lama" to CASH_SALE.copy(
                receiptId = "TRX-14122026-01-001-S1", originalReceiptId = "TRX-14122026-01-001", status = "REFUNDED",
                refundNumber = "RFD-1", refundedAmount = rupiah(155_000),
            ),
        )

        private val LABEL = LabelContent("Toko Dagara · Pusat", "Semen Gresik 40kg", "SMN-005", "Sak", LabelPrice(60_000))

        private val SHIFT = CashSession(
            id = "ses-1234567890", userId = "k1", userName = "Rina", openedAt = "2026-12-14T08:00:00Z", closedAt = "2026-12-14T17:00:00Z",
            openingCash = rupiah(200_000), closingCash = rupiah(1_160_000), systemCash = rupiah(1_165_000), difference = rupiah(-5_000),
            totalExpenses = rupiah(25_000), totalReceivableCash = rupiah(40_000), notes = "Uang kecil kurang", status = "CLOSED",
            totalCashSales = rupiah(1_000_000), totalCashOutReversal = rupiah(50_000),
        )
    }
}
