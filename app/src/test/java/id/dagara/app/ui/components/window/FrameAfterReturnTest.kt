package id.dagara.app.ui.components.window

import android.app.Application
import android.os.Looper
import android.view.Choreographer
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import id.dagara.app.navigation.AppRoute
import id.dagara.app.navigation.LockCover
import id.dagara.app.navigation.ResumeLockCheck
import id.dagara.app.navigation.shouldCoverContent
import id.dagara.app.ui.components.notifications.Notif
import id.dagara.app.ui.components.notifications.NotifAnchor
import id.dagara.app.ui.components.notifications.NotifCenter
import id.dagara.app.ui.components.notifications.NotifHost
import id.dagara.app.ui.components.notifications.NotifKind
import java.time.Duration
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.annotation.RealObject
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowChoreographer
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowPausedChoreographer
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter

/**
 * Di MIUI, layar tetap tertutup sepulang dari aplikasi lain sampai disentuh, padahal pemeriksaan kuncinya sudah selesai.
 * Tidak ada sentuhan di test ini, dan yang dipakai adalah penjadwal gambar Compose yang sebenarnya.
 *
 * Penjadwal itu dibuat sekali per ruang Robolectric dan membawa tiruan milik test yang lebih dulu jalan, jadi [ChoreographerMiui]
 * hanya terpasang bila test ini yang pertama. Paket di `instrumentedPackages` memang tidak ada: gunanya membuat setelannya berbeda,
 * sehingga test ini mendapat ruang dan penjadwal sendiri, apa pun urutannya, dan tiruannya tidak terbawa ke test lain.
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = Application::class,
    shadows = [ChoreographerMiui::class],
    instrumentedPackages = ["id.dagara.app.ruang.miui"],
)
class FrameAfterReturnTest {
    private val periksa = ResumeLockCheck()
    private var harusPin by mutableStateOf(false)
    private var tulisan by mutableStateOf("awal")

    private var halaman = AppRoute.CashierPos.route
    private var tertutup = false
    private var pernahTerbuka = false
    private var tulisanTampil = ""

    private val lingkup = MainScope()
    private val notif = NotifCenter(lingkup)

    private lateinit var aplikasi: ActivityController<ComponentActivity>

    /** Penjadwal Compose dipakai bersama oleh semua test, jadi tidak boleh ditinggalkan selagi masih menunggu gambar. */
    @After
    fun kembalikan() {
        ChoreographerMiui.adaPermukaan = true
        aplikasi.get().window.decorView.invalidate()
        tungguGambar()
        aplikasi.pause().stop().destroy()
        tungguGambar()
        lingkup.cancel()
    }

    @Test
    fun `penutup hilang sendiri setelah dipastikan tidak terkunci`() {
        buka()
        pergi()

        kembali()
        assertTrue("Belum selesai diperiksa, jadi masih tertutup", tertutup)
        periksa.finish()
        tungguGambar()

        assertFalse(tertutup)
    }

    @Test
    fun `penutup di beranda pemilik juga hilang sendiri`() {
        halaman = AppRoute.Dashboard.route
        `penutup hilang sendiri setelah dipastikan tidak terkunci`()
    }

    @Test
    fun `penutup hilang sendiri walau pemeriksaan selesai sebelum gambar pertama`() {
        buka()
        pergi()

        aplikasi.restart().start()
        periksa.finish()
        aplikasi.resume().visible()
        tungguGambar()

        assertFalse(tertutup)
    }

    @Test
    fun `yang ternyata harus terkunci tidak pernah terlihat isinya`() {
        buka()
        pergi()
        pernahTerbuka = false

        kembali()
        harusPin = true
        periksa.finish()
        tungguGambar()

        assertTrue(tertutup)
        assertFalse(pernahTerbuka)
    }

    @Test
    fun `terkunci karena didiamkan sepulang dari aplikasi lain langsung menutup isinya`() {
        buka()
        pergi()
        kembali()
        periksa.finish()
        tungguGambar()
        assertFalse(tertutup)

        harusPin = true
        tungguGambar()

        assertTrue(tertutup)
    }

    @Test
    fun `perubahan lain juga tampil tanpa disentuh, berapa kali pun pergi dan kembali`() {
        buka()
        repeat(3) { ke ->
            pergi()
            kembali()
            periksa.finish()
            tungguGambar()
            tulisan = "ke-$ke"
            tungguGambar()

            assertFalse(tertutup)
            assertTrue(tulisanTampil, tulisanTampil == "ke-$ke")
        }
    }

    @Test
    fun `pop up yang baru muncul saat ditinggalkan tidak menahan gambar`() {
        buka()
        // Per gambar seperti di HP; bawaannya animasi langsung diputar sampai habis.
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        notif.show(Notif(NotifKind.TERTAHAN, "Stok habis"))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
        val jendela = ShadowDialog.getLatestDialog()
        assertTrue("Masih bergerak masuk", jendela.isShowing && jendela.window!!.decorView.alpha < 1f)

        pergi()
        kembali()
        periksa.finish()
        tungguGambar()

        assertFalse(tertutup)
        assertTrue(jendela.isShowing)
        assertEquals(1f, jendela.window!!.decorView.alpha)
    }

    @Test
    fun `pop up yang muncul selagi ditinggalkan tampil sendiri sepulangnya`() {
        buka()
        pergi()
        notif.show(Notif(NotifKind.TERTAHAN, "Stok habis"))

        kembali()
        periksa.finish()
        tungguGambar()

        assertFalse(tertutup)
        val jendela = ShadowDialog.getLatestDialog()
        assertTrue(jendela.isShowing)
        assertEquals(1f, jendela.window!!.decorView.alpha)
    }

    @Test
    fun `pop up yang habis waktunya selagi ditinggalkan sudah hilang sepulangnya dan halamannya tampil`() {
        buka()
        notif.show(Notif(NotifKind.INFO, "Tersalin"))
        tungguGambar()
        val jendela = ShadowDialog.getLatestDialog()
        assertTrue(jendela.isShowing)

        pergi()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(10))
        kembali()
        periksa.finish()
        tungguGambar()

        assertFalse(tertutup)
        assertFalse(jendela.isShowing)
    }

    private fun buka() {
        aplikasi = Robolectric.buildActivity(ComponentActivity::class.java).create()
        aplikasi.get().setAppContent({}) {
            val tutup = shouldCoverContent(harusPin, periksa.isPending, halaman)
            // Seperti halaman aslinya: ada yang mulai bergerak tepat saat aplikasi kembali, sebelum permukaan jendelanya ada.
            val keadaan by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
            val gerak by animateFloatAsState(if (keadaan.isAtLeast(Lifecycle.State.STARTED)) 1f else 0f)
            NotifHost(notif, remember { NotifAnchor() })
            Box {
                Text(tulisan, Modifier.graphicsLayer { alpha = gerak })
                LockCover(visible = tutup)
            }
            SideEffect {
                tertutup = tutup
                if (!tutup) pernahTerbuka = true
                tulisanTampil = tulisan
            }
        }
        tandaiPermukaanSaatDigambar(aplikasi.get())
        aplikasi.start().resume().visible()
        tungguGambar()
        assertFalse(tertutup)
    }

    private fun pergi() {
        aplikasi.pause().stop()
        periksa.begin()
        tungguGambar()
        assertTrue("Tertutup sejak ditinggalkan", tertutup)
        ChoreographerMiui.adaPermukaan = false
    }

    private fun kembali() {
        aplikasi.restart().start().resume()
        aplikasi.get().window.decorView.requestLayout()
        tungguGambar()
        assertTrue("Jendela sudah digambar", ChoreographerMiui.adaPermukaan)
    }

    /** Android membuat permukaan jendela tepat sebelum gambar pertamanya. */
    private fun tandaiPermukaanSaatDigambar(activity: ComponentActivity) {
        activity.window.decorView.viewTreeObserver.addOnPreDrawListener(
            ViewTreeObserver.OnPreDrawListener {
                ChoreographerMiui.adaPermukaan = true
                true
            },
        )
    }

    private fun tungguGambar() = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500))
}

