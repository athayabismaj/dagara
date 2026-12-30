package id.dagara.app.ui.kategorisatuan

import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.remote.UserFacingErrorMapper
import id.dagara.app.data.repository.RepositoryResult
import java.util.Locale

/** Hasil gagal simpan untuk lembar tambah/ubah. */
internal data class KategoriSatuanSaveFailure(
    val nameError: String? = null,
    val symbolError: String? = null,
    val alert: String? = null,
    /** Data sudah dihapus di server: lembar ditutup, baris dibuang, toast [notFoundToast]. */
    val notFoundToast: String? = null,
    /** Daftar lokal mungkin usang; muat ulang diam-diam. */
    val reloadList: Boolean = false,
)

internal sealed interface KategoriSatuanDeleteFailure {
    /** Server menolak karena masih dipakai (`RESOURCE_IN_USE`). */
    data object InUse : KategoriSatuanDeleteFailure

    /** Sudah tidak ada di server; dianggap hilang dari daftar. */
    data class NotFound(val toast: String) : KategoriSatuanDeleteFailure

    data class Message(val text: String) : KategoriSatuanDeleteFailure
}

/**
 * Memetakan jawaban gagal server ke tampilan halaman Kategori & satuan. Keputusan hanya dari
 * `error.code`, status HTTP, dan `Retry-After`, tidak pernah dari teks pesan.
 */
internal object KategoriSatuanErrorMapper {

    const val SAVE_CONNECTION = "Belum tersimpan. Periksa internet, lalu coba lagi."
    const val SAVE_GENERIC = "Belum tersimpan. Coba lagi sebentar lagi."
    const val SAVE_NOT_FOUND_IN_LIST = "Belum tersimpan. Coba simpan lagi."
    const val SAVE_UNKNOWN = "Belum pasti tersimpan. Periksa internet, lalu ketuk Periksa lagi."
    const val SAVE_INVALID = "Isinya belum sesuai. Periksa lagi lalu simpan."
    const val UNIT_DUPLICATE_UNKNOWN = "Nama atau singkatan ini sudah dipakai satuan lain."
    const val DELETE_CONNECTION = "Belum terhapus. Periksa internet, lalu coba lagi."
    const val DELETE_GENERIC = "Belum terhapus. Coba lagi sebentar lagi."
    const val DELETE_STILL_IN_LIST = "Belum terhapus. Coba hapus lagi."
    const val DELETE_UNKNOWN = "Belum pasti terhapus. Periksa internet, lalu ketuk Periksa lagi."
    const val LOAD_CONNECTION = "Periksa internet, lalu coba lagi."
    const val LOAD_GENERIC = "Coba lagi sebentar lagi."

    fun saveFailure(
        result: RepositoryResult<*>,
        tab: KategoriSatuanTab,
        name: String,
        symbol: String,
        others: List<KategoriSatuanItem>,
    ): KategoriSatuanSaveFailure {
        if (isConnectionFailure(result)) return KategoriSatuanSaveFailure(alert = SAVE_CONNECTION)
        val error = result as? RepositoryResult.Error ?: return KategoriSatuanSaveFailure(alert = SAVE_GENERIC)
        val code = error.normalizedCode()
        rateLimitMessage(error)?.let { return KategoriSatuanSaveFailure(alert = it) }
        return when {
            code == ApiErrorCodes.DUPLICATE_NAME -> duplicateFailure(tab, name, symbol, others)
            code == ApiErrorCodes.VALIDATION_ERROR || code == ApiErrorCodes.INVALID_REQUEST ||
                code == ApiErrorCodes.PAYLOAD_TOO_LARGE -> KategoriSatuanSaveFailure(alert = SAVE_INVALID)
            isNotFound(error) -> KategoriSatuanSaveFailure(notFoundToast = notFoundToast(tab))
            code == ApiErrorCodes.FORBIDDEN ->
                KategoriSatuanSaveFailure(alert = "Kamu tidak punya akses untuk mengubah ${tab.one}.")
            code == ApiErrorCodes.CONFLICT -> KategoriSatuanSaveFailure(alert = SAVE_GENERIC, reloadList = true)
            else -> KategoriSatuanSaveFailure(alert = SAVE_GENERIC)
        }
    }

