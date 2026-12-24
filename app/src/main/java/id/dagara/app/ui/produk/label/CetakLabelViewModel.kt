package id.dagara.app.ui.produk.label

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.printer.label.LabelQueueItem
import id.dagara.app.ui.common.viewModelFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Produk dan toko yang sama-sama sudah dimuat. */
internal data class LabelData(val product: LabelProduct, val store: LabelStore, val loadedAtMillis: Long)

internal data class CetakLabelState(
    val isOpen: Boolean = false,
    val isLoading: Boolean = false,
    val data: LabelData? = null,
    val error: String? = null,
    /** Data dari penyimpanan perangkat: hanya label tanpa harga yang boleh dicetak. */
    val isOffline: Boolean = false,
    val withPrice: Boolean = true,
    val copies: Int = 1,
) {
    val preview: LabelQueueItem? get() = data?.let { it.product.toQueueItem(it.store, withPrice, copies) }
    val canPrint: Boolean get() = data != null && !isLoading && copies in 1..MAX_COPIES && !(withPrice && isOffline)

    companion object {
        const val MAX_COPIES = 999
    }
}

/** Lembar Cetak label untuk satu produk; harganya dimuat ulang setiap kali dibuka. */
internal class CetakLabelViewModel(
    private val productId: String,
    private val source: LabelProductSource,
    createFlow: (CoroutineScope) -> LabelPrintFlow,
    private val nowMillis: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    val printing: LabelPrintFlow = createFlow(viewModelScope)
    private val _state = MutableStateFlow(CetakLabelState())
    val state: StateFlow<CetakLabelState> = _state.asStateFlow()
    private var loadJob: Job? = null

    /** Layar yang diputar memasang lembar ini lagi; isiannya tetap. */
    fun open() {
        if (_state.value.isOpen) return
        _state.value = CetakLabelState(isOpen = true)
        load()
    }

    fun close() {
        loadJob?.cancel()
        printing.answer(LabelAnswer.CANCEL)
        printing.consumeMessage()
        _state.update { it.copy(isOpen = false) }
    }

    fun load() {
        loadJob?.cancel()
        _state.update { it.copy(isLoading = true, error = null) }
        loadJob = viewModelScope.launch {
            val (product, store) = coroutineScope {
                val store = async { source.store() }
                source.one(productId) to store.await()
            }
            val failure = product as? LabelLoad.Failure ?: store as? LabelLoad.Failure
            when {
                product is LabelLoad.Success && store is LabelLoad.Success -> show(product.data, store.data, isOffline = false)
                failure?.isOffline == true -> showSaved(failure.message)
                else -> _state.update { it.copy(isLoading = false, error = failure?.message) }
            }
        }
    }

    private suspend fun showSaved(message: String) {
        val product = source.savedOne(productId)
        if (product == null) _state.update { it.copy(isLoading = false, error = message) }
        else show(product, source.savedStore(), isOffline = true)
    }

    private fun show(product: LabelProduct, store: LabelStore, isOffline: Boolean) = _state.update {
        it.copy(
            isLoading = false,
            data = LabelData(product, store, nowMillis()),
            isOffline = isOffline,
            withPrice = it.withPrice && !isOffline,
        )
    }

    fun setWithPrice(withPrice: Boolean) = _state.update { it.copy(withPrice = withPrice && !it.isOffline) }

    fun setCopies(copies: Int) = _state.update { it.copy(copies = copies.coerceIn(0, CetakLabelState.MAX_COPIES)) }

    fun print(target: LabelTarget) {
        val current = _state.value
        val data = current.data ?: return
        if (!current.canPrint) return
        printing.print(
            target = target,
            request = LabelRequest(listOf(data.product to current.copies), data.store, data.loadedAtMillis, current.withPrice),
            onFresh = { fresh -> fresh.products[productId]?.let { show(it, fresh.store, isOffline = false) } },
        )
    }

    companion object {
        fun factory(productId: String, source: LabelProductSource, createFlow: (CoroutineScope) -> LabelPrintFlow): ViewModelProvider.Factory =
            viewModelFactory { CetakLabelViewModel(productId, source, createFlow) }
    }
}
