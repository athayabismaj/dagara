package id.dagara.app.data.cash

import id.dagara.app.data.local.cashsession.serverCopyAt
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.entity.LocalCashExpenseEntity
import id.dagara.app.data.local.entity.LocalCashSessionEntity
import id.dagara.app.data.local.entity.LocalTransactionEntity
import id.dagara.app.data.local.mapper.displaySessionNumber
import id.dagara.app.data.local.entity.SyncQueueEntity
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.ShiftCash
import id.dagara.app.data.model.ShiftEstimate
import id.dagara.app.data.model.UnsentShiftData
import id.dagara.app.data.sync.v1.SentWindow
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId

/** Satu shift menurut HP ini, beserta penjualan dan catatan kas yang tersimpan di HP. */
data class PhoneShift(
    val session: CashSession,
    val sales: List<LocalTransactionEntity>,
    val entries: List<LocalCashExpenseEntity>,
    /** Server melewati batas laci selama ada data shift ini yang ditinjau pemilik, jadi HP juga. */
    val hasPendingReviews: Boolean,
) {
    val hasUnsentData: Boolean get() = sales.any { it.syncStatus.isUnsent } || entries.any { it.syncStatus.isUnsent }
}

/**
 * Satu-satunya hitungan kas shift di HP: angka server terakhir ditambah data HP yang belum termasuk di dalamnya. Dipakai layar,
 * Rincian, slip, WhatsApp, tutup shift, dan batas laci, jadi angkanya tidak mungkin berbeda.
 *
 * Bila belum pasti apakah suatu data HP sudah termasuk angka server, kasnya tidak dihitung sama sekali ([ShiftEstimate.isMatching]);
 * [ShiftMatcher] yang memastikannya.
 */
class ShiftCashReader(private val database: TbTerminalDatabase, private val zone: () -> ZoneId = ZoneId::systemDefault) {
    private val copies = ShiftCopyStore(database.pendingSubmissionDao())

