package com.tbterminal.app.data.repository.v1

import com.tbterminal.app.data.local.checkout.normalizeExactDecimal
import com.tbterminal.app.data.model.CreateQuotationCommand
import com.tbterminal.app.data.model.DiscountType
import com.tbterminal.app.data.model.QuotationDetail
import com.tbterminal.app.data.model.QuotationItemDetail
import com.tbterminal.app.data.model.QuotationPage
import com.tbterminal.app.data.model.QuotationStatus
import com.tbterminal.app.data.model.QuotationSummary
import com.tbterminal.app.data.remote.ApiEnvelope
import com.tbterminal.app.data.remote.NetworkResult
import com.tbterminal.app.data.remote.safeApiCall
import com.tbterminal.app.data.remote.v1.CheckoutItemRequestDto
import com.tbterminal.app.data.remote.v1.CreateQuotationV1RequestDto
import com.tbterminal.app.data.remote.v1.QuotationV1Api
import com.tbterminal.app.data.remote.v1.QuotationV1Dto
import com.tbterminal.app.data.remote.v1.UpdateQuotationStatusV1RequestDto
import com.tbterminal.app.data.repository.QuotationRepository
import com.tbterminal.app.data.repository.RepositoryResult
import com.tbterminal.app.data.repository.toRepositoryResult
import java.math.BigDecimal

/**
 * RAB lewat `/api/v1/sales/quotations` (Fase 11b-2). Status CONVERTED tidak pernah dikirim klien:
 * checkout dengan `quotationId` mengonversinya secara atomik di server.
 */
class V1QuotationRepository(
    private val apiProvider: () -> QuotationV1Api,
) : QuotationRepository {

    private val api: QuotationV1Api get() = apiProvider()

    override suspend fun getQuotations(
        page: Int,
        limit: Int,
        status: String?,
        search: String?,
        startDate: String?,
        endDate: String?,
    ): RepositoryResult<QuotationPage> = safeApiCall {
        api.list(
            page = page,
            limit = limit.coerceIn(1, 100),
            status = status?.trim()?.uppercase()?.takeIf(String::isNotEmpty),
            startDate = startDate?.takeIf(String::isNotBlank),
            endDate = endDate?.takeIf(String::isNotBlank),
            search = search?.trim()?.takeIf(String::isNotEmpty),
        )
    }.toRepositoryResult { envelope ->
        val meta = envelope.paginationMeta()
        val rows = envelope.data.orEmpty().map { it.toSummary() }
        RepositoryResult.Success(
            QuotationPage(
                data = rows,
                total = meta?.total ?: rows.size.toLong(),
                page = meta?.page ?: page,
                limit = meta?.limit ?: limit,
                totalPages = meta?.totalPages?.coerceAtLeast(1) ?: 1,
            )
        )
    }

    override suspend fun createQuotation(command: CreateQuotationCommand): RepositoryResult<QuotationDetail> {
        val request = CreateQuotationV1RequestDto(
            customerId = command.customerId?.takeIf(String::isNotBlank),
            customerName = command.customerName?.trim()?.takeIf(String::isNotEmpty)?.take(150),
            items = command.items.map { item ->
                CheckoutItemRequestDto(
                    productId = item.productId,
                    unitId = item.unitId?.trim()?.takeIf(String::isNotEmpty),
                    qty = normalizeExactDecimal(item.qty),
                    discount = item.discountRequest.toV1Dto(),
                    note = item.note?.trim()?.takeIf(String::isNotEmpty),
                )
            },
            transactionDiscount = command.transactionDiscount.toV1Dto(),
            validDays = command.validDays.coerceIn(1, 365),
            notes = command.notes?.trim()?.takeIf(String::isNotEmpty)?.take(1000),
        )
        return safeApiCall { api.create(request) }.toDetail()
    }

    override suspend fun getQuotationById(id: String): RepositoryResult<QuotationDetail> =
        safeApiCall { api.detail(id) }.toDetail()

    override suspend fun updateQuotationStatus(
        id: String,
        status: QuotationStatus,
        convertedTransactionId: String?,
    ): RepositoryResult<QuotationDetail> {
        if (status != QuotationStatus.SENT && status != QuotationStatus.CANCELLED) {
            return RepositoryResult.Error(
                "QUOTATION_INVALID_STATUS_TRANSITION",
                "Status RAB hanya bisa diubah menjadi Terkirim atau Dibatalkan.",
            )
        }
        return safeApiCall { api.updateStatus(id, UpdateQuotationStatusV1RequestDto(status.name)) }.toDetail()
    }

    private fun NetworkResult<ApiEnvelope<QuotationV1Dto>>.toDetail(): RepositoryResult<QuotationDetail> = toRepositoryResult { envelope ->
        envelope.data?.let { RepositoryResult.Success(it.toDetail()) }
            ?: RepositoryResult.Error("EMPTY_BODY", "Respons server kosong.")
    }.let { result ->
        if (result is RepositoryResult.Error) result.copy(message = quotationMessage(result.code, result.message)) else result
    }

    companion object {
        fun quotationMessage(code: String, fallback: String): String = when (code) {
            "QUOTATION_EXPIRED" -> "Masa berlaku RAB sudah habis."
            "QUOTATION_INVALID_STATUS_TRANSITION" -> "Status RAB tidak bisa diubah dari status saat ini."
            "QUOTATION_NOT_FOUND" -> "RAB tidak ditemukan."
            "CUSTOMER_INACTIVE" -> "Pelanggan sudah tidak aktif."
            "PRODUCT_INACTIVE" -> "Ada produk yang sudah tidak aktif."
            else -> fallback
        }
    }
}

