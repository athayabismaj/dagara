package id.dagara.app.ui.dashboard.owner

import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncReviewDoNotRecordTextTest {
    @Test
    fun saleShowsAmountAndConsequences() {
        val text = doNotRecordText("CHECKOUT", "Rp 125.000")!!
        assertTrue(text.consequence.contains("Rp 125.000"))
        assertTrue(text.consequence.contains("omzet"))
        assertTrue(text.consequence.contains("stok"))
    }

    @Test
    fun openingAShift_cannotBeSkipped() {
        assertNull(doNotRecordText("CASH_SESSION_OPEN", "Rp 100.000"))
    }
}
