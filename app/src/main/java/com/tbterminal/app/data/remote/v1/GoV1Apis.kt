package com.tbterminal.app.data.remote.v1

import com.tbterminal.app.data.remote.ApiEnvelope
import com.tbterminal.app.data.remote.BigDecimalStringSerializer
import java.math.BigDecimal
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * OpenAPI-aligned DTOs & Retrofit stubs for `/api/v1` modules: inventory, members,
 * sales, sync, customers, receivables, purchasing, and reports.
 *
 * Money values use whole Rupiah `Long`; quantities use decimal `String` / `BigDecimal`.
 * Inventory/sales/customers kasir memakai API bertipe di CashierV1Apis.kt (Fase 11b-1);
 * stub di bawah untuk modul owner yang disambung di fase berikutnya.
 */

@Serializable
data class ProductPriceTierV1Dto(
    val id: String? = null,
    @Serializable(with = BigDecimalStringSerializer::class) val minQty: BigDecimal,
    val unitPrice: Long,
)

@Serializable
data class ProductV1Dto(
    val id: String,
    val sku: String,
    val name: String,
    val isActive: Boolean = true,
    val priceRetail: Long = 0L,
    val priceContractor: Long = 0L,
    @Serializable(with = BigDecimalStringSerializer::class) val minStock: BigDecimal = BigDecimal.ZERO,
    @Serializable(with = BigDecimalStringSerializer::class) val secondaryUnitFactor: BigDecimal? = null,
    val priceTiers: List<ProductPriceTierV1Dto> = emptyList(),
    val updatedAt: String = "",
)

interface MembersV1Api {
    @GET("/api/v1/members")
    suspend fun listMembers(@Query("page") page: Int = 1, @Query("limit") limit: Int = 20): Response<ApiEnvelope<JsonElement>>

    @GET("/api/v1/outlets")
    suspend fun listOutlets(): Response<ApiEnvelope<JsonElement>>

    @GET("/api/v1/terminals")
    suspend fun listTerminals(): Response<ApiEnvelope<JsonElement>>

    @GET("/api/v1/bank-accounts")
    suspend fun listBankAccounts(): Response<ApiEnvelope<JsonElement>>
}

interface ReportsV1Api {
    @GET("/api/v1/reports/dashboard")
    suspend fun getDashboardReport(): Response<ApiEnvelope<JsonElement>>

    @GET("/api/v1/reports/sales")
    suspend fun getSalesReport(): Response<ApiEnvelope<JsonElement>>

    @GET("/api/v1/audit-logs")
    suspend fun listAuditLogs(@Query("limit") limit: Int = 20, @Query("offset") offset: Int = 0): Response<ApiEnvelope<JsonElement>>

    @GET("/api/v1/security-events")
    suspend fun listSecurityEvents(@Query("limit") limit: Int = 20, @Query("offset") offset: Int = 0): Response<ApiEnvelope<JsonElement>>
}
