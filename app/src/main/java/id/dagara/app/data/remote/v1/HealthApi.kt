package id.dagara.app.data.remote.v1

import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.dto.ReadinessDataDto
import retrofit2.Response
import retrofit2.http.GET

interface HealthApi {
    @GET("/api/v1/readiness")
    suspend fun getReadiness(): Response<ApiEnvelope<ReadinessDataDto>>
}
