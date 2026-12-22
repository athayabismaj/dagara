package id.dagara.app.ui.transaksi.faktur

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionItem
import id.dagara.app.data.model.DocumentBusinessProfile
import id.dagara.app.data.remote.dto.ReceiptBankAccountDto
import id.dagara.app.ui.transaksi.detail.UNKNOWN_BALANCE_CONNECT_INTERNET_LABEL
import id.dagara.app.ui.transaksi.detail.formatReceiptTimestamp
import java.io.ByteArrayOutputStream
import java.io.File
import java.math.BigDecimal
import java.nio.charset.StandardCharsets
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class InvoiceA5PdfTest {

    private lateinit var context: Context
    private lateinit var fonts: InvoiceA5Fonts

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        fonts = InvoiceA5Fonts.loadFrom(context)
    }

    @Test
    fun generatedPdf_1_12_40_and_100_items_allPresentExactlyOnce_noOverflow_totalAndSignatureSamePage() {
        val counts = listOf(1, 12, 40, 100)
        for (count in counts) {
            val items = (1..count).map { i ->
                CashTransactionItem(
                    productId = "p-$i",
                    productName = "Material Bangunan Seri #${i.toString().padStart(3, '0')}",
                    unitId = "u-1",
                    unitName = "zak",
                    quantity = BigDecimal("2"),
                    priceAtTransaction = BigDecimal("50000"),
                    subtotal = BigDecimal("100000"),
                )
            }
            val gross = BigDecimal(count * 100_000L)
            val tx = makeTx(
                receiptId = "TRX-CNT-$count",
                items = items,
                grossSubtotal = gross,
                total = gross,
                paidAmount = gross,
                amountTendered = gross,
                changeAmount = BigDecimal.ZERO,
            )
            val result = renderAndRecord(tx, fullProfile())

            assertValidPdfBytes(result.pdfBytes, result.plan.pageCount, "count=$count")
            assertNoTextOutOfBounds(result.records, "count=$count")

            // Semua barang 1..count muncul tepat sekali (nomor urut di kolom NO & nama lengkap).
            for (i in 1..count) {
                val numberDraws = result.records.count {
                    it.section == InvoiceA5Section.ITEM_ROW &&
                        it.itemNumber == i &&
                        it.text == i.toString() &&
                        it.left < InvoiceA5PageSpec.MARGIN_X + result.plan.columns.no
                }
                assertEquals("Item #$i (count=$count) harus muncul tepat sekali di kolom NO", 1, numberDraws)

                val expectedName = "Material Bangunan Seri #${i.toString().padStart(3, '0')}"
                val joinedName = result.records
                    .filter { it.section == InvoiceA5Section.ITEM_ROW && it.itemNumber == i }
                    .joinToString("") { it.text }
                assertTrue("Nama item #$i (count=$count) harus lengkap", joinedName.contains(expectedName))
            }

            // Blok total dan tanda tangan WAJIB berada pada halaman yang sama!
            val totalPages = result.records.filter { it.section == InvoiceA5Section.SUMMARY_TOTAL }.map { it.pageIndex }.toSet()
            val sigPages = result.records.filter { it.section == InvoiceA5Section.SIGNATURE }.map { it.pageIndex }.toSet()
            assertEquals("Total harus di 1 halaman (count=$count)", 1, totalPages.size)
            assertEquals("Tanda tangan harus di 1 halaman (count=$count)", 1, sigPages.size)
            assertEquals("Total dan tanda tangan tidak boleh terpisah halaman (count=$count)", totalPages, sigPages)
        }
    }

    @Test
    fun generatedPdf_100CharProductName_preservedCompletelyWithoutOverflow() {
        val longNameSpaced = "Cat Tembok Eksterior Tahan Cuaca Anti Jamur Premium Super Halus Warna Putih Mutiara Edisi 2026 XXXXX"
        val longNameUnspaced = "A".repeat(100)
        assertEquals(100, longNameSpaced.length)
        assertEquals(100, longNameUnspaced.length)

        val tx = makeTx(
            items = listOf(
                CashTransactionItem("p1", longNameSpaced, "u1", "pail", BigDecimal("1"), BigDecimal("250000"), BigDecimal("250000")),
                CashTransactionItem("p2", longNameUnspaced, "u1", "pcs", BigDecimal("1"), BigDecimal("150000"), BigDecimal("150000")),
            ),
            grossSubtotal = BigDecimal("400000"),
            total = BigDecimal("400000"),
            paidAmount = BigDecimal("400000"),
            amountTendered = BigDecimal("400000"),
        )
        val result = renderAndRecord(tx, fullProfile())
        assertValidPdfBytes(result.pdfBytes, result.plan.pageCount, "long-name")
        assertNoTextOutOfBounds(result.records, "long-name")

        val item1Text = result.records
            .filter { it.section == InvoiceA5Section.ITEM_ROW && it.itemNumber == 1 }
            .joinToString(" ") { it.text }
            .replace(Regex("\\s+"), " ")
        assertTrue("Nama 100 huruf berspasi tidak boleh terpotong", item1Text.contains(longNameSpaced))

        val item2Text = result.records
            .filter { it.section == InvoiceA5Section.ITEM_ROW && it.itemNumber == 2 }
            .joinToString("") { it.text }
        assertTrue("Nama 100 huruf tanpa spasi tidak boleh terpotong", item2Text.contains(longNameUnspaced))
    }

    @Test
    fun generatedPdf_billionAmounts_fitWithoutOverflowAndCorrectTerbilang() {
        val tx = makeTx(
            items = listOf(
                CashTransactionItem("p1", "Besi Beton Ulir 16mm", "u1", "ton", BigDecimal("3"), BigDecimal("1234567890"), BigDecimal("3703703670")),
            ),
            grossSubtotal = BigDecimal("3703703670"),
            total = BigDecimal("3703703670"),
            paidAmount = BigDecimal("3703703670"),
            amountTendered = BigDecimal("4000000000"),
            changeAmount = BigDecimal("296296330"),
        )
        val result = renderAndRecord(tx, fullProfile())
        assertValidPdfBytes(result.pdfBytes, result.plan.pageCount, "billions")
        assertNoTextOutOfBounds(result.records, "billions")

        val allText = result.allTextJoined
        assertTrue("Harus memuat harga miliaran", allText.contains("Rp 1.234.567.890"))
        assertTrue("Harus memuat total miliaran", allText.contains("Rp 3.703.703.670"))
        assertTrue("Terbilang harus menyebut Miliar", allText.contains("Miliar", ignoreCase = true))
    }

    @Test
    fun generatedPdf_emptyProfile_omitsEmptySectionsAndLabels() {
        val tx = makeTx(
            items = listOf(
                CashTransactionItem("p1", "Paku 5cm", "u1", "kg", BigDecimal("2"), BigDecimal("25000"), BigDecimal("50000")),
            ),
            grossSubtotal = BigDecimal("50000"),
            total = BigDecimal("50000"),
            paidAmount = BigDecimal("50000"),
            amountTendered = BigDecimal("50000"),
        )
        val result = renderAndRecord(tx, DocumentBusinessProfile())
        assertValidPdfBytes(result.pdfBytes, result.plan.pageCount, "empty-profile")
        assertNoTextOutOfBounds(result.records, "empty-profile")

        val allText = result.allTextJoined
        assertFalse(allText.contains("KETENTUAN:"))
        assertFalse(allText.contains("REKENING TRANSFER:"))
        assertFalse(allText.contains("Telp."))
        assertFalse(allText.contains("Terima kasih", ignoreCase = true))
    }

    @Test
    fun generatedPdf_taxModes_disabled_include_exclude_discount_rounding_satisfyArithmeticInvariant() {
        // 1. Pajak nonaktif + diskon item + diskon nota + pembulatan negatif.
        //    Gross 200.000 - itemDisc 10.000 - noteDisc 5.000 + rounding(-200) = 184.800
        val txNoTax = makeTx(
            items = listOf(
                CashTransactionItem("p1", "Semen", "u1", "zak", BigDecimal("2"), BigDecimal("100000"), BigDecimal("190000")),
            ),
            grossSubtotal = BigDecimal("200000"),
            itemDiscountTotal = BigDecimal("10000"),
            transactionDiscountAmount = BigDecimal("5000"),
            totalDiscountAmount = BigDecimal("15000"),
            taxEnabled = false,
            taxAmount = BigDecimal.ZERO,
            roundingAmount = BigDecimal("-200"),
            total = BigDecimal("184800"),
            paidAmount = BigDecimal("184800"),
            amountTendered = BigDecimal("200000"),
            changeAmount = BigDecimal("15200"),
        )
        val resNoTax = renderAndRecord(txNoTax, fullProfile())
        assertEquals(txNoTax.total.toLong(), resNoTax.plan.data.arithmetic.expectedTotal())
        assertNoTextOutOfBounds(resNoTax.records, "no-tax")
        assertFalse(resNoTax.allTextJoined.contains("PPN"))
        assertTrue(resNoTax.allTextJoined.contains("Diskon item"))
        assertTrue(resNoTax.allTextJoined.contains("Diskon nota"))
        assertTrue(resNoTax.allTextJoined.contains("Pembulatan tunai"))

        // 2. Pajak EXCLUDE 11% + diskon + pembulatan (+50).
        //    Gross 100.000 - disc 10.000 = 90.000 + PPN 9.900 + rounding 50 = 99.950
        val txExclude = makeTx(
            items = listOf(
                CashTransactionItem("p1", "Cat", "u1", "kaleng", BigDecimal("1"), BigDecimal("100000"), BigDecimal("90000")),
            ),
            grossSubtotal = BigDecimal("100000"),
            itemDiscountTotal = BigDecimal("10000"),
            totalDiscountAmount = BigDecimal("10000"),
            taxEnabled = true,
            taxMode = "EXCLUDE",
            taxRate = BigDecimal("11"),
            taxLabel = "PPN",
            taxableBase = BigDecimal("90000"),
            taxAmount = BigDecimal("9900"),
            roundingAmount = BigDecimal("50"),
            total = BigDecimal("99950"),
            paidAmount = BigDecimal("99950"),
            amountTendered = BigDecimal("100000"),
            changeAmount = BigDecimal("50"),
        )
        val resExclude = renderAndRecord(txExclude, fullProfile())
        assertEquals(txExclude.total.toLong(), resExclude.plan.data.arithmetic.expectedTotal())
        assertNoTextOutOfBounds(resExclude.records, "tax-exclude")
        assertTrue(resExclude.allTextJoined.contains("PPN 11%"))
        assertTrue(resExclude.allTextJoined.contains("+Rp 9.900"))

        // 3. Pajak INCLUDE 11% + diskon + pembulatan (0).
        //    Gross 111.000 - disc 0 = 111.000 (DPP 100.000 + PPN incl. 11.000) + rounding 0 = 111.000
        val txInclude = makeTx(
            items = listOf(
                CashTransactionItem("p1", "Keramik", "u1", "dus", BigDecimal("1"), BigDecimal("111000"), BigDecimal("111000")),
            ),
            grossSubtotal = BigDecimal("111000"),
            taxEnabled = true,
            taxMode = "INCLUDE",
            taxRate = BigDecimal("11"),
            taxLabel = "PPN",
            taxableBase = BigDecimal("100000"),
            taxAmount = BigDecimal("11000"),
            roundingAmount = BigDecimal.ZERO,
            total = BigDecimal("111000"),
            paidAmount = BigDecimal("111000"),
            amountTendered = BigDecimal("111000"),
            changeAmount = BigDecimal.ZERO,
        )
        val resInclude = renderAndRecord(txInclude, fullProfile())
        assertEquals(txInclude.total.toLong(), resInclude.plan.data.arithmetic.expectedTotal())
        assertEquals(
            resInclude.plan.data.arithmetic.grossSubtotal - resInclude.plan.data.arithmetic.totalDiscount,
            resInclude.plan.data.arithmetic.taxableBase + resInclude.plan.data.arithmetic.taxAmount,
        )
        assertNoTextOutOfBounds(resInclude.records, "tax-include")
        assertTrue(resInclude.allTextJoined.contains("(termasuk)"))
        assertTrue(resInclude.allTextJoined.contains("DPP"))
    }

    @Test
    fun generatedPdf_tempoWithInstallments_localUnsynced_and_cachedServerRules() {
        val tempoItems = listOf(
            CashTransactionItem("p1", "Semen Gresik 40kg", "u1", "zak", BigDecimal("5"), BigDecimal("100000"), BigDecimal("500000")),
        )
        val txTempoServer = makeTx(
            paymentMethods = listOf("TEMPO"),
            items = tempoItems,
            grossSubtotal = BigDecimal("500000"),
            total = BigDecimal("500000"),
            paidAmount = BigDecimal("100000"), // DP awal saja
            receivableId = "rec-1",
            receivableRemainingAmount = BigDecimal("250000"), // sudah dicicil 150.000
        )
        val resTempo = renderAndRecord(txTempoServer, fullProfile())
        assertNoTextOutOfBounds(resTempo.records, "tempo-installment")
        assertTrue(resTempo.allTextJoined.contains("DIBAYAR SEBAGIAN"))
        assertTrue(resTempo.allTextJoined.contains("Rp 250.000"))
        assertTrue(resTempo.allTextJoined.contains("Sisa piutang"))
        assertFalse(resTempo.allTextJoined.contains("Rp 400.000"))

        // Lokal belum terkirim -> tampil Dibayar dan Sisa seperti biasa.
        val txLocalDp = makeTx(
            paymentMethods = listOf("TEMPO"),
            items = tempoItems,
            grossSubtotal = BigDecimal("500000"),
            total = BigDecimal("500000"),
            paidAmount = BigDecimal("150000"),
            receivableRemainingAmount = null,
        )
        val resLocal = renderAndRecord(txLocalDp, fullProfile(), isLocalUnsynced = true)
        assertTrue(resLocal.allTextJoined.contains("Dibayar"))
        assertTrue(resLocal.allTextJoined.contains("Rp 150.000"))
        assertTrue(resLocal.allTextJoined.contains("Sisa piutang"))
        assertTrue(resLocal.allTextJoined.contains("Rp 350.000"))

        // Cache server tanpa receivableRemainingAmount -> "Data per <waktu simpan>".
        val cachedIso = "2026-12-23T05:30:00Z"
        val resCached = renderAndRecord(
            txLocalDp,
            fullProfile(),
            isLocalUnsynced = false,
            cachedAtMillis = Instant.parse(cachedIso).toEpochMilli(),
        )
        assertTrue(resCached.allTextJoined.contains("Data per ${formatReceiptTimestamp(cachedIso)}"))

        // Waktu tidak diketahui -> "Sisa belum diketahui, sambungkan internet".
        val resUnknown = renderAndRecord(
            txLocalDp,
            fullProfile(),
            isLocalUnsynced = false,
            cachedAtMillis = null,
        )
        assertTrue(resUnknown.allTextJoined.contains(UNKNOWN_BALANCE_CONNECT_INTERNET_LABEL))
    }

    @Test
    fun generatedPdf_voidedAndRefunded_omitPaidRemainingAndBankAccounts() {
        for (status in listOf("VOIDED", "REFUNDED")) {
            val tx = makeTx(
                status = status,
                paymentMethods = listOf("TEMPO"),
                grossSubtotal = BigDecimal("500000"),
                total = BigDecimal("500000"),
                paidAmount = BigDecimal("200000"),
                receivableRemainingAmount = BigDecimal("300000"),
                voidReason = if (status == "VOIDED") "Salah input barang" else null,
                refundReason = if (status == "REFUNDED") "Barang dikembalikan" else null,
            )
            val result = renderAndRecord(tx, fullProfile())
            assertValidPdfBytes(result.pdfBytes, result.plan.pageCount, status)
            assertNoTextOutOfBounds(result.records, status)

            val allText = result.allTextJoined
            val expectedBadge = if (status == "VOIDED") "DIBATALKAN" else "DIREFUND"
            assertTrue(allText.contains(expectedBadge))
            assertFalse("$status tidak boleh memuat Dibayar", allText.contains("Dibayar"))
            assertFalse("$status tidak boleh memuat Sisa piutang", allText.contains("Sisa piutang"))
            assertFalse("$status tidak boleh memuat Uang diterima", allText.contains("Uang diterima"))
            assertFalse("$status tidak boleh memuat Kembalian", allText.contains("Kembalian"))
            assertFalse("$status tidak boleh memuat REKENING TRANSFER:", allText.contains("REKENING TRANSFER:"))
            assertFalse("$status tidak boleh memuat nomor rekening", allText.contains("1234567890"))
        }
    }

    @Test
    fun saveSamplePdfsToAppBuild() {
        val outDir = File("build/invoice-samples").apply { mkdirs() }

        // 1. Tunai
        val cashTx = makeTx(
            receiptId = "TRX-22122026-01-001",
            customerName = "Budi Santoso",
            items = listOf(
                CashTransactionItem("p1", "Semen Gresik 40kg", "u1", "zak", BigDecimal("5"), BigDecimal("65000"), BigDecimal("325000")),
                CashTransactionItem("p2", "Cat Tembok 5kg Putih", "u2", "galon", BigDecimal("2"), BigDecimal("140000"), BigDecimal("270000")),
            ),
            grossSubtotal = BigDecimal("605000"),
            itemDiscountTotal = BigDecimal("10000"),
            totalDiscountAmount = BigDecimal("10000"),
            taxEnabled = true,
            taxMode = "EXCLUDE",
            taxRate = BigDecimal("11"),
            taxLabel = "PPN",
            taxableBase = BigDecimal("595000"),
            taxAmount = BigDecimal("65450"),
            roundingAmount = BigDecimal("-50"),
            total = BigDecimal("660400"),
            paidAmount = BigDecimal("660400"),
            amountTendered = BigDecimal("700000"),
            changeAmount = BigDecimal("39600"),
        )
        writeSample(File(outDir, "faktur-tunai.pdf"), cashTx, fullProfile())

        // 2. Tempo dicicil
        val tempoTx = makeTx(
            receiptId = "TRX-22122026-01-002",
            customerName = "CV Karya Mandiri",
            paymentMethods = listOf("TEMPO"),
            items = listOf(
                CashTransactionItem("p1", "Besi Beton Polos 10mm", "u1", "btg", BigDecimal("40"), BigDecimal("72000"), BigDecimal("2880000")),
                CashTransactionItem("p2", "Bata Ringan 10cm", "u2", "m3", BigDecimal("6"), BigDecimal("680000"), BigDecimal("4080000")),
            ),
            grossSubtotal = BigDecimal("6960000"),
            total = BigDecimal("6960000"),
            paidAmount = BigDecimal("1500000"),
            receivableId = "rec-demo-1",
            receivableRemainingAmount = BigDecimal("3460000"),
        )
        writeSample(File(outDir, "faktur-tempo-dicicil.pdf"), tempoTx, fullProfile())

        // 3. 40 barang
        val items40 = (1..40).map { i ->
            CashTransactionItem(
                productId = "p-$i",
                productName = "Produk Bangunan Contoh #${i.toString().padStart(2, '0')} Ukuran Standar",
                unitId = "u-1",
                unitName = if (i % 2 == 0) "pcs" else "zak",
                quantity = BigDecimal((i % 5) + 1),
                priceAtTransaction = BigDecimal("25000"),
                subtotal = BigDecimal(((i % 5) + 1) * 25_000L),
            )
        }
        val total40 = items40.fold(BigDecimal.ZERO) { acc, it -> acc.add(it.subtotal) }
        val tx40 = makeTx(
            receiptId = "TRX-22122026-01-040",
            customerName = "Proyek Perumahan Melati",
            items = items40,
            grossSubtotal = total40,
            total = total40,
            paidAmount = total40,
            amountTendered = total40,
        )
        writeSample(File(outDir, "faktur-40-barang.pdf"), tx40, fullProfile())

        // 4. Profil kosong
        val emptyProfileTx = makeTx(
            receiptId = "TRX-22122026-01-099",
            items = listOf(
                CashTransactionItem("p1", "Paku Beton 7cm", "u1", "dus", BigDecimal("3"), BigDecimal("18000"), BigDecimal("54000")),
            ),
            grossSubtotal = BigDecimal("54000"),
            total = BigDecimal("54000"),
            paidAmount = BigDecimal("54000"),
            amountTendered = BigDecimal("100000"),
            changeAmount = BigDecimal("46000"),
        )
        writeSample(File(outDir, "faktur-profil-kosong.pdf"), emptyProfileTx, DocumentBusinessProfile())

        listOf(
            "faktur-tunai.pdf",
            "faktur-tempo-dicicil.pdf",
            "faktur-40-barang.pdf",
            "faktur-profil-kosong.pdf",
        ).forEach { name ->
            val file = File(outDir, name)
            assertTrue("$name harus ada", file.exists())
            assertTrue("$name tidak boleh kosong", file.length() > 500L)
            val header = file.inputStream().use { ins ->
                val buf = ByteArray(5)
                ins.read(buf)
                String(buf, StandardCharsets.US_ASCII)
            }
            assertEquals("$name harus berformat PDF valid", "%PDF-", header)
        }
    }

    private fun writeSample(file: File, tx: CashTransactionDetail, profile: DocumentBusinessProfile) {
        val data = buildInvoiceA5Data(tx, profile, printedAtText = "22 Des 2026, 17.45")
        val plan = InvoiceA5Renderer.planDocument(data, fonts)
        file.outputStream().use { fos ->
            writeInvoiceA5VectorPdf14(plan, fonts, fos)
        }
    }

    private data class RenderResult(
        val plan: InvoiceA5DocumentPlan,
        val records: List<InvoiceA5TextRecord>,
        val pdfBytes: ByteArray,
    ) {
        val allTextJoined: String get() = records.joinToString("\n") { it.text }
    }

    private fun renderAndRecord(
        tx: CashTransactionDetail,
        profile: DocumentBusinessProfile,
        isLocalUnsynced: Boolean = false,
        cachedAtMillis: Long? = null,
    ): RenderResult {
        val data = buildInvoiceA5Data(
            tx = tx,
            profile = profile,
            isLocalUnsynced = isLocalUnsynced,
            cachedAtMillis = cachedAtMillis,
            printedAtText = "22 Des 2026, 17.45",
        )
        val plan = InvoiceA5Renderer.planDocument(data, fonts)
        val records = mutableListOf<InvoiceA5TextRecord>()
        val baos = ByteArrayOutputStream()
        writeInvoiceA5VectorPdf14(plan, fonts, baos) { record ->
            records += record
        }
        return RenderResult(plan, records, baos.toByteArray())
    }

    private fun assertValidPdfBytes(bytes: ByteArray, expectedPages: Int, tag: String) {
        assertTrue("PDF kosong ($tag)", bytes.size > 200)
        val ascii = String(bytes, StandardCharsets.ISO_8859_1)
        assertTrue("Header %PDF- tidak ditemukan ($tag)", ascii.startsWith("%PDF-"))
        val pageObjects = Regex("/Type\\s*/Page\\b(?!s)").findAll(ascii).count()
        assertEquals("Jumlah halaman PDF harus sesuai rencana ($tag)", expectedPages, pageObjects)
        assertTrue("MediaBox A5 harus ada ($tag)", ascii.contains("/MediaBox [0 0 420.00 595.00]"))
        assertTrue("Trailer %%EOF harus ada ($tag)", ascii.contains("%%EOF"))
    }

    private fun assertNoTextOutOfBounds(records: List<InvoiceA5TextRecord>, tag: String) {
        val minX = InvoiceA5PageSpec.MARGIN_X - 1f
        val maxX = InvoiceA5PageSpec.PAGE_WIDTH_PT - InvoiceA5PageSpec.MARGIN_X + 1f
        val minY = InvoiceA5PageSpec.MARGIN_TOP - 1f
        val maxY = InvoiceA5PageSpec.PAGE_HEIGHT_PT - InvoiceA5PageSpec.MARGIN_BOTTOM + 1f

        records.forEach { rec ->
            assertTrue(
                "Teks keluar batas kiri ($tag, hal=${rec.pageIndex + 1}): '${rec.text}' left=${rec.left} < $minX",
                rec.left >= minX,
            )
            assertTrue(
                "Teks keluar batas kanan ($tag, hal=${rec.pageIndex + 1}): '${rec.text}' right=${rec.right} > $maxX",
                rec.right <= maxX,
            )
            assertTrue(
                "Teks keluar batas atas ($tag, hal=${rec.pageIndex + 1}): '${rec.text}' top=${rec.top} < $minY",
                rec.top >= minY,
            )
            assertTrue(
                "Teks keluar batas bawah ($tag, hal=${rec.pageIndex + 1}): '${rec.text}' bottom=${rec.bottom} > $maxY",
                rec.bottom <= maxY,
            )
        }
    }

    private fun fullProfile() = DocumentBusinessProfile(
        storeName = "TB Maju Jaya",
        branchLabel = "Cabang Barat",
        address = "Jl. Raya Kebayoran No. 88, Jakarta Selatan",
        phone = "0812-3456-7890",
        bankAccounts = listOf(
            ReceiptBankAccountDto(
                id = "b1",
                bankName = "BCA",
                accountNumber = "1234567890",
                accountHolder = "PT Maju Jaya",
                sortOrder = 1,
            ),
        ),
        invoiceTerms = listOf(
            "Barang yang sudah dibeli dapat ditukar maksimal 3 hari dengan bukti faktur.",
            "Klaim kekurangan barang maksimal 1x24 jam setelah diterima.",
        ),
        invoiceFooter = "Terima kasih atas kepercayaan Anda berbelanja di TB Maju Jaya.",
    )

    private fun makeTx(
        receiptId: String = "TRX-22122026-01-001",
        status: String = "COMPLETED",
        customerName: String? = "Budi",
        paymentMethods: List<String> = listOf("CASH"),
        items: List<CashTransactionItem> = listOf(
            CashTransactionItem("p1", "Semen Gresik 40kg", "u1", "zak", BigDecimal("1"), BigDecimal("100000"), BigDecimal("100000")),
        ),
        grossSubtotal: BigDecimal = BigDecimal("100000"),
        itemDiscountTotal: BigDecimal = BigDecimal.ZERO,
        transactionDiscountAmount: BigDecimal = BigDecimal.ZERO,
        totalDiscountAmount: BigDecimal = BigDecimal.ZERO,
        taxEnabled: Boolean = false,
        taxMode: String? = "EXCLUDE",
        taxRate: BigDecimal = BigDecimal.ZERO,
        taxLabel: String? = "PPN",
        taxableBase: BigDecimal = BigDecimal.ZERO,
        taxAmount: BigDecimal = BigDecimal.ZERO,
        roundingAmount: BigDecimal = BigDecimal.ZERO,
        total: BigDecimal = BigDecimal("100000"),
        paidAmount: BigDecimal = total,
        amountTendered: BigDecimal = total,
        changeAmount: BigDecimal = BigDecimal.ZERO,
        receivableId: String? = null,
        receivableRemainingAmount: BigDecimal? = null,
        voidReason: String? = null,
        refundReason: String? = null,
    ) = CashTransactionDetail(
        id = "tx-1",
        receiptId = receiptId,
        sessionId = "ses-1",
        customerId = if (customerName != null) "cust-1" else null,
        customerName = customerName,
        cashierName = "Rina",
        paymentMethods = paymentMethods,
        type = "SALE",
        status = status,
        grossSubtotal = grossSubtotal,
        itemDiscountTotal = itemDiscountTotal,
        transactionDiscountAmount = transactionDiscountAmount,
        totalDiscountAmount = totalDiscountAmount,
        taxEnabled = taxEnabled,
        taxMode = taxMode,
        taxRate = taxRate,
        taxLabel = taxLabel,
        taxableBase = taxableBase,
        taxAmount = taxAmount,
        roundingAmount = roundingAmount,
        total = total,
        paidAmount = paidAmount,
        amountTendered = amountTendered,
        changeAmount = changeAmount,
        createdAt = "2026-12-22T02:15:00Z",
        voidReason = voidReason,
        refundReason = refundReason,
        receivableId = receivableId,
        receivableRemainingAmount = receivableRemainingAmount,
        items = items,
    )
}
