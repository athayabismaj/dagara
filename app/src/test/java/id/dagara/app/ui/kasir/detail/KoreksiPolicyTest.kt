package id.dagara.app.ui.kasir.detail

import id.dagara.app.data.cash.CashierShift
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionItem
import id.dagara.app.data.model.RefundDisposition
import id.dagara.app.data.model.TransactionPaymentDetail
import id.dagara.app.data.transactions.PhoneSaleState
import id.dagara.app.data.transactions.ReversalType
import id.dagara.app.data.transactions.TransactionReversal
import id.dagara.app.data.transactions.UncertainReversal
import id.dagara.app.ui.transaksi.detail.DetailStrukUiState
import id.dagara.app.ui.transaksi.detail.ReversalTestServer
import id.dagara.app.ui.transaksi.detail.ReversalUiState
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Test

class KoreksiPolicyTest {
    private val note = ReversalTestServer.note("a", "cash" to 100_000).copy(userId = "kasir-1")
    private val shift = CashierShift.Open("shift-1", BigDecimal.ZERO, localId = 1)

    private fun koreksi(
        note: CashTransactionDetail = this.note, shift: CashierShift = this.shift, isLocal: Boolean = false, phone: PhoneSaleState? = null, uncertain: UncertainReversal? = null,
    ) = koreksiOf(DetailStrukUiState(transaction = note, isLocalUnsyncedReceipt = isLocal, phoneState = phone), ReversalUiState(shift = shift, uncertain = uncertain), cashierId = "kasir-1")

    @Test fun `setiap keadaan nota punya penjelasannya`() {
        val uncertain = UncertainReversal(TransactionReversal(ReversalType.VOID, "a", "Salah barang"), "k", 0)
        mapOf(
            koreksi() to Koreksi.Allowed(canVoid = true),
            koreksi(shift = shift.copy(serverId = "shift-2")) to Koreksi.Allowed(canVoid = false),
            koreksi(shift = CashierShift.Unknown) to Koreksi.Allowed(canVoid = true),
            koreksi(shift = CashierShift.None) to Koreksi.NoShift,
            koreksi(shift = shift.copy(serverId = null)) to Koreksi.ShiftNotSent,
            koreksi(note.copy(userId = "kasir-2")) to Koreksi.OtherCashier,
            koreksi(note.copy(receivablePaidAmount = BigDecimal(200_000))) to Koreksi.HasInstallments(BigDecimal(200_000)),
            koreksi(note.copy(receivablePaidAmount = BigDecimal.ZERO)) to Koreksi.Allowed(canVoid = true),
            koreksi(isLocal = true, phone = PhoneSaleState.NOT_SENT) to Koreksi.NotSent,
            koreksi(isLocal = true, phone = PhoneSaleState.IN_REVIEW) to Koreksi.InReview,
            koreksi(note.copy(status = "VOIDED")) to Koreksi.Hidden,
            koreksi(note.copy(status = "REFUNDED"), uncertain = uncertain) to Koreksi.Hidden,
            koreksi(shift = CashierShift.None, uncertain = uncertain) to Koreksi.Uncertain(ReversalType.VOID),
        ).entries.forEachIndexed { index, (actual, expected) -> assertEquals("keadaan ke-$index", expected, actual) }
    }

    @Test fun `uang per cara bayar tanpa cicilan, sisa piutang dihapus`() {
        val akibat = ReversalTestServer.note("b", "cash" to 60_000, "transfer" to 40_000, "qris" to 25_000).run {
            copy(
                payments = payments + TransactionPaymentDetail("cicilan", "cash", BigDecimal(50_000), paidAt = "2026-12-28T02:00:00Z", paymentSource = "INSTALLMENT"),
                receivableRemainingAmount = BigDecimal(250_000),
            )
        }.akibatOf(ReversalType.VOID, RefundDisposition.RETURN_TO_STOCK)
        assertEquals(listOf("CASH" to BigDecimal(60_000), "TRANSFER" to BigDecimal(40_000), "QRIS" to BigDecimal(25_000)), akibat.money.map { it.method to it.amount })
        assertEquals(BigDecimal(250_000), akibat.removedReceivable)
    }

    @Test fun `stok kembali dengan jumlah desimal dan satuan kedua, kecuali barangnya rusak atau tidak kembali`() {
        fun item(name: String, quantity: String, unit: String, base: String?) =
            CashTransactionItem("p-$name", name, "u", unit, BigDecimal(quantity), BigDecimal.ONE, BigDecimal.ONE, baseQuantity = base?.let(::BigDecimal))
        val note = note.copy(items = listOf(item("Paku", "2.50", "kg", "2.500"), item("Semen", "2", "dus", "24"), item("Kabel", "1.5", "rol", "150"), item("Cat", "1", "klg", null)))
        val back = listOf("Paku" to "2,5 kg", "Semen" to "2 dus (stok +24)", "Kabel" to "1,5 rol (stok +150)", "Cat" to "1 klg")
        fun stock(type: ReversalType, disposition: RefundDisposition) = note.akibatOf(type, disposition).stock.map { it.name to it.quantity }
        assertEquals(back, stock(ReversalType.REFUND, RefundDisposition.RETURN_TO_STOCK))
        assertEquals(back, stock(ReversalType.VOID, RefundDisposition.DAMAGED))
        assertEquals(emptyList<Any>(), stock(ReversalType.REFUND, RefundDisposition.DAMAGED))
        assertEquals(emptyList<Any>(), stock(ReversalType.REFUND, RefundDisposition.NOT_RETURNED))
    }
}
