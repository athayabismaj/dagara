package com.tbterminal.app.data.remote.v1

import com.tbterminal.app.data.remote.ApiEnvelope
import com.tbterminal.app.data.remote.dto.ReadinessDataDto
import retrofit2.Response
import retrofit2.http.GET

interface HealthApi {
    @GET("/api/v1/readiness")
    suspend fun getReadiness(): Response<ApiEnvelope<ReadinessDataDto>>
}
