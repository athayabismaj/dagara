package id.dagara.app.data.cash

import id.dagara.app.data.local.dao.PendingSubmissionDao
import id.dagara.app.data.local.database.PendingSubmissionScopes
import id.dagara.app.data.local.entity.LocalCashSessionEntity
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.ShiftCash
import id.dagara.app.data.model.cash
import id.dagara.app.data.model.isCashUncounted
import kotlinx.serialization.Serializable
import java.math.BigDecimal
import java.time.OffsetDateTime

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

/** Shift terakhir ditutup orang lain, misalnya pemilik lewat tutup paksa. */
@Serializable
data class ShiftClosedByOther(
    val shiftId: String,
    val shiftNumber: String? = null,
    val closedBy: String? = null,
    val closedAt: Long? = null,
    /** Uangnya belum dihitung, jadi selisih 0 bukan berarti kas cocok. */
    val isCashUncounted: Boolean = false,
)

/** Angka shift terbuka yang terakhir diambil dari server, dan siapa yang menutup shift terakhir bila bukan kasir sendiri. */
class ShiftCopyStore(dao: PendingSubmissionDao) {
    private val store = ShiftStateStore(dao)

    /** Shift yang sudah ditutup di server tidak butuh salinan lagi. */
    suspend fun save(shift: CashSession, copiedAt: Long, requestedAt: Long = copiedAt) {
        val isOpen = shift.status.equals("OPEN", ignoreCase = true)
        if (isOpen) store.delete(shift.userId, PendingSubmissionScopes.SHIFT_CLOSED_BY_OTHER) else rememberWhoClosed(shift, copiedAt)
        val cash = shift.cash
        if (cash == null || !isOpen) {
            store.delete(shift.userId, scope(shift.id))
            if (!isOpen) store.delete(shift.userId, PendingSubmissionScopes.SHIFT_ENTRIES_PREFIX + shift.id)
            return
        }
        val copy = ShiftCopy(
            copiedAt = copiedAt,
            opening = cash.opening.toLong(), cashSales = cash.cashSales.toLong(), receivable = cash.receivable.toLong(),
            cashIn = cash.cashIn.toLong(), cashOut = cash.cashOut.toLong(), returned = cash.returned.toLong(),
            totalSales = shift.totalSales?.toLong(), netCashSales = shift.netCashSales?.toLong(),
            nonCashSales = shift.totalNonCashSales?.toLong(), transactionCount = shift.transactionCount,
            hasPendingReviews = shift.hasPendingReviews, requestedAt = minOf(requestedAt, copiedAt),
        )
        store.save(shift.userId, scope(shift.id), copy, ShiftCopy.serializer(), copiedAt)
    }

    private suspend fun rememberWhoClosed(shift: CashSession, now: Long) {
        val closedBy = shift.closedByUserId?.takeIf(String::isNotBlank)
        if (closedBy == null || closedBy == shift.userId) return
        val notice = ShiftClosedByOther(
            shiftId = shift.id, shiftNumber = shift.sessionNumber, closedBy = shift.closedByName?.trim()?.takeIf(String::isNotEmpty),
            closedAt = shift.closedAt?.let { runCatching { OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull() },
            isCashUncounted = shift.isCashUncounted,
        )
        store.save(shift.userId, PendingSubmissionScopes.SHIFT_CLOSED_BY_OTHER, notice, ShiftClosedByOther.serializer(), now)
    }

    /** `null` untuk shift yang belum dikenal server dan shift dari versi aplikasi sebelum salinan ini ada. */
    suspend fun load(shift: LocalCashSessionEntity): ShiftCopy? {
        val serverId = shift.serverId?.takeIf(String::isNotBlank) ?: return null
        return store.load(shift.cashierUserId, scope(serverId), ShiftCopy.serializer())
    }

    suspend fun closedByOther(cashierUserId: String): ShiftClosedByOther? =
        store.load(cashierUserId, PendingSubmissionScopes.SHIFT_CLOSED_BY_OTHER, ShiftClosedByOther.serializer())

    private fun scope(shiftId: String) = PendingSubmissionScopes.SHIFT_COPY_PREFIX + shiftId
}
