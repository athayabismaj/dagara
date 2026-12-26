package id.dagara.app.ui.kasir.berhasil

import id.dagara.app.data.di.AppContainer
import id.dagara.app.data.local.database.LocalTransactionRouteId
import id.dagara.app.data.local.database.OfflineReceiptDetailResult
import id.dagara.app.data.repository.RepositoryResult

/** Nota dari server bila sudah terkirim, selain itu dari HP. */
internal suspend fun AppContainer.loadSaleReceipt(receiptId: String): SaleReceipt? {
    val localId = LocalTransactionRouteId.parseLocalIdOrNull(receiptId)
    val serverId = if (localId == null) receiptId else localDatabase.transactionDao().getByLocalId(localId)?.serverId
    val receipt = serverId?.let { serverReceipt(it) } ?: localReceipt(receiptId, isUnsent = serverId == null) ?: return null
    return receipt.copy(customerPhone = receipt.detail.customerId?.let { customerPhone(it) })
}

private suspend fun AppContainer.serverReceipt(serverId: String): SaleReceipt? =
    when (val result = cashReconciliationRepository.getTransactionById(serverId)) {
        is RepositoryResult.Success -> SaleReceipt(result.data, isUnsent = false)
        else -> null
    }

private suspend fun AppContainer.localReceipt(receiptId: String, isUnsent: Boolean): SaleReceipt? =
    (offlineTransactionHistoryLoader.loadDetail(receiptId) as? OfflineReceiptDetailResult.Found)
        ?.let { SaleReceipt(it.detail, isUnsent, it.dataCachedAtMillis) }

private suspend fun AppContainer.customerPhone(customerId: String): String? {
    val customer = customerLocalDataSource.getCachedCustomerByServerId(customerId) ?: customerLocalDataSource.getByClientGeneratedId(customerId)
    return customer?.phone?.trim()?.takeIf(String::isNotEmpty)
}
