package id.dagara.app.ui.dashboard.owner

import androidx.compose.runtime.Composable
import id.dagara.app.ui.theme.DagaraStatusBarIcons

/**
 * Mengatur warna ikon status bar saat berada di layar owner (putih di header hijau HP,
 * gelap di tata letak tablet yang ujung kiri dan kanannya berlatar terang), lalu mengembalikan
 * konfigurasi sebelumnya saat layar dilepas. Selama strip Offline tampil ikon selalu terang.
 */
@Composable
internal fun OwnerLightStatusBarIcons() {
    DagaraStatusBarIcons(darkIcons = false)
}

@Composable
internal fun OwnerDarkStatusBarIcons() {
    DagaraStatusBarIcons(darkIcons = true)
}
