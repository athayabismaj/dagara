package id.dagara.app.data.remote.v1

import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.dto.AppConfigDataDto
import retrofit2.Response
import retrofit2.http.GET

interface AppConfigApi {
    @GET("/api/v1/app-config")
    suspend fun getAppConfig(): Response<ApiEnvelope<AppConfigDataDto>>
}
