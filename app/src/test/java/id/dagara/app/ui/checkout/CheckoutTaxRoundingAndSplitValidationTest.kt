package id.dagara.app.ui.checkout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal

class CheckoutTaxRoundingAndSplitValidationTest {

    private fun assertBigDecimalEquals(expected: String, actual: BigDecimal) {
        assertEquals(0, BigDecimal(expected).compareTo(actual))
    }

    @Test
    fun `validateSplitCheckoutPayment computes change when cash plus qris exceeds total`() {
        val result = validateSplitCheckoutPayment(
            lines = listOf(
                SplitPaymentLineUi(method = PaymentMethod.QRIS, amountInput = "60000"),
                SplitPaymentLineUi(method = PaymentMethod.TUNAI, amountInput = "50000"),
            ),
            total = BigDecimal("100000"),
            isDpMode = false,
            customerSelected = false,
        )

        assertNull(result.error)
        assertBigDecimalEquals("110000", result.totalTendered)
        assertBigDecimalEquals("50000", result.cashTendered)
        assertBigDecimalEquals("60000", result.nonCashPaid)
        assertBigDecimalEquals("10000", result.changeAmount)
    }

    @Test
    fun `validateSplitCheckoutPayment validates dp split requires customer and calculates receivable`() {
        val missingCustomer = validateSplitCheckoutPayment(
            lines = listOf(
                SplitPaymentLineUi(method = PaymentMethod.TRANSFER, amountInput = "30000"),
                SplitPaymentLineUi(method = PaymentMethod.TUNAI, amountInput = "20000"),
            ),
            total = BigDecimal("100000"),
            isDpMode = true,
            customerSelected = false,
        )
        assertNotNull(missingCustomer.error)

        val validDp = validateSplitCheckoutPayment(
            lines = listOf(
                SplitPaymentLineUi(method = PaymentMethod.TRANSFER, amountInput = "30000"),
                SplitPaymentLineUi(method = PaymentMethod.TUNAI, amountInput = "20000"),
            ),
            total = BigDecimal("100000"),
            isDpMode = true,
            customerSelected = true,
        )
        assertNull(validDp.error)
        assertBigDecimalEquals("50000", validDp.totalTendered)
        assertBigDecimalEquals("50000", validDp.remainingReceivable)
    }

    @Test
    fun `validateSplitCheckoutPayment rejects duplicate cash redundant cash and overpaid non cash`() {
        val duplicateCash = validateSplitCheckoutPayment(
            lines = listOf(
                SplitPaymentLineUi(method = PaymentMethod.TUNAI, amountInput = "50000"),
                SplitPaymentLineUi(method = PaymentMethod.TUNAI, amountInput = "50000"),
            ),
            total = BigDecimal("100000"),
            isDpMode = false,
            customerSelected = false,
        )
        assertNotNull(duplicateCash.error)

        val overNonCash = validateSplitCheckoutPayment(
            lines = listOf(
                SplitPaymentLineUi(method = PaymentMethod.QRIS, amountInput = "120000"),
            ),
            total = BigDecimal("100000"),
            isDpMode = false,
            customerSelected = false,
        )
        assertNotNull(overNonCash.error)

        val redundantCash = validateSplitCheckoutPayment(
            lines = listOf(
                SplitPaymentLineUi(method = PaymentMethod.QRIS, amountInput = "100000"),
                SplitPaymentLineUi(method = PaymentMethod.TUNAI, amountInput = "10000"),
            ),
            total = BigDecimal("100000"),
            isDpMode = false,
            customerSelected = false,
        )
        assertNotNull(redundantCash.error)
    }
}
