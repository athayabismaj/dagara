package id.dagara.app.ui.statussinkron

import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/** Tinggi status bar palsu untuk test (qualifier `mdpi`: 1 px = 1 dp). */
internal val TestStatusBarHeight = 24.dp

/**
 * Mengirim inset status bar ke view Compose agar `WindowInsets.statusBars` pada layar berisi nilai
 * seperti di perangkat. Robolectric tidak memberi inset bawaan, sehingga tanpa ini jarak atas yang
 * dobel atau terpotong tidak akan terlihat di test.
 */
internal class StatusBarInsetInjector {
    private var view: View? = null

    @Composable
    fun Capture() {
        view = LocalView.current
    }

    fun inject(rule: ComposeContentTestRule, heightPx: Int = TestStatusBarHeight.value.toInt()) {
        rule.waitForIdle()
        rule.runOnUiThread {
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, heightPx, 0, 0))
                .setVisible(WindowInsetsCompat.Type.statusBars(), true)
                .build()
            ViewCompat.dispatchApplyWindowInsets(checkNotNull(view) { "Capture() belum dipanggil" }, insets)
        }
        rule.waitForIdle()
    }
}

/** Sisi atas teks/ikon berlabel paling atas di isi halaman (di bawah strip), dalam dp. */
internal fun ComposeContentTestRule.topmostContentTop(): Float {
    val nodes = onAllNodes(
        hasAnyAncestor(hasTestTag(STATUS_FRAME_CONTENT_TAG)) and
            (hasText("", substring = true) or hasContentDescription("", substring = true)),
        useUnmergedTree = true,
    ).fetchSemanticsNodes()
    val tops = nodes
        .map { it.boundsInRoot }
        .filter { it.width > 0f && it.height > 0f && it.bottom > 0f }
        .map { it.top / density.density }
    check(tops.isNotEmpty()) { "Tidak ada teks di isi halaman" }
    return tops.min()
}
