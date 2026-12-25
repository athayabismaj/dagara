package id.dagara.app.ui.settings

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.model.StoreSettings
import id.dagara.app.data.model.UpdateStoreSettingsCommand
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.v1.BankAccount
import id.dagara.app.data.repository.v1.BankAccountRepository
import id.dagara.app.data.repository.v1.BankAccountUpsertCommand
import id.dagara.app.data.repository.v1.ReceiptMediaUploadResult
import id.dagara.app.data.repository.v1.StoreSettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class PaymentAndReceiptMediaViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private lateinit var database: TbTerminalDatabase

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), TbTerminalDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor(Runnable::run)
            .setTransactionExecutor(Runnable::run)
            .build()
    }

    @After
    fun tearDown() {
        database.close()
        Dispatchers.resetMain()
    }

    @Test
    fun failedBankChangeKeepsListAndHidesTechnicalError() = runTest(dispatcher) {
        val repository = FakeBankRepository()
        val viewModel = BankAccountsViewModel(repository)
        advanceUntilIdle()

        repository.failure = RepositoryResult.Exception(java.io.IOException("Unable to resolve host"))
        viewModel.setShownOnReceipt(viewModel.uiState.value.accounts.first(), false)
        advanceUntilIdle()

        with(viewModel.uiState.value) {
            assertEquals(listOf("BCA", "BRI"), accounts.map(BankAccount::bankName))
            assertTrue(accounts.first().showOnReceipt)
            assertEquals("Rekening bank gagal diperbarui karena koneksi bermasalah.", error)
            assertFalse(isSaving)
        }
    }

    @Test
    fun moveSwapsWithNeighbourAndIgnoresEdges() = runTest(dispatcher) {
        val repository = FakeBankRepository()
        val viewModel = BankAccountsViewModel(repository)
        advanceUntilIdle()

        viewModel.move(0, -1)
        advanceUntilIdle()
        assertEquals(0, repository.swaps)

        viewModel.move(0, 1)
        advanceUntilIdle()
        assertEquals(listOf("BRI", "BCA"), viewModel.uiState.value.accounts.map(BankAccount::bankName))
    }

    @Test
    fun showLogoReturnsToPreviousValueWhenServerRejects() = runTest(dispatcher) {
        val repository = FakeMediaRepository()
        val viewModel = mediaViewModel(repository)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.showLogoOnReceipt)

        repository.showLogoResult = RepositoryResult.Error("FORBIDDEN", "Akun ini tidak bisa mengubah pengaturan.")
        viewModel.setShowLogo(false)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.showLogoOnReceipt)
        assertEquals("Akun ini tidak bisa mengubah pengaturan.", viewModel.uiState.value.error)
    }

    @Test
    fun unreadableQrisIsKeptButFlagged() = runTest(dispatcher) {
        val viewModel = mediaViewModel(FakeMediaRepository())
        advanceUntilIdle()

        viewModel.uploadQris(ApplicationProvider.getApplicationContext<Context>(), Uri.parse("content://tidak.ada/qris"))
        repeat(20) {
            Thread.sleep(10) // berkas dibaca di Dispatchers.IO
            advanceUntilIdle()
        }

        with(viewModel.uiState.value) {
            assertFalse(isQrisBusy)
            assertTrue(isQrUnreadable)
            assertNull(message)
            assertEquals("https://contoh.id/qris.png", qrisUrl)
        }
    }

    private fun mediaViewModel(repository: StoreSettingsRepository) = ReceiptMediaViewModel(
        repository = repository,
        localSettings = LocalAppSettingsDataSource(database.appSettingDao()),
        mediaCache = null,
        tenantIdProvider = { "tenant-1" },
    )

    private class FakeMediaRepository : StoreSettingsRepository {
        private val settings = StoreSettings(id = "tenant-1", storeName = "TB Dagara", showLogoOnReceipt = true)
        var showLogoResult: RepositoryResult<StoreSettings> = RepositoryResult.Success(settings)

        override suspend fun getStoreSettings() = RepositoryResult.Success(settings)
        override suspend fun updateStoreSettings(command: UpdateStoreSettingsCommand) = error("Tidak boleh mengirim isian teks")
        override suspend fun setShowLogoOnReceipt(show: Boolean) = showLogoResult
        override suspend fun uploadQris(bytes: ByteArray, fileName: String?) =
            RepositoryResult.Success(ReceiptMediaUploadResult(url = "https://contoh.id/qris.png", warnings = listOf("QR_NOT_DETECTED")))
    }

    private class FakeBankRepository : BankAccountRepository {
        private var accounts = listOf(
            BankAccount(id = "1", bankName = "BCA", accountNumber = "123", accountHolder = "Budi", sortOrder = 0),
            BankAccount(id = "2", bankName = "BRI", accountNumber = "456", accountHolder = "Budi", sortOrder = 1),
        )
        var failure: RepositoryResult<Nothing>? = null
        var swaps = 0

        override suspend fun listBankAccounts(isActive: Boolean?) = RepositoryResult.Success(accounts)
        override suspend fun createBankAccount(command: BankAccountUpsertCommand) = failure ?: error("unused")
        override suspend fun updateBankAccount(id: String, command: BankAccountUpsertCommand) = failure ?: error("unused")
        override suspend fun deleteBankAccount(id: String) = failure ?: error("unused")
        override suspend fun swapSortOrder(first: BankAccount, second: BankAccount): RepositoryResult<List<BankAccount>> {
            swaps += 1
            accounts = accounts.reversed()
            return RepositoryResult.Success(accounts)
        }
    }
}
