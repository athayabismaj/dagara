package id.dagara.app.data.repository.v1

import id.dagara.app.data.model.BatchReversalBlockerItem
import id.dagara.app.data.model.PaymentPartOfBatchInfo
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * Parser detail error bersama untuk reversal pembayaran piutang & hutang supplier:
 * - `RECEIVABLE_PAYMENT_NOT_LATEST` / `SUPPLIER_PAYMENT_NOT_LATEST` → `details.blockingItems`
 * - `RECEIVABLE_PAYMENT_PART_OF_BATCH` / `SUPPLIER_PAYMENT_PART_OF_BATCH` → `details.batchId` & `paymentNumber`
 */
internal object PaymentErrorDetailsParser {
    fun parseBatchReversalBlockers(details: JsonObject?): List<BatchReversalBlockerItem> {
        val array = details?.get("blockingItems") as? JsonArray ?: return emptyList()
        return array.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            BatchReversalBlockerItem(
                receivableId = obj["receivableId"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank),
                payableId = obj["payableId"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank),
                documentNumber = obj["documentNumber"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                latestPaymentId = obj["latestPaymentId"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank),
                latestPaymentNumber = obj["latestPaymentNumber"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                latestBatchId = obj["latestBatchId"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank),
            )
        }
    }

    fun parsePaymentPartOfBatch(details: JsonObject?): PaymentPartOfBatchInfo? {
        val batchId = details?.get("batchId")?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank)
            ?: return null
        val paymentNumber = details["paymentNumber"]?.jsonPrimitive?.contentOrNull.orEmpty()
        return PaymentPartOfBatchInfo(batchId = batchId, paymentNumber = paymentNumber)
    }
}
