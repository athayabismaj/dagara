package id.dagara.app.ui.kasir.detail

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.data.cash.CashierShift
import id.dagara.app.data.model.CashTransactionItem
import id.dagara.app.data.model.HistoryListSummary
import id.dagara.app.data.model.RefundDisposition
import id.dagara.app.data.model.TransactionPaymentDetail
import id.dagara.app.data.repository.ApproverOption
import id.dagara.app.data.transactions.PhoneSaleState
import id.dagara.app.data.transactions.ReturnedMoney
import id.dagara.app.data.transactions.ReversalType
import id.dagara.app.data.transactions.TransactionReversal
import id.dagara.app.data.transactions.UncertainReversal
import id.dagara.app.ui.kasir.keranjang.PersetujuanPemilikUiState
import id.dagara.app.ui.kasir.riwayat.KasirRiwayatNotices
import id.dagara.app.ui.kasir.riwayat.KasirRiwayatUiState
import id.dagara.app.ui.kasir.shell.KasirLaporanScreen
import id.dagara.app.ui.kasir.shell.KasirMenu
import id.dagara.app.ui.kasir.shell.KasirShell
import id.dagara.app.ui.keuangan.shared.KeuanganPeriodPreset
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.transaksi.detail.DetailStrukScreen
import id.dagara.app.ui.transaksi.detail.KasirDetailExtras
import id.dagara.app.ui.transaksi.detail.ReversalDone
import id.dagara.app.ui.transaksi.detail.ReversalForm
import id.dagara.app.ui.transaksi.detail.ReversalUiState
import id.dagara.app.ui.transaksi.riwayat.KasirRiwayatExtras
import id.dagara.app.ui.transaksi.riwayat.RiwayatPenjualanScreen
import id.dagara.app.ui.transaksi.riwayat.RiwayatPenjualanUiState
import id.dagara.app.ui.transaksi.sampleSaleDetail
import id.dagara.app.ui.transaksi.sampleSalesList
import id.dagara.app.ui.transaksi.sampleToday
import java.math.BigDecimal
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val GELAP = "w390dp-h844dp-night-mdpi"
private const val TEGAK = "w820dp-h1180dp-mdpi"
private const val TEGAK_GELAP = "w820dp-h1180dp-night-mdpi"
private const val MENDATAR = "w1180dp-h820dp-mdpi"
private const val MENDATAR_GELAP = "w1180dp-h820dp-night-mdpi"

