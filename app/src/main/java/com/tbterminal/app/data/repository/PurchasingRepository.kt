package com.tbterminal.app.data.repository

import com.tbterminal.app.data.model.CreatePurchaseCommand
import com.tbterminal.app.data.model.CreateOpeningPayableCommand
import com.tbterminal.app.data.model.CreatePayableAdjustmentCommand
import com.tbterminal.app.data.remote.CreateStandalonePayableRequestDto
import com.tbterminal.app.data.model.CreateSupplierPaymentCommand
import com.tbterminal.app.data.model.PurchaseItemCommand
import com.tbterminal.app.data.model.PurchaseDetail
import com.tbterminal.app.data.model.PurchaseReceipt
import com.tbterminal.app.data.model.PurchaseSummary
import com.tbterminal.app.data.model.PurchaseSummaryPage
import com.tbterminal.app.data.model.Supplier
import com.tbterminal.app.data.model.SupplierPayable
import com.tbterminal.app.data.model.SupplierPayablePage
import com.tbterminal.app.data.model.SupplierPayableSummary
import com.tbterminal.app.data.model.SupplierPage
import com.tbterminal.app.data.model.SupplierPaymentEntry
import com.tbterminal.app.data.model.SupplierPaymentPage
import com.tbterminal.app.data.model.SupplierPaymentReceipt
import com.tbterminal.app.data.remote.PaginatedResponse
import com.tbterminal.app.data.remote.PayableResponseDto
import com.tbterminal.app.data.remote.PurchaseItemRequestDto
import com.tbterminal.app.data.remote.PurchaseRequestDto
import com.tbterminal.app.data.remote.PurchaseResponseDto
import com.tbterminal.app.data.remote.PurchaseSummaryDto
import com.tbterminal.app.data.remote.PurchasingApi
import com.tbterminal.app.data.remote.SupplierPaymentRequestDto
import com.tbterminal.app.data.remote.SupplierPaymentResponseDto
import com.tbterminal.app.data.remote.SupplierRequestDto
import com.tbterminal.app.data.remote.SupplierResponseDto
import com.tbterminal.app.data.remote.safeApiCall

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

