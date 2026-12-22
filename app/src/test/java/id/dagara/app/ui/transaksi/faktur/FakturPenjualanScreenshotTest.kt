package id.dagara.app.ui.transaksi.faktur

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionItem
import id.dagara.app.data.model.DocumentBusinessProfile
import id.dagara.app.data.remote.dto.ReceiptBankAccountDto
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import java.io.File
import java.math.BigDecimal
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class FakturPenjualanScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val options = RoborazziOptions(taskType = RoborazziTaskType.Record)

    private fun output(name: String) = File("build/roborazzi/$name.png").apply { parentFile?.mkdirs() }

    private fun capture(name: String, content: @Composable () -> Unit) {
        composeRule.setContent(content)
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(file = output(name), roborazziOptions = options)
    }

    private fun sampleData(): InvoiceA5Data {
        val tx = CashTransactionDetail(
            id = "tx-1",
            receiptId = "TRX-22122026-01-002",
            sessionId = "ses-1",
            customerId = "cust-1",
            customerName = "CV Karya Mandiri",
            cashierName = "Rina",
            paymentMethods = listOf("TEMPO"),
            type = "SALE",
            status = "COMPLETED",
            grossSubtotal = BigDecimal("6960000"),
            totalDiscountAmount = BigDecimal.ZERO,
            total = BigDecimal("6960000"),
            paidAmount = BigDecimal("1500000"),
            amountTendered = BigDecimal.ZERO,
            changeAmount = BigDecimal.ZERO,
            createdAt = "2026-12-22T02:15:00Z",
            receivableId = "rec-1",
            receivableRemainingAmount = BigDecimal("3460000"),
            items = listOf(
                CashTransactionItem("p1", "Besi Beton Polos 10mm", "u1", "btg", BigDecimal("40"), BigDecimal("72000"), BigDecimal("2880000")),
                CashTransactionItem("p2", "Bata Ringan 10cm", "u2", "m3", BigDecimal("6"), BigDecimal("680000"), BigDecimal("4080000")),
            ),
        )
        val profile = DocumentBusinessProfile(
            storeName = "TB Maju Jaya",
            branchLabel = "Cabang Barat",
            address = "Jl. Raya Kebayoran No. 88, Jakarta Selatan",
            phone = "0812-3456-7890",
            bankAccounts = listOf(
                ReceiptBankAccountDto("b1", "BCA", "1234567890", "PT Maju Jaya", 1),
            ),
            invoiceTerms = listOf(
                "Barang yang sudah dibeli dapat ditukar maksimal 3 hari.",
                "Klaim kekurangan barang maksimal 1x24 jam sejak diterima.",
            ),
            invoiceFooter = "Terima kasih telah berbelanja di TB Maju Jaya.",
        )
        return buildInvoiceA5Data(tx, profile, printedAtText = "22 Des 2026, 17.45")
    }

    @Composable
    private fun Preview(colors: DagaraColorTokens) {
        FakturPenjualanScreen(
            data = sampleData(),
            onBack = {},
            onSharePdf = {},
            onPrintPdf = {},
            colors = colors,
        )
    }

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun fakturA5HpTerang() = capture("t2_faktur_a5_hp_terang") { Preview(LightDagaraColors) }

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun fakturA5HpGelap() = capture("t2_faktur_a5_hp_gelap") { Preview(DarkDagaraColors) }

    @Test @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun fakturA5TabletTerang() = capture("t2_faktur_a5_tablet_terang") { Preview(LightDagaraColors) }
}
