package id.dagara.app.ui.produk.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.model.ProductCatalogDetail
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.data.repository.ProductCatalogRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.common.viewModelFactory
import id.dagara.app.ui.produk.shared.formatDataAsOf
import id.dagara.app.ui.settings.ProfileToastState
import id.dagara.app.ui.settings.ProfileToastTone
import java.time.LocalDateTime
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal class DetailProdukViewModel(
    private val productId: String,
    access: DetailProdukAccess,
    private val catalogRepository: ProductCatalogRepository,
    private val inventoryRepository: InventoryRepository,
    private val nowProvider: () -> LocalDateTime = LocalDateTime::now,
) : ViewModel() {
    private val _state = MutableStateFlow(DetailProdukUiState(access = access))
    val state: StateFlow<DetailProdukUiState> = _state.asStateFlow()

    private var loadJob: Job? = null
    private var loadedAt: LocalDateTime? = null
    private var toastId = 0L

    /** Layar tampil lagi: pertama kali memuat, berikutnya menyegarkan diam-diam (kembali dari Edit, Opname, …). */
    fun onScreenResumed() = load(showIndicator = false)

    fun onSyncSucceeded() = load(showIndicator = false)

    fun refresh() = load(showIndicator = true)

    fun retry() = load(showIndicator = false)

    fun consumeToast() = _state.update { it.copy(toast = null) }

    fun dismissError() = _state.update { it.copy(error = null) }

    private fun load(showIndicator: Boolean) {
        // Status yang sedang disimpan lebih baru daripada jawaban muat ulang; setelah tersimpan dimuat lagi.
        if (_state.value.pendingActive != null) return
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _state.update {
                it.copy(
                    isLoading = it.detail == null,
                    isRefreshing = showIndicator && it.detail != null,
                    error = null,
                )
            }
            when (val result = catalogRepository.getDetail(productId)) {
                is RepositoryResult.Success -> showFresh(result.data)
                else -> showFailure(result)
            }
        }
    }

    private fun showFresh(detail: ProductCatalogDetail) {
        loadedAt = nowProvider()
        _state.update {
            it.copy(
                detail = detail,
                isLoading = false,
                isRefreshing = false,
                isOffline = false,
                isFromCache = false,
                note = null,
                error = null,
            )
        }
    }

    private suspend fun showFailure(result: RepositoryResult<ProductCatalogDetail>) {
        val offline = ServerUnavailabilityClassifier.isServerUnavailable(result)
        val current = _state.value
        if (offline && current.detail != null) {
            _state.update {
                it.copy(
                    isLoading = false,
                    isRefreshing = false,
                    isOffline = true,
                    note = if (it.isOffline) it.note else offlineNote(loadedAt?.toString()),
                )
            }
            return
        }
        val cached = if (offline) catalogRepository.cachedDetail(productId) else null
        if (cached != null) {
            _state.update {
                it.copy(
                    detail = cached.data,
                    isLoading = false,
                    isRefreshing = false,
                    isOffline = true,
                    isFromCache = true,
                    note = offlineNote(cached.savedAt),
                )
            }
            return
        }
        val message = when {
            offline -> "Detail produk butuh internet. Periksa koneksi, lalu coba lagi."
            result is RepositoryResult.Error -> result.message
            else -> "Detail produk gagal dimuat. Coba lagi."
        }
        _state.update { it.copy(isLoading = false, isRefreshing = false, isOffline = offline, error = message) }
    }

    private fun offlineNote(savedAt: String?): String =
        "Tidak tersambung. ${formatDataAsOf(savedAt, nowProvider().toLocalDate())}. Status dan riwayat harga butuh internet."

    /** Sakelar "Tampil di kasir": posisinya berubah langsung, lalu disesuaikan dengan jawaban server. */
    fun setActive(active: Boolean) {
        val current = _state.value
        val product = current.detail?.product ?: return
        if (current.isOffline || current.pendingActive != null || !current.access.canManage) return
        if (product.isActive == active) return
        loadJob?.cancel()
        _state.update { it.copy(pendingActive = active, isRefreshing = false, isLoading = false) }
        viewModelScope.launch {
            val result: RepositoryResult<*> =
                if (active) inventoryRepository.activateProduct(productId) else inventoryRepository.deleteProduct(productId)
            when {
                result is RepositoryResult.Success -> {
                    finishToggle(active, successMessage(active), ProfileToastTone.SUCCESS)
                    load(showIndicator = false)
                }
                ServerUnavailabilityClassifier.isServerUnavailable(result) -> confirmAfterLostReply(active)
                else -> finishToggle(
                    active = !active,
                    message = (result as? RepositoryResult.Error)?.message ?: "Status produk gagal diubah. Coba lagi.",
                    tone = ProfileToastTone.INFO,
                )
            }
        }
    }

    /** Jawaban hilang di jalan: perubahan mungkin sudah tersimpan, jadi status dibaca ulang dari server. */
    private suspend fun confirmAfterLostReply(active: Boolean) {
        when (val check = catalogRepository.getDetail(productId)) {
            is RepositoryResult.Success -> {
                val saved = check.data.product.isActive == active
                showFresh(check.data)
                finishToggle(
                    active = check.data.product.isActive,
                    message = if (saved) successMessage(active) else "Status belum berubah karena koneksi terputus. Coba lagi.",
                    tone = if (saved) ProfileToastTone.SUCCESS else ProfileToastTone.INFO,
                )
            }
            else -> {
                finishToggle(
                    active = !active,
                    message = "Koneksi terputus. Status produk belum pasti, periksa lagi setelah tersambung.",
                    tone = ProfileToastTone.INFO,
                )
                showFailure(check)
            }
        }
    }

    private fun finishToggle(active: Boolean, message: String, tone: ProfileToastTone) {
        toastId += 1
        _state.update {
            it.copy(
                detail = it.detail?.let { detail -> detail.copy(product = detail.product.copy(isActive = active)) },
                pendingActive = null,
                toast = ProfileToastState(toastId, message, tone),
            )
        }
    }

    private fun successMessage(active: Boolean) = if (active) ACTIVATED_MESSAGE else DEACTIVATED_MESSAGE

    companion object {
        fun factory(
            productId: String,
            access: DetailProdukAccess,
            catalogRepository: ProductCatalogRepository,
            inventoryRepository: InventoryRepository,
        ): ViewModelProvider.Factory = viewModelFactory {
            DetailProdukViewModel(productId, access, catalogRepository, inventoryRepository)
        }
    }
}
