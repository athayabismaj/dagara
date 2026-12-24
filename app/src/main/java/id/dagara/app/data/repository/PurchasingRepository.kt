package id.dagara.app.data.repository

import id.dagara.app.data.model.BatchSupplierPaymentReceipt
import id.dagara.app.data.model.CreateBatchSupplierPaymentCommand
import id.dagara.app.data.model.CreateOpeningPayableCommand
import id.dagara.app.data.model.CreatePayableAdjustmentCommand
import id.dagara.app.data.model.CreatePurchaseCommand
import id.dagara.app.data.model.CreateSupplierPaymentCommand
import id.dagara.app.data.model.PurchaseDetail
import id.dagara.app.data.model.PurchaseReceipt
import id.dagara.app.data.model.PurchaseSummaryPage
import id.dagara.app.data.model.Supplier
import id.dagara.app.data.model.SupplierPage
import id.dagara.app.data.model.SupplierPayable
import id.dagara.app.data.model.SupplierPayablePage
import id.dagara.app.data.model.SupplierPayableSummary
import id.dagara.app.data.model.SupplierPaymentPage
import id.dagara.app.data.model.SupplierPaymentReceipt
import id.dagara.app.data.model.SupplierPaymentEntry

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

    suspend fun getPurchases(
        page: Int = 1,
        limit: Int = 20,
        supplierId: String? = null,
        startDate: String? = null,
        endDate: String? = null,
        search: String? = null,
        status: String? = null,
        sort: String? = null,
        includeSummary: Boolean = false,
        /** Nota batal ikut di daftar, tetapi tidak pernah masuk ringkasan; `total` halaman tetap menghitungnya. */
        includeVoided: Boolean = false,
    ): RepositoryResult<PurchaseSummaryPage> = getPurchases(
        page = page,
        limit = limit,
        supplierId = supplierId,
        startDate = startDate,
        endDate = endDate,
    )

    suspend fun getPurchaseById(id: String): RepositoryResult<PurchaseDetail>

    /** Membatalkan seluruh nota. Hasilnya nota yang sama, lengkap dengan [PurchaseDetail.void]. */
    suspend fun voidPurchase(
        purchaseId: String,
        reason: String,
        idempotencyKey: String,
    ): RepositoryResult<PurchaseDetail> =
        RepositoryResult.Error("UNSUPPORTED", "Pembatalan pembelian belum didukung.")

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

    suspend fun createBatchSupplierPayment(
        command: CreateBatchSupplierPaymentCommand,
    ): RepositoryResult<BatchSupplierPaymentReceipt> =
        RepositoryResult.Error("UNSUPPORTED", "Pembayaran gabungan supplier belum didukung.")

    suspend fun getSupplierPaymentsFiltered(
        page: Int = 1,
        limit: Int = 20,
        supplierId: String? = null,
        payableId: String? = null,
        method: String? = null,
        createdByUserId: String? = null,
        entryType: String? = null,
        search: String? = null,
        startDate: String? = null,
        endDate: String? = null,
    ): RepositoryResult<SupplierPaymentPage> = getSupplierPayments(
        page = page,
        limit = limit,
        supplierId = supplierId,
        payableId = payableId,
        startDate = startDate,
        endDate = endDate,
    )

    suspend fun getSupplierPaymentDetail(
        paymentId: String,
    ): RepositoryResult<SupplierPaymentEntry> =
        RepositoryResult.Error("UNSUPPORTED", "Detail pembayaran supplier belum didukung.")
}
