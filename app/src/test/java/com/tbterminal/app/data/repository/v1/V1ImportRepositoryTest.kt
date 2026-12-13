package com.tbterminal.app.data.repository.v1

import com.tbterminal.app.data.csv.CSV_MAX_CHARACTERS
import com.tbterminal.app.data.remote.ApiErrorCodes
import com.tbterminal.app.data.remote.v1.ImportV1Api
import com.tbterminal.app.data.repository.RepositoryResult
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

class V1ImportRepositoryTest {
    private lateinit var server: MockWebServer
    private lateinit var repository: V1ImportRepository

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
            .create(ImportV1Api::class.java)
        repository = V1ImportRepository { api }
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun downloadTemplateHitsExpectedEndpointForAllFiveTypes() = runBlocking {
        CsvImportType.entries.forEach { type ->
            server.enqueue(MockResponse().setResponseCode(200).setBody("col1,col2\na,b\n"))
            val res = repository.downloadTemplate(type) as RepositoryResult.Success
            val req = server.takeRequest()
            assertEquals("/api/v1/imports/templates/${type.templateSlug}.csv", req.path)
            assertTrue(res.data.isNotEmpty())
        }
    }

    @Test
    fun previewProductsUsesInventoryImportEndpointAndParsesRowErrors() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "data": {
                    "totalRows": 2,
                    "validRows": 1,
                    "invalidRows": 1,
                    "allValid": false,
                    "openingCount": 1,
                    "errors": [
                      {"row": 2, "sku": "PRD-2", "message": "Harga jual harus >= HPP"}
                    ]
                  }
                }
                """.trimIndent()
            )
        )
        val preview = (repository.previewCsv(CsvImportType.PRODUCTS, "a,b\n1,2", "out-1") as RepositoryResult.Success).data
        val req = server.takeRequest()
        assertEquals("/api/v1/inventory/imports/products/preview", req.path)
        assertTrue(req.body.readUtf8().contains("out-1"))
        assertFalse(preview.allValid)
        assertEquals(1, preview.errors.size)
        assertEquals(2, preview.errors.single().row)
    }

    @Test
    fun onboardingPreviewAndCommitHitCorrectPaths() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"data":{"totalRows":1,"validRows":1,"invalidRows":0,"allValid":true,"errors":[]}}"""
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"data":{"imported":1}}"""
            )
        )
        val preview = (repository.previewCsv(CsvImportType.PAYABLES_OPENING, "h\nv") as RepositoryResult.Success).data
        assertTrue(preview.allValid)
        val commit = (repository.commitCsv(CsvImportType.PAYABLES_OPENING, "h\nv") as RepositoryResult.Success).data
        assertEquals(1, commit.importedCount)

        assertEquals("/api/v1/imports/payables-opening/preview", server.takeRequest().path)
        assertEquals("/api/v1/imports/payables-opening/commit", server.takeRequest().path)
    }

    @Test
    fun rejectsOversizedCsvBeforeSendingAndHandlesServer413() = runBlocking {
        val huge = "a".repeat(CSV_MAX_CHARACTERS + 1)
        val localErr = repository.previewCsv(CsvImportType.CUSTOMERS, huge) as RepositoryResult.Error
        assertEquals(ApiErrorCodes.PAYLOAD_TOO_LARGE, localErr.code)
        assertEquals(0, server.requestCount)

        server.enqueue(
            MockResponse().setResponseCode(413).setBody(
                """{"error":{"code":"PAYLOAD_TOO_LARGE","message":"too large"}}"""
            )
        )
        val serverErr = repository.commitCsv(CsvImportType.CUSTOMERS, "name\nBudi") as RepositoryResult.Error
        assertEquals(ApiErrorCodes.PAYLOAD_TOO_LARGE, serverErr.code)
    }
}
