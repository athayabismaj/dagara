package id.dagara.app.ui.settings

import id.dagara.app.data.model.DocumentSettings
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.v1.DocumentSettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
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

    @Test
    fun validationErrorRoutesByDetailsFieldAndIndexIgnoringMessageText() = runTest {
        val fake = FakeDocumentSettingsRepository(
            getResult = RepositoryResult.Success(
                DocumentSettings(
                    invoiceTerms = listOf("Syarat satu", "Syarat dua"),
                    invoiceFooter = "Footer aman",
                    fleetOptions = listOf("Pick-up"),
                    driverInstructions = listOf("Hubungi dulu"),
                    updatedAt = "2026-12-22T09:00:00Z",
                ),
            ),
        )
        val vm = DocumentSettingsViewModel(fake)
        advanceUntilIdle()

        // 1. Error di butir index 1 invoiceTerms meskipun teks message menyebut catatan kaki.
        fake.putResult = RepositoryResult.Error(
            code = ApiErrorCodes.VALIDATION_ERROR,
            message = "Catatan kaki terlalu panjang",
            details = buildJsonObject {
                put("field", "invoiceTerms")
                put("reason", "duplicate")
                put("index", 1)
            },
        )
        vm.save()
        advanceUntilIdle()

        val termState = vm.uiState.value
        assertNull(termState.saveError)
        assertNull(termState.invoiceFooterError)
        assertNull(termState.invoiceTermErrors[0])
        assertTrue(termState.invoiceTermErrors[1].orEmpty().contains("baris 2"))
        assertTrue(termState.invoiceTermErrors[1].orEmpty().contains("sama"))

        // Edit butir 1 menghapus error butir 1.
        vm.updateInvoiceTerm(1, "Syarat dua baru")
        assertNull(vm.uiState.value.invoiceTermErrors[1])

        // 2. Error di invoiceFooter tanpa index meskipun message menyebut armada.
        fake.putResult = RepositoryResult.Error(
            code = ApiErrorCodes.VALIDATION_ERROR,
            message = "Pilihan armada tidak valid",
            details = buildJsonObject {
                put("field", "invoiceFooter")
                put("reason", "too_long")
            },
        )
        vm.save()
        advanceUntilIdle()

        assertNull(vm.uiState.value.saveError)
        assertNull(vm.uiState.value.fleetOptionsError)
        assertTrue(vm.uiState.value.invoiceFooterError.orEmpty().contains("Catatan kaki faktur"))
        assertTrue(vm.uiState.value.invoiceFooterError.orEmpty().contains("panjang"))

        // 3. Error level daftar fleetOptions tanpa index.
        fake.putResult = RepositoryResult.Error(
            code = ApiErrorCodes.VALIDATION_ERROR,
            message = "Instruksi salah",
            details = buildJsonObject {
                put("field", "fleetOptions")
                put("reason", "too_many")
            },
        )
        vm.save()
        advanceUntilIdle()

        assertNull(vm.uiState.value.saveError)
        assertTrue(vm.uiState.value.fleetOptionsError.orEmpty().contains("Pilihan armada"))
        assertTrue(vm.uiState.value.fleetOptionsError.orEmpty().contains("terlalu banyak"))
    }

    @Test
    fun removingItemShiftsRemainingValidationErrorIndex() = runTest {
        val fake = FakeDocumentSettingsRepository(
            getResult = RepositoryResult.Success(
                DocumentSettings(
                    invoiceTerms = listOf("Satu", "Dua", "Tiga"),
                    updatedAt = "2026-12-22T09:00:00Z",
                ),
            ),
        )
        fake.putResult = RepositoryResult.Error(
            code = ApiErrorCodes.VALIDATION_ERROR,
            message = "pesan acak",
            details = buildJsonObject {
                put("field", "invoiceTerms")
                put("reason", "control_char")
                put("index", 2)
            },
        )
        val vm = DocumentSettingsViewModel(fake)
        advanceUntilIdle()
        vm.save()
        advanceUntilIdle()

        assertNotNull(vm.uiState.value.invoiceTermErrors[2])
        vm.removeInvoiceTerm(0)
        assertNull(vm.uiState.value.invoiceTermErrors[2])
        assertNotNull(vm.uiState.value.invoiceTermErrors[1])
    }

    private class FakeDocumentSettingsRepository(
        var getResult: RepositoryResult<DocumentSettings>,
    ) : DocumentSettingsRepository {
        var putCalls: Int = 0
        var lastSaved: DocumentSettings? = null
        var putResult: RepositoryResult<DocumentSettings>? = null

        override suspend fun getDocumentSettings(): RepositoryResult<DocumentSettings> = getResult

        override suspend fun updateDocumentSettings(
            settings: DocumentSettings,
        ): RepositoryResult<DocumentSettings> {
            putCalls++
            lastSaved = settings
            return putResult ?: RepositoryResult.Success(settings.copy(updatedAt = "2026-12-22T10:00:00Z"))
        }
    }
}
