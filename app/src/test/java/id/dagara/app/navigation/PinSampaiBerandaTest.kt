package id.dagara.app.navigation

import android.app.Application
import android.content.pm.ActivityInfo
import android.content.ComponentName
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.MainActivity
import id.dagara.app.data.auth.DefaultPinUnlockService
import id.dagara.app.data.auth.InMemoryOfflinePinVerifierStore
import id.dagara.app.data.auth.OfflinePinVerifierRecord
import id.dagara.app.data.auth.OfflinePinVerifierStore
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.dto.UnlockDataDto
import id.dagara.app.data.remote.dto.UnlockRequestDto
import id.dagara.app.data.remote.v1.AuthApi
import id.dagara.app.data.repository.RemoteAuthRepository
import id.dagara.app.data.session.SessionManager
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.session.TokenStore
import id.dagara.app.ui.auth.AuthViewModel
import id.dagara.app.ui.theme.DagaraTheme
import java.lang.reflect.Proxy
import java.security.KeyStoreException
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Response

/** Alur pemilik dari papan PIN sampai Beranda. PIN yang sudah benar tidak boleh diminta lagi. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w360dp-h1600dp-mdpi")
class PinSampaiBerandaTest {
    @get:Rule
    val rule = createComposeRule()

    private val sesi = SessionManager(SesiPemilik())

    @Test
    fun `PIN benar membuka Beranda`() {
        val jendela = Jendela("a", InMemoryOfflinePinVerifierStore())
        rule.setContent { DagaraTheme { jendela.Isi() } }

        jendela.ketikPin()

        jendela.harusDi(AppRoute.Dashboard.route)
        assertFalse(sesi.requiresPinUnlock())
    }

    @Test
    fun `jendela lama yang masih di halaman PIN ikut terbuka`() {
        val lama = Jendela("lama", InMemoryOfflinePinVerifierStore())
        val baru = Jendela("baru", InMemoryOfflinePinVerifierStore())
        rule.setContent {
            DagaraTheme {
                Column {
                    Box(Modifier.weight(1f)) { lama.Isi() }
                    Box(Modifier.weight(1f)) { baru.Isi() }
                }
            }
        }

        baru.ketikPin()

        baru.harusDi(AppRoute.Dashboard.route)
        lama.harusDi(AppRoute.Dashboard.route)
    }

    @Test
    fun `PIN benar tetap membuka Beranda walau HP gagal menyimpan PIN offline`() {
        val jendela = Jendela("a", KeystoreRusak())
        rule.setContent { DagaraTheme { jendela.Isi() } }

        jendela.ketikPin()

        jendela.harusDi(AppRoute.Dashboard.route)
        assertFalse(sesi.requiresPinUnlock())
    }

    @Test
    fun `ikon dan notifikasi memakai jendela yang sudah ada`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val info = context.packageManager.getActivityInfo(ComponentName(context, MainActivity::class.java), 0)

        assertEquals(ActivityInfo.LAUNCH_SINGLE_TOP, info.launchMode)
    }

    private inner class Jendela(private val nama: String, verifiers: OfflinePinVerifierStore) {
        private lateinit var nav: NavHostController
        private val auth = AuthViewModel(
            RemoteAuthRepository(
                sessionManager = sesi,
                authApiProvider = { ServerMenerimaPin },
                ioDispatcher = Dispatchers.Unconfined,
                pinUnlockService = DefaultPinUnlockService(
                    authApiProvider = { ServerMenerimaPin },
                    sessionManager = sesi,
                    verifierStore = verifiers,
                    ioDispatcher = Dispatchers.Unconfined,
                ),
            ),
        )

        @Composable
        fun Isi() {
            nav = rememberNavController()
            Box(Modifier.testTag(nama)) {
                NavHost(nav, AppRoute.Pin.route) {
                    authGraph(nav, auth, sesi)
                    composable(AppRoute.Dashboard.route) { Text("Beranda") }
                }
            }
        }

        fun ketikPin() = "271828".forEach { angka ->
            rule.onNode(hasTestTag("pin-key-$angka") and hasAnyAncestor(hasTestTag(nama))).performClick()
            rule.waitForIdle()
        }

        fun harusDi(route: String) {
            rule.waitForIdle()
            assertEquals("Jendela $nama", route, rule.runOnIdle { nav.currentDestination?.route })
        }
    }
}

private object ServerMenerimaPin : AuthApi by (
    Proxy.newProxyInstance(AuthApi::class.java.classLoader, arrayOf(AuthApi::class.java)) { _, _, _ -> error("unused") } as AuthApi
    ) {
    override suspend fun unlock(request: UnlockRequestDto): Response<ApiEnvelope<UnlockDataDto>> =
        Response.success(ApiEnvelope(data = UnlockDataDto(valid = true, attemptsLeft = 3)))
}

/** Android Keystore di sebagian HP bisa gagal menyimpan, walau server sudah menerima PIN. */
private class KeystoreRusak(
    private val asli: OfflinePinVerifierStore = InMemoryOfflinePinVerifierStore(),
) : OfflinePinVerifierStore by asli {
    override fun updateVerifierRecord(record: OfflinePinVerifierRecord) = throw KeyStoreException("rusak")
}

private class SesiPemilik : TokenStore {
    private var user: SessionUser? = SessionUser(userId = "p-1", name = "Budi", role = "OWNER", isActive = true)
    override fun readAccessToken(): String? = "akses"
    override fun readRefreshToken(): String? = "segar"
    override fun saveAccessToken(token: String) = Unit
    override fun saveTokens(accessToken: String, refreshToken: String) = Unit
    override fun readSessionUser(): SessionUser? = user
    override fun saveSessionUser(user: SessionUser) { this.user = user }
    override fun clearAccessToken() { user = null }
}
