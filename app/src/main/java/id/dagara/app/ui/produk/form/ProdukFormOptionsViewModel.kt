package id.dagara.app.ui.produk.form

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.kategorisatuan.KategoriSatuanErrorMapper
import id.dagara.app.ui.kategorisatuan.KategoriSatuanFormState
import id.dagara.app.ui.kategorisatuan.KategoriSatuanItem
import id.dagara.app.ui.kategorisatuan.KategoriSatuanSaveCheck
import id.dagara.app.ui.kategorisatuan.KategoriSatuanTab
import id.dagara.app.ui.kategorisatuan.kategoriSatuanCheckSaved
import id.dagara.app.ui.kategorisatuan.kategoriSatuanDuplicateAfterUnknown
import id.dagara.app.ui.kategorisatuan.kategoriSatuanOutcomeUnknown
import id.dagara.app.ui.kategorisatuan.normalizeKategoriSatuanText
import id.dagara.app.ui.kategorisatuan.validateKategoriSatuanForm
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Kolom yang sedang dipilih isinya. */
internal enum class PickerKind(val title: String, val tab: KategoriSatuanTab) {
    CATEGORY("Pilih kategori", KategoriSatuanTab.KATEGORI),
    UNIT("Pilih satuan dasar", KategoriSatuanTab.SATUAN),
    SECOND_UNIT("Pilih satuan kedua", KategoriSatuanTab.SATUAN),
}

@Immutable
internal data class OptionList(
    val items: List<FormOption> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
)

@Immutable
internal data class ProdukFormOptionsState(
    val categories: OptionList = OptionList(isLoading = true),
    val units: OptionList = OptionList(isLoading = true),
    val picker: PickerKind? = null,
    /** Lembar "Tambah baru"; hasilnya langsung terpilih di [addingFor]. */
    val addForm: KategoriSatuanFormState? = null,
    val addingFor: PickerKind? = null,
    /** Terisi sekali setelah kategori atau satuan baru tersimpan. */
    val created: Pair<PickerKind, FormOption>? = null,
) {
    fun listOf(tab: KategoriSatuanTab): OptionList = if (tab == KategoriSatuanTab.KATEGORI) categories else units
}

/** Pilihan kategori dan satuan di formulir produk, termasuk menambah yang baru tanpa meninggalkan formulir. */
internal class ProdukFormOptionsViewModel(private val inventoryRepository: InventoryRepository) : ViewModel() {
    private val _state = MutableStateFlow(ProdukFormOptionsState())
    val state: StateFlow<ProdukFormOptionsState> = _state.asStateFlow()
    private val loads = mutableMapOf<KategoriSatuanTab, Job>()

    init {
        KategoriSatuanTab.entries.forEach(::load)
    }

    fun openPicker(kind: PickerKind) {
        _state.update { it.copy(picker = kind) }
        if (_state.value.listOf(kind.tab).error != null) load(kind.tab)
    }

    fun closePicker() = _state.update { it.copy(picker = null) }

    fun load(tab: KategoriSatuanTab) {
        if (loads[tab]?.isActive == true) return
        loads[tab] = viewModelScope.launch {
            update(tab) { it.copy(isLoading = true, error = null) }
            when (val result = loadAll(tab)) {
                is RepositoryResult.Success -> showLoaded(tab, result.data)
                else -> update(tab) {
                    it.copy(isLoading = false, error = KategoriSatuanErrorMapper.loadFailureMessage(result, tab))
                }
            }
        }
    }

    private fun showLoaded(tab: KategoriSatuanTab, options: List<FormOption>) =
        update(tab) { OptionList(options.sortedBy { option -> option.name.lowercase() }) }

    private suspend fun loadAll(tab: KategoriSatuanTab): RepositoryResult<List<FormOption>> {
        val collected = mutableListOf<FormOption>()
        var page = 1
        while (page <= MAX_PAGES) {
            val (options, totalPages) = when (tab) {
                KategoriSatuanTab.KATEGORI -> when (val result = inventoryRepository.getCategoryPage(page, PAGE_LIMIT, null)) {
                    is RepositoryResult.Success ->
                        result.data.data.filter { it.isActive }.map { FormOption(it.id, it.name) } to result.data.totalPages
                    is RepositoryResult.Error -> return result
                    is RepositoryResult.Exception -> return result
                }
                KategoriSatuanTab.SATUAN -> when (val result = inventoryRepository.getUnitPage(page, PAGE_LIMIT, null)) {
                    is RepositoryResult.Success ->
                        result.data.data.filter { it.isActive }.map { FormOption(it.id, it.name, it.symbol) } to result.data.totalPages
                    is RepositoryResult.Error -> return result
                    is RepositoryResult.Exception -> return result
                }
            }
            collected += options
            if (page >= totalPages) break
            page++
        }
        return RepositoryResult.Success(collected.distinctBy(FormOption::id))
    }

    // ---------- tambah baru ----------

    fun openAdd(kind: PickerKind) =
        _state.update { it.copy(picker = null, addingFor = kind, addForm = KategoriSatuanFormState(tab = kind.tab)) }

