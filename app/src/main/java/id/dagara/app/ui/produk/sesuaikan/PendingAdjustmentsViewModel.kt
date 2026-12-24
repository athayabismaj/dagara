package id.dagara.app.ui.produk.sesuaikan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Penyesuaian yang belum pasti tersimpan, untuk ditampilkan di halaman Stok sampai dipastikan. */
internal class PendingAdjustmentsViewModel(private val pending: PendingAdjustments) : ViewModel() {
    private val _items = MutableStateFlow<List<OtherAdjustment>>(emptyList())
    val items: StateFlow<List<OtherAdjustment>> = _items.asStateFlow()

    fun refresh() {
        viewModelScope.launch { _items.value = pending.all().map { it.toOther(OtherStatus.UNCONFIRMED) } }
    }
}
