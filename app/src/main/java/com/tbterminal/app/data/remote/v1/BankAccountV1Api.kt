package com.tbterminal.app.data.remote.v1

import com.tbterminal.app.data.remote.ApiEnvelope
import kotlinx.serialization.Serializable
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

@Serializable
data class BankAccountV1Dto(
    val id: String,
    val outletId: String? = null,
    val bankName: String,
    val accountNumber: String,
    val accountHolder: String,
    val showOnReceipt: Boolean = true,
    val sortOrder: Int = 0,
    val isActive: Boolean = true,
    val createdAt: String = "",
    val updatedAt: String = "",
)

@Serializable
data class BankAccountUpsertV1RequestDto(
    val outletId: String? = null,
    val bankName: String,
    val accountNumber: String,
    val accountHolder: String,
    val showOnReceipt: Boolean? = null,
    val sortOrder: Int? = null,
    val isActive: Boolean? = null,
)

@Serializable
data class DeletedFlagV1Dto(
    val deleted: Boolean = true,
)

interface BankAccountV1Api {
    @GET("/api/v1/bank-accounts")
    suspend fun listBankAccounts(
        @Query("isActive") isActive: Boolean? = null,
    ): Response<ApiEnvelope<List<BankAccountV1Dto>>>

    @POST("/api/v1/bank-accounts")
    suspend fun createBankAccount(
        @Body request: BankAccountUpsertV1RequestDto,
    ): Response<ApiEnvelope<BankAccountV1Dto>>

    @PUT("/api/v1/bank-accounts/{id}")
    suspend fun updateBankAccount(
        @Path("id") id: String,
        @Body request: BankAccountUpsertV1RequestDto,
    ): Response<ApiEnvelope<BankAccountV1Dto>>

    @DELETE("/api/v1/bank-accounts/{id}")
    suspend fun deleteBankAccount(
        @Path("id") id: String,
    ): Response<ApiEnvelope<DeletedFlagV1Dto>>
}