class RemotePurchasingRepository(
    private val purchasingApi: PurchasingApi
) : PurchasingRepository {
    override suspend fun getSuppliers(
        page: Int,
        limit: Int,
        search: String?,
        status: String?
    ): RepositoryResult<SupplierPage> {
        return safeApiCall {
            purchasingApi.getSuppliers(
                page = page,
                limit = limit,
                search = search?.takeIf(String::isNotBlank),
                status = status?.takeIf(String::isNotBlank)
            )
        }.toRepositoryResult { response ->
            val supplierPage = response.data
            if (!response.success || supplierPage == null) {
                RepositoryResult.Error(
                    code = response.code ?: "SUPPLIERS_FAILED",
                    message = response.message ?: response.error ?: "Supplier gagal dimuat."
                )
            } else {
                RepositoryResult.Success(supplierPage.toSupplierPage())
            }
        }
    }

    override suspend fun getSupplierById(
        id: String,
        includeInactive: Boolean
    ): RepositoryResult<Supplier> {
        return safeApiCall {
            purchasingApi.getSupplierById(
                id = id,
                includeInactive = if (includeInactive) true else null
            )
        }.toRepositoryResult { response ->
            val supplier = response.data
            if (!response.success || supplier == null) {
                RepositoryResult.Error(
                    code = response.code ?: "SUPPLIER_DETAIL_FAILED",
                    message = response.message ?: response.error ?: "Detail supplier gagal dimuat."
                )
            } else {
                RepositoryResult.Success(supplier.toSupplier())
            }
        }
    }

    override suspend fun activateSupplier(id: String): RepositoryResult<Supplier> {
        return safeApiCall { purchasingApi.activateSupplier(id) }
            .toRepositoryResult { response ->
                val supplier = response.data
                if (!response.success || supplier == null) {
                    RepositoryResult.Error(
                        code = response.code ?: "ACTIVATE_SUPPLIER_FAILED",
                        message = response.message ?: response.error ?: "Supplier gagal diaktifkan kembali."
                    )
                } else {
                    RepositoryResult.Success(supplier.toSupplier())
                }
            }
    }

    override suspend fun createSupplier(
        name: String,
        phone: String?,
        address: String?,
        paymentTermDays: Int
    ): RepositoryResult<Supplier> {
        val request = SupplierRequestDto(
            name = name,
            phone = phone,
            address = address,
            paymentTermDays = paymentTermDays
        )

        return safeApiCall { purchasingApi.createSupplier(request) }
            .toRepositoryResult { response ->
                val supplier = response.data
                if (!response.success || supplier == null) {
                    RepositoryResult.Error(
                        code = response.code ?: "CREATE_SUPPLIER_FAILED",
                        message = response.message ?: response.error ?: "Supplier gagal disimpan."
                    )
                } else {
                    RepositoryResult.Success(supplier.toSupplier())
                }
            }
    }

    override suspend fun updateSupplier(
        id: String,
        name: String,
        phone: String?,
        address: String?,
        paymentTermDays: Int
    ): RepositoryResult<Supplier> {
        val request = SupplierRequestDto(
            name = name,
            phone = phone,
            address = address,
            paymentTermDays = paymentTermDays
        )

        return safeApiCall { purchasingApi.updateSupplier(id, request) }
            .toRepositoryResult { response ->
                val supplier = response.data
                if (!response.success || supplier == null) {
                    RepositoryResult.Error(
                        code = response.code ?: "UPDATE_SUPPLIER_FAILED",
                        message = response.message ?: response.error ?: "Supplier gagal diperbarui."
                    )
                } else {
                    RepositoryResult.Success(supplier.toSupplier())
                }
            }
    }

    override suspend fun deleteSupplier(id: String): RepositoryResult<Unit> {
        return safeApiCall { purchasingApi.deleteSupplier(id) }
            .toRepositoryResult { response ->
                if (!response.success) {
                    RepositoryResult.Error(
                        code = response.code ?: "DELETE_SUPPLIER_FAILED",
                        message = response.message ?: response.error ?: "Supplier gagal dinonaktifkan."
                    )
                } else {
                    RepositoryResult.Success(Unit)
                }
            }
    }

    override suspend fun createPurchase(command: CreatePurchaseCommand): RepositoryResult<PurchaseReceipt> {
        val request = PurchaseRequestDto(
            supplierId = command.supplierId,
            invoiceNo = command.invoiceNo?.takeIf(String::isNotBlank),
            paymentMethod = command.paymentMethod,
            amountPaid = command.amountPaid,
            notes = command.notes?.takeIf(String::isNotBlank),
            dueDays = command.dueDays,
            items = command.items.map(PurchaseItemCommand::toRequestDto),
            idempotencyKey = command.idempotencyKey?.trim()?.takeIf(String::isNotBlank)
        )

        return safeApiCall { purchasingApi.createPurchase(request) }
            .toRepositoryResult { response ->
                val purchase = response.data
                if (!response.success || purchase == null) {
                    RepositoryResult.Error(
                        code = response.code ?: "CREATE_PURCHASE_FAILED",
                        message = response.message ?: response.error ?: "Barang masuk gagal dicatat."
                    )
                } else {
                    RepositoryResult.Success(purchase.toPurchaseReceipt())
                }
            }
    }

    override suspend fun getPurchases(
        page: Int,
        limit: Int,
        supplierId: String?,
        startDate: String?,
        endDate: String?
    ): RepositoryResult<PurchaseSummaryPage> {
        return safeApiCall {
            purchasingApi.getPurchases(
                page = page,
                limit = limit,
                supplierId = supplierId?.takeIf(String::isNotBlank),
                startDate = startDate,
                endDate = endDate
            )
        }.toRepositoryResult { response ->
            val purchasePage = response.data
            if (!response.success || purchasePage == null) {
                RepositoryResult.Error(
                    code = response.code ?: "PURCHASES_FAILED",
                    message = response.message ?: response.error ?: "Nota pembelian gagal dimuat."
                )
            } else {
                RepositoryResult.Success(purchasePage.toPurchaseSummaryPage())
            }
        }
    }

    override suspend fun getPurchaseById(id: String): RepositoryResult<PurchaseDetail> {
        return safeApiCall { purchasingApi.getPurchaseById(id) }
            .toRepositoryResult { response ->
                val purchase = response.data
                if (!response.success || purchase == null) {
                    RepositoryResult.Error(
                        code = response.code ?: "PURCHASE_DETAIL_FAILED",
                        message = response.message ?: response.error ?: "Detail nota pembelian gagal dimuat."
                    )
                } else {
                    RepositoryResult.Success(purchase.toPurchaseDetail())
                }
            }
    }

    override suspend fun getPayables(
        page: Int,
        limit: Int,
        supplierId: String?,
        status: String?
    ): RepositoryResult<SupplierPayablePage> {
        return safeApiCall {
            purchasingApi.getPayables(
                page = page,
                limit = limit,
                supplierId = supplierId?.takeIf(String::isNotBlank),
                status = status?.takeIf(String::isNotBlank)
            )
        }.toRepositoryResult { response ->
            val payablePage = response.data
            if (!response.success || payablePage == null) {
                RepositoryResult.Error(
                    code = response.code ?: "PAYABLES_FAILED",
                    message = response.message ?: response.error ?: "Utang supplier gagal dimuat."
                )
            } else {
                RepositoryResult.Success(payablePage.toSupplierPayablePage())
            }
        }
    }

    override suspend fun getPayableById(id: String): RepositoryResult<SupplierPayable> {
        return safeApiCall { purchasingApi.getPayableById(id) }
            .toRepositoryResult { response ->
                val payable = response.data
                if (!response.success || payable == null) {
                    RepositoryResult.Error(
                        code = response.code ?: "PAYABLE_DETAIL_FAILED",
                        message = response.message ?: response.error ?: "Detail utang gagal dimuat."
                    )
                } else {
                    RepositoryResult.Success(payable.toSupplierPayable())
                }
            }
    }

    override suspend fun createSupplierPayment(
        command: CreateSupplierPaymentCommand
    ): RepositoryResult<SupplierPaymentReceipt> {
        val request = SupplierPaymentRequestDto(
            payableId = command.payableId,
            amount = command.amount,
            method = command.method,
            reference = command.reference?.takeIf(String::isNotBlank),
            notes = command.notes?.takeIf(String::isNotBlank),
            idempotencyKey = command.idempotencyKey?.trim()?.takeIf(String::isNotBlank)
        )

        return safeApiCall { purchasingApi.createSupplierPayment(request) }
            .toRepositoryResult { response ->
                val payment = response.data
                if (!response.success || payment == null) {
                    RepositoryResult.Error(
                        code = response.code ?: "SUPPLIER_PAYMENT_FAILED",
                        message = response.message ?: response.error ?: "Pembayaran utang gagal dicatat."
                    )
                } else {
                    RepositoryResult.Success(payment.toSupplierPaymentReceipt())
                }
            }
    }

    override suspend fun createOpeningBalance(
        command: CreateOpeningPayableCommand
    ): RepositoryResult<SupplierPayable> {
        val request = CreateStandalonePayableRequestDto(
            supplierId = command.supplierId,
            amount = command.amount,
            debtDate = command.debtDate,
            dueDate = command.dueDate,
            legacyInvoiceNumber = command.legacyInvoiceNumber?.takeIf(String::isNotBlank),
            source = "OPENING_BALANCE",
            notes = command.notes?.takeIf(String::isNotBlank)
        )

        return safeApiCall { purchasingApi.createOpeningBalance(request) }
            .toRepositoryResult { response ->
                val payable = response.data
                if (!response.success || payable == null) {
                    RepositoryResult.Error(
                        code = response.code ?: "CREATE_OPENING_BALANCE_FAILED",
                        message = response.message ?: response.error ?: "Saldo awal hutang gagal disimpan."
                    )
                } else {
                    RepositoryResult.Success(payable.toSupplierPayable())
                }
            }
    }

    override suspend fun createAdjustment(
        command: CreatePayableAdjustmentCommand
    ): RepositoryResult<SupplierPayable> {
        val request = CreateStandalonePayableRequestDto(
            supplierId = command.supplierId,
            amount = command.amount,
            debtDate = command.debtDate,
            dueDate = command.dueDate,
            legacyInvoiceNumber = command.reference?.takeIf(String::isNotBlank),
            source = "ADJUSTMENT",
            notes = command.reason.takeIf(String::isNotBlank)
        )

        return safeApiCall { purchasingApi.createAdjustment(request) }
            .toRepositoryResult { response ->
                val payable = response.data
                if (!response.success || payable == null) {
                    RepositoryResult.Error(
                        code = response.code ?: "CREATE_PAYABLE_ADJUSTMENT_FAILED",
                        message = response.message ?: response.error ?: "Penyesuaian hutang gagal disimpan."
                    )
                } else {
                    RepositoryResult.Success(payable.toSupplierPayable())
                }
            }
    }
}

