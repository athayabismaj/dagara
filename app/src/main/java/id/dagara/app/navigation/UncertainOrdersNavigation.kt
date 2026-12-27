package id.dagara.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import id.dagara.app.data.di.AppContainer
import id.dagara.app.data.local.dao.PendingSubmissionDao
import id.dagara.app.data.local.database.PendingSubmissionScopes
import id.dagara.app.data.payments.DebtPaymentType
import id.dagara.app.data.payments.UncertainDebtPayment
import id.dagara.app.ui.checkout.components.UncertainOrders
import id.dagara.app.ui.keuangan.shared.TagihanPaymentMethod
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** Hanya pesanan milik [userId]; kasir lain di HP yang sama tidak dihitung. */
internal fun PendingSubmissionDao.observeUncertainOrderCount(userId: String?): Flow<Int> {
    val owner = userId?.trim()?.takeIf(String::isNotEmpty) ?: return flowOf(0)
    return observeForOwner(owner)
        .map { rows -> rows.count { PendingSubmissionScopes.isCheckout(it.scope) } }
        .distinctUntilChanged()
}

/** Cicilan piutang tunai milik [userId] yang belum pasti tersimpan. Uangnya sudah ada di laci shift yang terbuka. */
internal fun PendingSubmissionDao.observeUncertainInstallmentCount(userId: String?): Flow<Int> {
    val owner = userId?.trim()?.takeIf(String::isNotEmpty) ?: return flowOf(0)
    return observeForOwner(owner)
        .map { rows ->
            rows.count { row ->
                val payment = UncertainDebtPayment.from(row.scope, row.idempotencyKey, row.intentJson, row.createdAt)?.payment
                payment?.type == DebtPaymentType.RECEIVABLE && payment.method == TagihanPaymentMethod.TUNAI.apiValue
            }
        }
        .distinctUntilChanged()
}

@Composable
internal fun rememberUncertainOrders(appContainer: AppContainer, userId: String?, onCheck: () -> Unit): UncertainOrders {
    val count by remember(appContainer, userId) {
        appContainer.localDatabase.pendingSubmissionDao().observeUncertainOrderCount(userId)
    }.collectAsState(initial = 0)
    val currentOnCheck by rememberUpdatedState(onCheck)
    return remember(count) { UncertainOrders(count) { currentOnCheck() } }
}
