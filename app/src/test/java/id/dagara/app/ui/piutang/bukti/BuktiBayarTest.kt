package id.dagara.app.ui.piutang.bukti

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureScreenRoboImage
import id.dagara.app.data.model.CustomerDebt
import id.dagara.app.data.model.paidNotes
import id.dagara.app.data.printer.PrinterErrorReason
import id.dagara.app.data.printer.PrinterResult
import id.dagara.app.ui.piutang.ReceivableTestServer
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import java.io.File
import java.math.BigDecimal
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalCoroutinesApi::class)
class BuktiBayarViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val server = ReceivableTestServer(0).apply {
        debtors = listOf(ReceivableTestServer.Debtor("cust-1", "Pak Budi", 50_000, listOf("TRX-002", "TRX-003")))
    }
    private var printed = 0
    private var print: suspend () -> PrinterResult = { PrinterResult.Success }

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.open(printsNow: Boolean = false) =
        BuktiBayarViewModel(server.repository, { _, _ -> printed++; print() }, { printed > 0 }).also { it.show("p-1", printsNow); advanceUntilIdle() }

    private val BuktiBayarViewModel.state get() = uiState.value

    @Test fun `sisa piutang mencakup semua nota pelanggan, bukan hanya yang dibayar`() = runTest(dispatcher) {
        val state = open().state
        assertEquals(0, BigDecimal(100_000).compareTo(state.debt!!.remaining))
        assertEquals("2027-01-10", state.debt!!.nearestDueDate)
        assertEquals(0, printed)
    }

    @Test fun `gagal diambil bisa dicoba lagi dan tidak pernah tercetak tanpa sisa`() = runTest(dispatcher) {
        server.failReceivablesPage = 1
        val vm = open(printsNow = true)
        assertTrue(vm.state.hasLoadFailed)
        vm.onPrintClicked(); advanceUntilIdle()
        assertEquals(0, printed)
        server.failReceivablesPage = null
        vm.reload(); advanceUntilIdle()
        assertTrue(vm.state.isReady)
    }

    @Test fun `dari riwayat langsung mencetak, dan ketukan kedua selama mencetak diabaikan`() = runTest(dispatcher) {
        val paper = CompletableDeferred<Unit>()
        print = { paper.await(); PrinterResult.Success }
        val vm = open(printsNow = true)
        vm.onPrintClicked(); advanceUntilIdle()
        assertEquals(1, printed)
        paper.complete(Unit); advanceUntilIdle()
        assertEquals("Bukti dikirim ke printer.", vm.state.message?.text)
        assertTrue(vm.state.wasPrinted)
    }

    @Test fun `printer bermasalah disebut dan printer yang belum diatur ditawari`() = runTest(dispatcher) {
        print = { PrinterResult.Error("", PrinterErrorReason.CONNECT_FAILED) }
        val vm = open()
        vm.onPrintClicked(); advanceUntilIdle()
        assertTrue(vm.state.message!!.isError)
        assertFalse(vm.state.isPrinterMissing)
        print = { PrinterResult.Error("", PrinterErrorReason.NOT_CONFIGURED) }
        vm.onPrintClicked(); advanceUntilIdle()
        assertTrue(vm.state.isPrinterMissing)
    }

    @Test fun `printer bawaan Android dibukakan jendela cetaknya`() = runTest(dispatcher) {
        print = { PrinterResult.Error("", PrinterErrorReason.SYSTEM_ONLY) }
        val vm = open(printsNow = true)
        assertEquals("p-1", vm.state.androidPrint?.payment?.id)
        vm.onAndroidPrintOpened()
        assertNull(vm.state.androidPrint)
    }

    @Test fun `ditutup lalu dibuka lagi mengambil keadaan terbaru`() = runTest(dispatcher) {
        val vm = open()
        vm.close()
        assertNull(vm.state.paymentId)
        server.debtors = emptyList()
        vm.show("p-1"); advanceUntilIdle()
        assertEquals(0, vm.state.debt!!.remaining.signum())
    }
}

@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class BuktiBayarSheetTest {
    @get:Rule val composeRule = createComposeRule()

    private val ready = sampleBuktiBayarUiState()
    private val recorded = samplePaymentProof().payment.let { RecordedPayment(it.customerName, it.amount.toLong(), it.method, it.paidNotes()) }
    private var reloads = 0

    private fun show(name: String, state: BuktiBayarUiState, isJustRecorded: Boolean = true, colors: DagaraColorTokens = LightDagaraColors, fontScale: Float = 1f) {
        // Lembarnya jendela sendiri, jadi ukuran hurufnya mengikuti setelan HP.
        RuntimeEnvironment.setFontScale(fontScale)
        composeRule.setContent { BuktiBayarSheet(state, recorded, isJustRecorded, BuktiBayarActions(onReload = { reloads++ }), colors) }
        composeRule.waitForIdle()
        captureScreenRoboImage(File("build/roborazzi/kasir_bukti_bayar_$name.png"), roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
    }

    @Test fun `pembayaran dicatat hp terang`() {
        show("dicatat_hp_terang", ready)
        listOf("Pembayaran dicatat", "Rp 200.000", "Lunas", "Sisa Rp 50.000", "Rp 125.000", "Tempo terdekat 30 Des 2026", "Cetak bukti", "WhatsApp", "Selesai").forEach {
            composeRule.onNodeWithText(it).assertIsDisplayed()
        }
    }

    @Test fun `bukti gagal diambil tidak meragukan pembayarannya`() {
        show("gagal_hp_terang", BuktiBayarUiState(paymentId = "p-1"))
        composeRule.onNodeWithText("Pembayaran sudah dicatat. Buktinya belum bisa diambil.").assertIsDisplayed()
        composeRule.onNodeWithText("Rp 200.000").assertIsDisplayed()
        composeRule.onNodeWithTag("bukti-bayar-cetak").assertDoesNotExist()
        composeRule.onNodeWithText("Coba lagi").performClick()
        assertEquals(1, reloads)
    }

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun `printer belum diatur hp gelap`() =
        show("tanpa_printer_hp_gelap", ready.copy(isPrinterMissing = true, message = BuktiBayarMessage("Printer belum diatur.", isError = true)), colors = DarkDagaraColors)

    @Test @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun `lunas tablet`() = show("lunas_tablet_terang", ready.copy(debt = CustomerDebt(BigDecimal.ZERO, null), wasPrinted = true, message = BuktiBayarMessage("Bukti dikirim ke printer.")), isJustRecorded = false)

    @Test @Config(qualifiers = "w390dp-h1400dp-mdpi")
    fun `huruf 200 persen`() = show("huruf_200", ready, fontScale = 2f)
}
