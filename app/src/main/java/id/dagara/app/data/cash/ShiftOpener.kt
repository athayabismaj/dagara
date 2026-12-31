package id.dagara.app.data.cash

import id.dagara.app.data.local.cashsession.LocalCashSessionResult
import id.dagara.app.data.local.cashsession.LocalCashSessionService
import id.dagara.app.data.local.entity.LocalCashSessionEntity
import id.dagara.app.data.hours.BusinessHours
import id.dagara.app.data.hours.ShopHours
import id.dagara.app.data.hours.toShopClosedRefusal
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.remote.UserFacingErrorMapper
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.v1.toCashSession
import id.dagara.app.data.sync.v1.SyncPayloads
import id.dagara.app.data.validation.wholeRupiahOrNull
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

sealed interface OpenShiftResult {
    data class OnServer(val session: CashSession) : OpenShiftResult

    /** Kasir bisa langsung berjualan; shift dan penjualannya terkirim sendiri nanti. */
    data class OnPhone(val session: LocalCashSessionEntity, val isUnreachable: Boolean) : OpenShiftResult

    /** Server menolak karena toko sedang tutup. Tidak ada shift yang dibuat. [nextOpenAt] `null`: belum ada jadwal buka. */
    data class ShopClosed(val nextOpenAt: Instant?) : OpenShiftResult

    /** Tidak ada shift yang dibuat, baik di HP maupun di server. */
    data class Refused(val message: String, val code: String? = null) : OpenShiftResult
}

/**
 * Buka shift. Shift selalu ditulis ke HP dulu dengan satu identitas, lalu langsung dikirim. Bila jawabannya hilang, shift itu
 * tetap dipakai berjualan dan dikirim ulang dengan identitas yang sama, sehingga server mengenalinya sebagai shift yang sama.
 *
 * Toko yang memakai jam buka lewat jalur lain: server ditanya lebih dulu, karena jalur sinkron tidak pernah menolak. Setelah
 * server menjawab toko tutup, shift tidak pernah dibuka di HP sebagai gantinya.
 */