    /** [isServerCopyCurrent]: angka server baru saja diambil, bukan sisa dari terakhir kali online. */
    suspend fun read(localId: Long, isServerCopyCurrent: Boolean = false): PhoneShift? {
        val shift = database.cashSessionDao().getByLocalId(localId) ?: return null
        val sales = database.transactionDao().getByCashSession(localId).filter { it.syncStatus != SyncStatus.DISMISSED }
        val entries = database.cashExpenseDao().getByCashSession(localId).filter { it.syncStatus != SyncStatus.DISMISSED }
        val copy = copies.load(shift)
        val isWholeOnPhone = copy == null && shift.wasOnlyOnPhone()
        val copiedAt = copy?.copiedAt ?: shift.serverCopyAt()
        val window = copiedAt?.takeUnless { isWholeOnPhone }?.let { ServerCopyWindow(copy?.requestedAt ?: it, it) }
        val queue = queueOf(localId)
        val saleStates = sales.associateWith { window.stateOf(it.syncedAt, queue[SyncEntityType.TRANSACTION to it.localId], it.createdAt) }
        val entryStates = entries.associateWith { window.stateOf(it.syncedAt, queue[it.queueType to it.localId], it.createdAt) }
        val isOpen = shift.status.equals("OPEN", ignoreCase = true)
        val isMatching = if (isOpen) InServerCopy.UNKNOWN in saleStates.values + entryStates.values else shift.expectedCash == null
        val onPhone = phoneData(
            localId, saleStates.filterValues { it == InServerCopy.NO }.keys, entryStates.filterValues { it == InServerCopy.NO }.keys,
        )
        val opening = ShiftCash(opening = shift.startingCash.toBigDecimal())
        // Kas seharusnya shift yang ditutup di HP dibekukan saat ditutup.
        val base = when {
            isOpen && isWholeOnPhone -> opening.expected
            isOpen && copy != null -> copy.cash.expected
            else -> shift.expectedCash?.toBigDecimal() ?: opening.expected
        }
        val expected = if (isMatching) null else base.add(if (isOpen) onPhone.cash.expected else BigDecimal.ZERO)
        val parts = when {
            copy != null -> Parts(copy.cash, copy.totalSales, copy.netCashSales, copy.nonCashSales, copy.transactionCount) + onPhone
            isWholeOnPhone -> Parts(opening, 0, 0, 0, 0) + onPhone
            else -> null
        }?.takeIf { expected != null && it.cash.expected.compareTo(expected) == 0 }
        val unsent = UnsentShiftData(
            saleCount = sales.count { it.syncStatus.isUnsent },
            saleTotal = sales.filter { it.syncStatus.isUnsent }.sumOf { it.total.toBigDecimal() },
            cashInCount = entries.count { it.syncStatus.isUnsent && it.isCashIn },
            cashOutCount = entries.count { it.syncStatus.isUnsent && !it.isCashIn },
        )
        val isExact = !isMatching && if (isOpen) isServerCopyCurrent && onPhone.isEmpty else shift.syncStatus == SyncStatus.SYNCED
        val session = CashSession(
            id = shift.serverId ?: "LOCAL-$localId",
            userId = shift.cashierUserId,
            openedAt = shift.openedAt.toShiftTime(zone()),
            closedAt = shift.closedAt?.toShiftTime(zone()),
            openingCash = opening.opening,
            closingCash = shift.actualCash?.toBigDecimal(),
            systemCash = expected,
            difference = shift.difference?.toBigDecimal(),
            totalExpenses = parts?.cash?.cashOut ?: BigDecimal.ZERO,
            totalReceivableCash = parts?.cash?.receivable ?: BigDecimal.ZERO,
            totalManualCashIn = parts?.cash?.cashIn ?: BigDecimal.ZERO,
            totalCashSales = parts?.cash?.cashSales ?: BigDecimal.ZERO,
            totalCashOutReversal = parts?.cash?.returned ?: BigDecimal.ZERO,
            notes = shift.closingNote?.takeIf(String::isNotBlank) ?: shift.openingNote,
            status = shift.status,
            sessionNumber = shift.displaySessionNumber(),
            transactionCount = parts?.transactionCount,
            totalSales = parts?.totalSales?.toBigDecimal(),
            netCashSales = parts?.netCashSales?.toBigDecimal(),
            totalNonCashSales = parts?.nonCashSales?.toBigDecimal(),
            hasPendingReviews = copy?.hasPendingReviews == true,
            estimate = if (isExact) null else ShiftEstimate(copiedAt, isServerCopyCurrent, unsent, isMatching),
        )
        val hasPendingReviews = copy?.hasPendingReviews == true ||
            sales.any { it.syncStatus == SyncStatus.IN_REVIEW } || entries.any { it.syncStatus == SyncStatus.IN_REVIEW }
        return PhoneShift(session, sales, entries, hasPendingReviews)
    }

    /** Antrean data yang belum pasti sudah termasuk angka server atau belum. */
    suspend fun unsure(localId: Long): List<SyncQueueEntity> {
        val shift = database.cashSessionDao().getByLocalId(localId) ?: return emptyList()
        val copy = copies.load(shift)
        if (copy == null && shift.wasOnlyOnPhone()) return emptyList()
        val copiedAt = copy?.copiedAt ?: shift.serverCopyAt() ?: return emptyList()
        val window = ServerCopyWindow(copy?.requestedAt ?: copiedAt, copiedAt)
        return database.syncQueueDao().getAllInCashSession(localId).filter {
            it.status != SyncStatus.DISMISSED && window.stateOf(it.syncedAt, it, it.createdAt) == InServerCopy.UNKNOWN
        }
    }

    private suspend fun queueOf(localId: Long): Map<Pair<SyncEntityType, Long>, SyncQueueEntity> =
        database.syncQueueDao().getAllInCashSession(localId).associateBy { it.entityType to it.entityLocalId }

