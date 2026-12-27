package id.dagara.app.ui.barcode

import android.view.KeyEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.onPreviewKeyEvent

internal fun scannedCodeIgnored(code: String) = "Barcode $code tidak dibaca sebagai angka. Isi lagi bila perlu."

/**
 * Mengenali barcode yang dipindai selagi kolom angka diisi. Alat pemindai mengetik seperti papan ketik, jadi 1500 atau 0012
 * terlanjur masuk sebagai jumlah; [onScanned] menerima kode itu dan isi kolom sebelum pindaian.
 */
internal class FieldScanGuard(private val onScanned: (code: String, before: String) -> Unit) {
    private val series = StringBuilder()
    private var seriesStart = ""
    private var burstLength = 0
    private var lastKeyAt = 0L

    /** [text] = isi kolom sebelum tombol ini. `true` = Enter penutup pindaian, sudah ditangani. */
    fun onKey(action: Int, keyCode: Int, unicodeChar: Int, timestamp: Long, text: String): Boolean {
        if (action != KeyEvent.ACTION_DOWN) return false
        val gap = if (series.isEmpty()) 0L else timestamp - lastKeyAt
        if (gap > SERIES_GAP_MS) clear()
        if (keyCode in END_KEYS) {
            val isScan = gap <= SCANNER_GAP_MS && burstLength >= if (burstLength == series.length) MIN_CODE_LENGTH else MIN_BURST_LENGTH
            // Bluetooth bisa tersendat di tengah kode, jadi semua huruf yang beruntun ikut ditarik.
            if (isScan) onScanned(series.toString(), seriesStart)
            clear()
            return isScan
        }
        if (unicodeChar <= 0 || Character.isISOControl(unicodeChar)) return false
        if (series.isEmpty()) seriesStart = text
        if (series.isEmpty() || gap > SCANNER_GAP_MS) burstLength = 0
        series.appendCodePoint(unicodeChar)
        burstLength++
        lastKeyAt = timestamp
        return false
    }

    private fun clear() {
        series.clear()
        burstLength = 0
    }

    private companion object {
        const val SERIES_GAP_MS = 2_000L
        const val SCANNER_GAP_MS = 100L
        const val MIN_CODE_LENGTH = 3
        const val MIN_BURST_LENGTH = 4
        val END_KEYS = setOf(KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_TAB)
    }
}

/** Barcode yang terpindai ke kolom angka ini ditarik lagi; [onScanned] mengembalikan isi sebelumnya. */
@Composable
internal fun Modifier.withoutScannedCodes(text: String, onScanned: (code: String, before: String) -> Unit): Modifier {
    val currentText by rememberUpdatedState(text)
    val currentOnScanned by rememberUpdatedState(onScanned)
    val guard = remember { FieldScanGuard { code, before -> currentOnScanned(code, before) } }
    return onPreviewKeyEvent { event ->
        val key = event.nativeKeyEvent
        guard.onKey(key.action, key.keyCode, key.unicodeChar, key.eventTime, currentText)
    }
}
