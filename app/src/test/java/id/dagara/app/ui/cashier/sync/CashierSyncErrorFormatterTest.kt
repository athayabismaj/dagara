package id.dagara.app.ui.cashier.sync

import id.dagara.app.data.local.model.SyncStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CashierSyncErrorFormatterTest {
    @Test
    fun knownCodeDecidesMessageRegardlessOfServerText() {
        assertEquals(
            "Waktu data lebih maju dari jam server. Periksa jam perangkat lalu hubungi pemilik.",
            CashierSyncErrorFormatter.formatReason(SyncStatus.FAILED, "anything about stok habis", "offline_time_in_future"),
        )
        assertEquals(
            "Stok di server tidak mencukupi. Menunggu keputusan pemilik.",
            CashierSyncErrorFormatter.formatReason(SyncStatus.IN_REVIEW, null, "OFFLINE_STOCK_INSUFFICIENT"),
        )
    }

    @Test
    fun unknownCodeShowsServerTextWithoutGuessingFromIt() {
        // Teks pesan mirip konflik harga, tapi kode tak dikenal: tidak boleh diterjemahkan jadi pesan harga.
        assertEquals(
            "Harga berubah",
            CashierSyncErrorFormatter.formatReason(SyncStatus.FAILED, "Harga berubah", "SOME_NEW_CODE"),
        )
        assertEquals(
            "Data menunggu tinjauan pemilik.",
            CashierSyncErrorFormatter.formatReason(SyncStatus.IN_REVIEW, null, null),
        )
        assertNull(CashierSyncErrorFormatter.formatReason(SyncStatus.SYNCED, "x", "OFFLINE_PRICE_CONFLICT"))
    }
}
