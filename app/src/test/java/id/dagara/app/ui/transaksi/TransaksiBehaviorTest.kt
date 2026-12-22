package id.dagara.app.ui.transaksi

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import id.dagara.app.ui.keuangan.shared.KeuanganPeriodPreset
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.transaksi.components.FilterPreviewState
import id.dagara.app.ui.transaksi.components.PurchaseHistoryFilterSheet
import id.dagara.app.ui.transaksi.components.SalesHistoryFilterSheet
import id.dagara.app.ui.transaksi.components.TransaksiPeriodeSheet
import id.dagara.app.ui.transaksi.detail.DetailNotaPembelianScreen
import id.dagara.app.ui.transaksi.detail.DetailStrukScreen
import id.dagara.app.ui.transaksi.riwayat.RiwayatPembelianScreen
import id.dagara.app.ui.transaksi.riwayat.RiwayatPenjualanScreen
import org.junit.Assert.assertEquals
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
class TransaksiBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun transaksiScreenTabsEyeToggleOfflineHidingAndBarangMasukFab() {
        var state by mutableStateOf(sampleTransaksiState(TransaksiTab.PENJUALAN))
        var barangMasukClicked = false

        composeRule.setContent {
            TransaksiScreen(
                state = state,
                onSelectTab = { state = state.copy(selectedTab = it) },
                onToggleHideAmounts = { state = state.copy(hideAmounts = !state.hideAmounts) },
                onViewSalesHistory = {},
                onViewPurchasesHistory = {},
                onSaleClick = {},
                onPurchaseClick = {},
                onAddIncomingGoods = { barangMasukClicked = true },
                colors = LightDagaraColors,
            )
        }

        // Tab Penjualan: ringkasan tampil dengan voidedCount, FAB Barang masuk belum muncul.
        composeRule.onNodeWithText("Penjualan hari ini").assertIsDisplayed()
        composeRule.onNodeWithText("Rp 6.845.000").assertIsDisplayed()
        composeRule.onNodeWithText("24 struk · 2 dibatalkan").assertIsDisplayed()
        composeRule.onNodeWithTag("transaksi-fab-barang-masuk").assertDoesNotExist()

        // Tombol mata menyembunyikan nominal.
        composeRule.onNodeWithTag("transaksi-eye-toggle").performClick()
        composeRule.onNodeWithText("Rp •••••").assertIsDisplayed()
        composeRule.onNodeWithTag("transaksi-eye-toggle").performClick()

        // Pindah ke tab Pembelian: FAB Barang masuk muncul dan bisa diklik.
        composeRule.onNodeWithText("Pembelian").performClick()
        composeRule.onNodeWithText("Pembelian bulan ini").assertIsDisplayed()
        composeRule.onNodeWithText("Rp 18.650.000").assertIsDisplayed()
        composeRule.onNodeWithTag("transaksi-fab-barang-masuk").assertIsDisplayed().performClick()
        assertTrue(barangMasukClicked)