private fun Long.rp(): BigDecimal = BigDecimal.valueOf(this)

private fun String?.toDiscountType(): DiscountType? =
    this?.trim()?.uppercase()?.let { raw -> DiscountType.entries.firstOrNull { it.name == raw } }

/**
 * `status` EXPIRED adalah status efektif server; UI sudah menandai kedaluwarsa dari `validUntil`,
 * jadi yang ditampilkan adalah status tersimpan (DRAFT/SENT).
 */
internal fun QuotationV1Dto.displayStatus(): QuotationStatus =
    if (status.equals("EXPIRED", ignoreCase = true)) QuotationStatus.fromApi(storedStatus) else QuotationStatus.fromApi(status)

internal fun QuotationV1Dto.toSummary() = QuotationSummary(
    id = id,
    quotationNumber = quotationNumber,
    userId = createdBy,
    cashierName = createdByName,
    customerId = customerId,
    customerName = customerName,
    status = displayStatus(),
    validUntil = validUntil,
    total = total.rp(),
    itemCount = items.size,
    notes = notes,
    convertedTransactionId = convertedTransactionId,
    convertedReceiptNumber = convertedReceiptNumber?.takeIf(String::isNotBlank),
    createdAt = createdAt,
)

internal fun QuotationV1Dto.toDetail() = QuotationDetail(
    id = id,
    quotationNumber = quotationNumber,
    userId = createdBy,
    cashierName = createdByName,
    customerId = customerId,
    customerName = customerName,
    status = displayStatus(),
    validUntil = validUntil,
    notes = notes,
    grossSubtotal = grossSubtotal.rp(),
    itemDiscountTotal = itemDiscountTotal.rp(),
    transactionDiscountType = transactionDiscountType.toDiscountType(),
    transactionDiscountValue = transactionDiscountValue,
    transactionDiscountAmount = transactionDiscountAmount.rp(),
    totalDiscountAmount = totalDiscount.rp(),
    taxEnabled = taxEnabled,
    taxMode = taxMode,
    taxRate = taxRate,
    taxLabel = taxLabel,
    taxableBase = taxableBase.rp(),
    taxAmount = taxAmount.rp(),
    total = total.rp(),
    convertedTransactionId = convertedTransactionId,
    convertedReceiptNumber = convertedReceiptNumber?.takeIf(String::isNotBlank),
    convertedAt = convertedAt,
    createdAt = createdAt,
    updatedAt = updatedAt,
    items = items.map { item ->
        QuotationItemDetail(
            id = item.id,
            productId = item.productId,
            productName = item.productName,
            unitId = item.unitId,
            unitName = item.unitSymbol.takeIf(String::isNotBlank),
            quantity = item.quantity,
            unitPrice = item.unitPrice.rp(),
            // Hanya diskon manual yang dibawa ke keranjang; diskon katalog dihitung ulang oleh server.
            discountType = item.discountType.toDiscountType().takeIf { item.discountSource.equals("MANUAL", ignoreCase = true) },
            discountValue = if (item.discountSource.equals("MANUAL", ignoreCase = true)) item.discountValue else BigDecimal.ZERO,
            discountAmount = item.discountAmount.rp(),
            subtotal = item.subtotal.rp(),
            note = item.note,
        )
    },
)
