package id.dagara.app.data.remote.v1

import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.dto.AuthTenantDto
import id.dagara.app.data.remote.dto.DocumentSettingsResponseDto
import id.dagara.app.data.remote.dto.SettingsDataDto
import id.dagara.app.data.remote.dto.TerminalV1Dto
import id.dagara.app.data.remote.dto.UpdateSettingsV1RequestDto
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PUT
import retrofit2.http.Query

@Serializable
data class UpdateTenantProfileV1RequestDto(
    val name: String,
)

interface SettingsV1Api {
    @GET("/api/v1/settings")
    suspend fun getSettings(): Response<ApiEnvelope<SettingsDataDto>>

    @PUT("/api/v1/settings")
    suspend fun updateSettings(
        @Body request: UpdateSettingsV1RequestDto,
    ): Response<ApiEnvelope<SettingsDataDto>>

    @GET("/api/v1/settings/documents")
    suspend fun getDocumentSettings(): Response<ApiEnvelope<DocumentSettingsResponseDto>>

    /**
     * Body berupa [JsonObject] eksplisit dari
     * `UpdateDocumentSettingsRequestDto.toExplicitJsonObject()` agar `"invoiceFooter": null`
     * tidak terhapus oleh `explicitNulls = false`.
     */
    @PUT("/api/v1/settings/documents")
    suspend fun updateDocumentSettings(
        @Body request: JsonObject,
    ): Response<ApiEnvelope<DocumentSettingsResponseDto>>

    @PUT("/api/v1/tenant/profile")
    suspend fun updateTenantProfile(
        @Body request: UpdateTenantProfileV1RequestDto,
    ): Response<ApiEnvelope<AuthTenantDto>>

    @GET("/api/v1/terminals/me")
    suspend fun getMyTerminal(
        @Query("deviceId") deviceId: String? = null,
    ): Response<ApiEnvelope<TerminalV1Dto?>>
}
