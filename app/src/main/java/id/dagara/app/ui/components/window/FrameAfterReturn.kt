package id.dagara.app.ui.components.window

import android.view.Choreographer
import androidx.activity.ComponentActivity
import androidx.core.view.doOnPreDraw
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver

/**
 * Memesan satu frame lagi pada gambar pertama setiap kali aplikasi kembali ke depan.
 *
 * HP Xiaomi (MIUI, `persist.sys.disable_bganimate`) tidak menjadwalkan frame yang dipesan selama jendela belum punya permukaan.
 * Compose memesannya sebelum itu dan tidak mengulang, jadi layar berhenti berubah sampai disentuh: penutup kunci yang sudah
 * dilepas tetap terlihat. Saat `doOnPreDraw` permukaannya sudah ada, jadi frame ini pasti datang dan pesanan Compose ikut jalan.
 */
internal fun ComponentActivity.drawAgainAfterReturn() {
    lifecycle.addObserver(
        LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) {
                window.decorView.doOnPreDraw { Choreographer.getInstance().postFrameCallback { } }
            }
        },
    )
}
