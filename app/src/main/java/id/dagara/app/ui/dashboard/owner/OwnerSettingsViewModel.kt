package id.dagara.app.ui.dashboard.owner

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.hours.BusinessHours
import id.dagara.app.data.local.database.DevicePreferences
import id.dagara.app.data.model.DocumentSettings
import id.dagara.app.data.repository.v1.DashboardReport
import id.dagara.app.data.sync.runSuspendCatching
import id.dagara.app.navigation.AppAccessPolicy
import id.dagara.app.navigation.AppCapability
import id.dagara.app.ui.common.viewModelFactory
import id.dagara.app.ui.settings.StoreSummary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Isi baris menu Pengaturan. `null` = belum diketahui, jadi barisnya hanya menampilkan penjelasan. */
@Immutable
internal data class OwnerSettingsValues(
    val store: StoreSummary? = null,
    val hours: BusinessHours? = null,
    val documents: DocumentSettings? = null,
    val device: DevicePreferences? = null,
    val activeAccountCount: Int? = null,
    val userCount: Int? = null,
    val cashierPhoneCount: Int? = null,
    val reviewCount: Int? = null,
)

/** Sumber isi menu. Fungsi `load…` butuh internet dan menjawab `null` bila gagal. */
internal interface OwnerSettingsSource {
    suspend fun savedStore(): StoreSummary?
    suspend fun savedHours(): BusinessHours?
    suspend fun savedDocuments(): DocumentSettings?
    suspend fun device(): DevicePreferences
    suspend fun loadStore(): StoreSummary?
    suspend fun loadHours(): BusinessHours?
    suspend fun loadDocuments(): DocumentSettings?
    suspend fun loadActiveAccountCount(): Int?
    suspend fun loadUserCount(): Int?
    suspend fun loadCashierPhoneCount(): Int?
    suspend fun loadReviewCount(): Int?
    suspend fun loadDashboard(): DashboardReport?
}

/** Nilai yang tersimpan di HP tampil lebih dulu, lalu diganti jawaban server satu per satu. */
internal class OwnerSettingsViewModel(private val source: OwnerSettingsSource) : ViewModel() {
    private val _values = MutableStateFlow(OwnerSettingsValues())
    val values: StateFlow<OwnerSettingsValues> = _values.asStateFlow()
    private val _dashboard = MutableStateFlow<DashboardReport?>(null)
    val dashboard: StateFlow<DashboardReport?> = _dashboard.asStateFlow()
    private var refreshing: Job? = null

    /** Dipanggil setiap kali menu tampil, jadi nilainya baru sepulang dari halaman pengaturan. */
    fun refresh(capabilities: Set<String>) {
        refreshing?.cancel()
        refreshing = viewModelScope.launch {
            val canSetStore = AppAccessPolicy.can(capabilities, AppCapability.STORE_SETTINGS)
            show({ source.device() }) { copy(device = it) }
            if (canSetStore) {
                show({ source.savedStore() }) { copy(store = it) }
                show({ source.savedHours() }) { copy(hours = it) }
                show({ source.savedDocuments() }) { copy(documents = it) }
                load({ source.loadStore() }) { copy(store = it) }
                load({ source.loadHours() }) { copy(hours = it) }
                load({ source.loadDocuments() }) { copy(documents = it) }
                load({ source.loadActiveAccountCount() }) { copy(activeAccountCount = it) }
            }
            if (AppAccessPolicy.can(capabilities, AppCapability.USER_MANAGEMENT)) {
                load({ source.loadUserCount() }) { copy(userCount = it) }
            }
            if (AppAccessPolicy.can(capabilities, AppCapability.MANAGE_CASHIER_DEVICES)) {
                load({ source.loadCashierPhoneCount() }) { copy(cashierPhoneCount = it) }
            }
            if (AppAccessPolicy.can(capabilities, AppCapability.SYNC)) {
                load({ source.loadReviewCount() }) { copy(reviewCount = it) }
            }
            launch { attempt { source.loadDashboard() }?.let { _dashboard.value = it } }
        }
    }

    private fun <T : Any> CoroutineScope.load(read: suspend () -> T?, put: OwnerSettingsValues.(T) -> OwnerSettingsValues) =
        launch { show(read, put) }

    /** Yang gagal dibaca tidak menghapus nilai yang sudah tampil. */
    private suspend fun <T : Any> show(read: suspend () -> T?, put: OwnerSettingsValues.(T) -> OwnerSettingsValues) {
        attempt(read)?.let { value -> _values.update { it.put(value) } }
    }

    private suspend fun <T : Any> attempt(read: suspend () -> T?): T? = runSuspendCatching { read() }.getOrNull()

    companion object {
        fun factory(source: OwnerSettingsSource): ViewModelProvider.Factory = viewModelFactory { OwnerSettingsViewModel(source) }
    }
}
