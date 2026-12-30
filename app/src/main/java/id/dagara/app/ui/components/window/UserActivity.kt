package id.dagara.app.ui.components.window

import android.os.Build
import android.view.ActionMode
import android.view.KeyEvent
import android.view.KeyboardShortcutGroup
import android.view.Menu
import android.view.MotionEvent
import android.view.Window
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputConnectionWrapper
import android.view.inputmethod.TextAttribute
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.window.DialogWindowProvider

/** Mencatat bahwa aplikasi sedang dipakai, supaya hitungan kunci otomatis mulai lagi; `null` di pratinjau. */
private val LocalOnUserActivity = staticCompositionLocalOf<(() -> Unit)?> { null }

/**
 * Seperti `setContent`, tetapi [onUserActivity] juga dipanggil untuk yang tidak lewat jendela utama: ketikan dari papan ketik HP,
 * serta sentuhan di dialog dan lembar yang memakai [CountActivityInThisWindow]. Isinya juga dijamin tergambar lagi setiap kali
 * aplikasi kembali ke depan, lihat [drawAgainAfterReturn].
 */
internal fun ComponentActivity.setAppContent(onUserActivity: () -> Unit, content: @Composable () -> Unit) {
    drawAgainAfterReturn()
    setContent { CountUserActivity(onUserActivity, content) }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun CountUserActivity(onUserActivity: () -> Unit, content: @Composable () -> Unit) {
    val typing = remember(onUserActivity) {
        PlatformTextInputInterceptor { request, next ->
            next.startInputMethod(
                PlatformTextInputMethodRequest { info -> CountingInputConnection(request.createInputConnection(info), onUserActivity) },
            )
        }
    }
    CompositionLocalProvider(LocalOnUserActivity provides onUserActivity) {
        InterceptPlatformTextInput(typing, content)
    }
}

/** Dialog dan lembar punya jendela sendiri, jadi sentuhannya tidak sampai ke halaman di bawahnya. */
@Composable
internal fun CountActivityInThisWindow() {
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window ?: return
    CountActivityIn(window)
}

/** Untuk jendela yang dibuat sendiri, mis. pop up notif. */
@Composable
internal fun CountActivityIn(window: Window) {
    val onUserActivity = LocalOnUserActivity.current ?: return
    DisposableEffect(window, onUserActivity) {
        val original = window.callback
        val counting = original?.let { CountingWindowCallback(it, onUserActivity) }
        if (counting != null) window.callback = counting
        onDispose { if (counting != null && window.callback === counting) window.callback = original }
    }
}

/** Hanya memberi tahu; setiap sentuhan dan tombol tetap ditangani [original] seperti biasa. */
private class CountingWindowCallback(
    private val original: Window.Callback,
    private val onUserActivity: () -> Unit,
) : Window.Callback by original {
    override fun dispatchTouchEvent(event: MotionEvent?): Boolean {
        onUserActivity()
        return original.dispatchTouchEvent(event)
    }

    override fun dispatchKeyEvent(event: KeyEvent?): Boolean {
        onUserActivity()
        return original.dispatchKeyEvent(event)
    }

    // Metode Java yang punya isi bawaan tidak ikut diteruskan oleh `by`.
    override fun onProvideKeyboardShortcuts(data: MutableList<KeyboardShortcutGroup>?, menu: Menu?, deviceId: Int) =
        original.onProvideKeyboardShortcuts(data, menu, deviceId)

    override fun onPointerCaptureChanged(hasCapture: Boolean) = original.onPointerCaptureChanged(hasCapture)

    override fun onWindowStartingActionMode(callback: ActionMode.Callback?, type: Int): ActionMode? =
        original.onWindowStartingActionMode(callback, type)
}

/** Isi ketikannya tidak dibaca maupun disimpan. */
private class CountingInputConnection(
    original: InputConnection,
    private val onUserActivity: () -> Unit,
) : InputConnectionWrapper(original, false) {
    override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
        onUserActivity()
        return super.commitText(text, newCursorPosition)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    override fun commitText(text: CharSequence, newCursorPosition: Int, textAttribute: TextAttribute?): Boolean {
        onUserActivity()
        return super.commitText(text, newCursorPosition, textAttribute)
    }

    override fun setComposingText(text: CharSequence?, newCursorPosition: Int): Boolean {
        onUserActivity()
        return super.setComposingText(text, newCursorPosition)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    override fun setComposingText(text: CharSequence, newCursorPosition: Int, textAttribute: TextAttribute?): Boolean {
        onUserActivity()
        return super.setComposingText(text, newCursorPosition, textAttribute)
    }

    override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
        onUserActivity()
        return super.deleteSurroundingText(beforeLength, afterLength)
    }

    override fun sendKeyEvent(event: KeyEvent?): Boolean {
        onUserActivity()
        return super.sendKeyEvent(event)
    }

    override fun performEditorAction(editorAction: Int): Boolean {
        onUserActivity()
        return super.performEditorAction(editorAction)
    }
}
