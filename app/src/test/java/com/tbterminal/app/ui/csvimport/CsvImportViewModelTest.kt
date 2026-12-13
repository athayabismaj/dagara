package com.tbterminal.app.ui.csvimport

import com.tbterminal.app.data.csv.CSV_MAX_CHARACTERS
import com.tbterminal.app.data.model.OutletSummary
import com.tbterminal.app.data.repository.InventoryRepository
import com.tbterminal.app.data.repository.RepositoryResult
import com.tbterminal.app.data.repository.v1.CsvImportCommitResult
import com.tbterminal.app.data.repository.v1.CsvImportPreviewData
import com.tbterminal.app.data.repository.v1.CsvImportRowError
import com.tbterminal.app.data.repository.v1.CsvImportType
import com.tbterminal.app.data.repository.v1.ImportRepository
import java.lang.reflect.Proxy
import java.nio.charset.Charset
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
class CsvImportViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class FakeImportRepo : ImportRepository {
        var lastPreviewCsv: String? = null
        var nextPreview: CsvImportPreviewData = CsvImportPreviewData(
            totalRows = 1,
            validRows = 1,
            invalidRows = 0,
            allValid = true,
            errors = emptyList(),
        )

        override suspend fun downloadTemplate(type: CsvImportType) =
            RepositoryResult.Success("header\n".toByteArray())

        override suspend fun previewCsv(
            type: CsvImportType,
            csv: String,
            outletId: String?,
        ): RepositoryResult<CsvImportPreviewData> {
            lastPreviewCsv = csv
            return RepositoryResult.Success(nextPreview)
        }

        override suspend fun commitCsv(
            type: CsvImportType,
            csv: String,
            outletId: String?,
        ): RepositoryResult<CsvImportCommitResult> {
            return RepositoryResult.Success(CsvImportCommitResult(importedCount = 1, openingBalancesCount = 1))
        }
    }

    private val fakeInventoryRepo: InventoryRepository = object : InventoryRepository by (
        Proxy.newProxyInstance(
            InventoryRepository::class.java.classLoader,
            arrayOf(InventoryRepository::class.java),
        ) { _, method, _ -> error("unexpected ${method.name}") } as InventoryRepository
        ) {
        override suspend fun getOutlets(): RepositoryResult<List<OutletSummary>> =
            RepositoryResult.Success(listOf(OutletSummary("out-1", "MAIN", "Pusat", true)))
    }

    @Test
    fun decodesWindows1252SpecialCharactersRunsPreviewAndCommitsProducts() = runTest {
        val importRepo = FakeImportRepo()
        var committedCallbackCount = 0
        val vm = CsvImportViewModel(importRepo, fakeInventoryRepo) { committedCallbackCount++ }
        advanceUntilIdle()

        val win1252Bytes = "name\nCat Tembok Ø 5kg\nPipa ½ inch".toByteArray(Charset.forName("windows-1252"))
        importRepo.nextPreview = CsvImportPreviewData(
            totalRows = 2,
            validRows = 1,
            invalidRows = 1,
            allValid = false,
            errors = listOf(CsvImportRowError(2, "P-2", "Kategori wajib diisi")),
        )

        vm.onCsvFilePicked("produk.csv", win1252Bytes)
        advanceUntilIdle()

        assertEquals("Windows-1252", vm.uiState.value.detectedEncoding)
        assertTrue(importRepo.lastPreviewCsv!!.contains("Cat Tembok Ø 5kg"))
        assertTrue(importRepo.lastPreviewCsv!!.contains("Pipa ½ inch"))
        assertFalse(vm.uiState.value.canCommit)

        importRepo.nextPreview = CsvImportPreviewData(
            totalRows = 2,
            validRows = 2,
            invalidRows = 0,
            allValid = true,
            errors = emptyList(),
        )
        vm.onCsvFilePicked("produk.csv", win1252Bytes)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.canCommit)

        vm.commitImport()
        advanceUntilIdle()
        assertEquals(1, committedCallbackCount)
        assertNotNull(vm.uiState.value.successMessage)
        assertNull(vm.uiState.value.preparedCsv)
    }

    @Test
    fun rejectsOversizedFileBeforePreview() = runTest {
        val importRepo = FakeImportRepo()
        val vm = CsvImportViewModel(importRepo, fakeInventoryRepo)
        advanceUntilIdle()

        val hugeBytes = ByteArray(CSV_MAX_CHARACTERS + 1) { 'x'.code.toByte() }
        vm.onCsvFilePicked("huge.csv", hugeBytes)
        advanceUntilIdle()

        assertNull(importRepo.lastPreviewCsv)
        assertNotNull(vm.uiState.value.errorMessage)
    }
}
