package id.dagara.app.ui.produk.sesuaikan

import id.dagara.app.data.local.database.PendingSubmissionRecord
import id.dagara.app.data.local.database.PendingSubmissionScopes
import id.dagara.app.data.local.database.PendingSubmissionStatus
import id.dagara.app.data.local.database.PendingSubmissionStore
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Kiriman yang hasilnya belum dipastikan, lengkap dengan isian dan stok yang dilihat saat mengisinya. */
@Serializable
internal data class PendingAdjustment(
    val id: String,
    val form: AdjustForm,
    val stock: StockBasis,
    val content: AdjustContent,
)

/** Catatan kiriman di perangkat, satu per produk dan outlet. Hanya pengirimnya di usaha yang sama yang melihatnya. */
internal class PendingAdjustments(
    private val store: PendingSubmissionStore,
    private val tenantId: String?,
    private val clockMillis: () -> Long = System::currentTimeMillis,
) {
    suspend fun keep(pending: PendingAdjustment, isSending: Boolean): Boolean {
        val millis = clockMillis()
        return store.save(
            PendingSubmissionRecord(
                scope = pending.scope,
                idempotencyKey = pending.id,
                intentJson = PENDING_JSON.encodeToString(pending.content),
                payloadJson = PENDING_JSON.encodeToString(pending),
                status = if (isSending) PendingSubmissionStatus.IN_FLIGHT else PendingSubmissionStatus.AMBIGUOUS,
                createdAt = millis,
                updatedAt = millis,
            ),
        )
    }

    suspend fun forget(pending: PendingAdjustment) = store.clear(pending.scope)

    /** Terlama lebih dulu. */
    suspend fun all(): List<PendingAdjustment> = store.loadByScopePrefix(PendingSubmissionScopes.stockAdjustPrefix(tenantId))
        .sortedBy { it.createdAt }
        .mapNotNull { it.payloadJson?.let { json -> decodeOrNull<PendingAdjustment>(json) } }

    /** [outletId] kosong = outlet bawaan, yang baru diketahui dari server; cukup cocok produknya. */
    suspend fun find(productId: String, outletId: String?): PendingAdjustment? =
        all().firstOrNull { it.content.productId == productId && (outletId == null || it.content.outletId == outletId) }

    private val PendingAdjustment.scope: String
        get() = PendingSubmissionScopes.stockAdjust(tenantId, content.outletId, content.productId)
}

internal val PENDING_JSON = Json { ignoreUnknownKeys = true }

internal inline fun <reified T> decodeOrNull(text: String): T? =
    runCatching { PENDING_JSON.decodeFromString<T>(text) }.getOrNull()
