package id.dagara.app.ui.dashboard.owner

import id.dagara.app.data.hours.BusinessHours
import id.dagara.app.data.local.database.CachedStoreConfig
import id.dagara.app.data.local.database.DevicePreferences
import id.dagara.app.data.local.database.ReceiptIdentityExtras
import id.dagara.app.data.model.DocumentSettings
import id.dagara.app.data.repository.v1.DashboardReport
import id.dagara.app.navigation.ServerCapability
import id.dagara.app.ui.settings.StoreSummary
import java.io.IOException
import java.time.ZoneId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OwnerSettingsViewModelTest {
    private val source = FakeSource()
    private val owner = ServerCapability.OWNER_DEFAULT_SET

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun rowValues(values: OwnerSettingsValues) = buildOwnerSettingsSections(OwnerSettingsUiState(values = values))
        .flatMap { it.items }.associate { it.id to it.value?.text }

    @Test
    fun `nilai di HP tampil dulu lalu diganti jawaban server`() {
        val answer = CompletableDeferred<StoreSummary?>()
        source.store = { answer.await() }
        val viewModel = OwnerSettingsViewModel(source)

        viewModel.refresh(owner)
        assertEquals("Toko di HP", viewModel.values.value.store?.name)

        answer.complete(StoreSummary("Toko di server"))
        assertEquals("Toko di server", viewModel.values.value.store?.name)
        assertEquals(4, viewModel.values.value.userCount)
    }

    @Test
    fun `tanpa internet nilai di HP tetap tampil dan jumlahnya tidak ditebak`() {
        source.isOffline = true
        val viewModel = OwnerSettingsViewModel(source)

        viewModel.refresh(owner)

        val rows = rowValues(viewModel.values.value)
        assertEquals("Toko di HP", rows[OwnerSettingsItemId.STORE_IDENTITY])
        assertEquals("Tidak dibatasi", rows[OwnerSettingsItemId.BUSINESS_HOURS])
        listOf(OwnerSettingsItemId.PAYMENT, OwnerSettingsItemId.USERS_ACCESS, OwnerSettingsItemId.CASHIER_DEVICES)
            .forEach { assertNull("$it", rows[it]) }
    }

    @Test
    fun `sepulang dari halaman pengaturan nilainya dibaca ulang dan kegagalan tidak menghapusnya`() {
        val viewModel = OwnerSettingsViewModel(source)
        viewModel.refresh(owner)
        source.saved = StoreSummary("Nama baru")
        source.isOffline = true

        viewModel.refresh(owner)

        assertEquals("Nama baru", viewModel.values.value.store?.name)
        assertEquals(4, viewModel.values.value.userCount)
    }

    @Test
    fun `yang tidak diizinkan tidak diminta ke server`() {
        val viewModel = OwnerSettingsViewModel(source)

        viewModel.refresh(ServerCapability.KASIR_DEFAULT_SET - ServerCapability.OWNER_DEFAULT_SET)

        assertEquals(OwnerSettingsValues(device = DevicePreferences()), viewModel.values.value)
        assertTrue(source.asked.toString(), source.asked.all { it == "dashboard" })
    }

    @Test
    fun `pengaturan yang belum pernah sampai di HP dianggap belum diketahui`() {
        assertNull(storeSummaryOf(CachedStoreConfig(), ReceiptIdentityExtras()))

        val summary = storeSummaryOf(CachedStoreConfig(storeName = "Toko"), ReceiptIdentityExtras(showLogoOnReceipt = true, qrisUrl = "/q.png"))
        assertEquals("Logo dinyalakan tetapi gambarnya belum ada", false, summary?.hasReceiptLogo)
        assertEquals(true, summary?.hasQris)
        assertNull(summary?.cashierDiscountLimit)
    }

    private class FakeSource : OwnerSettingsSource {
        var isOffline = false
        var saved = StoreSummary("Toko di HP")
        var store: suspend () -> StoreSummary? = { saved }
        val asked = mutableListOf<String>()
        private val hours = BusinessHours("outlet", isEnabled = false, zone = ZoneId.of("Asia/Jakarta"), days = emptyList())

        private suspend fun <T> online(name: String, answer: suspend () -> T): T {
            asked += name
            if (isOffline) throw IOException("offline")
            return answer()
        }

        override suspend fun savedStore() = saved
        override suspend fun savedHours() = hours
        override suspend fun savedDocuments(): DocumentSettings? = null
        override suspend fun device() = DevicePreferences()
        override suspend fun loadStore() = online("store") { store() }
        override suspend fun loadHours() = online("hours") { hours }
        override suspend fun loadDocuments() = online("documents") { DocumentSettings() }
        override suspend fun loadActiveAccountCount() = online("accounts") { 2 }
        override suspend fun loadUserCount() = online("users") { 4 }
        override suspend fun loadCashierPhoneCount() = online("phones") { 2 }
        override suspend fun loadReviewCount() = online("reviews") { 0 }
        override suspend fun loadDashboard(): DashboardReport? = online("dashboard") { null }
    }
}
