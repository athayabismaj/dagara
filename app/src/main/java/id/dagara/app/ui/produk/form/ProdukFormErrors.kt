package id.dagara.app.ui.produk.form

import id.dagara.app.data.remote.UserFacingErrorMapper
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.produk.harga.ServerIssueField
import id.dagara.app.ui.produk.harga.ruleIssue
import id.dagara.app.ui.produk.shared.rejectionMessage
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Penolakan yang sudah pasti: [message] untuk pemberitahuan, [issues] untuk kolomnya. */
internal data class Rejection(
    val message: String,
    val issues: ServerIssues = ServerIssues(),
    val action: NoticeAction? = null,
)

internal val OFFLINE_REJECTION: String get() = "${UserFacingErrorMapper.unreachableMessage()} Isian tetap ada."
private const val FORBIDDEN_MESSAGE = "Akun ini tidak boleh mengubah produk."
private const val FALLBACK_MESSAGE = "Belum bisa disimpan. Coba lagi."

private val FIELD_BY_API_NAME = mapOf(
    "name" to FormField.NAME,
    "sku" to FormField.SKU,
    "categoryId" to FormField.CATEGORY,
    "baseUnitId" to FormField.UNIT,
    "secondaryUnitId" to FormField.SECOND_UNIT,
    "secondaryUnitFactor" to FormField.SECOND_FACTOR,
    "initialUnitCost" to FormField.COST,
    "cost" to FormField.COST,
    "priceRetail" to FormField.RETAIL,
    "priceContractor" to FormField.CONTRACTOR,
    "minStock" to FormField.MIN_STOCK,
)

private fun onField(field: FormField, message: String) =
    Rejection("Betulkan kolom yang ditandai merah.", ServerIssues(mapOf(field to message)))

/** Penolakan isi produk. Kolomnya ditentukan `error.code` dan `details`, bukan teks pesan. */
internal fun productRejection(error: RepositoryResult.Error): Rejection {
    val field = FIELD_BY_API_NAME[error.details?.get("field").text()]
    return when (error.code) {
        ApiErrorCodes.SKU_TAKEN -> onField(FormField.SKU, "SKU sudah dipakai produk lain.")
        ApiErrorCodes.SKU_BELONGS_TO_INACTIVE -> inactiveSku(error)
        ApiErrorCodes.BASE_UNIT_LOCKED -> onField(FormField.UNIT, UNIT_LOCKED_MESSAGE)
        ApiErrorCodes.CATEGORY_NOT_FOUND -> onField(FormField.CATEGORY, "Kategori ini sudah tidak ada. Pilih yang lain.")
        ApiErrorCodes.UNIT_NOT_FOUND -> onField(field ?: FormField.UNIT, "Satuan ini sudah tidak ada. Pilih yang lain.")
        ApiErrorCodes.PRICE_RULE_INVALID -> priceRule(error)
        else -> if (field != null) {
            onField(field, "Isi kolom ini tidak diterima. Periksa lagi.")
        } else {
            generalRejection(error)
        }
    }
}

internal const val UNIT_LOCKED_MESSAGE =
    "Satuan tidak bisa diganti karena produk sudah punya riwayat stok atau transaksi."

private fun inactiveSku(error: RepositoryResult.Error): Rejection {
    val id = error.details?.get("productId").text()
    val name = error.details?.get("name").text().orEmpty()
    val message = if (name.isEmpty()) "SKU ini milik produk nonaktif." else "SKU ini milik produk nonaktif \"$name\"."
    val rejection = onField(FormField.SKU, message)
    return if (id == null) rejection
    else rejection.copy(issues = rejection.issues.copy(inactiveProduct = InactiveProduct(id, name)))
}

private fun priceRule(error: RepositoryResult.Error): Rejection {
    val issue = ruleIssue(error)
    return when (issue?.field) {
        ServerIssueField.DISCOUNT -> Rejection("Betulkan kolom yang ditandai merah.", ServerIssues(price = issue))
        // Grosir tidak diubah lewat formulir ini.
        else -> Rejection("Harga ini bentrok dengan harga grosir. Atur lewat Edit harga.", action = NoticeAction.EDIT_PRICE)
    }
}

internal fun generalRejection(error: RepositoryResult.Error) =
    Rejection(rejectionMessage(error, FORBIDDEN_MESSAGE, FALLBACK_MESSAGE))

/** `null` bila kegagalan foto ini bukan jawaban yang dikenal. */
internal fun photoRejection(error: RepositoryResult.Error): Rejection? = when {
    error.code == ApiErrorCodes.INVALID_FILE_TYPE -> Rejection("Berkas ini bukan foto yang didukung. Pilih foto lain.")
    error.code == ApiErrorCodes.PAYLOAD_TOO_LARGE -> Rejection("Ukuran foto terlalu besar. Pilih foto lain.")
    error.code == ApiErrorCodes.FEATURE_DISABLED || error.code == ApiErrorCodes.SERVICE_UNAVAILABLE ->
        Rejection("Penyimpanan foto sedang tidak tersedia. Coba lagi nanti.")
    error.httpStatus == 500 -> Rejection("Foto belum tersimpan. Coba lagi.")
    else -> null
}

private fun JsonElement?.text(): String? = (this as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank)
