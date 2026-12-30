package id.dagara.app.data.session

import android.app.Application
import android.content.Context
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.auth.DefaultPinUnlockService
import id.dagara.app.data.auth.InMemoryOfflinePinVerifierStore
import id.dagara.app.data.auth.PinUnlockService
import id.dagara.app.data.local.dao.AppSettingDao
import id.dagara.app.data.local.database.DevicePreferences
import id.dagara.app.data.local.database.IdleActivitySnapshot
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.entity.AppSettingEntity
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.dto.UnlockDataDto
import id.dagara.app.data.remote.dto.UnlockRequestDto
import id.dagara.app.data.remote.v1.AuthApi
import id.dagara.app.data.repository.PinUnlockResult
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.sync.readDeviceBootCount
import id.dagara.app.ui.auth.QuickPinLockController
import java.io.IOException
import java.lang.reflect.Proxy
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog
import retrofit2.Response

/** Sesi yang baru dibuka dengan PIN benar tidak terkunci lagi karena catatan lama atau pemeriksaan yang terlambat selesai. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class PinKembaliTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val penyimpanan = PenyimpananRewel()
    private val settings = LocalAppSettingsDataSource(penyimpanan)
    private var elapsed = 9_000_000L
    private var boot: Long? = 7L

    @Before
    fun siapkan() = runBlocking {
        prefs().edit().clear().putString("access_token", "v1:x:y").commit()
        settings.setDevicePreferences(DevicePreferences(autoLockMinutes = BATAS_MENIT))
    }

    @Test
    fun `HP menyala ulang lalu catatan aktif gagal disimpan, sesi yang baru dibuka tetap terbuka`() = untukTiapPeran { user ->
        settings.setIdleActivitySnapshot(IdleActivitySnapshot(elapsed, bootCount = 7L))
        boot = 8L
        elapsed = 60_000L
        penyimpanan.gagalMenulis = true

        val hp = buka(user).also { it.masukkanPin() }

        assertEquals(BATAS_MENIT * 60_000L, hp.tracker.remainingMillisBeforeLock(BATAS_MENIT))
        hp.session.applyResumeLock(hp.tracker)
        assertFalse(hp.session.requiresPinUnlock())
    }

    @Test
    fun `tanpa menyala ulang, catatan aktif yang gagal disimpan tidak mengunci lagi`() = untukTiapPeran { user ->
        settings.setIdleActivitySnapshot(IdleActivitySnapshot(1_000L, bootCount = 7L))
        penyimpanan.gagalMenulis = true

        val hp = buka(user).also { it.masukkanPin() }

        assertEquals(BATAS_MENIT * 60_000L, hp.tracker.remainingMillisBeforeLock(BATAS_MENIT))
    }

    @Test
    fun `HP menyala ulang dan penyimpanan sehat tidak mengunci lagi`() = untukTiapPeran { user ->
        settings.setIdleActivitySnapshot(IdleActivitySnapshot(elapsed, bootCount = 7L))
        boot = 8L
        elapsed = 60_000L

        val hp = buka(user).also { it.masukkanPin() }

        assertEquals(BATAS_MENIT * 60_000L, hp.tracker.remainingMillisBeforeLock(BATAS_MENIT))
        hp.session.applyResumeLock(hp.tracker)
        hp.session.applyStartupLock(hp.tracker)
        assertFalse(hp.session.requiresPinUnlock())
    }

    @Test
    fun `nomor nyala HP yang tadinya tidak terbaca lalu terbaca tidak mengunci lagi setelah PIN`() = untukTiapPeran { user ->
        for ((dulu, sekarang) in listOf(null to 8L, 8L to null)) {
            settings.setIdleActivitySnapshot(IdleActivitySnapshot(elapsed, bootCount = dulu))
            boot = sekarang

            val hp = buka(user).also { it.masukkanPin() }

            assertEquals("$dulu ke $sekarang", BATAS_MENIT * 60_000L, hp.tracker.remainingMillisBeforeLock(BATAS_MENIT))
            hp.session.applyStartupLock(hp.tracker)
            assertFalse("$dulu ke $sekarang", hp.session.requiresPinUnlock())
        }
    }

    @Test
    fun `nomor nyala HP tidak berganti selama aplikasi hidup`() {
        Settings.Global.putInt(context.contentResolver, Settings.Global.BOOT_COUNT, 5)
        val pertama = readDeviceBootCount(context)
        Settings.Global.putInt(context.contentResolver, Settings.Global.BOOT_COUNT, 6)

        assertEquals(pertama, readDeviceBootCount(context))
    }

    @Test
    fun `ketukan saat penyimpanan gagal tidak menutup aplikasi`() = runBlocking {
        val hp = buka(pemilik).also { it.masukkanPin() }
        elapsed += 20_000L
        penyimpanan.gagalMenulis = true
        var lolos: Throwable? = null
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined + CoroutineExceptionHandler { _, e -> lolos = e })

        hp.tracker.recordActivity(scope)

        scope.cancel()
        assertNull(lolos)
    }

    @Test
    fun `PIN yang diterima selagi halaman dibuat ulang tidak tertimpa pemeriksaan pembukaan`() = untukTiapPeran { user ->
        val hp = buka(user)
        hp.store.setelahMembacaKunci = { hp.session.markPinUnlocked() }

        hp.session.applyStartupLock(hp.tracker)

        assertFalse(hp.session.requiresPinUnlock())
    }

    @Test
    fun `layar yang dikunci selagi pemeriksaan pembukaan berjalan tetap terkunci`() = untukTiapPeran { user ->
        val hp = buka(user).also { it.masukkanPin() }
        penyimpanan.saatMembaca = { hp.session.lockForResume() }

        hp.session.applyStartupLock(hp.tracker)

        assertTrue(hp.session.requiresPinUnlock())
    }

    @Test
    fun `layar kunci kasir yang terlambat tampil tidak menyisakan tanda terkunci`() = runBlocking {
        val hp = buka(kasir).also { it.masukkanPin() }
        val scope = CoroutineScope(Dispatchers.Unconfined)
        QuickPinLockController(scope = scope, pinUnlockService = hp.pin).lockScreen()
        scope.cancel()

        // HP diputar atau tema berganti: halaman dibuat ulang selama aplikasi masih hidup.
        hp.session.applyStartupLock(hp.tracker)

        assertFalse(hp.session.requiresPinUnlock())
    }

    @Test
    fun `layar yang dikunci selagi pemeriksaan sepulang berjalan tetap terkunci, dan PIN sesudahnya tidak tertimpa`() = untukTiapPeran { user ->
        val hp = buka(user).also { it.masukkanPin() }
        penyimpanan.saatMembaca = { hp.session.lockForResume(LockReason.LOCK_BUTTON) }
        hp.session.applyResumeLock(hp.tracker)
        assertTrue("dikunci", hp.session.requiresPinUnlock())

        // Batasnya sudah lewat, tetapi layar dikunci lalu dibuka lagi dengan PIN sebelum pemeriksaannya selesai.
        hp.masukkanPin()
        elapsed += BATAS_MENIT * 60_000L
        penyimpanan.saatMembaca = {
            hp.session.lockForResume(LockReason.LOCK_BUTTON)
            hp.session.markPinUnlocked()
        }
        hp.session.applyResumeLock(hp.tracker)
        assertFalse("dibuka", hp.session.requiresPinUnlock())
    }

    @Test
    fun `dua pemeriksaan bersamaan, hasil terkunci tidak dibuang oleh hasil tetap terbuka`() = untukTiapPeran { user ->
        val session = buka(user).also { it.masukkanPin() }.session
        val pembukaan = session.beginLockCheck()
        val sepulang = session.beginLockCheck()

        session.finishLockCheck(pembukaan, reason = null)
        session.finishLockCheck(sepulang, LockReason.IDLE)

        assertTrue(session.requiresPinUnlock())
    }

    @Test
    fun `pindah toko tidak membuka layar yang terkunci selagi berpindah`() = untukTiapPeran { user ->
        val hp = buka(user).also { it.masukkanPin() }
        hp.session.saveAuthenticatedSession("a", "b", user, requirePin = false)
        assertFalse("tetap terbuka", hp.session.requiresPinUnlock())

        hp.session.lockForResume(LockReason.IDLE)
        hp.session.saveAuthenticatedSession("a", "b", user, requirePin = false)
        assertTrue("tetap terkunci", hp.session.requiresPinUnlock())
    }

    @Test
    fun `penyimpanan yang tidak terbaca berarti terkunci`() = untukTiapPeran { user ->
        buka(user).masukkanPin()
        penyimpanan.gagalMembaca = true

        val dipulihkan = buka(user, dariAwal = false)

        assertTrue("dipulihkan", dipulihkan.session.requiresPinUnlock())
        assertEquals("catatan", 0L, dipulihkan.tracker.remainingMillisBeforeLock(BATAS_MENIT))
        dipulihkan.masukkanPin()
        dipulihkan.session.applyResumeLock(dipulihkan.tracker)
        assertTrue("sepulang", dipulihkan.session.requiresPinUnlock())
    }

    @Test
    fun `tanda terkunci yang gagal disimpan tidak membuka layar`() = untukTiapPeran { user ->
        val hp = buka(user).also { it.masukkanPin() }
        hp.store.gagalMenyimpanKunci = true
        hp.session.lockForResume(LockReason.LOCK_BUTTON)
        hp.session.applyStartupLock(hp.tracker)
        assertTrue("halaman dibuat ulang", hp.session.requiresPinUnlock())

        assertTrue("proses dimatikan", buka(user, dariAwal = false, dititipkanTerkunci = true).session.requiresPinUnlock())
    }

    @Test
    fun `titipan terkunci dari sebelum PIN diterima tidak meminta PIN lagi`() = untukTiapPeran { user ->
        val hp = buka(user).also { it.masukkanPin() }

        hp.session.lockWhenOpened(isRestored = true, wasLocked = true)
        hp.session.applyStartupLock(hp.tracker)

        assertFalse(hp.session.requiresPinUnlock())
    }

    @Test
    fun `setiap penguncian menulis satu baris alasan tanpa data pengguna`() = runBlocking {
        fun alasan(langkah: suspend () -> Unit): List<String> {
            ShadowLog.clear()
            runBlocking { langkah() }
            return ShadowLog.getLogsForTag(LockLog.TAG).map { it.msg }
        }
        lateinit var hp: Aplikasi
        assertEquals(listOf("terkunci, alasan: aplikasi baru dibuka"), alasan { hp = buka(kasir) })
        assertEquals(emptyList<String>(), alasan { hp.masukkanPin() })
        assertEquals(
            listOf("terkunci, alasan: tombol kunci"),
            alasan { repeat(3) { hp.session.lockForResume(LockReason.LOCK_BUTTON) } },
        )
        assertEquals(listOf("terkunci, alasan: belum dibuka sejak terakhir terkunci"), alasan { hp = buka(kasir, dariAwal = false) })
        hp.masukkanPin()
        assertEquals(
            listOf("terkunci, alasan: diam melewati batas"),
            alasan {
                elapsed += BATAS_MENIT * 60_000L
                hp.session.applyResumeLock(hp.tracker)
            },
        )
        hp.masukkanPin()
        assertEquals(
            listOf("terkunci, alasan: HP menyala ulang atau aplikasi diperbarui"),
            alasan {
                boot = 8L
                hp = buka(kasir, dariAwal = false)
            },
        )
        hp.masukkanPin()
        penyimpanan.gagalMenulis = true
        assertEquals(listOf("Menyimpan catatan aktivitas gagal: IOException"), alasan { hp.tracker.markSessionActiveNow() })
        assertEquals(listOf("terkunci, alasan: sesi habis"), alasan { hp.session.handleUnauthorized("alasan server") })
    }

    /** Penjaga keamanan: semua keadaan ini tetap harus meminta PIN, juga saat penyimpanan gagal. */
    @Test
    fun `aplikasi baru, proses dimatikan, HP menyala ulang, dan batas diam terlewati tetap meminta PIN`() = untukTiapPeran { user ->
        for (gagal in listOf(false, true)) {
            penyimpanan.gagalMenulis = false
            boot = 7L
            settings.setIdleActivitySnapshot(IdleActivitySnapshot(1_000L, bootCount = 7L))
            penyimpanan.gagalMenulis = gagal
            val nama = "gagal menyimpan: $gagal"
            val hp = buka(user).also { it.masukkanPin() }

            elapsed += BATAS_MENIT * 60_000L
            assertEquals(nama, 0L, hp.tracker.remainingMillisBeforeLock(BATAS_MENIT))
            hp.session.applyResumeLock(hp.tracker)
            assertTrue("$nama, batas diam", hp.session.requiresPinUnlock())

            assertTrue("$nama, dibuka dari awal", buka(user).session.requiresPinUnlock())

            hp.masukkanPin()
            elapsed += BATAS_MENIT * 60_000L
            assertTrue("$nama, dipulihkan setelah batas diam", buka(user, dariAwal = false).session.requiresPinUnlock())

            hp.masukkanPin()
            boot = 8L
            elapsed = 60_000L
            assertTrue("$nama, menyala ulang", buka(user, dariAwal = false).session.requiresPinUnlock())
            elapsed = 9_000_000L
        }
    }

    private fun untukTiapPeran(uji: suspend (SessionUser) -> Unit) = runBlocking {
        val gagal = listOf(kasir, pemilik).mapNotNull { user ->
            penyimpanan.pulihkan()
            boot = 7L
            elapsed = 9_000_000L
            siapkan()
            runCatching { uji(user) }.exceptionOrNull()?.let { "${user.role}: ${it.message ?: it}" }
        }
        assertEquals("", gagal.joinToString("\n"))
    }

    private inner class Aplikasi(val store: SesiTersadap) {
        val session = SessionManager(store, readOpenedMarker = { "$boot:1" })
        val tracker = IdleLockTracker(settings, { elapsed }, { boot }, Dispatchers.Unconfined)
        val pin: PinUnlockService = DefaultPinUnlockService(
            authApiProvider = { serverMenerima },
            sessionManager = session,
            verifierStore = InMemoryOfflinePinVerifierStore(pbkdf2Iterations = 100),
            ioDispatcher = Dispatchers.Unconfined,
            elapsedRealtimeMillis = { elapsed },
            bootCountProvider = { boot },
            clockMillis = { 1_800_000_000_000L + elapsed },
            onBeforeSessionUnlocked = { tracker.markSessionActiveNow() },
        )

        suspend fun masukkanPin() {
            assertEquals(PinUnlockResult.Unlocked, (pin.unlock("271828") as RepositoryResult.Success).data)
            assertFalse("PIN diterima", session.requiresPinUnlock())
        }
    }

    /** Proses baru, dengan urutan yang sama seperti `MainActivity`. */
    private suspend fun buka(user: SessionUser, dariAwal: Boolean = true, dititipkanTerkunci: Boolean = false): Aplikasi {
        val store = SesiTersadap(SharedPreferencesTokenStore(context))
        store.saveSessionUser(user)
        return Aplikasi(store).also {
            it.session.lockWhenOpened(isRestored = !dariAwal, wasLocked = dititipkanTerkunci)
            it.session.applyStartupLock(it.tracker)
        }
    }

    private val serverMenerima: AuthApi = object : AuthApi by (
        Proxy.newProxyInstance(javaClass.classLoader, arrayOf(AuthApi::class.java)) { _, _, _ -> error("unused") } as AuthApi
        ) {
        override suspend fun unlock(request: UnlockRequestDto): Response<ApiEnvelope<UnlockDataDto>> =
            Response.success(ApiEnvelope(data = UnlockDataDto(valid = true, attemptsLeft = 3)))
    }

    private fun prefs() = context.getSharedPreferences("dagara_session", Context.MODE_PRIVATE)

    private companion object {
        const val BATAS_MENIT = 5
        val kasir = SessionUser(userId = "k-1", name = "Rina", role = "KASIR", isActive = true)
        val pemilik = SessionUser(userId = "p-1", name = "Budi", role = "OWNER", isActive = true)
    }
}

