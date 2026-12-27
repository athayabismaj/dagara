package id.dagara.app.navigation

import android.app.Application
import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.ui.theme.DagaraTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Isi halaman tidak terlihat sekilas sebelum layar kunci tampil. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w360dp-h640dp-mdpi")
class LockCoverTest {
    @get:Rule
    val rule = createComposeRule()

    private val halaman = listOf(AppRoute.CashierPos.route, AppRoute.CashierMenu.route, AppRoute.Dashboard.route, AppRoute.AdminSettings.route)

    @Test
    fun `halaman yang dipulihkan Android tertutup selama terkunci`() {
        halaman.forEach { assertTrue(it, shouldCoverContent(requiresPinUnlock = true, isCheckingResume = false, currentRoute = it)) }
        assertTrue(shouldCoverContent(requiresPinUnlock = true, isCheckingResume = false, currentRoute = null))
    }

    @Test
    fun `sepulang dari aplikasi lain tertutup sampai batas waktunya selesai diperiksa`() {
        val periksa = ResumeLockCheck()
        fun tertutup() = shouldCoverContent(requiresPinUnlock = false, periksa.isPending, AppRoute.CashierPos.route)
        assertFalse(tertutup())

        periksa.begin()
        assertTrue(tertutup())

        periksa.finish()
        assertFalse(tertutup())
    }

    @Test
    fun `layar PIN, ganti PIN, dan masuk tidak ikut tertutup`() {
        listOf(
            AppRoute.Pin.route, AppRoute.ResetPin.route, AppRoute.Login.route, AppRoute.ForgotPassword.route,
            AppRoute.ForceChangePassword.route, AppRoute.AccountSuspended.route, AppRoute.TenantSelection.route,
        ).forEach { assertFalse(it, shouldCoverContent(requiresPinUnlock = true, isCheckingResume = true, currentRoute = it)) }
    }

    @Test
    fun `penutupnya polos dan menahan sentuhan`() {
        var ditekan = 0
        rule.setContent {
            DagaraTheme {
                Box {
                    Button(onClick = { ditekan++ }) { Text("Rp 1.250.000") }
                    LockCover(visible = true)
                }
            }
        }

        rule.onNodeWithTag("lock-cover").assertIsDisplayed()
        rule.onNodeWithText("Rp 1.250.000").performTouchInput { click() }

        assertEquals(0, ditekan)
        val berkas = File("build/roborazzi/kunci_penutup.png").apply { parentFile?.mkdirs() }
        rule.onRoot().captureRoboImage(file = berkas, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val gambar = BitmapFactory.decodeFile(berkas.path)
        val warna = buildSet { for (x in 0 until gambar.width step 3) for (y in 0 until gambar.height step 3) add(gambar.getPixel(x, y)) }
        assertEquals("Hanya satu warna", 1, warna.size)
    }
}
