package id.dagara.app.ui.cashier.transactions

import java.math.BigDecimal

internal fun stockCardBalancesReconciled(currentStock: BigDecimal?, ledgerBalance: BigDecimal?): Boolean {
    return currentStock != null && ledgerBalance != null && currentStock.compareTo(ledgerBalance) == 0
}
