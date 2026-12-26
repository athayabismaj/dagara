package id.dagara.app.data.cash

import id.dagara.app.data.local.cashexpense.CashMovementType
import id.dagara.app.data.local.database.PendingSubmissionScopes
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.entity.LocalCashExpenseEntity
import id.dagara.app.data.local.entity.LocalCashSessionEntity
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.model.CashEntry
import id.dagara.app.data.repository.CashEntryRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.sync.v1.SentWindow
import id.dagara.app.data.sync.v1.SyncPayloads
import kotlinx.serialization.builtins.ListSerializer
import kotlin.math.abs

enum class ShiftActivityStatus { ON_SERVER, NOT_SENT, IN_REVIEW, CANCELLED }

/** Satu catatan di Aktivitas kas shift, dari server atau yang masih di HP. */
data class ShiftActivity(val key: String, val entry: CashEntry, val status: ShiftActivityStatus)

/** Kas masuk dan kas keluar satu shift: catatan server dan yang belum terkirim menjadi satu daftar tanpa kembar. */
class ShiftActivityReader(
    private val database: TbTerminalDatabase,
    private val repository: CashEntryRepository,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
) {
    private val store = ShiftStateStore(database.pendingSubmissionDao())

    /** Mengambil catatan terbaru dari server dan menyimpannya untuk saat offline. `false` bila gagal; yang lama tetap dipakai. */
    suspend fun refresh(shiftLocalId: Long): Boolean {
        val shift = database.cashSessionDao().getByLocalId(shiftLocalId) ?: return false
        val serverId = shift.serverId?.takeIf(String::isNotBlank) ?: return true
        val latest = (repository.entries(serverId) as? RepositoryResult.Success)?.data ?: return false
        store.save(shift.cashierUserId, scope(serverId), latest, ENTRIES, clockMillis())
        return true
    }

    /** Terbaru di atas. [uncertain]: catatan yang tampil sendiri sebagai "Belum pasti", jadi salinannya di server tidak ikut ditampilkan. */
    suspend fun read(shiftLocalId: Long, uncertain: UncertainCashEntry? = null): List<ShiftActivity> {
        val shift = database.cashSessionDao().getByLocalId(shiftLocalId) ?: return emptyList()
        val onServer = onServer(shift).toMutableList()
        val onPhone = database.cashExpenseDao().getByCashSession(shiftLocalId).filter { it.syncStatus != SyncStatus.DISMISSED }
        val sentIds = onPhone.mapNotNullTo(mutableSetOf()) { it.serverId?.takeIf(String::isNotBlank) }
        val listedIds = onServer.mapTo(mutableSetOf()) { it.id }
        val queue = database.syncQueueDao().getAllInCashSession(shiftLocalId)
            .filter { it.entityType in SyncEntityType.cashEntries }.associateBy { it.entityLocalId }

        val unlisted = onPhone.filter { it.serverId.isNullOrBlank() || it.serverId !in listedIds }.sortedBy { it.occurredAt }.filterNot { row ->
            // Jawabannya hilang, tetapi catatannya sudah ada di daftar server.
            val maybeSaved = row.serverId.isNullOrBlank() && queue[row.localId]?.let(SentWindow::since) != null
            maybeSaved && onServer.any { it.id !in sentIds && it.isSameAs(row) && sentIds.add(it.id) }
        }
        if (uncertain != null && uncertain.cancels == null && uncertain.shiftId == shift.serverId) {
            onServer.firstOrNull { it.id !in sentIds && it.isLikely(uncertain) }?.let(onServer::remove)
        }
        val rows = onServer.map { ShiftActivity(it.id, it, if (it.cancellation != null) ShiftActivityStatus.CANCELLED else ShiftActivityStatus.ON_SERVER) } +
            unlisted.map { ShiftActivity(it.serverId?.takeIf(String::isNotBlank) ?: "phone-${it.localId}", it.toEntry(), it.activityStatus) }
        return rows.sortedByDescending { it.entry.occurredAt }
    }

    private suspend fun onServer(shift: LocalCashSessionEntity): List<CashEntry> {
        val serverId = shift.serverId?.takeIf(String::isNotBlank) ?: return emptyList()
        return store.load(shift.cashierUserId, scope(serverId), ENTRIES).orEmpty()
    }

    private fun scope(serverId: String) = PendingSubmissionScopes.SHIFT_ENTRIES_PREFIX + serverId

    private companion object {
        val ENTRIES = ListSerializer(CashEntry.serializer())
        const val SAME_MOMENT_MILLIS = 1_000L

        /** Jam HP dan jam server bisa berbeda sebanyak ini. */
        const val CLOCK_DIFFERENCE_MILLIS = 5 * 60_000L

        fun CashEntry.isSameAs(row: LocalCashExpenseEntity) = type == row.movementType && amount == row.amount.toBigDecimal().toLong() &&
            category.equals(SyncPayloads.entryCategory(row.category), ignoreCase = true) && abs(occurredAt - row.occurredAt) < SAME_MOMENT_MILLIS

        fun CashEntry.isLikely(sent: UncertainCashEntry) = type == sent.type && amount == sent.amount &&
            category.equals(sent.category, ignoreCase = true) && occurredAt >= sent.sentAt - CLOCK_DIFFERENCE_MILLIS
    }
}

private val LocalCashExpenseEntity.movementType get() = if (isCashIn) CashMovementType.CASH_IN else CashMovementType.CASH_OUT

private val LocalCashExpenseEntity.activityStatus
    get() = when {
        syncStatus == SyncStatus.IN_REVIEW -> ShiftActivityStatus.IN_REVIEW
        serverId.isNullOrBlank() -> ShiftActivityStatus.NOT_SENT
        else -> ShiftActivityStatus.ON_SERVER
    }

private fun LocalCashExpenseEntity.toEntry(): CashEntry {
    val usedCategory = SyncPayloads.entryCategory(category)
    return CashEntry(
        id = serverId.orEmpty(), type = movementType, amount = amount.toBigDecimal().toLong(), category = usedCategory,
        note = description?.trim()?.takeUnless { it.equals(usedCategory, ignoreCase = true) }.orEmpty(), occurredAt = occurredAt,
    )
}
