package id.dagara.app.ui.transaksi.detail

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.data.model.PurchaseVoid
import id.dagara.app.data.model.RecountedProduct
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.transaksi.samplePurchaseDetailState
import java.io.File
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Perilaku dan tangkapan layar pembatalan nota: `app/build/roborazzi/nota_batal_*.png`. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class DetailNotaVoidScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val active = samplePurchaseDetailState(isUnpaid = true)
    private val voided = active.copy(
        purchase = active.purchase!!.copy(
            status = "VOIDED",
            void = PurchaseVoid(
                voidNumber = "VPO-20261222-001",
                reason = "Salah jumlah",
                voidedAt = "2026-12-22T09:00:00+07:00",
                voidedByName = "Hendra Wijaya",
                recountedProducts = listOf(RecountedProduct("prod-3", "Gula Pasir 1 kg")),
            ),
        ),
        status = "VOIDED",
    )
    private val justVoided = VoidPurchaseUiState(
        isJustVoided = true,
        stockAfter = mapOf("prod-1" to StockAfterVoid(BigDecimal("9"), "sak", 46_000)),
    )
    private val shortage = VoidPurchaseUiState(
        isOpen = true,
        reason = "Salah jumlah",
        error = VoidError.StockShort(listOf(VoidShortage("prod-1", BigDecimal("3.00"), BigDecimal("50.00")))),
    )

    private fun show(
        state: DetailNotaPembelianUiState,
        void: VoidPurchaseUiState = VoidPurchaseUiState(),
        actions: VoidPurchaseActions = VoidPurchaseActions(),
        colors: DagaraColorTokens = LightDagaraColors,
        canVoid: Boolean = true,
    ) = composeRule.setContent {
        DetailNotaPembelianScreen(
            state = state,
            canManagePayables = true,
            toastMessage = null,
            onBack = {},
            onRetry = {},
            onCopyInvoice = {},
            onSupplierClick = { _, _ -> },
            onPayDebtClick = { _, _ -> },
            canVoid = canVoid,
            void = void,
            voidActions = actions,
            colors = colors,
        )
    }

    private fun capture(name: String, isDialogShown: Boolean = false) {
        composeRule.waitForIdle()
        val node = if (isDialogShown) composeRule.onNode(isDialog()) else composeRule.onRoot()
        node.captureRoboImage(
            file = File("build/roborazzi/nota_batal_$name.png").apply { parentFile?.mkdirs() },
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
        )
    }

    @Test fun `tanpa izin tidak ada tombol batalkan`() {
        show(active, canVoid = false)
        composeRule.onNodeWithTag("detail-nota-void-btn").assertDoesNotExist()
    }

    @Test fun `konfirmasi menjelaskan akibat tanpa menjanjikan jumlah stok`() {
        show(active, VoidPurchaseUiState(isOpen = true))
        composeRule.onNodeWithText("Stok barang di nota ini akan disesuaikan", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Hutang Rp 3.000.000 ke PT Sumber Makmur dihapus.").assertIsDisplayed()
        composeRule.onNodeWithText("kas laci tidak berubah", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Laba dari penjualan yang sudah terjadi tidak berubah.").assertExists()
        composeRule.onNodeWithText("ditarik 50", substring = true).assertDoesNotExist()
        composeRule.onNodeWithTag("void-purchase-submit").assertIsNotEnabled()
        capture("konfirmasi_hp_terang", isDialogShown = true)
    }

    @Test fun `stok kurang menawarkan catat yang benar dulu`() {
        var opened = 0
        show(active, shortage, VoidPurchaseActions(onRecordCorrect = { opened++ }))
        composeRule.onNodeWithText("Beras Pandan Wangi 5 kg: stok 3 sak, perlu 50 sak", substring = true).assertIsDisplayed()
        capture("stok_kurang_hp_terang", isDialogShown = true)
        composeRule.onNodeWithTag("void-purchase-error-aksi").performClick()
        assertEquals(1, opened)
    }

    @Test fun `hutang terbayar menautkan ke hutang`() {
        var opened = 0
        val paid = VoidPurchaseUiState(isOpen = true, error = VoidError.HasPayments(BigDecimal("50000")))
        show(active, paid, VoidPurchaseActions(onOpenDebt = { opened++ }))
        composeRule.onNodeWithText("Sudah dibayar Rp 50.000", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Buka hutang").performClick()
        assertEquals(1, opened)
    }

    @Test fun `kunci terpakai menautkan ke notanya tanpa mengaku belum dibatalkan`() {
        var opened = 0
        show(active, VoidPurchaseUiState(isOpen = true, reason = "Salah jumlah", error = VoidError.CheckNote), VoidPurchaseActions(onOpenNote = { opened++ }))
        capture("periksa_nota_hp_terang", isDialogShown = true)
        composeRule.onNodeWithText("Periksa nota ini dulu").assertIsDisplayed()
        composeRule.onNodeWithText("Belum dibatalkan").assertDoesNotExist()
        composeRule.onNodeWithText("Lihat nota").performClick()
        assertEquals(1, opened)
    }

    @Test fun `belum pasti hanya bisa periksa lagi`() {
        var checked = 0
        val unknown = VoidPurchaseUiState(isOpen = true, reason = "Salah jumlah", phase = VoidPhase.UNCONFIRMED)
        show(active, unknown, VoidPurchaseActions(onCheckAgain = { checked++ }))
        composeRule.onNodeWithTag("void-purchase-submit").assertDoesNotExist()
        composeRule.onNodeWithTag("void-purchase-reason").assertIsNotEnabled()
        composeRule.onNodeWithTag("void-purchase-check").performClick()
        assertEquals(1, checked)
    }

    @Test fun `pengingat nota pengganti bisa dibatalkan atau ditutup`() {
        val clicks = mutableListOf<String>()
        show(
            active,
            VoidPurchaseUiState(replacementNumber = "PB-20261222-009"),
            VoidPurchaseActions(onOpen = { clicks += "batal" }, onDismissReminder = { clicks += "tutup" }),
        )
        composeRule.onNodeWithText("Sekarang batalkan nota ini").assertIsDisplayed()
        capture("pengingat_hp_terang")
        composeRule.onNodeWithTag("detail-nota-void-reminder-open").performClick()
        composeRule.onNodeWithTag("detail-nota-void-reminder-dismiss").performClick()
        assertEquals(listOf("batal", "tutup"), clicks)
    }

    @Test @Config(qualifiers = "w390dp-h1500dp-mdpi")
    fun `sesudah batal tampil hasil, opname, dan catat ulang`() {
        val adjusted = mutableListOf<String>()
        show(voided, justVoided, VoidPurchaseActions(onAdjustStock = { adjusted += it }))
        composeRule.onNodeWithText("Stok dikurangi 50 sak").assertExists()
        composeRule.onNodeWithText("Stok sekarang 9 sak · HPP Rp 46.000").assertExists()
        composeRule.onNodeWithText("Stok tidak diubah karena sudah diopname").assertExists()
        composeRule.onNodeWithTag("detail-nota-recounted").assertExists()
        composeRule.onNodeWithTag("detail-nota-pay-debt-btn").assertDoesNotExist()
        composeRule.onNodeWithTag("detail-nota-void-btn").assertDoesNotExist()
        composeRule.onNodeWithTag("detail-nota-record-again-btn").assertIsDisplayed()
        composeRule.onNodeWithTag("detail-nota-adjust-stock-prod-3").performScrollTo().performClick()
        assertEquals(listOf("prod-3"), adjusted)
        capture("hasil_hp_terang")
    }

    @Test @Config(qualifiers = "w390dp-h1500dp-night-mdpi")
    fun hasilHpGelap() = show(voided, justVoided, colors = DarkDagaraColors).also { capture("hasil_hp_gelap") }

    @Test @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun hasilTabletTerang() = show(voided, justVoided).also { capture("hasil_tablet_terang") }

    @Test @Config(qualifiers = "w820dp-h1180dp-night-mdpi")
    fun stokKurangTabletGelap() = show(active, shortage, colors = DarkDagaraColors).also { capture("stok_kurang_tablet_gelap", isDialogShown = true) }

    @Test @Config(qualifiers = "w390dp-h1300dp-mdpi")
    fun koreksiHpTerang() = show(active).also { capture("koreksi_hp_terang") }
}
