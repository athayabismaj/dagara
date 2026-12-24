package id.dagara.app.ui.produk.harga

import androidx.compose.runtime.Immutable
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.model.ProductCatalogDetail
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

internal enum class SavePhase {
    IDLE,
    SAVING,

    /** Jawaban server tidak pernah diterima: isian terkunci sampai statusnya pasti. */
    UNCONFIRMED,

    /** "Periksa lagi" sedang berjalan. */
    CHECKING,
}

@Immutable
internal data class PriceNotice(val title: String, val message: String, val offersReload: Boolean = false)

/** Kolom yang ditolak server. */
internal enum class ServerIssueField { DISCOUNT, TIER_MIN_QTY, TIER_PRICE }

@Immutable
internal data class ServerIssue(val field: ServerIssueField, val message: String, val tierIndex: Int = -1)

@Immutable
internal data class EditHargaUiState(
    val base: PriceBase? = null,
    val form: PriceForm? = null,
    val isLoading: Boolean = true,
    val loadError: String? = null,
    val isOnline: Boolean = true,
    val phase: SavePhase = SavePhase.IDLE,
    val notice: PriceNotice? = null,
    val serverIssue: ServerIssue? = null,
    /** Harga beli di server bergeser saat sedang diubah; ditulis di bawah kolomnya. */
    val costNote: String? = null,
    /** Data terbaru belum berhasil dimuat setelah bentrok; menyimpan pasti ditolak lagi. */
    val needsReload: Boolean = false,
    /** Terisi sekali setelah server memastikan harga tersimpan. */
    val savedMessage: String? = null,
) {
    val check: PriceFormCheck
        get() = if (base != null && form != null) checkPriceForm(form, base) else PriceFormCheck()

    /** Data yang tersimpan sekarang sudah melanggar aturan, sebelum pengguna mengubah apa pun. */
    val hasLegacyErrors: Boolean get() = base != null && checkPriceForm(base.form, base).hasErrors
    val changeCount: Int get() = if (base != null && form != null) countChanges(form, base) else 0
    val isEditable: Boolean get() = phase == SavePhase.IDLE
    val isBusy: Boolean get() = phase == SavePhase.SAVING || phase == SavePhase.CHECKING
    val canSave: Boolean
        get() = phase == SavePhase.IDLE && isOnline && !needsReload && serverIssue == null &&
            form != null && changeCount > 0 && check.isValid

    /** Status yang belum pasti tersimpan di perangkat, jadi layar boleh ditinggalkan. */
    val asksBeforeLeaving: Boolean
        get() = phase == SavePhase.IDLE && savedMessage == null && base != null && form != null && hasUnsavedInput(form, base)
}

/** Disimpan di perangkat sebelum permintaan dikirim, supaya layar terkunci lagi walau aplikasi ditutup. */
@Serializable
internal data class PendingPriceSave(val base: PriceBase, val form: PriceForm)

internal sealed interface SaveOutcome {
    data class Saved(val detail: ProductCatalogDetail) : SaveOutcome

    /** Permintaan tidak pernah sampai ke server. */
    data object NotSent : SaveOutcome

    /** Tidak diketahui apakah server sudah menyimpan. */
    data object Unknown : SaveOutcome

    /** Kunci ini sudah dipakai isi lain; isi yang tersimpan harus dibaca dari server. */
    data object KeyReused : SaveOutcome
    data object ProductChanged : SaveOutcome
    data object CostChanged : SaveOutcome
    data class RuleInvalid(val issue: ServerIssue) : SaveOutcome
    data class Rejected(val message: String) : SaveOutcome
}

private val NOT_SENT_CODES = setOf(
    ApiErrorCodes.NETWORK_UNAVAILABLE,
    ApiErrorCodes.CONNECT_TIMEOUT,
    ApiErrorCodes.CONNECTION_FAILED,
)
private val UNKNOWN_CODES = setOf(
    ApiErrorCodes.NETWORK_TIMEOUT,
    ApiErrorCodes.CONNECTION_INTERRUPTED,
    ApiErrorCodes.INVALID_RESPONSE,
    ApiErrorCodes.EMPTY_BODY,
    // Permintaan dengan kunci yang sama masih dikerjakan server.
    ApiErrorCodes.CONFLICT,
)

