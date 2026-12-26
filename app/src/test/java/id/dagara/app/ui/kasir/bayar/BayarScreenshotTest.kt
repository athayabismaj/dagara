package id.dagara.app.ui.kasir.bayar

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.data.repository.v1.PriceChangeNotice
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.PaymentMethod
import id.dagara.app.ui.checkout.StoreQrisStatus
import id.dagara.app.ui.kasir.bayar.components.QrisTokoSheet
import id.dagara.app.ui.theme.DagaraTheme
import java.math.BigDecimal
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val HP = "w390dp-h844dp-xhdpi"
private const val HP_GELAP = "w390dp-h844dp-night-xhdpi"
private const val TEGAK = "w800dp-h1280dp-mdpi"
private const val MENDATAR = "w1280dp-h800dp-mdpi"
private const val MENDATAR_GELAP = "w1280dp-h800dp-night-mdpi"

/** Tangkapan layar Pembayaran untuk dibandingkan dengan desain; hasilnya di `app/build/roborazzi`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = HP)
class BayarScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private fun tangkap(nama: String, gulirKe: String? = null, isi: @Composable () -> Unit) {
        rule.setContent { DagaraTheme { isi() } }
        rule.waitForIdle()
        if (gulirKe != null) rule.onNodeWithTag(gulirKe).performScrollTo()
        rule.waitForIdle()
        rule.onAllNodes(isRoot()).onLast().captureRoboImage(
            "build/roborazzi/bayar_$nama.png",
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
        )
    }

    private fun layar(nama: String, state: CheckoutUiState, gulirKe: String? = null) = tangkap(nama, gulirKe) {
        BayarScreen(state, BayarActions(), "Toko Bangunan Demo", sampleFleet, sampleQris(), now = sampleNow, zone = sampleZone)
    }

    private val tunai = samplePayment().copy(isExactCash = false, amountPaidInput = "1400000")
    private val tempo = samplePayment(PaymentMethod.HUTANG).withCredit("5000000", "1000000", unsent = "500000")
    private val ditolak = samplePayment(PaymentMethod.HUTANG).withCredit("5000000", "4500000")
    private val dp = samplePayment(PaymentMethod.DP).copy(amountPaidInput = "684537", dpMethod = PaymentMethod.TRANSFER)

    @Test fun tunaiHp() = layar("tunai", tunai)
    @Test @Config(qualifiers = HP_GELAP) fun tunaiGelap() = layar("tunai_gelap", tunai)
    @Test fun tunaiPas() = layar("tunai_pas", samplePayment())
    @Test fun tunaiKurang() = layar("tunai_kurang", tunai.copy(amountPaidInput = "1000000"))
    @Test @Config(fontScale = 1.3f) fun tunaiHurufBesar() = layar("tunai_huruf_besar", tunai)
    @Test fun transfer() = layar("transfer", samplePayment(PaymentMethod.TRANSFER))
    @Test @Config(qualifiers = HP_GELAP) fun transferGelap() = layar("transfer_gelap", samplePayment(PaymentMethod.TRANSFER))
    @Test fun qris() = layar("qris", samplePayment(PaymentMethod.QRIS))
    @Test @Config(qualifiers = HP_GELAP) fun qrisGelap() = layar("qris_gelap", samplePayment(PaymentMethod.QRIS))
    @Test fun qrisBelumTerunduh() = layar("qris_belum_terunduh", samplePayment(PaymentMethod.QRIS).copy(storeQris = StoreQrisStatus.NOT_DOWNLOADED))
    @Test fun qrisBelumDiunggah() = layar("qris_belum_diunggah", tunai.copy(storeQris = StoreQrisStatus.NOT_UPLOADED))
    @Test fun tempoHp() = layar("tempo", tempo, "bayar-tempo-7")
    @Test @Config(qualifiers = HP_GELAP) fun tempoDitolakGelap() = layar("tempo_ditolak_gelap", ditolak, "bayar-tempo-7")
    @Test fun tempoOffline() = layar("tempo_offline", ditolak.copy(isOfflineMode = true), "bayar-tempo-7")
    @Test fun tempoTanpaPelanggan() = layar("tempo_tanpa_pelanggan", samplePayment(PaymentMethod.HUTANG).copy(selectedCustomer = null))
    @Test fun dpHp() = layar("dp", dp, "bayar-tempo-7")
    @Test fun campur() = layar("campur", sampleMixed(), "bayar-rekening-1")
    @Test @Config(qualifiers = HP_GELAP) fun campurQrisGelap() = layar("campur_qris_gelap", sampleMixed(PaymentMethod.QRIS), "bayar-qris-perbesar")
    @Test fun kirim() = layar("kirim", tunai.withDelivery(), "bayar-kirim-instruksi")
    @Test fun kirimAtas() = layar("kirim_atas", tunai.withDelivery(), "bayar-kirim-alamat")
    @Test fun menyimpan() = layar("menyimpan", tunai.copy(isLoading = true))
    @Test fun belumPasti() = layar("belum_pasti", tunai.copy(uncertainOrderIds = setOf("o")))
    @Test @Config(qualifiers = HP_GELAP) fun belumPastiGelap() = layar("belum_pasti_gelap", tunai.copy(uncertainOrderIds = setOf("o")))
    @Test fun totalBerubah() = layar("total_berubah", tunai.copy(priceChangeNotice = PriceChangeNotice(1_300_000, 1_369_100)))
    @Test fun tanpaShift() = layar("tanpa_shift", tunai.copy(hasActiveCashSession = false))
    @Test fun kosong() = layar("kosong", CheckoutUiState(hasActiveCashSession = true))

    @Test @Config(qualifiers = TEGAK) fun tegak() = layar("tegak", dp)
    @Test @Config(qualifiers = MENDATAR) fun mendatar() = layar("mendatar", tunai)
    @Test @Config(qualifiers = MENDATAR) fun mendatarTempo() = layar("mendatar_tempo", tempo)
    @Test @Config(qualifiers = MENDATAR_GELAP) fun mendatarQrisGelap() = layar("mendatar_qris_gelap", samplePayment(PaymentMethod.QRIS))

    private fun qrisBesar(nama: String) = tangkap(nama) {
        QrisTokoSheet(sampleQris(), "Toko Bangunan Demo", BigDecimal("1369074"), canConfirm = true, onConfirm = {}, onDismiss = {})
    }

    @Test fun qrisTokoHp() = qrisBesar("qris_toko")
    @Test @Config(qualifiers = HP_GELAP) fun qrisTokoGelap() = qrisBesar("qris_toko_gelap")
    @Test @Config(qualifiers = MENDATAR) fun qrisTokoMendatar() = qrisBesar("qris_toko_mendatar")
}