    fun deleteFailure(result: RepositoryResult<*>, tab: KategoriSatuanTab): KategoriSatuanDeleteFailure {
        if (isConnectionFailure(result)) return KategoriSatuanDeleteFailure.Message(DELETE_CONNECTION)
        val error = result as? RepositoryResult.Error
            ?: return KategoriSatuanDeleteFailure.Message(DELETE_GENERIC)
        rateLimitMessage(error)?.let { return KategoriSatuanDeleteFailure.Message(it) }
        val code = error.normalizedCode()
        return when {
            code == ApiErrorCodes.RESOURCE_IN_USE -> KategoriSatuanDeleteFailure.InUse
            isNotFound(error) -> KategoriSatuanDeleteFailure.NotFound(notFoundToast(tab))
            code == ApiErrorCodes.FORBIDDEN ->
                KategoriSatuanDeleteFailure.Message("Kamu tidak punya akses untuk menghapus ${tab.one}.")
            else -> KategoriSatuanDeleteFailure.Message(DELETE_GENERIC)
        }
    }

    fun loadFailureMessage(result: RepositoryResult<*>, tab: KategoriSatuanTab): String {
        if (isConnectionFailure(result)) return LOAD_CONNECTION
        val error = result as? RepositoryResult.Error ?: return LOAD_GENERIC
        rateLimitMessage(error)?.let { return it }
        return if (error.normalizedCode() == ApiErrorCodes.FORBIDDEN) {
            "Kamu tidak punya akses untuk melihat ${tab.one}."
        } else {
            LOAD_GENERIC
        }
    }

    /**
     * Server memakai `DUPLICATE_NAME` untuk nama dan singkatan tanpa `details.field`. Kolom yang
     * bentrok dicari dari daftar yang sudah dimuat; bila tidak ketemu, pesan umum dan daftar dimuat ulang.
     */
    private fun duplicateFailure(
        tab: KategoriSatuanTab,
        name: String,
        symbol: String,
        others: List<KategoriSatuanItem>,
    ): KategoriSatuanSaveFailure {
        val nameKey = kategoriSatuanCompareKey(name)
        if (tab == KategoriSatuanTab.KATEGORI) {
            val known = others.any { kategoriSatuanCompareKey(it.name) == nameKey }
            return KategoriSatuanSaveFailure(nameError = "Kategori ini sudah ada.", reloadList = !known)
        }
        if (others.any { kategoriSatuanCompareKey(it.name) == nameKey }) {
            return KategoriSatuanSaveFailure(nameError = "Satuan ini sudah ada.")
        }
        val symbolKey = kategoriSatuanCompareKey(symbol)
        val owner = others.firstOrNull { it.symbol != null && kategoriSatuanCompareKey(it.symbol) == symbolKey }
        if (owner != null) {
            return KategoriSatuanSaveFailure(symbolError = "Singkatan ini sudah dipakai ${owner.name}.")
        }
        return KategoriSatuanSaveFailure(alert = UNIT_DUPLICATE_UNKNOWN, reloadList = true)
    }

    fun notFoundToast(tab: KategoriSatuanTab) = "${tab.cap} ini sudah dihapus."

    private fun isConnectionFailure(result: RepositoryResult<*>): Boolean =
        result is RepositoryResult.Exception || ServerUnavailabilityClassifier.isServerUnavailable(result)

    private fun isNotFound(error: RepositoryResult.Error): Boolean {
        val code = error.normalizedCode()
        return code == ApiErrorCodes.NOT_FOUND || code == ApiErrorCodes.CATEGORY_NOT_FOUND ||
            code == ApiErrorCodes.UNIT_NOT_FOUND || error.httpStatus == 404
    }

    private fun rateLimitMessage(error: RepositoryResult.Error): String? {
        val code = error.normalizedCode()
        if (error.httpStatus != 429 && code != ApiErrorCodes.RATE_LIMITED) return null
        val seconds = error.retryAfterSeconds ?: error.parsedError?.retryAfterSeconds
        val wait = seconds?.takeIf { it > 0L }?.let(UserFacingErrorMapper::formatRetryWaitDuration)
        return if (wait != null) {
            "Terlalu banyak percobaan. Tunggu $wait lalu coba lagi."
        } else {
            "Terlalu banyak percobaan. Tunggu sebentar lalu coba lagi."
        }
    }

    private fun RepositoryResult.Error.normalizedCode(): String = code.trim().uppercase(Locale.ROOT)
}
