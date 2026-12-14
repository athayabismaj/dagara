package com.tbterminal.app.data.repository.v1

import com.tbterminal.app.data.model.ReassignTerminalRequestDto
import com.tbterminal.app.data.remote.ApiEnvelope
import com.tbterminal.app.data.remote.dto.TerminalV1Dto
import com.tbterminal.app.data.remote.v1.CreateTerminalRequestDto
import com.tbterminal.app.data.remote.v1.ReassignTerminalV1Dto
import com.tbterminal.app.data.remote.v1.TerminalV1Api
import com.tbterminal.app.data.remote.v1.UpdateTerminalV1RequestDto
import com.tbterminal.app.data.repository.RepositoryResult
import kotlinx.coroutines.test.runTest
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

    private class FakeTerminalV1Api(
        terminals: List<TerminalV1Dto> = emptyList(),
    ) : TerminalV1Api {
        private val store = terminals.toMutableList()
        var lastCreateRequest: CreateTerminalRequestDto? = null
        var lastUpdatedCode: String? = null
        var lastUpdateRequest: UpdateTerminalV1RequestDto? = null
        var lastReassignRequest: ReassignTerminalRequestDto? = null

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
    }
}
