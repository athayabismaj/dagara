package id.dagara.app.data.sync

import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.ui.cashier.sync.CashierSyncErrorFormatter
import java.net.UnknownHostException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncErrorClassifierTest {
    @Test
    fun allSevenOfflineConflictCodesClassifyAsConflictByCodeEvenWithoutMessageKeywords() {
        val codes = listOf(
            "OFFLINE_PRICE_CONFLICT",
            "OFFLINE_ROUNDING_CONFLICT",
            "OFFLINE_TAX_CONFLICT",
            "OFFLINE_UNIT_CONFLICT",
            "OFFLINE_OCCURRED_AT_INVALID",
            "OFFLINE_OPENED_AT_INVALID",
            "OFFLINE_CLOSED_AT_INVALID",
        )

        val distinctTitles = mutableSetOf<String>()
        val distinctRecommendations = mutableSetOf<String>()

        codes.forEach { code ->
            val result = SyncErrorClassifier.classify(
                httpCode = 409,
                message = "Ditolak oleh server",
                errorCode = code,
            )
            assertEquals("Expected CONFLICT for $code", SyncErrorCategory.CONFLICT, result.category)
            assertNotNull("Expected title for $code", result.title)
            assertTrue("Title blank for $code", !result.title.isNullOrBlank())
            assertTrue("Recommendation blank for $code", result.recommendation.isNotBlank())
            assertFalse("Raw code leaked in title for $code", result.title!!.contains("OFFLINE_"))
            assertFalse("Raw code leaked in recommendation for $code", result.recommendation.contains("OFFLINE_"))

            distinctTitles += result.title!!
            distinctRecommendations += result.recommendation

            // Re-classifying from stored SyncQueueEntity (message + errorCode without httpCode) must yield the same result
            val stored = SyncErrorClassifier.classifyMessage(message = "Ditolak oleh server", errorCode = code)
            assertEquals(result, stored)
        }

        assertEquals(7, distinctTitles.size)
        assertEquals(7, distinctRecommendations.size)

        val unitResult = SyncErrorClassifier.classify(
            httpCode = 409,
            message = "Ditolak oleh server",
            errorCode = "OFFLINE_UNIT_CONFLICT",
        )
        assertEquals("Konflik satuan produk", unitResult.title)
        assertEquals(
            "Satuan atau isi per satuan berbeda dengan server. Segarkan data produk lalu tinjau transaksi ini.",
            unitResult.recommendation,
        )
    }

    @Test
    fun separates401Auth403And409Conflict422ValidationAndNetwork() {
        assertEquals(
            SyncErrorCategory.AUTH,
            SyncErrorClassifier.classify(httpCode = 401, message = "Unauthorized").category,
        )
        assertEquals(
            SyncErrorCategory.CONFLICT,
            SyncErrorClassifier.classify(httpCode = 403, message = "Forbidden").category,
        )
        assertEquals(
            SyncErrorCategory.CONFLICT,
            SyncErrorClassifier.classify(httpCode = 409, message = "Versi data berubah").category,
        )
        assertEquals(
            SyncErrorCategory.VALIDATION,
            SyncErrorClassifier.classify(httpCode = 422, message = "Field tidak lengkap").category,
        )
        assertEquals(
            SyncErrorCategory.NETWORK,
            SyncErrorClassifier.classify(throwable = UnknownHostException("offline")).category,
        )
        assertEquals(
            SyncErrorCategory.NETWORK,
            SyncErrorClassifier.classify(httpCode = 429, message = "Too many requests", errorCode = "RATE_LIMITED").category,
        )
        assertEquals(
            SyncErrorCategory.NETWORK,
            SyncErrorClassifier.classify(httpCode = 503, message = "Service unavailable").category,
        )
    }

    @Test
    fun allTwelveTerminalAndReceiptErrorCodesMapToIndonesianMessagesWithoutRawCodes() {
        val codes = listOf(
            "INVALID_RECEIPT_NUMBER_FORMAT",
            "INVALID_TERMINAL_CODE",
            "DEVICE_ID_REQUIRED",
            "RECEIPT_ISSUED_AT_REQUIRED",
            "INVALID_RECEIPT_ISSUED_AT",
            "TERMINAL_NOT_FOUND",
            "TERMINAL_CODE_TAKEN",
            "TERMINAL_DEVICE_ALREADY_REGISTERED",
            "TERMINAL_NOT_REGISTERED",
            "TERMINAL_DEVICE_MISMATCH",
            "RECEIPT_DATE_MISMATCH",
            "RECEIPT_NUMBER_CONFLICT",
        )

        codes.forEach { code ->
            val syncText = CashierSyncErrorFormatter.formatReason(
                syncStatus = SyncStatus.CONFLICT,
                lastError = "Server error $code",
                lastErrorCode = code,
            )
            assertNotNull("Missing sync formatter message for $code", syncText)
            assertTrue("Blank sync message for $code", syncText!!.isNotBlank())
            assertFalse("Raw code leaked in CashierSyncErrorFormatter for $code", syncText.contains(code))

            val classified = SyncErrorClassifier.classify(
                httpCode = if (code == "RECEIPT_NUMBER_CONFLICT") 409 else 400,
                message = "Server error",
                errorCode = code,
            )
            assertTrue("Recommendation blank in SyncErrorClassifier for $code", classified.recommendation.isNotBlank())
            assertFalse("Raw code leaked in classifier title for $code", classified.title.orEmpty().contains(code))
            assertFalse("Raw code leaked in classifier recommendation for $code", classified.recommendation.contains(code))
        }
    }
}
