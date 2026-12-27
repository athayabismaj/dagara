package id.dagara.app.ui.piutang

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import id.dagara.app.data.payments.DebtPayment
import id.dagara.app.data.payments.DebtPaymentType
import id.dagara.app.data.payments.UncertainDebtPayment
import id.dagara.app.ui.piutang.batal.InstallmentCancelState
import id.dagara.app.ui.keuangan.shared.UncertainPaymentNotice
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Screenshot Roborazzi K2 Piutang pelanggan: `app/build/roborazzi/piutang_*.png`. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class PiutangScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val options = RoborazziOptions(taskType = RoborazziTaskType.Record)

    private fun output(name: String) = File("build/roborazzi/$name.png").apply { parentFile?.mkdirs() }

    private fun capture(name: String, content: @Composable () -> Unit) {
        composeRule.setContent(content)
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(file = output(name), roborazziOptions = options)
    }

    @Composable
    private fun Piutang(colors: DagaraColorTokens, state: PiutangUiState = samplePiutangUiState()) {
        PiutangScreen(
            state = state,
            onBack = {}, onSelectTab = {}, onOpenSearch = {}, onCloseSearch = {}, onQueryChange = {},
            onApplyTagihanFilter = {}, onRemoveTagihanChip = {}, onResetTagihanFilter = {},
            onApplyPaymentFilter = {}, onRemovePaymentChip = {}, onResetPaymentFilter = {}, onShowAllPaymentDates = {},
            onRetryAging = {}, onCustomerClick = {}, onPaymentClick = {}, onClosePaymentDetail = {},
            onRequestCancelPayment = {}, onDismissCancelDialog = {}, onConfirmCancelPayment = {},
            onPrintPaymentReceipt = {}, onOpenQuickBill = {}, onCloseQuickBill = {}, onLoadQuickBillCustomer = {},
            onAddAdjustment = {}, onAddOpeningBalance = {}, onShowFeedback = {}, onDismissFeedback = {},
            colors = colors,
        )
    }

    @Composable
    private fun Detail(colors: DagaraColorTokens, state: PiutangDetailUiState = samplePiutangDetailUiState()) {
        PiutangDetailScreen(
            state = state,
            onBack = {}, onSelectSegment = {}, onPayAllClick = {}, onPaySingleNoteClick = {},
            onOpenWhatsApp = {}, onCloseWhatsApp = {}, onNoteClick = {}, onCloseNoteDetail = {},
            onPaymentClick = {}, onClosePaymentDetail = {}, onRequestCancelPayment = {},
            onDismissCancelDialog = {}, onConfirmCancelPayment = {}, onPrintPaymentReceipt = {},
            onShowFeedback = {}, onDismissFeedback = {}, onRetry = {}, colors = colors,
        )
    }

    @Composable
    private fun Bayar(colors: DagaraColorTokens, state: PiutangBayarUiState = samplePiutangBayarUiState()) {
        PiutangBayarScreen(
            state = state,
            onBack = {}, onAmountChanged = {}, onSelectPresetOverdue = {}, onSelectPresetFull = {},
            onMethodChanged = {}, onReferenceChanged = {}, onNotesChanged = {},
            onToggleInvoice = {}, onToggleSelectAll = {}, onSubmit = {}, onRetryLoad = {},
            colors = colors,
        )
    }

    // Tagihan
    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun tagihanHpTerang() = capture("piutang_tagihan_hp_terang") { Piutang(LightDagaraColors) }

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun tagihanHpGelap() = capture("piutang_tagihan_hp_gelap") { Piutang(DarkDagaraColors) }

    @Test @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun tagihanTabletTegakTerang() = capture("piutang_tagihan_tablet_tegak_terang") { Piutang(LightDagaraColors) }

    @Test @Config(qualifiers = "w820dp-h1180dp-night-mdpi")
    fun tagihanTabletTegakGelap() = capture("piutang_tagihan_tablet_tegak_gelap") { Piutang(DarkDagaraColors) }

    @Test @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun tagihanTabletMendatarTerang() = capture("piutang_tagihan_tablet_mendatar_terang") { Piutang(LightDagaraColors) }

    @Test @Config(qualifiers = "w1180dp-h820dp-night-mdpi")
    fun tagihanTabletMendatarGelap() = capture("piutang_tagihan_tablet_mendatar_gelap") { Piutang(DarkDagaraColors) }

    // Pembayaran (baris gabungan "3 nota")
    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun pembayaranHpTerang() = capture("piutang_pembayaran_hp_terang") {
        Piutang(LightDagaraColors, samplePiutangUiState(PiutangTab.PEMBAYARAN))
    }

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun pembayaranHpGelap() = capture("piutang_pembayaran_hp_gelap") {
        Piutang(DarkDagaraColors, samplePiutangUiState(PiutangTab.PEMBAYARAN))
    }

    @Test @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun pembayaranTabletTegakTerang() = capture("piutang_pembayaran_tablet_tegak_terang") {
        Piutang(LightDagaraColors, samplePiutangUiState(PiutangTab.PEMBAYARAN))
    }

    @Test @Config(qualifiers = "w1180dp-h820dp-night-mdpi")
    fun pembayaranTabletMendatarGelap() = capture("piutang_pembayaran_tablet_mendatar_gelap") {
        Piutang(DarkDagaraColors, samplePiutangUiState(PiutangTab.PEMBAYARAN))
    }

    // Detail piutang & Bayar piutang
    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun detailHpTerang() = capture("piutang_detail_hp_terang") { Detail(LightDagaraColors) }

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun detailHpGelap() = capture("piutang_detail_hp_gelap") { Detail(DarkDagaraColors) }

    @Test @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun detailTabletTegakTerang() = capture("piutang_detail_tablet_tegak_terang") { Detail(LightDagaraColors) }

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun bayarHpTerang() = capture("piutang_bayar_hp_terang") { Bayar(LightDagaraColors) }

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun bayarHpGelapOffline() = capture("piutang_bayar_hp_gelap_offline") {
        Bayar(DarkDagaraColors, samplePiutangBayarUiState(isOnline = false))
    }

    @Test @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun bayarTabletMendatarTerang() = capture("piutang_bayar_tablet_mendatar_terang") { Bayar(LightDagaraColors) }

    // Lembar Detail pembayaran & Tagih WhatsApp
    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun detailPembayaranHpTerang() = capture("piutang_detail_pembayaran_hp_terang") {
        Piutang(LightDagaraColors, samplePiutangUiState(PiutangTab.PEMBAYARAN).copy(selectedPayment = samplePiutangPayments().first()))
    }

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun detailPembayaranHpGelap() = capture("piutang_detail_pembayaran_hp_gelap") {
        Piutang(DarkDagaraColors, samplePiutangUiState(PiutangTab.PEMBAYARAN).copy(selectedPayment = samplePiutangPayments().first()))
    }

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun tagihWaHpTerang() = capture("piutang_tagih_wa_hp_terang") {
        Detail(LightDagaraColors, samplePiutangDetailUiState().copy(whatsAppOpen = true))
    }

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun tagihWaHpGelap() = capture("piutang_tagih_wa_hp_gelap") {
        Detail(DarkDagaraColors, samplePiutangDetailUiState().copy(whatsAppOpen = true))
    }

    // Pembayaran belum pasti: isian terkunci, tombolnya Periksa lagi, dan daftar punya jalan kembali.
    private val uncertainBayar = samplePiutangBayarUiState().copy(isUncertain = true)

    private val uncertainList = samplePiutangUiState().copy(
        uncertainPayments = listOf(
            UncertainPaymentNotice(
                UncertainDebtPayment(DebtPayment(DebtPaymentType.RECEIVABLE, "p-1", 1_250_000L, "transfer", "", "", listOf("n-1")), "k", 1L),
                "UD Sinar Abadi",
            )
        ),
    )

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun bayarBelumPastiHpTerang() = capture("piutang_bayar_belum_pasti_hp_terang") { Bayar(LightDagaraColors, uncertainBayar) }

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun bayarBelumPastiHpGelapOffline() = capture("piutang_bayar_belum_pasti_hp_gelap_offline") {
        Bayar(DarkDagaraColors, uncertainBayar.copy(isOnline = false))
    }

    @Test @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun bayarBelumPastiTabletTerang() = capture("piutang_bayar_belum_pasti_tablet_terang") { Bayar(LightDagaraColors, uncertainBayar) }

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun daftarBelumPastiHpTerang() = capture("piutang_daftar_belum_pasti_hp_terang") { Piutang(LightDagaraColors, uncertainList) }

    @Test @Config(qualifiers = "w820dp-h1180dp-night-mdpi")
    fun daftarBelumPastiTabletGelap() = capture("piutang_daftar_belum_pasti_tablet_gelap") { Piutang(DarkDagaraColors, uncertainList) }

    // Dialog punya jendela sendiri, jadi seluruh layar yang difoto.
    private fun captureScreen(name: String, content: @Composable () -> Unit) {
        composeRule.setContent(content)
        composeRule.waitForIdle()
        captureScreenRoboImage(file = output(name), roborazziOptions = options)
    }

    private fun payment(id: String) = samplePiutangPayments().first { it.id == id }

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun batalkanTransferHpTerang() = captureScreen("piutang_batalkan_transfer_hp_terang") {
        Piutang(LightDagaraColors, samplePiutangUiState(PiutangTab.PEMBAYARAN).copy(cancel = InstallmentCancelState(payment("pay-1"))))
    }

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun detailPembayaranTunaiHpTerang() = capture("piutang_detail_pembayaran_tunai_hp_terang") {
        Piutang(LightDagaraColors, samplePiutangUiState(PiutangTab.PEMBAYARAN).copy(selectedPayment = payment("pay-2")))
    }

    @Test @Config(qualifiers = "w820dp-h1180dp-night-mdpi")
    fun detailPembayaranDibatalkanTabletGelap() = capture("piutang_detail_pembayaran_dibatalkan_tablet_gelap") {
        Detail(DarkDagaraColors, samplePiutangDetailUiState().copy(selectedPayment = payment("pay-3")))
    }

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun tagihCepatHpTerang() = capture("piutang_tagih_cepat_hp_terang") {
        val bill = samplePiutangCustomers().first { it.totalRemaining.signum() > 0 }
        Piutang(LightDagaraColors, samplePiutangUiState().copy(quickBillOpen = true, quickBillInvoicesByCustomer = mapOf(bill.customerId to samplePiutangInvoices())))
    }
}
