package id.dagara.app.ui.barcode

import android.view.KeyEvent
import androidx.compose.foundation.focusable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState

/**
 * Pelacak input alat pemindai barcode (USB / Bluetooth, dikenali sebagai papan ketik).
 *
 * Alat mengirim huruf beruntun lalu Enter. Kode selalu diteruskan utuh: jeda pendek di tengah (Bluetooth tersendat) tidak
 * memotongnya, karena sisa potongan bisa kebetulan sama dengan SKU barang lain. Huruf yang tertinggal lebih lama dari
 * [maxDelayBetweenKeysMs] dianggap bukan bagian dari pindaian berikutnya.
 */
class HardwareBarcodeScannerTracker(
    private val maxDelayBetweenKeysMs: Long = 2_000L,
    private val minBarcodeLength: Int = 2,
    private val onBarcodeScanned: (String) -> Unit
) {
    private val buffer = StringBuilder()
    private var lastKeyTimestamp = 0L
    private var slowestGapMs = 0L

    /**
     * [isInField] = sebuah kolom sedang diisi. Di sana hanya deretan huruf serapat alat pemindai yang dianggap pindaian;
     * Enter setelah ketikan tangan diteruskan ke kolomnya.
     */
    fun processKey(
        action: Int,
        keyCode: Int,
        unicodeChar: Int,
        timestamp: Long = System.currentTimeMillis(),
        isInField: Boolean = false,
    ): Boolean {
        if (action != KeyEvent.ACTION_DOWN) return false

        val gap = if (buffer.isEmpty()) 0L else timestamp - lastKeyTimestamp
        if (gap > maxDelayBetweenKeysMs) clear() else slowestGapMs = maxOf(slowestGapMs, gap)

        if (keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER) {
            val scanned = buffer.toString().trim()
            val isScan = scanned.length >= minBarcodeLength && (!isInField || slowestGapMs <= SCANNER_GAP_MS)
            clear()
            if (isScan) onBarcodeScanned(scanned)
            return isScan
        }

        // Semua huruf dicatat, juga yang tidak mungkin ada di SKU: membuangnya bisa mengubah kode menjadi SKU lain.
        if (unicodeChar > 0 && !Character.isISOControl(unicodeChar)) {
            buffer.appendCodePoint(unicodeChar)
            lastKeyTimestamp = timestamp
        }
        return false
    }

    fun clear() {
        buffer.clear()
        lastKeyTimestamp = 0L
        slowestGapMs = 0L
    }

    val currentBuffer: String
        get() = buffer.toString()

    private companion object {
        const val SCANNER_GAP_MS = 100L
    }
}

/**
 * Menangkap alat pemindai di seluruh layar, termasuk selagi kolom di dalamnya aktif ([onScannedInField]; huruf-huruf kodenya
 * sudah masuk ke kolom itu). Layar mengambil fokus kembali setelah kolomnya ditutup, karena tanpa fokus tidak ada huruf yang
 * sampai.
 */
@Composable
fun Modifier.hardwareBarcodeScanner(
    enabled: Boolean = true,
    onScannedInField: ((String) -> Unit)? = null,
    onBarcodeScanned: (String) -> Unit
): Modifier {
    val focusRequester = remember { FocusRequester() }
    var focus by remember { mutableStateOf<FocusState?>(null) }
    val isInField = focus?.let { it.hasFocus && !it.isFocused } == true

    // Pelacaknya satu selama layar hidup; dibuat ulang di tengah pindaian berarti huruf depannya hilang.
    val scanned by rememberUpdatedState(onBarcodeScanned)
    val scannedInField by rememberUpdatedState(onScannedInField)
    val fieldActive by rememberUpdatedState(isInField)
    val tracker = remember {
        HardwareBarcodeScannerTracker { code -> (scannedInField.takeIf { fieldActive } ?: scanned)(code) }
    }

    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val isResumed = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    val hasFocus = focus?.hasFocus == true
    LaunchedEffect(enabled, isResumed, hasFocus) {
        if (!enabled) tracker.clear()
        if (enabled && isResumed && !hasFocus) runCatching { focusRequester.requestFocus() }
    }

    return this
        .onFocusChanged { focus = it }
        .focusRequester(focusRequester)
        .onPreviewKeyEvent { event ->
            if (!enabled) return@onPreviewKeyEvent false
            tracker.processKey(
                action = event.nativeKeyEvent.action,
                keyCode = event.nativeKeyEvent.keyCode,
                unicodeChar = event.nativeKeyEvent.unicodeChar,
                timestamp = event.nativeKeyEvent.eventTime,
                isInField = isInField,
            )
        }
        .focusable()
}