/**
 * Meniru `Choreographer` MIUI (`persist.sys.disable_bganimate`): selama aplikasi belum punya permukaan, permintaan gambar jenis
 * animasi masuk antrean tetapi gambarnya tidak dijadwalkan. Compose memakai jenis itu dan tidak meminta dua kali.
 */
@Implements(Choreographer::class)
class ChoreographerMiui : ShadowPausedChoreographer() {
    @RealObject
    private lateinit var asli: Choreographer

    @Implementation
    fun postCallbackDelayedInternal(type: Int, action: Any?, token: Any?, delayMillis: Long) {
        val terjadwal = ReflectionHelpers.getField<Boolean>(asli, "mFrameScheduled")
        val diabaikan = !adaPermukaan && type == JENIS_ANIMASI
        if (diabaikan) ReflectionHelpers.setField(asli, "mFrameScheduled", true)
        Shadow.directlyOn<Unit, Choreographer>(
            asli,
            Choreographer::class.java,
            "postCallbackDelayedInternal",
            ClassParameter.from(Int::class.javaPrimitiveType, type),
            ClassParameter.from(Any::class.java, action),
            ClassParameter.from(Any::class.java, token),
            ClassParameter.from(Long::class.javaPrimitiveType, delayMillis),
        )
        if (diabaikan) ReflectionHelpers.setField(asli, "mFrameScheduled", terjadwal)
    }

    companion object {
        private const val JENIS_ANIMASI = 1
        var adaPermukaan = true
    }
}
