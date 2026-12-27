package id.dagara.app.ui.barcode

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FieldScanGuardTest {
    private val scans = mutableListOf<Pair<String, String>>()
    private val guard = FieldScanGuard { code, before -> scans += code to before }
    private var now = 10_000L
    private var text = ""

    private fun keys(typed: String, gap: Long) = typed.forEach {
        now += gap
        guard.onKey(KeyEvent.ACTION_DOWN, 0, it.code, now, text)
        text += it
    }

    private fun enter(gap: Long): Boolean {
        now += gap
        return guard.onKey(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER, '\n'.code, now, text)
    }

    @Test
    fun `pindaian ditarik ke isi kolom sebelumnya`() {
        text = "25"
        keys("0012", gap = 8)
        assertTrue(enter(gap = 40))
        assertEquals(listOf("0012" to "25"), scans)
    }

    @Test
    fun `ketikan tangan tidak pernah ditarik`() {
        keys("1500", gap = 160)
        assertEquals(false, enter(gap = 300))
        keys("12", gap = 60)
        assertEquals(false, enter(gap = 60))
        assertTrue(scans.isEmpty())
    }

    @Test
    fun `kode yang tersendat di tengah tidak meninggalkan potongan`() {
        text = "3"
        keys("899", gap = 8)
        now += 700
        keys("1234567", gap = 8)
        assertTrue(enter(gap = 8))
        assertEquals(listOf("8991234567" to "3"), scans)
    }

    @Test
    fun `ketikan lama tidak ikut ditarik`() {
        keys("5", gap = 8)
        now += 5_000
        keys("1500", gap = 8)
        assertTrue(enter(gap = 8))
        assertEquals(listOf("1500" to "5"), scans)
    }
}
