package id.dagara.app.navigation

import android.app.Application
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.core.view.children
import id.dagara.app.ui.components.window.AlertDialog
import id.dagara.app.ui.components.window.CountUserActivity
import id.dagara.app.ui.components.window.DatePickerDialog
import id.dagara.app.ui.components.window.Dialog
import id.dagara.app.ui.components.window.ModalBottomSheet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/** Sentuhan di dialog dan lembar serta ketikan dihitung sebagai aktivitas, walau tidak lewat jendela utama. */
@OptIn(ExperimentalMaterial3Api::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w412dp-h915dp-mdpi")
class AktivitasDiJendelaTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private var tercatat = 0
    private var ditekan = 0

    @Test
    fun `sentuhan di dialog dihitung`() {
        tampilkan { Dialog(onDismissRequest = {}) { Tombol() } }
        harusTercatatDanTombolnyaTetapBekerja()
    }

    @Test
    @Config(sdk = [26])
    fun `sentuhan di dialog dihitung di Android 8`() = `sentuhan di dialog dihitung`()

    @Test
    @Config(sdk = [28])
    fun `sentuhan di dialog dihitung di Android 9`() = `sentuhan di dialog dihitung`()

    @Test
    fun `sentuhan di lembar dihitung`() {
        tampilkan { ModalBottomSheet(onDismissRequest = {}) { Tombol() } }
        sentuhTombol()
        // Tombol di lembar bawaan Compose pun tidak bisa ditekan di Robolectric, jadi yang diperiksa hanya pencatatannya.
        assertTrue("Tercatat $tercatat", tercatat > 0)
    }

    @Test
    @Config(sdk = [28])
    fun `sentuhan di lembar dihitung di Android 9`() = `sentuhan di lembar dihitung`()

    @Test
    fun `sentuhan di dialog konfirmasi dan pilih tanggal dihitung`() {
        var tampil by mutableStateOf(0)
        tampilkan {
            when (tampil) {
                0 -> AlertDialog(onDismissRequest = {}, confirmButton = { Tombol() })
                1 -> DatePickerDialog(onDismissRequest = {}, confirmButton = { Tombol() }) { Text("tanggal") }
            }
        }
        harusTercatatDanTombolnyaTetapBekerja()
        tampil = 1
        rule.waitForIdle()
        harusTercatatDanTombolnyaTetapBekerja()
    }

    @Test
    fun `tombol Kembali tetap menutup dialog dan dihitung`() {
        var terbuka by mutableStateOf(true)
        tampilkan { if (terbuka) Dialog(onDismissRequest = { terbuka = false }) { Text("dialog") } }
        val jendela = ShadowDialog.getLatestDialog()

        rule.runOnUiThread {
            for (aksi in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
                jendela.window!!.callback.dispatchKeyEvent(KeyEvent(aksi, KeyEvent.KEYCODE_BACK))
            }
        }
        rule.waitForIdle()

        assertFalse(terbuka)
        assertFalse(jendela.isShowing)
        assertTrue(tercatat > 0)
    }

    @Test
    fun `mengetik lewat papan ketik HP dihitung`() {
        var isi by mutableStateOf("")
        tampilkan { BasicTextField(isi, { isi = it }, Modifier.testTag("isian")) }
        ketikDi(rule.activity.window.decorView)
        assertEquals("semen", isi)
        assertTrue("Tercatat $tercatat", tercatat > 0)
    }

    @Test
    fun `mengetik di dalam dialog dihitung`() {
        var isi by mutableStateOf("")
        tampilkan {
            Dialog(onDismissRequest = {}) {
                Box(Modifier.size(200.dp)) { BasicTextField(isi, { isi = it }, Modifier.size(100.dp).testTag("isian")) }
            }
        }
        ketikDi(ShadowDialog.getLatestDialog().window!!.decorView)
        assertEquals("semen", isi)
        assertTrue("Tercatat $tercatat", tercatat > 0)
    }

    @Composable
    private fun Tombol() = Box(Modifier.size(200.dp).testTag("tombol").clickable { ditekan++ })

    private fun tampilkan(isi: @Composable () -> Unit) {
        rule.setContent { CountUserActivity(onUserActivity = { tercatat++ }, isi) }
        rule.waitForIdle()
        assertEquals(0, tercatat)
    }

    private fun harusTercatatDanTombolnyaTetapBekerja() {
        sentuhTombol()
        assertTrue("Tercatat $tercatat", tercatat > 0)
        assertEquals("Tombolnya tetap bekerja", 1, ditekan)
    }

    private fun sentuhTombol() {
        tercatat = 0
        ditekan = 0
        val pusat = rule.onNodeWithTag("tombol").fetchSemanticsNode().boundsInWindow.center
        val dekor = ShadowDialog.getLatestDialog().window!!.decorView
        rule.runOnUiThread {
            val kini = SystemClock.uptimeMillis()
            for (aksi in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                val sentuhan = MotionEvent.obtain(kini, kini, aksi, pusat.x, pusat.y, 0)
                dekor.dispatchTouchEvent(sentuhan)
                sentuhan.recycle()
            }
        }
        rule.waitForIdle()
    }

    private fun ketikDi(dekor: View) {
        rule.onNodeWithTag("isian").performClick()
        rule.waitForIdle()
        tercatat = 0
        val sambungan = rule.runOnUiThread {
            dekor.semua().firstNotNullOfOrNull { it.takeIf(View::onCheckIsTextEditor)?.onCreateInputConnection(EditorInfo()) }
        }
        rule.runOnUiThread { checkNotNull(sambungan) { "Tidak ada isian yang aktif" }.commitText("semen", 1) }
        rule.waitForIdle()
    }

    private fun View.semua(): List<View> =
        listOf(this) + ((this as? ViewGroup)?.children?.flatMap { it.semua() }?.toList().orEmpty())
}
