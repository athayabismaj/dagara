package id.dagara.app.ui.salestransactions

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import id.dagara.app.data.local.database.CachedStoreConfig
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionItem
import id.dagara.app.data.model.ManagerApprovalGrant
import id.dagara.app.data.model.TransactionPaymentDetail
import id.dagara.app.data.remote.ApiResponse
import id.dagara.app.data.remote.NetworkResult
import id.dagara.app.data.model.CreateManagerApprovalCommand
import id.dagara.app.data.repository.ManagerApprovalRepository
import id.dagara.app.data.session.SessionUser
import id.dagara.app.ui.cashier.transactions.CashierTransactionHistoryUiState
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.transaksi.detail.DetailStrukRoute
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Pengganti test aktif dari `OwnerDetailStrukBehaviorTest` yang menguji alur lama T3
 * (WhatsApp, Cetak struk preview, Surat jalan) serta pembukaannya dari `DetailStrukRoute` baru.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class ReceiptLegacyModalsAndDeliveryOrderTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun whatsAppReceiptDialogRendersAndSendsPhoneOnPhone() {
        var sentPhone: String? = null
        var waDismissed = 0

        composeRule.setContent {
            DagaraTheme {
                WhatsAppReceiptDialog(
                    transaction = sampleLunas(),
                    onDismissRequest = { waDismissed++ },
                    onSend = { sentPhone = it },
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
            CompositionLocalProvider(LocalStoreIdentity provides CachedStoreConfig(storeName = "TB Maju Jaya")) {
                DagaraTheme {
                    DeliveryOrderScreen(
                        transaction = sampleHutang(),
                        role = "KASIR",
                        onBack = { backClicks++ },
                    )
                }
            }
        }

        composeRule.onNodeWithTag("delivery-order-screen").assertIsDisplayed()
        composeRule.onNodeWithText("Surat jalan").assertIsDisplayed()
        composeRule.onNodeWithTag("delivery-order-mode-dropdown").assertIsDisplayed()
        composeRule.onNodeWithText("Formulir").assertIsDisplayed()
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
        composeRule.onNodeWithTag("delivery-order-mode-preview").performClick()
        composeRule.onNodeWithText("Pratinjau").assertIsDisplayed()
        composeRule.onNodeWithText("SURAT JALAN").assertIsDisplayed()
        composeRule.onNodeWithText("TB Maju Jaya").assertIsDisplayed()
        composeRule.onNodeWithText("081234567890").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Truk engkel").performScrollTo().assertIsDisplayed()
        composeRule.onAllNodesWithText("Pak Joko").assertCountEquals(2)
        composeRule.onNodeWithText("B 1234 XY").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Rp 50.000").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Hubungi sebelum tiba").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("2 jenis · 55 unit").performScrollTo().assertIsDisplayed()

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
        assertEquals("Hubungi sebelum tiba", appendUniqueQuickInstruction("", "Hubungi sebelum tiba"))
        assertEquals(
            "Hubungi sebelum tiba, Barang pecah belah",
            appendUniqueQuickInstruction("Hubungi sebelum tiba", "Barang pecah belah"),
        )
        assertEquals(
            "Hubungi sebelum tiba, Barang pecah belah",
            appendUniqueQuickInstruction("Hubungi sebelum tiba, Barang pecah belah", "barang pecah belah"),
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
        assertEquals("2 jenis · 55 unit", buildDeliveryItemsSummary(sampleHutang().items))
        assertEquals(
            "2 jenis · 6 Sak",
            buildDeliveryItemsSummary(
                listOf(
                    CashTransactionItem("1", "Semen A", "u-1", "Sak", BigDecimal("2"), BigDecimal("60000"), BigDecimal("120000")),
                    CashTransactionItem("2", "Semen B", "u-2", "Sak", BigDecimal("4"), BigDecimal("65000"), BigDecimal("260000")),
                )
            ),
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
                subtotal = BigDecimal(index * 170000),
            )
        }
        val tx = sampleHutang().copy(
            notes = "[PENGIRIMAN] Alamat: Jl. Raya Tambak Sawah Industri Blok C No. 128 Waru Sidoarjo | Armada: Truk engkel · Pak Slamet | Nopol: W 9876 ZZ | Ongkir: Rp 175.000 | Instruksi: Turunkan di samping proyek gudang utara sebelum jam 15.00 WIB",
            items = manyItems,
        )

        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 1.4f)) {
                DagaraTheme {
                    DeliveryOrderScreen(transaction = tx, role = "OWNER", showOwnerNavRail = true, onBack = {})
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
            DagaraTheme {
                DeliveryOrderScreen(transaction = sampleHutang(), role = "GUEST", onBack = { backClicks++ })
            }
        }

        composeRule.onNodeWithTag("delivery-order-access-denied").assertIsDisplayed()
        composeRule.onNodeWithText("Akses Surat Jalan dibatasi").assertIsDisplayed()
        composeRule.onNodeWithText("Kembali").performClick()
        assertEquals(1, backClicks)
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun detailStrukRouteOpensPrintWhatsAppAndDeliveryOrderOnTablet() {
        val sample = sampleLunas()
        val approvalRepo = object : ManagerApprovalRepository {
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
        composeRule.onNodeWithTag("whatsapp-receipt-modal").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Tutup").performClick()
        composeRule.onNodeWithTag("whatsapp-receipt-modal").assertDoesNotExist()

        composeRule.onNodeWithTag("detail-struk-action-sj").performClick()
        composeRule.onNodeWithTag("delivery-order-screen").assertIsDisplayed()
        composeRule.onNodeWithTag("delivery-order-tablet").assertIsDisplayed()
        composeRule.onNodeWithTag("delivery-order-form").assertIsDisplayed()
        composeRule.onNodeWithTag("delivery-order-preview-doc").assertIsDisplayed()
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
