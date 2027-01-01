package id.dagara.app.ui.settings

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.model.StoreSettings
import id.dagara.app.data.model.UpdateStoreSettingsCommand
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.v1.StoreSettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.After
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
class StoreSettingsValidationErrorTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var db: TbTerminalDatabase
    private lateinit var localSettings: LocalAppSettingsDataSource

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, TbTerminalDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor(Runnable::run)
            .setTransactionExecutor(Runnable::run)
            .build()
        localSettings = LocalAppSettingsDataSource(db.appSettingDao())
    }

    @After
    fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    @Test
    fun outletValidationErrorRoutesByDetailsFieldIgnoringMessageText() = runTest(testDispatcher) {
        val fakeRepo = FakeStoreSettingsRepository()
        val vm = StoreIdentityViewModel(fakeRepo, localSettings, mediaCache = null) { null }
        advanceUntilIdle()

        // Server mengirim VALIDATION_ERROR untuk branchLabel, tetapi teks message sengaja menyesatkan.
        fakeRepo.updateResult = RepositoryResult.Error(
            code = ApiErrorCodes.VALIDATION_ERROR,
            message = "Nama toko tidak boleh kosong",
            details = buildJsonObject {
                put("field", "branchLabel")
                put("reason", "too_long")
            },
        )
        vm.open(IdentityField.BRANCH)
        vm.type("Cabang Panjang")
        vm.save()
        advanceUntilIdle()

        val branchError = vm.uiState.value.fieldError.orEmpty()
        assertTrue(branchError.contains("Nama cabang"))
        assertTrue(branchError.contains("panjang"))

        // Mengetik lagi menghapus pesan di bawah kolom.
        vm.type("Cabang Baru")
        assertNull(vm.uiState.value.fieldError)

        // Error field address dari server.
        fakeRepo.updateResult = RepositoryResult.Error(
            code = ApiErrorCodes.VALIDATION_ERROR,
            message = "Telepon salah",
            details = buildJsonObject {
                put("field", "address")
                put("reason", "control_char")
            },
        )
        vm.close()
        vm.open(IdentityField.ADDRESS)
        vm.type("Jl. Baru")
        vm.save()
        advanceUntilIdle()

        val addressError = vm.uiState.value.fieldError.orEmpty()
        assertTrue(addressError.contains("Alamat toko"))
        assertTrue(addressError.contains("tanda khusus"))
    }

    private class FakeStoreSettingsRepository : StoreSettingsRepository {
        var updateResult: RepositoryResult<StoreSettings>? = null

        override suspend fun getStoreSettings(): RepositoryResult<StoreSettings> =
            RepositoryResult.Success(
                StoreSettings(
                    id = "tenant-1",
                    storeName = "TB Dagara",
                    branchLabel = "Cabang Timur",
                    address = "Jl. Merdeka 1",
                    phone = "08123456789",
                ),
            )

        override suspend fun updateStoreSettings(
            command: UpdateStoreSettingsCommand,
        ): RepositoryResult<StoreSettings> =
            updateResult ?: RepositoryResult.Success(
                StoreSettings(
                    id = "tenant-1",
                    storeName = command.storeName.orEmpty(),
                    branchLabel = command.branchLabel,
                    address = command.address,
                    phone = command.phone,
                ),
            )
    }
}
