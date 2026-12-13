package com.tbterminal.app.data.remote.v1

import com.tbterminal.app.data.remote.ApiEnvelope
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Streaming

interface ImportV1Api {
    @Streaming
    @GET("/api/v1/imports/templates/{type}.csv")
    suspend fun downloadTemplate(@Path("type") type: String): Response<ResponseBody>

    @POST("/api/v1/inventory/imports/products/preview")
    suspend fun previewProductsCsv(
        @Body request: ProductCsvImportV1Request,
    ): Response<ApiEnvelope<ProductCsvPreviewV1Dto>>

    @POST("/api/v1/inventory/imports/products/commit")
    suspend fun commitProductsCsv(
        @Body request: ProductCsvImportV1Request,
    ): Response<ApiEnvelope<ProductCsvCommitV1Dto>>

    @POST("/api/v1/imports/{type}/preview")
    suspend fun previewOnboardingCsv(
        @Path("type") type: String,
        @Body request: OnboardingCsvImportV1Request,
    ): Response<ApiEnvelope<OnboardingCsvPreviewV1Dto>>

    @POST("/api/v1/imports/{type}/commit")
    suspend fun commitOnboardingCsv(
        @Path("type") type: String,
        @Body request: OnboardingCsvImportV1Request,
    ): Response<ApiEnvelope<OnboardingCsvCommitV1Dto>>
}
