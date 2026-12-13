package com.tbterminal.app.ui.products

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tbterminal.app.data.repository.InventoryRepository
import com.tbterminal.app.data.repository.RepositoryResult
import com.tbterminal.app.ui.common.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ProductDetailViewModel(
    private val inventoryRepository: InventoryRepository,
    private val productId: String
) : ViewModel() {
    private val _uiState = MutableStateFlow(ProductDetailUiState())
    val uiState: StateFlow<ProductDetailUiState> = _uiState.asStateFlow()

    init {
        loadDetail()
    }

    fun loadDetail() {
        viewModelScope.launch {
            _uiState.update { state -> state.copy(isLoading = true, errorMessage = null) }

            when (val result = inventoryRepository.getProductDetail(productId)) {
                is RepositoryResult.Success -> {
                    _uiState.update { state ->
                        state.copy(detail = result.data, isLoading = false)
                    }
                }
                is RepositoryResult.Error -> setError(result.message)
                is RepositoryResult.Exception -> setError("Detail produk gagal dimuat karena koneksi bermasalah.")
            }
        }
    }

    fun toggleActiveStatus() {
        val current = _uiState.value.detail?.product ?: return
        if (_uiState.value.isMutating) return
        viewModelScope.launch {
            _uiState.update { state -> state.copy(isMutating = true, actionMessage = null) }
            val result = if (current.isActive) {
                inventoryRepository.deleteProduct(current.id)
            } else {
                inventoryRepository.activateProduct(current.id)
            }
            when (result) {
                is RepositoryResult.Success -> {
                    val nextActive = !current.isActive
                    _uiState.update { state ->
                        val updatedDetail = state.detail?.let { detail ->
                            detail.copy(
                                product = detail.product.copy(isActive = nextActive),
                                stock = detail.stock?.copy(isActive = nextActive)
                            )
                        }
                        state.copy(
                            detail = updatedDetail,
                            isMutating = false,
                            actionMessage = if (nextActive) {
                                "Produk ${current.name} diaktifkan kembali."
                            } else {
                                "Produk ${current.name} dinonaktifkan."
                            }
                        )
                    }
                    loadDetail()
                }
                is RepositoryResult.Error -> {
                    _uiState.update { state ->
                        state.copy(isMutating = false, actionMessage = result.message)
                    }
                }
                is RepositoryResult.Exception -> {
                    _uiState.update { state ->
                        state.copy(
                            isMutating = false,
                            actionMessage = "Status produk gagal diubah karena koneksi bermasalah."
                        )
                    }
                }
            }
        }
    }

    fun clearActionMessage() {
        _uiState.update { state -> state.copy(actionMessage = null) }
    }

    private fun setError(message: String) {
        _uiState.update { state ->
            state.copy(isLoading = false, errorMessage = message)
        }
    }

    companion object {
        fun factory(
            inventoryRepository: InventoryRepository,
            productId: String
        ): ViewModelProvider.Factory {
            return viewModelFactory {
                ProductDetailViewModel(
                    inventoryRepository = inventoryRepository,
                    productId = productId
                )
            }
        }
    }
}
