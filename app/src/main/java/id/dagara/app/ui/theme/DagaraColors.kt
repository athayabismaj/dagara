package id.dagara.app.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

@Immutable
data class DagaraColorTokens(
    val latar: Color,
    val permukaan: Color,
    val headerSidebarBilahBawah: Color,
    val teks: Color,
    val teksKedua: Color,
    val teksContoh: Color,
    val garis: Color,
    val garisHeader: Color,
    val garisKolom: Color,
    val garisHover: Color,
    val titikKosong: Color,
    val tombol: Color,
    val tombolTekan: Color,
    val teksTombol: Color,
    val fokus: Color,
    val tautan: Color,
    val hijau: Color,
    val latarHijau: Color,
    val penggunaTerpilih: Color,
    val hover: Color,
    val jalurSegmented: Color,
    val pilSegmentedAktif: Color,
    val jalurPeran: Color,
    val pilPeran: Color,
    val latarProfil: Color,
    val avatar: Color,
    val tombolAngkaSorot: Color,
    val kakiKartu: Color,
    val garisBantuGrafik: Color,
    val jalurBilah: Color,
    val merah: Color,
    val latarMerah: Color,
    val kuning: Color,
    val teksPeringatan: Color,
    val latarKuning: Color,
    val titikLonceng: Color,
    val titikHijauSesi: Color,
    val lapisanGelap: Color,
    val panelMerek: Color,
    val garisPanelMerek: Color,
    val teksPanelMerek: Color,
    val notaBelakang: Color,
    val notaBelakangLipatan: Color,
    val toast: Color,
    val teksToast: Color,
    val toastIkonSukses: Color,
    /** Pop up notif (desain PIN `notif`, `garisNotif`, `keteranganNotif`). */
    val notif: Color,
    val garisNotif: Color,
    val keteranganNotif: Color,
    val kotakNotifBerhasil: Color,
    val ikonNotifBerhasil: Color,
    val kotakNotifTertahan: Color,
    val ikonNotifTertahan: Color,
    val kotakNotifInfo: Color,
    val ikonNotifInfo: Color,
    val bayanganNotif: Color,
    /** Latar baris/sel yang sedang disentuh (desain Produk `disentuh`). */
    val disentuh: Color,
    /** Latar pil & lingkaran pilihan terpilih di lembar filter (desain Keuangan `pilihanTerpilih`). */
    val pilihanTerpilih: Color,
    /** Latar label "Nonaktif" tipis yang menyatu dengan kartu (desain Keuangan `labelNonaktif`). */
    val labelNonaktif: Color,
    /** Kerangka berdenyut saat angka dimuat. */
    val kerangkaMemuat: Color,
    /** Tombol utama hijau di kedua mode (FAB dan tombol Tambah produk). */
    val tombolHijau: Color,
    val tombolHijauTekan: Color,
    val teksTombolHijau: Color,
    /** Nyala sesaat baris yang baru ditambah atau diubah (desain Kategori & satuan, `tautan` 12%). */
    val nyalaBarisBaru: Color,
    /** Latar status bar + strip saat Offline (desain `statusOffline`). */
    val statusOffline: Color,
    /** Strip "Online" sesaat setelah tersambung lagi. */
    val statusOnline: Color,
    val teksStatusOffline: Color,
    /** Tombol bundar Gagal sinkron. */
    val tombolPeringatan: Color,
    val tombolPeringatanDisentuh: Color,
    val ikonTombolPeringatan: Color,
    val garisTombolPeringatan: Color,
    val teksLencanaPeringatan: Color,
    /** Garis titik PIN yang belum terisi di layar PIN (desain PIN `titikKosong`). */
    val titikPinKosong: Color,
    /** Tombol angka layar PIN saat ditekan. */
    val tombolAngkaTekan: Color,
    /** Angka papan saat PIN terkunci. */
    val angkaTerkunci: Color,
    val isDark: Boolean,
) {
    val salah: Color get() = merah
    /** Titik status aman (stok di atas minimum). */
    val titikAman: Color get() = titikHijauSesi
    val grafikDanPenandaAktif: Color get() = hijau
    /** Latar tombol bundar Menyinkronkan (latar kartu). */
    val tombolSinkron: Color get() = permukaan
    /** Isi cincin progres dan centang Selesai. */
    val progres: Color get() = hijau
    val jalurProgres: Color get() = garis
    val angkaProgres: Color get() = teks
    /** Lencana "!" dan ikon segitiga Gagal sinkron (`amber`). */
    val lencanaPeringatan: Color get() = kuning
    /** Warna segmen Umur tagihan (desain Keuangan `warna.json`). */
    val umurBelum: Color get() = Color(0xFF2FB37A)
    val umur30: Color get() = Color(0xFFE8A33D)
    val umur60: Color get() = if (isDark) Color(0xFFE5743D) else Color(0xFFD9622B)
    val umurLebih: Color get() = merah
    /** Tombol Batalkan pembayaran di dialog (desain Keuangan `warna.json`). */
    val tombolMerah: Color get() = merah
    val tombolMerahTekan: Color get() = if (isDark) Color(0xFFFB8A80) else Color(0xFF912018)
    val teksTombolMerah: Color get() = if (isDark) Color(0xFF121212) else Color(0xFFFFFFFF)
}

