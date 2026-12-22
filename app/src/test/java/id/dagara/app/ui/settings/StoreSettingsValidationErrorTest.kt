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
            .build()
        localSettings = LocalAppSettingsDataSource(db.appSettingDao())
    }

    @After
    fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    @Test
    fun outletValidationErrorRoutesByDetailsFieldIgnoringMessageText() = runTest {
        val fakeRepo = FakeStoreSettingsRepository()
        val vm = SettingsViewModel(
            storeSettingsRepository = fakeRepo,
            localAppSettingsDataSource = localSettings,
            loadRemoteSettings = false,
            userRole = "OWNER",
        )
        vm.onStoreNameChanged("TB Dagara")
        vm.onBranchLabelChanged("Cabang Timur")
        vm.onAddressChanged("Jl. Merdeka 1")
        vm.onPhoneChanged("08123456789")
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
        vm.saveStoreSettings()
        advanceUntilIdle()

        assertNull(vm.uiState.value.error)
        assertNull(vm.uiState.value.fieldErrors["name"])
        assertTrue(vm.uiState.value.fieldErrors["branchLabel"].orEmpty().contains("Label cabang"))
        assertTrue(vm.uiState.value.fieldErrors["branchLabel"].orEmpty().contains("panjang"))

        // Mengedit branchLabel menghapus error kolom tersebut.
        vm.onBranchLabelChanged("Cabang Baru")
        assertNull(vm.uiState.value.fieldErrors["branchLabel"])

        // Error field address dari server.
        fakeRepo.updateResult = RepositoryResult.Error(
            code = ApiErrorCodes.VALIDATION_ERROR,
            message = "Telepon salah",
            details = buildJsonObject {
                put("field", "address")
                put("reason", "control_char")
            },
        )
        vm.saveStoreSettings()
        advanceUntilIdle()

        assertNull(vm.uiState.value.error)
        assertNull(vm.uiState.value.fieldErrors["phone"])
        assertTrue(vm.uiState.value.fieldErrors["address"].orEmpty().contains("Alamat toko"))
        assertTrue(vm.uiState.value.fieldErrors["address"].orEmpty().contains("karakter kontrol"))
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
                    storeName = command.storeName,
                    branchLabel = command.branchLabel,
                    address = command.address,
                    phone = command.phone,
                ),
            )
    }
}
