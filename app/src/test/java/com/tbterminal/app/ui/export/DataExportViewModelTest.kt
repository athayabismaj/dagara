package com.tbterminal.app.ui.export

import com.tbterminal.app.data.model.CsvDelimiterOption
import com.tbterminal.app.data.model.DataExportJob
import com.tbterminal.app.data.model.DataExportPage
import com.tbterminal.app.data.model.DataExportStatus
import com.tbterminal.app.data.model.ExportCsvType
import com.tbterminal.app.data.remote.ApiErrorCodes
import com.tbterminal.app.data.repository.RepositoryResult
import com.tbterminal.app.data.repository.v1.CsvExportFilter
import com.tbterminal.app.data.repository.v1.ExportRepository
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DataExportViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun initialStateDefaultsToThirtyDayRangeAndSemicolonDelimiter() {
        val vm = DataExportViewModel(FakeExportRepository(), autoLoad = false)
        val today = LocalDate.now()
        val expectedStart = today.minusDays(29).format(DateTimeFormatter.ISO_LOCAL_DATE)
        val expectedEnd = today.format(DateTimeFormatter.ISO_LOCAL_DATE)

        assertEquals(12, ExportCsvType.entries.size)
        assertEquals(expectedStart, vm.uiState.value.startDate)
        assertEquals(expectedEnd, vm.uiState.value.endDate)
        assertEquals(CsvDelimiterOption.SEMICOLON, vm.uiState.value.delimiter)
        assertFalse(vm.uiState.value.isExporting)
        assertNull(vm.uiState.value.exportMessage)
    }

    @Test
    fun setDateRangeNormalizesInvertedDatesAndClearsFeedback() = runTest(dispatcher) {
        val vm = DataExportViewModel(FakeExportRepository(), autoLoad = false)
        vm.notifyExportOpenFailed()
        assertTrue(vm.uiState.value.isError)

        vm.setDateRange(LocalDate.of(2026, 11, 20), LocalDate.of(2026, 11, 1))

        assertEquals("2026-11-01", vm.uiState.value.startDate)
        assertEquals("2026-11-20", vm.uiState.value.endDate)
        assertNull(vm.uiState.value.exportMessage)
        assertFalse(vm.uiState.value.isError)
    }

    @Test
    fun exportCsvSuccessHonorsDelimiterAndUpdatesMessage() = runTest(dispatcher) {
        val repo = FakeExportRepository()
        val vm = DataExportViewModel(repo, autoLoad = false)
        vm.setDateRange(LocalDate.of(2026, 11, 10), LocalDate.of(2026, 11, 25))
        vm.setDelimiter(CsvDelimiterOption.COMMA)
        val out = TrackingByteArrayOutputStream()

        vm.exportCsv(ExportCsvType.TRANSACTION_ITEMS, out)
        advanceUntilIdle()

        assertEquals(ExportCsvType.TRANSACTION_ITEMS, repo.lastExportType)
        assertEquals(CsvDelimiterOption.COMMA, repo.lastDelimiter)
        assertEquals("2026-11-10", repo.lastFilter?.startDate)
        assertEquals("2026-11-25", repo.lastFilter?.endDate)
        assertFalse(vm.uiState.value.isExporting)
        assertFalse(vm.uiState.value.isError)
        assertEquals(ExportCsvType.TRANSACTION_ITEMS, vm.uiState.value.lastExportedType)
        assertTrue(vm.uiState.value.exportMessage?.contains("Detail item penjualan") == true)
        assertEquals("ok", out.toString(Charsets.UTF_8))
    }

    @Test
    fun exportCsvFailureSetsErrorAndClosesOutputStream() = runTest(dispatcher) {
        val repo = FakeExportRepository(csvError = RepositoryResult.Error(code = "SERVER_BUSY", message = "Server sibuk"))
        val vm = DataExportViewModel(repo, autoLoad = false)
        val out = TrackingByteArrayOutputStream()

        vm.exportCsv(ExportCsvType.RECEIVABLES, out)
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isExporting)
        assertTrue(vm.uiState.value.isError)
        assertEquals("Server sibuk", vm.uiState.value.exportMessage)
        assertTrue(out.closed)

        vm.clearFeedback()
        assertNull(vm.uiState.value.exportMessage)
        assertFalse(vm.uiState.value.isError)
    }

    @Test
    fun steppedPollingRunsOnlyWhileScreenVisibleAndStopsOnReadyOrExit() = runTest(dispatcher) {
        val pendingJob = DataExportJob(id = "exp-1", status = DataExportStatus.PENDING, createdAt = "2026-12-01T08:00:00Z")
        val readyJob = pendingJob.copy(status = DataExportStatus.READY, sizeBytes = 2048L)
        val repo = FakeExportRepository(
            requestResult = RepositoryResult.Success(pendingJob),
            statusQueue = ArrayDeque(
                listOf(
                    RepositoryResult.Success(pendingJob.copy(status = DataExportStatus.PROCESSING)),
                    RepositoryResult.Success(pendingJob.copy(status = DataExportStatus.PROCESSING)),
                    RepositoryResult.Success(pendingJob.copy(status = DataExportStatus.PROCESSING)),
                    RepositoryResult.Success(readyJob),
                )
            ),
        )
        val vm = DataExportViewModel(repo, autoLoad = false)

        // Screen closed -> requesting export must NOT start polling until screen becomes visible.
        vm.requestFullExport()
        runCurrent()
        assertFalse(vm.uiState.value.isPollingStatus)

        // Screen visible -> polls at 2s x3, then 5s -> transitions to READY and stops.
        vm.setScreenVisible(true)
        runCurrent()
        assertTrue(vm.uiState.value.isPollingStatus)

        advanceTimeBy(2_000L); runCurrent()
        assertEquals(1, repo.statusCallCount)
        advanceTimeBy(2_000L); runCurrent()
        assertEquals(2, repo.statusCallCount)
        advanceTimeBy(2_000L); runCurrent()
        assertEquals(3, repo.statusCallCount)

        // 4th tick uses 5_000ms backoff
        advanceTimeBy(2_500L); runCurrent()
        assertEquals(3, repo.statusCallCount)
        advanceTimeBy(2_500L); runCurrent()
        assertEquals(4, repo.statusCallCount)

        assertEquals(DataExportStatus.READY, vm.uiState.value.dataExports.first().status)
        assertFalse(vm.uiState.value.isPollingStatus)
    }

    @Test
    fun closingScreenCancelsActivePollingLoop() = runTest(dispatcher) {
        val pendingJob = DataExportJob(id = "exp-2", status = DataExportStatus.PROCESSING, createdAt = "2026-12-01T08:00:00Z")
        val repo = FakeExportRepository(
            listResult = RepositoryResult.Success(DataExportPage(listOf(pendingJob), 1, 1, 10, 1)),
            statusQueue = ArrayDeque(listOf(RepositoryResult.Success(pendingJob))),
        )
        val vm = DataExportViewModel(repo, autoLoad = true)
        vm.setScreenVisible(true)
        runCurrent()
        assertTrue(vm.uiState.value.isPollingStatus)

        vm.setScreenVisible(false)
        runCurrent()
        assertFalse(vm.uiState.value.isPollingStatus)

        advanceTimeBy(15_000L); runCurrent()
        assertEquals(0, repo.statusCallCount)
    }

    @Test
    fun fullExportErrorCodesMapInProgressFeatureDisabledExpiredAndNotReady() = runTest(dispatcher) {
        val job = DataExportJob(id = "exp-3", status = DataExportStatus.READY, createdAt = "2026-12-01T08:00:00Z")
        val repo = FakeExportRepository(
            listResult = RepositoryResult.Success(DataExportPage(listOf(job), 1, 1, 10, 1)),
            requestResult = RepositoryResult.Error(code = ApiErrorCodes.EXPORT_IN_PROGRESS, message = "Ekspor masih berjalan"),
            downloadError = RepositoryResult.Error(code = ApiErrorCodes.DATA_EXPORT_EXPIRED, message = "Tautan kedaluwarsa"),
        )
        val vm = DataExportViewModel(repo, autoLoad = true)
        advanceUntilIdle()

        vm.requestFullExport()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isError)
        assertEquals("Ekspor masih berjalan", vm.uiState.value.exportMessage)

        val out = TrackingByteArrayOutputStream()
        vm.downloadFullExport("exp-3", out)
        advanceUntilIdle()
        assertEquals(DataExportStatus.EXPIRED, vm.uiState.value.dataExports.first { it.id == "exp-3" }.status)
        assertEquals("Tautan kedaluwarsa", vm.uiState.value.exportMessage)
        assertTrue(out.closed)

        val disabledRepo = FakeExportRepository(
            requestResult = RepositoryResult.Error(code = ApiErrorCodes.FEATURE_DISABLED, message = "Fitur nonaktif"),
        )
        val disabledVm = DataExportViewModel(disabledRepo, autoLoad = false)
        disabledVm.requestFullExport()
        advanceUntilIdle()
        assertTrue(disabledVm.uiState.value.fullExportFeatureDisabled)
        assertTrue(disabledVm.uiState.value.isError)
    }

    private class TrackingByteArrayOutputStream : ByteArrayOutputStream() {
        var closed = false
            private set

        override fun close() {
            closed = true
            super.close()
        }
    }

    private class FakeExportRepository(
        private val csvError: RepositoryResult.Error? = null,
        private val requestResult: RepositoryResult<DataExportJob> = RepositoryResult.Error(code = "UNUSED", message = "unused"),
        private val listResult: RepositoryResult<DataExportPage> = RepositoryResult.Success(DataExportPage(emptyList(), 0, 1, 10, 1)),
        private val statusQueue: ArrayDeque<RepositoryResult<DataExportJob>> = ArrayDeque(),
        private val downloadError: RepositoryResult.Error? = null,
    ) : ExportRepository {
        var lastExportType: ExportCsvType? = null
        var lastFilter: CsvExportFilter? = null
        var lastDelimiter: CsvDelimiterOption? = null
        var statusCallCount: Int = 0

        override suspend fun exportCsv(
            type: ExportCsvType,
            filter: CsvExportFilter,
            delimiter: CsvDelimiterOption,
            output: OutputStream,
        ): RepositoryResult<Unit> {
            lastExportType = type
            lastFilter = filter
            lastDelimiter = delimiter
            if (csvError != null) {
                output.close()
                return csvError
            }
            output.use { it.write("ok".toByteArray(Charsets.UTF_8)) }
            return RepositoryResult.Success(Unit)
        }

        override suspend fun requestDataExport(): RepositoryResult<DataExportJob> = requestResult

        override suspend fun listDataExports(page: Int, limit: Int): RepositoryResult<DataExportPage> = listResult

        override suspend fun getDataExportStatus(id: String): RepositoryResult<DataExportJob> {
            statusCallCount++
            return if (statusQueue.isNotEmpty()) statusQueue.removeFirst() else RepositoryResult.Error("EMPTY", "no status")
        }

        override suspend fun downloadDataExport(id: String, output: OutputStream): RepositoryResult<Unit> {
            if (downloadError != null) {
                output.close()
                return downloadError
            }
            output.use { it.write(byteArrayOf(0x50, 0x4B, 0x03, 0x04)) }
            return RepositoryResult.Success(Unit)
        }
    }
}
