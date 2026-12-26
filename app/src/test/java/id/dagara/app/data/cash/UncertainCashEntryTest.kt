package id.dagara.app.data.cash

import id.dagara.app.data.local.cashexpense.CashMovementType
import id.dagara.app.data.local.database.PendingSubmissionScopes
import id.dagara.app.data.sync.isCashierPendingSubmissionScope
import id.dagara.app.data.sync.isUserPendingSubmissionScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UncertainCashEntryTest {
    @Test fun `isi yang ditulis terbaca sama, juga bila catatannya memuat pemisah`() {
        val sent = UncertainCashEntry("s-1", "k-1", CashMovementType.CASH_OUT, 20_000, "Air / galon", "Galon | category=2 |description=x", 10)
        assertEquals(sent, UncertainCashEntry.from(sent.scope, sent.idempotencyKey, sent.intent, null, sent.sentAt))
        assertNull(UncertainCashEntry.from(sent.scope, "k-1", "amount=dua puluh|category=x|description=y", null, 10))
    }

    @Test fun `kas keluar belum pasti terhitung dan tidak kedaluwarsa, kunci buka dan tutup lama tidak dihitung lagi`() {
        val scope = PendingSubmissionScopes.cashOut("s-1")
        assertTrue(isCashierPendingSubmissionScope(scope) && isUserPendingSubmissionScope(scope, "t-1"))
        assertTrue(PendingSubmissionScopes.neverExpires(scope))
        listOf("v1-cash-open:kasir-1", "v1-cash-close:s-1").forEach { assertFalse(isUserPendingSubmissionScope(it, "t-1")) }
    }
}
