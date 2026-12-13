package com.tbterminal.app.data.remote.v1

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class AuditLogV1Dto(
    val id: String,
    val userId: String? = null,
    val actorUserId: String? = null,
    val actorName: String? = null,
    val actorType: String? = null,
    val actorRole: String? = null,
    val action: String = "",
    val entityType: String = "",
    val entityId: String? = null,
    val recordId: String? = null,
    val schemaName: String? = null,
    val tableName: String? = null,
    val ip: String? = null,
    val ipAddress: String? = null,
    val before: JsonElement? = null,
    val after: JsonElement? = null,
    val oldData: JsonElement? = null,
    val newData: JsonElement? = null,
    val activityLabel: String? = null,
    val summary: String? = null,
    val description: String? = null,
    val createdAt: String = "",
)

@Serializable
data class SecurityEventV1Dto(
    val id: String,
    val userId: String? = null,
    val userName: String? = null,
    val actorName: String? = null,
    val actorRole: String? = null,
    val event: String = "",
    val ip: String? = null,
    val ipAddress: String? = null,
    val deviceId: String? = null,
    val userAgent: String? = null,
    val details: JsonElement? = null,
    val createdAt: String = "",
)