    private suspend fun phoneData(localId: Long, sales: Set<LocalTransactionEntity>, entries: Set<LocalCashExpenseEntity>): Parts {
        val counted = sales.filter { it.status.uppercase() !in CANCELLED_STATUSES }
        val ids = counted.mapTo(mutableSetOf()) { it.localId }
        val cash = database.paymentDao().getCashPerSale(localId).filter { it.transactionLocalId in ids }.sumOf { it.amount.toBigDecimal() }
        return Parts(
            cash = ShiftCash(
                cashSales = cash,
                cashIn = entries.filter { it.isCashIn }.sumOf { it.amount.toBigDecimal() },
                cashOut = entries.filterNot { it.isCashIn }.sumOf { it.amount.toBigDecimal() },
            ),
            totalSales = counted.sumOf { it.total.toBigDecimal() }.toLong(),
            netCashSales = cash.toLong(),
            nonCashSales = counted.sumOf { it.paidAmount.toBigDecimal() }.subtract(cash).toLong(),
            transactionCount = counted.size.toLong(),
        )
    }

    private data class Parts(
        val cash: ShiftCash,
        val totalSales: Long?,
        val netCashSales: Long?,
        val nonCashSales: Long?,
        val transactionCount: Long?,
    ) {
        val isEmpty: Boolean get() = transactionCount == 0L && listOf(cash.cashSales, cash.cashIn, cash.cashOut).all { it.signum() == 0 }

        operator fun plus(other: Parts) = Parts(
            cash + other.cash,
            totalSales?.plus(other.totalSales ?: 0),
            netCashSales?.plus(other.netCashSales ?: 0),
            nonCashSales?.plus(other.nonCashSales ?: 0),
            transactionCount?.plus(other.transactionCount ?: 0),
        )
    }

    private companion object {
        val CANCELLED_STATUSES = setOf("VOIDED", "VOID", "REFUNDED", "REFUND")
    }
}

private enum class InServerCopy { YES, NO, UNKNOWN }

/** Angka server dihitung di suatu saat antara permintaan dan jawabannya. */
private class ServerCopyWindow(val requestedAt: Long, val receivedAt: Long)

/** `null`: belum ada angka server, jadi semua data hanya ada di HP. */
private fun ServerCopyWindow?.stateOf(syncedAt: Long?, queued: SyncQueueEntity?, createdAt: Long): InServerCopy {
    if (this == null) return InServerCopy.NO
    if (syncedAt != null && syncedAt <= requestedAt) return InServerCopy.YES
    // Tanpa baris antrean hanya untuk data yang sudah lama terkirim.
    val sentSince = if (queued != null) SentWindow.since(queued) else createdAt.takeIf { syncedAt != null }
    return if (sentSince == null || sentSince >= receivedAt) InServerCopy.NO else InServerCopy.UNKNOWN
}

private val LocalCashExpenseEntity.queueType get() = if (isCashIn) SyncEntityType.CASH_IN else SyncEntityType.CASH_EXPENSE

/**
 * Seluruh isi shift ada di HP: belum dikenal server, atau baru saja dikirim dari HP. Baris yang disalin dari server oleh versi
 * lama tidak menyimpan nomor shiftnya, dan penjualan onlinenya tidak ada di HP.
 */
private fun LocalCashSessionEntity.wasOnlyOnPhone(): Boolean = serverId.isNullOrBlank() || !sessionNumber.isNullOrBlank()

/** Awalan kategori menandai kas masuk di HP; yang dikirim ke server tanpa awalan. */
val LocalCashExpenseEntity.isCashIn: Boolean
    get() = category.orEmpty().let { it.startsWith("CASH_IN", ignoreCase = true) || it.startsWith("KAS_MASUK", ignoreCase = true) }

/** Bentuknya sama dengan waktu shift yang datang dari server. */
internal fun Long.toShiftTime(zone: ZoneId): String = Instant.ofEpochMilli(this).atZone(zone).toOffsetDateTime().toString()
