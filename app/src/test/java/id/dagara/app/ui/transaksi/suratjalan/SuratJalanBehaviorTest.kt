package id.dagara.app.ui.transaksi.suratjalan

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import id.dagara.app.data.local.document.DocumentSessionStore
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionItem
import id.dagara.app.data.model.DocumentBusinessProfile
import id.dagara.app.ui.theme.DagaraTheme
import java.math.BigDecimal
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class SuratJalanBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun setUp() {
        DocumentSessionStore.clearAllDrafts()
    }

    @After
    fun tearDown() {
        DocumentSessionStore.clearAllDrafts()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun tabsAreVisible_loadingChecklistWorks_andAmbilSendiriHidesFieldsEvenAfterFilling() {
        var printedPdf: SuratJalanData? = null
        composeRule.setContent {
            DagaraTheme {
                SuratJalanScreen(
                    transaction = sampleTx(),
                    profile = sampleProfile(),
                    tenantId = "tenant-a",
                    onBack = {},
                    onPrintPdfOverride = { printedPdf = it },
                )
            }
        }

        // Tab Formulir | Pratinjau selalu terlihat.
        composeRule.onNodeWithTag("surat-jalan-tabs").assertIsDisplayed()
        composeRule.onNodeWithTag("surat-jalan-tab-form").assertIsDisplayed()
        composeRule.onNodeWithTag("surat-jalan-tab-preview").assertIsDisplayed()

        // Isi semua kolom termasuk alamat, sopir, nopol, dan ongkos kirim.
        composeRule.onNodeWithTag("sj-field-address").performScrollTo().performTextInput("Jl. Merdeka No. 10")
        composeRule.onNodeWithTag("sj-field-driver").performScrollTo().performTextInput("Pak Joko")
        composeRule.onNodeWithTag("sj-field-plate").performScrollTo().performTextInput("b 1234 xy")
        composeRule.onNodeWithTag("sj-field-fee").performScrollTo().performTextInput("50000")
        composeRule.onNodeWithTag("sj-preset-0").performScrollTo().performClick()
        composeRule.onNodeWithTag("sj-preset-0").assertIsNotEnabled()

        // Sebelum memilih Ambil sendiri, baris Ongkos kirim Rp 50.000 tampil di bagian Armada pada pratinjau.
        composeRule.onNodeWithTag("surat-jalan-tab-preview").performClick()
        composeRule.onNodeWithText("Ongkos kirim").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Rp 50.000").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("surat-jalan-tab-form").performClick()

        // Pilih Ambil sendiri -> alamat, sopir, nopol, ongkos kirim hilang & label instruksi jadi Catatan.
        composeRule.onNodeWithTag("sj-fleet-ambil-sendiri").performScrollTo().performClick()
        composeRule.onNodeWithTag("sj-field-address").assertDoesNotExist()
        composeRule.onNodeWithTag("sj-field-driver").assertDoesNotExist()
        composeRule.onNodeWithTag("sj-field-plate").assertDoesNotExist()
        composeRule.onNodeWithTag("sj-field-fee").assertDoesNotExist()
        composeRule.onNodeWithText("Catatan").performScrollTo().assertIsDisplayed()

        // Pindah ke tab Pratinjau: tidak boleh memuat data lama yang disembunyikan atau angka rupiah.
        composeRule.onNodeWithTag("surat-jalan-tab-preview").performClick()
        composeRule.onNodeWithTag("surat-jalan-preview-doc").assertIsDisplayed()
        composeRule.onAllNodesWithText("Jl. Merdeka No. 10", substring = true).fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
        composeRule.onAllNodesWithText("Pak Joko", substring = true).fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
        composeRule.onAllNodesWithText("B 1234 XY", substring = true).fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
        composeRule.onAllNodesWithText("50.000", substring = true).fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
        composeRule.onAllNodesWithText("790.000", substring = true).fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
        composeRule.onAllNodesWithText("65.000", substring = true).fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }

        // Centang barang saat dimuat.
        composeRule.onNodeWithText("Centang saat dimuat").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("sj-item-check-0").performScrollTo().performClick()
        composeRule.onNodeWithText("1 dari 2 dicek").performScrollTo().assertIsDisplayed()

        // Total muatan tidak menjumlahkan satuan berbeda.
        composeRule.onNodeWithText("2 macam · 2,5 m³, 2 zak").performScrollTo().assertIsDisplayed()

        // Ambil sendiri tetap boleh dicetak tanpa alamat.
        composeRule.onNodeWithTag("sj-action-pdf").performClick()
        assertNotNull(printedPdf)
        assertTrue(printedPdf!!.isSelfPickup)
        assertEquals("", printedPdf!!.address)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun printWithoutAddress_blocksPdfAndThermal_switchesToForm_butWhatsAppStillOpens() {
        var pdfCount = 0
        var thermalCount = 0
        composeRule.setContent {
            DagaraTheme {
                SuratJalanScreen(
                    transaction = sampleTx(),
                    profile = sampleProfile(),
                    tenantId = "tenant-a",
                    initialTab = 1,
                    onBack = {},
                    onPrintPdfOverride = { pdfCount++ },
                    onPrintThermalOverride = { thermalCount++ },
                )
            }
        }

        // Mulai di Pratinjau tanpa alamat -> tekan Cetak PDF harus kembali ke Formulir + tampil pesan.
        composeRule.onNodeWithTag("sj-action-pdf").performClick()
        assertEquals(0, pdfCount)
        composeRule.onNodeWithTag("surat-jalan-form").assertIsDisplayed()
        composeRule.onNodeWithText(SURAT_JALAN_MISSING_ADDRESS_MESSAGE).assertIsDisplayed()

        // Thermal juga ditahan.
        composeRule.onNodeWithTag("surat-jalan-tab-preview").performClick()
        composeRule.onNodeWithTag("sj-action-thermal").performClick()
        assertEquals(0, thermalCount)
        composeRule.onNodeWithTag("surat-jalan-form").assertIsDisplayed()

        // WhatsApp tetap membuka lembar kirim berjudul "Kirim surat jalan".
        composeRule.onNodeWithTag("sj-action-wa").performClick()
        composeRule.onNodeWithTag("doc-wa-sheet").assertIsDisplayed()
        composeRule.onNodeWithText("Kirim surat jalan").assertIsDisplayed()
        composeRule.onNodeWithText("2 macam · 2,5 m³, 2 zak").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun voidedReceipt_disablesActionsAndShowsReason() {
        composeRule.setContent {
            DagaraTheme {
                SuratJalanScreen(
                    transaction = sampleTx(status = "VOIDED"),
                    profile = sampleProfile(),
                    tenantId = "tenant-a",
                    onBack = {},
                )
            }
        }
        composeRule.onNodeWithTag("surat-jalan-blocked-banner").assertIsDisplayed()
        composeRule.onNodeWithText(SURAT_JALAN_VOIDED_REASON).assertIsDisplayed()
        composeRule.onNodeWithTag("sj-action-pdf").assertIsNotEnabled()
        composeRule.onNodeWithTag("sj-action-thermal").assertIsNotEnabled()
        composeRule.onNodeWithTag("sj-action-wa").assertIsNotEnabled()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun refundedReceipt_disablesActionsAndShowsReason() {
        composeRule.setContent {
            DagaraTheme {
                SuratJalanScreen(
                    transaction = sampleTx(status = "REFUNDED"),
                    profile = sampleProfile(),
                    tenantId = "tenant-a",
                    onBack = {},
                )
            }
        }
        composeRule.onNodeWithTag("surat-jalan-blocked-banner").assertIsDisplayed()
        composeRule.onNodeWithText(SURAT_JALAN_REFUNDED_REASON).assertIsDisplayed()
        composeRule.onNodeWithTag("sj-action-pdf").assertIsNotEnabled()
        composeRule.onNodeWithTag("sj-action-thermal").assertIsNotEnabled()
        composeRule.onNodeWithTag("sj-action-wa").assertIsNotEnabled()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun draftSurvivesRecreationAndTabSwitch() {
        var tick by mutableStateOf(0)
        composeRule.setContent {
            DagaraTheme {
                if (tick % 2 == 0) {
                    SuratJalanScreen(
                        transaction = sampleTx(),
                        profile = sampleProfile(),
                        tenantId = "tenant-a",
                        onBack = {},
                    )
                }
            }
        }

        composeRule.onNodeWithTag("sj-field-driver").performScrollTo().performTextInput("Pak Slamet")
        composeRule.onNodeWithTag("surat-jalan-tab-preview").performClick()
        composeRule.onAllNodesWithText("Pak Slamet").assertCountEquals(2)

        // Simulasikan recreations (mis. rotasi layar).
        tick = 1
        composeRule.waitForIdle()
        tick = 2
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("surat-jalan-tab-preview").performClick()
        composeRule.onAllNodesWithText("Pak Slamet").assertCountEquals(2)
        composeRule.onNodeWithTag("sj-action-pdf").assertIsEnabled()
    }

    private fun sampleProfile() = DocumentBusinessProfile(
        storeName = "TB Maju Jaya",
        branchLabel = "Cabang Barat",
        fleetOptions = listOf("Pick-up toko", "Truk engkel"),
        driverInstructions = listOf("Hubungi sebelum tiba", "Barang mudah pecah"),
    )

    private fun sampleTx(status: String = "COMPLETED") = CashTransactionDetail(
        id = "tx-sj-ui",
        receiptId = "TRX-22122026-01-010",
        sessionId = "ses-1",
        customerId = "cust-1",
        customerName = "Budi Santoso",
        cashierName = "Rina",
        paymentMethods = listOf("CASH"),
        type = "SALE",
        status = status,
        grossSubtotal = BigDecimal("790000"),
        totalDiscountAmount = BigDecimal.ZERO,
        total = BigDecimal("790000"),
        paidAmount = BigDecimal("790000"),
        amountTendered = BigDecimal("800000"),
        changeAmount = BigDecimal("10000"),
        createdAt = "2026-12-22T02:15:00Z",
        items = listOf(
            CashTransactionItem("p1", "Pasir Beton", "u1", "m³", BigDecimal("2.5"), BigDecimal("250000"), BigDecimal("625000")),
            CashTransactionItem("p2", "Semen Gresik", "u2", "zak", BigDecimal("2"), BigDecimal("65000"), BigDecimal("130000")),
        ),
    )
}
