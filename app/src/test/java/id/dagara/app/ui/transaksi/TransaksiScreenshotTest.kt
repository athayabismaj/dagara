package id.dagara.app.ui.transaksi

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.ui.keuangan.shared.KeuanganPeriodPreset
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.transaksi.components.FilterPreviewState
import id.dagara.app.ui.transaksi.components.PurchaseHistoryFilterSheet
import id.dagara.app.ui.transaksi.components.SalesHistoryFilterSheet
import id.dagara.app.ui.transaksi.components.TransaksiPeriodeSheet
import id.dagara.app.ui.transaksi.detail.DetailNotaPembelianScreen
import id.dagara.app.ui.transaksi.detail.DetailStrukScreen
import id.dagara.app.ui.transaksi.riwayat.RiwayatPembelianScreen
import id.dagara.app.ui.transaksi.riwayat.RiwayatPenjualanScreen
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Screenshot Roborazzi T1 Transaksi: `app/build/roborazzi/transaksi_*.png`. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class TransaksiScreenshotTest {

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
    private fun Transaksi(tab: TransaksiTab, colors: DagaraColorTokens) {
        TransaksiScreen(
            state = sampleTransaksiState(tab),
            onSelectTab = {},
            onToggleHideAmounts = {},
            onViewSalesHistory = {},
            onViewPurchasesHistory = {},
            onSaleClick = {},
            onPurchaseClick = {},
            onAddIncomingGoods = {},
            colors = colors,
        )
    }

    @Composable
    private fun RiwayatPenjualan(colors: DagaraColorTokens) {
        RiwayatPenjualanScreen(
            state = sampleRiwayatPenjualanState(),
            canViewReviewFlags = true,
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
            onSaleClick = {},
            colors = colors,
        )
    }

    @Composable
    private fun RiwayatPembelian(colors: DagaraColorTokens) {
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
            colors = colors,
        )
    }

    @Composable
    private fun DetailStruk(canViewMargin: Boolean, colors: DagaraColorTokens, oldNumber: String? = null) {
        DetailStrukScreen(
            transaction = sampleSaleDetail(status = "PARTIAL", remaining = true).copy(originalReceiptId = oldNumber),
            isLoading = false,
            errorMessage = null,
            offlineDataLabel = null,
            isServerActionsDisabled = false,
            serverActionsDisabledMessage = null,
            canViewMargin = canViewMargin,
            canVoid = true,
            canRefund = true,
            canPayReceivable = true,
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
            colors = colors,
        )
    }

    @Composable
    private fun DetailNota(colors: DagaraColorTokens) {
        DetailNotaPembelianScreen(
            state = samplePurchaseDetailState(isUnpaid = true),
            canManagePayables = true,
            toastMessage = null,
            onBack = {},
            onRetry = {},
            onCopyInvoice = {},
            onSupplierClick = { _, _ -> },
            onPayDebtClick = { _, _ -> },
            colors = colors,
        )
    }

    // --- Transaksi (Tab Penjualan) ---
    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun penjualanHpTerang() = capture("transaksi_penjualan_hp_terang") { Transaksi(TransaksiTab.PENJUALAN, LightDagaraColors) }

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun penjualanHpGelap() = capture("transaksi_penjualan_hp_gelap") { Transaksi(TransaksiTab.PENJUALAN, DarkDagaraColors) }

    @Test @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun penjualanTabletTegakTerang() = capture("transaksi_penjualan_tablet_tegak_terang") { Transaksi(TransaksiTab.PENJUALAN, LightDagaraColors) }

    @Test @Config(qualifiers = "w820dp-h1180dp-night-mdpi")
    fun penjualanTabletTegakGelap() = capture("transaksi_penjualan_tablet_tegak_gelap") { Transaksi(TransaksiTab.PENJUALAN, DarkDagaraColors) }

    @Test @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun penjualanTabletMendatarTerang() = capture("transaksi_penjualan_tablet_mendatar_terang") { Transaksi(TransaksiTab.PENJUALAN, LightDagaraColors) }

    @Test @Config(qualifiers = "w1180dp-h820dp-night-mdpi")
    fun penjualanTabletMendatarGelap() = capture("transaksi_penjualan_tablet_mendatar_gelap") { Transaksi(TransaksiTab.PENJUALAN, DarkDagaraColors) }

    // --- Transaksi (Tab Pembelian) ---
    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun pembelianHpTerang() = capture("transaksi_pembelian_hp_terang") { Transaksi(TransaksiTab.PEMBELIAN, LightDagaraColors) }

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun pembelianHpGelap() = capture("transaksi_pembelian_hp_gelap") { Transaksi(TransaksiTab.PEMBELIAN, DarkDagaraColors) }

    @Test @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun pembelianTabletTegakTerang() = capture("transaksi_pembelian_tablet_tegak_terang") { Transaksi(TransaksiTab.PEMBELIAN, LightDagaraColors) }

    @Test @Config(qualifiers = "w820dp-h1180dp-night-mdpi")
    fun pembelianTabletTegakGelap() = capture("transaksi_pembelian_tablet_tegak_gelap") { Transaksi(TransaksiTab.PEMBELIAN, DarkDagaraColors) }

    @Test @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun pembelianTabletMendatarTerang() = capture("transaksi_pembelian_tablet_mendatar_terang") { Transaksi(TransaksiTab.PEMBELIAN, LightDagaraColors) }

    @Test @Config(qualifiers = "w1180dp-h820dp-night-mdpi")
    fun pembelianTabletMendatarGelap() = capture("transaksi_pembelian_tablet_mendatar_gelap") { Transaksi(TransaksiTab.PEMBELIAN, DarkDagaraColors) }

    // --- Riwayat penjualan ---
    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun riwayatPenjualanHpTerang() = capture("transaksi_riwayat_penjualan_hp_terang") { RiwayatPenjualan(LightDagaraColors) }

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun riwayatPenjualanHpGelap() = capture("transaksi_riwayat_penjualan_hp_gelap") { RiwayatPenjualan(DarkDagaraColors) }

    @Test @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun riwayatPenjualanTabletTegakTerang() = capture("transaksi_riwayat_penjualan_tablet_tegak_terang") { RiwayatPenjualan(LightDagaraColors) }

    @Test @Config(qualifiers = "w820dp-h1180dp-night-mdpi")
    fun riwayatPenjualanTabletTegakGelap() = capture("transaksi_riwayat_penjualan_tablet_tegak_gelap") { RiwayatPenjualan(DarkDagaraColors) }

    @Test @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun riwayatPenjualanTabletMendatarTerang() = capture("transaksi_riwayat_penjualan_tablet_mendatar_terang") { RiwayatPenjualan(LightDagaraColors) }

    @Test @Config(qualifiers = "w1180dp-h820dp-night-mdpi")
    fun riwayatPenjualanTabletMendatarGelap() = capture("transaksi_riwayat_penjualan_tablet_mendatar_gelap") { RiwayatPenjualan(DarkDagaraColors) }

    // --- Riwayat pembelian ---
    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun riwayatPembelianHpTerang() = capture("transaksi_riwayat_pembelian_hp_terang") { RiwayatPembelian(LightDagaraColors) }

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun riwayatPembelianHpGelap() = capture("transaksi_riwayat_pembelian_hp_gelap") { RiwayatPembelian(DarkDagaraColors) }

    @Test @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun riwayatPembelianTabletTegakTerang() = capture("transaksi_riwayat_pembelian_tablet_tegak_terang") { RiwayatPembelian(LightDagaraColors) }

    @Test @Config(qualifiers = "w820dp-h1180dp-night-mdpi")
    fun riwayatPembelianTabletTegakGelap() = capture("transaksi_riwayat_pembelian_tablet_tegak_gelap") { RiwayatPembelian(DarkDagaraColors) }

    @Test @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun riwayatPembelianTabletMendatarTerang() = capture("transaksi_riwayat_pembelian_tablet_mendatar_terang") { RiwayatPembelian(LightDagaraColors) }

    @Test @Config(qualifiers = "w1180dp-h820dp-night-mdpi")
    fun riwayatPembelianTabletMendatarGelap() = capture("transaksi_riwayat_pembelian_tablet_mendatar_gelap") { RiwayatPembelian(DarkDagaraColors) }

    // --- Sheet Periode & Filter ---
    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun periodeSheetHpTerang() = capture("transaksi_periode_hp_terang") {
        TransaksiPeriodeSheet(
            isTablet = false,
            initialPeriod = KeuanganPeriodPreset.BULAN_INI,
            initialStart = sampleToday.withDayOfMonth(1),
            initialEnd = sampleToday,
            today = sampleToday,
            colors = LightDagaraColors,
            onDismiss = {},
            onApply = { _, _, _ -> },
        )
    }

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun periodeSheetHpGelap() = capture("transaksi_periode_hp_gelap") {
        TransaksiPeriodeSheet(
            isTablet = false,
            initialPeriod = KeuanganPeriodPreset.BULAN_INI,
            initialStart = sampleToday.withDayOfMonth(1),
            initialEnd = sampleToday,
            today = sampleToday,
            colors = DarkDagaraColors,
            onDismiss = {},
            onApply = { _, _, _ -> },
        )
    }

    @Test @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun periodeSheetTabletTerang() = capture("transaksi_periode_tablet_terang") {
        TransaksiPeriodeSheet(
            isTablet = true,
            initialPeriod = KeuanganPeriodPreset.BULAN_INI,
            initialStart = sampleToday.withDayOfMonth(1),
            initialEnd = sampleToday,
            today = sampleToday,
            colors = LightDagaraColors,
            onDismiss = {},
            onApply = { _, _, _ -> },
        )
    }

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun filterPenjualanSheetHpTerang() = capture("transaksi_filter_penjualan_hp_terang") {
        SalesHistoryFilterSheet(
            isTablet = false,
            initialDraft = SalesHistoryFilterDraft(paymentMethod = SalesPaymentMethodFilter.TEMPO),
            canViewReviewFlags = true,
            previewState = FilterPreviewState.Count(24),
            colors = LightDagaraColors,
            onDraftChanged = {},
            onDismiss = {},
            onApply = {},
        )
    }

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun filterPenjualanSheetHpGelap() = capture("transaksi_filter_penjualan_hp_gelap") {
        SalesHistoryFilterSheet(
            isTablet = false,
            initialDraft = SalesHistoryFilterDraft(paymentMethod = SalesPaymentMethodFilter.TEMPO),
            canViewReviewFlags = true,
            previewState = FilterPreviewState.Count(24),
            colors = DarkDagaraColors,
            onDraftChanged = {},
            onDismiss = {},
            onApply = {},
        )
    }

    @Test @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun filterPenjualanSheetTabletTerang() = capture("transaksi_filter_penjualan_tablet_terang") {
        SalesHistoryFilterSheet(
            isTablet = true,
            initialDraft = SalesHistoryFilterDraft(paymentMethod = SalesPaymentMethodFilter.TEMPO),
            canViewReviewFlags = true,
            previewState = FilterPreviewState.Count(24),
            colors = LightDagaraColors,
            onDraftChanged = {},
            onDismiss = {},
            onApply = {},
        )
    }

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun filterPembelianSheetHpTerang() = capture("transaksi_filter_pembelian_hp_terang") {
        PurchaseHistoryFilterSheet(
            isTablet = false,
            initialDraft = PurchaseHistoryFilterDraft(status = PurchaseStatusFilter.SEBAGIAN, supplierId = "sup-1", supplierName = "PT Sumber Makmur"),
            suppliers = sampleSuppliers(),
            previewState = FilterPreviewState.Count(8),
            colors = LightDagaraColors,
            onDraftChanged = {},
            onDismiss = {},
            onApply = {},
        )
    }

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun filterPembelianSheetHpGelap() = capture("transaksi_filter_pembelian_hp_gelap") {
        PurchaseHistoryFilterSheet(
            isTablet = false,
            initialDraft = PurchaseHistoryFilterDraft(status = PurchaseStatusFilter.SEBAGIAN, supplierId = "sup-1", supplierName = "PT Sumber Makmur"),
            suppliers = sampleSuppliers(),
            previewState = FilterPreviewState.Count(8),
            colors = DarkDagaraColors,
            onDraftChanged = {},
            onDismiss = {},
            onApply = {},
        )
    }

    @Test @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun filterPembelianSheetTabletTerang() = capture("transaksi_filter_pembelian_tablet_terang") {
        PurchaseHistoryFilterSheet(
            isTablet = true,
            initialDraft = PurchaseHistoryFilterDraft(status = PurchaseStatusFilter.SEBAGIAN, supplierId = "sup-1", supplierName = "PT Sumber Makmur"),
            suppliers = sampleSuppliers(),
            previewState = FilterPreviewState.Count(8),
            colors = LightDagaraColors,
            onDraftChanged = {},
            onDismiss = {},
            onApply = {},
        )
    }

    // --- Detail struk (Owner & Kasir) ---
    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun detailStrukOwnerHpTerang() = capture("transaksi_detail_struk_owner_hp_terang") { DetailStruk(true, LightDagaraColors) }

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun detailStrukNomorLamaHpTerang() = capture("transaksi_detail_struk_nomor_lama_hp_terang") { DetailStruk(true, LightDagaraColors, "TRX-22122026-01-002") }

    @Test @Config(qualifiers = "w820dp-h1180dp-night-mdpi")
    fun detailStrukNomorLamaTabletGelap() = capture("transaksi_detail_struk_nomor_lama_tablet_gelap") { DetailStruk(true, DarkDagaraColors, "TRX-22122026-01-002") }

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun detailStrukOwnerHpGelap() = capture("transaksi_detail_struk_owner_hp_gelap") { DetailStruk(true, DarkDagaraColors) }

    @Test @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun detailStrukOwnerTabletTegakTerang() = capture("transaksi_detail_struk_owner_tablet_tegak_terang") { DetailStruk(true, LightDagaraColors) }

    @Test @Config(qualifiers = "w820dp-h1180dp-night-mdpi")
    fun detailStrukOwnerTabletTegakGelap() = capture("transaksi_detail_struk_owner_tablet_tegak_gelap") { DetailStruk(true, DarkDagaraColors) }

    @Test @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun detailStrukOwnerTabletMendatarTerang() = capture("transaksi_detail_struk_owner_tablet_mendatar_terang") { DetailStruk(true, LightDagaraColors) }

    @Test @Config(qualifiers = "w1180dp-h820dp-night-mdpi")
    fun detailStrukOwnerTabletMendatarGelap() = capture("transaksi_detail_struk_owner_tablet_mendatar_gelap") { DetailStruk(true, DarkDagaraColors) }

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun detailStrukKasirHpTerang() = capture("transaksi_detail_struk_kasir_hp_terang") { DetailStruk(false, LightDagaraColors) }

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun detailStrukKasirHpGelap() = capture("transaksi_detail_struk_kasir_hp_gelap") { DetailStruk(false, DarkDagaraColors) }

    // --- Detail nota pembelian ---
    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun detailNotaHpTerang() = capture("transaksi_detail_nota_hp_terang") { DetailNota(LightDagaraColors) }

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun detailNotaHpGelap() = capture("transaksi_detail_nota_hp_gelap") { DetailNota(DarkDagaraColors) }

    @Test @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun detailNotaTabletTegakTerang() = capture("transaksi_detail_nota_tablet_tegak_terang") { DetailNota(LightDagaraColors) }

    @Test @Config(qualifiers = "w820dp-h1180dp-night-mdpi")
    fun detailNotaTabletTegakGelap() = capture("transaksi_detail_nota_tablet_tegak_gelap") { DetailNota(DarkDagaraColors) }

    @Test @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun detailNotaTabletMendatarTerang() = capture("transaksi_detail_nota_tablet_mendatar_terang") { DetailNota(LightDagaraColors) }

    @Test @Config(qualifiers = "w1180dp-h820dp-night-mdpi")
    fun detailNotaTabletMendatarGelap() = capture("transaksi_detail_nota_tablet_mendatar_gelap") { DetailNota(DarkDagaraColors) }
}