private fun PaginatedResponse<SupplierResponseDto>.toSupplierPage(): SupplierPage {
    return SupplierPage(
        data = data.map(SupplierResponseDto::toSupplier),
        total = total,
        page = page,
        limit = limit,
        totalPages = totalPages
    )
}

private fun SupplierResponseDto.toSupplier(): Supplier {
    return Supplier(
        id = id,
        name = name,
        phone = phone,
        address = address,
        paymentTermDays = paymentTermDays,
        isActive = isActive,
        createdAt = createdAt,
        updatedAt = updatedAt
    )
}

private fun PaginatedResponse<PurchaseSummaryDto>.toPurchaseSummaryPage(): PurchaseSummaryPage {
    return PurchaseSummaryPage(
        data = data.map(PurchaseSummaryDto::toPurchaseSummary),
        total = total,
        page = page,
        limit = limit,
        totalPages = totalPages
    )
}

private fun PurchaseSummaryDto.toPurchaseSummary(): PurchaseSummary {
    return PurchaseSummary(
        id = id,
        supplierId = supplierId,
        supplierName = supplierName,
        invoiceNo = invoiceNo,
        total = total,
        receivedAt = receivedAt,
        createdAt = createdAt
    )
}

private fun PurchaseResponseDto.toPurchaseDetail(): PurchaseDetail {
    return PurchaseDetail(
        id = id,
        supplierId = supplierId,
        supplierName = supplierName,
        invoiceNo = invoiceNo,
        total = total,
        notes = notes,
        receivedAt = receivedAt,
        createdAt = createdAt,
        items = items.map {
            com.tbterminal.app.data.model.PurchaseItemDetail(
                productId = it.productId,
                productName = it.productName,
                quantity = it.quantity,
                priceAtTransaction = it.priceAtTransaction,
                subtotal = it.subtotal
            )
        }
    )
}

