package id.dagara.app.ui.piutang.batal

import androidx.compose.runtime.Immutable
import id.dagara.app.data.model.BatchReversalBlockerItem
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.ReceivablePaymentHistory
import id.dagara.app.data.model.expectedCash
import id.dagara.app.data.payments.UncertainInstallmentCancellation

/** Lembar "Batalkan pembayaran?" untuk satu pembayaran piutang. */
@Immutable
data class InstallmentCancelState(
    val target: ReceivablePaymentHistory,
    /** Pilihan "Uang diambil dari"; `null` bila uangnya bukan tunai. */
    val cash: CashSourceState? = null,
    val isSubmitting: Boolean = false,
    val error: String? = null,
    val blockers: List<BatchReversalBlockerItem> = emptyList(),
    /** Terisi selama jawaban kiriman sebelumnya belum pasti. Isinya tidak bisa diubah. */
    val uncertain: UncertainInstallmentCancellation? = null,
) {
    val isReady: Boolean get() = uncertain != null || cash == null || cash.selected != null
}

sealed interface CashSource {
    data class Drawer(val sessionId: String) : CashSource
    data object Outside : CashSource
}

@Immutable
data class OpenDrawer(val sessionId: String, val cashierName: String, val place: String, val available: Long) {
    fun shortfall(amount: Long): Long = (amount - available).coerceAtLeast(0L)
}

@Immutable
data class CashSourceState(
    val amount: Long,
    val receivedInSessionId: String?,
    /** Tunai yang dulu diterima pemilik: tidak pernah masuk laci mana pun. */
    val wasOutside: Boolean = false,
    val isLoading: Boolean = true,
    val loadError: String? = null,
    val drawers: List<OpenDrawer> = emptyList(),
    val selected: CashSource? = null,
) {
    /** Shift yang menerima uang ini, bila masih terbuka. */
    val receiver: OpenDrawer? get() = drawers.firstOrNull { it.sessionId == receivedInSessionId }

    /** Selama shift penerimanya terbuka, server selalu mengambil dari lacinya bila tidak ada shift yang dipilih. */
    val canBeOutside: Boolean get() = !isLoading && loadError == null && receiver == null

    val selectedDrawer: OpenDrawer? get() = (selected as? CashSource.Drawer)?.let { source -> drawers.firstOrNull { it.sessionId == source.sessionId } }

    fun canSelect(source: CashSource): Boolean = when (source) {
        CashSource.Outside -> canBeOutside
        is CashSource.Drawer -> drawers.any { it.sessionId == source.sessionId && it.shortfall(amount) == 0L }
    }

    /**
     * Bawaannya hanya tempat uang itu diterima: shiftnya bila masih terbuka dan uangnya cukup, atau bukan dari laci bila memang tidak
     * pernah masuk laci. Selain itu pemilik harus memilih.
     */
    fun withDefault(): CashSourceState {
        val origin = if (wasOutside) CashSource.Outside else receiver?.let { CashSource.Drawer(it.sessionId) }
        return copy(selected = origin?.takeIf(::canSelect))
    }
}

internal fun CashSession.toOpenDrawer() = OpenDrawer(
    sessionId = id,
    cashierName = userName?.takeIf(String::isNotBlank) ?: "Kasir",
    place = listOfNotNull(outletName, terminalCode ?: sessionNumber).filter(String::isNotBlank).joinToString(" · "),
    available = expectedCash?.toLong()?.coerceAtLeast(0L) ?: 0L,
)
