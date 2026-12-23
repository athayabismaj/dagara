package id.dagara.app.ui.produk.shared

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

/**
 * Dipanggil setiap layar tampil lagi: pertama dibuka, kembali dari layar lain, atau aplikasi dibuka lagi.
 * Dipakai supaya perubahan di layar lain (edit harga, opname, barang masuk) langsung terlihat.
 */
@Composable
internal fun OnScreenResumed(onResumed: () -> Unit) {
    val callback by rememberUpdatedState(onResumed)
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { callback() }
}