private fun PurchaseItemCommand.toRequestDto(): PurchaseItemRequestDto {
    return PurchaseItemRequestDto(
        productId = productId,
        qty = qty,
        price = price
    )
}

private fun PurchaseResponseDto.toPurchaseReceipt(): PurchaseReceipt {
    return PurchaseReceipt(
        id = id,
        supplierId = supplierId,
        supplierName = supplierName,
        invoiceNo = invoiceNo,
        total = total,
        receivedAt = receivedAt,
        idempotentReplay = idempotentReplay
    )
}

private fun PaginatedResponse<PayableResponseDto>.toSupplierPayablePage(): SupplierPayablePage {
    return SupplierPayablePage(
        data = data.map(PayableResponseDto::toSupplierPayable),
        total = total,
        page = page,
        limit = limit,
        totalPages = totalPages
    )
}

private fun PayableResponseDto.toSupplierPayable(): SupplierPayable {
    return SupplierPayable(
        id = id,
        supplierId = supplierId,
        supplierName = supplierName,
        purchaseId = purchaseId,
        amount = amount,
        paidAmount = paidAmount,
        remainingAmount = remainingAmount,
        dueDate = dueDate,
        status = status,
        createdAt = createdAt
    )
}

private fun SupplierPaymentResponseDto.toSupplierPaymentReceipt(): SupplierPaymentReceipt {
    return SupplierPaymentReceipt(
        id = id,
        payableId = payableId,
        amount = amount,
        method = method,
        reference = reference,
        notes = notes,
        paidAt = paidAt,
        payableStatus = payableStatus,
        payableRemainingAmount = payableRemainingAmount,
        idempotentReplay = idempotentReplay
    )
}
