package id.dagara.app.ui.transaksi.detail

import androidx.compose.runtime.Immutable
import id.dagara.app.data.model.PurchaseDetail
import id.dagara.app.data.model.PurchaseItemDetail
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.components.notifications.Notif
import id.dagara.app.ui.transaksi.purchaseRejectionMessage
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.math.BigDecimal

internal const val MIN_VOID_REASON = 5
internal const val MAX_VOID_REASON = 500

/** Alasan dan kunci yang sudah dikirim; tanpa harga dan nama supplier supaya aman tersimpan di perangkat. */
@Serializable
internal data class VoidAttempt(val reason: String, val key: String)

internal enum class VoidPhase {
    EDITING,
    SENDING,

    /** Tidak diketahui apakah server sudah membatalkan; alasan dikunci sampai dipastikan. */
    UNCONFIRMED,
    CHECKING,
}

/** Jumlah dalam satuan dasar. */
@Immutable
internal data class VoidShortage(val productId: String, val available: BigDecimal, val requested: BigDecimal)

internal sealed interface VoidError {
    data class General(val message: String) : VoidError
    data class StockShort(val items: List<VoidShortage>) : VoidError
    data class HasPayments(val paidAmount: BigDecimal?) : VoidError
    data object NotFound : VoidError

    /** Kuncinya sudah terpakai, jadi hanya notanya yang bisa menjawab apakah sudah dibatalkan. */
    data object CheckNote : VoidError
}

/** Stok dan HPP terbaru sesudah nota dibatalkan. */
@Immutable
internal data class StockAfterVoid(val quantity: BigDecimal, val unitName: String, val averageCost: Long?)

@Immutable
internal data class VoidPurchaseUiState(
    val isOpen: Boolean = false,
    val reason: String = "",
    val phase: VoidPhase = VoidPhase.EDITING,
    val error: VoidError? = null,
    val isOnline: Boolean = true,
    /** Nama satuan dasar barang yang stoknya kurang. */
    val baseUnits: Map<String, String> = emptyMap(),
    /** Nota ini baru saja dibatalkan dari layar ini. */
    val isJustVoided: Boolean = false,
    val result: PurchaseDetail? = null,
    val stockAfter: Map<String, StockAfterVoid> = emptyMap(),
    /** Nomor nota pengganti yang sudah tersimpan; nota ini tinggal dibatalkan. */
    val replacementNumber: String? = null,
    /** Pop up notif yang belum dikirim. */
    val notice: Notif? = null,
    /** Bertambah setiap kali isi nota perlu dimuat ulang. */
    val reloadCount: Int = 0,
) {
    val isBusy: Boolean get() = phase == VoidPhase.SENDING || phase == VoidPhase.CHECKING
    val isUnconfirmed: Boolean get() = phase == VoidPhase.UNCONFIRMED || phase == VoidPhase.CHECKING
    val canSubmit: Boolean get() = phase == VoidPhase.EDITING && reason.trim().length >= MIN_VOID_REASON
}

internal fun parseVoidError(error: RepositoryResult.Error): VoidError = when (error.code) {
    ApiErrorCodes.STOCK_INSUFFICIENT -> VoidError.StockShort(parseShortages(error.details))
    ApiErrorCodes.PURCHASE_HAS_SUPPLIER_PAYMENTS -> VoidError.HasPayments(error.details?.get("paidAmount").decimalOrNull())
    ApiErrorCodes.PURCHASE_NOT_FOUND, ApiErrorCodes.NOT_FOUND -> VoidError.NotFound
    ApiErrorCodes.STOCK_VERSION_CONFLICT ->
        VoidError.General("Stok baru saja berubah, jadi nota belum dibatalkan. Coba batalkan lagi.")
    ApiErrorCodes.IDEMPOTENCY_KEY_REUSED -> VoidError.CheckNote
    else -> VoidError.General(purchaseRejectionMessage(error, "Nota belum dibatalkan. Coba lagi."))
}

internal fun parseShortages(details: JsonObject?): List<VoidShortage> =
    (details?.get("items") as? JsonArray).orEmpty().mapNotNull { element ->
        val item = element as? JsonObject ?: return@mapNotNull null
        VoidShortage(
            productId = (item["productId"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null,
            available = item["available"].decimalOrNull() ?: BigDecimal.ZERO,
            requested = item["requested"].decimalOrNull() ?: return@mapNotNull null,
        )
    }

private fun JsonElement?.decimalOrNull(): BigDecimal? = (this as? JsonPrimitive)?.contentOrNull?.toBigDecimalOrNull()

/** Satu barang di hasil pembatalan; jumlahnya dalam satuan dasar. */
@Immutable
internal data class VoidedStock(val productId: String, val productName: String, val quantity: BigDecimal, val isRecounted: Boolean)

/** Akibat sebenarnya pada stok menurut server: ditarik penuh, atau tidak diubah karena sudah diopname. */
internal fun PurchaseDetail.voidedStocks(): List<VoidedStock> {
    val recounted = void?.recountedProducts.orEmpty().mapTo(mutableSetOf()) { it.productId }
    return items.groupBy(PurchaseItemDetail::productId).map { (productId, lines) ->
        VoidedStock(
            productId = productId,
            productName = lines.first().productName.ifBlank { "Produk" },
            quantity = lines.fold(BigDecimal.ZERO) { sum, line -> sum + (line.baseQty ?: (line.quantity * line.unitFactor)) },
            isRecounted = productId in recounted,
        )
    }
}

/** Satuan dasar bila nota ini sendiri memakainya. */
internal fun PurchaseDetail.baseUnitOf(productId: String): String? = items
    .firstOrNull { it.productId == productId && it.unitFactor.compareTo(BigDecimal.ONE) == 0 }
    ?.unitSymbol?.takeIf(String::isNotBlank)
