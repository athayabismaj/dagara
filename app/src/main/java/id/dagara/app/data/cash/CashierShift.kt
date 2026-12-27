package id.dagara.app.data.cash

import id.dagara.app.data.local.cashsession.LocalCashSessionService
import id.dagara.app.data.model.expectedCash
import id.dagara.app.data.model.withFiguresOf
import java.math.BigDecimal

/** Shift kasir saat ini, untuk menjelaskan apa yang bisa dikoreksi. Keputusan akhirnya tetap di server. */
sealed interface CashierShift {
    /**
     * [serverId] `null` bila shiftnya belum dikenal server. [drawerCash] adalah perkiraan uang di laci, sama dengan di Kas shift;
     * `null` bila belum bisa dihitung.
     */
    data class Open(val serverId: String?, val drawerCash: BigDecimal?) : CashierShift
    data object None : CashierShift
    data object Unknown : CashierShift
}

class CashierShiftReader(
    private val finder: ActiveShiftFinder,
    private val shifts: LocalCashSessionService,
    private val cashierId: String,
) {
    suspend fun read(): CashierShift = when (val active = finder.find(cashierId)) {
        is ActiveShift.OnServer -> {
            val phone = active.local?.let { shifts.readShift(it.localId, isServerCopyCurrent = true) }
            val session = phone?.let { active.session.withFiguresOf(it.session) } ?: active.session
            CashierShift.Open(active.session.id, session.expectedCash.takeUnless { phone?.hasPendingReviews == true })
        }
        is ActiveShift.OnPhone -> {
            val phone = shifts.readShift(active.session.localId)
            CashierShift.Open(serverId = null, phone?.session?.expectedCash.takeUnless { phone?.hasPendingReviews == true })
        }
        ActiveShift.None -> CashierShift.None
        is ActiveShift.Unknown -> CashierShift.Unknown
    }
}
