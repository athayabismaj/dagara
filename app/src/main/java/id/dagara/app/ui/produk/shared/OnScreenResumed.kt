package id.dagara.app.ui.produk.shared

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel

/**
 * Dipanggil setiap layar tampil lagi: pertama dibuka, kembali dari layar lain, atau aplikasi dibuka lagi.
 * Dipakai supaya perubahan di layar lain (edit harga, opname, barang masuk) langsung terlihat.
 */
@Composable
internal fun OnScreenResumed(onResumed: () -> Unit) {
    val callback by rememberUpdatedState(onResumed)
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { callback() }
}

internal class ScreenReturnGate : ViewModel() {
    private var hasLeft = false

    fun markLeft() {
        hasLeft = true
    }

    fun consumeIfReturned(): Boolean {
        if (!hasLeft) return false
        hasLeft = false
        return true
    }
}

/**
 * Dipanggil saat layar tampil lagi setelah ditinggalkan (kembali dari layar lain, pindah aplikasi,
 * atau membuka kunci layar), tetapi tidak pada ON_RESUME pertama saat layar baru dibuka.
 * Dipakai layar yang ViewModel-nya sudah memuat data di `init`.
 */
@Composable
internal fun OnScreenReturned(
    key: String? = null,
    onReturned: () -> Unit,
) {
    val gate: ScreenReturnGate = viewModel(key = key?.let { "screen-return-gate-$it" })
    val lifecycleOwner = LocalLifecycleOwner.current
    val callback by rememberUpdatedState(onReturned)
    DisposableEffect(lifecycleOwner, gate) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> gate.markLeft()
                Lifecycle.Event.ON_RESUME -> if (gate.consumeIfReturned()) callback()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            gate.markLeft()
        }
    }
}
