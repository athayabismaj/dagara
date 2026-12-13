package com.tbterminal.app.data.repository.v1

import com.tbterminal.app.data.remote.ApiEnvelope
import com.tbterminal.app.data.remote.v1.AuditLogV1Dto
import com.tbterminal.app.data.remote.v1.AuditV1Api
import com.tbterminal.app.data.remote.v1.SecurityEventV1Dto
import com.tbterminal.app.data.repository.RepositoryResult
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class V1AuditLogRepositoryTest {

    @Test
    fun getAuditLogs_forwardsGoQueryParamsAndMapsPaginationAndFields() = runTest {
        val api = FakeAuditV1Api()
        val repo = V1AuditLogRepository({ api })

        val page = (repo.getAuditLogs(
            page = 2,
            limit = 25,
            action = "UPDATE",
            entityType = "TERMINAL",
            userId = "usr-1",
            startDate = "2026-12-01",
            endDate = "2026-12-13",
        ) as RepositoryResult.Success).data

        assertEquals(2, api.lastPage)
        assertEquals(25, api.lastLimit)
        assertEquals("UPDATE", api.lastAction)
        assertEquals("TERMINAL", api.lastEntityType)
        assertEquals("usr-1", api.lastUserId)
        assertEquals("2026-12-01", api.lastStartDate)
        assertEquals("2026-12-13", api.lastEndDate)

        assertEquals(30L, page.total)
        assertEquals(2, page.totalPages)
        val item = page.data.single()
        assertEquals("log-1", item.id)
        assertEquals("v1", item.schemaName)
        assertEquals("terminal", item.tableName)
        assertEquals("Ubah nama terminal 01", item.activityLabel)
        assertTrue(item.newData?.contains("Kasir Depan") == true)
    }

    @Test
    fun getSecurityEvents_forwardsGoQueryParamsAndReturnsPage() = runTest {
        val api = FakeAuditV1Api()
        val repo = V1AuditLogRepository({ api })

        val res = (repo.getSecurityEvents(
            page = 1,
            limit = 10,
            event = "LOGIN_FAILED",
            userId = "usr-1",
            startDate = "2026-12-10",
            endDate = "2026-12-13",
        ) as RepositoryResult.Success).data

        assertEquals("LOGIN_FAILED", api.lastEvent)
        assertEquals("usr-1", api.lastSecUserId)
        assertEquals("2026-12-10", api.lastSecStartDate)
        assertEquals("2026-12-13", api.lastSecEndDate)
        assertEquals(1, res.data.size)
        assertEquals("LOGIN_FAILED", res.data.single().event)
    }

    private class FakeAuditV1Api : AuditV1Api {
        var lastPage: Int? = null
        var lastLimit: Int? = null
        var lastAction: String? = null
        var lastEntityType: String? = null
        var lastUserId: String? = null
        var lastStartDate: String? = null
        var lastEndDate: String? = null

        var lastEvent: String? = null
        var lastSecUserId: String? = null
        var lastSecStartDate: String? = null
        var lastSecEndDate: String? = null

        override suspend fun getAuditLogs(
            page: Int,
            limit: Int,
            action: String?,
            entityType: String?,
            userId: String?,
            startDate: String?,
            endDate: String?,
        ): Response<ApiEnvelope<List<AuditLogV1Dto>>> {
            lastPage = page
            lastLimit = limit
            lastAction = action
            lastEntityType = entityType
            lastUserId = userId
            lastStartDate = startDate
            lastEndDate = endDate
            return Response.success(
                ApiEnvelope(
                    data = listOf(
                        AuditLogV1Dto(
                            id = "log-1",
                            actorUserId = "usr-1",
                            actorName = "Owner",
                            actorRole = "OWNER",
                            action = "UPDATE",
                            entityType = "TERMINAL",
                            entityId = "term-1",
                            summary = "Ubah nama terminal 01",
                            newData = buildJsonObject { put("label", "Kasir Depan") },
                            createdAt = "2026-12-12T10:00:00Z",
                        )
                    ),
                    meta = buildJsonObject {
                        put("page", page)
                        put("limit", limit)
                        put("total", 30L)
                        put("totalPages", 2)
                    },
                )
            )
        }

        override suspend fun getSecurityEvents(
            page: Int,
            limit: Int,
            event: String?,
            userId: String?,
            startDate: String?,
            endDate: String?,
        ): Response<ApiEnvelope<List<SecurityEventV1Dto>>> {
            lastEvent = event
            lastSecUserId = userId
            lastSecStartDate = startDate
            lastSecEndDate = endDate
            return Response.success(
                ApiEnvelope(
                    data = listOf(
                        SecurityEventV1Dto(
                            id = "sec-1",
                            userId = "usr-1",
                            event = "LOGIN_FAILED",
                            createdAt = "2026-12-12T09:00:00Z",
                        )
                    ),
                    meta = buildJsonObject {
                        put("page", 1)
                        put("limit", limit)
                        put("total", 1L)
                        put("totalPages", 1)
                    },
                )
            )
        }
    }
}
