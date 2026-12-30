package id.dagara.app.ui.kasir.kunci

import android.app.Application
import android.app.Dialog
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import id.dagara.app.data.auth.DefaultPinUnlockService
import id.dagara.app.data.auth.InMemoryOfflinePinVerifierStore
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.dto.UnlockDataDto
import id.dagara.app.data.remote.dto.UnlockRequestDto
import id.dagara.app.data.remote.v1.AuthApi
import id.dagara.app.data.session.SessionManager
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.session.TokenStore
import id.dagara.app.navigation.AppRoute
import id.dagara.app.navigation.LockCover
import id.dagara.app.navigation.shouldCoverContent
import id.dagara.app.ui.theme.DagaraTheme
import java.lang.reflect.Proxy
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import retrofit2.Response

/** Jendela kunci kasir dibuat ulang saat fokusnya hilang, misalnya panel notifikasi ditarik. Sesinya tidak ikut berubah. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w412dp-h915dp-mdpi")
class KunciDibuatUlangTest {
    @get:Rule
    val rule = createComposeRule()

    private val sesi = SessionManager(SesiKasir())
    private var jumlahDiperiksa = 0
    private val layanan = DefaultPinUnlockService(
        authApiProvider = {
            object : AuthApi by (
                Proxy.newProxyInstance(javaClass.classLoader, arrayOf(AuthApi::class.java)) { _, _, _ -> error("unused") } as AuthApi
                ) {
                override suspend fun unlock(request: UnlockRequestDto): Response<ApiEnvelope<UnlockDataDto>> {
                    jumlahDiperiksa++
                    return Response.success(ApiEnvelope(data = UnlockDataDto(valid = true, attemptsLeft = 3)))
                }
            }
        },
        sessionManager = sesi,
        verifierStore = InMemoryOfflinePinVerifierStore(pbkdf2Iterations = 100),
        ioDispatcher = Dispatchers.Unconfined,
        cryptoDispatcher = Dispatchers.Unconfined,
    )

    @Test
    fun `isian dan kuncinya tetap, isi halaman tetap tertutup, dan setelah PIN benar tidak muncul lagi`() {
        rule.setContent {
            val terkunci by sesi.pinUnlockRequiredFlow.collectAsState()
            DagaraTheme {
                Box {
                    Text("Rp 1.250.000")
                    LockCover(shouldCoverContent(terkunci, isCheckingResume = false, AppRoute.CashierPos.route))
                    if (terkunci) KasirLockHost("Rina", "k-1", layanan, onForgotPin = {}, onLogout = {})
                }
            }
        }
        rule.waitForIdle()
        ketik("271")
        val semula = jendela()

        fokus(semula, true)
        fokus(semula, false)
        rule.mainClock.autoAdvance = false
        repeat(40) {
            rule.mainClock.advanceTimeByFrame()
            assertTrue("Tetap terkunci", sesi.requiresPinUnlock())
            rule.onNodeWithTag("lock-cover").assertExists()
        }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()

        assertNotSame("Jendelanya memang dibuat ulang", semula, jendela())
        rule.onNodeWithTag("kunci-layar").assertIsDisplayed()

        ketik("828")
        assertEquals("Tiga angka pertama tidak hilang", 1, jumlahDiperiksa)
        assertFalse(sesi.requiresPinUnlock())
        rule.onNodeWithTag("kunci-layar").assertDoesNotExist()

        rule.mainClock.advanceTimeBy(5_000L)
        rule.onNodeWithTag("kunci-layar").assertDoesNotExist()
        assertFalse(jendela().isShowing)
    }

    private fun jendela(): Dialog = ShadowDialog.getLatestDialog()

    private fun fokus(jendela: Dialog, ada: Boolean) {
        rule.runOnUiThread { jendela.window!!.decorView.dispatchWindowFocusChanged(ada) }
        rule.waitForIdle()
    }

    private fun ketik(angka: String) {
        angka.forEach { rule.onNodeWithTag("pin-key-$it").performClick() }
        rule.waitForIdle()
    }
}

private class SesiKasir : TokenStore {
    private var user: SessionUser? = SessionUser(userId = "k-1", name = "Rina", role = "KASIR", isActive = true)
    override fun readAccessToken(): String? = "akses"
    override fun readRefreshToken(): String? = "segar"
    override fun saveAccessToken(token: String) = Unit
    override fun saveTokens(accessToken: String, refreshToken: String) = Unit
    override fun readSessionUser(): SessionUser? = user
    override fun saveSessionUser(user: SessionUser) { this.user = user }
    override fun clearAccessToken() { user = null }
}
