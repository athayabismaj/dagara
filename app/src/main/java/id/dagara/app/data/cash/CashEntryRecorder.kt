package id.dagara.app.data.cash

import id.dagara.app.data.local.cashexpense.CashMovementType
import id.dagara.app.data.local.cashexpense.LocalCashExpenseResult
import id.dagara.app.data.local.cashexpense.LocalCashExpenseService
import id.dagara.app.data.local.cashsession.LocalCashSessionService
import id.dagara.app.data.model.CashEntry
import id.dagara.app.data.remote.ApiErrorCodes
import java.math.BigDecimal

sealed interface CashEntryResult {
    data object OnServer : CashEntryResult

    /** Tercatat di HP dan terkirim sendiri. [isUnreachable]: server baru saja tidak terjangkau. */
    data class OnPhone(val isUnreachable: Boolean = false) : CashEntryResult
    data class Refused(val message: String, val code: String? = null) : CashEntryResult
    data class Uncertain(val entry: UncertainCashEntry, val message: String?) : CashEntryResult
}

/** Memilih jalur satu catatan kas: langsung ke server, atau antrean bila ada data shift ini yang harus sampai lebih dulu. */
class CashEntryRecorder(
    private val submitter: CashEntrySubmitter,
    private val entries: LocalCashExpenseService,
    private val shifts: LocalCashSessionService,
) {
    suspend fun uncertain(): UncertainCashEntry? = submitter.uncertain()

    suspend fun record(
        shiftLocalId: Long,
        type: CashMovementType,
        amount: Long,
        category: String,
        note: String,
        isOffline: Boolean,
    ): CashEntryResult {
        submitter.uncertain()?.let { return CashEntryResult.Uncertain(it, null) }
        val shift = shifts.readShift(shiftLocalId) ?: return CashEntryResult.Refused("Shift ini belum tersimpan di HP. Muat ulang halaman.")
        val serverId = shifts.find(shiftLocalId)?.serverId?.takeIf(String::isNotBlank)
        // Kas keluar yang mendahului penjualan tunai yang belum terkirim ditolak server: uang di lacinya dikira kurang.
        if (isOffline || serverId == null || shift.hasUnsentData) return onPhone(shiftLocalId, type, amount, category, note, isOffline)
        val sent = submitter.record(serverId, type, amount, category, note)
        return if (sent == CashEntrySendResult.NeverLeft) onPhone(shiftLocalId, type, amount, category, note, isUnreachable = true) else sent.toResult()
    }

    suspend fun cancel(shiftServerId: String, entry: CashEntry, reason: String): CashEntryResult =
        submitter.cancel(shiftServerId, entry, reason).toResult()

    /** Mengirim lagi catatan yang sama. Bila ternyata tidak pernah tersimpan dan shiftnya sudah ditutup, catatannya menyusul ke shift itu. */
    suspend fun checkAgain(entry: UncertainCashEntry): CashEntryResult = when (val result = submitter.checkAgain(entry)) {
        is CashEntrySendResult.ShiftClosed -> when (val saved = entries.addMissedEntry(entry)) {
            is LocalCashExpenseResult.Success -> {
                submitter.forget(entry)
                CashEntryResult.OnPhone()
            }
            is LocalCashExpenseResult.Failed -> CashEntryResult.Uncertain(entry, saved.message)
        }
        else -> result.toResult()
    }

    private suspend fun onPhone(
        shiftLocalId: Long, type: CashMovementType, amount: Long, category: String, note: String, isUnreachable: Boolean,
    ): CashEntryResult {
        val usedCategory = category.trim().ifEmpty { CashEntryCategories.OTHER }
        val saved = entries.addLocalCashMovement(
            shiftLocalId, type, BigDecimal.valueOf(amount), description = note.trim().ifEmpty { usedCategory }, category = usedCategory,
        )
        return when (saved) {
            is LocalCashExpenseResult.Success -> CashEntryResult.OnPhone(isUnreachable)
            is LocalCashExpenseResult.Failed ->
                CashEntryResult.Refused(saved.message, ApiErrorCodes.CASH_DRAWER_INSUFFICIENT.takeIf { saved.isDrawerShort })
        }
    }

    private fun CashEntrySendResult.toResult(): CashEntryResult = when (this) {
        CashEntrySendResult.Saved -> CashEntryResult.OnServer
        CashEntrySendResult.NeverLeft -> CashEntryResult.Refused("Belum dibatalkan. Coba lagi saat tersambung.", NOT_SENT)
        is CashEntrySendResult.Refused -> CashEntryResult.Refused(message, code)
        is CashEntrySendResult.ShiftClosed -> CashEntryResult.Refused("Shift sudah ditutup.", ApiErrorCodes.SESSION_NOT_OPEN)
        is CashEntrySendResult.Uncertain -> CashEntryResult.Uncertain(entry, message)
    }

    companion object {
        const val NOT_SENT = "NOT_SENT"
    }
}
