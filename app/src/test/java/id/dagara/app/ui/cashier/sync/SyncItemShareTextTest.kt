package id.dagara.app.ui.cashier.sync

import id.dagara.app.data.repository.CashierSyncItemKind
import id.dagara.app.data.repository.CashierSyncItemStatus
import id.dagara.app.data.repository.CashierSyncItemUi
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SyncItemShareTextTest {
    private val item = CashierSyncItemUi(
        id = "queue-1",
        kind = CashierSyncItemKind.TRANSACTION,
        title = "Transaksi offline",
        summary = "TRX-1 · Rp 50.000 · Pak Budi",
        createdAtMillis = 1_800_000_000_000L,
        status = CashierSyncItemStatus.FAILED,
        failureReason = "Pak Budi ditolak",
        queueId = 1L,
        errorCode = "VALIDATION_ERROR",
        documentNumber = "TRX-1",
        amountText = "Rp 50.000",
        payloadJson = """{"customer":"Pak Budi"}""",
    )

    @Test
    fun summaryHoldsOnlyWhatSupportNeeds() {
        assertEquals(
            """
            Data belum terkirim: Penjualan
            Waktu: 15 Jan 2027, 15.00
            Nominal: Rp 50.000
            Nomor: TRX-1
            Status: Gagal dikirim
            Kode masalah: VALIDATION_ERROR
            """.trimIndent().replace("15.00", "15:00"),
            syncItemShareText(item, ZoneId.of("Asia/Jakarta")),
        )
    }

    @Test
    fun customerNameNeverLeavesTheApp() {
        assertFalse(syncItemShareText(item).contains("Budi"))
        val customer = item.copy(kind = CashierSyncItemKind.CUSTOMER, summary = "Pak Budi", amountText = null, documentNumber = "CUS-1")
        assertFalse(syncItemShareText(customer).contains("Budi"))
        assertFalse(syncItemShareText(customer).contains("CUS-1"))
    }
}
