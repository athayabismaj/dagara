package id.dagara.app.ui.components.notifications

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NotifCenterTest {
    private fun berhasil(title: String, detail: String? = null) = Notif(NotifKind.BERHASIL, title, detail)
    private fun tertahan(title: String) = Notif(NotifKind.TERTAHAN, title)

    private fun TestScope.center() = NotifCenter(backgroundScope)

    private fun NotifCenter.title() = current.value?.notif?.title

    private fun TestScope.passes(millis: Long) {
        advanceTimeBy(millis)
        runCurrent()
    }

    @Test
    fun `berhasil dan info 3 detik, tertahan 5 detik`() = runTest {
        listOf(NotifKind.BERHASIL to 3_000L, NotifKind.INFO to 3_000L, NotifKind.TERTAHAN to 5_000L).forEach { (kind, millis) ->
            val center = center()
            center.show(Notif(kind, "Judul"))
            passes(millis - 1)
            assertEquals("Judul", center.title())
            passes(1)
            assertNull(center.current.value)
        }
    }

    @Test
    fun `notif bertombol tampil 5 detik`() = runTest {
        val center = center()
        center.show(Notif(NotifKind.BERHASIL, "Aktif lagi", action = NotifAction("Batalkan") {}))
        passes(4_999)
        assertEquals("Aktif lagi", center.title())
        passes(1)
        assertNull(center.current.value)
    }

    @Test
    fun `notif yang ditarik hilang dari layar maupun antrean`() = runTest {
        val center = center()
        val pertama = berhasil("Pertama")
        val kedua = berhasil("Kedua")
        center.show(pertama)
        center.show(kedua)
        center.show(berhasil("Ketiga"))

        center.retract(kedua)
        assertEquals("Pertama", center.title())
        center.retract(pertama)

        assertEquals("Ketiga", center.title())
        passes(3_000)
        assertNull(center.current.value)
    }

    @Test
    fun `satu per satu dan tidak ada yang dibuang`() = runTest {
        val center = center()
        val seen = mutableListOf<String>()
        (1..6).forEach { center.show(berhasil("Pesan $it")) }
        repeat(6) {
            seen += center.title().orEmpty()
            passes(3_000)
        }
        assertEquals((1..6).map { "Pesan $it" }, seen)
        assertNull(center.current.value)
    }

    @Test
    fun `pesan yang sama mengganti dan mulai ulang waktunya`() = runTest {
        val center = center()
        center.show(tertahan("Stok habis"))
        val id = center.current.value!!.id
        passes(4_000)
        center.show(tertahan("Stok habis"))
        assertEquals(id, center.current.value!!.id)
        passes(4_999)
        assertEquals("Stok habis", center.title())
        passes(1)
        assertNull(center.current.value)
    }

    @Test
    fun `pesan yang sama dengan yang terakhir mengantre tidak menumpuk`() = runTest {
        val center = center()
        center.show(berhasil("Pertama"))
        repeat(5) { center.show(tertahan("Stok habis")) }
        passes(3_000)
        assertEquals("Stok habis", center.title())
        passes(5_000)
        assertNull(center.current.value)
    }

    @Test
    fun `keterangan berbeda bukan pesan yang sama`() = runTest {
        val center = center()
        center.show(berhasil("Pembayaran dicatat", "Rp 1"))
        center.show(berhasil("Pembayaran dicatat", "Rp 2"))
        passes(3_000)
        assertEquals("Rp 2", center.current.value?.notif?.detail)
    }

    @Test
    fun `diblokir membuang yang tampil dan yang menunggu, dan tidak muncul lagi`() = runTest {
        val center = center()
        center.show(berhasil("Tampil"))
        center.show(berhasil("Menunggu"))
        center.setBlocked(true)
        assertNull(center.current.value)
        center.show(berhasil("Datang saat terkunci"))
        assertNull(center.current.value)
        center.setBlocked(false)
        passes(10_000)
        assertNull(center.current.value)
        center.show(berhasil("Sesudah dibuka"))
        assertEquals("Sesudah dibuka", center.title())
    }

    @Test
    fun `menutup notif lama tidak menutup yang baru`() = runTest {
        val center = center()
        center.show(berhasil("Pertama"))
        val first = center.current.value!!.id
        center.show(berhasil("Kedua"))
        center.dismiss(first)
        center.dismiss(first)
        assertEquals("Kedua", center.title())
    }
}
