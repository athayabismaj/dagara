package id.dagara.app.data.session

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.auth.DefaultPinUnlockService
import id.dagara.app.data.auth.InMemoryOfflinePinVerifierStore
import id.dagara.app.data.auth.PinUnlockService
import id.dagara.app.data.local.database.DevicePreferences
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.dto.UnlockDataDto
import id.dagara.app.data.remote.dto.UnlockRequestDto
import id.dagara.app.data.remote.v1.AuthApi
import id.dagara.app.data.repository.PinUnlockResult
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.auth.QuickPinLockController
import java.lang.reflect.Proxy
import java.net.ConnectException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Response

/** Layar yang dikunci tetap terkunci setelah aplikasi ditutup paksa, HP dinyalakan ulang, atau dimatikan Android. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class KunciBertahanTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val settings = LocalAppSettingsDataSource(FakeIdleAppSettingDao())
    private val verifiers = InMemoryOfflinePinVerifierStore()
    private var elapsed = 1_000_000L
    private var boot = 7L
    private var versi = 1

    @Before
    fun bersihkan() {
        prefs().edit().clear().commit()
    }

    @Test
    fun `kunci manual bertahan setelah ditutup paksa, dengan kunci otomatis mati maupun 15 menit`() = runBlocking {
        for (user in listOf(kasir, pemilik)) {
            for (autoLock in listOf(0, 15)) {
                val sebelum = masuk(user, autoLock)
                sebelum.kunci()

                val sesudah = nyalakanLagi()

                assertTrue("${user.role}, kunci otomatis $autoLock menit", sesudah.session.requiresPinUnlock())
            }
        }
    }

    @Test
    fun `kunci manual bertahan setelah HP dinyalakan ulang`() = runBlocking {
        for (user in listOf(kasir, pemilik)) {
            masuk(user, autoLock = 0).kunci()
            boot += 1
            elapsed = 20_000L

            assertTrue(user.role, nyalakanLagi().session.requiresPinUnlock())
        }
    }

    @Test
    fun `terkunci sendiri karena batas waktu tetap terkunci walau batasnya lalu dimatikan`() = runBlocking {
        val sebelum = masuk(kasir, autoLock = 5)
        elapsed += 6 * 60_000L
        assertTrue(sebelum.tracker.remainingMillisBeforeLock(5) == 0L)
        sebelum.session.lockForResume()
        settings.setDevicePreferences(DevicePreferences(autoLockMinutes = 0))

        assertTrue(nyalakanLagi().session.requiresPinUnlock())
    }

    @Test
    fun `dimatikan Android di tengah WhatsApp atau kamera tidak meminta PIN selama belum lewat batas waktu`() = runBlocking {
        for (user in listOf(kasir, pemilik)) {
            masuk(user, autoLock = 0)
            elapsed += 60 * 60_000L
            assertFalse(nyalakanLagi().session.requiresPinUnlock())

            masuk(user, autoLock = 15)
            elapsed += 14 * 60_000L
            assertFalse(nyalakanLagi().session.requiresPinUnlock())
        }
    }

    @Test
    fun `dibuka dari awal selalu meminta PIN, dengan kunci otomatis mati maupun menyala`() = runBlocking {
        for (user in listOf(kasir, pemilik)) {
            for (autoLock in listOf(0, 1, 5, 15)) {
                masuk(user, autoLock)

                val dibuka = nyalakanLagi(dariAwal = true)

                assertTrue("${user.role}, kunci otomatis $autoLock menit", dibuka.session.requiresPinUnlock())
                assertEquals(PinUnlockResult.Unlocked, (dibuka.pin.unlock("271828") as RepositoryResult.Success).data)
                assertFalse(dibuka.session.requiresPinUnlock())
            }
        }
    }

    @Test
    fun `belum masuk akun tidak dianggap terkunci`() = runBlocking {
        assertFalse(nyalakanLagi(dariAwal = true).session.requiresPinUnlock())
    }

    @Test
    fun `HP menyala ulang atau aplikasi diperbarui meminta PIN walau dipulihkan Android dan kunci otomatis mati`() = runBlocking {
        for (user in listOf(kasir, pemilik)) {
            masuk(user, autoLock = 0)
            boot += 1
            assertTrue("${user.role}, menyala ulang", nyalakanLagi().session.requiresPinUnlock())

            masuk(user, autoLock = 0)
            versi += 1
            val diperbarui = nyalakanLagi()
            assertTrue("${user.role}, diperbarui", diperbarui.session.requiresPinUnlock())

            diperbarui.pin.recordOnlineVerifiedPin("271828")
            diperbarui.pin.unlock("271828")
            assertFalse(nyalakanLagi().session.requiresPinUnlock())
        }
    }

    @Test
    fun `aplikasi versi lama yang belum mencatat pembukaan terakhir meminta PIN`() = runBlocking {
        masuk(pemilik, autoLock = 0)
        prefs().edit().remove("opened_marker").commit()

        assertTrue(nyalakanLagi().session.requiresPinUnlock())
    }

    @Test
    fun `setelah PIN benar kuncinya hilang untuk seterusnya`() = runBlocking {
        for (user in listOf(kasir, pemilik)) {
            masuk(user, autoLock = 0).kunci()
            val terkunci = nyalakanLagi()

            assertEquals(PinUnlockResult.Unlocked, (terkunci.pin.unlock("271828") as RepositoryResult.Success).data)

            assertFalse(terkunci.session.requiresPinUnlock())
            assertFalse(nyalakanLagi().session.requiresPinUnlock())
        }
    }

    @Test
    fun `kembali ke aplikasi mengunci bila lewat waktu, dan tidak mengunci lagi yang dibuka selagi diperiksa`() = runBlocking {
        val hp = masuk(pemilik, autoLock = 1)
        elapsed += 2 * 60_000L
        hp.session.applyResumeLock(hp.tracker)
        assertTrue(hp.session.requiresPinUnlock())

        // Pemeriksaan untuk layar yang masih terkunci tidak menyisakan jawaban yang bisa mengunci sesudah PIN diterima.
        hp.session.applyResumeLock(hp.tracker)
        hp.pin.unlock("271828")
        hp.tracker.markSessionActiveNow()
        hp.session.applyResumeLock(hp.tracker)

        assertFalse(hp.session.requiresPinUnlock())
    }

    @Test
    fun `salah PIN lalu ditutup paksa tidak mengulang hitungan dan tidak membuka kunci`() = runBlocking {
        masuk(kasir, autoLock = 0).kunci()
        repeat(4) { nyalakanLagi().pin.unlock("111112") }

        val kelima = (nyalakanLagi().pin.unlock("111112") as RepositoryResult.Success).data as PinUnlockResult.Failed

        assertTrue(kelima.isLocked)
        val sesudah = nyalakanLagi()
        assertTrue(sesudah.session.requiresPinUnlock())
        assertTrue(sesudah.pin.readActiveLockout()!!.isLocked)
    }

    @Test
    fun `keluar atau masuk dengan akun lain tidak mewarisi kunci`() = runBlocking {
        masuk(pemilik, autoLock = 0).also { it.kunci() }.session.logout()
        assertFalse(nyalakanLagi().session.requiresPinUnlock())

        masuk(kasir, autoLock = 0)
        assertFalse(nyalakanLagi().session.requiresPinUnlock())
    }

    @Test
    fun `yang disimpan hanya tanda terkunci, bukan PIN`() = runBlocking {
        val hp = masuk(kasir, autoLock = 0)
        val sebelum = prefs().all.keys.toSet()
        hp.kunci()

        val baru = prefs().all.filterKeys { it !in sebelum }

        assertEquals(mapOf<String, Any?>("screen_locked" to true), baru)
    }

    private class Aplikasi(
        val session: SessionManager,
        val tracker: IdleLockTracker,
        val pin: PinUnlockService,
        private val isOwner: Boolean,
    ) {
        /** Kasir mengunci lewat papan PIN di atas halaman; pemilik lewat halaman PIN. */
        fun kunci() {
            if (isOwner) {
                session.lockForResume()
            } else {
                val scope = CoroutineScope(Dispatchers.Unconfined)
                QuickPinLockController(scope = scope, pinUnlockService = pin).lockScreen()
                scope.cancel()
            }
        }
    }

    private suspend fun masuk(user: SessionUser, autoLock: Int): Aplikasi {
        settings.setDevicePreferences(DevicePreferences(autoLockMinutes = autoLock))
        // Penyimpan token asli memakai Android Keystore yang tidak ada di test; penandanya cukup di sini.
        prefs().edit().putString("access_token", "v1:x:y").commit()
        val store = SharedPreferencesTokenStore(context)
        store.saveSessionUser(user)
        return aplikasi(store).also {
            it.session.markPinUnlocked()
            it.pin.recordOnlineVerifiedPin("271828")
            it.tracker.markSessionActiveNow()
        }
    }

    /** Proses baru: yang tersisa hanya yang tersimpan di HP. Bawaannya dipulihkan Android, bukan dibuka dari awal. */
    private suspend fun nyalakanLagi(dariAwal: Boolean = false): Aplikasi =
        aplikasi(SharedPreferencesTokenStore(context)).also {
            it.session.lockWhenOpened(isRestored = !dariAwal)
            it.session.applyStartupLock(it.tracker)
        }

    private fun aplikasi(store: TokenStore): Aplikasi {
        val session = SessionManager(store, readOpenedMarker = { "$boot:$versi" })
        val lain = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(AuthApi::class.java)) { _, _, _ -> error("unused") } as AuthApi
        val offline = object : AuthApi by lain {
            override suspend fun unlock(request: UnlockRequestDto): Response<ApiEnvelope<UnlockDataDto>> =
                throw ConnectException("offline")
        }
        return Aplikasi(
            session = session,
            tracker = IdleLockTracker(settings, { elapsed }, { boot }, Dispatchers.Unconfined),
            pin = DefaultPinUnlockService(
                authApiProvider = { offline },
                sessionManager = session,
                verifierStore = verifiers,
                ioDispatcher = Dispatchers.Unconfined,
                elapsedRealtimeMillis = { elapsed },
                bootCountProvider = { boot },
                clockMillis = { 1_800_000_000_000L + elapsed },
            ),
            isOwner = session.readSessionUser()?.role == "OWNER",
        )
    }

    private fun prefs() = context.getSharedPreferences("dagara_session", Context.MODE_PRIVATE)

    private companion object {
        val kasir = SessionUser(userId = "k-1", name = "Rina", role = "KASIR", isActive = true)
        val pemilik = SessionUser(userId = "p-1", name = "Budi", role = "OWNER", isActive = true)
    }
}
