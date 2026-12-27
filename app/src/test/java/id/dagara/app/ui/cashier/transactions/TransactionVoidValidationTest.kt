package id.dagara.app.ui.cashier.transactions

import java.math.BigDecimal
import org.junit.Test
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

class TransactionVoidValidationTest {
    @Test
    fun `stock card reconciliation ignores decimal scale`() {
        assertTrue(stockCardBalancesReconciled(BigDecimal("10.00"), BigDecimal("10.0")))
        assertFalse(stockCardBalancesReconciled(BigDecimal("10.00"), BigDecimal("9.99")))
        assertFalse(stockCardBalancesReconciled(null, BigDecimal.ZERO))
    }
}
