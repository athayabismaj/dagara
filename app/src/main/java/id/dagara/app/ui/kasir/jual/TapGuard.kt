package id.dagara.app.ui.kasir.jual

import android.os.SystemClock

/** Ketukan kedua yang menyusul cepat diabaikan, supaya tombol yang membuka halaman lain tidak membukanya dua kali. */
internal class TapGuard(
    private val intervalMillis: Long = 800L,
    private val now: () -> Long = SystemClock::elapsedRealtime,
) {
    private var lastTapAt: Long? = null

    fun run(action: () -> Unit) {
        val time = now()
        val last = lastTapAt
        if (last != null && time - last < intervalMillis) return
        lastTapAt = time
        action()
    }
}