val LightDagaraColors = DagaraColorTokens(
    latar = Color(0xFFF4F1EA),
    permukaan = Color(0xFFFFFFFF),
    headerSidebarBilahBawah = Color(0xFFFFFFFF),
    teks = Color(0xFF12382B),
    teksKedua = Color(0xFF5A6A62),
    teksContoh = Color(0xFF8D978F),
    garis = Color(0xFFE4DED1),
    garisHeader = Color(0xFFD3CBBA),
    garisKolom = Color(0xFFD3CBBA),
    garisHover = Color(0xFFBEB6A5),
    titikKosong = Color(0xFFBEB6A5),
    tombol = Color(0xFF1F6B52),
    tombolTekan = Color(0xFF185A45),
    teksTombol = Color(0xFFFFFFFF),
    fokus = Color(0xFF1F6B52),
    tautan = Color(0xFF1F6B52),
    hijau = Color(0xFF1F6B52),
    latarHijau = Color(0xFFE5EFE9),
    penggunaTerpilih = Color(0xFFE5EFE9),
    hover = Color(0xFFF1EDE4),
    jalurSegmented = Color(0xFFF1EDE4),
    pilSegmentedAktif = Color(0xFFFFFFFF),
    jalurPeran = Color(0xFFE8E2D5),
    pilPeran = Color(0xFFFFFFFF),
    latarProfil = Color(0xFFECE7DC),
    avatar = Color(0xFFE8E2D5),
    tombolAngkaSorot = Color(0x0D12382B),
    kakiKartu = Color(0xFFFAF8F3),
    garisBantuGrafik = Color(0xFFDDD6C8),
    jalurBilah = Color(0xFFD9D2C3),
    merah = Color(0xFFB42318),
    latarMerah = Color(0xFFFDECEA),
    kuning = Color(0xFF9A6206),
    teksPeringatan = Color(0xFF7A4B0A),
    latarKuning = Color(0xFFFBEFD6),
    titikLonceng = Color(0xFFE8A33D),
    titikHijauSesi = Color(0xFF2FB37A),
    lapisanGelap = Color(0x6B0A1E16),
    panelMerek = Color(0xFF1F6B52),
    garisPanelMerek = Color.Transparent,
    teksPanelMerek = Color(0xFFF4F1EA),
    notaBelakang = Color(0xFF2C7C61),
    notaBelakangLipatan = Color(0xFF246A52),
    toast = Color(0xFF12382B),
    teksToast = Color(0xFFF4F1EA),
    toastIkonSukses = Color(0xFF8FD1B3),
    notif = Color(0xFFFFFFFF),
    garisNotif = Color(0xFFE4DED1),
    keteranganNotif = Color(0xFF5A6A62),
    kotakNotifBerhasil = Color(0xFF1F6B52),
    ikonNotifBerhasil = Color(0xFFFFFFFF),
    kotakNotifTertahan = Color(0xFFF2B441),
    ikonNotifTertahan = Color(0xFF3D2900),
    kotakNotifInfo = Color(0xFF5A6A62),
    ikonNotifInfo = Color(0xFFFFFFFF),
    bayanganNotif = Color(0xFF0A1E16),
    disentuh = Color(0xFFF1EDE4),
    pilihanTerpilih = Color(0xFFF2F8F4),
    labelNonaktif = Color(0x175A6A62),
    kerangkaMemuat = Color(0xFFECE7DC),
    tombolHijau = Color(0xFF1F6B52),
    tombolHijauTekan = Color(0xFF185A45),
    teksTombolHijau = Color(0xFFFFFFFF),
    nyalaBarisBaru = Color(0x1F1F6B52),
    statusOffline = Color(0xFF3A4540),
    statusOnline = Color(0xFF1F6B52),
    teksStatusOffline = Color(0xFFFFFFFF),
    tombolPeringatan = Color(0xFFFBEFD6),
    tombolPeringatanDisentuh = Color(0xFFF6E2BA),
    ikonTombolPeringatan = Color(0xFF7A4D05),
    garisTombolPeringatan = Color(0xFFEBD3A0),
    teksLencanaPeringatan = Color(0xFFFFFFFF),
    titikPinKosong = Color(0xFF958E7E),
    tombolAngkaTekan = Color(0xFFEDE8DD),
    angkaTerkunci = Color(0xFFB9B3A5),
    isDark = false,
)

