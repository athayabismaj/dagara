package id.dagara.app.ui.kategorisatuan

import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.produk.shared.SendStatus
import id.dagara.app.ui.produk.shared.sendStatus

/**
 * Server kategori dan satuan tidak mengenal kunci idempotensi. Bila jawaban simpan atau hapus hilang di jalan,
 * nasibnya diperiksa dari daftar terbaru sebelum pengguna boleh mengirim lagi.
 */
internal sealed interface KategoriSatuanSaveCheck {
    data class Saved(val item: KategoriSatuanItem) : KategoriSatuanSaveCheck

    data object NotSaved : KategoriSatuanSaveCheck

    /** Data yang diubah sudah tidak ada di server. */
    data object Gone : KategoriSatuanSaveCheck
}

/** `true` bila server mungkin sudah menjalankan permintaannya. */
internal fun kategoriSatuanOutcomeUnknown(result: RepositoryResult<*>): Boolean =
    result.sendStatus(isRecheck = false) == SendStatus.UNKNOWN

/** Percobaan ulang ditolak karena namanya sudah ada: bisa jadi milik kiriman pertama yang terlambat tersimpan. */
internal fun kategoriSatuanDuplicateAfterUnknown(form: KategoriSatuanFormState, result: RepositoryResult<*>): Boolean =
    form.sentBefore && (result as? RepositoryResult.Error)?.code == ApiErrorCodes.DUPLICATE_NAME

/** Mencari hasil simpan [form] di daftar terbaru dari server. */
internal fun kategoriSatuanCheckSaved(
    form: KategoriSatuanFormState,
    latest: List<KategoriSatuanItem>,
): KategoriSatuanSaveCheck {
    val name = normalizeKategoriSatuanText(form.name)
    val symbol = normalizeKategoriSatuanText(form.symbol)
    val editing = form.editing
    val candidate = if (editing != null) {
        latest.firstOrNull { it.id == editing.id } ?: return KategoriSatuanSaveCheck.Gone
    } else {
        latest.firstOrNull { it.name == name } ?: return KategoriSatuanSaveCheck.NotSaved
    }
    val same = candidate.name == name && (form.tab == KategoriSatuanTab.KATEGORI || candidate.symbol == symbol)
    return if (same) KategoriSatuanSaveCheck.Saved(candidate) else KategoriSatuanSaveCheck.NotSaved
}
