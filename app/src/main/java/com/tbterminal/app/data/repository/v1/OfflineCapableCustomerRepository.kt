package com.tbterminal.app.data.repository.v1

import com.tbterminal.app.data.local.customer.LocalCustomerService
import com.tbterminal.app.data.local.database.CustomerLocalDataSource
import com.tbterminal.app.data.local.entity.LocalCustomerEntity
import com.tbterminal.app.data.model.Customer
import com.tbterminal.app.data.model.CustomerCommand
import com.tbterminal.app.data.model.CustomerPage
import com.tbterminal.app.data.remote.ServerUnavailabilityClassifier
import com.tbterminal.app.data.repository.CustomerRepository
import com.tbterminal.app.data.repository.RepositoryResult
import com.tbterminal.app.data.sync.runSuspendCatching

/**
 * Pelanggan saat offline: daftar dibaca dari cache lokal, pelanggan baru disimpan lokal lalu
 * diantrekan `POST /customers` ([LocalCustomerService]). Selama belum tersinkron, [Customer.id]
 * berisi clientGeneratedId-nya. Ubah/aktifkan/nonaktifkan tetap wajib online.
 */
class OfflineCapableCustomerRepository(
    private val online: CustomerRepository,
    private val localCustomerService: LocalCustomerService,
    private val customerLocalDataSource: CustomerLocalDataSource,
    private val isOffline: suspend () -> Boolean,
    private val ownerUserIdProvider: () -> String?,
) : CustomerRepository by online {

    override suspend fun getCustomers(page: Int, limit: Int, search: String?, status: String?): RepositoryResult<CustomerPage> {
        if (isOffline()) return cachedPage(page, limit, search, status)
        return when (val result = online.getCustomers(page, limit, search, status)) {
            is RepositoryResult.Exception ->
                loadCachedPage(page, limit, search, status).takeIf { it.data.isNotEmpty() }?.let { RepositoryResult.Success(it) } ?: result
            is RepositoryResult.Error -> {
                if (ServerUnavailabilityClassifier.isServerUnavailable(result)) {
                    loadCachedPage(page, limit, search, status).takeIf { it.data.isNotEmpty() }?.let { RepositoryResult.Success(it) } ?: result
                } else {
                    result
                }
            }
            is RepositoryResult.Success -> result
        }
    }

    override suspend fun getCustomerById(id: String): RepositoryResult<Customer> {
        if (isOffline()) return cachedById(id)
        return when (val result = online.getCustomerById(id)) {
            is RepositoryResult.Exception -> cachedById(id).takeIf { it is RepositoryResult.Success } ?: result
            is RepositoryResult.Error -> {
                if (ServerUnavailabilityClassifier.isServerUnavailable(result)) {
                    cachedById(id).takeIf { it is RepositoryResult.Success } ?: result
                } else {
                    result
                }
            }
            is RepositoryResult.Success -> result
        }
    }

    override suspend fun createCustomer(command: CustomerCommand): RepositoryResult<Customer> {
        if (!isOffline()) return online.createCustomer(command)
        return runSuspendCatching { localCustomerService.createOffline(command, ownerUserIdProvider()) }
            .fold(
                onSuccess = { RepositoryResult.Success(it) },
                onFailure = { RepositoryResult.Error("VALIDATION_ERROR", it.message ?: "Pelanggan gagal disimpan.") },
            )
    }

    private suspend fun cachedPage(page: Int, limit: Int, search: String?, status: String?): RepositoryResult<CustomerPage> {
        val pageResult = loadCachedPage(page, limit, search, status)
        return RepositoryResult.Success(pageResult)
    }

    private suspend fun loadCachedPage(page: Int, limit: Int, search: String?, status: String?): CustomerPage {
        val cached = customerLocalDataSource.getCachedCustomers(page, limit, search, status)
        return CustomerPage(
            data = cached.data.map { it.toOfflineCustomer() },
            total = cached.total,
            page = cached.page,
            limit = cached.limit,
            totalPages = cached.totalPages.coerceAtLeast(1),
        )
    }

    private suspend fun cachedById(id: String): RepositoryResult<Customer> {
        val entity = customerLocalDataSource.getCachedCustomerByServerId(id)
            ?: customerLocalDataSource.getByClientGeneratedId(id)
            ?: return RepositoryResult.Error("CUSTOMER_NOT_FOUND", "Pelanggan tidak ditemukan di data offline.")
        return RepositoryResult.Success(entity.toOfflineCustomer())
    }
}

internal fun LocalCustomerEntity.toOfflineCustomer(): Customer = Customer(
    id = serverId?.takeIf(String::isNotBlank) ?: clientGeneratedId,
    name = name,
    phone = phone,
    address = address,
    isContractor = isContractor,
    creditLimit = creditLimit.toBigDecimal(),
    paymentTermDays = paymentTermDays,
    isActive = isActive,
    createdAt = remoteCreatedAt.orEmpty(),
    updatedAt = remoteUpdatedAt.orEmpty(),
)
