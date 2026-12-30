package id.dagara.app.data.repository.v1

import id.dagara.app.data.local.customer.LocalCustomerService
import id.dagara.app.data.local.customer.NewCustomerKeys
import id.dagara.app.data.local.database.CustomerLocalDataSource
import id.dagara.app.data.local.entity.LocalCustomerEntity
import id.dagara.app.data.model.Customer
import id.dagara.app.data.model.CustomerCommand
import id.dagara.app.data.model.CustomerPage
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.sync.runSuspendCatching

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
    private val newCustomerKeys: NewCustomerKeys,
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
        if (command.clientGeneratedId != null) return createKeyed(command)
        val result = createKeyed(command.copy(clientGeneratedId = newCustomerKeys.keyFor(command)))
        if (result is RepositoryResult.Success) newCustomerKeys.onSaved()
        return result
    }

    private suspend fun createKeyed(keyed: CustomerCommand): RepositoryResult<Customer> {
        if (!isOffline()) {
            val result = online.createCustomer(keyed)
            if (!ServerUnavailabilityClassifier.isServerUnavailable(result)) return result
            // Jawabannya hilang, jadi server mungkin sudah menyimpannya. Antrean memakai kunci yang sama: tidak akan ganda.
        }
        return runSuspendCatching { localCustomerService.createOffline(keyed, ownerUserIdProvider()) }
            .fold(
                onSuccess = { RepositoryResult.Success(it) },
                onFailure = { RepositoryResult.Error("VALIDATION_ERROR", it.message.takeIf { _ -> it is IllegalArgumentException || it is IllegalStateException } ?: "Pelanggan belum tersimpan. Coba lagi.") },
            )
    }

    override suspend fun getUnsentCustomers(search: String?): List<Customer> =
        runSuspendCatching { customerLocalDataSource.getUnsentCustomers(search).map { it.toOfflineCustomer() } }.getOrDefault(emptyList())

    private suspend fun cachedPage(page: Int, limit: Int, search: String?, status: String?): RepositoryResult<CustomerPage> {
        val pageResult = loadCachedPage(page, limit, search, status)
        return RepositoryResult.Success(pageResult)
    }

    /** Dari data di HP, beserta kapan data itu terakhir diperbarui. */
    private suspend fun loadCachedPage(page: Int, limit: Int, search: String?, status: String?): CustomerPage {
        val cached = customerLocalDataSource.getCachedCustomers(page, limit, search, status)
        return CustomerPage(
            data = cached.data.map { it.toOfflineCustomer() },
            total = cached.total,
            page = cached.page,
            limit = cached.limit,
            totalPages = cached.totalPages.coerceAtLeast(1),
            savedAtMillis = cached.data.filterNot { it.serverId.isNullOrBlank() }.maxOfOrNull { it.updatedAt } ?: 0L,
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
    isUnsent = serverId.isNullOrBlank(),
    outstandingAmount = outstandingAmount.toBigDecimal().takeUnless { serverId.isNullOrBlank() },
)
