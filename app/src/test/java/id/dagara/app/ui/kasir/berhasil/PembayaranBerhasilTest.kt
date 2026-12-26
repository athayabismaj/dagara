package id.dagara.app.ui.kasir.berhasil

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.printer.PrinterErrorReason
import id.dagara.app.ui.checkout.CompletedPayment
import id.dagara.app.ui.checkout.CompletedSale
import id.dagara.app.ui.theme.DagaraTheme
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

internal val soldCash = CompletedSale(
    orderId = "1", receiptNumber = "TRX-26122026-04-003", receiptId = "trx-1", isOffline = false, paymentType = "PAID",
    payments = listOf(CompletedPayment("CASH", 1_400_000)), total = 1_369_100, change = 30_900,
)
private val soldCredit = soldCash.copy(
    paymentType = "CREDIT", payments = emptyList(), total = 1_369_074, change = 0, remaining = 1_369_074,
    customerName = "CV Cipta Griya Sejahtera", dueDate = "2027-01-09", hasDelivery = true, deliveryFee = 75_000,
)
private val soldDp = soldCredit.copy(paymentType = "DOWN_PAYMENT", payments = listOf(CompletedPayment("TRANSFER", 369_074)), remaining = 1_000_000)
private val soldMixed = soldCash.copy(payments = listOf(CompletedPayment("CASH", 500_000), CompletedPayment("QRIS", 900_000)))

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-xhdpi")
class PembayaranBerhasilTest {
    @get:Rule val rule = createComposeRule()

    private var sale by mutableStateOf(soldCash)
    private var state by mutableStateOf(ready())
    private val done = mutableListOf<String>()
    private val actions = BerhasilActions(
        onNewSale = { done += "baru" }, onPrint = { done += "cetak" }, onReload = { done += "muat" }, onSetUpPrinter = { done += "atur" },
        onWhatsApp = { done += "wa" }, onInvoice = { done += "faktur" }, onDeliveryNote = { done += "surat" }, onOpenReceipt = { done += "struk" },
    )

    private fun ready(
        print: PrintStatus = PrintStatus.Idle,
        isUnsent: Boolean = false,
        wasSent: Boolean = false,
        drawerProblem: PrinterErrorReason? = null,
    ) =
        PembayaranBerhasilUiState("1", SaleReceipt(sampleReceiptDetail(), isUnsent), print = SalePrint(print, wasSent, drawerProblem))

    private fun show(shown: CompletedSale = sale, with: PembayaranBerhasilUiState = state) {
        sale = shown
        state = with
        rule.setContent { DagaraTheme { PembayaranBerhasilSheet(sale, state, actions) } }
    }

    private fun tag(name: String) = rule.onNodeWithTag(name)

    @Test fun `angka utama sesuai cara bayar`() {
        fun CompletedSale.shown() = hero().let { listOf(it.label, it.amount, it.caption.plain(), it.badge) }
        assertEquals(listOf("Kembalian", 30_900L, "Diterima Rp 1.400.000 dari total Rp 1.369.100", "Lunas"), soldCash.shown())
        assertEquals(listOf("Sisa piutang", 1_369_074L, "Total Rp 1.369.074", "Tempo"), soldCredit.shown())
        assertEquals(listOf("Sisa piutang", 1_000_000L, "DP Rp 369.074 dari total Rp 1.369.074", "DP"), soldDp.shown())
        val transfer = soldCash.copy(payments = listOf(CompletedPayment("TRANSFER", 1_369_074)), total = 1_369_074, change = 0)
        assertEquals(listOf("Total dibayar", 1_369_074L, "Transfer ke rekening toko", "Lunas"), transfer.shown())
        assertEquals("Kembalian", soldMixed.hero().label)
    }

    @Test fun `metode campur ditulis bersih, jadi jumlahnya sama dengan total`() {
        assertEquals("Tunai Rp 469.100 + QRIS Rp 900.000", soldMixed.methodText().plain())
        assertEquals(listOf("Tunai", "Tempo", "DP transfer"), listOf(soldCash, soldCredit, soldDp).map { it.methodText() })
        assertEquals("9 Januari 2027", soldCredit.dueText()?.substringAfter("· ")?.trim())
    }

