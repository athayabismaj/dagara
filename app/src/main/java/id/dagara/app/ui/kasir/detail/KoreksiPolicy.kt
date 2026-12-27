package id.dagara.app.ui.kasir.detail

import androidx.compose.runtime.Immutable
import id.dagara.app.data.cash.CashierShift
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionItem
import id.dagara.app.data.model.RefundDisposition
import id.dagara.app.data.transactions.PhoneSaleState
import id.dagara.app.data.transactions.ReturnedMoney
import id.dagara.app.data.transactions.ReversalType
import id.dagara.app.data.transactions.moneyToReturn
import id.dagara.app.ui.cashier.transactions.transactionActionAccess
import id.dagara.app.ui.transaksi.detail.DetailStrukUiState
import id.dagara.app.ui.transaksi.detail.ReversalUiState
import id.dagara.app.ui.transaksi.formatQtyClean
import java.math.BigDecimal

/** Isi bagian Koreksi untuk kasir. Hanya menjelaskan apa yang akan diterima server; keputusan akhirnya tetap di server. */
internal sealed interface Koreksi {
    /** Notanya sudah dibatalkan atau direfund. */
    data object Hidden : Koreksi
    data class Uncertain(val type: ReversalType) : Koreksi
    data object NotSent : Koreksi
    data object InReview : Koreksi
    data object OtherCashier : Koreksi

    /** Uang cicilan harus dikembalikan pemilik dulu; tanpa itu server menolak. */
    data class HasInstallments(val paid: BigDecimal) : Koreksi
    data object NoShift : Koreksi

    /** Shift yang terbuka belum dikenal server, jadi server menolak refund. */
    data object ShiftNotSent : Koreksi
    data class Allowed(val canVoid: Boolean) : Koreksi
}

internal fun koreksiOf(detail: DetailStrukUiState, reversal: ReversalUiState, cashierId: String): Koreksi {
    val note = detail.transaction ?: return Koreksi.Hidden
    if (!transactionActionAccess(CASHIER, note.status, note.type).canRefund) return Koreksi.Hidden
    val installments = note.receivablePaidAmount ?: BigDecimal.ZERO
    val shift = reversal.shift
    return when {
        reversal.uncertain != null -> Koreksi.Uncertain(reversal.uncertain.reversal.type)
        detail.phoneState == PhoneSaleState.IN_REVIEW -> Koreksi.InReview
        detail.isLocalUnsyncedReceipt -> Koreksi.NotSent
        note.userId.isNotBlank() && cashierId.isNotBlank() && note.userId != cashierId -> Koreksi.OtherCashier
        installments > BigDecimal.ZERO -> Koreksi.HasInstallments(installments)
        shift is CashierShift.None -> Koreksi.NoShift
        shift is CashierShift.Open && shift.serverId == null -> Koreksi.ShiftNotSent
        shift is CashierShift.Open -> Koreksi.Allowed(canVoid = shift.serverId == note.sessionId)
        else -> Koreksi.Allowed(canVoid = true)
    }
}

/** Yang berubah bila nota ini dibatalkan atau direfund. Server selalu membalik seluruh nota. */
@Immutable
internal data class KoreksiAkibat(
    val money: List<ReturnedMoney>,
    /** Kosong: stok tidak berubah. */
    val stock: List<StockReturn>,
    /** Sisa piutang nota ini yang dihapus. */
    val removedReceivable: BigDecimal,
)

@Immutable
internal data class StockReturn(val name: String, val quantity: String)

internal fun CashTransactionDetail.akibatOf(type: ReversalType, disposition: RefundDisposition) = KoreksiAkibat(
    money = moneyToReturn(),
    stock = if (type == ReversalType.REFUND && disposition != RefundDisposition.RETURN_TO_STOCK) emptyList() else items.map { StockReturn(it.productName, it.returnedQuantity()) },
    removedReceivable = receivableRemainingAmount ?: BigDecimal.ZERO,
)

/** "2,5 kg", atau "2 dus (stok +24)" bila dijual dengan satuan lain: server menambah stok dalam satuan dasarnya. */
private fun CashTransactionItem.returnedQuantity(): String {
    val sold = listOfNotNull(formatQtyClean(quantity), unitName).joinToString(" ")
    val base = baseQuantity?.takeIf { it.signum() > 0 && it.compareTo(quantity) != 0 } ?: return sold
    return "$sold (stok +${formatQtyClean(base)})"
}

private const val CASHIER = "KASIR"
