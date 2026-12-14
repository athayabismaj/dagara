package com.tbterminal.app.ui.audit

import com.tbterminal.app.data.model.AuditLogItem
import com.tbterminal.app.data.remote.ApiEnvelope
import com.tbterminal.app.data.remote.v1.AuditLogV1Dto
import com.tbterminal.app.data.remote.v1.AuditV1Api
import com.tbterminal.app.data.remote.v1.SecurityEventV1Dto
import com.tbterminal.app.data.repository.v1.V1AuditLogRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import retrofit2.Response
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class AdminOperationalAuditViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val wibZone = ZoneId.of("Asia/Jakarta")

    private data class AuditQueryCall(
        val page: Int,
        val limit: Int,
        val action: String?,
        val entityType: String?,
        val userId: String?,
        val startDate: String?,
        val endDate: String?,
    )

    private class FakeAuditV1Api : AuditV1Api {
        val calls = mutableListOf<AuditQueryCall>()
        var handler: (AuditQueryCall) -> Response<ApiEnvelope<List<AuditLogV1Dto>>> = { call ->
            Response.success(
                ApiEnvelope(
                    data = emptyList(),
                    meta = buildJsonObject {
                        put("page", call.page)
                        put("limit", call.limit)
                        put("total", 0L)
                        put("totalPages", 1)
                    },
                )
            )
        }

        override suspend fun getAuditLogs(
            page: Int,
            limit: Int,
            action: String?,
            entityType: String?,
            userId: String?,
            startDate: String?,
            endDate: String?,
        ): Response<ApiEnvelope<List<AuditLogV1Dto>>> {
            val call = AuditQueryCall(page, limit, action, entityType, userId, startDate, endDate)
            calls += call
            return handler(call)
        }

        override suspend fun getSecurityEvents(
            page: Int,
            limit: Int,
            event: String?,
            userId: String?,
            startDate: String?,
            endDate: String?,
        ): Response<ApiEnvelope<List<SecurityEventV1Dto>>> = error("unused")
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `initial load filters operational logs and records totalLogs`() = runTest {
        val api = FakeAuditV1Api().apply {
            handler = { call ->
                Response.success(
                    ApiEnvelope(
                        data = listOf(
                            sampleDto("op-1", "inventory", "products", "INSERT"),
                            sampleDto("sec-1", "auth", "login_attempts", "INSERT"),
                        ),
                        meta = buildJsonObject {
                            put("page", call.page)
                            put("limit", call.limit)
                            put("total", 12L)
                            put("totalPages", 2)
                        },
                    )
                )
            }
        }
        val viewModel = AdminOperationalAuditViewModel(V1AuditLogRepository({ api }, testDispatcher))
        awaitIdle(viewModel)

        val state = viewModel.uiState.value
        val todayStr = LocalDate.now(wibZone).toString()
        assertEquals(listOf("op-1"), state.logs.map { it.id })
        assertEquals(12L, state.totalLogs)
        assertEquals(2, state.totalPages)
        assertEquals("Hari ini", state.selectedPreset)
        assertEquals(todayStr, api.calls.single().startDate)
        assertEquals(todayStr, api.calls.single().endDate)
    }

    @Test
    fun `loadNextPage appends logs and recovers after loadMoreError`() = runTest {
        var failPage2 = true
        val api = FakeAuditV1Api().apply {
            handler = { call ->
                if (call.page == 2 && failPage2) {
                    Response.error(
                        500,
                        "{\"error\":{\"code\":\"INTERNAL_ERROR\",\"message\":\"Server sedang mengalami gangguan.\"}}".toResponseBody("application/json".toMediaType())
                    )
                } else {
                    Response.success(
                        ApiEnvelope(
                            data = listOf(sampleDto("op-${call.page}", "inventory", "products", "INSERT")),
                            meta = buildJsonObject {
                                put("page", call.page)
                                put("limit", call.limit)
                                put("total", 2L)
                                put("totalPages", 2)
                            },
                        )
                    )
                }
            }
        }
        val viewModel = AdminOperationalAuditViewModel(V1AuditLogRepository({ api }, testDispatcher))
        awaitIdle(viewModel)

        viewModel.loadNextPage()
        awaitIdle(viewModel)
        assertEquals(listOf("op-1"), viewModel.uiState.value.logs.map { it.id })
        assertEquals(
            "Server sedang mengalami gangguan. Silakan coba beberapa saat lagi.",
            viewModel.uiState.value.loadMoreError
        )
        assertNull(viewModel.uiState.value.error)

        failPage2 = false
        viewModel.retryLoadMore(2)
        awaitIdle(viewModel)
        assertEquals(listOf("op-1", "op-2"), viewModel.uiState.value.logs.map { it.id })
        assertNull(viewModel.uiState.value.loadMoreError)
        assertEquals(2, viewModel.uiState.value.currentPage)
    }

    @Test
    fun `applyFilter updates preset action entityType userId and date range queries`() = runTest {
        val api = FakeAuditV1Api()
        val viewModel = AdminOperationalAuditViewModel(V1AuditLogRepository({ api }, testDispatcher))
        awaitIdle(viewModel)

        val today = LocalDate.now(wibZone)
        val weekStart = today.minusDays(6).toString()
        viewModel.applyFilter(
            action = "UPDATE",
            entityType = "TERMINAL",
            userId = "usr-9",
            startDate = weekStart,
            endDate = today.toString(),
            preset = "7 hari"
        )
        awaitIdle(viewModel)

        assertEquals("UPDATE", viewModel.uiState.value.selectedAction)
        assertEquals("TERMINAL", viewModel.uiState.value.selectedEntityType)
        assertEquals("usr-9", viewModel.uiState.value.selectedUserId)
        assertEquals("7 hari", viewModel.uiState.value.selectedPreset)
        assertEquals(weekStart, api.calls.last().startDate)
        assertEquals(today.toString(), api.calls.last().endDate)
        assertEquals("TERMINAL", api.calls.last().entityType)
        assertEquals("usr-9", api.calls.last().userId)
        assertEquals("UPDATE", api.calls.last().action)

        viewModel.applyFilter(
            action = null,
            entityType = null,
            userId = null,
            startDate = null,
            endDate = null,
            preset = "Semua"
        )
        awaitIdle(viewModel)

        assertNull(api.calls.last().startDate)
        assertNull(api.calls.last().endDate)
        assertNull(api.calls.last().action)
        assertNull(api.calls.last().entityType)
        assertNull(api.calls.last().userId)
        assertEquals("Semua periode", viewModel.uiState.value.dateRangeLabel())
    }

    @Test
    fun `setSearchQuery updates uiState without re-fetching`() = runTest {
        val api = FakeAuditV1Api()
        val viewModel = AdminOperationalAuditViewModel(V1AuditLogRepository({ api }, testDispatcher))
        awaitIdle(viewModel)
        val initialCallCount = api.calls.size

        viewModel.setSearchQuery("Semen")
        assertEquals("Semen", viewModel.uiState.value.searchQuery)
        assertEquals(initialCallCount, api.calls.size)
    }

    private fun kotlinx.coroutines.test.TestScope.awaitIdle(viewModel: AdminOperationalAuditViewModel) {
        repeat(100) {
            advanceUntilIdle()
            val s = viewModel.uiState.value
            if (!s.isLoading && !s.isLoadingMore) return
            Thread.sleep(10)
        }
        advanceUntilIdle()
    }

    private fun sampleDto(id: String, schema: String, table: String, action: String) = AuditLogV1Dto(
        id = id,
        actorUserId = "owner-1",
        actorName = "Pemilik Toko",
        actorRole = "OWNER",
        action = action,
        entityType = table.uppercase(),
        schemaName = schema,
        tableName = table,
        recordId = "rec-$id",
        newData = JsonPrimitive("{\"name\":\"Item $id\"}"),
        activityLabel = "Aktivitas $id",
        createdAt = LocalDate.now(wibZone).toString() + "T09:00:00+07:00"
    )
}
