package id.dagara.app.ui.syncreviews

import id.dagara.app.data.repository.RepositoryResult
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncReviewIssueTest {
    private fun issue(status: Int?, code: String, details: String = "{}", retryAfter: Long? = null) = syncReviewIssue(
        RepositoryResult.Error(code, "teks server", retryAfter, status, Json.parseToJsonElement(details).jsonObject),
        sampleSyncReview(),
    )

    @Test
    fun answersThatProveNothingAreUncertain() {
        listOf(null to "NETWORK_TIMEOUT", null to "EMPTY_BODY", 408 to "X", 500 to "INTERNAL_ERROR", 503 to "X").forEach { (status, code) ->
            assertEquals("$status $code", SyncReviewIssueKind.UNCERTAIN, issue(status, code).kind)
        }
        assertEquals(SyncReviewIssueKind.UNCERTAIN, issue(503, "SYNC_REVIEW_NOT_ACCEPTABLE").kind)
    }

    @Test
    fun codesDecideNextStepAndMessageTextDoesNot() {
        val expected = mapOf(
            (409 to "SYNC_REVIEW_ALREADY_RESOLVED") to SyncReviewIssueKind.ALREADY_DECIDED,
            (404 to "SYNC_REVIEW_NOT_FOUND") to SyncReviewIssueKind.NOT_FOUND,
            (404 to "CUSTOMER_NOT_FOUND") to SyncReviewIssueKind.NEEDS_CUSTOMER,
            (409 to "SESSION_ALREADY_CLOSED") to SyncReviewIssueKind.NOT_ACCEPTABLE,
            (409 to "TERMINAL_DEVICE_MISMATCH") to SyncReviewIssueKind.NOT_ACCEPTABLE,
            (409 to "OFFLINE_DEPENDENCY_MISSING") to SyncReviewIssueKind.TRY_AGAIN,
            (409 to "RECEIPT_NUMBER_CONFLICT") to SyncReviewIssueKind.TRY_AGAIN,
            (409 to "CONFLICT") to SyncReviewIssueKind.TRY_AGAIN,
            (400 to "VALIDATION_ERROR") to SyncReviewIssueKind.INVALID_NOTE,
            (403 to "FORBIDDEN") to SyncReviewIssueKind.TRY_AGAIN,
            (422 to "KODE_BARU") to SyncReviewIssueKind.TRY_AGAIN,
        )
        expected.forEach { (answer, kind) -> assertEquals(answer.toString(), kind, issue(answer.first, answer.second).kind) }
        assertTrue(issue(429, "RATE_LIMITED", retryAfter = 30).message.contains("30 detik"))
    }

    @Test
    fun inputRequiredOnlyAsksForCustomerWhenServerNamesIt() {
        assertEquals(
            SyncReviewIssueKind.NEEDS_CUSTOMER,
            issue(422, "SYNC_REVIEW_INPUT_REQUIRED", """{"requiredInput":["customerId"]}""").kind,
        )
        assertEquals(SyncReviewIssueKind.TRY_AGAIN, issue(422, "SYNC_REVIEW_INPUT_REQUIRED", """{"requiredInput":["shiftId"]}""").kind)
    }

    @Test
    fun detailsListProblemsMissingProductsAndShortages() {
        val rejected = issue(
            422,
            "SYNC_REVIEW_NOT_ACCEPTABLE",
            """{"problems":["Total tidak cocok"],"missingProducts":[{"productId":"x","productName":"Cat Biru","qty":"1","subtotal":1}]}""",
        )
        assertEquals(listOf("Total tidak cocok", "Cat Biru tidak ada di daftar produk"), rejected.points)

        val short = issue(
            422,
            "OFFLINE_STOCK_INSUFFICIENT",
            """{"items":[{"productId":"p-1","available":"1.50","requested":"4.00"},{"productId":"asing","available":"0.00","requested":"1.00"}]}""",
        )
        assertEquals(listOf("Semen Tiga Roda 50 kg", "Barang tanpa nama"), short.shortages.map { it.name })
        assertEquals("1,5" to "4", short.shortages.first().let { it.available to it.requested })
    }
}
