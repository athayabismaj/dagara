package id.dagara.app.ui.settings

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.repository.v1.V1StoreSettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Tiap halaman hanya mengubah kolom miliknya, walau halaman lain disimpan dari data yang sudah lama dibuka. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class StoreSettingsPagesTest {
    private val dispatcher = StandardTestDispatcher()
    private val server = FakeSettingsServer()
    private lateinit var database: TbTerminalDatabase
    private lateinit var localSettings: LocalAppSettingsDataSource

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), TbTerminalDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor(Runnable::run)
            .setTransactionExecutor(Runnable::run)
            .build()
        localSettings = LocalAppSettingsDataSource(database.appSettingDao())
    }

    @After
    fun tearDown() {
        database.close()
        Dispatchers.resetMain()
    }

    @Test
    fun pagesOpenedTogetherAndSavedInTurn_doNotOverwriteEachOther() = runTest(dispatcher) {
        val tax = openPage(StoreSettingsPage.TAX)
        val receipt = openPage(StoreSettingsPage.RECEIPT)
        val discount = openPage(StoreSettingsPage.DISCOUNT)
        val rounding = openPage(StoreSettingsPage.ROUNDING)

        tax.edit { copy(taxRate = "12") }
        saveAndExpectSuccess(tax)
        receipt.edit { copy(receiptFooter = "Sampai jumpa") }
        saveAndExpectSuccess(receipt)
        discount.edit { copy(cashierDiscountLimit = "7,5") }
        saveAndExpectSuccess(discount)
        rounding.edit { copy(cashRoundingUnit = 500) }
        saveAndExpectSuccess(rounding)

        with(server.settings) {
            assertEquals("TB Lama", outlet.name)
            assertEquals("Jl. Lama 1", outlet.address)
            assertEquals("0812", outlet.phone)
            assertEquals("Cabang Utara", outlet.branchLabel)
            assertEquals("Header lama", outlet.receiptHeader)
            assertEquals("Sampai jumpa", outlet.receiptFooter)
            assertTrue(outlet.showLogoOnReceipt)
            assertEquals(12.0, taxRate, 0.0)
            assertEquals(500, cashRoundingUnit)
            assertEquals(7.5, cashierDiscountLimitPct, 0.0)
        }
    }

    /** Tidak bisa diubah dari aplikasi, tetapi nilai yang sudah ada di server tidak boleh ikut hilang. */
    @Test
    fun valuesNotShownInTheAppAreSentBackUnchanged() = runTest(dispatcher) {
        saveAndExpectSuccess(openPage(StoreSettingsPage.TAX).apply { edit { copy(taxEnabled = false) } })
        saveAndExpectSuccess(openPage(StoreSettingsPage.DISCOUNT).apply { edit { copy(cashierDiscountLimit = "5") } })
        saveAndExpectSuccess(openPage(StoreSettingsPage.ROUNDING).apply { edit { copy(cashRoundingUnit = 100) } })

        assertEquals(3, server.settingsPuts)
        assertEquals("01.234", server.settings.npwp)
        assertEquals(30, server.settings.offlinePinValidDays)
        assertEquals(12, server.settings.managerApprovalTtlMinutes)
    }

    @Test
    fun eachPageCallsOnlyTheEndpointItOwns() = runTest(dispatcher) {
        saveAndExpectSuccess(openPage(StoreSettingsPage.RECEIPT).apply { edit { copy(receiptHeader = "Halo") } })
        assertEquals(0, server.settingsPuts)
        assertEquals(1, server.outletPuts)

        saveAndExpectSuccess(openPage(StoreSettingsPage.TAX).apply { edit { copy(taxLabel = "Pajak") } })
        saveAndExpectSuccess(openPage(StoreSettingsPage.DISCOUNT).apply { edit { copy(cashierDiscountLimit = "7,5") } })
        assertEquals(2, server.settingsPuts)
        assertEquals(1, server.outletPuts)
        assertEquals(7.5, server.settings.cashierDiscountLimitPct, 0.0)
    }

    @Test
    fun valuesOutsideServerLimitsAreRejectedBeforeSending() = runTest(dispatcher) {
        val discount = openPage(StoreSettingsPage.DISCOUNT)
        discount.edit { copy(cashierDiscountLimit = "100.5") }
        discount.save()
        advanceUntilIdle()
        assertEquals(setOf(StoreSettingsField.CASHIER_DISCOUNT), discount.uiState.value.fieldErrors.keys)

        val tax = openPage(StoreSettingsPage.TAX)
        tax.edit { copy(taxLabel = "9".repeat(51)) }
        tax.save()
        advanceUntilIdle()
        assertEquals(setOf(StoreSettingsField.TAX_LABEL), tax.uiState.value.fieldErrors.keys)

        assertEquals(0, server.settingsPuts)
    }

    @Test
    fun failedLoadCannotBeSavedOverServerValues() = runTest(dispatcher) {
        server.isDown = true
        val tax = openPage(StoreSettingsPage.TAX)
        assertFalse(tax.uiState.value.isLoaded)
        assertEquals("Internetnya putus. Periksa internet, lalu coba lagi.", tax.uiState.value.loadError)

        server.isDown = false
        tax.edit { copy(taxLabel = "Kosong") }
        tax.save()
        advanceUntilIdle()

        assertEquals(0, server.settingsPuts)
        assertEquals(11.0, server.settings.taxRate, 0.0)
    }

    private fun TestScope.openPage(page: StoreSettingsPage): StoreSettingsViewModel {
        val repository = V1StoreSettingsRepository(
            settingsApiProvider = { server },
            outletApiProvider = { server.outlets },
            localAppSettingsDataSource = localSettings,
            ioDispatcher = dispatcher,
        )
        return StoreSettingsViewModel(page, repository, localSettings).also { advanceUntilIdle() }
    }

    private fun TestScope.saveAndExpectSuccess(viewModel: StoreSettingsViewModel) {
        viewModel.save()
        advanceUntilIdle()
        val state = viewModel.uiState.value
        assertTrue(state.isSaved)
        assertTrue(state.fieldErrors.isEmpty())
        assertFalse(state.hasChanges)
    }
}
