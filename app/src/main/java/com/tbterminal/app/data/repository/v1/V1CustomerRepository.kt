package com.tbterminal.app.data.repository.v1

import com.tbterminal.app.data.local.dao.CustomerDao
import com.tbterminal.app.data.local.mapper.toLocalCustomerEntity
import com.tbterminal.app.data.model.Customer
import com.tbterminal.app.data.model.CustomerCommand
import com.tbterminal.app.data.model.CustomerPage
import com.tbterminal.app.data.remote.safeApiCall
import com.tbterminal.app.data.remote.safeUnitApiCall
import com.tbterminal.app.data.remote.v1.CatalogV1Api
import com.tbterminal.app.data.remote.v1.CreateCustomerRequestDto
import com.tbterminal.app.data.remote.v1.CustomerDataDto
import com.tbterminal.app.data.remote.v1.UpdateCustomerV1RequestDto
import com.tbterminal.app.data.repository.CustomerRepository
import com.tbterminal.app.data.repository.RepositoryResult
import com.tbterminal.app.data.repository.toRepositoryResult
import com.tbterminal.app.data.sync.runSuspendCatching
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.UUID

/**
 * Pelanggan kasir & owner lewat `/api/v1/customers`. Hasil disimpan ke Room agar tersedia untuk sesi offline.
 */
