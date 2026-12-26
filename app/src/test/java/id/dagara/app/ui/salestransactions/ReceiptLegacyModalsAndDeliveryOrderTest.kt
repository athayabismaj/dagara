package id.dagara.app.ui.salestransactions

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import id.dagara.app.data.local.database.CachedStoreConfig
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionItem
import id.dagara.app.data.model.CreateManagerApprovalCommand
import id.dagara.app.data.model.ManagerApprovalGrant
import id.dagara.app.data.model.TransactionPaymentDetail
import id.dagara.app.data.remote.ApiResponse
import id.dagara.app.data.remote.NetworkResult
import id.dagara.app.data.repository.ApproverOption
import id.dagara.app.data.repository.ManagerApprovalRepository
import id.dagara.app.data.session.SessionUser
import id.dagara.app.ui.cashier.transactions.CashierTransactionHistoryUiState
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.transaksi.detail.DetailStrukRoute
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Menguji dialog `CetakStrukPreviewDialog` yang masih aktif serta pembukaan
 * WhatsApp, Cetak struk, dan Surat jalan baru dari `DetailStrukRoute`.
 *
 * Test `WhatsAppReceiptDialog` dan `DeliveryOrderScreen` lama sudah dihapus bersama komponennya
 * dan digantikan oleh `DocumentWhatsAppTest`, `SuratJalanBehaviorTest`, dan `SuratJalanPdfAndFormatterTest`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class ReceiptLegacyModalsAndDeliveryOrderTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun cetakStrukPreviewDialogRendersHutangDetailsOnPhone() {
        var previewDismissed = 0

        composeRule.setContent {
            CompositionLocalProvider(LocalStoreIdentity provides CachedStoreConfig(storeName = "TB Maju Jaya")) {
                DagaraTheme {
                    CetakStrukPreviewDialog(
                        transaction = sampleHutang(),
                        onDismiss = { previewDismissed++ },
                    )
                }
            }
        }

        composeRule.onNodeWithTag("cetak-struk-preview-modal").assertIsDisplayed()
        composeRule.onNodeWithText("Pratinjau Struk Kasir").assertIsDisplayed()
        composeRule.onNodeWithText("TB MAJU JAYA").assertIsDisplayed()
        composeRule.onNodeWithText("NO. TRANSAKSI").assertIsDisplayed()
        composeRule.onNodeWithText("22 Nov 2026, 16:41").assertIsDisplayed()
        composeRule.onNodeWithText("DAFTAR BARANG").assertIsDisplayed()
        composeRule.onNodeWithText("Total Kuantitas").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("TOTAL BELANJA").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Sudah Dibayar").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Sisa Tagihan / Hutang").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Simpan struk ini sebagai bukti transaksi yang sah.").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Cetak ke Printer Thermal").assertIsDisplayed()
        composeRule.onNodeWithText("Cetak PDF").assertDoesNotExist()
        composeRule.onNodeWithText("Bagikan WA").assertDoesNotExist()
        composeRule.onNodeWithText("Tutup").performClick()
        assertEquals(1, previewDismissed)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun cetakStrukPreviewDialogLunasTunaiHidesRedundantPaidRowAndUsesWibTime() {
        composeRule.setContent {
            CompositionLocalProvider(LocalStoreIdentity provides CachedStoreConfig(storeName = "TB Maju Jaya")) {
                DagaraTheme {
                    CetakStrukPreviewDialog(transaction = sampleLunas(), onDismiss = {})
                }
            }
        }

        composeRule.onNodeWithTag("cetak-struk-preview-modal").assertIsDisplayed()
        composeRule.onNodeWithText("TB MAJU JAYA").assertIsDisplayed()
        composeRule.onNodeWithText("23 Nov 2026, 18:32").assertIsDisplayed()
        composeRule.onNodeWithText("2 Jenis • 6 Pcs").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("TOTAL BELANJA").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Uang Diterima").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Kembalian").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Sudah Dibayar").assertDoesNotExist()
        composeRule.onNodeWithText("Dibayar").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun detailStrukRouteOpensPrintWhatsAppAndDeliveryOrderOnTablet() {
        val sample = sampleLunas()
        val approvalRepo = object : ManagerApprovalRepository {
            override suspend fun approvers(): NetworkResult<List<ApproverOption>> = NetworkResult.Success(emptyList())
            override suspend fun createApproval(
                command: CreateManagerApprovalCommand,
            ): NetworkResult<ApiResponse<ManagerApprovalGrant>> = error("unused")
        }
        composeRule.setContent {
            DagaraTheme {
                DetailStrukRoute(
                    sessionUser = SessionUser(userId = "u-owner", name = "Pemilik", role = "OWNER", isActive = true),
                    uiState = CashierTransactionHistoryUiState(selectedTransaction = sample),
                    managerApprovalRepository = approvalRepo,
                    onBack = {},
                    onRetry = {},
                    onShowVoid = {},
                    onHideVoid = {},
                    onVoidReasonChanged = {},
                    onSubmitVoid = {},
                    onShowRefund = {},
                    onHideRefund = {},
                    onRefundReasonChanged = {},
                    onRefundDispositionChanged = {},
                    onSubmitRefund = {},
                    onApprovalGranted = {},
                    onApprovalDismissed = {},
                    onClearFeedback = {},
                )
            }
        }

        composeRule.onNodeWithTag("detail-struk-print-btn").performClick()
        composeRule.onNodeWithTag("cetak-struk-preview-modal").assertIsDisplayed()
        composeRule.onNodeWithText("Tutup").performClick()
        composeRule.onNodeWithTag("cetak-struk-preview-modal").assertDoesNotExist()

        composeRule.onNodeWithTag("detail-struk-action-wa").performClick()
        composeRule.onNodeWithTag("doc-wa-sheet").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Tutup").performClick()
        composeRule.onNodeWithTag("doc-wa-sheet").assertDoesNotExist()

        composeRule.onNodeWithTag("detail-struk-action-sj").performClick()
        composeRule.onNodeWithTag("surat-jalan-screen").assertIsDisplayed()
        composeRule.onNodeWithTag("surat-jalan-tablet").assertIsDisplayed()
        composeRule.onNodeWithTag("surat-jalan-form").assertIsDisplayed()
        composeRule.onNodeWithTag("surat-jalan-preview-doc").assertIsDisplayed()
    }

    private fun sampleLunas() = CashTransactionDetail(
        id = "trx-owner-1",
        receiptId = "TRX-20261123-0042",
        sessionId = "sess-1",
        customerId = "cust-1",
        customerName = "Pelanggan Contoh",
        userId = "usr-kasir-1",
        cashierName = "Rina Kasir",
        paymentMethods = listOf("tunai"),
        payments = listOf(
            TransactionPaymentDetail("pay-1", "tunai", BigDecimal("475000"), paymentSource = "CHECKOUT", paidAt = "2026-11-23T11:32:00Z")
        ),
        type = "PENJUALAN",
        status = "completed",
        total = BigDecimal("475000"),
        paidAmount = BigDecimal("475000"),
        amountTendered = BigDecimal("500000"),
        changeAmount = BigDecimal("25000"),
        createdAt = "2026-11-23T11:32:00Z",
        items = listOf(
            CashTransactionItem("prod-1", "Semen Gresik 50kg", "u-zak", "Zak", BigDecimal("5"), BigDecimal("63000"), BigDecimal("315000")),
            CashTransactionItem("prod-2", "Cat Tembok Dulux 5kg", "u-galon", "Galon", BigDecimal("1"), BigDecimal("160000"), BigDecimal("160000")),
        ),
    )

    private fun sampleHutang() = CashTransactionDetail(
        id = "trx-owner-2",
        receiptId = "TRX-20261122-0019",
        sessionId = "sess-2",
        customerId = "cust-2",
        customerName = "CV Karya Mandiri",
        userId = "usr-kasir-2",
        cashierName = "Agus Pratama",
        paymentMethods = listOf("dp", "transfer"),
        payments = listOf(
            TransactionPaymentDetail("pay-2", "transfer", BigDecimal("1000000"), reference = "TRF-9981", paymentSource = "CHECKOUT", paidAt = "2026-11-22T09:41:00Z")
        ),
        type = "PENJUALAN",
        status = "dp",
        transactionDiscountAmount = BigDecimal("50000"),
        total = BigDecimal("2550000"),
        paidAmount = BigDecimal("1000000"),
        amountTendered = BigDecimal.ZERO,
        changeAmount = BigDecimal.ZERO,
        createdAt = "2026-11-22T09:41:00Z",
        notes = "Mohon konfirmasi sebelum kirim sore.",
        items = listOf(
            CashTransactionItem("prod-3", "Besi Beton Ulir 10mm", "u-btg", "Batang", BigDecimal("20"), BigDecimal("95000"), BigDecimal("1900000")),
            CashTransactionItem("prod-4", "Kawat Bendrat Roll", "u-kg", "Kg", BigDecimal("35"), BigDecimal("20000"), BigDecimal("700000")),
        ),
    )
}