        // Saat summary null / offline, nominal tidak dijumlah dari baris termuat.
        state = state.copy(purchasesSummary = null, isOffline = true)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Rp 18.650.000").assertDoesNotExist()
        composeRule.onNodeWithText("Rp 6.650.000").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun transaksiScreenTabletHidesBarangMasukWhenCannotViewPurchases() {
        composeRule.setContent {
            TransaksiScreen(
                state = sampleTransaksiState(TransaksiTab.PENJUALAN).copy(canViewPurchases = false),
                onSelectTab = {},
                onToggleHideAmounts = {},
                onViewSalesHistory = {},
                onViewPurchasesHistory = {},
                onSaleClick = {},
                onPurchaseClick = {},
                onAddIncomingGoods = {},
                colors = LightDagaraColors,
            )
        }

        composeRule.onNodeWithText("Penjualan hari ini").assertIsDisplayed()
        composeRule.onNodeWithTag("transaksi-header-barang-masuk-btn").assertDoesNotExist()
        composeRule.onNodeWithText("Pembelian").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun riwayatPenjualanShowsStickyDailyTotalsHidesWhenOfflineAndSupportsChipRemoval() {
        var removedKey: String? = null
        var seeAllClicked = false
        var state by mutableStateOf(
            sampleRiwayatPenjualanState().copy(
                filter = SalesHistoryFilterDraft(paymentMethod = SalesPaymentMethodFilter.TEMPO),
            )
        )

        composeRule.setContent {
            RiwayatPenjualanScreen(
                state = state,
                canViewReviewFlags = true,
                onBack = {},
                onSearchQueryChange = {},
                onApplyPeriod = { _, _, _ -> },
                onSeeAllDates = { seeAllClicked = true },
                onApplyFilter = {},
                onRemoveFilterChip = { removedKey = it },
                onResetFilters = {},
                onFilterDraftChanged = {},
                onLoadNextPage = {},
                onRetryLoadMore = {},
                onRefresh = null,
                onDismissError = {},
                onSaleClick = {},
                colors = LightDagaraColors,
            )
        }

        composeRule.onNodeWithTag("riwayat-penjualan-period-btn").assertIsDisplayed()
        composeRule.onNodeWithText("2 transaksi · Rp 1.685.000", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Tempo").performClick()
        assertEquals("method", removedKey)

        // Offline: sembunyikan angka harian & tampilkan label offline
        state = state.copy(isOfflineData = true, offlineDataLabel = "Data offline per 22 Des 10:00", summary = null, dailyTotals = emptyMap())
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sales-history-offline-label").assertIsDisplayed()
        composeRule.onNodeWithText("2 transaksi · Rp 1.685.000", substring = true).assertDoesNotExist()

        // Kosong tanpa filter non-periode: tombol Lihat semua muncul
        state = state.copy(
            items = emptyList(),
            isOfflineData = false,
            offlineDataLabel = null,
            filter = SalesHistoryFilterDraft(),
            period = KeuanganPeriodPreset.BULAN_INI,
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Lihat semua").assertIsDisplayed().performClick()
        assertTrue(seeAllClicked)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun riwayatPembelianRendersStatusSummaryAndDailyHeaders() {
        composeRule.setContent {
            RiwayatPembelianScreen(
                state = sampleRiwayatPembelianState(),
                onBack = {},
                onSearchQueryChange = {},
                onApplyPeriod = { _, _, _ -> },
                onSeeAllDates = {},
                onApplyFilter = {},
                onRemoveFilterChip = {},
                onResetFilters = {},
                onFilterDraftChanged = {},
                onLoadNextPage = {},
                onRetryLoadMore = {},
                onRefresh = null,
                onDismissError = {},
                onPurchaseClick = {},
                colors = LightDagaraColors,
            )
        }

        composeRule.onNodeWithTag("riwayat-pembelian-period-btn").assertIsDisplayed()
        composeRule.onNodeWithText("PT Sumber Makmur").assertIsDisplayed()
        composeRule.onNodeWithText("Lewat tempo").assertIsDisplayed()
        composeRule.onNodeWithText("1 nota · Rp 4.500.000", substring = true).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun filterSheetsHaveNoPeriodGroupNoChipCountsAndHonestApplyButton() {
        var previewState by mutableStateOf<FilterPreviewState>(FilterPreviewState.Count(12))

        composeRule.setContent {
            SalesHistoryFilterSheet(
                isTablet = false,
                initialDraft = SalesHistoryFilterDraft(),
                canViewReviewFlags = true,
                previewState = previewState,
                colors = LightDagaraColors,
                onDraftChanged = {},
                onDismiss = {},
                onApply = {},
            )
        }

        composeRule.onNodeWithText("Periode").assertDoesNotExist()
        composeRule.onNodeWithText("Tampilkan 12 transaksi").assertIsDisplayed().assertIsEnabled()

        previewState = FilterPreviewState.Count(0)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Tidak ada yang cocok").assertIsDisplayed().assertIsNotEnabled()

        previewState = FilterPreviewState.Unavailable
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Terapkan filter").assertIsDisplayed().assertIsEnabled()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun purchaseFilterSheetShowsStatusAndSupplierWithoutPeriod() {
        composeRule.setContent {
            PurchaseHistoryFilterSheet(
                isTablet = false,
                initialDraft = PurchaseHistoryFilterDraft(),
                suppliers = sampleSuppliers(),
                previewState = FilterPreviewState.Count(5),
                colors = LightDagaraColors,
                onDraftChanged = {},
                onDismiss = {},
                onApply = {},
            )
        }

        composeRule.onNodeWithText("Periode").assertDoesNotExist()
        composeRule.onNodeWithText("PT Sumber Makmur").assertIsDisplayed()
        composeRule.onNodeWithText("Tampilkan 5 nota").assertIsDisplayed().assertIsEnabled()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun periodeSheetAppliesSelectedSemuaOption() {
        var applied: KeuanganPeriodPreset? = null
        composeRule.setContent {
            TransaksiPeriodeSheet(
                isTablet = false,
                initialPeriod = KeuanganPeriodPreset.BULAN_INI,
                initialStart = sampleToday.withDayOfMonth(1),
                initialEnd = sampleToday,
                today = sampleToday,
                colors = LightDagaraColors,
                onDismiss = {},
                onApply = { preset, _, _ -> applied = preset },
            )
        }

        composeRule.onNodeWithTag("periode-option-semua").performClick()
        composeRule.onNodeWithTag("periode-apply-btn").performClick()
        assertEquals(KeuanganPeriodPreset.SEMUA, applied)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun detailStrukOwnerVsCashierAndOfflineButtonRules() {
        var canViewMargin by mutableStateOf(true)
        var offlineDisabled by mutableStateOf(true)
        var status by mutableStateOf("PARTIAL")

        composeRule.setContent {
            DetailStrukScreen(
                transaction = sampleSaleDetail(status = status, remaining = status == "PARTIAL"),
                isLoading = false,
                errorMessage = null,
                offlineDataLabel = if (offlineDisabled) "Data offline" else null,
                isServerActionsDisabled = offlineDisabled,
                serverActionsDisabledMessage = "Pelunasan, batalkan, dan refund tidak tersedia saat offline.",
                canViewMargin = canViewMargin,
                canVoid = true,
                canRefund = true,
                canPayReceivable = status == "PARTIAL",
                canOpenCustomer = true,
                canReorder = true,
                toastMessage = null,
                onBack = {},
                onRetry = {},
                onCopyReceiptNo = {},
                onWhatsAppClick = {},
                onPdfClick = {},
                onDeliveryOrderClick = {},
                onShareClick = {},
                onPrintClick = {},
                onPayReceivableClick = {},
                onCustomerClick = {},
                onReorderClick = {},
                onVoidClick = {},
                onRefundClick = {},
                today = sampleToday,
                colors = LightDagaraColors,
            )
        }

        // Pemilik melihat Modal dan laba; aksi lokal tetap aktif walau offline, aksi server nonaktif.
        composeRule.onNodeWithTag("detail-struk-margin-section").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("detail-struk-action-wa").performScrollTo().assertIsEnabled()
        composeRule.onNodeWithTag("detail-struk-action-pdf").assertIsEnabled()
        composeRule.onNodeWithTag("detail-struk-action-sj").assertIsEnabled()
        composeRule.onNodeWithTag("detail-struk-action-share").assertIsEnabled()
        composeRule.onNodeWithTag("detail-struk-print-btn").assertIsEnabled()
        composeRule.onNodeWithTag("detail-struk-pay-receivable-btn").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithText("Refund penuh").performScrollTo().assertIsDisplayed()

        // Kasir tidak melihat Modal dan laba; saat online tombol Bayar piutang aktif.
        canViewMargin = false
        offlineDisabled = false
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("detail-struk-margin-section").assertDoesNotExist()
        composeRule.onNodeWithTag("detail-struk-pay-receivable-btn").performScrollTo().assertIsEnabled()

        // Status direfund memakai label "Direfund".
        status = "REFUNDED"
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Direfund").performScrollTo().assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun detailNotaPembelianSupplierLinkAndPayDebtVisibility() {
        var clickedUnpaid: Boolean? = null
        var payDebtClicked = false
        var canManagePayables by mutableStateOf(true)
        var isUnpaid by mutableStateOf(true)

        composeRule.setContent {
            DetailNotaPembelianScreen(
                state = samplePurchaseDetailState(isUnpaid = isUnpaid),
                canManagePayables = canManagePayables,
                toastMessage = null,
                onBack = {},
                onRetry = {},
                onCopyInvoice = {},
                onSupplierClick = { _, unpaid -> clickedUnpaid = unpaid },
                onPayDebtClick = { _, _ -> payDebtClicked = true },
                colors = LightDagaraColors,
            )
        }

        composeRule.onNodeWithTag("detail-nota-pay-debt-btn").assertIsDisplayed().performClick()
        assertTrue(payDebtClicked)

        composeRule.onNodeWithTag("detail-kv-link-Supplier").performClick()
        assertEquals(true, clickedUnpaid)

        // Bila lunas, tombol Bayar hutang tidak tampil dan supplier mengarah ke profil (unpaid = false).
        isUnpaid = false
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("detail-nota-pay-debt-btn").assertDoesNotExist()
        composeRule.onNodeWithTag("detail-kv-link-Supplier").performClick()
        assertEquals(false, clickedUnpaid)

        // Tanpa izin PAYABLES, tombol Bayar hutang tidak tampil walau belum lunas.
        isUnpaid = true
        canManagePayables = false
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("detail-nota-pay-debt-btn").assertDoesNotExist()
    }
}
