package com.tbterminal.app.data.remote.v1

import com.tbterminal.app.data.remote.ApiEnvelope
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Query

interface ReportsV1Api {
    @GET("/api/v1/reports/dashboard")
    suspend fun getDashboardReport(
        @Query("outletId") outletId: String? = null,
    ): Response<ApiEnvelope<DashboardReportV1Dto>>

    @GET("/api/v1/reports/sales")
    suspend fun getSalesReport(
        @Query("startDate") startDate: String? = null,
        @Query("endDate") endDate: String? = null,
        @Query("outletId") outletId: String? = null,
        @Query("cashierId") cashierId: String? = null,
        @Query("customerId") customerId: String? = null,
        @Query("productId") productId: String? = null,
        @Query("categoryId") categoryId: String? = null,
        @Query("paymentMethod") paymentMethod: String? = null,
        @Query("topProductsLimit") topProductsLimit: Int? = null,
    ): Response<ApiEnvelope<SalesReportV1Dto>>

    @GET("/api/v1/reports/cash-sessions")
    suspend fun getCashSessionsReport(
        @Query("startDate") startDate: String? = null,
        @Query("endDate") endDate: String? = null,
        @Query("outletId") outletId: String? = null,
        @Query("cashierId") cashierId: String? = null,
        @Query("terminalId") terminalId: String? = null,
        @Query("status") status: String? = null,
    ): Response<ApiEnvelope<CashSessionReportV1Dto>>

    @GET("/api/v1/reports/stock-valuation")
    suspend fun getStockValuationReport(
        @Query("outletId") outletId: String? = null,
        @Query("categoryId") categoryId: String? = null,
        @Query("search") search: String? = null,
        @Query("includeZero") includeZero: Boolean? = null,
    ): Response<ApiEnvelope<StockValuationReportV1Dto>>

    @GET("/api/v1/reports/receivables/aging")
    suspend fun getReceivablesAgingReport(
        @Query("asOfDate") asOfDate: String? = null,
        @Query("customerId") customerId: String? = null,
    ): Response<ApiEnvelope<AgingReportV1Dto>>

    @GET("/api/v1/reports/payables/aging")
    suspend fun getPayablesAgingReport(
        @Query("asOfDate") asOfDate: String? = null,
        @Query("supplierId") supplierId: String? = null,
    ): Response<ApiEnvelope<AgingReportV1Dto>>
}
