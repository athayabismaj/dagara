package id.dagara.app.ui.settings

import id.dagara.app.data.model.DocumentSettings
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.v1.DocumentSettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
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
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DocumentSettingsViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun saveRemainsDisabledWhenGetReturns404OrError() = runTest {
        val fake = FakeDocumentSettingsRepository(
            getResult = RepositoryResult.Error(code = "NOT_FOUND", message = "Endpoint belum tersedia."),
        )
        val vm = DocumentSettingsViewModel(fake)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.isLoadedFromServer)
        assertFalse(state.canSave)
        assertNotNull(state.loadError)

        // Memanggil save() saat belum berhasil GET tidak boleh mengirim PUT.
        vm.save()
        advanceUntilIdle()
        assertEquals(0, fake.putCalls)
    }

    @Test
    fun saveRemainsDisabledWhenOfflineExceptionOccurs() = runTest {
        val fake = FakeDocumentSettingsRepository(
            getResult = RepositoryResult.Exception(RuntimeException("no network")),
        )
        val vm = DocumentSettingsViewModel(fake)
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isLoadedFromServer)
        assertFalse(vm.uiState.value.canSave)
        assertTrue(vm.uiState.value.loadError.orEmpty().contains("coba lagi", ignoreCase = true))
        vm.save()
        advanceUntilIdle()
        assertEquals(0, fake.putCalls)
    }

    @Test
    fun retryAfterFailureLoadsSuccessfullyAndEnablesSave() = runTest {
        val fake = FakeDocumentSettingsRepository(
            getResult = RepositoryResult.Error(code = "HTTP_500", message = "Server sibuk"),
        )
        val vm = DocumentSettingsViewModel(fake)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.canSave)

        fake.getResult = RepositoryResult.Success(
            DocumentSettings(
                invoiceTerms = listOf("Retur maksimal 3 hari"),
                invoiceFooter = "Terima kasih",
                fleetOptions = listOf("Pick-up toko"),
                driverInstructions = listOf("Hubungi mandor"),
                updatedAt = "2026-12-22T09:00:00Z",
            ),
        )
        vm.load()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isLoadedFromServer)
        assertTrue(vm.uiState.value.canSave)
        assertNull(vm.uiState.value.loadError)

        vm.onInvoiceFooterChanged("Terima kasih banyak")
        vm.save()
        advanceUntilIdle()

        assertEquals(1, fake.putCalls)
        assertEquals("Terima kasih banyak", fake.lastSaved?.invoiceFooter)
        assertEquals("Pengaturan dokumen berhasil disimpan.", vm.uiState.value.saveMessage)
    }

    private class FakeDocumentSettingsRepository(
        var getResult: RepositoryResult<DocumentSettings>,
    ) : DocumentSettingsRepository {
        var putCalls: Int = 0
        var lastSaved: DocumentSettings? = null

        override suspend fun getDocumentSettings(): RepositoryResult<DocumentSettings> = getResult

        override suspend fun updateDocumentSettings(
            settings: DocumentSettings,
        ): RepositoryResult<DocumentSettings> {
            putCalls++
            lastSaved = settings
            return RepositoryResult.Success(settings.copy(updatedAt = "2026-12-22T10:00:00Z"))
        }
    }
}
