package id.dagara.app.ui.produk.shared

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import id.dagara.app.data.model.OutletSummary
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.data.repository.RepositoryResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Daftar outlet aktif untuk pemilih outlet. Kosong selama belum termuat atau gagal. */
internal class OutletChoiceViewModel(private val repository: InventoryRepository) : ViewModel() {
    private val _outlets = MutableStateFlow<List<OutletSummary>>(emptyList())
    val outlets: StateFlow<List<OutletSummary>> = _outlets.asStateFlow()
    private var job: Job? = null

    /** Aman dipanggil setiap layar tampil; daftar yang sudah ada tidak dikosongkan. */
    fun load() {
        if (job?.isActive == true) return
        job = viewModelScope.launch {
            val result = repository.getOutlets()
            if (result is RepositoryResult.Success) _outlets.value = result.data.filter(OutletSummary::isActive)
        }
    }

    companion object {
        fun factory(repository: InventoryRepository): ViewModelProvider.Factory =
            viewModelFactory { initializer { OutletChoiceViewModel(repository) } }
    }
}
