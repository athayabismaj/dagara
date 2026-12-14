package com.tbterminal.app.data.remote.v1

import com.tbterminal.app.data.remote.ApiEnvelope
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Query

interface AuditV1Api {
    @GET("/api/v1/audit-logs")
    suspend fun getAuditLogs(
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 20,
        @Query("action") action: String? = null,
        @Query("entityType") entityType: String? = null,
        @Query("userId") userId: String? = null,
        @Query("startDate") startDate: String? = null,
        @Query("endDate") endDate: String? = null,
    ): Response<ApiEnvelope<List<AuditLogV1Dto>>>

    @GET("/api/v1/security-events")
    suspend fun getSecurityEvents(
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 20,
        @Query("event") event: String? = null,
        @Query("userId") userId: String? = null,
        @Query("startDate") startDate: String? = null,
        @Query("endDate") endDate: String? = null,
    ): Response<ApiEnvelope<List<SecurityEventV1Dto>>>
}