    @Test fun `semua tindakan bisa dicapai`() {
        show()
        listOf("whatsapp", "faktur", "surat-jalan", "lihat-struk").forEach { tag("berhasil-$it").performScrollTo().performClick() }
        tag("berhasil-cetak").performClick()
        tag("berhasil-transaksi-baru").performClick()
        assertEquals(listOf("wa", "faktur", "surat", "struk", "cetak", "baru"), done)
    }

    @Test fun `Transaksi baru tetap bisa ditekan apa pun keadaan printer dan struknya`() {
        show()
        val states = listOf(
            PembayaranBerhasilUiState("1", isLoading = true) to "berhasil-cetak",
            PembayaranBerhasilUiState("1") to "berhasil-muat-lagi",
            ready(PrintStatus.Printing) to "berhasil-cetak",
            ready(PrintStatus.Checking) to "berhasil-cetak",
            ready(PrintStatus.Printed, wasSent = true) to "berhasil-cetak",
            ready(PrintStatus.ReceiptMissing) to "berhasil-cetak",
            ready(drawerProblem = PrinterErrorReason.CONNECT_FAILED) to "berhasil-cetak",
            ready(PrintStatus.NotConfigured) to "berhasil-atur-printer",
            ready(PrintStatus.Failed(PrinterErrorReason.CONNECT_FAILED)) to "berhasil-cetak",
        )
        states.forEach { (shown, button) ->
            state = shown
            rule.waitForIdle()
            tag(button).assertIsDisplayed()
            tag("berhasil-transaksi-baru").assertIsEnabled().performClick()
        }
        assertEquals(states.map { "baru" }, done)
    }

    @Test fun `gagal cetak menyebut pembayarannya sudah tersimpan dan menawarkan cetak ulang`() {
        show(with = ready(PrintStatus.Failed(PrinterErrorReason.CONNECT_FAILED)))
        rule.onNodeWithText("Pembayaran sudah tersimpan. Printer tidak tersambung.", substring = true).performScrollTo().assertIsDisplayed()
        tag("berhasil-cetak").assertTextContains("Cetak ulang").performClick()
        state = ready(PrintStatus.Printing)
        rule.waitForIdle()
        tag("berhasil-cetak").assertTextContains("Mencetak…").assertIsNotEnabled()
        assertEquals(listOf("cetak"), done)
    }

    @Test fun `yang mungkin sudah keluar di kertas disuruh diperiksa dulu, laci yang macet ikut disebut`() {
        show(with = ready(PrintStatus.Failed(PrinterErrorReason.WRITE_FAILED, mayHavePrinted = true), wasSent = true))
        rule.onNodeWithText("Periksa kertasnya dulu.", substring = true).performScrollTo().assertIsDisplayed()
        state = ready(PrintStatus.Failed(PrinterErrorReason.BLUETOOTH_OFF), drawerProblem = PrinterErrorReason.BLUETOOTH_OFF)
        rule.waitForIdle()
        rule.onNodeWithText("Struk gagal dicetak dan laci tidak terbuka").performScrollTo().assertIsDisplayed()
        rule.onAllNodesWithTag("berhasil-laci").assertCountEquals(0)
        state = ready(drawerProblem = PrinterErrorReason.CONNECT_FAILED)
        rule.waitForIdle()
        rule.onNodeWithText("Laci tidak terbuka").performScrollTo().assertIsDisplayed()
        tag("berhasil-cetak").assertTextContains("Cetak struk")
        state = ready(wasSent = true)
        rule.waitForIdle()
        tag("berhasil-cetak").assertTextContains("Cetak ulang")
    }

    @Test fun `struk yang menunggu label tidak terlihat gagal, dan kabarnya hilang setelah gilirannya`() {
        val waiting = PembayaranBerhasilUiState("1", SaleReceipt(sampleReceiptDetail(), false), print = SalePrint(PrintStatus.Printing, isWaitingForLabels = true))
        show(with = waiting)
        rule.onNodeWithText("Menunggu label selesai dicetak").performScrollTo().assertIsDisplayed()
        rule.onAllNodesWithTag("berhasil-gagal-cetak").assertCountEquals(0)
        tag("berhasil-cetak").assertTextContains("Tunggu…").assertIsNotEnabled()
        tag("berhasil-transaksi-baru").assertIsEnabled()
        state = ready(PrintStatus.Printing)
        rule.waitForIdle()
        rule.onAllNodesWithTag("berhasil-menunggu-label").assertCountEquals(0)
    }

