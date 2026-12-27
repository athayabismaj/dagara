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
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.data.session.SessionManager
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.session.TokenStore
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
    fun `kasir dibuka di halamannya dengan layar kunci di atasnya, pemilik di halaman PIN`() {
        fun sesi(role: String) = SessionManager(TokenSementara(SessionUser(userId = "u", name = "Rina", role = role, isActive = true))).apply { lockForResume() }

        assertEquals(AppRoute.CashierPos.route, sesi("KASIR").resolveStartDestination())
        assertFalse(sesi("KASIR").shouldOpenPinPage(AppRoute.CashierPayment.route))
        assertEquals(AppRoute.Pin.route, sesi("OWNER").resolveStartDestination())
        assertTrue(sesi("OWNER").shouldOpenPinPage(AppRoute.Dashboard.route))
        // Kasir tidak pernah melihat halamannya tanpa penutup selama terkunci.
        assertTrue(shouldCoverContent(sesi("KASIR").requiresPinUnlock(), isCheckingResume = false, AppRoute.CashierPos.route))
    }

    @Test
    fun `selesai atau batal ganti PIN mengembalikan kasir ke halaman semula`() {
        lateinit var nav: NavHostController
        rule.setContent {
            nav = rememberNavController()
            NavHost(nav, AppRoute.CashierPos.route) {
                listOf(AppRoute.CashierPos, AppRoute.CashierMenu, AppRoute.Pin, AppRoute.ResetPin).forEach { halaman -> composable(halaman.route) {} }
            }
        }
        fun buka(vararg route: String) = rule.runOnIdle { route.forEach { nav.navigate(it) } }
        fun kembali(role: String): String? {
            rule.runOnIdle { nav.returnToLock(role) }
            return rule.runOnIdle { nav.currentDestination?.route }
        }

        buka(AppRoute.CashierMenu.route, AppRoute.ResetPin.route)
        assertEquals(AppRoute.CashierMenu.route, kembali("KASIR"))
        buka(AppRoute.Pin.route, AppRoute.ResetPin.route)
        assertEquals(AppRoute.Pin.route, kembali("OWNER"))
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

private class TokenSementara(private var user: SessionUser?) : TokenStore {
    override fun readAccessToken(): String? = "akses"
    override fun readRefreshToken(): String? = "segar"
    override fun saveAccessToken(token: String) = Unit
    override fun saveTokens(accessToken: String, refreshToken: String) = Unit
    override fun readSessionUser(): SessionUser? = user
    override fun saveSessionUser(user: SessionUser) { this.user = user }
    override fun clearAccessToken() { user = null }
}
