package com.tbterminal.app.data.repository.v1

import com.tbterminal.app.data.model.ReassignTerminalRequestDto
import com.tbterminal.app.data.remote.ApiEnvelope
import com.tbterminal.app.data.remote.dto.TerminalV1Dto
import com.tbterminal.app.data.remote.v1.CreateTerminalRequestDto
import com.tbterminal.app.data.remote.v1.ReassignTerminalV1Dto
import com.tbterminal.app.data.remote.v1.TerminalDeviceHistoryV1Dto
import com.tbterminal.app.data.remote.v1.TerminalV1Api
import com.tbterminal.app.data.remote.v1.UpdateTerminalV1RequestDto
import com.tbterminal.app.data.repository.RepositoryResult
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class V1TerminalRepositoryTest {

    @Test
    fun getTerminals_mapsSortedListWithOutletAndMetadata() = runTest {
        val api = FakeTerminalV1Api(
            terminals = listOf(
                TerminalV1Dto(
                    id = "t-02",
                    outletId = "out-1",
                    terminalCode = "02",
                    deviceId = "dev-2",
                    label = "Kasir Belakang",
                    isActive = false,
                    lastSeenAt = "2026-12-10T10:00:00Z",
                    appVersion = "1.2.0",
                ),
                TerminalV1Dto(
                    id = "t-01",
                    outletId = "out-1",
                    terminalCode = "01",
                    deviceId = "dev-1",
                    label = "Kasir Depan",
                    isActive = true,
                ),
            )
        )
        val repo = V1TerminalRepository({ api }, { "dev-1" })

        val list = (repo.getTerminals() as RepositoryResult.Success).data

        assertEquals(listOf("01", "02"), list.map { it.terminalCode })
        assertEquals("out-1", list[1].outletId)
        assertEquals("2026-12-10T10:00:00Z", list[1].lastSeenAt)
        assertEquals("1.2.0", list[1].appVersion)
        assertFalse(list[1].isActive)
    }

    @Test
    fun updateTerminal_updatesLabelAndActiveStatus() = runTest {
        val api = FakeTerminalV1Api(
            terminals = listOf(
                TerminalV1Dto(
                    id = "t-01",
                    outletId = "out-1",
                    terminalCode = "01",
                    deviceId = "dev-1",
                    label = "Kasir Lama",
                    isActive = true,
                )
            )
        )
        val repo = V1TerminalRepository({ api }, { "dev-1" })

        val updated = (repo.updateTerminal(
            terminalCode = "01",
            label = "Kasir Utama",
            isActive = false,
        ) as RepositoryResult.Success).data

        assertEquals("01", api.lastUpdatedCode)
        assertEquals("Kasir Utama", api.lastUpdateRequest?.label)
        assertEquals(false, api.lastUpdateRequest?.isActive)
        assertEquals("Kasir Utama", updated.label)
        assertFalse(updated.isActive)
    }

    @Test
    fun registerAndReassignTerminal_sendCurrentDeviceId() = runTest {
        val api = FakeTerminalV1Api()
        val repo = V1TerminalRepository({ api }, { "android-device-99" })

        val created = (repo.registerTerminal("03", "Meja 3") as RepositoryResult.Success).data
        assertEquals("android-device-99", api.lastCreateRequest?.deviceId)
        assertEquals("03", created.terminalCode)

        val reassigned = (repo.reassignTerminal("03", label = "HP Baru") as RepositoryResult.Success).data
        assertEquals("android-device-99", api.lastReassignRequest?.deviceId)
        assertEquals("03", reassigned.terminal.terminalCode)
        assertTrue(reassigned.warning.isNotBlank())
    }

    @Test
    fun getDeviceHistory_mapsPaginationAndClampsLimitTo100() = runTest {
        val api = FakeTerminalV1Api(
            history = listOf(
                TerminalDeviceHistoryV1Dto(
                    id = "hist-2",
                    terminalId = "t-01",
                    terminalCode = "01",
                    deviceId = "android-new",
                    validFrom = "2026-12-10T08:00:00Z",
                    validTo = null,
                    changedBy = "u-1",
                    changedByName = "Owner Toko",
                    createdAt = "2026-12-10T08:00:00Z",
                ),
                TerminalDeviceHistoryV1Dto(
                    id = "hist-1",
                    terminalId = "t-01",
                    terminalCode = "01",
                    deviceId = "android-old",
                    validFrom = "2026-12-01T08:00:00Z",
                    validTo = "2026-12-10T08:00:00Z",
                    changedBy = null,
                    changedByName = null,
                    createdAt = "2026-12-01T08:00:00Z",
                ),
            ),
            historyTotal = 3L,
            historyTotalPages = 2,
        )
        val repo = V1TerminalRepository({ api }, { "dev-1" })

        val page1 = (repo.getDeviceHistory(" 01 ", page = 0, limit = 500) as RepositoryResult.Success).data

        assertEquals("01", api.lastHistoryCode)
        assertEquals(1, api.lastHistoryPage)
        assertEquals(100, api.lastHistoryLimit)
        assertEquals(2, page1.items.size)
        assertEquals("android-new", page1.items[0].deviceId)
        assertEquals("Owner Toko", page1.items[0].changedByName)
        assertTrue(page1.hasMore)
        assertEquals(3L, page1.total)
    }

    private class FakeTerminalV1Api(
        terminals: List<TerminalV1Dto> = emptyList(),
        private val history: List<TerminalDeviceHistoryV1Dto> = emptyList(),
        private val historyTotal: Long = history.size.toLong(),
        private val historyTotalPages: Int = 1,
    ) : TerminalV1Api {
        private val store = terminals.toMutableList()
        var lastCreateRequest: CreateTerminalRequestDto? = null
        var lastUpdatedCode: String? = null
        var lastUpdateRequest: UpdateTerminalV1RequestDto? = null
        var lastReassignRequest: ReassignTerminalRequestDto? = null
        var lastHistoryCode: String? = null
        var lastHistoryPage: Int? = null
        var lastHistoryLimit: Int? = null

        override suspend fun getMyTerminal(
            deviceId: String,
            deviceIdQuery: String?,
        ): Response<ApiEnvelope<TerminalV1Dto?>> =
            Response.success(ApiEnvelope(data = store.firstOrNull { it.deviceId == deviceId }))

        override suspend fun registerTerminal(request: CreateTerminalRequestDto): Response<ApiEnvelope<TerminalV1Dto>> {
            lastCreateRequest = request
            val created = TerminalV1Dto(
                id = "t-${request.terminalCode}",
                outletId = request.outletId ?: "out-1",
                terminalCode = request.terminalCode,
                deviceId = request.deviceId,
                label = request.label.orEmpty(),
                isActive = true,
            )
            store.add(created)
            return Response.success(ApiEnvelope(data = created))
        }

        override suspend fun listTerminals(): Response<ApiEnvelope<List<TerminalV1Dto>>> =
            Response.success(ApiEnvelope(data = store.toList()))

        override suspend fun updateTerminal(
            code: String,
            request: UpdateTerminalV1RequestDto,
        ): Response<ApiEnvelope<TerminalV1Dto>> {
            lastUpdatedCode = code
            lastUpdateRequest = request
            val idx = store.indexOfFirst { it.terminalCode == code }
            val current = store[idx]
            val next = current.copy(
                label = request.label ?: current.label,
                isActive = request.isActive ?: current.isActive,
            )
            store[idx] = next
            return Response.success(ApiEnvelope(data = next))
        }

        override suspend fun reassignTerminal(
            code: String,
            request: ReassignTerminalRequestDto,
        ): Response<ApiEnvelope<ReassignTerminalV1Dto>> {
            lastReassignRequest = request
            val idx = store.indexOfFirst { it.terminalCode == code }
            val current = store[idx]
            val next = current.copy(
                deviceId = request.deviceId,
                label = request.label ?: current.label,
            )
            store[idx] = next
            return Response.success(
                ApiEnvelope(
                    data = ReassignTerminalV1Dto(
                        terminal = next,
                        previousDeviceId = current.deviceId,
                        warning = "Perangkat lama tidak lagi aktif",
                    )
                )
            )
        }

        override suspend fun getTerminalDeviceHistory(
            code: String,
            page: Int,
            limit: Int,
        ): Response<ApiEnvelope<List<TerminalDeviceHistoryV1Dto>>> {
            lastHistoryCode = code
            lastHistoryPage = page
            lastHistoryLimit = limit
            val meta = buildJsonObject {
                put("page", page)
                put("limit", limit)
                put("total", historyTotal)
                put("totalPages", historyTotalPages)
            }
            return Response.success(ApiEnvelope(data = history, meta = meta))
        }
    }
}
