package id.dagara.app.ui.produk.daftar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

/**
 * Teks pencarian Daftar produk dan penangkap alat pemindai.
 *
 * Alat pemindai bekerja seperti papan ketik: huruf datang sangat cepat dan diakhiri Enter. Karena itu
 * teks disimpan langsung di sini (tidak menunggu ViewModel) supaya tidak ada huruf hilang, dan Enter
 * selalu ditelan supaya tidak menekan tombol atau baris yang sedang difokus.
 */
@Stable
internal class ProdukSearchState(initialText: String = "", initiallyOpen: Boolean = false) {
    var value by mutableStateOf(TextFieldValue(initialText, TextRange(initialText.length)))
        private set
    var isOpen by mutableStateOf(initiallyOpen || initialText.isNotEmpty())
        private set

    /** Dibuka lewat ikon cari: kolom langsung difokus dan papan ketik muncul. */
    var focusOnOpen by mutableStateOf(false)
        private set
    var isFieldFocused by mutableStateOf(false)
        private set

    /** Huruf sedang diterima layar (bukan kolom cari), sampai Enter atau kolom difokus. */
    private var isCapturing = false
    private var swallowEnterUp = false

    var onTextChanged: (String) -> Unit = {}
    var onSubmit: (String) -> Unit = {}

    fun open() {
        isOpen = true
        focusOnOpen = true
    }

    fun close() {
        value = TextFieldValue()
        isOpen = false
        focusOnOpen = false
        isFieldFocused = false
        isCapturing = false
        onSubmit("")
    }

    fun onFieldValueChange(new: TextFieldValue) {
        val textChanged = new.text != value.text
        value = new
        if (textChanged) onTextChanged(new.text)
    }

    fun onFieldFocusChanged(focused: Boolean) {
        isFieldFocused = focused
        if (focused) isCapturing = false
    }

    /** Menjalankan pencarian, lalu memilih semua teks supaya pindaian berikutnya langsung menggantikannya. */
    fun submit() {
        isCapturing = false
        value = value.copy(selection = TextRange(0, value.text.length))
        onSubmit(value.text)
    }

    /** Dipasang di akar layar sebagai `onPreviewKeyEvent`; `true` = tombol sudah ditangani. */
    fun onRootKeyEvent(event: KeyEvent): Boolean {
        val isEnter = event.key == Key.Enter || event.key == Key.NumPadEnter
        if (event.type == KeyEventType.KeyUp) {
            if (isEnter && swallowEnterUp) {
                swallowEnterUp = false
                return true
            }
            return false
        }
        if (event.type != KeyEventType.KeyDown) return false
        if (isEnter) {
            if (!isCapturing && !isFieldFocused) return false
            swallowEnterUp = true
            submit()
            return true
        }
        if (isFieldFocused) return false
        if (isCapturing && event.key == Key.Backspace) {
            capture(value.text.dropLast(1))
            return true
        }
        if (event.isCtrlPressed || event.isAltPressed || event.isMetaPressed) return false
        val codePoint = event.utf16CodePoint
        if (codePoint == 0 || Character.isISOControl(codePoint)) return false
        // Spasi tanpa huruf sebelumnya tetap berarti "tekan" bagi pengguna papan ketik.
        if (!isCapturing && Character.isWhitespace(codePoint)) return false
        capture((if (isCapturing) value.text else "") + String(Character.toChars(codePoint)))
        return true
    }

    private fun capture(text: String) {
        isCapturing = true
        focusOnOpen = false
        isOpen = true
        value = TextFieldValue(text, TextRange(text.length))
        onTextChanged(text)
    }

    companion object {
        val Saver = listSaver<ProdukSearchState, Any>(
            save = { listOf(it.value.text, it.isOpen) },
            restore = { ProdukSearchState(it[0] as String, it[1] as Boolean) },
        )
    }
}

@Composable
internal fun rememberProdukSearchState(
    initialText: String,
    onTextChanged: (String) -> Unit,
    onSubmit: (String) -> Unit,
): ProdukSearchState {
    val state = rememberSaveable(saver = ProdukSearchState.Saver) { ProdukSearchState(initialText) }
    val changed by rememberUpdatedState(onTextChanged)
    val submitted by rememberUpdatedState(onSubmit)
    remember(state) {
        state.onTextChanged = { changed(it) }
        state.onSubmit = { submitted(it) }
        state
    }
    return state
}
