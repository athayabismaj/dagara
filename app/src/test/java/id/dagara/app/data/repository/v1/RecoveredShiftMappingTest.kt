package id.dagara.app.data.repository.v1

import id.dagara.app.data.model.isCashUncounted
import id.dagara.app.data.remote.v1.CashSessionDto
import id.dagara.app.data.remote.v1.CashSessionSummaryDto
import java.math.BigDecimal
import java.time.ZoneOffset
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecoveredShiftMappingTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun recoveredShift_keepsUncountedFlagAndChangesAfterClose() {
        val listed = json.decodeFromString<CashSessionDto>(
            """{"id":"s1","status":"CLOSED","expectedCash":330000,"closingCash":330000,"difference":0,"recovered":true,"cashCounted":false}"""
        ).toCashSession(ZoneOffset.UTC)
        assertTrue(listed.isRecovered && listed.isCashUncounted)
        assertNull(listed.adjustmentsAfterClose)

        val detail = listed.mergeSummary(
            json.decodeFromString<CashSessionSummaryDto>(
                """{"sessionId":"s1","status":"CLOSED","expectedCash":330000,"recovered":true,"cashCounted":false,"adjustmentsAfterClose":[
                   {"changedAt":"2026-12-24T03:00:00Z","actorName":"Budi","trigger":"checkout_sync","expectedCashBefore":100000,
                    "expectedCashAfter":330000,"differenceBefore":0,"differenceAfter":0}]}"""
            ),
            ZoneOffset.UTC,
        )
        val change = detail.adjustmentsAfterClose!!.single()
        assertEquals("checkout_sync", change.trigger)
        assertEquals(BigDecimal.valueOf(330_000), change.expectedCashAfter)
        assertTrue(detail.isCashUncounted)
    }

    @Test
    fun openShift_andOlderServerWithoutTheField_areNotCalledUncounted() {
        val open = json.decodeFromString<CashSessionDto>("""{"id":"s2","status":"OPEN","cashCounted":false}""").toCashSession(ZoneOffset.UTC)
        assertFalse(open.isCashUncounted)
        val older = json.decodeFromString<CashSessionDto>("""{"id":"s3","status":"CLOSED"}""").toCashSession(ZoneOffset.UTC)
        assertFalse(older.isCashUncounted)
    }
}
