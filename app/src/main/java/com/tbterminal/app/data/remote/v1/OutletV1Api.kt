package com.tbterminal.app.data.remote.v1

import com.tbterminal.app.data.remote.ApiEnvelope
import kotlinx.serialization.Serializable
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PUT
import retrofit2.http.Path

@Serializable
data class OutletV1Dto(
    val id: String,
    val code: String = "",
    val name: String,
    val address: String? = null,
    val phone: String? = null,
    val receiptHeader: String? = null,
    val receiptFooter: String? = null,
    val showLogoOnReceipt: Boolean = false,
    val receiptLogoUrl: String? = null,
    val qrisUrl: String? = null,
    val isActive: Boolean = true,
    val createdAt: String = "",
    val updatedAt: String = "",
)

@Serializable
data class UpdateOutletV1RequestDto(
    val name: String,
    val address: String? = null,
    val phone: String? = null,
    val receiptHeader: String? = null,
    val receiptFooter: String? = null,
    val showLogoOnReceipt: Boolean? = null,
    val isActive: Boolean? = null,
)

interface OutletV1Api {
    @GET("/api/v1/outlets")
    suspend fun listOutlets(): Response<ApiEnvelope<List<OutletV1Dto>>>

    @GET("/api/v1/outlets/{id}")
    suspend fun getOutlet(@Path("id") id: String): Response<ApiEnvelope<OutletV1Dto>>

    @PUT("/api/v1/outlets/{id}")
    suspend fun updateOutlet(
        @Path("id") id: String,
        @Body request: UpdateOutletV1RequestDto,
    ): Response<ApiEnvelope<OutletV1Dto>>
}