class ShiftOpener(
    private val finder: ActiveShiftFinder,
    private val shifts: LocalCashSessionService?,
    private val sendOpening: (suspend (shiftLocalId: Long) -> ShiftSendResult)?,
    /** Sebab HP ini belum boleh dipakai kasir; `null` bila boleh atau belum diketahui. */
    private val terminalProblem: suspend () -> String?,
    /** `null`: jam buka toko tidak dipakai di sini. */
    private val hoursGate: HoursGate? = null,
    private val shopZone: () -> ZoneId = ZoneId::systemDefault,
) {
    class HoursGate(
        val hours: ShopHours,
        val openings: OnlineShiftOpenings,
        /** Mengirim isi antrean kasir ini, termasuk penutupan shift sebelumnya. */
        val sendQueue: suspend () -> Unit,
    )

    /** [managerApprovalId]: persetujuan PIN pemilik untuk membuka di luar jam buka. */
    suspend fun open(
        cashierId: String,
        startingCash: BigDecimal,
        isOffline: Boolean,
        managerApprovalId: String? = null,
    ): OpenShiftResult {
        if (isOffline) return openOnPhone(cashierId, startingCash)
        hoursGate?.let { gate ->
            val latest = gate.hours.latestIfEnabled()
            if (latest != null) return openWithinHours(gate, latest, cashierId, startingCash, managerApprovalId)
        }
        return openAndSend(cashierId, startingCash)
    }

    private suspend fun openAndSend(cashierId: String, startingCash: BigDecimal): OpenShiftResult {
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
                if (withdraw(saved)) OpenShiftResult.Refused(UserFacingErrorMapper.message(code = sent.code)) else OpenShiftResult.OnPhone(saved, false)
            ShiftSendResult.Settled -> OpenShiftResult.OnPhone(saved, isUnreachable = false)
            ShiftSendResult.Unknown -> OpenShiftResult.OnPhone(saved, isUnreachable = true)
        }
    }

    // region Toko yang memakai jam buka

    private suspend fun openWithinHours(
        gate: HoursGate,
        latest: ShopHours.Latest,
        cashierId: String,
        startingCash: BigDecimal,
        approvalId: String?,
    ): OpenShiftResult {
        if (!latest.isServerReachable) return openOnPhone(cashierId, startingCash)
        terminalProblem()?.let { return OpenShiftResult.Refused(it) }
        when (val found = finder.find(cashierId)) {
            is ActiveShift.OnServer -> {
                // Bisa jadi pembukaan yang jawabannya hilang tadi; server sudah menerimanya.
                gate.hours.forgetRefusal()
                return continued(found.session)
            }
            is ActiveShift.OnPhone -> return OpenShiftResult.OnPhone(found.session, isUnreachable = false)
            is ActiveShift.Unknown ->
                return if (found.isUnreachable()) openOnPhone(cashierId, startingCash) else OpenShiftResult.Refused(found.failure.messageText())
            ActiveShift.None -> Unit
        }
        // Selama penutupan shift sebelumnya belum sampai, server masih menganggap shift itu terbuka.
        if (finder.hasOtherUnsentShift(cashierId)) {
            gate.sendQueue()
            if (finder.hasOtherUnsentShift(cashierId)) return openBehindUnsentShift(gate, latest.hours, cashierId, startingCash, approvalId)
        }
        return openOnline(gate, cashierId, startingCash, approvalId)
    }

    /** Hanya pada jam buka: shift yang mengantre tidak melewati pemeriksaan jam di server. */
    private suspend fun openBehindUnsentShift(
        gate: HoursGate,
        hours: BusinessHours,
        cashierId: String,
        startingCash: BigDecimal,
        approvalId: String?,
    ): OpenShiftResult {
        val now = gate.hours.now()
        if (hours.allowsShiftOpenAt(now) || hours.activePermit?.isActiveAt(now) == true) {
            val opened = openOnPhone(cashierId, startingCash)
            return if (opened is OpenShiftResult.OnPhone) opened.copy(isUnreachable = false) else opened
        }
        if (approvalId != null) return OpenShiftResult.Refused("Penutupan shift sebelumnya belum terkirim. Coba lagi.")
        return OpenShiftResult.ShopClosed(hours.nextOpenAfter(now))
    }

    private suspend fun openOnline(gate: HoursGate, cashierId: String, startingCash: BigDecimal, approvalId: String?): OpenShiftResult {
        val cash = startingCash.wholeRupiahOrNull() ?: return OpenShiftResult.Refused("Modal awal harus rupiah bulat.")
        val opening = gate.openings.begin(cash, approvalId)
        var sent = gate.openings.send(opening)
        if (sent == OnlineOpenResult.Unknown) {
            when (val found = finder.find(cashierId)) {
                is ActiveShift.OnServer -> return accepted(gate, opening, found.session)
                // Pasti belum tersimpan atau masih di jalan: kunci yang sama tidak pernah menjadi shift kedua.
                ActiveShift.None -> sent = gate.openings.send(opening).takeUnless { it == OnlineOpenResult.NotSent } ?: sent
                is ActiveShift.OnPhone, is ActiveShift.Unknown -> Unit
            }
        }
        return when (val result = sent) {
            is OnlineOpenResult.Opened -> {
                val session = result.session.toCashSession(shopZone())
                finder.keep(session)
                accepted(gate, opening, session)
            }
            is OnlineOpenResult.Refused -> {
                gate.openings.forget(opening)
                refused(gate, cashierId, result.error)
            }
            OnlineOpenResult.NotSent -> {
                gate.openings.forget(opening)
                openOnPhone(cashierId, startingCash)
            }
            OnlineOpenResult.Unknown ->
                if (gate.hours.standingRefusal() != null) OpenShiftResult.Refused("Belum ada jawaban. Coba lagi.")
                else openOnPhone(cashierId, startingCash, opening.key)
        }
    }

    private suspend fun accepted(gate: HoursGate, opening: OnlineOpening, session: CashSession): OpenShiftResult {
        gate.openings.forget(opening)
        gate.hours.forgetRefusal()
        return continued(session)
    }

    private suspend fun refused(gate: HoursGate, cashierId: String, error: RepositoryResult.Error): OpenShiftResult =
        when (error.code.trim().uppercase(Locale.ROOT)) {
            ApiErrorCodes.OUTSIDE_BUSINESS_HOURS -> {
                val refusal = error.toShopClosedRefusal()
                gate.hours.rememberRefusal(refusal)
                OpenShiftResult.ShopClosed(refusal.nextOpenAt)
            }
            ApiErrorCodes.ACTIVE_CASH_SESSION_EXISTS -> takenElsewhere(cashierId)
            else -> OpenShiftResult.Refused(error.message, error.code)
        }

    // endregion

    private suspend fun openOnPhone(
        cashierId: String,
        startingCash: BigDecimal,
        clientGeneratedId: String = SyncPayloads.newClientGeneratedId(),
    ): OpenShiftResult {
        shifts?.openShiftOf(cashierId)?.let { return OpenShiftResult.OnPhone(it, isUnreachable = true) }
        hoursGate?.hours?.standingRefusal()?.let { return OpenShiftResult.ShopClosed(it.nextOpenAt) }
        return when (val result = create(cashierId, startingCash, clientGeneratedId)) {
            is LocalCashSessionResult.Success -> OpenShiftResult.OnPhone(result.session, isUnreachable = true)
            is LocalCashSessionResult.Failed -> OpenShiftResult.Refused(result.message)
        }
    }

    private suspend fun create(
        cashierId: String,
        startingCash: BigDecimal,
        clientGeneratedId: String = SyncPayloads.newClientGeneratedId(),
    ): LocalCashSessionResult =
        shifts?.openLocalSession(cashierId, startingCash, clientGeneratedId = clientGeneratedId) ?: LocalCashSessionResult.Failed("Shift belum bisa dibuka di HP ini.")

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
        else -> OpenShiftResult.Refused("Shift kamu masih terbuka di HP lain. Tutup dulu di sana.")
    }

    private suspend fun withdraw(shift: LocalCashSessionEntity): Boolean = shifts?.withdrawUnsentOpening(shift.localId) == true

    private fun ActiveShift.Unknown.isUnreachable() = ServerUnavailabilityClassifier.isServerUnavailable(failure)

    private fun RepositoryResult<*>.messageText(): String =
        (this as? RepositoryResult.Error)?.message ?: UserFacingErrorMapper.message()
}

fun shiftOnOtherTerminalMessage(session: CashSession): String {
    val number = session.sessionNumber?.takeIf(String::isNotBlank)?.let { "Shift $it" } ?: "Shift kamu"
    val terminal = session.terminalCode?.trim()?.takeIf(String::isNotEmpty)?.let { "perangkat $it" } ?: "perangkat lain"
    return "$number masih terbuka di $terminal. Tutup dulu di sana."
}