/** Gambar untuk diperiksa mata: build/roborazzi/kasir_laporan_*.png. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class KasirLaporanScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private fun capture(name: String, scrollTo: String? = null, content: @Composable () -> Unit) {
        rule.setContent { DagaraTheme { KasirShell("Rina", "KASIR", KasirMenu.LAPORAN, {}) { content() } } }
        rule.waitForIdle()
        scrollTo?.let { rule.onNodeWithTag(it).performScrollTo(); rule.waitForIdle() }
        rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/roborazzi/kasir_laporan_$name.png", roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
    }

    // Laporan
    private fun laporan(name: String) = capture("menu_$name") { KasirLaporanScreen(true, true, {}, {}, {}) }
    @Test fun menu() = laporan("hp")
    @Test @Config(qualifiers = GELAP) fun menuGelap() = laporan("hp_gelap")
    @Test @Config(qualifiers = TEGAK) fun menuTegak() = laporan("tegak")
    @Test @Config(qualifiers = TEGAK_GELAP) fun menuTegakGelap() = laporan("tegak_gelap")
    @Test @Config(qualifiers = MENDATAR) fun menuMendatar() = laporan("mendatar")
    @Test @Config(qualifiers = MENDATAR_GELAP) fun menuMendatarGelap() = laporan("mendatar_gelap")

    // Riwayat
    private val sales = sampleSalesList().map { it.copy(cashierName = "Rina") }
    private val unsent = sales[0].copy(id = "local-9", receiptId = "TRX-01-20261222-0009", total = BigDecimal(125_000), createdAt = "2026-12-22T10:50:00+07:00")
    private val inReview = unsent.copy(id = "local-8", receiptId = "TRX-01-20261222-0008", total = BigDecimal(60_000), createdAt = "2026-12-22T10:32:00+07:00", customerName = null)
    private val busy = KasirRiwayatUiState(
        list = RiwayatPenjualanUiState(
            items = listOf(unsent, inReview) + sales, isLoading = false, period = KeuanganPeriodPreset.MINGGU_INI, today = sampleToday, totalCount = 3,
            summary = HistoryListSummary(totalAmount = 1_685_000L, transactionCount = 3L, voidedCount = 1L, unpaidAmount = 700_000L, unpaidCount = 1L),
        ),
        phoneRows = mapOf("local-9" to PhoneSaleState.NOT_SENT, "local-8" to PhoneSaleState.IN_REVIEW),
        unsentCount = 2,
        unsentTotal = BigDecimal(185_000),
        uncertainReversals = listOf(UncertainReversal(TransactionReversal(ReversalType.VOID, "tx-1", "Salah barang", receiptNumber = "STR-20261222-001"), "k", 0)),
    )

    private fun riwayat(name: String, state: KasirRiwayatUiState = busy, uncertainOrders: Int = 0, hasNotices: Boolean = true) = capture("riwayat_$name") {
        RiwayatPenjualanScreen(
            state = state.list, canViewReviewFlags = false, onBack = {}, onSearchQueryChange = {}, onApplyPeriod = { _, _, _ -> }, onSeeAllDates = {}, onApplyFilter = {},
            onRemoveFilterChip = {}, onResetFilters = {}, onFilterDraftChanged = {}, onLoadNextPage = {}, onRetryLoadMore = {}, onRefresh = {}, onDismissError = {}, onSaleClick = {},
            kasir = KasirRiwayatExtras(
                phoneRows = state.phoneRows,
                periodLabel = "Dari semua tanggal".takeIf { state.isSearchingAllDates },
                emptySearchMessage = "Hanya transaksi yang kamu catat yang tampil di sini. Untuk transaksi kasir lain, minta pemilik membatalkan atau merefundnya.",
                notices = if (hasNotices) ({ KasirRiwayatNotices(state, uncertainOrders, {}, {}, {}) }) else null,
            ),
        )
    }

    @Test fun riwayatHp() = riwayat("hp")
    @Test @Config(qualifiers = GELAP) fun riwayatGelap() = riwayat("hp_gelap", uncertainOrders = 1)
    @Test @Config(qualifiers = TEGAK) fun riwayatTegak() = riwayat("tegak")
    @Test @Config(qualifiers = MENDATAR) fun riwayatMendatar() = riwayat("mendatar")
    @Test @Config(qualifiers = MENDATAR_GELAP) fun riwayatMendatarGelap() = riwayat("mendatar_gelap")
    @Test fun riwayatOffline() = riwayat("offline", busy.copy(list = busy.list.copy(isOfflineData = true, offlineDataLabel = "Data di HP ini per 09.55", summary = null), uncertainReversals = emptyList()))
    @Test fun riwayatCariKosong() = riwayat("cari_kosong", KasirRiwayatUiState(busy.list.copy(items = emptyList(), query = "STR-20261222-777", summary = null, totalCount = 0)), hasNotices = false)

    // Detail struk
    private val note = sampleSaleDetail(status = "PAID", remaining = false).copy(
        payments = listOf(payment("CASH", 700_000), payment("TRANSFER", 500_000)), paymentMethods = listOf("CASH", "TRANSFER"), amountTendered = BigDecimal(1_200_000),
    ).let { sale ->
        sale.copy(items = sale.items.take(1) + item("Kabel NYM 2x1,5", "2.5", "m") + item("Paku 5 cm", "2", "dus", base = "24"))
    }

    private fun payment(method: String, amount: Long) = TransactionPaymentDetail("pay-$method", method, amount.toBigDecimal(), paidAt = "2026-12-22T09:40:00+07:00")
    private fun item(name: String, quantity: String, unit: String, base: String = quantity) =
        CashTransactionItem(name, name, unit, unit, BigDecimal(quantity), BigDecimal(20_000), BigDecimal(20_000) * BigDecimal(quantity), baseQuantity = BigDecimal(base))

    private fun detail(name: String, koreksi: Koreksi, status: String = "PAID") = capture("detail_$name", scrollTo = "koreksi".takeIf { koreksi != Koreksi.Hidden }) {
        DetailStrukScreen(
            transaction = note.copy(status = status, refundedAmount = note.total.takeIf { status == "REFUNDED" }), isLoading = false, errorMessage = null, offlineDataLabel = null, isServerActionsDisabled = false, serverActionsDisabledMessage = null,
            canViewMargin = false, canVoid = false, canRefund = false, canPayReceivable = false, canOpenCustomer = false, canReorder = true, toastMessage = null, onBack = {}, onRetry = {},
            onCopyReceiptNo = {}, onWhatsAppClick = {}, onPdfClick = {}, onDeliveryOrderClick = {}, onShareClick = {}, onPrintClick = {}, onPayReceivableClick = {}, onCustomerClick = null,
            onReorderClick = {}, onVoidClick = {}, onRefundClick = {}, today = sampleToday,
            kasir = KasirDetailExtras(correction = { KoreksiSection(koreksi, KoreksiActions(onOpenReceivable = {})) }),
        )
    }

    @Test fun detailBisa() = detail("bisa", Koreksi.Allowed(canVoid = true))
    @Test @Config(qualifiers = GELAP) fun detailBisaGelap() = detail("bisa_gelap", Koreksi.Allowed(canVoid = true))
    @Test fun detailRefundSaja() = detail("refund_saja", Koreksi.Allowed(canVoid = false))
    @Test fun detailDicicil() = detail("dicicil", Koreksi.HasInstallments(BigDecimal(200_000)))
    @Test @Config(qualifiers = GELAP) fun detailBelumPastiGelap() = detail("belum_pasti_gelap", Koreksi.Uncertain(ReversalType.VOID))
    @Test fun detailKasirLain() = detail("kasir_lain", Koreksi.OtherCashier)
    @Test fun detailTanpaShift() = detail("tanpa_shift", Koreksi.NoShift)
    @Test fun detailDirefund() = detail("direfund", Koreksi.Hidden, status = "REFUNDED")
    @Test @Config(qualifiers = TEGAK) fun detailTegak() = detail("tegak", Koreksi.Allowed(canVoid = true))
    @Test @Config(qualifiers = MENDATAR) fun detailMendatar() = detail("mendatar", Koreksi.Allowed(canVoid = true))
    @Test @Config(qualifiers = MENDATAR_GELAP) fun detailMendatarGelap() = detail("mendatar_gelap", Koreksi.HasInstallments(BigDecimal(200_000)))

    // Lembar Batalkan dan Refund
    private val owner = PersetujuanPemilikUiState(owners = listOf(ApproverOption("1", "Hendra Wijaya")), ownerId = "1", pin = "1234")
    private val refund = ReversalForm(ReversalType.REFUND, reason = "Barang rusak", disposition = RefundDisposition.RETURN_TO_STOCK)
    private val void = ReversalForm(ReversalType.VOID, reason = "Salah barang")
    private val money = listOf(ReturnedMoney("CASH", BigDecimal(700_000)), ReturnedMoney("TRANSFER", BigDecimal(500_000)))

    private fun sheet(
        name: String, form: ReversalForm, reversal: ReversalUiState = ReversalUiState(), owner: PersetujuanPemilikUiState = this.owner, isOffline: Boolean = false, scrollTo: String? = null,
    ) = capture("lembar_$name", scrollTo) {
        KoreksiSheet(KoreksiNote("Warung Maju", "STR-20261222-002 · 3 barang", note.total, note.akibatOf(form.type, form.disposition)), form, reversal, owner, isOffline, KoreksiSheetActions())
    }

    private val short = ReversalUiState(returned = money, shift = CashierShift.Open("s-1", BigDecimal(450_000), localId = 1))

    @Test fun lembarRefund() = sheet("refund", refund)
    @Test @Config(qualifiers = GELAP) fun lembarRefundGelap() = sheet("refund_gelap", refund.copy(disposition = RefundDisposition.DAMAGED))
    @Test fun lembarRefundBawah() = sheet("refund_bawah", refund, short, scrollTo = "persetujuan-pin")
    @Test fun lembarBatalkan() = sheet("batalkan", void)
    @Test @Config(qualifiers = GELAP) fun lembarLaciKurangGelap() = sheet("laci_kurang_gelap", void, short, scrollTo = "koreksi-uang-ada")
    @Test fun lembarBelumPasti() = sheet("belum_pasti", refund, ReversalUiState(uncertain = UncertainReversal(TransactionReversal(ReversalType.REFUND, "a", "Barang rusak"), "k", 0)))
    @Test fun lembarPeriksaNota() = sheet("periksa_nota", void, ReversalUiState(needsNoteCheck = true))
    @Test @Config(qualifiers = GELAP) fun lembarPeriksaNotaGelap() = sheet("periksa_nota_gelap", refund, ReversalUiState(needsNoteCheck = true))
    @Test fun lembarOffline() = sheet("offline", refund, isOffline = true)
    @Test @Config(qualifiers = TEGAK) fun lembarTegak() = sheet("tegak", refund, short)
    @Test @Config(qualifiers = MENDATAR) fun lembarMendatar() = sheet("mendatar", refund)
    @Test @Config(qualifiers = MENDATAR_GELAP) fun lembarMendatarGelap() = sheet("mendatar_gelap", refund, owner = owner.copy(pin = "", error = "PIN salah. Coba lagi."))
    @Test @Config(fontScale = 2f) fun lembarHurufBesar() = sheet("huruf_besar", refund)
    @Test @Config(fontScale = 2f) fun lembarHurufBesarBawah() = sheet("huruf_besar_bawah", refund, short, scrollTo = "koreksi-uang-ada")

    private fun hasil(name: String, done: ReversalDone) = capture("hasil_$name") { HasilKoreksiSheet(done, onDismiss = {}) }
    @Test fun hasilBerhasil() = hasil("berhasil", ReversalDone(ReversalType.VOID, money))
    @Test @Config(qualifiers = GELAP) fun hasilPernahBelumPasti() = hasil("pernah_belum_pasti_gelap", ReversalDone(ReversalType.REFUND, money, wasUncertain = true))
    @Test fun hasilPihakLain() = hasil("pihak_lain", ReversalDone(ReversalType.VOID, emptyList(), isByOther = true))
    @Test @Config(fontScale = 2f) fun hasilHurufBesar() = hasil("huruf_besar", ReversalDone(ReversalType.REFUND, money))
    @Test @Config(qualifiers = MENDATAR) fun hasilMendatar() = hasil("mendatar", ReversalDone(ReversalType.REFUND, money, wasUncertain = true))
}
