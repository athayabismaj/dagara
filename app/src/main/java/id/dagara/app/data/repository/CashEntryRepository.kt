package id.dagara.app.data.repository

import id.dagara.app.data.local.cashexpense.CashMovementType
import id.dagara.app.data.model.CashEntry

/** Catatan kas shift kasir di server. Kunci dan isinya dijaga pemanggil, lihat `CashEntrySubmitter`. */
interface CashEntryRepository {
    suspend fun record(
        shiftId: String,
        type: CashMovementType,
        idempotencyKey: String,
        amount: Long,
        category: String,
        description: String,
    ): RepositoryResult<CashEntry>

    suspend fun cancel(shiftId: String, type: CashMovementType, entryId: String, idempotencyKey: String, reason: String): RepositoryResult<CashEntry>

    /** Kas masuk dan kas keluar, termasuk yang dibatalkan. Gagal bila salah satunya gagal, supaya daftarnya tidak tampil sebagian. */
    suspend fun entries(shiftId: String): RepositoryResult<List<CashEntry>>
}
