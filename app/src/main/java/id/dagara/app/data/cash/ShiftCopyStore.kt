package id.dagara.app.data.cash

import id.dagara.app.data.local.dao.PendingSubmissionDao
import id.dagara.app.data.local.database.PendingSubmissionRecord
import id.dagara.app.data.local.database.PendingSubmissionScopes
import id.dagara.app.data.local.database.PendingSubmissionStatus
import id.dagara.app.data.local.entity.LocalCashSessionEntity
import id.dagara.app.data.local.entity.PendingSubmissionEntity
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.ShiftCash
import id.dagara.app.data.model.cash
import id.dagara.app.data.sync.runSuspendCatching
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.math.BigDecimal

/** Angka satu shift yang terakhir diambil dari server, lengkap dengan rinciannya. */
@Serializable
data class ShiftCopy(
    /** Saat angkanya diterima. */
    val copiedAt: Long,
    val opening: Long,
    val cashSales: Long,
    val receivable: Long,
    val cashIn: Long,
    val cashOut: Long,
    val returned: Long,
    val totalSales: Long? = null,
    val netCashSales: Long? = null,
    val nonCashSales: Long? = null,
    val transactionCount: Long? = null,
    val hasPendingReviews: Boolean = false,
    /** Saat angkanya diminta. Yang tersimpan di server di antara keduanya belum tentu ikut terhitung. */
    val requestedAt: Long = copiedAt,
) {
    val cash: ShiftCash
        get() = ShiftCash(
            BigDecimal.valueOf(opening), BigDecimal.valueOf(cashSales), BigDecimal.valueOf(receivable),
            BigDecimal.valueOf(cashIn), BigDecimal.valueOf(cashOut), BigDecimal.valueOf(returned),
        )
}

/**
 * Disimpan sebagai catatan layar di `pending_submissions`, karena menambah kolom berarti menaikkan versi database dan itu
 * menghapus antrean yang belum terkirim. Bukan kiriman, jadi tidak dihitung sebagai data yang belum terkirim.
 */
class ShiftCopyStore(private val dao: PendingSubmissionDao) {
    /** Shift yang sudah ditutup di server tidak butuh salinan lagi. */
    suspend fun save(shift: CashSession, copiedAt: Long, requestedAt: Long = copiedAt) {
        val cash = shift.cash
        if (cash == null || !shift.status.equals("OPEN", ignoreCase = true)) return dao.delete(shift.userId, scope(shift.id))
        val copy = ShiftCopy(
            copiedAt = copiedAt,
            opening = cash.opening.toLong(), cashSales = cash.cashSales.toLong(), receivable = cash.receivable.toLong(),
            cashIn = cash.cashIn.toLong(), cashOut = cash.cashOut.toLong(), returned = cash.returned.toLong(),
            totalSales = shift.totalSales?.toLong(), netCashSales = shift.netCashSales?.toLong(),
            nonCashSales = shift.totalNonCashSales?.toLong(), transactionCount = shift.transactionCount,
            hasPendingReviews = shift.hasPendingReviews, requestedAt = minOf(requestedAt, copiedAt),
        )
        dao.upsert(
            PendingSubmissionEntity(
                ownerUserId = shift.userId, scope = scope(shift.id), idempotencyKey = shift.id, intentJson = shift.id,
                payloadJson = json.encodeToString(copy), status = PendingSubmissionStatus.IN_FLIGHT.name,
                schemaVersion = PendingSubmissionRecord.CURRENT_SCHEMA_VERSION, createdAt = copiedAt, updatedAt = copiedAt,
            )
        )
    }

    /** `null` untuk shift yang belum dikenal server dan shift dari versi aplikasi sebelum salinan ini ada. */
    suspend fun load(shift: LocalCashSessionEntity): ShiftCopy? {
        val serverId = shift.serverId?.takeIf(String::isNotBlank) ?: return null
        val raw = dao.get(shift.cashierUserId, scope(serverId))?.payloadJson ?: return null
        return runSuspendCatching { json.decodeFromString<ShiftCopy>(raw) }.getOrNull()
    }

    private fun scope(shiftId: String) = PendingSubmissionScopes.SHIFT_COPY_PREFIX + shiftId

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}