val DarkDagaraColors = DagaraColorTokens(
    latar = Color(0xFF121212),
    permukaan = Color(0xFF1E1E1E),
    headerSidebarBilahBawah = Color(0xFF1A1A1A),
    teks = Color(0xFFEDEDED),
    teksKedua = Color(0xFFA3A3A3),
    teksContoh = Color(0xFF8A8A8A),
    garis = Color(0xFF2E2E2E),
    garisHeader = Color(0xFF3A3A3A),
    garisKolom = Color(0xFF3A3A3A),
    garisHover = Color(0xFF4A4A4A),
    titikKosong = Color(0xFF5C5C5C),
    tombol = Color(0xFFEDEDED),
    tombolTekan = Color(0xFFFFFFFF),
    teksTombol = Color(0xFF121212),
    fokus = Color(0xFF8FD1B3),
    tautan = Color(0xFF8FD1B3),
    hijau = Color(0xFF8FD1B3),
    latarHijau = Color(0x248FD1B3),
    penggunaTerpilih = Color(0xFF2A2A2A),
    hover = Color(0xFF242424),
    jalurSegmented = Color(0xFF121212),
    pilSegmentedAktif = Color(0xFF2A2A2A),
    jalurPeran = Color(0xFF121212),
    pilPeran = Color(0xFF2A2A2A),
    latarProfil = Color(0xFF2A2A2A),
    avatar = Color(0xFF2A2A2A),
    tombolAngkaSorot = Color(0x0FFFFFFF),
    kakiKartu = Color(0xFF1A1A1A),
    garisBantuGrafik = Color(0xFF333333),
    jalurBilah = Color(0xFF2E2E2E),
    merah = Color(0xFFF97066),
    latarMerah = Color(0x1FF97066),
    kuning = Color(0xFFF2C37A),
    teksPeringatan = Color(0xFFF2C37A),
    latarKuning = Color(0x24E8A33D),
    titikLonceng = Color(0xFFE8A33D),
    titikHijauSesi = Color(0xFF2FB37A),
    lapisanGelap = Color(0x99000000),
    panelMerek = Color(0xFF1A1A1A),
    garisPanelMerek = Color(0xFF2E2E2E),
    teksPanelMerek = Color(0xFFEDEDED),
    notaBelakang = Color(0xFF2A2A2A),
    notaBelakangLipatan = Color(0xFF333333),
    toast = Color(0xFFEDEDED),
    teksToast = Color(0xFF121212),
    toastIkonSukses = Color(0xFF1F6B52),
    notif = Color(0xFF262626),
    garisNotif = Color(0xFF3A3A3A),
    keteranganNotif = Color(0xFFA3A3A3),
    kotakNotifBerhasil = Color(0xFF8FD1B3),
    ikonNotifBerhasil = Color(0xFF12382B),
    kotakNotifTertahan = Color(0xFFF2B441),
    ikonNotifTertahan = Color(0xFF3D2900),
    kotakNotifInfo = Color(0xFFA3A3A3),
    ikonNotifInfo = Color(0xFF121212),
    bayanganNotif = Color(0xFF000000),
    disentuh = Color(0xFF2A2A2A),
    pilihanTerpilih = Color(0xFF1A2C24),
    labelNonaktif = Color(0x14EDEDED),
    kerangkaMemuat = Color(0xFF262626),
    tombolHijau = Color(0xFF1F6B52),
    tombolHijauTekan = Color(0xFF247A5E),
    teksTombolHijau = Color(0xFFFFFFFF),
    nyalaBarisBaru = Color(0x1F8FD1B3),
    statusOffline = Color(0xFF474747),
    statusOnline = Color(0xFF247A5E),
    teksStatusOffline = Color(0xFFFFFFFF),
    tombolPeringatan = Color(0xFF33291A),
    tombolPeringatanDisentuh = Color(0xFF3D3120),
    ikonTombolPeringatan = Color(0xFFF2C37A),
    garisTombolPeringatan = Color(0xFF5A4626),
    teksLencanaPeringatan = Color(0xFF121212),
    titikPinKosong = Color(0xFF6E6E6E),
    tombolAngkaTekan = Color(0xFF303030),
    angkaTerkunci = Color(0xFF4A4A4A),
    isDark = true,
)

val LocalDagaraColors = staticCompositionLocalOf { LightDagaraColors }

@Composable
internal fun rememberDagaraColors(): DagaraColorTokens {
    val provided = LocalDagaraColors.current
    return if (provided.isDark || isSystemInDarkTheme()) DarkDagaraColors else provided
}

@Composable
internal fun DagaraSystemBarAppearance(
    lightStatusBars: Boolean,
    lightNavigationBars: Boolean,
) {
    val view = LocalView.current
    if (view.isInEditMode) return
    val effectiveLightStatusBars = lightStatusBars && !LocalStatusStripVisible.current
    DisposableEffect(view, effectiveLightStatusBars, lightNavigationBars) {
        val window = view.context.findHostActivity()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val previousLightStatusBars = controller?.isAppearanceLightStatusBars
        val previousLightNavigationBars = controller?.isAppearanceLightNavigationBars
        if (controller != null) {
            controller.isAppearanceLightStatusBars = effectiveLightStatusBars
            controller.isAppearanceLightNavigationBars = lightNavigationBars
        }
        onDispose {
            if (controller != null) {
                if (previousLightStatusBars != null) {
                    controller.isAppearanceLightStatusBars = previousLightStatusBars
                }
                if (previousLightNavigationBars != null) {
                    controller.isAppearanceLightNavigationBars = previousLightNavigationBars
                }
            }
        }
    }
}

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}
