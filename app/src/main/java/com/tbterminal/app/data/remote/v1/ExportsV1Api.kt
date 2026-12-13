package com.tbterminal.app.data.remote.v1

import com.tbterminal.app.data.remote.ApiEnvelope
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Streaming

interface ExportsV1Api {
    @Streaming
    @GET("/api/v1/exports/{type}.csv")
    suspend fun exportCsv(
        @Path("type") type: String,
        @Query("startDate") startDate: String? = null,
        @Query("endDate") endDate: String? = null,
        @Query("delimiter") delimiter: String = "semicolon",
        @Query("outletId") outletId: String? = null,
        @Query("cashierId") cashierId: String? = null,
        @Query("customerId") customerId: String? = null,
        @Query("supplierId") supplierId: String? = null,
        @Query("productId") productId: String? = null,
        @Query("categoryId") categoryId: String? = null,
        @Query("paymentMethod") paymentMethod: String? = null,
        @Query("status") status: String? = null,
        @Query("search") search: String? = null,
    ): Response<ResponseBody>

    @POST("/api/v1/data-exports")
    suspend fun requestDataExport(): Response<ApiEnvelope<DataExportV1Dto>>

    @GET("/api/v1/data-exports")
    suspend fun listDataExports(
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 20,
    ): Response<ApiEnvelope<List<DataExportV1Dto>>>

    @GET("/api/v1/data-exports/{id}")
    suspend fun getDataExportStatus(
        @Path("id") id: String,
    ): Response<ApiEnvelope<DataExportV1Dto>>

    @Streaming
    @GET("/api/v1/data-exports/{id}/download")
    suspend fun downloadDataExport(
        @Path("id") id: String,
    ): Response<ResponseBody>
}
