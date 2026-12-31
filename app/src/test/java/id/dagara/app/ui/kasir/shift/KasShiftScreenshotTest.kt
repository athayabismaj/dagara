package id.dagara.app.ui.kasir.shift

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.data.cash.LastShift
import id.dagara.app.data.repository.ApproverOption
import id.dagara.app.ui.kasir.jual.KasirPayBar
import id.dagara.app.ui.kasir.jual.KasirShiftNeeded
import id.dagara.app.ui.kasir.keranjang.PersetujuanPemilikUiState
import id.dagara.app.ui.kasir.shell.KasirMenu
import id.dagara.app.ui.kasir.shell.KasirShell
import id.dagara.app.ui.kasir.shift.components.PersetujuanBukaShiftSheet
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.LocalDagaraColors
import java.time.ZoneId
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val GELAP = "w390dp-h844dp-night-mdpi"
private const val TEGAK = "w820dp-h1180dp-mdpi"
private const val MENDATAR = "w1180dp-h820dp-mdpi"
private const val MENDATAR_GELAP = "w1180dp-h820dp-night-mdpi"

/** Gambar untuk diperiksa mata: build/roborazzi/kas_shift_*.png. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class KasShiftScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private fun layar(nama: String, state: KasShiftUiState) = tangkap(nama) {
        KasirShell("Budi Santoso", "KASIR", KasirMenu.KAS_SHIFT, {}) { KasShiftScreen(state, onAction = {}) }
    }

    private fun tangkap(nama: String, isi: @Composable () -> Unit) {
        rule.setContent { DagaraTheme { isi() } }
        rule.waitForIdle()
        rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/roborazzi/kas_shift_$nama.png", roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
    }

    private fun tutup(counted: String, note: String = "") = sampleRunning.copy(sheet = KasShiftSheet.Close(CloseForm(counted, note)))
    private val keluar = KasShiftSheet.Entry(EntryForm(amount = "50000", note = "Galon 2 buah"))

    @Test fun buka() = layar("buka", sampleRunning)
    @Test @Config(qualifiers = GELAP) fun bukaGelap() = layar("buka_gelap", sampleRunning)
    @Test fun offline() = layar("offline", sampleOffline)
    @Test @Config(qualifiers = GELAP) fun offlineGelap() = layar("offline_gelap", sampleOffline)
    @Test fun mencocokkan() = layar("mencocokkan", sampleMatching)
    @Test fun belumPasti() = layar("belum_pasti", sampleUncertain)
    @Test fun sembunyi() = layar("sembunyi", sampleRunning.copy(areAmountsHidden = true))
    @Test fun kosong() = layar("kosong", sampleRunning.edit { copy(activities = emptyList()) })
    @Test fun memuat() = layar("memuat", KasShiftUiState())
    @Test fun gagal() = layar("gagal", KasShiftUiState(page = KasShiftPage.Failed("Periksa internet, lalu coba lagi.")))
    @Test fun belumDibuka() = layar("belum_dibuka", sampleClosed.copy(openingCash = "200000"))
    @Test @Config(qualifiers = GELAP) fun belumDibukaGelap() = layar("belum_dibuka_gelap", sampleClosed)
    @Test fun ditutupPemilik() = layar("ditutup_pemilik", sampleClosed.copy(page = KasShiftPage.Closed(LastShift(shiftNow.toEpochMilli(), null, null, sampleClosedByOther))))
    @Test fun lembarDitutupPemilik() = layar("lembar_ditutup_pemilik", sampleClosed.copy(sheet = KasShiftSheet.ClosedByOther(sampleClosedByOther)))
    private val tutupToko = sampleClosed.copy(openingCash = "300000", shopClosed = ShopClosed(java.time.Instant.parse("2026-12-25T01:00:00Z")))
    @Test fun tokoTutup() = layar("toko_tutup", tutupToko)
    @Test @Config(qualifiers = GELAP) fun tokoTutupGelap() = layar("toko_tutup_gelap", tutupToko)
    @Test @Config(fontScale = 1.5f) fun tokoTutupHurufBesar() = layar("toko_tutup_huruf_besar", tutupToko)
    @Test @Config(qualifiers = MENDATAR) fun mendatarTokoTutup() = layar("mendatar_toko_tutup", tutupToko)
    @Test @Config(qualifiers = MENDATAR_GELAP) fun mendatarTokoTutupGelap() = layar("mendatar_toko_tutup_gelap", tutupToko)

    private val diLuarJam = sampleClosed.copy(isOffline = true, isOutsideHours = true)
    @Test fun diLuarJam() = layar("di_luar_jam", diLuarJam)
    @Test @Config(qualifiers = GELAP) fun diLuarJamGelap() = layar("di_luar_jam_gelap", diLuarJam)
    @Test @Config(qualifiers = MENDATAR) fun mendatarDiLuarJam() = layar("mendatar_di_luar_jam", diLuarJam)
    @Test fun lewatTutup() = layar("lewat_tutup", sampleRunning.copy(isPastClosing = true))
    @Test @Config(qualifiers = GELAP) fun lewatTutupGelap() = layar("lewat_tutup_gelap", sampleRunning.copy(isPastClosing = true))
    @Test @Config(qualifiers = MENDATAR) fun mendatarLewatTutup() = layar("mendatar_lewat_tutup", sampleRunning.copy(isPastClosing = true))

    private fun pin(nama: String) = tangkap(nama) {
        KasirShell("Budi Santoso", "KASIR", KasirMenu.KAS_SHIFT, {}) { KasShiftScreen(tutupToko, onAction = {}) }
        PersetujuanBukaShiftSheet(
            tutupToko, PersetujuanPemilikUiState(owners = listOf(ApproverOption("1", "Hendra Wijaya")), ownerId = "1", pin = "1234"),
            onSelectOwner = {}, onPinChanged = {}, onSubmit = {}, onRetry = {}, onDismiss = {},
        )
    }
    @Test fun pinPemilik() = pin("pin_pemilik")
    @Test @Config(qualifiers = GELAP) fun pinPemilikGelap() = pin("pin_pemilik_gelap")
    @Test @Config(qualifiers = MENDATAR) fun mendatarPinPemilik() = pin("mendatar_pin_pemilik")

    @Test fun rincian() = layar("rincian", sampleRunning.copy(sheet = KasShiftSheet.Details))
    @Test @Config(qualifiers = GELAP) fun rincianGelap() = layar("rincian_gelap", sampleOffline.copy(sheet = KasShiftSheet.Details))
    @Test fun kasKeluar() = layar("kas_keluar", sampleRunning.copy(sheet = keluar))
    @Test @Config(qualifiers = GELAP) fun kasKeluarGelap() = layar("kas_keluar_gelap", sampleRunning.copy(sheet = keluar))
    @Test fun kasLebih() = layar("kas_lebih", sampleRunning.copy(sheet = KasShiftSheet.Entry(EntryForm(amount = "2000000"))))
    @Test fun catatan() = layar("catatan", sampleRunning.copy(sheet = KasShiftSheet.Activity("out")))
    @Test fun batalkan() = layar("batalkan", sampleRunning.copy(sheet = KasShiftSheet.CancelActivity("out", "Salah jumlah")))
    @Test fun belumBeres() = layar("belum_beres", sampleUncertain.copy(sheet = KasShiftSheet.Unfinished(sampleUncertain.unfinishedItems())))
    @Test fun tutupKosong() = layar("tutup_kosong", tutup(""))
    @Test fun tutupKurang() = layar("tutup_kurang", tutup("400000"))
    @Test @Config(qualifiers = GELAP) fun tutupKurangGelap() = layar("tutup_kurang_gelap", tutup("400000"))
    @Test fun tutupCocok() = layar("tutup_cocok", tutup("1506000"))
    @Test fun hasil() = layar("hasil", sampleClosed.copy(sheet = KasShiftSheet.Result(1, sampleResult)))
    @Test @Config(qualifiers = GELAP) fun hasilGelap() = layar("hasil_gelap", sampleClosed.copy(sheet = KasShiftSheet.Result(1, sampleResult)))
    @Test @Config(fontScale = 1.5f) fun hurufBesar() = layar("huruf_besar", sampleRunning)

    @Test fun kasirDitutupPemilik() = tangkap("kasir_ditutup_pemilik") {
        Box(Modifier.background(LocalDagaraColors.current.permukaan).padding(16.dp)) {
            KasirShiftNeeded(KasirPayBar.NeedShift(true, sampleClosedByOther.closedText(shiftNow, ZoneId.of("Asia/Jakarta")), hasCart = true), {}, LocalDagaraColors.current)
        }
    }

    @Test @Config(qualifiers = MENDATAR) fun mendatar() = layar("mendatar", sampleRunning)
    @Test @Config(qualifiers = MENDATAR_GELAP) fun mendatarGelap() = layar("mendatar_gelap", sampleOffline)
    @Test @Config(qualifiers = MENDATAR) fun mendatarTutup() = layar("mendatar_tutup", tutup("400000"))
    @Test @Config(qualifiers = MENDATAR) fun mendatarBelumDibuka() = layar("mendatar_belum_dibuka", sampleClosed)
    @Test @Config(qualifiers = TEGAK) fun tegak() = layar("tegak", sampleOffline)
    @Test @Config(qualifiers = TEGAK) fun tegakKasKeluar() = layar("tegak_kas_keluar", sampleRunning.copy(sheet = keluar))
}
