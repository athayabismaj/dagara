package id.dagara.app.ui.cashier.sync

import id.dagara.app.data.local.model.SyncStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CashierSyncErrorFormatterTest {
    @Test
    fun knownCodeDecidesMessageRegardlessOfServerText() {
        assertEquals(
            "Jam di catatan ini terlalu maju. Periksa jam HP ini, lalu hubungi pemilik.",
            CashierSyncErrorFormatter.formatReason(SyncStatus.FAILED, "anything about stok habis", "offline_time_in_future"),
        )
        assertEquals(
            "Stok tercatat tidak cukup. Menunggu keputusan pemilik.",
            CashierSyncErrorFormatter.formatReason(SyncStatus.IN_REVIEW, null, "OFFLINE_STOCK_INSUFFICIENT"),
        )
    }

    @Test
    fun unknownCodeNeverShowsStoredTextAndDoesNotGuessFromIt() {
        // Teks pesan mirip konflik harga, tapi kode tak dikenal: tidak boleh diterjemahkan jadi pesan harga.
        assertEquals(
            "Belum terkirim. Coba kirim lagi.",
            CashierSyncErrorFormatter.formatReason(SyncStatus.FAILED, "Harga berubah", "SOME_NEW_CODE"),
        )
        assertEquals(
            "Data menunggu tinjauan pemilik.",
            CashierSyncErrorFormatter.formatReason(SyncStatus.IN_REVIEW, null, null),
        )
        assertNull(CashierSyncErrorFormatter.formatReason(SyncStatus.SYNCED, "x", "OFFLINE_PRICE_CONFLICT"))
    }

    @Test
    fun everyConflictAndDeviceCodeHasPlainWordsWithoutTheRawCode() {
        val codes = listOf(
            "OFFLINE_PRICE_CONFLICT", "OFFLINE_ROUNDING_CONFLICT", "OFFLINE_TAX_CONFLICT", "OFFLINE_UNIT_CONFLICT",
            "OFFLINE_OCCURRED_AT_INVALID", "OFFLINE_OPENED_AT_INVALID", "OFFLINE_CLOSED_AT_INVALID",
            "INVALID_RECEIPT_NUMBER_FORMAT", "INVALID_TERMINAL_CODE", "DEVICE_ID_REQUIRED", "RECEIPT_ISSUED_AT_REQUIRED",
            "INVALID_RECEIPT_ISSUED_AT", "TERMINAL_NOT_FOUND", "TERMINAL_CODE_TAKEN", "TERMINAL_DEVICE_ALREADY_REGISTERED",
            "TERMINAL_NOT_REGISTERED", "TERMINAL_DEVICE_MISMATCH", "RECEIPT_DATE_MISMATCH", "RECEIPT_NUMBER_CONFLICT",
        )
        val messages = codes.map { code ->
            val text = CashierSyncErrorFormatter.formatReason(SyncStatus.CONFLICT, "Server error $code", code).orEmpty()
            assertTrue(code, text.isNotBlank() && code !in text && !text.contains("terminal", ignoreCase = true))
            text
        }
        assertEquals(codes.size, messages.toSet().size)
    }

    @Test
    fun reasonsTheOwnerCanNowDecide_sayTheyWaitForTheOwner() {
        listOf(
            "OFFLINE_CONTENT_REJECTED", "OFFLINE_SESSION_DISMISSED", "CASH_SESSION_NOT_FOUND", "SESSION_ALREADY_CLOSED",
            "SESSION_NUMBER_CONFLICT", "CUSTOMER_NOT_FOUND", "PRODUCT_NOT_FOUND",
        ).forEach { code ->
            val text = CashierSyncErrorFormatter.formatReason(SyncStatus.IN_REVIEW, null, code).orEmpty()
            assertTrue("$code: $text", text.endsWith("enunggu keputusan pemilik."))
        }
    }
}
