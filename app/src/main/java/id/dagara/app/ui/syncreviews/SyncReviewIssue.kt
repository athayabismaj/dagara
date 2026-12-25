package id.dagara.app.ui.syncreviews

import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.v1.OwnerSyncReviewItem
import id.dagara.app.ui.transaksi.formatQtyClean
import id.dagara.app.ui.transaksi.purchaseWaitMessage
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Langkah lanjutan setelah server tidak mencatat keputusan pemilik. */
enum class SyncReviewIssueKind {
    /** Tidak ada jawaban pasti; keputusan terkunci sampai dicek. */
    UNCERTAIN,
    NEEDS_CUSTOMER,
    INVALID_NOTE,
    STOCK_SHORT,
    /** Penerimaan tidak mungkin berhasil; hanya "Jangan catat". */
    NOT_ACCEPTABLE,
    ALREADY_DECIDED,
    NOT_FOUND,
    /** Tidak tercatat, dan boleh dicoba lagi. */
    TRY_AGAIN,
}

data class SyncReviewStockShortage(val productId: String, val name: String, val available: String, val requested: String)

data class SyncReviewIssue(
    val kind: SyncReviewIssueKind,
    val message: String,
    val points: List<String> = emptyList(),
    val shortages: List<SyncReviewStockShortage> = emptyList(),
)

private const val NOT_DECIDED = "Belum ada yang tercatat."

internal val uncertainIssue = SyncReviewIssue(
    SyncReviewIssueKind.UNCERTAIN,
    "Belum pasti keputusanmu sudah sampai. Tekan Periksa lagi untuk melihat hasilnya. Data tidak akan tercatat dua kali.",
)

internal fun stillUncertainIssue(reason: String?) = uncertainIssue.copy(
    message = listOfNotNull(reason, "Belum bisa dipastikan. Coba Periksa lagi, atau tutup dan lihat lagi nanti di daftar ini.")
        .joinToString(" "),
)

/** Diputuskan dari status HTTP, `error.code`, dan `error.details`; teks pesan server tidak pernah ditafsirkan. */
internal fun syncReviewIssue(error: RepositoryResult.Error, review: OwnerSyncReviewItem): SyncReviewIssue {
    val status = error.httpStatus
    if (status == null || status == 408 || status !in 400..499) return uncertainIssue
    val details = error.details
    return when (error.code.trim()) {
        "SYNC_REVIEW_ALREADY_RESOLVED" -> SyncReviewIssue(
            SyncReviewIssueKind.ALREADY_DECIDED,
            "Data ini sudah diputuskan dari perangkat lain. Keputusanmu yang ini tidak dipakai.",
        )
        "SYNC_REVIEW_NOT_FOUND", "NOT_FOUND" -> SyncReviewIssue(
            SyncReviewIssueKind.NOT_FOUND,
            "Data ini sudah tidak ada di daftar.",
        )
        "SYNC_REVIEW_INPUT_REQUIRED" -> if ("customerId" in details.texts("requiredInput")) {
            SyncReviewIssue(SyncReviewIssueKind.NEEDS_CUSTOMER, "Pilih pelanggan untuk mencatat sisa tagihannya.")
        } else {
            tryAgain("Server meminta data tambahan. Perbarui aplikasi, lalu coba lagi.")
        }
        "CUSTOMER_NOT_FOUND" ->
            SyncReviewIssue(SyncReviewIssueKind.NEEDS_CUSTOMER, "Pelanggan itu tidak ditemukan. Pilih pelanggan lain.")
        "SYNC_REVIEW_NOT_ACCEPTABLE" -> SyncReviewIssue(
            SyncReviewIssueKind.NOT_ACCEPTABLE,
            "Data ini tidak bisa diterima. Salin isinya di bawah bila perlu dicatat manual, lalu pilih Jangan catat.",
            points = details.texts("problems") + details.missingProducts(),
        )
        "OFFLINE_STOCK_INSUFFICIENT", "STOCK_INSUFFICIENT" -> SyncReviewIssue(
            SyncReviewIssueKind.STOCK_SHORT,
            "Stok belum cukup. $NOT_DECIDED Sesuaikan stoknya, lalu terima lagi.",
            shortages = details.shortages(review),
        )
        "OFFLINE_DEPENDENCY_MISSING" -> tryAgain(
            "$NOT_DECIDED Buka shift untuk data ini belum diputuskan. Bila ada Buka shift di daftar, putuskan itu dulu. " +
                "Bila tidak ada, tunggu HP kasir mengirimnya. Setelah 24 jam data ini bisa diterima tanpa menunggu.",
        )
        "SESSION_ALREADY_CLOSED" -> SyncReviewIssue(
            SyncReviewIssueKind.NOT_ACCEPTABLE,
            "Shift ini sudah ditutup dan uangnya sudah dihitung, jadi hitungan ini tidak dipakai. Pilih Jangan catat.",
        )
        "TERMINAL_DEVICE_MISMATCH" -> SyncReviewIssue(
            SyncReviewIssueKind.NOT_ACCEPTABLE,
            "HP pengirim belum pernah memakai perangkat kasir itu, jadi datanya tidak bisa diterima. Pilih Jangan catat.",
        )
        "RECEIPT_NUMBER_CONFLICT", "CONFLICT" -> tryAgain("Ada data lain yang baru berubah. $NOT_DECIDED Coba terima lagi.")
        "VALIDATION_ERROR", "INVALID_REQUEST" ->
            SyncReviewIssue(SyncReviewIssueKind.INVALID_NOTE, "Server menolak isian ini. Periksa catatannya, lalu coba lagi.")
        else -> tryAgain(if (status == 429) purchaseWaitMessage(error) else error.message)
    }
}

private fun tryAgain(message: String) = SyncReviewIssue(SyncReviewIssueKind.TRY_AGAIN, message)

private fun JsonObject?.rows(key: String): List<JsonObject> = (this?.get(key) as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }

private fun JsonObject?.texts(key: String): List<String> =
    (this?.get(key) as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf(String::isNotEmpty) }

private fun JsonObject.text(key: String): String = (this[key] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()

private fun JsonObject?.missingProducts(): List<String> = rows("missingProducts").map { row ->
    "${row.text("productName").ifEmpty { "Barang tanpa nama" }} tidak ada di daftar produk"
}

private fun JsonObject?.shortages(review: OwnerSyncReviewItem): List<SyncReviewStockShortage> = rows("items").map { row ->
    val productId = row.text("productId")
    SyncReviewStockShortage(
        productId = productId,
        name = review.summary.sale?.items?.firstOrNull { it.productId == productId }?.name ?: "Barang tanpa nama",
        available = row.quantity("available"),
        requested = row.quantity("requested"),
    )
}

private fun JsonObject.quantity(key: String): String = text(key).toBigDecimalOrNull()?.let(::formatQtyClean) ?: "?"
