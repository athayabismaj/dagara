package id.dagara.app.ui.piutang.batal

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureScreenRoboImage
import id.dagara.app.data.payments.InstallmentCancellation
import id.dagara.app.data.payments.UncertainInstallmentCancellation
import id.dagara.app.ui.piutang.PiutangScreen
import id.dagara.app.ui.piutang.PiutangTab
import id.dagara.app.ui.piutang.batal.CancelTestServer.Companion.cashPayment
import id.dagara.app.ui.piutang.components.PiutangCancelPaymentDialog
import id.dagara.app.ui.piutang.samplePiutangPayments
import id.dagara.app.ui.piutang.samplePiutangUiState
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class BatalCicilanScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private val sari = OpenDrawer("s-sari", "Sari", "Toko Pusat · KSR-01", 300_000)
    private val andi = OpenDrawer("s-andi", "Andi", "Cabang Timur · KSR-02", 50_000)
    private val chosen = mutableListOf<CashSource>()
    private val confirmed = mutableListOf<String>()
    private var checks = 0

    private fun cash(receiver: String, selected: CashSource? = null, vararg drawers: OpenDrawer = arrayOf(sari, andi)) =
        CashSourceState(200_000, receiver, isLoading = false, drawers = drawers.toList(), selected = selected)

    private fun show(cash: CashSourceState?, colors: DagaraColorTokens = LightDagaraColors, change: (InstallmentCancelState) -> InstallmentCancelState = { it }) {
        composeRule.setContent {
            PiutangCancelPaymentDialog(
                state = change(InstallmentCancelState(cashPayment("s-sari"), cash)), colors = colors,
                onDismiss = {}, onConfirm = { confirmed += it }, onChooseSource = { chosen += it }, onReloadSources = {}, onCheckAgain = { checks++ },
            )
        }
    }

    private fun capture(name: String) {
        composeRule.waitForIdle()
        captureScreenRoboImage(File("build/roborazzi/pemilik_batal_cicilan_$name.png"), roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
    }

    @Test fun `shift penerima ditutup harus memilih dulu`() {
        show(cash("s-tutup"))
        composeRule.onNodeWithTag("piutang-cancel-reason-input").performTextInput("Salah nominal")
        composeRule.onNodeWithTag("piutang-cancel-confirm-btn").performClick()
        assertTrue("belum ada pilihan", confirmed.isEmpty())
        capture("pilih_hp_terang")
        composeRule.onNodeWithTag("piutang-batal-laci-0").assertIsNotSelected().performClick()
        composeRule.onNodeWithTag("piutang-batal-laci-1").assertIsNotEnabled()
        composeRule.onNodeWithText("Bukan dari laci").performClick()
        assertEquals(listOf(CashSource.Drawer("s-sari"), CashSource.Outside), chosen)
    }

    @Test fun `bukan dari laci diberi peringatan`() {
        show(cash("s-tutup", CashSource.Outside), DarkDagaraColors)
        capture("bukan_dari_laci_hp_gelap")
        composeRule.onNodeWithTag("piutang-batal-peringatan", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test fun `shift penerima terbuka tidak menawarkan bukan dari laci`() {
        show(cash("s-sari", CashSource.Drawer("s-sari")))
        composeRule.onNodeWithText("Bukan dari laci").assertDoesNotExist()
        composeRule.onNodeWithTag("piutang-cancel-reason-input").performTextInput("Salah nominal")
        composeRule.onNodeWithTag("piutang-cancel-confirm-btn").performClick()
        assertEquals(listOf("Salah nominal"), confirmed)
        capture("shift_penerima_hp_terang")
    }

    @Test @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun `belum pasti hanya bisa diperiksa`() {
        show(cash("s-tutup")) {
            it.copy(uncertain = UncertainInstallmentCancellation(InstallmentCancellation("p-1", "Pak Budi", 200_000, "Salah nominal", "s-sari", "Sari", true), "k", 1))
        }
        composeRule.onNodeWithTag("piutang-cancel-reason-input").assertDoesNotExist()
        composeRule.onNodeWithTag("piutang-batal-laci-0").assertDoesNotExist()
        composeRule.onNodeWithText("Periksa lagi").performClick()
        assertEquals(1, checks)
        assertTrue(confirmed.isEmpty())
        capture("belum_pasti_tablet_terang")
    }

    @Test fun `huruf besar dan banyak shift tetap bisa dijangkau`() {
        RuntimeEnvironment.setFontScale(2f)
        show(cash("s-tutup", null, *(1..8).map { sari.copy(sessionId = "s-$it", cashierName = "Kasir $it") }.toTypedArray()))
        composeRule.onNodeWithTag("piutang-cancel-back-btn").assertIsDisplayed()
        composeRule.onNodeWithTag("piutang-batal-laci-8").performScrollTo().assertIsDisplayed().assertIsEnabled()
        composeRule.onNodeWithTag("piutang-cancel-reason-input").performScrollTo().assertIsDisplayed()
        capture("huruf_besar_hp_terang")
    }

    @Test fun `daftar menandai uang yang bukan dari laci dan pembatalan yang belum pasti`() {
        val cancelled = cashPayment("s-tutup").copy(isReversed = true)
        val opened = mutableListOf<String>()
        val notice = UncertainInstallmentCancellation(InstallmentCancellation("p-9", "Bu Rina", 150_000, "Salah nominal", isCash = true), "k", 1)
        composeRule.setContent {
            PiutangScreen(
                state = samplePiutangUiState(PiutangTab.PEMBAYARAN).copy(
                    allPeriodPayments = listOf(cancelled) + samplePiutangPayments(), outsideDrawerIds = setOf(cancelled.id), uncertainCancellations = listOf(notice),
                ),
                onBack = {}, onSelectTab = {}, onOpenSearch = {}, onCloseSearch = {}, onQueryChange = {},
                onApplyTagihanFilter = {}, onRemoveTagihanChip = {}, onResetTagihanFilter = {},
                onApplyPaymentFilter = {}, onRemovePaymentChip = {}, onResetPaymentFilter = {}, onShowAllPaymentDates = {},
                onRetryAging = {}, onCustomerClick = {}, onPaymentClick = {}, onClosePaymentDetail = {},
                onRequestCancelPayment = {}, onDismissCancelDialog = {}, onConfirmCancelPayment = {},
                onPrintPaymentReceipt = {}, onOpenQuickBill = {}, onCloseQuickBill = {}, onLoadQuickBillCustomer = {},
                onAddAdjustment = {}, onAddOpeningBalance = {}, onShowFeedback = {}, onDismissFeedback = {},
                onOpenUncertainCancellation = { opened += it }, colors = LightDagaraColors,
            )
        }
        capture("daftar_hp_terang")
        composeRule.onNodeWithText("Uang kembali bukan dari laci", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Buka pembatalan").performClick()
        assertEquals(listOf("p-9"), opened)
    }
}
