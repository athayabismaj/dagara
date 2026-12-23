package id.dagara.app.data.remote.v1

import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.dto.ReceiptBankAccountDto
import kotlinx.serialization.Serializable
import okhttp3.MultipartBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path

@Serializable
data class OutletV1Dto(
    val id: String,
    val code: String = "",
    val name: String,
    val address: String? = null,
    val phone: String? = null,
    val branchLabel: String? = null,
    val receiptHeader: String? = null,
    val receiptFooter: String? = null,
    val showLogoOnReceipt: Boolean = false,
    val receiptLogoUrl: String? = null,
    val qrisUrl: String? = null,
    val qrDetected: Boolean? = null,
    val warnings: List<String>? = null,
    val bankAccounts: List<ReceiptBankAccountDto> = emptyList(),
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
    /**
     * Dengan `NetworkModule.NETWORK_JSON` (`explicitNulls = false`):
     * - `null` = field tidak dikirim (nilai lama di server dipertahankan).
     * - `""` = field dikirim kosong (nilai di server dihapus).
     * - teks = nilai baru disimpan.
     */
    val branchLabel: String? = null,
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

    @Multipart
    @PUT("/api/v1/outlets/{id}/receipt-logo")
    suspend fun uploadReceiptLogo(
        @Path("id") id: String,
        @Part file: MultipartBody.Part,
    ): Response<ApiEnvelope<OutletV1Dto>>

    @GET("/api/v1/outlets/{id}/receipt-logo")
    suspend fun downloadReceiptLogo(
        @Path("id") id: String,
        @Header("If-None-Match") ifNoneMatch: String? = null,
    ): Response<ResponseBody>

    @DELETE("/api/v1/outlets/{id}/receipt-logo")
    suspend fun deleteReceiptLogo(@Path("id") id: String): Response<Unit>

    @Multipart
    @PUT("/api/v1/outlets/{id}/qris")
    suspend fun uploadQris(
        @Path("id") id: String,
        @Part file: MultipartBody.Part,
    ): Response<ApiEnvelope<OutletV1Dto>>

    @GET("/api/v1/outlets/{id}/qris")
    suspend fun downloadQris(
        @Path("id") id: String,
        @Header("If-None-Match") ifNoneMatch: String? = null,
    ): Response<ResponseBody>

    @DELETE("/api/v1/outlets/{id}/qris")
    suspend fun deleteQris(@Path("id") id: String): Response<Unit>
}