    @Test fun `penjualan offline ditulis akan dikirim, dan hilang setelah terkirim`() {
        show(soldCash.copy(isOffline = true), PembayaranBerhasilUiState("1", isLoading = true))
        rule.onNodeWithText("Tersimpan di HP ini, akan dikirim saat online").performScrollTo().assertIsDisplayed()
        state = ready(isUnsent = false)
        rule.waitForIdle()
        rule.onAllNodesWithTag("berhasil-offline").assertCountEquals(0)
    }

    @Test fun `nota yang tidak bisa dibuka dari akun ini hanya menawarkan transaksi baru`() {
        show(soldCash.copy(receiptId = null), PembayaranBerhasilUiState("1"))
        listOf("berhasil-cetak", "berhasil-muat-lagi", "berhasil-dokumen").forEach { rule.onAllNodesWithTag(it).assertCountEquals(0) }
        tag("berhasil-transaksi-baru").assertIsEnabled()
    }

    private fun gambar(nama: String, shown: CompletedSale, with: PembayaranBerhasilUiState = ready()) {
        show(shown, with)
        rule.waitForIdle()
        rule.onAllNodes(isRoot()).onLast()
            .captureRoboImage("build/roborazzi/berhasil_$nama.png", roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
    }

    @Test fun gambarTunai() = gambar("tunai", soldCash)
    @Test @Config(qualifiers = GELAP) fun gambarTempoGelap() = gambar("tempo_gelap", soldCredit)
    @Test fun gambarMenungguLabel() = gambar("menunggu_label", soldCash, ready(PrintStatus.Printing).let { it.copy(print = it.print.copy(isWaitingForLabels = true)) })
    @Test @Config(qualifiers = GELAP) fun gambarMenungguLabelGelap() =
        gambar("menunggu_label_gelap", soldCash, ready(PrintStatus.Printing).let { it.copy(print = it.print.copy(isWaitingForLabels = true)) })
    @Test fun gambarDp() = gambar("dp", soldDp)
    @Test fun gambarCampurOffline() = gambar("campur_offline", soldMixed.copy(isOffline = true), ready(isUnsent = true))
    @Test fun gambarGagalCetak() = gambar("gagal_cetak", soldCash, ready(PrintStatus.Failed(PrinterErrorReason.CONNECT_FAILED)))
    @Test @Config(qualifiers = GELAP) fun gambarGagalCetakGelap() = gambar("gagal_cetak_gelap", soldCash, ready(PrintStatus.Failed(PrinterErrorReason.CONNECT_FAILED)))
    @Test fun gambarMungkinTercetak() = gambar(
        "mungkin_tercetak", soldCash, ready(PrintStatus.Failed(PrinterErrorReason.WRITE_FAILED, mayHavePrinted = true), wasSent = true),
    )
    @Test @Config(qualifiers = GELAP) fun gambarLaciGelap() =
        gambar("laci_gelap", soldCash, ready(PrintStatus.Printed, wasSent = true, drawerProblem = PrinterErrorReason.CONNECT_FAILED))
    @Test @Config(qualifiers = "w1280dp-h800dp-mdpi") fun gambarGagalDanLaciMendatar() = gambar(
        "gagal_laci_mendatar", soldCash, ready(PrintStatus.Failed(PrinterErrorReason.BLUETOOTH_OFF), drawerProblem = PrinterErrorReason.BLUETOOTH_OFF),
    )
    @Test @Config(fontScale = 1.3f) fun gambarHurufBesar() = gambar("huruf_besar", soldCredit)
    @Test @Config(qualifiers = "w800dp-h1280dp-mdpi") fun gambarTegak() = gambar("tegak", soldCash)
    @Test @Config(qualifiers = "w1280dp-h800dp-night-mdpi") fun gambarMendatarGelap() = gambar("mendatar_gelap", soldCredit)

    private fun String.plain() = replace('\u00A0', ' ')

    private companion object {
        const val GELAP = "w390dp-h844dp-night-xhdpi"
    }
}

internal fun sampleReceiptDetail() = CashTransactionDetail(
    id = "trx-1", receiptId = "TRX-26122026-04-003", sessionId = "s-1", customerId = null, customerName = null, type = "SALE", status = "COMPLETED",
    total = BigDecimal("1369100"), paidAmount = BigDecimal("1369100"), amountTendered = BigDecimal("1400000"), changeAmount = BigDecimal("30900"),
    createdAt = "2026-12-26T03:30:00Z", items = emptyList(),
)