/** Ditolak sebelum server memeriksa kunci; tidak menjawab nasib permintaan sebelumnya. */
private val STATUS_BEFORE_KEY_CHECK = setOf(401, 403, 426, 429)

/**
 * [isRecheck] = kunci yang sama pernah dikirim dan jawabannya hilang. Saat itu hanya jawaban yang membuktikan nasib
 * permintaan pertama yang boleh membuka kunci isian.
 */
internal fun classifySave(result: RepositoryResult<ProductCatalogDetail>, isRecheck: Boolean): SaveOutcome {
    val error = when (result) {
        is RepositoryResult.Success -> return SaveOutcome.Saved(result.data)
        is RepositoryResult.Exception -> {
            val neverSent = ServerUnavailabilityClassifier.isDefinitelyUnprocessedServerUnavailable(result)
            return if (neverSent && !isRecheck) SaveOutcome.NotSent else SaveOutcome.Unknown
        }
        is RepositoryResult.Error -> result
    }
    val status = error.httpStatus
    return when {
        error.code in NOT_SENT_CODES -> if (isRecheck) SaveOutcome.Unknown else SaveOutcome.NotSent
        error.code in UNKNOWN_CODES || status == 408 || (status != null && status >= 500) -> SaveOutcome.Unknown
        isRecheck && status in STATUS_BEFORE_KEY_CHECK -> SaveOutcome.Unknown
        error.code == ApiErrorCodes.IDEMPOTENCY_KEY_REUSED -> SaveOutcome.KeyReused
        error.code == ApiErrorCodes.PRODUCT_CHANGED -> SaveOutcome.ProductChanged
        error.code == ApiErrorCodes.COST_CHANGED -> SaveOutcome.CostChanged
        error.code == ApiErrorCodes.PRICE_RULE_INVALID ->
            ruleIssue(error)?.let { SaveOutcome.RuleInvalid(it) } ?: SaveOutcome.Rejected(RULE_FALLBACK)
        else -> SaveOutcome.Rejected(rejectionMessage(error))
    }
}

private const val RULE_FALLBACK = "Harga grosir atau diskon belum sesuai aturan. Periksa lagi isinya."

private fun ruleIssue(error: RepositoryResult.Error): ServerIssue? {
    val rule = error.details?.get("rule").text()
    val tierIndex = (error.details?.get("tierIndex") as? JsonPrimitive)?.intOrNull ?: -1
    fun tier(field: ServerIssueField, message: String) = ServerIssue(field, message, tierIndex).takeIf { tierIndex >= 0 }
    return when (rule) {
        "TIER_MIN_QTY" -> tier(ServerIssueField.TIER_MIN_QTY, "Jumlah harus lebih dari 1 dan naik di tiap tingkat.")
        "TIER_PRICE_NOT_DESCENDING" -> tier(ServerIssueField.TIER_PRICE, "Harus lebih murah dari tingkat sebelumnya.")
        "TIER_NOT_BELOW_RETAIL" -> tier(ServerIssueField.TIER_PRICE, "Harus di bawah harga retail.")
        "DISCOUNT_RANGE" -> ServerIssue(ServerIssueField.DISCOUNT, "Diskon di luar batas yang diizinkan.")
        "DISCOUNT_NOT_BELOW_LOWEST_PRICE" ->
            ServerIssue(ServerIssueField.DISCOUNT, "Diskon harus di bawah harga terendah, termasuk harga grosir.")
        else -> null
    }
}

private fun JsonElement?.text(): String? = (this as? JsonPrimitive)?.contentOrNull

private fun rejectionMessage(error: RepositoryResult.Error): String = when {
    error.httpStatus == 429 -> error.retryAfterSeconds
        ?.let { "Terlalu banyak percobaan. Tunggu $it detik, lalu coba lagi." }
        ?: "Terlalu banyak percobaan. Tunggu sebentar, lalu coba lagi."
    error.code == ApiErrorCodes.PRODUCT_NOT_FOUND || error.code == ApiErrorCodes.NOT_FOUND ->
        "Produk ini sudah tidak ada. Kembali ke Daftar produk dan muat ulang."
    error.code == ApiErrorCodes.FORBIDDEN -> "Akun ini tidak boleh mengubah harga."
    else -> error.message.ifBlank { "Harga belum bisa disimpan. Coba lagi." }
}
