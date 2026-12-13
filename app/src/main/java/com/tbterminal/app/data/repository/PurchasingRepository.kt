package com.tbterminal.app.data.repository

import com.tbterminal.app.data.model.CreateOpeningPayableCommand
import com.tbterminal.app.data.model.CreatePayableAdjustmentCommand
import com.tbterminal.app.data.model.CreatePurchaseCommand
import com.tbterminal.app.data.model.CreateSupplierPaymentCommand
import com.tbterminal.app.data.model.PurchaseDetail
import com.tbterminal.app.data.model.PurchaseReceipt
import com.tbterminal.app.data.model.PurchaseSummaryPage
import com.tbterminal.app.data.model.Supplier
import com.tbterminal.app.data.model.SupplierPage
import com.tbterminal.app.data.model.SupplierPayable
import com.tbterminal.app.data.model.SupplierPayablePage
import com.tbterminal.app.data.model.SupplierPayableSummary
import com.tbterminal.app.data.model.SupplierPaymentPage
import com.tbterminal.app.data.model.SupplierPaymentReceipt
import com.tbterminal.app.data.model.SupplierPaymentEntry

interface PurchasingRepository {
    suspend fun getSuppliers(
        page: Int = 1,
        limit: Int = 20,
        search: String? = null,
        status: String? = null
    ): RepositoryResult<SupplierPage>

    suspend fun getSupplierById(
        id: String,
        includeInactive: Boolean = true
    ): RepositoryResult<Supplier>

    suspend fun activateSupplier(id: String): RepositoryResult<Supplier>

    suspend fun createSupplier(
        name: String,
        phone: String? = null,
        address: String? = null,
        paymentTermDays: Int = 30
    ): RepositoryResult<Supplier>

    suspend fun updateSupplier(
        id: String,
        name: String,
        phone: String? = null,
        address: String? = null,
        paymentTermDays: Int = 30
    ): RepositoryResult<Supplier>

    suspend fun deleteSupplier(id: String): RepositoryResult<Unit>

    suspend fun createPurchase(command: CreatePurchaseCommand): RepositoryResult<PurchaseReceipt>

    suspend fun getPurchases(
        page: Int = 1,
        limit: Int = 20,
        supplierId: String? = null,
        startDate: String? = null,
        endDate: String? = null
    ): RepositoryResult<PurchaseSummaryPage>

    suspend fun getPurchaseById(id: String): RepositoryResult<PurchaseDetail>

    suspend fun getPayables(
        page: Int = 1,
        limit: Int = 20,
        supplierId: String? = null,
        status: String? = null
    ): RepositoryResult<SupplierPayablePage>

    suspend fun getPayableById(id: String): RepositoryResult<SupplierPayable>

    suspend fun createSupplierPayment(
        command: CreateSupplierPaymentCommand
    ): RepositoryResult<SupplierPaymentReceipt>

    suspend fun createOpeningBalance(
        command: CreateOpeningPayableCommand
    ): RepositoryResult<SupplierPayable>

    suspend fun createAdjustment(
        command: CreatePayableAdjustmentCommand
    ): RepositoryResult<SupplierPayable>

    suspend fun getPayables(
        page: Int = 1,
        limit: Int = 20,
        supplierId: String? = null,
        status: String? = null,
        dueFilter: String? = null,
        number: String? = null,
        search: String? = null,
    ): RepositoryResult<SupplierPayablePage> = getPayables(
        page = page,
        limit = limit,
        supplierId = supplierId,
        status = status,
    )

    suspend fun getPayableSupplierSummaries(): RepositoryResult<List<SupplierPayableSummary>> =
        RepositoryResult.Success(emptyList())

    suspend fun getSupplierPayments(
        page: Int = 1,
        limit: Int = 20,
        supplierId: String? = null,
        payableId: String? = null,
        startDate: String? = null,
        endDate: String? = null,
    ): RepositoryResult<SupplierPaymentPage> =
        RepositoryResult.Success(SupplierPaymentPage(emptyList(), 0L, page, limit, 1))

    suspend fun reverseSupplierPayment(
        paymentId: String,
        reason: String,
        idempotencyKey: String,
    ): RepositoryResult<SupplierPaymentEntry> =
        RepositoryResult.Error("UNSUPPORTED", "Pembatalan pembayaran supplier belum didukung.")
}
