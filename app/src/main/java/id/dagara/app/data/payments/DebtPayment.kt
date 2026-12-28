package id.dagara.app.data.payments

import id.dagara.app.data.local.database.PendingSubmissionRecord
import id.dagara.app.data.local.database.PendingSubmissionScopes
import id.dagara.app.data.local.database.PendingSubmissionStatus
import id.dagara.app.data.local.database.PendingSubmissionStore
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** Nama kolom dan awalan kunci sama dengan versi lama, jadi catatan yang tertinggal darinya tetap terbaca. */
enum class DebtPaymentType(internal val keyPrefix: String, internal val partyField: String, internal val notesField: String) {
    RECEIVABLE("rcv-batch", "customerId", "receivableIds"),
    SUPPLIER("sup-batch", "supplierId", "payableIds"),
    ;

    fun scope(partyId: String): String = when (this) {
        RECEIVABLE -> PendingSubmissionScopes.receivableBatchPayment(partyId)
        SUPPLIER -> PendingSubmissionScopes.supplierBatchPayment(partyId)
    }

    companion object {
        fun ofScope(scope: String): DebtPaymentType? = when {
            PendingSubmissionScopes.isReceivableBatchPayment(scope) -> RECEIVABLE
            PendingSubmissionScopes.isSupplierBatchPayment(scope) -> SUPPLIER
            else -> null
        }
    }
}

/** Isi pembayaran piutang pelanggan atau hutang supplier, dibekukan sebelum dikirim. [partyId] adalah pelanggan atau suppliernya. */
data class DebtPayment(
    val type: DebtPaymentType,
    val partyId: String,
    val amount: Long,
    val method: String,
    val reference: String,
    val notes: String,
    val noteIds: List<String>,
    /** Shift kasir yang menerima tunainya. `null` untuk selain itu dan untuk catatan versi lama. */
    val cashSessionId: String? = null,
) {
    internal fun toJson(): String = buildJsonObject {
        put(type.partyField, partyId)
        put("amount", amount)
        put("method", method)
        put("reference", reference)
        put("notes", notes)
        putJsonArray(type.notesField) { noteIds.forEach { add(it) } }
        cashSessionId?.let { put(CASH_SESSION, it) }
    }.toString()

    companion object {
        private const val CASH_SESSION = "cashSessionId"

        fun fromJson(type: DebtPaymentType, json: String): DebtPayment? = runCatching {
            val fields = Json.parseToJsonElement(json).jsonObject
            fun text(name: String) = fields[name]?.jsonPrimitive?.content.orEmpty()
            DebtPayment(
                type = type,
                partyId = text(type.partyField),
                amount = fields.getValue("amount").jsonPrimitive.long,
                method = text("method"),
                reference = text("reference"),
                notes = text("notes"),
                noteIds = fields.getValue(type.notesField).jsonArray.map { it.jsonPrimitive.content },
                cashSessionId = text(CASH_SESSION).takeIf(String::isNotBlank),
            ).takeIf { it.partyId.isNotBlank() && it.method.isNotBlank() }
        }.getOrNull()
    }
}

/** Pembayaran yang sudah dikirim dan jawabannya belum pasti. Isi dan kuncinya tidak berubah sampai ada kepastian. */
data class UncertainDebtPayment(val payment: DebtPayment, val idempotencyKey: String, val sentAt: Long) {
    val scope: String get() = payment.type.scope(payment.partyId)

    internal fun record(status: PendingSubmissionStatus, now: Long) = PendingSubmissionRecord(
        scope = scope,
        idempotencyKey = idempotencyKey,
        intentJson = payment.toJson(),
        status = status,
        createdAt = sentAt,
        updatedAt = now,
    )

    companion object {
        fun from(record: PendingSubmissionRecord): UncertainDebtPayment? = from(record.scope, record.idempotencyKey, record.intentJson, record.createdAt)

        fun from(scope: String, idempotencyKey: String, intentJson: String, sentAt: Long): UncertainDebtPayment? {
            val payment = DebtPaymentType.ofScope(scope)?.let { DebtPayment.fromJson(it, intentJson) } ?: return null
            return UncertainDebtPayment(payment, idempotencyKey, sentAt).takeIf { it.scope == scope }
        }
    }
}

/** Semua pembayaran [type] yang belum pasti di HP ini, yang tertua dulu. */
suspend fun PendingSubmissionStore.uncertainDebtPayments(type: DebtPaymentType): List<UncertainDebtPayment> {
    val prefix = when (type) {
        DebtPaymentType.RECEIVABLE -> PendingSubmissionScopes.RECEIVABLE_PAYMENT_PREFIX
        DebtPaymentType.SUPPLIER -> PendingSubmissionScopes.SUPPLIER_BATCH_PAYMENT_PREFIX
    }
    return loadByScopePrefix(prefix).mapNotNull(UncertainDebtPayment::from).sortedBy { it.sentAt }
}
