package id.dagara.app.ui.dashboard.owner

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import id.dagara.app.data.local.database.CachedStoreConfig
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.data.model.CashTransactionItem
import id.dagara.app.data.model.RefundDisposition
import id.dagara.app.data.model.TransactionPaymentDetail
import id.dagara.app.data.model.TransactionRefundResult
import id.dagara.app.ui.cashier.transactions.CashierTransactionHistoryUiState
import id.dagara.app.ui.salestransactions.CetakStrukPreviewDialog
import id.dagara.app.ui.salestransactions.DeliveryOrderScreen
import id.dagara.app.ui.salestransactions.WhatsAppReceiptDialog
import id.dagara.app.ui.salestransactions.appendUniqueQuickInstruction
import id.dagara.app.ui.salestransactions.buildDeliveryItemsSummary
import id.dagara.app.ui.salestransactions.combineFleetAndDriver
import id.dagara.app.ui.salestransactions.formatDeliveryFeeDisplay
import id.dagara.app.ui.salestransactions.formatDeliveryNoteDateShort
import id.dagara.app.ui.salestransactions.formatRupiahThousandsInput
import id.dagara.app.ui.salestransactions.normalizeVehiclePlateInput
import id.dagara.app.ui.salestransactions.resolveDeliveryOrderAccess
import id.dagara.app.ui.salestransactions.resolveFleetAndDriverFromParsed
import id.dagara.app.ui.salestransactions.resolvePreviewAddressDisplay
import id.dagara.app.ui.salestransactions.resolvePreviewRecipientSignatureName
import id.dagara.app.ui.theme.TbterminalappTheme
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class OwnerDetailStrukBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun pureReceiptFormattersAndBreakdownMatchSpec() {
        // 11:32 UTC = 18:32 WIB, tanpa sufiks WIB
        assertEquals("23 Nov 2026, 18:32", formatOwnerReceiptDateTime("2026-11-23T11:32:00Z"))

        assertEquals(
            "Mohon kirim sore.",
            extractPlainReceiptNote(
                "Mohon kirim sore.\n[PENGIRIMAN] Ongkir: Rp 50.000 | Alamat: Jl. Mawar No. 3 | Supir: Jono | Telp: 08123 | Plat: B 1234 XY | Catatan: Masuk gang"
            )
        )
        assertNull(
            extractPlainReceiptNote(
                "[PENGIRIMAN] Ongkir: Rp 50.000 | Alamat: Jl. Mawar No. 3"
            )
        )

        val lunasBreakdown = resolveOwnerReceiptBreakdown(sampleReferenceReceiptLunas())
        assertEquals("Lunas", lunasBreakdown.statusStyle.label)
        assertEquals(BigDecimal("475000"), lunasBreakdown.grossSubtotal)
        assertEquals(BigDecimal("475000"), lunasBreakdown.total)
        assertEquals(BigDecimal("475000"), lunasBreakdown.paidAmount)
        assertEquals(BigDecimal.ZERO, lunasBreakdown.heroRemainingAmount)
        assertEquals(BigDecimal("500000"), lunasBreakdown.tenderedAmount)
        assertEquals(BigDecimal("25000"), lunasBreakdown.changeAmount)
        assertEquals("2 macam \u00B7 6 Pcs", lunasBreakdown.itemSummaryLabel)

        val dpBreakdown = resolveOwnerReceiptBreakdown(sampleReferenceReceiptHutang())
        assertEquals("DP", dpBreakdown.statusStyle.label)
        assertEquals(BigDecimal("2600000"), dpBreakdown.grossSubtotal)
        assertEquals(BigDecimal("50000"), dpBreakdown.noteDiscount)
        assertEquals(BigDecimal("1550000"), dpBreakdown.rawRemainingAmount)
        assertEquals(BigDecimal("1550000"), dpBreakdown.heroRemainingAmount)
        assertEquals("Mohon konfirmasi sebelum kirim sore.", dpBreakdown.plainNote)

        val voidedTx = sampleReferenceReceiptHutang().copy(status = "voided", voidReason = "Salah qty")
        val voidedBreakdown = resolveOwnerReceiptBreakdown(voidedTx)
        assertTrue(voidedBreakdown.statusStyle.isVoided)
        assertEquals("Batal / Void", voidedBreakdown.statusStyle.label)
        assertEquals(BigDecimal.ZERO, voidedBreakdown.heroRemainingAmount)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun phoneReferenceLunasReceiptDetailRendersAndTriggersCallbacks() {
        var backClicks = 0
        var copiedReceipt = ""
        var clickedCustomerId = ""
        var printClicks = 0
        var whatsappClicks = 0
        var pdfClicks = 0
        var deliveryClicks = 0
        var shareClicks = 0
        var voidClicks = 0
        var refundClicks = 0

        val sample = sampleReferenceReceiptLunas()
        composeRule.setContent {
            TbterminalappTheme {
                OwnerDetailStrukScreen(
                    transactionId = sample.id,
                    role = "OWNER",
                    uiState = CashierTransactionHistoryUiState(selectedTransaction = sample),
                    onBack = { backClicks++ },
                    onRetry = {},
                    onCopyReceiptNo = { copiedReceipt = it },
                    onCustomerClick = { clickedCustomerId = it },
                    onPrintClick = { printClicks++ },
                    onWhatsAppClick = { whatsappClicks++ },
                    onPrintPdfClick = { pdfClicks++ },
                    onDeliveryOrderClick = { deliveryClicks++ },
                    onShareClick = { shareClicks++ },
                    onShowPayDebt = {},
                    onShowVoid = { voidClicks++ },
                    onShowRefund = { refundClicks++ },
                    onNavSelect = {}
                )
            }
        }

        composeRule.onNodeWithText("Detail struk").assertIsDisplayed()
        val titleBounds = composeRule.onNodeWithText("Detail struk").getBoundsInRoot()
        assertTrue(titleBounds.top >= 24.dp)

        composeRule.onNodeWithTag("detail-receipt-status").assertTextEquals("Lunas")
        composeRule.onNodeWithTag("detail-receipt-number").assertTextEquals("TRX-20261123-0042")
        composeRule.onNodeWithTag("detail-receipt-total-amount").assertTextEquals("475.000")
        composeRule.onNodeWithTag("detail-receipt-paid").assertTextEquals("Rp 475 rb")
        composeRule.onNodeWithTag("detail-receipt-receivable").assertTextEquals("Rp 0")

        composeRule.onNodeWithTag("detail-receipt-customer", useUnmergedTree = true)
            .assertTextEquals("Pelanggan Contoh")
        composeRule.onNodeWithTag("detail-receipt-cashier").assertTextEquals("Rina Kasir")
        composeRule.onNodeWithTag("detail-receipt-date").assertTextEquals("23 Nov 2026, 18:32")
        composeRule.onNodeWithTag("detail-receipt-payment-method").assertTextEquals("Tunai")

        // Quick action strip and sticky print CTA must be immediately visible without scrolling
        composeRule.onNodeWithTag("receipt-action-print").assertIsDisplayed().performClick()
        assertEquals(1, printClicks)

        composeRule.onNodeWithTag("receipt-action-whatsapp").assertIsDisplayed().performClick()
        assertEquals(1, whatsappClicks)

        composeRule.onNodeWithTag("receipt-action-pdf").assertIsDisplayed().performClick()
        assertEquals(1, pdfClicks)

        composeRule.onNodeWithTag("receipt-action-delivery-order").assertIsDisplayed().performClick()
        assertEquals(1, deliveryClicks)

        composeRule.onNodeWithTag("receipt-action-share").assertIsDisplayed().performClick()
        assertEquals(1, shareClicks)

        // Top bar must stay clean without redundant overflow menu
        composeRule.onNodeWithTag("detail-receipt-more-btn").assertDoesNotExist()

        composeRule.onNodeWithTag("detail-receipt-copy-btn").assertIsDisplayed().performClick()
        assertEquals("TRX-20261123-0042", copiedReceipt)

        composeRule.onNodeWithTag("detail-receipt-item-0").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Semen Gresik 50kg").assertIsDisplayed()
        composeRule.onNodeWithText("5 Zak \u00D7 Rp 63.000").assertIsDisplayed()
        composeRule.onNodeWithTag("detail-receipt-item-1").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Cat Tembok Dulux 5kg").assertIsDisplayed()

        composeRule.onNodeWithTag("detail-receipt-summary-total").performScrollTo().assertTextEquals("Rp 475.000")
        composeRule.onAllNodesWithText("WIB", substring = true).assertCountEquals(0)
        composeRule.onNodeWithTag("receipt-action-pay-debt").assertDoesNotExist()

        composeRule.onNodeWithTag("detail-receipt-customer-row").performScrollTo().performClick()
        assertEquals("cust-1", clickedCustomerId)

        // Bottom correction section buttons trigger cleanly when scrolled to bottom
        composeRule.onNodeWithTag("receipt-action-void").performScrollTo().performClick()
        assertEquals(1, voidClicks)

        composeRule.onNodeWithTag("receipt-action-refund").performScrollTo().performClick()
        assertEquals(1, refundClicks)

        composeRule.onNodeWithTag("detail-receipt-back-btn").performScrollTo().performClick()
        assertEquals(1, backClicks)
    }

    @Test
    @Config(qualifiers = "w360dp-h800dp-mdpi")
    fun phoneDpReceiptWithDeliveryTaxDiscountsAndLargeFontRendersCleanly() {
        var payDebtClicks = 0
        val richReceipt = CashTransactionDetail(
            id = "trx-rich-1",
            receiptId = "TRX-20261120-0777",
            sessionId = "sess-9",
            customerId = "cust-9",
            customerName = "PT Konstruksi Nusantara Jaya Abadi",
            userId = "u-1",
            cashierName = "Andi Wijaya",
            paymentMethods = listOf("dp", "transfer"),
            payments = listOf(
                TransactionPaymentDetail(
                    id = "p-1",
                    method = "transfer",
                    amount = BigDecimal("1000000"),
                    reference = "BCA-4421",
                    paidAt = "2026-11-20T04:10:00Z"
                )
            ),
            type = "PENJUALAN",
            status = "dp",
            transactionDiscountAmount = BigDecimal("50000"),
            taxEnabled = true,
            taxMode = "EXCLUDE",
            taxRate = BigDecimal("11"),
            taxLabel = "PPN",
            taxableBase = BigDecimal("2000000"),
            taxAmount = BigDecimal("220000"),
            roundingAmount = BigDecimal("500"),
            total = BigDecimal("2270500"),
            paidAmount = BigDecimal("1000000"),
            amountTendered = BigDecimal.ZERO,
            changeAmount = BigDecimal.ZERO,
            createdAt = "2026-11-20T04:10:00Z",
            notes = "Harap hubungi mandor saat tiba.\n[PENGIRIMAN] Ongkir: Rp 100.000 | Alamat: Jl. Proyek Indah No. 8 | Supir: Bambang | Armada: Pick Up L300 | Telp: 0813999000 | Plat: B 9012 KA | Catatan: Turunkan di pintu timur",
            items = listOf(
                CashTransactionItem(
                    productId = "i-1",
                    productName = "Besi Beton Polos SNI 12mm Panjang 12m",
                    unitId = "u-btg",
                    unitName = "Batang",
                    quantity = BigDecimal("20"),
                    priceAtTransaction = BigDecimal("105000"),
                    subtotal = BigDecimal("2000000"),
                    note = "Potong 6m per batang"
                )
            )
        )

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 1.4f)
            ) {
                TbterminalappTheme {
                    OwnerDetailStrukScreen(
                        transactionId = richReceipt.id,
                        role = "OWNER",
                        uiState = CashierTransactionHistoryUiState(selectedTransaction = richReceipt),
                        onBack = {},
                        onRetry = {},
                        onCopyReceiptNo = {},
                        onCustomerClick = {},
                        onPrintClick = {},
                        onWhatsAppClick = {},
                        onPrintPdfClick = {},
                        onDeliveryOrderClick = {},
                        onShareClick = {},
                        onShowPayDebt = { payDebtClicks++ },
                        onShowVoid = {},
                        onShowRefund = {},
                        onNavSelect = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("detail-receipt-status").assertTextEquals("DP")
        composeRule.onNodeWithTag("receipt-action-pay-debt").assertIsDisplayed().performClick()
        assertEquals(1, payDebtClicks)

        composeRule.onNodeWithTag("detail-receipt-notes").performScrollTo()
            .assertTextEquals("Harap hubungi mandor saat tiba.")
        composeRule.onNodeWithText("Informasi pengiriman").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Jl. Proyek Indah No. 8").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Diskon -Rp 100.000").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Catatan: Potong 6m per batang").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Ongkos kirim").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("PPN 11%").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("detail-receipt-summary-remaining").performScrollTo()
            .assertTextEquals("Rp 1.270.500")
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun offlineModeDisablesServerActionsAndShowsBanner() {
        val sample = sampleReferenceReceiptHutang()
        composeRule.setContent {
            TbterminalappTheme {
                OwnerDetailStrukScreen(
                    transactionId = sample.id,
                    role = "OWNER",
                    uiState = CashierTransactionHistoryUiState(
                        selectedTransaction = sample,
                        isOfflineData = true,
                        isNetworkOffline = true,
                        offlineDataLabel = "Menampilkan data tersimpan (offline)"
                    ),
                    onBack = {},
                    onRetry = {},
                    onCopyReceiptNo = {},
                    onCustomerClick = {},
                    onPrintClick = {},
                    onWhatsAppClick = {},
                    onPrintPdfClick = {},
                    onDeliveryOrderClick = {},
                    onShareClick = {},
                    onShowPayDebt = {},
                    onShowVoid = {},
                    onShowRefund = {},
                    onNavSelect = {}
                )
            }
        }

        composeRule.onNodeWithTag("receipt-offline-label").assertIsDisplayed()
        composeRule.onNodeWithTag("receipt-server-actions-disabled-note").assertIsDisplayed()
        composeRule.onNodeWithTag("receipt-action-print").assertIsDisplayed().assertIsEnabled()
        composeRule.onNodeWithTag("receipt-action-pay-debt").assertIsDisplayed().assertIsNotEnabled()

        composeRule.onNodeWithTag("receipt-action-whatsapp").assertIsDisplayed().assertIsEnabled()
        composeRule.onNodeWithTag("receipt-action-pdf").assertIsDisplayed().assertIsEnabled()
        composeRule.onNodeWithTag("receipt-action-share").assertIsDisplayed().assertIsEnabled()

        composeRule.onNodeWithTag("receipt-action-void").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithTag("receipt-action-refund").performScrollTo().assertIsNotEnabled()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun voidedAndRefundedStatesHidePayDebtAndRenderDetails() {
        val voided = sampleReferenceReceiptHutang().copy(
            status = "voided",
            voidedAt = "2026-11-23T12:00:00Z",
            voidedByName = "Owner Toko",
            voidReason = "Salah pilih pelanggan"
        )
        val refund = TransactionRefundResult(
            refundId = "ref-1",
            refundNumber = "RF-20261123-01",
            transactionId = voided.id,
            status = "REFUNDED",
            transactionAmount = BigDecimal("2550000"),
            refundedAmount = BigDecimal("700000"),
            returnDisposition = RefundDisposition.RETURN_TO_STOCK,
            reason = "Barang tidak terpakai",
            createdAt = "2026-11-23T12:15:00Z",
            idempotentReplay = false
        )

        composeRule.setContent {
            TbterminalappTheme {
                OwnerDetailStrukScreen(
                    transactionId = voided.id,
                    role = "OWNER",
                    uiState = CashierTransactionHistoryUiState(
                        selectedTransaction = voided,
                        refundResult = refund
                    ),
                    onBack = {},
                    onRetry = {},
                    onCopyReceiptNo = {},
                    onCustomerClick = {},
                    onPrintClick = {},
                    onWhatsAppClick = {},
                    onPrintPdfClick = {},
                    onDeliveryOrderClick = {},
                    onShareClick = {},
                    onShowPayDebt = {},
                    onShowVoid = {},
                    onShowRefund = {},
                    onNavSelect = {}
                )
            }
        }

        composeRule.onNodeWithTag("detail-receipt-status").assertTextEquals("Batal / Void")
        composeRule.onNodeWithTag("detail-receipt-receivable").assertTextEquals("Rp 0")
        composeRule.onNodeWithText("Cetak struk void").assertIsDisplayed()
        composeRule.onNodeWithTag("receipt-action-pay-debt").assertDoesNotExist()
        composeRule.onNodeWithTag("receipt-action-void").assertDoesNotExist()
        composeRule.onNodeWithTag("receipt-action-refund").assertDoesNotExist()
        composeRule.onNodeWithTag("detail-receipt-void-reason").performScrollTo()
            .assertTextEquals("Salah pilih pelanggan")
        composeRule.onNodeWithTag("detail-receipt-refund-number").performScrollTo()
            .assertTextEquals("RF-20261123-01")
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun tabletLayoutAndErrorRetryWorkProperly() {
        var selectedNav: DashboardNavDestination? = null
        var retryClicks = 0

        composeRule.setContent {
            TbterminalappTheme {
                OwnerDetailStrukScreen(
                    transactionId = "trx-err-1",
                    role = "OWNER",
                    uiState = CashierTransactionHistoryUiState(
                        selectedTransaction = null,
                        isReceiptLoading = false,
                        errorMessage = "Struk tidak ditemukan."
                    ),
                    onBack = {},
                    onRetry = { retryClicks++ },
                    onCopyReceiptNo = {},
                    onCustomerClick = {},
                    onPrintClick = {},
                    onWhatsAppClick = {},
                    onPrintPdfClick = {},
                    onDeliveryOrderClick = {},
                    onShareClick = {},
                    onShowPayDebt = {},
                    onShowVoid = {},
                    onShowRefund = {},
                    onNavSelect = { selectedNav = it }
                )
            }
        }

        composeRule.onNodeWithText("Beranda").performClick()
        assertEquals(DashboardNavDestination.BERANDA, selectedNav)

        composeRule.onNodeWithTag("detail-receipt-error-block").assertIsDisplayed()
        composeRule.onNodeWithTag("receipt-action-print").assertDoesNotExist()
        composeRule.onNodeWithTag("detail-receipt-retry-btn").performClick()
        assertEquals(1, retryClicks)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun receiptModalsRenderAsBottomSheetsOnPhone() {
        var sentPhone: String? = null
        var waDismissed = 0

        composeRule.setContent {
            TbterminalappTheme {
                WhatsAppReceiptDialog(
                    transaction = sampleReferenceReceiptLunas(),
                    onDismissRequest = { waDismissed++ },
                    onSend = { sentPhone = it }
                )
            }
        }

        composeRule.onNodeWithTag("whatsapp-receipt-modal").assertIsDisplayed()
        composeRule.onNodeWithText("Kirim struk WhatsApp").assertIsDisplayed()
        composeRule.onNodeWithText("TRX-20261123-0042").assertIsDisplayed()
        composeRule.onNodeWithText("Rp 475.000").assertIsDisplayed()
        composeRule.onAllNodesWithText("Contoh", substring = true).assertCountEquals(0)
        composeRule.onNodeWithText("812-8472-9315").assertIsDisplayed()
        composeRule.onNodeWithText("Pilih Kontak WhatsApp").assertIsDisplayed()
        composeRule.onNodeWithText("Nomor WhatsApp").performTextInput("08123456789")
        composeRule.onNodeWithText("Kirim WhatsApp").performClick()
        assertEquals("08123456789", sentPhone)

        composeRule.onNodeWithContentDescription("Tutup").performClick()
        assertEquals(1, waDismissed)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun printPreviewAndDeliveryOrderModalsRenderAsBottomSheetsOnPhone() {
        val sample = sampleReferenceReceiptHutang()
        var previewDismissed = 0

        composeRule.setContent {
            CompositionLocalProvider(
                LocalStoreIdentity provides CachedStoreConfig(storeName = "TB Maju Jaya")
            ) {
                TbterminalappTheme {
                    CetakStrukPreviewDialog(
                        transaction = sample,
                        onDismiss = { previewDismissed++ }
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
    fun printPreviewLunasTunaiHidesRedundantPaidRowAndUsesWibTime() {
        val sample = sampleReferenceReceiptLunas()
        composeRule.setContent {
            CompositionLocalProvider(
                LocalStoreIdentity provides CachedStoreConfig(storeName = "TB Maju Jaya")
            ) {
                TbterminalappTheme {
                    CetakStrukPreviewDialog(
                        transaction = sample,
                        onDismiss = {}
                    )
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
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun deliveryOrderScreenSupportsTabsAndRoleAccessOnPhone() {
        val ownerAccess = resolveDeliveryOrderAccess("OWNER")
        assertTrue(ownerAccess.isAllowed)
        assertTrue(ownerAccess.isOwnerShell)

        val adminAccess = resolveDeliveryOrderAccess("ADMIN")
        assertFalse(adminAccess.isAllowed)
        assertFalse(adminAccess.isOwnerShell)

        val cashierAccess = resolveDeliveryOrderAccess("KASIR")
        assertTrue(cashierAccess.isAllowed)
        assertFalse(cashierAccess.isOwnerShell)

        assertFalse(resolveDeliveryOrderAccess("GUEST").isAllowed)

        var backClicks = 0
        composeRule.setContent {
            CompositionLocalProvider(
                LocalStoreIdentity provides CachedStoreConfig(storeName = "TB Maju Jaya")
            ) {
                TbterminalappTheme {
                    DeliveryOrderScreen(
                        transaction = sampleReferenceReceiptHutang(),
                        role = "KASIR",
                        onBack = { backClicks++ }
                    )
                }
            }
        }

        composeRule.onNodeWithTag("delivery-order-screen").assertIsDisplayed()
        composeRule.onNodeWithText("Surat jalan").assertIsDisplayed()
        composeRule.onNodeWithTag("delivery-order-header-customer").assertDoesNotExist()
        composeRule.onNodeWithTag("delivery-order-header-receipt").assertDoesNotExist()
        composeRule.onNodeWithTag("delivery-order-mode-dropdown").assertIsDisplayed()
        composeRule.onNodeWithText("Formulir").assertIsDisplayed()
        composeRule.onNodeWithText("Pratinjau").assertDoesNotExist()
        composeRule.onNodeWithText("Penerima").assertIsDisplayed()
        composeRule.onNodeWithTag("delivery-order-action-pdf").assertIsDisplayed()
        composeRule.onNodeWithTag("delivery-order-action-thermal").assertIsDisplayed()
        composeRule.onNodeWithTag("delivery-order-action-wa").assertIsDisplayed()

        composeRule.onNodeWithTag("delivery-field-phone").performScrollTo().performTextInput("081234567890")
        composeRule.onNodeWithText("Truk engkel").performScrollTo().performClick()
        composeRule.onNodeWithTag("delivery-fleet-truk-engkel").assertIsSelected()
        composeRule.onNodeWithTag("delivery-field-driver").performScrollTo().performTextInput("Pak Joko")
        composeRule.onNodeWithTag("delivery-field-plate").performScrollTo().performTextInput("b 1234 xy")
        composeRule.onNodeWithTag("delivery-field-fee").performScrollTo().performTextInput("50000")
        composeRule.onNodeWithTag("delivery-preset-0").performScrollTo().performClick()
        composeRule.onNodeWithTag("delivery-preset-0").performClick()

        composeRule.onNodeWithTag("delivery-order-mode-dropdown").performScrollTo().performClick()
        composeRule.onNodeWithTag("delivery-order-mode-selector-sheet").assertIsDisplayed()
        composeRule.onNodeWithText("Pilih tampilan").assertIsDisplayed()
        composeRule.onNodeWithTag("delivery-order-mode-form").assertIsDisplayed()
        composeRule.onNodeWithTag("delivery-order-mode-preview").performClick()
        composeRule.onNodeWithTag("delivery-order-mode-selector-sheet").assertDoesNotExist()
        composeRule.onNodeWithText("Pratinjau").assertIsDisplayed()
        composeRule.onNodeWithText("SURAT JALAN").assertIsDisplayed()
        composeRule.onNodeWithText("TB Maju Jaya").assertIsDisplayed()
        composeRule.onNodeWithText("TUJUAN PENGIRIMAN").assertIsDisplayed()
        composeRule.onNodeWithText("LOGISTIK & ARMADA").assertIsDisplayed()
        composeRule.onNodeWithText("*** SURAT JALAN / DELIVERY ORDER ***").assertDoesNotExist()
        composeRule.onNodeWithText("[✓]").assertDoesNotExist()
        composeRule.onNodeWithText("081234567890").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Truk engkel").performScrollTo().assertIsDisplayed()
        composeRule.onAllNodesWithText("Pak Joko").assertCountEquals(2)
        composeRule.onNodeWithText("B 1234 XY").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Rp 50.000").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Hubungi sebelum tiba").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Belum diisi").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Total muatan").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("2 jenis · 55 unit").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Barang diterima dalam kondisi baik dan lengkap.")
            .performScrollTo()
            .assertIsDisplayed()

        composeRule.onNodeWithTag("delivery-order-back-btn").performScrollTo().performClick()
        assertEquals(1, backClicks)
    }

    @Test
    fun deliveryOrderPureFormattersAndHelpersWorkProperly() {
        assertEquals("50.000", formatRupiahThousandsInput("50000"))
        assertEquals("1.250.000", formatRupiahThousandsInput("Rp 1250000"))
        assertEquals("", formatRupiahThousandsInput(""))
        assertEquals("Rp 50.000", formatDeliveryFeeDisplay("50000"))
        assertEquals("", formatDeliveryFeeDisplay("0"))

        assertEquals(
            "Hubungi sebelum tiba",
            appendUniqueQuickInstruction("", "Hubungi sebelum tiba")
        )
        assertEquals(
            "Hubungi sebelum tiba, Barang pecah belah",
            appendUniqueQuickInstruction("Hubungi sebelum tiba", "Barang pecah belah")
        )
        assertEquals(
            "Hubungi sebelum tiba, Barang pecah belah",
            appendUniqueQuickInstruction("Hubungi sebelum tiba, Barang pecah belah", "barang pecah belah")
        )

        assertEquals("B 1234 XX", normalizeVehiclePlateInput("b 1234 xx"))
        assertEquals("Truk engkel" to "Pak Joko", resolveFleetAndDriverFromParsed("Truk engkel · Pak Joko"))
        assertEquals("Pick-up toko" to "", resolveFleetAndDriverFromParsed("Mobil Pick-up Toko"))
        assertEquals("Truk engkel · Pak Joko", combineFleetAndDriver("Truk engkel", "Pak Joko"))
        assertEquals("Pick-up toko", combineFleetAndDriver("Pick-up toko", "   "))
        assertEquals("29 Nov 2026", formatDeliveryNoteDateShort("2026-11-29T07:15:00Z"))
        assertEquals("Diambil di toko" to false, resolvePreviewAddressDisplay("", "Ambil sendiri"))
        assertEquals("Belum diisi" to true, resolvePreviewAddressDisplay("", "Pick-up toko"))
        assertEquals("Jl. Merdeka" to false, resolvePreviewAddressDisplay("Jl. Merdeka", "Ambil sendiri"))
        assertEquals("", resolvePreviewRecipientSignatureName("", "Pelanggan Umum"))
        assertEquals("Budi Santoso", resolvePreviewRecipientSignatureName("", "Budi Santoso"))
        assertEquals("Pak Mandor", resolvePreviewRecipientSignatureName("Pak Mandor", "Pelanggan Umum"))
        assertEquals(
            "2 jenis · 55 unit",
            buildDeliveryItemsSummary(sampleReferenceReceiptHutang().items)
        )
        assertEquals(
            "2 jenis · 6 Sak",
            buildDeliveryItemsSummary(
                listOf(
                    CashTransactionItem(productId = "1", productName = "Semen A", unitId = "u-1", unitName = "Sak", quantity = BigDecimal("2"), priceAtTransaction = BigDecimal("60000"), subtotal = BigDecimal("120000")),
                    CashTransactionItem(productId = "2", productName = "Semen B", unitId = "u-2", unitName = "Sak", quantity = BigDecimal("4"), priceAtTransaction = BigDecimal("65000"), subtotal = BigDecimal("260000"))
                )
            )
        )
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun deliveryOrderPhoneHandlesLongValuesManyItemsAndLargeFontScale() {
        val manyItems = (1..12).map { index ->
            CashTransactionItem(
                productId = "p-$index",
                productName = "Besi Beton Ulir SNI 12mm Panjang 12 Meter Grade Industri #$index",
                unitId = "u-$index",
                unitName = "Batang",
                quantity = BigDecimal(index * 2),
                priceAtTransaction = BigDecimal("85000"),
                subtotal = BigDecimal(index * 170000)
            )
        }
        val tx = sampleReferenceReceiptHutang().copy(
            notes = "[PENGIRIMAN] Alamat: Jl. Raya Tambak Sawah Industri Blok C No. 128 Waru Sidoarjo | Armada: Truk engkel · Pak Slamet | Nopol: W 9876 ZZ | Ongkir: Rp 175.000 | Instruksi: Turunkan di samping proyek gudang utara sebelum jam 15.00 WIB",
            items = manyItems
        )

        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 1.4f)) {
                TbterminalappTheme {
                    DeliveryOrderScreen(
                        transaction = tx,
                        role = "OWNER",
                        showOwnerNavRail = true,
                        onBack = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("delivery-order-preview-doc").assertIsDisplayed()
        composeRule.onNodeWithTag("delivery-order-action-pdf").assertIsDisplayed().assertIsEnabled()
        composeRule.onNodeWithTag("delivery-order-action-thermal").assertIsDisplayed().assertIsEnabled()
        composeRule.onNodeWithTag("delivery-order-action-wa").assertIsDisplayed().assertIsEnabled()
        composeRule.onAllNodesWithText("Pak Slamet").assertCountEquals(2)
        composeRule.onNodeWithText("Rp 175.000").performScrollTo().assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun deliveryOrderScreenBlocksUnauthorizedRole() {
        var backClicks = 0
        composeRule.setContent {
            TbterminalappTheme {
                DeliveryOrderScreen(
                    transaction = sampleReferenceReceiptHutang(),
                    role = "GUEST",
                    onBack = { backClicks++ }
                )
            }
        }

        composeRule.onNodeWithTag("delivery-order-access-denied").assertIsDisplayed()
        composeRule.onNodeWithText("Akses Surat Jalan dibatasi").assertIsDisplayed()
        composeRule.onNodeWithText("Kembali").performClick()
        assertEquals(1, backClicks)
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun hostOpensPrintAndWhatsAppAndDeliveryPageFromDetailStrukOnTablet() {
        val sample = sampleReferenceReceiptLunas()
        composeRule.setContent {
            TbterminalappTheme {
                OwnerDetailStrukHost(
                    transactionId = sample.id,
                    role = "OWNER",
                    uiState = CashierTransactionHistoryUiState(selectedTransaction = sample),
                    onBack = {},
                    onRetry = {},
                    onCustomerClick = {},
                    onShowPayDebt = {},
                    onHidePayDebt = {},
                    onPayDebtAmountChanged = {},
                    onPayDebtMethodChanged = {},
                    onPayDebt = {},
                    onShowVoid = {},
                    onShowRefund = {},
                    onClearFeedback = {},
                    onNavSelect = {}
                )
            }
        }

        composeRule.onNodeWithTag("receipt-action-print").performClick()
        composeRule.onNodeWithTag("cetak-struk-preview-modal").assertIsDisplayed()
        composeRule.onNodeWithText("Tutup").performClick()
        composeRule.onNodeWithTag("cetak-struk-preview-modal").assertDoesNotExist()

        composeRule.onNodeWithTag("receipt-action-whatsapp").performClick()
        composeRule.onNodeWithTag("whatsapp-receipt-modal").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Tutup").performClick()
        composeRule.onNodeWithTag("whatsapp-receipt-modal").assertDoesNotExist()

        composeRule.onNodeWithTag("receipt-action-delivery-order").performClick()
        composeRule.onNodeWithTag("delivery-order-screen").assertIsDisplayed()
        composeRule.onNodeWithTag("delivery-order-tablet").assertIsDisplayed()
        composeRule.onNodeWithTag("delivery-order-header-customer").assertDoesNotExist()
        composeRule.onNodeWithTag("delivery-order-header-receipt").assertDoesNotExist()
        composeRule.onNodeWithTag("delivery-order-form").assertIsDisplayed()
        composeRule.onNodeWithTag("delivery-order-preview-doc").assertIsDisplayed()
        composeRule.onNodeWithText("SURAT JALAN").assertIsDisplayed()
        composeRule.onNodeWithTag("delivery-order-back-btn").performScrollTo().performClick()
        composeRule.onNodeWithTag("delivery-order-screen").assertDoesNotExist()
        composeRule.onNodeWithTag("detail-receipt-status").assertIsDisplayed()
    }
}
