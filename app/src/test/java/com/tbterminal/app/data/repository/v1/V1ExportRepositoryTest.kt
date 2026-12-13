package com.tbterminal.app.data.repository.v1

import com.tbterminal.app.data.model.CsvDelimiterOption
import com.tbterminal.app.data.model.DataExportStatus
import com.tbterminal.app.data.model.ExportCsvType
import com.tbterminal.app.data.remote.ApiErrorCodes
import com.tbterminal.app.data.remote.v1.ExportsV1Api
import com.tbterminal.app.data.repository.RepositoryResult
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

class V1ExportRepositoryTest {
    private lateinit var server: MockWebServer
    private lateinit var repository: V1ExportRepository

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val json = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }
        val api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(ExportsV1Api::class.java)
        repository = V1ExportRepository(exportsApiProvider = { api })
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun exportCsv_sendsDelimiterAndStreamsUtf8BomAndContentVerbatim() = runBlocking {
        val csvPayload = "\uFEFFreceipt_number;total\r\nTRX-13122026-01-001;150000\r\n".toByteArray(Charsets.UTF_8)
        server.enqueue(MockResponse().setResponseCode(200).setBody(Buffer().write(csvPayload)))
        server.enqueue(MockResponse().setResponseCode(200).setBody("sku,name\r\nSMN-50,Semen\r\n"))

        val outSemicolon = ByteArrayOutputStream()
        val resSemicolon = repository.exportCsv(
            type = ExportCsvType.TRANSACTIONS,
            filter = CsvExportFilter(startDate = "2026-12-01", endDate = "2026-12-13", status = "PAID"),
            delimiter = CsvDelimiterOption.SEMICOLON,
            output = outSemicolon,
        )
        assertTrue(resSemicolon is RepositoryResult.Success)
        assertArrayEquals(csvPayload, outSemicolon.toByteArray())
        val req1 = server.takeRequest().path!!
        assertTrue(req1.startsWith("/api/v1/exports/transactions.csv?"))
        assertTrue(req1.contains("delimiter=semicolon"))
        assertTrue(req1.contains("startDate=2026-12-01"))
        assertTrue(req1.contains("status=PAID"))

        val outComma = ByteArrayOutputStream()
        val resComma = repository.exportCsv(
            type = ExportCsvType.PRODUCTS,
            filter = CsvExportFilter(startDate = "2026-12-01", endDate = "2026-12-13", search = "semen"),
            delimiter = CsvDelimiterOption.COMMA,
            output = outComma,
        )
        assertTrue(resComma is RepositoryResult.Success)
        val req2 = server.takeRequest().path!!
        assertTrue(req2.startsWith("/api/v1/exports/products.csv?"))
        assertTrue(req2.contains("delimiter=comma"))
        assertFalse(req2.contains("startDate="))
    }

    @Test
    fun exportCsv_rejectsRangeOver366DaysBeforeHttpCall() = runBlocking {
        val err = repository.exportCsv(
            type = ExportCsvType.TRANSACTIONS,
            filter = CsvExportFilter(startDate = "2025-12-01", endDate = "2026-12-13"),
            delimiter = CsvDelimiterOption.SEMICOLON,
            output = ByteArrayOutputStream(),
        ) as RepositoryResult.Error

        assertEquals(ApiErrorCodes.REPORT_DATE_RANGE_EXCEEDED, err.code)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun dataExportLifecycle_requestListStatusDownload_andErrorCodes() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(202).setBody(
                """{"data":{"id":"exp-1","format":"ZIP_CSV","status":"PENDING","createdAt":"2026-12-13T10:00:00Z","updatedAt":"2026-12-13T10:00:00Z"}}""",
            ),
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"data":[{"id":"exp-1","format":"ZIP_CSV","status":"READY","sizeBytes":2048,"createdAt":"2026-12-13T10:00:00Z"}],"meta":{"page":1,"limit":20,"total":1,"totalPages":1}}""",
            ),
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"data":{"id":"exp-1","format":"ZIP_CSV","status":"READY","sizeBytes":2048,"downloadUrl":"/api/v1/data-exports/exp-1/download","createdAt":"2026-12-13T10:00:00Z"}}""",
            ),
        )
        val zipBytes = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00)
        server.enqueue(MockResponse().setResponseCode(200).setBody(Buffer().write(zipBytes)))

        val created = (repository.requestDataExport() as RepositoryResult.Success).data
        assertEquals(DataExportStatus.PENDING, created.status)
        assertEquals("POST", server.takeRequest().method)

        val listed = (repository.listDataExports() as RepositoryResult.Success).data
        assertEquals(1, listed.items.size)
        assertEquals(DataExportStatus.READY, listed.items.single().status)
        server.takeRequest()

        val status = (repository.getDataExportStatus("exp-1") as RepositoryResult.Success).data
        assertEquals(2048L, status.sizeBytes)
        server.takeRequest()

        val zipOut = ByteArrayOutputStream()
        assertTrue(repository.downloadDataExport("exp-1", zipOut) is RepositoryResult.Success)
        assertArrayEquals(zipBytes, zipOut.toByteArray())
        assertEquals("/api/v1/data-exports/exp-1/download", server.takeRequest().path)

        server.enqueue(MockResponse().setResponseCode(409).setBody("""{"error":{"code":"EXPORT_IN_PROGRESS","message":"wait"}}"""))
        assertEquals(ApiErrorCodes.EXPORT_IN_PROGRESS, (repository.requestDataExport() as RepositoryResult.Error).code)

        server.enqueue(MockResponse().setResponseCode(409).setBody("""{"error":{"code":"DATA_EXPORT_NOT_READY","message":"wait"}}"""))
        assertEquals(ApiErrorCodes.DATA_EXPORT_NOT_READY, (repository.downloadDataExport("exp-1", ByteArrayOutputStream()) as RepositoryResult.Error).code)

        server.enqueue(MockResponse().setResponseCode(410).setBody("""{"error":{"code":"DATA_EXPORT_EXPIRED","message":"expired"}}"""))
        assertEquals(ApiErrorCodes.DATA_EXPORT_EXPIRED, (repository.downloadDataExport("exp-1", ByteArrayOutputStream()) as RepositoryResult.Error).code)

        server.enqueue(MockResponse().setResponseCode(503).setBody("""{"error":{"code":"FEATURE_DISABLED","message":"disabled"}}"""))
        assertEquals(ApiErrorCodes.FEATURE_DISABLED, (repository.requestDataExport() as RepositoryResult.Error).code)
    }
}
