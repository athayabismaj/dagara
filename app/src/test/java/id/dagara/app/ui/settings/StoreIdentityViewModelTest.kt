package id.dagara.app.ui.settings

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.media.PreparedReceiptLogo
import id.dagara.app.data.media.ReceiptMediaKind
import id.dagara.app.data.media.ReceiptMediaLocalCache
import id.dagara.app.data.repository.v1.V1StoreSettingsRepository
import id.dagara.app.data.session.SessionUser
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Identitas toko: satu simpanan mengubah satu data, dan data terakhir tetap terbaca tanpa internet. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class StoreIdentityViewModelTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val dispatcher = StandardTestDispatcher()
    private val server = FakeSettingsServer()
    private val owner = SessionUser(
        userId = "u-1", name = "Hendra", role = "OWNER", isActive = true,
        tenantId = "ten-1", tenantName = "Maju Jaya", tenantCode = "MAJU", tenantTimezone = "Asia/Makassar",
    )
    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3)
    private val logo = PreparedReceiptLogo(png, "logo.png")
    private lateinit var database: TbTerminalDatabase
    private lateinit var localSettings: LocalAppSettingsDataSource
    private lateinit var mediaCache: ReceiptMediaLocalCache

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), TbTerminalDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor(Runnable::run)
            .setTransactionExecutor(Runnable::run)
            .build()
        localSettings = LocalAppSettingsDataSource(database.appSettingDao())
        mediaCache = ReceiptMediaLocalCache(File(folder.root, "media"))
        runBlocking { localSettings.setActiveTenant("ten-1", "MAJU", "Maju Jaya") }
    }

    @After
    fun tearDown() {
        database.close()
        Dispatchers.resetMain()
    }

    @Test
    fun `tiap baris mengubah datanya sendiri dan tidak menyentuh yang lain`() = runTest(dispatcher) {
        val page = openPage()
        val changes = mapOf(
            IdentityField.STORE_NAME to "TB Baru",
            IdentityField.BRANCH to "Cabang Timur",
            IdentityField.PHONE to "0899",
            IdentityField.ADDRESS to "Jl. Baru 2",
        )
        changes.forEach { (field, text) ->
            // Diubah dari perangkat lain setelah halaman dibuka.
            server.settings = server.settings.copy(outlet = server.settings.outlet.copy(receiptFooter = "Footer ${field.name}"))
            val before = server.settings
            val puts = server.outletPuts

            save(page, field, "  $text  ")

            val after = before.outlet
            val expected = when (field) {
                IdentityField.STORE_NAME -> after.copy(name = text)
                IdentityField.BRANCH -> after.copy(branchLabel = text)
                IdentityField.PHONE -> after.copy(phone = text)
                else -> after.copy(address = text)
            }
            assertEquals(field.name, expected, server.settings.outlet)
            assertEquals(puts + 1, server.outletPuts)
            assertNull("Lembar tertutup", page.uiState.value.editing)
            assertEquals("Nilai langsung berubah", text, page.uiState.value.value(field))
        }
        assertEquals(0, server.settingsPuts)
        assertEquals("TB Baru", localSettings.getCachedStoreConfig().storeName)
    }

    @Test
    fun `nama usaha hanya mengirim nama usaha`() = runTest(dispatcher) {
        val page = openPage()
        val outlet = server.settings.outlet

        save(page, IdentityField.BUSINESS_NAME, "Maju Bersama")

        assertEquals("Maju Bersama", page.uiState.value.businessName)
        assertEquals(1, server.tenantPuts)
        assertEquals(0, server.outletPuts)
        assertEquals(outlet, server.settings.outlet)
    }

    @Test
    fun `data kosong boleh disimpan kecuali kedua nama`() = runTest(dispatcher) {
        val page = openPage()

        listOf(IdentityField.BRANCH, IdentityField.PHONE, IdentityField.ADDRESS).forEach { save(page, it, " ") }
        assertEquals("", server.settings.outlet.branchLabel)
        assertNull(server.settings.outlet.phone)
        assertNull(server.settings.outlet.address)
        assertEquals("", page.uiState.value.address)

        val puts = server.outletPuts
        listOf(IdentityField.BUSINESS_NAME, IdentityField.STORE_NAME).forEach { field ->
            save(page, field, " ")
            assertEquals(field, page.uiState.value.editing)
            assertEquals("${field.label} tidak boleh kosong.", page.uiState.value.fieldError)
        }
        assertEquals(puts, server.outletPuts)
        assertEquals(0, server.tenantPuts)
    }

    @Test
    fun `batas panjang sama dengan server`() = runTest(dispatcher) {
        val page = openPage()

        save(page, IdentityField.STORE_NAME, "x".repeat(151))
        assertNotNull(page.uiState.value.fieldError)
        save(page, IdentityField.BRANCH, "x".repeat(61))
        assertEquals("Nama cabang maksimal 60 karakter.", page.uiState.value.fieldError)
        assertEquals(0, server.outletPuts)

        // Emoji dihitung satu huruf, sama seperti server.
        save(page, IdentityField.STORE_NAME, "🧱".repeat(150))
        assertNull(page.uiState.value.fieldError)
        assertEquals(1, server.outletPuts)
    }

    @Test
    fun `menyimpan nilai yang sama tidak mengirim apa pun`() = runTest(dispatcher) {
        val page = openPage()

        save(page, IdentityField.PHONE, "0812")

        assertNull(page.uiState.value.editing)
        assertEquals(0, server.outletPuts)
    }

    @Test
    fun `isian yang tidak diubah tidak menimpa nilai yang baru datang dari server`() = runTest(dispatcher) {
        val page = openPage()
        page.open(IdentityField.PHONE)
        server.settings = server.settings.copy(outlet = server.settings.outlet.copy(phone = "0899"))
        page.load()
        advanceUntilIdle()

        page.save()
        advanceUntilIdle()

        assertEquals(0, server.outletPuts)
        assertEquals("0899", page.uiState.value.phone)
    }

    @Test
    fun `tanpa internet data terakhir tetap terbaca dan simpan meminta internet`() = runTest(dispatcher) {
        openPage()
        server.isDown = true

        val page = openPage()
        with(page.uiState.value) {
            assertTrue(isLoaded)
            assertTrue(isStale)
            assertEquals(listOf("Maju Jaya", "TB Lama", "Cabang Utara", "0812", "Jl. Lama 1"), IdentityField.entries.map(::value))
            assertEquals("MAJU", businessCode)
            assertEquals("Asia/Makassar", timezone)
        }

        IdentityField.entries.forEach { field ->
            save(page, field, "Baru")
            assertEquals(field.name, IDENTITY_NEEDS_INTERNET, page.uiState.value.fieldError)
            assertEquals("Lembar tetap terbuka dengan isiannya", "Baru", page.uiState.value.draft)
            page.close()
        }
        assertEquals("TB Lama", page.uiState.value.storeName)
        assertEquals("TB Lama", localSettings.getCachedStoreConfig().storeName)
    }

    @Test
    fun `tanpa internet dan belum pernah termuat tidak menampilkan isian kosong`() = runTest(dispatcher) {
        server.isDown = true

        val page = openPage()

        assertFalse(page.uiState.value.isLoaded)
        assertNotNull(page.uiState.value.loadError)
    }

    @Test
    fun `logo diunggah lalu dihapus dan struk ikut berubah`() = runTest(dispatcher) {
        val page = openPage()
        assertNull(page.uiState.value.logoUrl)

        page.uploadLogo { logo }
        advanceUntilIdle()

        assertNotNull(page.uiState.value.logoUrl)
        assertTrue(File(page.uiState.value.logoFilePath!!).isFile)
        assertNotNull(localSettings.getReceiptIdentityExtras().receiptLogoUrl)
        assertEquals(1, page.uiState.value.logoVersion)
        assertNotNull(mediaCache.getFile("ten-1", "out-1", ReceiptMediaKind.LOGO))

        page.deleteLogo()
        advanceUntilIdle()

        assertNull(page.uiState.value.logoUrl)
        assertNull(page.uiState.value.logoFilePath)
        assertNull(localSettings.getReceiptIdentityExtras().receiptLogoUrl)
        assertNull(mediaCache.getFile("ten-1", "out-1", ReceiptMediaKind.LOGO))
    }

    @Test
    fun `berkas yang bukan gambar tidak dikirim`() = runTest(dispatcher) {
        val page = openPage()

        page.uploadLogo { null }
        advanceUntilIdle()
        assertEquals(LOGO_UNREADABLE, page.uiState.value.logoError)

        page.uploadLogo { throw java.io.IOException("rusak") }
        advanceUntilIdle()
        assertEquals(LOGO_UNREADABLE, page.uiState.value.logoError)
        assertNull(server.logoUrl)
        assertFalse(page.uiState.value.isLogoBusy)
    }

    @Test
    fun `logo pertama menyalakan Tampilkan logo`() = runTest(dispatcher) {
        switchLogo(false)
        val page = openPage()
        val before = server.settings.outlet

        page.uploadLogo { logo }
        advanceUntilIdle()

        assertTrue(server.settings.outlet.showLogoOnReceipt)
        assertTrue(localSettings.getReceiptIdentityExtras().showLogoOnReceipt)
        assertNotNull(localSettings.getReceiptIdentityExtras().receiptLogoUrl)
        assertNotNull(page.uiState.value.logoUrl)
        assertNull(page.uiState.value.logoError)
        assertEquals(before.copy(showLogoOnReceipt = true, receiptLogoUrl = server.logoUrl), server.settings.outlet)
    }

    @Test
    fun `mengganti logo tidak menyalakan sakelar yang dimatikan`() = runTest(dispatcher) {
        val page = openPage()
        page.uploadLogo { logo }
        advanceUntilIdle()
        switchLogo(false)
        val puts = server.outletPuts

        page.uploadLogo { logo }
        advanceUntilIdle()

        assertFalse(server.settings.outlet.showLogoOnReceipt)
        assertEquals(puts, server.outletPuts)
        assertNull(page.uiState.value.logoError)
    }

    @Test
    fun `logo yang sudah diunggah dari HP lain dianggap penggantian`() = runTest(dispatcher) {
        switchLogo(false)
        val page = openPage()
        server.settings = server.settings.copy(outlet = server.settings.outlet.copy(receiptLogoUrl = "/logo-lain"))

        page.uploadLogo { logo }
        advanceUntilIdle()

        assertFalse(server.settings.outlet.showLogoOnReceipt)
        assertEquals(0, server.outletPuts)
    }

    @Test
    fun `sakelar yang gagal disimpan diberitahukan dan logo tetap terunggah`() = runTest(dispatcher) {
        switchLogo(false)
        server.failOutletUpdate = true
        val page = openPage()

        page.uploadLogo { logo }
        advanceUntilIdle()

        assertEquals(LOGO_SWITCH_NOT_SAVED, page.uiState.value.logoError)
        assertNotNull(page.uiState.value.logoUrl)
        assertFalse(page.uiState.value.isLogoBusy)
    }

    @Test
    fun `tanpa internet logo tetap tampil dan unggah atau hapus meminta internet`() = runTest(dispatcher) {
        openPage().apply { uploadLogo { logo } }
        advanceUntilIdle()
        server.isDown = true

        val page = openPage()
        assertTrue(File(page.uiState.value.logoFilePath!!).isFile)

        page.uploadLogo { logo }
        advanceUntilIdle()
        assertEquals(IDENTITY_NEEDS_INTERNET, page.uiState.value.logoError)
        page.deleteLogo()
        advanceUntilIdle()
        assertEquals(IDENTITY_NEEDS_INTERNET, page.uiState.value.logoError)
        assertTrue(File(page.uiState.value.logoFilePath!!).isFile)
    }

    private fun switchLogo(on: Boolean) {
        server.settings = server.settings.copy(outlet = server.settings.outlet.copy(showLogoOnReceipt = on))
    }

    private fun TestScope.openPage(): StoreIdentityViewModel {
        val repository = V1StoreSettingsRepository(
            settingsApiProvider = { server },
            outletApiProvider = { server.outlets },
            localAppSettingsDataSource = localSettings,
            receiptMediaLocalCache = mediaCache,
            ioDispatcher = dispatcher,
        )
        return StoreIdentityViewModel(repository, localSettings, mediaCache) { owner }.also { advanceUntilIdle() }
    }

    private fun TestScope.save(page: StoreIdentityViewModel, field: IdentityField, text: String) {
        page.open(field)
        page.type(text)
        page.save()
        advanceUntilIdle()
    }
}
