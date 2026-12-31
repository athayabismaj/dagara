package id.dagara.app.data.cash

import id.dagara.app.data.local.database.CashSessionLocalDataSource
import id.dagara.app.data.local.entity.LocalCashSessionEntity
import id.dagara.app.data.local.mapper.hasUnsyncedLocalChanges
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.sync.runSuspendCatching
import java.io.IOException

/** Shift kasir yang sedang terbuka. */
sealed interface ActiveShift {
    data class OnServer(val session: CashSession, val local: LocalCashSessionEntity?) : ActiveShift

    /** Dibuka di HP ini dan belum dikenal server; penjualannya disimpan di HP dulu. */
    data class OnPhone(val session: LocalCashSessionEntity) : ActiveShift
    data object None : ActiveShift

    /** Belum diketahui: server tidak menjawab dengan pasti. */
    data class Unknown(val failure: RepositoryResult<*>) : ActiveShift
}

/**
 * Satu cara mencari shift aktif untuk Kas shift dan Kasir. Shift yang dibuka di HP dikirim dulu sebelum bertanya ke server,
 * supaya shift yang jawabannya pernah hilang dikenali sebagai shift yang sama dan tidak tersalin menjadi dua baris.
 */
class ActiveShiftFinder(
    private val repository: CashReconciliationRepository,
    private val sessions: CashSessionLocalDataSource?,
    private val sendOpening: (suspend (shiftLocalId: Long) -> ShiftSendResult)?,
    private val localTerminalCode: suspend () -> String?,
    /** Shift dari versi lama bisa tersimpan dengan nama kasir, bukan id-nya. */
    private val cashierName: String? = null,
) {
    suspend fun find(cashierId: String?): ActiveShift {
        var isSendingUnknown = false
        val owners = setOfNotNull(cashierId?.trim(), cashierName?.trim()).filterTo(mutableSetOf(), String::isNotEmpty)
        for (shift in unsentShifts(owners)) {
            when (sendOpening?.invoke(shift.localId) ?: ShiftSendResult.Unknown) {
                ShiftSendResult.Sent, ShiftSendResult.Settled -> Unit
                ShiftSendResult.OtherShiftOpen, is ShiftSendResult.NotSaved -> break
                ShiftSendResult.Unknown -> { isSendingUnknown = true; break }
            }
        }
        val onPhone = unsentShifts(owners).lastOrNull { it.status.equals(OPEN, ignoreCase = true) }?.let(ActiveShift::OnPhone)
        // Shift terbuka di server bisa jadi shift ini sendiri, jadi server tidak ditanya sebelum pasti.
        if (isSendingUnknown) return onPhone ?: ActiveShift.Unknown(RepositoryResult.Exception(IOException("shift belum terkirim")))
        val askedAt = sessions?.now() ?: 0L
        val active = repository.getActiveSession()
        if (active !is RepositoryResult.Success) return ActiveShift.Unknown(active)
        val session = active.data
        if (session == null) {
            copyShiftClosedElsewhere(cashierId)
            runSuspendCatching { sessions?.reconcileNoActiveRemoteSession(cashierId) }
            return onPhone ?: ActiveShift.None
        }
        val local = runSuspendCatching { sessions?.mirrorRemoteSession(session, askedAt) }.getOrNull()
        val isClosedOnPhone = local != null && local.hasUnsyncedLocalChanges() && !local.status.equals(OPEN, ignoreCase = true)
        if (isClosedOnPhone) return onPhone ?: ActiveShift.None
        return if (onPhone != null && isOnOtherTerminal(session)) onPhone else ActiveShift.OnServer(session, local)
    }

    /** Shift yang baru saja dibuka server disalin ke HP dari jawabannya, supaya langsung bisa dipakai walau internet putus lagi. */
    suspend fun keep(session: CashSession) {
        runSuspendCatching { sessions?.mirrorRemoteSession(session, sessions.now()) }
    }

    /** Shift yang ditutup pemilik atau HP lain: hasil hitungannya dari server, bukan tebakan HP ini. */
    private suspend fun copyShiftClosedElsewhere(cashierId: String?) {
        val shiftId = runSuspendCatching { sessions?.getLatestOpenMirroredSession(cashierId) }.getOrNull()?.serverId ?: return
        val askedAt = sessions?.now() ?: return
        val closed = (repository.getSessionById(shiftId) as? RepositoryResult.Success)?.data ?: return
        runSuspendCatching { sessions.mirrorRemoteSession(closed, askedAt) }
    }

    suspend fun isOnOtherTerminal(session: CashSession): Boolean {
        val here = localTerminalCode()?.trim()
        val there = session.terminalCode?.trim()
        return !here.isNullOrEmpty() && !there.isNullOrEmpty() && here != there
    }

    /** Shift yang ditutup di HP ini tetapi penutupannya belum sampai; shift baru harus antre di belakangnya. */
    suspend fun hasOtherUnsentShift(cashierId: String, exceptLocalId: Long = 0L): Boolean =
        runSuspendCatching { sessions?.hasOtherQueuedSession(cashierId, exceptLocalId) }.getOrNull() == true

    /** Dari yang paling lama dibuka. */
    private suspend fun unsentShifts(owners: Set<String>): List<LocalCashSessionEntity> =
        runSuspendCatching { sessions?.getUnsyncedOfflineSessions() }.getOrNull().orEmpty().filter { it.cashierUserId in owners }

    private companion object {
        const val OPEN = "OPEN"
    }
}