class V1CustomerRepository(
    private val catalogApiProvider: () -> CatalogV1Api,
    private val customerDao: CustomerDao,
    private val deviceIdProvider: () -> String,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
) : CustomerRepository {

    override suspend fun getCustomers(page: Int, limit: Int, search: String?, status: String?): RepositoryResult<CustomerPage> {
        val safePage = page.coerceAtLeast(1)
        val safeLimit = limit.coerceIn(1, 100)
        val isActive = when (status?.trim()?.uppercase()) {
            "INACTIVE" -> false
            "ALL" -> null
            else -> true
        }
        return safeApiCall {
            catalogApiProvider().listCustomers(safePage, safeLimit, isActive = isActive, search = search?.trim()?.takeIf(String::isNotEmpty))
        }.toRepositoryResult { envelope ->
            val meta = envelope.paginationMeta()
            val rows = envelope.data.orEmpty()
            rows.forEach { cacheBestEffort(it) }
            RepositoryResult.Success(
                CustomerPage(
                    data = rows.map { it.toCustomer() },
                    total = meta?.total ?: rows.size.toLong(),
                    page = meta?.page ?: safePage,
                    limit = meta?.limit ?: safeLimit,
                    totalPages = meta?.totalPages?.coerceAtLeast(1) ?: 1,
                )
            )
        }
    }

    override suspend fun createCustomer(command: CustomerCommand): RepositoryResult<Customer> {
        val request = CreateCustomerRequestDto(
            name = command.name.trim(),
            phone = command.phone?.trim()?.takeIf(String::isNotEmpty),
            address = command.address?.trim()?.takeIf(String::isNotEmpty),
            isContractor = command.isContractor,
            creditLimit = command.creditLimit.setScale(0, RoundingMode.DOWN).toLong().takeIf { it > 0 },
            paymentTermDays = command.paymentTermDays.takeIf { it > 0 },
            deviceId = deviceIdProvider(),
            clientGeneratedId = UUID.randomUUID().toString(),
        )
        return safeApiCall { catalogApiProvider().createCustomer(request, deviceIdProvider()) }
            .toRepositoryResult { envelope ->
                val dto = envelope.data ?: return@toRepositoryResult RepositoryResult.Error("EMPTY_BODY", "Respons pelanggan kosong.")
                cacheBestEffort(dto)
                RepositoryResult.Success(dto.toCustomer())
            }
    }

    override suspend fun getCustomerById(id: String): RepositoryResult<Customer> =
        safeApiCall { catalogApiProvider().getCustomer(id) }.toRepositoryResult { envelope ->
            val dto = envelope.data ?: return@toRepositoryResult RepositoryResult.Error("CUSTOMER_NOT_FOUND", "Pelanggan tidak ditemukan.")
            cacheBestEffort(dto)
            RepositoryResult.Success(dto.toCustomer())
        }

    override suspend fun updateCustomer(id: String, command: CustomerCommand): RepositoryResult<Customer> {
        val request = UpdateCustomerV1RequestDto(
            name = command.name.trim(),
            phone = command.phone?.trim()?.takeIf(String::isNotEmpty),
            address = command.address?.trim()?.takeIf(String::isNotEmpty),
            isContractor = command.isContractor,
            creditLimit = command.creditLimit.setScale(0, RoundingMode.DOWN).toLong().coerceAtLeast(0L),
            paymentTermDays = command.paymentTermDays.coerceAtLeast(0),
        )
        return safeApiCall { catalogApiProvider().updateCustomer(id, request) }.toRepositoryResult { envelope ->
            val dto = envelope.data ?: return@toRepositoryResult RepositoryResult.Error("EMPTY_BODY", "Respons pelanggan kosong.")
            cacheBestEffort(dto)
            RepositoryResult.Success(dto.toCustomer())
        }
    }

    override suspend fun deactivateCustomer(id: String): RepositoryResult<Unit> {
        val res = safeUnitApiCall { catalogApiProvider().deleteCustomer(id) }.toRepositoryResult {
            RepositoryResult.Success(Unit)
        }
        if (res is RepositoryResult.Success) {
            runSuspendCatching {
                val existing = customerDao.getByServerId(id)
                if (existing != null) {
                    customerDao.upsert(existing.copy(isActive = false, updatedAt = existing.updatedAt))
                }
            }
        }
        return res
    }

    override suspend fun activateCustomer(id: String): RepositoryResult<Customer> {
        val result = safeApiCall { catalogApiProvider().activateCustomer(id) }.toRepositoryResult { envelope ->
            val dto = envelope.data ?: return@toRepositoryResult RepositoryResult.Error("EMPTY_BODY", "Respons pelanggan kosong.")
            cacheBestEffort(dto)
            RepositoryResult.Success(dto.toCustomer())
        }
        if (result is RepositoryResult.Error) {
            if (result.httpStatus == 409 ||
                result.code == "HTTP_409" ||
                result.code.contains("ALREADY_ACTIVE", ignoreCase = true)
            ) {
                return when (val refreshed = getCustomerById(id)) {
                    is RepositoryResult.Success -> {
                        val activeCustomer = refreshed.data.copy(isActive = true)
                        runSuspendCatching {
                            customerDao.getByServerId(id)?.let { existing ->
                                customerDao.upsert(existing.copy(isActive = true))
                            }
                        }
                        RepositoryResult.Success(activeCustomer)
                    }
                    else -> result
                }
            }
            if (result.httpStatus == 404 ||
                result.code == "HTTP_404" ||
                result.code.equals("CUSTOMER_NOT_FOUND", ignoreCase = true) ||
                result.code.equals("NOT_FOUND", ignoreCase = true)
            ) {
                return RepositoryResult.Error(
                    code = "HTTP_404",
                    message = "Pelanggan sudah dihapus atau tidak ditemukan.",
                    httpStatus = result.httpStatus,
                )
            }
        }
        return result
    }

    private suspend fun cacheBestEffort(dto: CustomerDataDto) {
        runSuspendCatching {
            val existing = customerDao.getByServerId(dto.id)
            customerDao.upsert(dto.toLocalCustomerEntity(existing, clockMillis()))
        }
    }
}

internal fun CustomerDataDto.toCustomer(): Customer = Customer(
    id = id,
    name = name,
    phone = phone,
    address = address,
    isContractor = isContractor,
    creditLimit = BigDecimal.valueOf(creditLimit),
    paymentTermDays = paymentTermDays,
    isActive = isActive,
    createdAt = createdAt,
    updatedAt = updatedAt,
    code = code.takeIf(String::isNotBlank),
)
