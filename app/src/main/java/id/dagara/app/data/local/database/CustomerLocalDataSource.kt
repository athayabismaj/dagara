package id.dagara.app.data.local.database

import id.dagara.app.data.local.dao.CustomerDao
import id.dagara.app.data.local.entity.LocalCustomerEntity
import id.dagara.app.data.local.model.ScaledDecimal2
import java.math.BigDecimal

class CustomerLocalDataSource(
    private val customerDao: CustomerDao
) {
    suspend fun getCachedCustomers(
        page: Int,
        limit: Int,
        search: String?,
        status: String? = null
    ): CachedPage<LocalCustomerEntity> {
        val safePage = page.coerceAtLeast(1)
        val safeLimit = limit.coerceAtLeast(1)
        val query = search?.trim()?.takeIf(String::isNotBlank)
        val normalizedStatus = status?.trim()?.lowercase()?.takeIf(String::isNotBlank)
        val total = customerDao.countCachedCustomers(query, normalizedStatus)
        val data = customerDao.getCachedCustomers(
            query = query,
            status = normalizedStatus,
            limit = safeLimit,
            offset = (safePage - 1) * safeLimit
        )
        return CachedPage(data, total, safePage, safeLimit)
    }

    suspend fun getUnsentCustomers(search: String?): List<LocalCustomerEntity> {
        val query = search?.trim().orEmpty()
        return customerDao.getUnsyncedCustomersForExport().filter {
            it.serverId.isNullOrBlank() && it.deletedAt == null && it.syncStatus.isUnsent &&
                (query.isEmpty() || it.name.contains(query, ignoreCase = true) || it.phone?.contains(query) == true)
        }
    }

    suspend fun getCachedCustomerByServerId(id: String): LocalCustomerEntity? {
        return customerDao.getByServerId(id)
    }

    /** Pelanggan dibuat offline: id di UI = clientGeneratedId sampai tersinkron. */
    suspend fun getByClientGeneratedId(clientGeneratedId: String): LocalCustomerEntity? {
        return customerDao.getByClientGeneratedId(clientGeneratedId)
    }

    /** Penjualan tempo yang baru disimpan server, sebelum data pelanggannya diambil lagi. */
    suspend fun addOutstanding(serverId: String, amount: BigDecimal) = customerDao.addOutstanding(serverId, ScaledDecimal2.ofExact(amount))

    suspend fun cacheCustomers(customers: List<LocalCustomerEntity>) {
        if (customers.isNotEmpty()) {
            customerDao.upsertCustomers(customers)
        }
    }

    suspend fun cacheCustomer(customer: LocalCustomerEntity) {
        customerDao.upsert(customer)
    }
}
