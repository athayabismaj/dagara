package com.tbterminal.app.data.repository

import com.tbterminal.app.data.model.Customer
import com.tbterminal.app.data.model.CustomerCommand
import com.tbterminal.app.data.model.CustomerPage

interface CustomerRepository {
    suspend fun getCustomers(
        page: Int = 1,
        limit: Int = 10,
        search: String? = null,
        status: String? = null,
    ): RepositoryResult<CustomerPage>

    suspend fun getCustomerById(id: String): RepositoryResult<Customer>

    suspend fun createCustomer(command: CustomerCommand): RepositoryResult<Customer>

    suspend fun updateCustomer(
        id: String,
        command: CustomerCommand,
    ): RepositoryResult<Customer>

    suspend fun deactivateCustomer(id: String): RepositoryResult<Unit>

    suspend fun activateCustomer(id: String): RepositoryResult<Customer>
}
