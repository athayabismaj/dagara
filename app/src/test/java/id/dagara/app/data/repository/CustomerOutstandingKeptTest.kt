package id.dagara.app.data.repository

import android.app.Application
import androidx.room.Room
import id.dagara.app.data.local.customer.CustomerCreditReader
import id.dagara.app.data.local.database.CustomerLocalDataSource
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.database.testContext
import id.dagara.app.data.local.entity.LocalCustomerEntity
import id.dagara.app.data.local.entity.LocalReceivableEntity
import id.dagara.app.data.local.entity.LocalTransactionEntity
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.model.CustomerCommand
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.v1.CatalogV1Api
import id.dagara.app.data.remote.v1.CreateCustomerRequestDto
import id.dagara.app.data.remote.v1.CustomerDataDto
import id.dagara.app.data.remote.v1.UpdateCustomerV1RequestDto
import id.dagara.app.data.repository.v1.V1CustomerRepository
import id.dagara.app.ui.transaksi.barangmasuk.unusedProxy
import java.io.IOException
import java.math.BigDecimal
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Response

/**
 * Server menjawab ubah, aktifkan, dan kiriman ulang pelanggan dengan `outstandingAmount` 0 apa pun piutangnya. Angka itu tidak
 * boleh menjadi patokan batas kredit saat offline.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CustomerOutstandingKeptTest {
    private val database = Room.inMemoryDatabaseBuilder(testContext, TbTerminalDatabase::class.java).allowMainThreadQueries().build()
    private val dao = database.customerDao()
    private val api = ZeroDebtServer()
    private val repository = V1CustomerRepository({ api }, dao, { "android-test" }, clockMillis = { NOW })
    private val credit = CustomerCreditReader(CustomerLocalDataSource(dao)) { database.receivableDao() }

    @After fun tearDown() = database.close()

    /** Budi: batas 1.000.000, piutang 900.000 menurut server, dan 60.000 lagi yang terkirim setelah angka itu dibaca. */
    private suspend fun knowBudi() {
        val customer = dao.upsert(
            LocalCustomerEntity(
                serverId = "budi", clientGeneratedId = "c-budi", name = "Budi", creditLimit = ScaledDecimal2.ofWhole(1_000_000L),
                outstandingAmount = ScaledDecimal2.ofWhole(900_000L), syncStatus = SyncStatus.SYNCED, updatedAt = READ_AT,
            ),
        )
        val sale = database.transactionDao().upsert(
            LocalTransactionEntity(
                clientGeneratedId = "t-1", transactionCode = "TRX-1", occurredAt = READ_AT + 1, syncStatus = SyncStatus.SYNCED,
                syncedAt = READ_AT + 2, subtotal = ScaledDecimal2.ofWhole(60_000L), status = "COMPLETED",
            ),
        )
        database.receivableDao().upsert(
            LocalReceivableEntity(
                clientGeneratedId = "r-1", transactionLocalId = sale, customerLocalId = customer, customerServerId = "budi",
                totalAmount = ScaledDecimal2.ofWhole(60_000L), remainingAmount = ScaledDecimal2.ofWhole(60_000L),
                occurredAt = READ_AT + 1, syncStatus = SyncStatus.SYNCED, status = "UNPAID",
            ),
        )
    }

    private suspend fun assertDebtStillCounted() {
        val now = credit.read("budi")!!
        assertEquals(0, BigDecimal(960_000).compareTo(now.used))
        assertEquals("umur angkanya juga tidak berubah", READ_AT, now.dataAtMillis)
        assertTrue("utang baru 50.000 melewati batas", now.isExceededBy(BigDecimal(50_000)))
    }

    private val command = CustomerCommand("Budi Baru", "0811", null, false, BigDecimal(1_000_000), 14)

    @Test
    fun editingACustomerKeepsTheDebt() = runBlocking {
        knowBudi()

        val result = repository.updateCustomer("budi", command) as RepositoryResult.Success

        assertEquals("Budi Baru", dao.getByServerId("budi")!!.name)
        assertEquals(0, BigDecimal(900_000).compareTo(result.data.outstandingAmount))
        assertDebtStillCounted()
    }

    @Test
    fun activatingACustomerKeepsTheDebt() = runBlocking {
        knowBudi()
        dao.upsert(dao.getByServerId("budi")!!.copy(isActive = false))

        val result = repository.activateCustomer("budi") as RepositoryResult.Success

        assertTrue(dao.getByServerId("budi")!!.isActive)
        assertEquals(0, BigDecimal(900_000).compareTo(result.data.outstandingAmount))
        assertDebtStillCounted()
    }

    /** Pelanggan yang belum pernah ada di HP ini: piutangnya ditanyakan, tidak dianggap 0. */
    @Test
    fun unknownCustomerIsReadFromTheServerInsteadOfAssumedDebtFree() = runBlocking {
        val result = repository.updateCustomer("budi", command) as RepositoryResult.Success

        assertEquals(0, BigDecimal(900_000).compareTo(result.data.outstandingAmount))
        assertEquals(0, BigDecimal(900_000).compareTo(credit.read("budi")!!.outstanding))
    }

    @Test
    fun unknownDebtIsNotStoredAsZero() = runBlocking {
        api.isDetailDown = true

        assertTrue(repository.updateCustomer("budi", command) is RepositoryResult.Success)

        assertNull(credit.read("budi"))
    }

    @Test
    fun resentNewCustomerThatAlreadyOwesIsNotDebtFree() = runBlocking {
        api.createStatus = 200
        repository.createCustomer(command.copy(clientGeneratedId = "c-budi"))
        assertEquals(0, BigDecimal(900_000).compareTo(credit.read("budi")!!.outstanding))

        dao.markDeleted(dao.getByServerId("budi")!!.localId, NOW, SyncStatus.SYNCED)
        database.clearCustomers()
        api.createStatus = 201
        api.isDetailDown = true
        repository.createCustomer(command)
        assertEquals("yang benar-benar baru memang belum berutang", 0, credit.read("budi")!!.outstanding.signum())
    }

    @Test
    fun serverListStillUpdatesTheDebt() = runBlocking {
        knowBudi()

        repository.getCustomerById("budi")

        assertEquals(NOW, credit.read("budi")!!.dataAtMillis)
        assertEquals(0, BigDecimal(900_000).compareTo(credit.read("budi")!!.used))
    }

    private fun TbTerminalDatabase.clearCustomers() = openHelper.writableDatabase.execSQL("DELETE FROM local_customers")

    /** Seperti dagara-be: hanya daftar dan rincian yang menghitung piutang. */
    private class ZeroDebtServer : CatalogV1Api by unusedProxy<CatalogV1Api>() {
        var isDetailDown = false
        var createStatus = 201

        private fun budi(name: String = "Budi", outstanding: Long = 0L) = CustomerDataDto(
            id = "budi", code = "CUS-0001", name = name, creditLimit = 1_000_000L, paymentTermDays = 14, isActive = true,
            createdAt = "2026-01-10T08:00:00Z", updatedAt = "2026-12-15T10:30:00Z", outstandingAmount = outstanding,
        )

        override suspend fun getCustomer(id: String): Response<ApiEnvelope<CustomerDataDto>> {
            if (isDetailDown) throw IOException("offline")
            return Response.success(ApiEnvelope(budi(outstanding = 900_000L)))
        }

        override suspend fun updateCustomer(id: String, request: UpdateCustomerV1RequestDto): Response<ApiEnvelope<CustomerDataDto>> =
            Response.success(ApiEnvelope(budi(name = request.name)))

        override suspend fun activateCustomer(id: String): Response<ApiEnvelope<CustomerDataDto>> = Response.success(ApiEnvelope(budi()))

        override suspend fun createCustomer(request: CreateCustomerRequestDto, deviceId: String?): Response<ApiEnvelope<CustomerDataDto>> =
            Response.success(createStatus, ApiEnvelope(budi(name = request.name)))
    }

    private companion object {
        const val READ_AT = 1_000_000L
        const val NOW = 9_000_000L
    }
}
