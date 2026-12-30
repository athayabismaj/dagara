package id.dagara.app.ui.keuangan

import id.dagara.app.data.transactions.ReversalType
import id.dagara.app.ui.components.notifications.NotifKind
import id.dagara.app.ui.keuangan.shared.cancelledPayment
import id.dagara.app.ui.keuangan.shared.paymentDetailLine
import id.dagara.app.ui.keuangan.shared.paymentRecordedNotif
import id.dagara.app.ui.transaksi.detail.ReversalDone
import id.dagara.app.ui.transaksi.detail.notif
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KeuanganNoticesTest {
    @Test
    fun `pembayaran dicatat menyebut jumlah dan nama`() {
        val notif = paymentRecordedNotif(paymentDetailLine(200_000, "UD Sinar Abadi"))
        assertEquals(NotifKind.BERHASIL, notif.kind)
        assertEquals("Pembayaran dicatat", notif.title)
        assertEquals("Rp 200.000 · UD Sinar Abadi", notif.detail)
        assertNull(paymentRecordedNotif(paymentDetailLine(null, null)).detail)
    }

    @Test
    fun `catatan kas tidak ikut di pop up pembatalan`() {
        val outcome = cancelledPayment(200_000, "UD Sinar Abadi", "Kas shift Sari berkurang Rp 200.000.")
        assertEquals("Pembayaran dibatalkan", outcome.notif.title)
        assertEquals("Rp 200.000 · UD Sinar Abadi", outcome.notif.detail)
        assertEquals("Kas shift Sari berkurang Rp 200.000.", outcome.cashNote)
    }

    @Test
    fun `pembatalan oleh perangkat lain hanya info`() {
        val done = ReversalDone(ReversalType.VOID, returned = emptyList(), isByOther = true)
        assertEquals(NotifKind.INFO, done.notif().kind)
        assertEquals("Transaksi sudah dibatalkan", done.notif().title)
        assertEquals("Transaksi direfund", ReversalDone(ReversalType.REFUND, returned = emptyList()).notif().title)
    }
}
