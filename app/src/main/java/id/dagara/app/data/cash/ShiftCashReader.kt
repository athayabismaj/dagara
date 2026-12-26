package id.dagara.app.data.cash

import id.dagara.app.data.local.cashsession.serverCopyAt
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.entity.LocalCashExpenseEntity
import id.dagara.app.data.local.entity.LocalCashSessionEntity
import id.dagara.app.data.local.entity.LocalTransactionEntity
import id.dagara.app.data.local.mapper.displaySessionNumber
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.ShiftCash
import id.dagara.app.data.model.ShiftEstimate
import id.dagara.app.data.model.UnsentShiftData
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
 */
class ShiftCashReader(private val database: TbTerminalDatabase) {
    private val copies = ShiftCopyStore(database.pendingSubmissionDao())

    /** [isServerCopyCurrent]: angka server baru saja diambil, bukan sisa dari terakhir kali online. */
    suspend fun read(localId: Long, isServerCopyCurrent: Boolean = false): PhoneShift? {
        val shift = database.cashSessionDao().getByLocalId(localId) ?: return null
        val sales = database.transactionDao().getByCashSession(localId).filter { it.syncStatus != SyncStatus.DISMISSED }
        val entries = database.cashExpenseDao().getByCashSession(localId).filter { it.syncStatus != SyncStatus.DISMISSED }
        val copy = copies.load(shift)
        val copiedAt = copy?.copiedAt ?: shift.serverCopyAt()
        val sinceCopy = phoneData(localId, sales, entries, copiedAt)
        val opening = ShiftCash(opening = shift.startingCash.toBigDecimal())
        val isOpen = shift.status.equals("OPEN", ignoreCase = true)
        // Kas seharusnya shift yang ditutup di HP dibekukan saat ditutup.
        val expected = (copy?.cash?.expected?.takeIf { isOpen } ?: shift.expectedCash?.toBigDecimal() ?: opening.expected)
            .add(if (isOpen) sinceCopy.cash.expected else BigDecimal.ZERO)
        val parts = when {
            copy != null -> Parts(copy.cash, copy.totalSales, copy.netCashSales, copy.nonCashSales, copy.transactionCount) + sinceCopy
            shift.wasOnlyOnPhone() -> Parts(opening, 0, 0, 0, 0) + phoneData(localId, sales, entries, copiedAt = null)
            else -> null
        }?.takeIf { it.cash.expected.compareTo(expected) == 0 }
        val unsent = UnsentShiftData(
            saleCount = sales.count { it.syncStatus.isUnsent },
            saleTotal = sales.filter { it.syncStatus.isUnsent }.sumOf { it.total.toBigDecimal() },
            cashInCount = entries.count { it.syncStatus.isUnsent && it.isCashIn },
            cashOutCount = entries.count { it.syncStatus.isUnsent && !it.isCashIn },
        )
        val isExact = if (isOpen) isServerCopyCurrent && sinceCopy.isEmpty else shift.syncStatus == SyncStatus.SYNCED
        val session = CashSession(
            id = shift.serverId ?: "LOCAL-$localId",
            userId = shift.cashierUserId,
            openedAt = shift.openedAt.toDeviceTime(),
            closedAt = shift.closedAt?.toDeviceTime(),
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
            estimate = if (isExact) null else ShiftEstimate(copiedAt, isServerCopyCurrent, unsent),
        )
        val hasPendingReviews = copy?.hasPendingReviews == true ||
            sales.any { it.syncStatus == SyncStatus.IN_REVIEW } || entries.any { it.syncStatus == SyncStatus.IN_REVIEW }
        return PhoneShift(session, sales, entries, hasPendingReviews)
    }

    /** Yang tersimpan di HP dan belum termasuk angka server pada [copiedAt]; `null` berarti semuanya. */
    private suspend fun phoneData(
        localId: Long,
        sales: List<LocalTransactionEntity>,
        entries: List<LocalCashExpenseEntity>,
        copiedAt: Long?,
    ): Parts {
        fun isNew(syncedAt: Long?) = copiedAt == null || syncedAt == null || syncedAt > copiedAt
        val newSales = sales.filter { isNew(it.syncedAt) && it.status.uppercase() !in CANCELLED_STATUSES }
        val cash = database.paymentDao().sumCashPaymentsAfter(localId, copiedAt ?: Long.MIN_VALUE).toBigDecimal()
        val newEntries = entries.filter { isNew(it.syncedAt) }
        return Parts(
            cash = ShiftCash(
                cashSales = cash,
                cashIn = newEntries.filter { it.isCashIn }.sumOf { it.amount.toBigDecimal() },
                cashOut = newEntries.filterNot { it.isCashIn }.sumOf { it.amount.toBigDecimal() },
            ),
            totalSales = newSales.sumOf { it.total.toBigDecimal() }.toLong(),
            netCashSales = cash.toLong(),
            nonCashSales = newSales.sumOf { it.paidAmount.toBigDecimal() }.subtract(cash).toLong(),
            transactionCount = newSales.size.toLong(),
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

/**
 * Seluruh isi shift ada di HP: belum dikenal server, atau baru saja dikirim dari HP. Baris yang disalin dari server oleh versi
 * lama tidak menyimpan nomor shiftnya, dan penjualan onlinenya tidak ada di HP.
 */
private fun LocalCashSessionEntity.wasOnlyOnPhone(): Boolean = serverId.isNullOrBlank() || !sessionNumber.isNullOrBlank()

/** Awalan kategori menandai kas masuk di HP; yang dikirim ke server tanpa awalan. */
val LocalCashExpenseEntity.isCashIn: Boolean
    get() = category.orEmpty().let { it.startsWith("CASH_IN", ignoreCase = true) || it.startsWith("KAS_MASUK", ignoreCase = true) }

/** Zona waktu HP, sama dengan waktu catatan yang datang dari server. */
internal fun Long.toDeviceTime(): String =
    Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toOffsetDateTime().toString()