/** Menjalankan sesuatu tepat setelah tanda terkunci dibaca, meniru PIN yang diterima di thread lain pada saat itu. */
private class SesiTersadap(private val asli: TokenStore) : TokenStore by asli {
    var setelahMembacaKunci: (() -> Unit)? = null
    var gagalMenyimpanKunci = false

    /** Android Keystore tidak ada di test; tokennya sendiri tidak diperiksa di sini. */
    override fun saveTokens(accessToken: String, refreshToken: String) = Unit

    override fun saveScreenLocked(locked: Boolean) {
        if (!gagalMenyimpanKunci) asli.saveScreenLocked(locked)
    }

    override fun isScreenLocked(): Boolean {
        val terkunci = asli.isScreenLocked()
        setelahMembacaKunci?.also { setelahMembacaKunci = null }?.invoke()
        return terkunci
    }
}

private class PenyimpananRewel(private val asli: AppSettingDao = FakeIdleAppSettingDao()) : AppSettingDao by asli {
    var gagalMenulis = false
    var gagalMembaca = false
    var saatMembaca: (() -> Unit)? = null

    fun pulihkan() {
        gagalMenulis = false
        gagalMembaca = false
        saatMembaca = null
    }

    override suspend fun getValue(key: String): String? {
        if (gagalMembaca) throw IOException("tidak terbaca")
        val nilai = asli.getValue(key)
        saatMembaca?.also { saatMembaca = null }?.invoke()
        return nilai
    }

    override suspend fun upsertAll(settings: List<AppSettingEntity>) {
        if (gagalMenulis) throw IOException("penyimpanan penuh")
        asli.upsertAll(settings)
    }
}
