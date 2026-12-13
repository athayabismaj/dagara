package com.tbterminal.app.data.remote.v1

import com.tbterminal.app.data.remote.ApiEnvelope
import com.tbterminal.app.data.remote.dto.SettingsDataDto
import com.tbterminal.app.data.remote.dto.TerminalV1Dto
import com.tbterminal.app.data.remote.dto.UpdateSettingsV1RequestDto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PUT
import retrofit2.http.Query

interface SettingsV1Api {
    @GET("/api/v1/settings")
    suspend fun getSettings(): Response<ApiEnvelope<SettingsDataDto>>

    @PUT("/api/v1/settings")
    suspend fun updateSettings(
        @Body request: UpdateSettingsV1RequestDto,
    ): Response<ApiEnvelope<SettingsDataDto>>

    @GET("/api/v1/terminals/me")
    suspend fun getMyTerminal(
        @Query("deviceId") deviceId: String? = null,
    ): Response<ApiEnvelope<TerminalV1Dto?>>
}
