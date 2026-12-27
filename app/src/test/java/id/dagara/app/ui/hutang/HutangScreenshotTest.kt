package id.dagara.app.ui.hutang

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
import id.dagara.app.ui.hutang.batal.SupplierCancelState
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

/** Screenshot Roborazzi K3 Hutang supplier: `app/build/roborazzi/hutang_*.png`. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class HutangScreenshotTest {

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
    private fun Hutang(
        colors: DagaraColorTokens,
        state: HutangUiState = sampleHutangUiState(),
        initialFabExpanded: Boolean = false,
    ) {
        HutangScreen(
            state = state,
            onBack = {}, onSelectTab = {}, onOpenSearch = {}, onCloseSearch = {}, onQueryChange = {},
            onApplyTagihanFilter = {}, onRemoveTagihanChip = {}, onResetTagihanFilter = {},
            onApplyPaymentFilter = {}, onRemovePaymentChip = {}, onResetPaymentFilter = {}, onShowAllPaymentDates = {},
            onRetryAging = {}, onRetryTagihan = {}, onSupplierClick = {}, onPaymentClick = {},
            onClosePaymentDetail = {}, onRequestCancelPayment = {}, onDismissCancelDialog = {},
            onConfirmCancelPayment = {}, onPrintPaymentReceipt = {}, onRecordBillClick = {},
            onAdjustmentClick = {}, onDismissFeedback = {},
            initialFabExpanded = initialFabExpanded,
            colors = colors,
        )
    }

    @Composable
    private fun Detail(colors: DagaraColorTokens, state: HutangDetailUiState = sampleHutangDetailUiState()) {
        HutangDetailScreen(
            state = state,
            onBack = {}, onSelectSegment = {}, onPayAllClick = {}, onPaySingleNoteClick = {},
            onNoteClick = {}, onCloseNoteDetail = {}, onPaymentClick = {}, onClosePaymentDetail = {},
            onRequestCancelPayment = {}, onDismissCancelDialog = {}, onConfirmCancelPayment = {},
            onPrintPaymentReceipt = {}, onDismissFeedback = {}, onRetry = {}, colors = colors,
        )
    }

    @Composable
    private fun Bayar(colors: DagaraColorTokens, state: HutangBayarUiState = sampleHutangBayarUiState()) {
        HutangBayarScreen(
            state = state,
            onBack = {}, onAmountChanged = {}, onSelectPresetOverdue = {}, onSelectPresetFull = {},
            onMethodChanged = {}, onReferenceChanged = {}, onNotesChanged = {},
            onToggleInvoice = {}, onToggleSelectAll = {}, onSubmit = {}, onRetryLoad = {},
            colors = colors,
        )
    }

    // Tab Tagihan
    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun tagihanHpTerang() = capture("hutang_tagihan_hp_terang") { Hutang(LightDagaraColors) }

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun tagihanHpGelap() = capture("hutang_tagihan_hp_gelap") { Hutang(DarkDagaraColors) }

    @Test @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun tagihanTabletTegakTerang() = capture("hutang_tagihan_tablet_tegak_terang") { Hutang(LightDagaraColors) }

    @Test @Config(qualifiers = "w820dp-h1180dp-night-mdpi")
    fun tagihanTabletTegakGelap() = capture("hutang_tagihan_tablet_tegak_gelap") { Hutang(DarkDagaraColors) }

    @Test @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun tagihanTabletMendatarTerang() = capture("hutang_tagihan_tablet_mendatar_terang") { Hutang(LightDagaraColors) }

    @Test @Config(qualifiers = "w1180dp-h820dp-night-mdpi")
    fun tagihanTabletMendatarGelap() = capture("hutang_tagihan_tablet_mendatar_gelap") { Hutang(DarkDagaraColors) }

    // Tab Pembayaran (baris gabungan "3 nota")
    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun pembayaranHpTerang() = capture("hutang_pembayaran_hp_terang") {
        Hutang(LightDagaraColors, sampleHutangUiState(HutangTab.PEMBAYARAN))
    }

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun pembayaranHpGelap() = capture("hutang_pembayaran_hp_gelap") {
        Hutang(DarkDagaraColors, sampleHutangUiState(HutangTab.PEMBAYARAN))
    }

    @Test @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun pembayaranTabletTegakTerang() = capture("hutang_pembayaran_tablet_tegak_terang") {
        Hutang(LightDagaraColors, sampleHutangUiState(HutangTab.PEMBAYARAN))
    }

    @Test @Config(qualifiers = "w1180dp-h820dp-night-mdpi")
    fun pembayaranTabletMendatarGelap() = capture("hutang_pembayaran_tablet_mendatar_gelap") {
        Hutang(DarkDagaraColors, sampleHutangUiState(HutangTab.PEMBAYARAN))
    }

    // Detail hutang & Bayar hutang
    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun detailHpTerang() = capture("hutang_detail_hp_terang") { Detail(LightDagaraColors) }

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun detailHpGelap() = capture("hutang_detail_hp_gelap") { Detail(DarkDagaraColors) }

    @Test @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun detailTabletTegakTerang() = capture("hutang_detail_tablet_tegak_terang") { Detail(LightDagaraColors) }

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun bayarHpTerang() = capture("hutang_bayar_hp_terang") { Bayar(LightDagaraColors) }

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun bayarHpGelapOffline() = capture("hutang_bayar_hp_gelap_offline") {
        Bayar(DarkDagaraColors, sampleHutangBayarUiState(isOnline = false))
    }

    @Test @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun bayarTabletMendatarTerang() = capture("hutang_bayar_tablet_mendatar_terang") { Bayar(LightDagaraColors) }

    // Detail pembayaran & Speed dial FAB terbuka
    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun detailPembayaranHpTerang() = capture("hutang_detail_pembayaran_hp_terang") {
        Hutang(LightDagaraColors, sampleHutangUiState(HutangTab.PEMBAYARAN).copy(selectedPayment = sampleHutangPayments().first()))
    }

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun detailPembayaranHpGelap() = capture("hutang_detail_pembayaran_hp_gelap") {
        Hutang(DarkDagaraColors, sampleHutangUiState(HutangTab.PEMBAYARAN).copy(selectedPayment = sampleHutangPayments().first()))
    }

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun fabSpeedDialHpTerang() = capture("hutang_fab_speed_dial_hp_terang") {
        Hutang(LightDagaraColors, initialFabExpanded = true)
    }

    // Pembayaran belum pasti: isian terkunci, tombolnya Periksa lagi, dan daftar punya jalan kembali.
    private val uncertainBayar = sampleHutangBayarUiState().copy(isUncertain = true)

    private val uncertainList = sampleHutangUiState().copy(
        uncertainPayments = listOf(
            UncertainPaymentNotice(
                UncertainDebtPayment(DebtPayment(DebtPaymentType.SUPPLIER, "p-1", 1_250_000L, "transfer", "", "", listOf("n-1")), "k", 1L),
                "UD Sinar Abadi",
            )
        ),
    )

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun bayarBelumPastiHpTerang() = capture("hutang_bayar_belum_pasti_hp_terang") { Bayar(LightDagaraColors, uncertainBayar) }

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun bayarBelumPastiHpGelapOffline() = capture("hutang_bayar_belum_pasti_hp_gelap_offline") {
        Bayar(DarkDagaraColors, uncertainBayar.copy(isOnline = false))
    }

    @Test @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun bayarBelumPastiTabletTerang() = capture("hutang_bayar_belum_pasti_tablet_terang") { Bayar(LightDagaraColors, uncertainBayar) }

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun daftarBelumPastiHpTerang() = capture("hutang_daftar_belum_pasti_hp_terang") { Hutang(LightDagaraColors, uncertainList) }

    @Test @Config(qualifiers = "w820dp-h1180dp-night-mdpi")
    fun daftarBelumPastiTabletGelap() = capture("hutang_daftar_belum_pasti_tablet_gelap") { Hutang(DarkDagaraColors, uncertainList) }

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun batalkanTunaiHpTerang() {
        val payment = sampleHutangUiState(HutangTab.PEMBAYARAN).allPeriodPayments.first()
        composeRule.setContent { Hutang(LightDagaraColors, sampleHutangUiState(HutangTab.PEMBAYARAN).copy(cancel = SupplierCancelState(payment))) }
        composeRule.waitForIdle()
        captureScreenRoboImage(file = output("hutang_batalkan_hp_terang"), roborazziOptions = options)
    }
}