    fun closeAdd() {
        val form = _state.value.addForm ?: return
        if (form.saving) return
        _state.update { it.copy(addForm = null, addingFor = null) }
        // Nasib simpanan belum diketahui: pilihan disegarkan supaya hasilnya terlihat di sana.
        if (form.unverified) load(form.tab)
    }

    fun editAddName(value: String) = editAdd { it.copy(name = value, nameError = null, alert = null, sentBefore = false) }

    fun editAddSymbol(value: String) = editAdd { it.copy(symbol = value, symbolError = null, alert = null, sentBefore = false) }

    private fun editAdd(change: (KategoriSatuanFormState) -> KategoriSatuanFormState) =
        _state.update { it.copy(addForm = it.addForm?.takeIf { form -> !form.locked }?.let(change) ?: it.addForm) }

    fun submitAdd() {
        val current = _state.value
        val form = current.addForm ?: return
        val kind = current.addingFor ?: return
        if (form.saving) return
        if (form.unverified) {
            verifyAdd(kind, form)
            return
        }
        val known = current.listOf(form.tab).items.map { KategoriSatuanItem(it.id, it.name, it.symbol) }
        val checked = validateKategoriSatuanForm(form, known)
        if (checked.nameError != null || checked.symbolError != null) {
            _state.update { it.copy(addForm = form.copy(nameError = checked.nameError, symbolError = checked.symbolError)) }
            return
        }
        _state.update { it.copy(addForm = form.copy(saving = true, alert = null)) }
        viewModelScope.launch {
            val name = normalizeKategoriSatuanText(form.name)
            val symbol = normalizeKategoriSatuanText(form.symbol)
            val result: RepositoryResult<FormOption> = when (form.tab) {
                KategoriSatuanTab.KATEGORI -> when (val saved = inventoryRepository.createCategory(name)) {
                    is RepositoryResult.Success -> RepositoryResult.Success(FormOption(saved.data.id, saved.data.name))
                    is RepositoryResult.Error -> saved
                    is RepositoryResult.Exception -> saved
                }
                KategoriSatuanTab.SATUAN -> when (val saved = inventoryRepository.createUnit(name, symbol)) {
                    is RepositoryResult.Success ->
                        RepositoryResult.Success(FormOption(saved.data.id, saved.data.name, saved.data.symbol))
                    is RepositoryResult.Error -> saved
                    is RepositoryResult.Exception -> saved
                }
            }
            if (result is RepositoryResult.Success) {
                onAdded(kind, result.data)
            } else if (kategoriSatuanOutcomeUnknown(result) || kategoriSatuanDuplicateAfterUnknown(form, result)) {
                verifyAdd(kind, form)
            } else {
                val failure = KategoriSatuanErrorMapper.saveFailure(result, form.tab, name, symbol, known)
                _state.update {
                    it.copy(
                        addForm = form.copy(
                            saving = false,
                            nameError = failure.nameError,
                            symbolError = failure.symbolError,
                            alert = failure.alert,
                        ),
                    )
                }
                if (failure.reloadList) load(form.tab)
            }
        }
    }

    private fun onAdded(kind: PickerKind, option: FormOption) {
        update(kind.tab) { it.copy(items = (it.items + option).distinctBy(FormOption::id), error = null) }
        _state.update { it.copy(addForm = null, addingFor = null, created = kind to option) }
    }

    /** Jawaban simpan hilang: cari hasilnya di daftar terbaru, baru boleh kirim lagi. */
    private fun verifyAdd(kind: PickerKind, form: KategoriSatuanFormState) {
        val checking = form.copy(saving = true, unverified = true, sentBefore = true, alert = null)
        _state.update { it.copy(addForm = checking) }
        viewModelScope.launch {
            val loaded = loadAll(form.tab)
            if (loaded !is RepositoryResult.Success) {
                _state.update { it.copy(addForm = checking.copy(saving = false, alert = KategoriSatuanErrorMapper.SAVE_UNKNOWN)) }
                return@launch
            }
            showLoaded(form.tab, loaded.data)
            val check = kategoriSatuanCheckSaved(form, loaded.data.map { KategoriSatuanItem(it.id, it.name, it.symbol) })
            if (check is KategoriSatuanSaveCheck.Saved) {
                onAdded(kind, loaded.data.first { it.id == check.item.id })
            } else {
                _state.update {
                    it.copy(
                        addForm = checking.copy(
                            saving = false, unverified = false, alert = KategoriSatuanErrorMapper.SAVE_NOT_FOUND_IN_LIST,
                        ),
                    )
                }
            }
        }
    }

    fun consumeCreated() = _state.update { it.copy(created = null) }

    private fun update(tab: KategoriSatuanTab, change: (OptionList) -> OptionList) = _state.update {
        if (tab == KategoriSatuanTab.KATEGORI) it.copy(categories = change(it.categories)) else it.copy(units = change(it.units))
    }

    private companion object {
        const val PAGE_LIMIT = 100
        const val MAX_PAGES = 50
    }
}
