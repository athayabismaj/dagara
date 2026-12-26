package id.dagara.app.data.repository

import id.dagara.app.data.model.Customer
import id.dagara.app.data.model.CustomerCommand
import id.dagara.app.data.model.CustomerPage

interface CustomerRepository {
    suspend fun getCustomers(
        page: Int = 1,
        limit: Int = 10,
        search: String? = null,
        status: String? = null,
    ): RepositoryResult<CustomerPage>

    /** Pelanggan yang dibuat di HP ini dan belum terkirim; daftar dari server belum memuatnya. */
    suspend fun getUnsentCustomers(search: String?): List<Customer> = emptyList()

    suspend fun getCustomerById(id: String): RepositoryResult<Customer>

    suspend fun createCustomer(command: CustomerCommand): RepositoryResult<Customer>

    suspend fun updateCustomer(
        id: String,
        command: CustomerCommand,
    ): RepositoryResult<Customer>

    suspend fun deactivateCustomer(id: String): RepositoryResult<Unit>

    suspend fun activateCustomer(id: String): RepositoryResult<Customer>
}
