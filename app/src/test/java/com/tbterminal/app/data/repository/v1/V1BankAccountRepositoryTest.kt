package com.tbterminal.app.data.repository.v1

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.tbterminal.app.data.local.database.LocalAppSettingsDataSource
import com.tbterminal.app.data.local.database.TbTerminalDatabase
import com.tbterminal.app.data.remote.ApiEnvelope
import com.tbterminal.app.data.remote.v1.BankAccountUpsertV1RequestDto
import com.tbterminal.app.data.remote.v1.BankAccountV1Api
import com.tbterminal.app.data.remote.v1.BankAccountV1Dto
import com.tbterminal.app.data.remote.v1.DeletedFlagV1Dto
import com.tbterminal.app.data.repository.RepositoryResult
import com.tbterminal.app.data.sync.catalog.CatalogSyncRepository
import kotlinx.coroutines.test.runTest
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
@Config(sdk = [34], application = android.app.Application::class)
class V1BankAccountRepositoryTest {

    private lateinit var database: TbTerminalDatabase
    private lateinit var localDataSource: LocalAppSettingsDataSource

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            TbTerminalDatabase::class.java,
        ).allowMainThreadQueries().build()
        localDataSource = LocalAppSettingsDataSource(database.appSettingDao())
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun listCreateUpdateSwapAndDelete_syncOfflineReceiptCacheByShowOnReceiptAndSortOrder() = runTest {
        val api = FakeBankAccountV1Api()
        val repo = V1BankAccountRepository({ api }, localDataSource)

        val initial = (repo.listBankAccounts() as RepositoryResult.Success).data
        assertEquals(listOf("b1", "b2"), initial.map { it.id })
        // b2 has showOnReceipt = false, so offline cache should only hold b1.
        val cachedInitial = CatalogSyncRepository.decodeBankAccounts(
            localDataSource.getReceiptIdentityExtras().bankAccountsJson
        )
        assertEquals(listOf("b1"), cachedInitial.map { it.id })

        // Create a third account shown on receipt with sortOrder = 0 -> appears first!
        val created = (repo.createBankAccount(
            BankAccountUpsertCommand(
                bankName = "Mandiri",
                accountNumber = "99887766",
                accountHolder = "PT Dagara",
                showOnReceipt = true,
                sortOrder = 0,
                isActive = true,
            )
        ) as RepositoryResult.Success).data
        assertEquals("Mandiri", created.bankName)

        val cachedAfterCreate = CatalogSyncRepository.decodeBankAccounts(
            localDataSource.getReceiptIdentityExtras().bankAccountsJson
        )
        assertEquals(listOf(created.id, "b1"), cachedAfterCreate.map { it.id })

        // Swap sortOrder between created (0) and b1 (1) -> b1 comes first.
        val currentList = (repo.listBankAccounts() as RepositoryResult.Success).data
        val swapped = (repo.swapSortOrder(currentList[0], currentList[1]) as RepositoryResult.Success).data
        assertEquals(listOf("b1", created.id, "b2"), swapped.map { it.id })
        val cachedAfterSwap = CatalogSyncRepository.decodeBankAccounts(
            localDataSource.getReceiptIdentityExtras().bankAccountsJson
        )
        assertEquals(listOf("b1", created.id), cachedAfterSwap.map { it.id })

        // Delete created -> removed from server and offline cache.
        assertTrue(repo.deleteBankAccount(created.id) is RepositoryResult.Success)
        val cachedAfterDelete = CatalogSyncRepository.decodeBankAccounts(
            localDataSource.getReceiptIdentityExtras().bankAccountsJson
        )
        assertEquals(listOf("b1"), cachedAfterDelete.map { it.id })
    }

    @Test
    fun deleteNotFound_returnsClearIndonesianMessage() = runTest {
        val api = FakeBankAccountV1Api().apply { returnNotFound = true }
        val repo = V1BankAccountRepository({ api }, localDataSource)

        val res = repo.deleteBankAccount("missing-id") as RepositoryResult.Error
        assertEquals("BANK_ACCOUNT_NOT_FOUND", res.code)
        assertEquals("Rekening bank tidak ditemukan.", res.message)
    }

    private class FakeBankAccountV1Api : BankAccountV1Api {
        var returnNotFound = false
        private var seq = 3
        private val items = mutableListOf(
            BankAccountV1Dto(
                id = "b1",
                bankName = "BCA",
                accountNumber = "1234567890",
                accountHolder = "PT Dagara",
                showOnReceipt = true,
                sortOrder = 1,
                isActive = true,
            ),
            BankAccountV1Dto(
                id = "b2",
                bankName = "BRI",
                accountNumber = "000111222",
                accountHolder = "PT Dagara",
                showOnReceipt = false,
                sortOrder = 2,
                isActive = true,
            ),
        )

        override suspend fun listBankAccounts(isActive: Boolean?): Response<ApiEnvelope<List<BankAccountV1Dto>>> {
            val filtered = if (isActive == null) items.toList() else items.filter { it.isActive == isActive }
            return Response.success(ApiEnvelope(data = filtered, meta = null))
        }

        override suspend fun createBankAccount(request: BankAccountUpsertV1RequestDto): Response<ApiEnvelope<BankAccountV1Dto>> {
            val created = BankAccountV1Dto(
                id = "b${seq++}",
                outletId = request.outletId,
                bankName = request.bankName,
                accountNumber = request.accountNumber,
                accountHolder = request.accountHolder,
                showOnReceipt = request.showOnReceipt ?: true,
                sortOrder = request.sortOrder ?: 0,
                isActive = request.isActive ?: true,
            )
            items += created
            return Response.success(201, ApiEnvelope(data = created, meta = null))
        }

        override suspend fun updateBankAccount(
            id: String,
            request: BankAccountUpsertV1RequestDto,
        ): Response<ApiEnvelope<BankAccountV1Dto>> {
            val idx = items.indexOfFirst { it.id == id }
            if (idx < 0) return notFoundError()
            val prev = items[idx]
            val updated = prev.copy(
                outletId = request.outletId ?: prev.outletId,
                bankName = request.bankName,
                accountNumber = request.accountNumber,
                accountHolder = request.accountHolder,
                showOnReceipt = request.showOnReceipt ?: prev.showOnReceipt,
                sortOrder = request.sortOrder ?: prev.sortOrder,
                isActive = request.isActive ?: prev.isActive,
            )
            items[idx] = updated
            return Response.success(ApiEnvelope(data = updated, meta = null))
        }

        override suspend fun deleteBankAccount(id: String): Response<ApiEnvelope<DeletedFlagV1Dto>> {
            if (returnNotFound || items.none { it.id == id }) {
                return notFoundError()
            }
            items.removeAll { it.id == id }
            return Response.success(ApiEnvelope(data = DeletedFlagV1Dto(deleted = true), meta = null))
        }

        private fun <T> notFoundError(): Response<T> = Response.error(
            404,
            """{"error":{"code":"BANK_ACCOUNT_NOT_FOUND","message":"not found","details":null},"requestId":"req-1"}"""
                .toResponseBody("application/json".toMediaType()),
        )
    }
}
