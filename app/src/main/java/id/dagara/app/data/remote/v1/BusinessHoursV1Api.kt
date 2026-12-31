package id.dagara.app.data.remote.v1

import id.dagara.app.data.remote.ApiEnvelope
import kotlinx.serialization.Serializable
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PUT
import retrofit2.http.Path

@Serializable
data class BusinessDayDto(
    val day: String,
    val closed: Boolean,
    val openTime: String? = null,
    val closeTime: String? = null,
)

@Serializable
data class ShiftPermitDto(
    val id: String,
    val duration: String,
    val grantedAt: String,
    val expiresAt: String,
    val grantedByName: String = "",
)

@Serializable
data class BusinessHoursDto(
    val outletId: String,
    val enabled: Boolean,
    val timezone: String,
    val days: List<BusinessDayDto> = emptyList(),
    val updatedAt: String? = null,
    val activePermit: ShiftPermitDto? = null,
)

@Serializable
data class UpdateBusinessHoursRequestDto(
    val enabled: Boolean,
    val days: List<BusinessDayDto>,
)

@Serializable
data class GrantShiftPermitRequestDto(
    val duration: String,
)

interface BusinessHoursV1Api {
    @GET("/api/v1/outlets/{id}/business-hours")
    suspend fun getBusinessHours(@Path("id") outletId: String): Response<ApiEnvelope<BusinessHoursDto>>

    @PUT("/api/v1/outlets/{id}/business-hours")
    suspend fun updateBusinessHours(
        @Path("id") outletId: String,
        @Body request: UpdateBusinessHoursRequestDto,
    ): Response<ApiEnvelope<BusinessHoursDto>>

    @PUT("/api/v1/outlets/{id}/shift-permit")
    suspend fun grantShiftPermit(
        @Path("id") outletId: String,
        @Body request: GrantShiftPermitRequestDto,
    ): Response<ApiEnvelope<BusinessHoursDto>>

    @DELETE("/api/v1/outlets/{id}/shift-permit")
    suspend fun revokeShiftPermit(@Path("id") outletId: String): Response<ApiEnvelope<BusinessHoursDto>>
}
