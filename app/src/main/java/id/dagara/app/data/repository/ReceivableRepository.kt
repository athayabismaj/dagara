package id.dagara.app.data.repository

import id.dagara.app.data.model.CreateOpeningReceivableCommand
import id.dagara.app.data.model.CreateReceivableAdjustmentCommand
import id.dagara.app.data.model.CreateReceivablePaymentCommand
import id.dagara.app.data.model.CustomerReceivableSummaryPage
import id.dagara.app.data.model.Receivable
import id.dagara.app.data.model.ReceivablePage
import id.dagara.app.data.model.ReceivablePaymentHistory
import id.dagara.app.data.model.ReceivablePaymentHistoryPage
import id.dagara.app.data.model.ReceivablePaymentReceipt
import id.dagara.app.data.model.ReverseReceivablePaymentCommand

interface ReceivableRepository {
    suspend fun getReceivables(
        page: Int = 1,
        limit: Int = 20,
        customerId: String? = null,
        status: String? = null,
        dueFilter: String? = null,
        dueFrom: String? = null,
        dueTo: String? = null,
    ): RepositoryResult<ReceivablePage>

    suspend fun createOpeningBalance(command: CreateOpeningReceivableCommand): RepositoryResult<Receivable>

    suspend fun createAdjustment(command: CreateReceivableAdjustmentCommand): RepositoryResult<Receivable>

    suspend fun getCustomerSummaries(
        page: Int = 1,
        limit: Int = 20,
        dueFilter: String? = null,
    ): RepositoryResult<CustomerReceivableSummaryPage>

    suspend fun getReceivableById(id: String): RepositoryResult<Receivable>

    suspend fun createReceivablePayment(
        command: CreateReceivablePaymentCommand,
    ): RepositoryResult<ReceivablePaymentReceipt>

    suspend fun getReceivablePayments(
        page: Int = 1,
        limit: Int = 20,
        receivableId: String? = null,
        customerId: String? = null,
        method: String? = null,
        userId: String? = null,
        customerSearch: String? = null,
        receiverSearch: String? = null,
        status: String? = null,
        dateFrom: String? = null,
        dateTo: String? = null,
    ): RepositoryResult<ReceivablePaymentHistoryPage>

    suspend fun getReceivablePaymentReceipt(paymentId: String): RepositoryResult<ReceivablePaymentHistory>

    suspend fun reverseReceivablePayment(
        command: ReverseReceivablePaymentCommand,
    ): RepositoryResult<ReceivablePaymentReceipt>
}
