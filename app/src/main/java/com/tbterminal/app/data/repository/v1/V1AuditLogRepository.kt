package com.tbterminal.app.data.repository.v1

import com.tbterminal.app.data.model.AuditLogItem
import com.tbterminal.app.data.model.AuditLogPage
import com.tbterminal.app.data.remote.safeApiCall
import com.tbterminal.app.data.remote.v1.AuditLogV1Dto
import com.tbterminal.app.data.remote.v1.AuditV1Api
import com.tbterminal.app.data.remote.v1.SecurityEventV1Dto
import com.tbterminal.app.data.repository.RepositoryResult
import com.tbterminal.app.data.repository.toRepositoryResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive

data class SecurityEventPage(
    val data: List<SecurityEventV1Dto>,
    val total: Long,
    val page: Int,
    val limit: Int,
    val totalPages: Int,
)

interface AuditLogRepository {
    suspend fun getAuditLogs(
        page: Int = 1,
        limit: Int = 20,
        action: String? = null,
        entityType: String? = null,
        userId: String? = null,
        startDate: String? = null,
        endDate: String? = null,
    ): RepositoryResult<AuditLogPage>

    suspend fun getSecurityEvents(
        page: Int = 1,
        limit: Int = 20,
        event: String? = null,
        userId: String? = null,
        startDate: String? = null,
        endDate: String? = null,
    ): RepositoryResult<SecurityEventPage>
}

class V1AuditLogRepository(
    private val auditApiProvider: () -> AuditV1Api,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : AuditLogRepository {

    private val auditApi: AuditV1Api
        get() = auditApiProvider()

    override suspend fun getAuditLogs(
        page: Int,
        limit: Int,
        action: String?,
        entityType: String?,
        userId: String?,
        startDate: String?,
        endDate: String?,
    ): RepositoryResult<AuditLogPage> = withContext(ioDispatcher) {
        val safePage = page.coerceAtLeast(1)
        val safeLimit = limit.coerceIn(1, 100)
        safeApiCall {
            auditApi.getAuditLogs(
                page = safePage,
                limit = safeLimit,
                action = action?.trim()?.takeIf { it.isNotEmpty() },
                entityType = entityType?.trim()?.takeIf { it.isNotEmpty() },
                userId = userId?.trim()?.takeIf { it.isNotEmpty() },
                startDate = startDate?.trim()?.takeIf { it.isNotEmpty() },
                endDate = endDate?.trim()?.takeIf { it.isNotEmpty() },
            )
        }.toRepositoryResult { envelope ->
            val items = envelope.data ?: return@toRepositoryResult RepositoryResult.Error(
                code = "AUDIT_LOG_FAILED",
                message = "Log audit gagal dimuat.",
            )
            val meta = envelope.paginationMeta()
            val mapped = items.map { it.toAuditLogItem() }
            val resolvedLimit = meta?.limit?.takeIf { it > 0 } ?: safeLimit
            val resolvedTotal = meta?.total ?: mapped.size.toLong()
            val resolvedPages = meta?.totalPages?.takeIf { it > 0 }
                ?: if (resolvedTotal == 0L) 1 else ((resolvedTotal + resolvedLimit - 1) / resolvedLimit).toInt()
            RepositoryResult.Success(
                AuditLogPage(
                    data = mapped,
                    total = resolvedTotal,
                    page = meta?.page?.takeIf { it > 0 } ?: safePage,
                    limit = resolvedLimit,
                    totalPages = resolvedPages,
                )
            )
        }
    }

    override suspend fun getSecurityEvents(
        page: Int,
        limit: Int,
        event: String?,
        userId: String?,
        startDate: String?,
        endDate: String?,
    ): RepositoryResult<SecurityEventPage> = withContext(ioDispatcher) {
        val safePage = page.coerceAtLeast(1)
        val safeLimit = limit.coerceIn(1, 100)
        safeApiCall {
            auditApi.getSecurityEvents(
                page = safePage,
                limit = safeLimit,
                event = event?.trim()?.takeIf { it.isNotEmpty() },
                userId = userId?.trim()?.takeIf { it.isNotEmpty() },
                startDate = startDate?.trim()?.takeIf { it.isNotEmpty() },
                endDate = endDate?.trim()?.takeIf { it.isNotEmpty() },
            )
        }.toRepositoryResult { envelope ->
            val items = envelope.data ?: return@toRepositoryResult RepositoryResult.Error(
                code = "SECURITY_EVENTS_FAILED",
                message = "Log keamanan gagal dimuat.",
            )
            val meta = envelope.paginationMeta()
            val mapped = items.map { item ->
                item.copy(
                    actorName = item.actorName ?: item.userName,
                    ipAddress = item.ipAddress ?: item.ip,
                )
            }
            val resolvedLimit = meta?.limit?.takeIf { it > 0 } ?: safeLimit
            val resolvedTotal = meta?.total ?: mapped.size.toLong()
            val resolvedPages = meta?.totalPages?.takeIf { it > 0 }
                ?: if (resolvedTotal == 0L) 1 else ((resolvedTotal + resolvedLimit - 1) / resolvedLimit).toInt()
            RepositoryResult.Success(
                SecurityEventPage(
                    data = mapped,
                    total = resolvedTotal,
                    page = meta?.page?.takeIf { it > 0 } ?: safePage,
                    limit = resolvedLimit,
                    totalPages = resolvedPages,
                )
            )
        }
    }

    private fun AuditLogV1Dto.toAuditLogItem(): AuditLogItem {
        val resolvedSchema = schemaName?.takeIf { it.isNotBlank() } ?: "v1"
        val resolvedTable = tableName?.takeIf { it.isNotBlank() }
            ?: entityType.trim().lowercase().ifBlank { "activity" }
        val resolvedAction = action.trim().uppercase().ifBlank { "UPDATE" }
        val resolvedLabel = activityLabel?.takeIf { it.isNotBlank() }
            ?: summary?.takeIf { it.isNotBlank() }
            ?: description?.takeIf { it.isNotBlank() }
            ?: "${entityType.ifBlank { "Aktivitas" }} ($resolvedAction)"
        return AuditLogItem(
            id = id,
            actorUserId = actorUserId ?: userId,
            actorName = actorName,
            actorRole = actorRole ?: actorType,
            action = resolvedAction,
            schemaName = resolvedSchema,
            tableName = resolvedTable,
            recordId = entityId ?: recordId,
            ipAddress = ip ?: ipAddress,
            oldData = (before ?: oldData)?.toJsonStringOrNull(),
            newData = (after ?: newData)?.toJsonStringOrNull(),
            activityLabel = resolvedLabel,
            createdAt = createdAt,
        )
    }

    private fun JsonElement.toJsonStringOrNull(): String? {
        return when (this) {
            is JsonPrimitive -> if (isString) content else toString()
            else -> toString()
        }
    }
}
