package id.dagara.app.data.sync.v1

import id.dagara.app.data.remote.v1.CheckoutPaymentRequestDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncSettlementCalculatorTest {
    private fun pay(method: String, amount: Long) = CheckoutPaymentRequestDto(method, amount)

    @Test
    fun credit_paysNothing() {
        assertEquals(SyncSettlement(0, 0, 50_000), SyncSettlementCalculator.settle("CREDIT", emptyList(), 50_000).getOrThrow())
    }

    @Test
    fun downPayment_mustBeBetweenZeroAndTotal() {
        assertEquals(SyncSettlement(20_000, 0, 30_000), SyncSettlementCalculator.settle("DOWN_PAYMENT", listOf(pay("CASH", 20_000)), 50_000).getOrThrow())
        assertTrue(SyncSettlementCalculator.settle("DOWN_PAYMENT", listOf(pay("CASH", 50_000)), 50_000).isFailure)
    }

    @Test
    fun paidCash_computesChangeAgainstRemainderAfterNonCash() {
        val result = SyncSettlementCalculator.settle("PAID", listOf(pay("QRIS", 10_000), pay("CASH", 50_000)), 45_000).getOrThrow()
        assertEquals(SyncSettlement(45_000, 15_000, 0), result)
    }

    @Test
    fun paidNonCash_mustEqualTotal_andCashNotAllowedWhenNonCashCoversTotal() {
        assertEquals(SyncSettlement(45_000, 0, 0), SyncSettlementCalculator.settle("PAID", listOf(pay("TRANSFER", 45_000)), 45_000).getOrThrow())
        assertTrue(SyncSettlementCalculator.settle("PAID", listOf(pay("TRANSFER", 40_000)), 45_000).isFailure)
        assertTrue(SyncSettlementCalculator.settle("PAID", listOf(pay("TRANSFER", 45_000), pay("CASH", 1_000)), 45_000).isFailure)
        assertTrue(SyncSettlementCalculator.settle("PAID", listOf(pay("CASH", 40_000)), 45_000).isFailure)
    }
}
