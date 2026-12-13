package com.tbterminal.app.data.repository

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.tbterminal.app.data.local.database.TbTerminalDatabase
import com.tbterminal.app.data.model.CustomerCommand
import com.tbterminal.app.data.remote.ApiEnvelope
import com.tbterminal.app.data.remote.v1.CatalogV1Api
import com.tbterminal.app.data.remote.v1.CreateCustomerRequestDto
import com.tbterminal.app.data.remote.v1.CustomerDataDto
import com.tbterminal.app.data.remote.v1.UpdateCustomerV1RequestDto
import com.tbterminal.app.data.repository.v1.V1CustomerRepository
import java.io.IOException
import java.math.BigDecimal
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Response

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CustomerRepositoryActivateTest {
    private lateinit var database: TbTerminalDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, TbTerminalDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun repo(api: FakeCatalogApi) = V1CustomerRepository(
        catalogApiProvider = { api },
        customerDao = database.customerDao(),
        deviceIdProvider = { "android-test" },
    )

    @Test
    fun activateCustomerSuccessCallsPatchActivateAndReturnsActiveCustomer() = runBlocking {
        val api = FakeCatalogApi().apply {
            activateHandler = { id ->
                Response.success(ApiEnvelope(data = sampleCustomerDto(id = id, isActive = true)))
            }
        }
        val result = repo(api).activateCustomer("cust-01")

        assertTrue(result is RepositoryResult.Success)
        val customer = (result as RepositoryResult.Success).data
        assertEquals("cust-01", customer.id)
        assertEquals("CUS-0001", customer.code)
        assertTrue(customer.isActive)
        assertEquals(listOf("cust-01"), api.activateCalls)
    }

    @Test
    fun activateCustomerConflict409RefreshesCustomerAndReturnsSuccess() = runBlocking {
        val api = FakeCatalogApi().apply {
            activateHandler = {
                Response.error(
                    409,
                    """{"error":{"code":"ALREADY_ACTIVE","message":"Pelanggan sudah aktif."}}"""
                        .toResponseBody("application/json".toMediaType()),
                )
            }
            detailHandler = { id ->
                Response.success(ApiEnvelope(data = sampleCustomerDto(id = id, isActive = true)))
            }
        }
        val result = repo(api).activateCustomer("cust-01")

        assertTrue(result is RepositoryResult.Success)
        assertTrue((result as RepositoryResult.Success).data.isActive)
        assertEquals(listOf("cust-01"), api.activateCalls)
        assertEquals(listOf("cust-01"), api.detailCalls)
    }

    @Test
    fun activateCustomer404ReturnsNotFoundErrorMessage() = runBlocking {
        val api = FakeCatalogApi().apply {
            activateHandler = {
                Response.error(
                    404,
                    """{"error":{"code":"CUSTOMER_NOT_FOUND","message":"Customer not found"}}"""
                        .toResponseBody("application/json".toMediaType()),
                )
            }
        }
        val result = repo(api).activateCustomer("cust-deleted")

        assertTrue(result is RepositoryResult.Error)
        val err = result as RepositoryResult.Error
        assertEquals("HTTP_404", err.code)
        assertEquals("Pelanggan sudah dihapus atau tidak ditemukan.", err.message)
    }

    @Test
    fun activateCustomerNetworkFailureReturnsConnectionInterruptedError() = runBlocking {
        val api = FakeCatalogApi().apply {
            activateHandler = { throw IOException("offline") }
        }
        val result = repo(api).activateCustomer("cust-01")

        assertTrue(result is RepositoryResult.Error)
        assertEquals("CONNECTION_INTERRUPTED", (result as RepositoryResult.Error).code)
    }

    @Test
    fun deactivateCustomerUsesDeleteEndpoint() = runBlocking {
        val api = FakeCatalogApi()
        val result = repo(api).deactivateCustomer("cust-01")

        assertTrue(result is RepositoryResult.Success)
        assertEquals(listOf("cust-01"), api.deactivateCalls)
    }

    @Test
    fun updateCustomerSerializesExplicitFalseAndZeroFieldsAndMapsCode() = runBlocking {
        val api = FakeCatalogApi().apply {
            updateHandler = { id, request ->
                Response.success(
                    ApiEnvelope(
                        sampleCustomerDto(id = id, isActive = true).copy(
                            name = request.name,
                            isContractor = request.isContractor,
                            creditLimit = request.creditLimit,
                            paymentTermDays = request.paymentTermDays,
                        ),
                    ),
                )
            }
        }
        val result = repo(api).updateCustomer(
            id = "cust-01",
            command = CustomerCommand(
                name = "Budi Baru",
                phone = "08111",
                address = "Jl. Baru",
                isContractor = false,
                creditLimit = BigDecimal.ZERO,
                paymentTermDays = 0,
            ),
        ) as RepositoryResult.Success

        assertEquals("CUS-0001", result.data.code)
        val (sentId, sentReq) = api.updateCalls.single()
        assertEquals("cust-01", sentId)
        val rawJson = Json { encodeDefaults = false }.encodeToString(sentReq)
        assertTrue(rawJson.contains(""""isContractor":false"""))
        assertTrue(rawJson.contains(""""creditLimit":0"""))
        assertTrue(rawJson.contains(""""paymentTermDays":0"""))
    }

    private fun sampleCustomerDto(id: String, isActive: Boolean) = CustomerDataDto(
        id = id,
        code = "CUS-0001",
        name = "Budi Santoso",
        phone = "081234567890",
        address = "Jl. Sudirman No. 45",
        isContractor = true,
        creditLimit = 5_000_000L,
        paymentTermDays = 14,
        isActive = isActive,
        createdAt = "2026-01-10T08:00:00Z",
        updatedAt = "2026-02-15T10:30:00Z",
    )

    private class FakeCatalogApi : CatalogV1Api {
        val activateCalls = mutableListOf<String>()
        val deactivateCalls = mutableListOf<String>()
        val detailCalls = mutableListOf<String>()
        val updateCalls = mutableListOf<Pair<String, UpdateCustomerV1RequestDto>>()
        var activateHandler: suspend (String) -> Response<ApiEnvelope<CustomerDataDto>> = {
            Response.error(500, "unconfigured".toResponseBody())
        }
        var detailHandler: suspend (String) -> Response<ApiEnvelope<CustomerDataDto>> = {
            Response.error(500, "unconfigured".toResponseBody())
        }
        var updateHandler: suspend (String, UpdateCustomerV1RequestDto) -> Response<ApiEnvelope<CustomerDataDto>> = { _, _ ->
            Response.error(500, "unconfigured".toResponseBody())
        }

        override suspend fun listProducts(page: Int, limit: Int, updatedSince: String?, isActive: Boolean?) = error("unused")
        override suspend fun listCategories(page: Int, limit: Int, updatedSince: String?, isActive: Boolean?) = error("unused")
        override suspend fun listUnits(page: Int, limit: Int, updatedSince: String?, isActive: Boolean?) = error("unused")
        override suspend fun listCustomers(page: Int, limit: Int, updatedSince: String?, isActive: Boolean?, search: String?) = error("unused")
        override suspend fun listStock(page: Int, limit: Int, search: String?, isActive: Boolean?, updatedSince: String?) = error("unused")
        override suspend fun createCustomer(request: CreateCustomerRequestDto, deviceId: String?) = error("unused")
        override suspend fun updateCustomer(id: String, request: UpdateCustomerV1RequestDto): Response<ApiEnvelope<CustomerDataDto>> {
            updateCalls += id to request
            return updateHandler(id, request)
        }

        override suspend fun getCustomer(id: String): Response<ApiEnvelope<CustomerDataDto>> {
            detailCalls += id
            return detailHandler(id)
        }

        override suspend fun deleteCustomer(id: String): Response<Unit> {
            deactivateCalls += id
            return Response.success(Unit)
        }

        override suspend fun activateCustomer(id: String): Response<ApiEnvelope<CustomerDataDto>> {
            activateCalls += id
            return activateHandler(id)
        }
    }
}
