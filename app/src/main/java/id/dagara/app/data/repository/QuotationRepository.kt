package id.dagara.app.data.repository

import id.dagara.app.data.model.CreateQuotationCommand
import id.dagara.app.data.model.QuotationDetail
import id.dagara.app.data.model.QuotationPage
import id.dagara.app.data.model.QuotationStatus

/** Penawaran RAB; implementasi: `v1.V1QuotationRepository` (`/api/v1/sales/quotations`). */
interface QuotationRepository {
    suspend fun getQuotations(
        page: Int = 1,
        limit: Int = 20,
        status: String? = null,
        search: String? = null,
        startDate: String? = null,
        endDate: String? = null,
    ): RepositoryResult<QuotationPage>

    suspend fun createQuotation(command: CreateQuotationCommand): RepositoryResult<QuotationDetail>

    suspend fun getQuotationById(id: String): RepositoryResult<QuotationDetail>

    suspend fun updateQuotationStatus(
        id: String,
        status: QuotationStatus,
        convertedTransactionId: String? = null,
    ): RepositoryResult<QuotationDetail>
}
