package id.dagara.app.navigation

import android.app.Application
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.session.SessionManager
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.session.TokenStore
import id.dagara.app.data.repository.AuthRepository
import id.dagara.app.ui.auth.ForgotPinViewModel
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Tidak ada halaman pemilik yang terbuka sebelum PIN benar, lewat jalan mana pun. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class PinSetiapDibukaTest {
    @get:Rule
    val rule = createComposeRule()

    private val sesi = SessionManager(SesiKosong())
    private lateinit var nav: NavHostController

    @Test
    fun `baru masuk akun membuka halaman PIN untuk pemilik dan layar kasir yang terkunci untuk kasir`() {
        assertEquals(AppRoute.Login.route, sesi.resolveStartDestination())

        masuk("OWNER")
        assertEquals(AppRoute.Pin.route, sesi.resolveStartDestination())
        sesi.markPinUnlocked()
        assertEquals(AppRoute.Dashboard.route, sesi.resolveStartDestination())

        masuk("KASIR")
        assertEquals(AppRoute.CashierPos.route, sesi.resolveStartDestination())
        assertEquals(true, shouldCoverContent(sesi.requiresPinUnlock(), isCheckingResume = false, AppRoute.CashierPos.route))
    }

    @Test
    fun `sandi yang wajib diganti didahulukan, lalu tetap meminta PIN`() {
        masuk("OWNER", wajibGantiSandi = true)
        assertEquals(AppRoute.ForceChangePassword.route, sesi.resolveStartDestination())

        sesi.updateSessionUser(sesi.readSessionUser()!!.copy(mustChangePassword = false))
        assertEquals(AppRoute.Pin.route, sesi.resolveStartDestination())
    }

    @Test
    fun `halaman pemilik yang terkunci selalu berpindah ke PIN tanpa menyisakan halamannya`() {
        masuk("OWNER")
        sesi.markPinUnlocked()
        bukaDi(AppRoute.Dashboard.route)
        rule.runOnIdle { nav.navigate(AppRoute.Products.route) }
        rule.waitForIdle()

        sesi.lockForResume()

        harusDi(AppRoute.Pin.route)
        rule.runOnIdle { assertNull(nav.previousBackStackEntry) }
    }

    @Test
    fun `halaman masuk tidak didahului halaman PIN selagi akun baru disimpan`() {
        bukaDi(AppRoute.Login.route)
        masuk("OWNER")
        harusDi(AppRoute.Login.route)
    }

    @Test
    fun `pemilik yang belum punya PIN diarahkan membuatnya lewat Lupa PIN`() {
        val lupaPin = ForgotPinViewModel(
            Proxy.newProxyInstance(javaClass.classLoader, arrayOf(AuthRepository::class.java)) { _, _, _ ->
                RepositoryResult.Error("UNUSED", "")
            } as AuthRepository,
        )

        lupaPin.suggestCreatingPin()

        assertEquals("Belum punya PIN? Ketuk Lupa PIN untuk membuatnya.", lupaPin.entryState.value.noticeMessage)
    }

    private fun masuk(role: String, wajibGantiSandi: Boolean = false) = sesi.saveAuthenticatedSession(
        token = "akses",
        refreshToken = "segar",
        user = SessionUser(userId = "u-$role", name = "Budi", role = role, isActive = true, mustChangePassword = wajibGantiSandi),
    )

    private fun bukaDi(route: String) {
        rule.setContent {
            nav = rememberNavController()
            val halaman by nav.currentBackStackEntryAsState()
            OpenPinScreenWhenLocked(sesi, nav, halaman?.destination?.route)
            NavHost(nav, route) {
                listOf(AppRoute.Login, AppRoute.Pin, AppRoute.Dashboard, AppRoute.Products).forEach { tujuan ->
                    composable(tujuan.route) { Text(tujuan.route) }
                }
            }
        }
        rule.waitForIdle()
    }

    private fun harusDi(route: String) {
        rule.waitForIdle()
        assertEquals(route, rule.runOnIdle { nav.currentDestination?.route })
    }
}

private class SesiKosong : TokenStore {
    private var token: String? = null
    private var user: SessionUser? = null
    override fun readAccessToken(): String? = token
    override fun readRefreshToken(): String? = token
    override fun saveAccessToken(token: String) { this.token = token }
    override fun saveTokens(accessToken: String, refreshToken: String) { token = accessToken }
    override fun readSessionUser(): SessionUser? = user
    override fun saveSessionUser(user: SessionUser) { this.user = user }
    override fun clearAccessToken() { token = null; user = null }
}
