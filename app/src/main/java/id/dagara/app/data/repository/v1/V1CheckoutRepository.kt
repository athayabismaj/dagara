package id.dagara.app.data.repository.v1

import id.dagara.app.data.local.checkout.normalizeExactDecimal
import id.dagara.app.data.model.CheckoutPreview
import id.dagara.app.data.model.CheckoutPreviewCommand
import id.dagara.app.data.model.CheckoutReceipt
import id.dagara.app.data.model.CheckoutSubmitCommand
import id.dagara.app.data.model.CheckoutSubmitItem
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.remote.safeApiCall
import id.dagara.app.data.remote.v1.CheckoutItemRequestDto
import id.dagara.app.data.remote.v1.CheckoutPreviewRequestDto
import id.dagara.app.data.remote.v1.CheckoutRequestDto
import id.dagara.app.data.remote.v1.CheckoutV1Api
import id.dagara.app.data.repository.CheckoutRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.toRepositoryResult
import id.dagara.app.data.sync.BackendHealthMonitor
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Checkout online kasir lewat `/api/v1/sales/checkout[/preview]` (Fase 11b-1).
 * Server = sumber kebenaran harga/diskon/pajak/total; klien mengirim `expectedTotal` dari preview
 * sehingga perubahan harga ditolak sebagai `PRICE_CHANGED` alih-alih tertagih diam-diam.
 * Replay idempotensi (`meta.idempotentReplay`) diperlakukan sebagai sukses.
 */
class V1CheckoutRepository(
    private val apiProvider: () -> CheckoutV1Api,
    private val deviceIdProvider: () -> String,
    private val previewApiProvider: () -> CheckoutV1Api = apiProvider,
    private val productNameLookup: suspend (String) -> String? = { null },
    private val backendHealthMonitor: BackendHealthMonitor? = null,
    private val onOnlineCheckoutSuccess: ((transactionId: String) -> Unit)? = null,
) : CheckoutRepository {

    override suspend fun previewCheckout(command: CheckoutPreviewCommand): RepositoryResult<CheckoutPreview> {
        fractionalDiscount(command.transactionDiscount, command.items.map { it.discountRequest })?.let { return it }
        val request = CheckoutPreviewRequestDto(
            quotationId = command.quotationId?.takeIf(String::isNotBlank),
            customerId = command.customerId,
            items = command.items.map { it.toV1Item() },
            transactionDiscount = command.transactionDiscount.toV1Dto(),
            paymentType = command.paymentType ?: CheckoutV1PaymentMapper.PAID,
            hasCashPayment = command.hasCashPayment,
        )
        return safeApiCall { previewApiProvider().preview(request) }
            .toRepositoryResult { envelope ->
                envelope.data?.let { RepositoryResult.Success(it.toCheckoutPreview()) }
                    ?: RepositoryResult.Error("EMPTY_BODY", "Respons preview checkout kosong.")
            }
            .withCheckoutMessage()
            .updateBackendHealth()
    }

    override suspend fun submitCheckout(command: CheckoutSubmitCommand): RepositoryResult<CheckoutReceipt> {
        val receiptNumber = command.receiptNumber?.takeIf(String::isNotBlank)
        val issuedAt = command.receiptIssuedAt?.takeIf(String::isNotBlank)
        if (receiptNumber == null || issuedAt == null) {
            return RepositoryResult.Error("RECEIPT_NUMBER_REQUIRED", "Nomor nota belum dialokasikan. Coba bayar ulang.")
        }
        val plan = CheckoutV1PaymentMapper.plan(
            paymentMethod = command.paymentMethod,
            amountPaid = command.amountPaid,
            payments = command.payments,
            expectedTotal = command.expectedTotal,
        ).getOrElse { error ->
            return RepositoryResult.Error("VALIDATION_ERROR", error.message ?: "Pembayaran belum bisa diproses. Periksa isianmu.")
        }
        fractionalDiscount(command.transactionDiscount, command.items.map { it.discountRequest })?.let { return it }
        val request = CheckoutRequestDto(
            idempotencyKey = command.idempotencyKey,
            receiptNumber = receiptNumber,
            receiptIssuedAt = issuedAt,
            quotationId = command.quotationId?.takeIf(String::isNotBlank),
            customerId = command.customerId,
            items = command.items.map { it.toV1Item() },
            transactionDiscount = command.transactionDiscount.toV1Dto(),
            paymentType = plan.paymentType,
            payments = plan.payments,
            dueDays = command.dueDays.takeIf { plan.paymentType != CheckoutV1PaymentMapper.PAID },
            notes = command.notes?.trim()?.takeIf(String::isNotEmpty),
            expectedTotal = command.expectedTotal,
            checkoutAttemptId = command.checkoutAttemptId?.takeIf(String::isNotBlank),
            managerApprovalId = command.managerApprovalId?.takeIf(String::isNotBlank),
        )
        val deviceId = command.deviceId?.takeIf(String::isNotBlank) ?: deviceIdProvider()
        return safeApiCall { apiProvider().checkout(request, deviceId) }
            .toRepositoryResult { envelope ->
                val tx = envelope.data ?: return@toRepositoryResult RepositoryResult.Error("EMPTY_BODY", "Respons checkout kosong.")
                onOnlineCheckoutSuccess?.invoke(tx.id)
                RepositoryResult.Success(
                    CheckoutReceipt(
                        receiptId = tx.receiptNumber.ifBlank { receiptNumber },
                        transactionId = tx.id,
                        amountTendered = tx.amountTendered.toString(),
                        changeAmount = tx.changeAmount.toString(),
                        idempotentReplay = envelope.isIdempotentReplay(),
                        receiptNumber = tx.receiptNumber.ifBlank { receiptNumber },
                    )
                )
            }
            .withCheckoutMessage()
            .updateBackendHealth()
    }

    private suspend fun <T> RepositoryResult<T>.withCheckoutMessage(): RepositoryResult<T> {
        if (this !is RepositoryResult.Error) return this
        val names = if (code == CheckoutV1Errors.STOCK_INSUFFICIENT) lookupStockNames(details) else emptyMap()
        return copy(message = CheckoutV1Errors.message(code, details, message) { names[it] })
    }

    private suspend fun lookupStockNames(details: JsonObject?): Map<String, String> {
        val ids = (details?.get("items") as? JsonArray).orEmpty()
            .mapNotNull { ((it as? JsonObject)?.get("productId") as? JsonPrimitive)?.contentOrNull }
            .distinct()
        return ids.mapNotNull { id -> runCatching { productNameLookup(id) }.getOrNull()?.let { id to it } }.toMap()
    }

    private fun <T> RepositoryResult<T>.updateBackendHealth(): RepositoryResult<T> {
        when {
            this is RepositoryResult.Success -> backendHealthMonitor?.markConnected()
            ServerUnavailabilityClassifier.isServerUnavailable(this) -> backendHealthMonitor?.markUnreachable()
        }
        return this
    }
}

/** Qty dalam satuan [CheckoutSubmitItem.unitId] (null = satuan dasar); diskon katalog diterapkan server. */
internal fun CheckoutSubmitItem.toV1Item(): CheckoutItemRequestDto = CheckoutItemRequestDto(
    productId = productId,
    unitId = unitId?.trim()?.takeIf(String::isNotEmpty),
    qty = normalizeExactDecimal(quantity),
    discount = discountRequest.toV1Dto(),
    note = note?.trim()?.takeIf(String::isNotEmpty),
)
