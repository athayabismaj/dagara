package id.dagara.app.data.local.checkout

import id.dagara.app.data.local.dao.CashSessionDao
import id.dagara.app.data.local.database.CustomerLocalDataSource
import id.dagara.app.data.local.database.ProductLocalDataSource
import id.dagara.app.data.local.entity.isStockKnown
import java.math.BigDecimal

class LocalCheckoutLookupService(
    private val productLocalDataSource: ProductLocalDataSource,
    private val customerLocalDataSource: CustomerLocalDataSource,
    private val cashSessionDao: CashSessionDao
) {
    suspend fun findProductByServerId(serverId: String): LocalCheckoutProductLookup? {
        val product = productLocalDataSource.getCachedProductByServerId(serverId)
            ?: return null

        return LocalCheckoutProductLookup(
            localId = product.localId,
            serverId = product.serverId,
            cogsAtTransaction = product.priceBuy.toBigDecimal(),
            stock = product.stock.toBigDecimal(),
            isStockKnown = product.isStockKnown,
            baseUnitServerId = product.unitServerId,
            secondaryUnitServerId = product.secondaryUnitServerId,
            secondaryUnitFactor = product.secondaryUnitFactor
        )
    }

    suspend fun findCustomerByServerId(serverId: String): LocalCheckoutCustomerLookup? {
        val customer = customerLocalDataSource.getCachedCustomerByServerId(serverId)
            ?: return null

        return LocalCheckoutCustomerLookup(
            localId = customer.localId,
            serverId = customer.serverId,
            clientGeneratedId = customer.clientGeneratedId,
            creditLimit = customer.creditLimit.toBigDecimal(),
            outstandingAmount = customer.outstandingAmount.toBigDecimal(),
        )
    }

    /** Cari pelanggan lewat id di UI: serverId, atau clientGeneratedId bila dibuat offline. */
    suspend fun findCustomer(id: String): LocalCheckoutCustomerLookup? {
        findCustomerByServerId(id)?.let { return it }
        val customer = customerLocalDataSource.getByClientGeneratedId(id) ?: return null
        return LocalCheckoutCustomerLookup(
            localId = customer.localId,
            serverId = customer.serverId,
            clientGeneratedId = customer.clientGeneratedId,
            creditLimit = customer.creditLimit.toBigDecimal(),
            outstandingAmount = customer.outstandingAmount.toBigDecimal(),
        )
    }

    suspend fun findCashSessionByServerId(serverId: String): LocalCheckoutCashSessionLookup? {
        val cashSession = cashSessionDao.getByServerId(serverId)
            ?: return null

        return LocalCheckoutCashSessionLookup(
            localId = cashSession.localId,
            serverId = cashSession.serverId,
            cashierUserId = cashSession.cashierUserId,
            status = cashSession.status
        )
    }
}

data class LocalCheckoutProductLookup(
    val localId: Long,
    val serverId: String?,
    val cogsAtTransaction: BigDecimal,
    val stock: BigDecimal,
    val baseUnitServerId: String? = null,
    val secondaryUnitServerId: String? = null,
    val secondaryUnitFactor: BigDecimal? = null,
    val isStockKnown: Boolean = true,
)

data class LocalCheckoutCustomerLookup(
    val localId: Long,
    val serverId: String?,
    val clientGeneratedId: String? = null,
    val creditLimit: BigDecimal = BigDecimal.ZERO,
    val outstandingAmount: BigDecimal = BigDecimal.ZERO,
) {
    /** Rujukan sync: serverId bila sudah tersinkron, selain itu clientGeneratedId. */
    val syncRef: id.dagara.app.data.remote.v1.SyncEntityRefDto?
        get() = serverId?.takeIf(String::isNotBlank)?.let { id.dagara.app.data.remote.v1.SyncEntityRefDto(serverId = it) }
            ?: clientGeneratedId?.takeIf(String::isNotBlank)?.let { id.dagara.app.data.remote.v1.SyncEntityRefDto(clientGeneratedId = it) }
}

data class LocalCheckoutCashSessionLookup(
    val localId: Long,
    val serverId: String?,
    val cashierUserId: String,
    val status: String
)
