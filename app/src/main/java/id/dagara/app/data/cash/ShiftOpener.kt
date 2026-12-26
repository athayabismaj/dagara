package id.dagara.app.data.cash

import id.dagara.app.data.local.cashsession.LocalCashSessionResult
import id.dagara.app.data.local.cashsession.LocalCashSessionService
import id.dagara.app.data.local.entity.LocalCashSessionEntity
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.remote.UserFacingErrorMapper
import id.dagara.app.data.repository.RepositoryResult
import java.math.BigDecimal

sealed interface OpenShiftResult {
    data class OnServer(val session: CashSession) : OpenShiftResult

    /** Kasir bisa langsung berjualan; shift dan penjualannya terkirim sendiri nanti. */
    data class OnPhone(val session: LocalCashSessionEntity, val isUnreachable: Boolean) : OpenShiftResult

    /** Tidak ada shift yang dibuat, baik di HP maupun di server. */
    data class Refused(val message: String) : OpenShiftResult
}

/**
 * Buka shift. Shift selalu ditulis ke HP dulu dengan satu identitas, lalu langsung dikirim. Bila jawabannya hilang, shift itu
 * tetap dipakai berjualan dan dikirim ulang dengan identitas yang sama, sehingga server mengenalinya sebagai shift yang sama.
 */
class ShiftOpener(
    private val finder: ActiveShiftFinder,
    private val shifts: LocalCashSessionService?,
    private val sendOpening: (suspend (shiftLocalId: Long) -> ShiftSendResult)?,
    /** Sebab HP ini belum boleh dipakai kasir; `null` bila boleh atau belum diketahui. */
    private val terminalProblem: suspend () -> String?,
) {
    suspend fun open(cashierId: String, startingCash: BigDecimal, isOffline: Boolean): OpenShiftResult {
        if (isOffline) return openOnPhone(cashierId, startingCash)
        terminalProblem()?.let { return OpenShiftResult.Refused(it) }
        when (val found = finder.find(cashierId)) {
            is ActiveShift.OnServer -> return continued(found.session)
            is ActiveShift.OnPhone -> return OpenShiftResult.OnPhone(found.session, isUnreachable = false)
            is ActiveShift.Unknown ->
                return if (found.isUnreachable()) openOnPhone(cashierId, startingCash) else OpenShiftResult.Refused(found.failure.messageText())
            ActiveShift.None -> Unit
        }
        val saved = when (val result = create(cashierId, startingCash)) {
            is LocalCashSessionResult.Success -> result.session
            is LocalCashSessionResult.Failed -> return OpenShiftResult.Refused(result.message)
        }
        // Penutupan shift sebelumnya harus sampai lebih dulu; antrean yang mengurutkannya.
        val send = sendOpening?.takeUnless { finder.hasOtherUnsentShift(cashierId, saved.localId) }
            ?: return OpenShiftResult.OnPhone(saved, isUnreachable = false)
        return when (val sent = send(saved.localId)) {
            ShiftSendResult.Sent -> confirmed(cashierId, saved)
            ShiftSendResult.OtherShiftOpen -> if (withdraw(saved)) takenElsewhere(cashierId) else OpenShiftResult.OnPhone(saved, false)
            is ShiftSendResult.NotSaved ->
                if (withdraw(saved)) OpenShiftResult.Refused(refusalText(sent)) else OpenShiftResult.OnPhone(saved, false)
            ShiftSendResult.Settled -> OpenShiftResult.OnPhone(saved, isUnreachable = false)
            ShiftSendResult.Unknown -> OpenShiftResult.OnPhone(saved, isUnreachable = true)
        }
    }

    private suspend fun openOnPhone(cashierId: String, startingCash: BigDecimal): OpenShiftResult {
        shifts?.openShiftOf(cashierId)?.let { return OpenShiftResult.OnPhone(it, isUnreachable = true) }
        return when (val result = create(cashierId, startingCash)) {
            is LocalCashSessionResult.Success -> OpenShiftResult.OnPhone(result.session, isUnreachable = true)
            is LocalCashSessionResult.Failed -> OpenShiftResult.Refused(result.message)
        }
    }

    private suspend fun create(cashierId: String, startingCash: BigDecimal): LocalCashSessionResult =
        shifts?.openLocalSession(cashierId, startingCash) ?: LocalCashSessionResult.Failed("Shift belum bisa dibuka di HP ini.")

    private suspend fun continued(session: CashSession): OpenShiftResult =
        if (finder.isOnOtherTerminal(session)) OpenShiftResult.Refused(shiftOnOtherTerminalMessage(session)) else OpenShiftResult.OnServer(session)

    private suspend fun confirmed(cashierId: String, saved: LocalCashSessionEntity): OpenShiftResult =
        when (val found = finder.find(cashierId)) {
            is ActiveShift.OnServer -> OpenShiftResult.OnServer(found.session)
            else -> OpenShiftResult.OnPhone(shifts?.openShiftOf(cashierId) ?: saved, isUnreachable = found is ActiveShift.Unknown)
        }

    /** Shift lain dibuka di antara pemeriksaan dan kiriman ini. */
    private suspend fun takenElsewhere(cashierId: String): OpenShiftResult = when (val found = finder.find(cashierId)) {
        is ActiveShift.OnServer -> continued(found.session)
        is ActiveShift.OnPhone -> OpenShiftResult.OnPhone(found.session, isUnreachable = false)
        else -> OpenShiftResult.Refused("Shift Anda masih terbuka di perangkat lain. Tutup dulu di sana.")
    }

    private suspend fun withdraw(shift: LocalCashSessionEntity): Boolean = shifts?.withdrawUnsentOpening(shift.localId) == true

    private fun ActiveShift.Unknown.isUnreachable() = ServerUnavailabilityClassifier.isServerUnavailable(failure)

    private fun refusalText(sent: ShiftSendResult.NotSaved): String =
        UserFacingErrorMapper.message(code = sent.code, backendMessage = sent.message)

    private fun RepositoryResult<*>.messageText(): String =
        (this as? RepositoryResult.Error)?.message ?: UserFacingErrorMapper.message()
}

fun shiftOnOtherTerminalMessage(session: CashSession): String {
    val number = session.sessionNumber?.takeIf(String::isNotBlank)?.let { "Shift $it" } ?: "Shift Anda"
    val terminal = session.terminalCode?.trim()?.takeIf(String::isNotEmpty)?.let { "perangkat $it" } ?: "perangkat lain"
    return "$number masih terbuka di $terminal. Tutup dulu di sana."
}
