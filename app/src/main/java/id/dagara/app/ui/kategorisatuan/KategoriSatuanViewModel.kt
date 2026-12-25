package id.dagara.app.ui.kategorisatuan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.validation.limitChars
import id.dagara.app.ui.common.viewModelFactory
import id.dagara.app.ui.settings.ProfileToastState
import id.dagara.app.ui.settings.ProfileToastTone
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Penyimpan tab terakhir di perangkat (implementasi: `LocalAppSettingsDataSource`). */
internal interface KategoriSatuanTabPreference {
    suspend fun read(): String?
    suspend fun write(key: String)
}

/**
 * Halaman Kategori & satuan. Memuat kedua daftar lengkap (wajib online, sama dengan halaman lama),
 * lalu menyaring di klien untuk pencarian satu kata di dua tab. Daftar selalu dimuat penuh tanpa `updatedSince`
 * dan menimpa isi lama, karena `productCount` tidak ikut delta sync (perubahannya tidak mengubah `updatedAt`). Simpan dan hapus lewat endpoint yang sama
 * dengan halaman lama; pesan gagal dari [KategoriSatuanErrorMapper].
 */
internal class KategoriSatuanViewModel(
    private val inventoryRepository: InventoryRepository,
    private val tabPreference: KategoriSatuanTabPreference?,
    initialTab: KategoriSatuanTab?,
) : ViewModel() {

    private val _uiState = MutableStateFlow(KategoriSatuanUiState(activeTab = initialTab ?: KategoriSatuanTab.KATEGORI))
    val uiState: StateFlow<KategoriSatuanUiState> = _uiState.asStateFlow()

    private var sequence = 0L
    private fun nextId(): Long = ++sequence

    init {
        viewModelScope.launch {
            if (initialTab != null) {
                saveTab(initialTab)
            } else {
                val saved = runCatching { tabPreference?.read() }.getOrNull()
                KategoriSatuanTab.fromKey(saved)?.let { tab -> _uiState.update { it.copy(activeTab = tab) } }
            }
        }
        load(KategoriSatuanTab.KATEGORI)
        load(KategoriSatuanTab.SATUAN)
    }

    // ---------- muat ----------

    private fun load(tab: KategoriSatuanTab, silent: Boolean = false) {
        if (!silent) {
            updateTab(tab) { it.copy(status = KategoriSatuanLoadStatus.LOADING, loadErrorMessage = null) }
        }
        viewModelScope.launch {
            when (val result = loadAll(tab)) {
                is RepositoryResult.Success -> showLoaded(tab, result.data)
                else -> if (!silent || _uiState.value.data(tab).status != KategoriSatuanLoadStatus.LOADED) {
                    updateTab(tab) {
                        it.copy(
                            status = KategoriSatuanLoadStatus.FAILED,
                            loadErrorMessage = KategoriSatuanErrorMapper.loadFailureMessage(result, tab),
                        )
                    }
                }
            }
        }
    }

    private fun showLoaded(tab: KategoriSatuanTab, loaded: Pair<List<KategoriSatuanItem>, Long>) = updateTab(tab) {
        KategoriSatuanTabData(
            items = sortKategoriSatuan(loaded.first),
            total = loaded.second,
            status = KategoriSatuanLoadStatus.LOADED,
        )
    }

    /** Semua halaman (limit 100) sampai `totalPages`; jumlah tab dari `meta.total`. */
    private suspend fun loadAll(tab: KategoriSatuanTab): RepositoryResult<Pair<List<KategoriSatuanItem>, Long>> {
        val collected = mutableListOf<KategoriSatuanItem>()
        var page = 1
        var total = 0L
        while (page <= MAX_PAGES) {
            val result: RepositoryResult<PageSlice> = when (tab) {
                KategoriSatuanTab.KATEGORI -> inventoryRepository.getCategoryPage(page = page, limit = PAGE_LIMIT, search = null)
                    .mapPage { PageSlice(it.data.map { c -> c.toKategoriSatuanItem() }, it.total, it.totalPages) }
                KategoriSatuanTab.SATUAN -> inventoryRepository.getUnitPage(page = page, limit = PAGE_LIMIT, search = null)
                    .mapPage { PageSlice(it.data.map { u -> u.toKategoriSatuanItem() }, it.total, it.totalPages) }
            }
            val slice = when (result) {
                is RepositoryResult.Success -> result.data
                is RepositoryResult.Error -> return result
                is RepositoryResult.Exception -> return result
            }
            collected += slice.items
            total = slice.total
            if (page >= slice.totalPages || slice.items.isEmpty()) break
            page++
        }
        return RepositoryResult.Success(collected.distinctBy(KategoriSatuanItem::id) to total)
    }

    private class PageSlice(val items: List<KategoriSatuanItem>, val total: Long, val totalPages: Int)

    private inline fun <T> RepositoryResult<T>.mapPage(transform: (T) -> PageSlice): RepositoryResult<PageSlice> =
        when (this) {
            is RepositoryResult.Success -> RepositoryResult.Success(transform(data))
            is RepositoryResult.Error -> this
            is RepositoryResult.Exception -> this
        }

    fun retry() {
        KategoriSatuanTab.entries.forEach { tab ->
            if (_uiState.value.data(tab).status == KategoriSatuanLoadStatus.FAILED) load(tab)
        }
    }

    // ---------- tab & cari ----------

    fun selectTab(tab: KategoriSatuanTab) {
        if (_uiState.value.activeTab == tab) return
        _uiState.update { it.copy(activeTab = tab) }
        viewModelScope.launch { saveTab(tab) }
    }

    private suspend fun saveTab(tab: KategoriSatuanTab) {
        runCatching { tabPreference?.write(tab.key) }
    }

    fun openSearch() {
        _uiState.update { it.copy(searchOpen = true) }
    }

    fun onQueryChange(query: String) {
        _uiState.update { it.copy(query = query) }
    }

    fun closeSearch() {
        _uiState.update { it.copy(searchOpen = false, query = "") }
    }

    /** Esc: kosongkan dulu bila ada isi, tutup bila sudah kosong. */
    fun onSearchEscape() {
        if (_uiState.value.query.isNotEmpty()) onQueryChange("") else closeSearch()
    }

    // ---------- lembar tambah / ubah ----------

    fun openAdd() {
        val state = _uiState.value
        val tab = state.activeTab
        _uiState.update {
            it.copy(form = KategoriSatuanFormState(tab = tab, name = state.addPrefill.limitChars(KategoriSatuanLimits.nameMax(tab))))
        }
    }

    fun openEdit(item: KategoriSatuanItem) {
        val tab = _uiState.value.activeTab
        _uiState.update {
            it.copy(form = KategoriSatuanFormState(tab = tab, editing = item, name = item.name, symbol = item.symbol.orEmpty()))
        }
    }

    fun onNameChange(value: String) = updateForm { form ->
        if (form.locked) return@updateForm form
        form.copy(name = value.limitChars(KategoriSatuanLimits.nameMax(form.tab)), nameError = null, alert = null, sentBefore = false)
    }

    fun onSymbolChange(value: String) = updateForm { form ->
        if (form.locked) return@updateForm form
        form.copy(symbol = value.limitChars(KategoriSatuanLimits.UNIT_SYMBOL_MAX), symbolError = null, alert = null, sentBefore = false)
    }

    fun dismissForm() {
        val form = _uiState.value.form ?: return
        if (form.saving) return
        _uiState.update { it.copy(form = null, deleteDialog = null) }
        // Nasib simpanan belum diketahui: daftar disegarkan supaya hasilnya terlihat di sana.
        if (form.unverified) load(form.tab, silent = true)
    }

    fun submit() {
        val state = _uiState.value
        val form = state.form ?: return
        if (!form.canSubmit) return
        if (form.unverified) {
            verifySave(form)
            return
        }
        val tabItems = state.data(form.tab).items
        val validation = validateKategoriSatuanForm(form, tabItems)
        if (!validation.isValid) {
            updateForm { it.copy(nameError = validation.nameError, symbolError = validation.symbolError, alert = null) }
            return
        }
        val name = normalizeKategoriSatuanText(form.name)
        val symbol = normalizeKategoriSatuanText(form.symbol)
        updateForm { it.copy(saving = true, alert = null, nameError = null, symbolError = null) }
        viewModelScope.launch {
            val editingId = form.editing?.id
            val result: RepositoryResult<KategoriSatuanItem> = when (form.tab) {
                KategoriSatuanTab.KATEGORI -> {
                    val r = if (editingId != null) {
                        inventoryRepository.updateCategory(editingId, name)
                    } else {
                        inventoryRepository.createCategory(name)
                    }
                    r.mapItem { it.toKategoriSatuanItem() }
                }
                KategoriSatuanTab.SATUAN -> {
                    val r = if (editingId != null) {
                        inventoryRepository.updateUnit(editingId, name, symbol)
                    } else {
                        inventoryRepository.createUnit(name, symbol)
                    }
                    r.mapItem { it.toKategoriSatuanItem() }
                }
            }
            when {
                result is RepositoryResult.Success -> onSaved(form, result.data)
                kategoriSatuanOutcomeUnknown(result) || kategoriSatuanDuplicateAfterUnknown(form, result) -> verifySave(form)
                else -> onSaveFailed(form, result, name, symbol)
            }
        }
    }

    /** Jawaban simpan hilang: cari hasilnya di daftar terbaru, baru boleh kirim lagi. */
    private fun verifySave(form: KategoriSatuanFormState) {
        updateForm { it.copy(saving = true, unverified = true, sentBefore = true, alert = null) }
        viewModelScope.launch {
            val loaded = loadAll(form.tab)
            if (loaded !is RepositoryResult.Success) {
                updateForm { it.copy(saving = false, alert = KategoriSatuanErrorMapper.SAVE_UNKNOWN) }
                return@launch
            }
            showLoaded(form.tab, loaded.data)
            when (val check = kategoriSatuanCheckSaved(form, loaded.data.first)) {
                is KategoriSatuanSaveCheck.Saved -> onSaved(form, check.item)
                KategoriSatuanSaveCheck.Gone -> onEditedGone(form, KategoriSatuanErrorMapper.notFoundToast(form.tab))
                KategoriSatuanSaveCheck.NotSaved -> updateForm {
                    it.copy(saving = false, unverified = false, alert = KategoriSatuanErrorMapper.SAVE_NOT_FOUND_IN_LIST)
                }
            }
        }
    }

    private fun onSaved(form: KategoriSatuanFormState, saved: KategoriSatuanItem) {
        val isNew = form.editing == null
        _uiState.update { state ->
            val data = state.data(form.tab)
            val items = sortKategoriSatuan(data.items.filterNot { it.id == saved.id || it.id == form.editing?.id } + saved)
            // Setelah pemeriksaan, daftar sudah memuat yang baru dan tidak dihitung dua kali.
            val listed = data.items.any { it.id == saved.id }
            val newData = data.copy(items = items, total = if (isNew && !listed) data.total + 1 else data.total)
            val stillMatches = !state.isSearching || filterKategoriSatuan(listOf(saved), state.query).isNotEmpty()
            state.withTab(form.tab, newData).copy(
                form = null,
                deleteDialog = null,
                query = if (stillMatches) state.query else "",
                highlight = KategoriSatuanRowHighlight(form.tab, saved.id, nextId()),
                toast = ProfileToastState(
                    id = nextId(),
                    message = if (isNew) "${form.tab.cap} ditambahkan." else "Perubahan tersimpan.",
                    tone = ProfileToastTone.SUCCESS,
                ),
            )
        }
    }

    private fun onSaveFailed(form: KategoriSatuanFormState, result: RepositoryResult<*>, name: String, symbol: String) {
        val others = _uiState.value.data(form.tab).items.filter { it.id != form.editing?.id }
        val failure = KategoriSatuanErrorMapper.saveFailure(result, form.tab, name, symbol, others)
        val notFound = failure.notFoundToast
        if (notFound != null) {
            onEditedGone(form, notFound)
            load(form.tab, silent = true)
            return
        }
        updateForm {
            it.copy(saving = false, nameError = failure.nameError, symbolError = failure.symbolError, alert = failure.alert)
        }
        if (failure.reloadList) load(form.tab, silent = true)
    }

    /** Data yang sedang diubah sudah dihapus dari perangkat lain. */
    private fun onEditedGone(form: KategoriSatuanFormState, message: String) = _uiState.update { state ->
        state.without(form.tab, form.editing?.id)
            .copy(form = null, toast = ProfileToastState(nextId(), message, ProfileToastTone.INFO))
    }

    // ---------- hapus ----------

    fun requestDelete() {
        val form = _uiState.value.form ?: return
        val item = form.editing ?: return
        if (form.locked) return
        // Jumlah terbaru dari daftar (bisa sudah dimuat ulang sejak lembar dibuka).
        val latest = _uiState.value.data(form.tab).items.firstOrNull { it.id == item.id } ?: item
        val count = latest.productCount
        val dialog = if (count != null && count > 0) {
            // Masih dipakai produk: server pasti menolak (RESOURCE_IN_USE), jadi DELETE tidak dipanggil.
            KategoriSatuanDeleteDialog.InUse(form.tab, latest, productCount = count)
        } else {
            KategoriSatuanDeleteDialog.Confirm(form.tab, latest)
        }
        _uiState.update { it.copy(deleteDialog = dialog) }
    }

    /** Batal / Mengerti: kembali ke lembar ubah. */
    fun dismissDeleteDialog() {
        val dialog = _uiState.value.deleteDialog ?: return
        val confirm = dialog as? KategoriSatuanDeleteDialog.Confirm
        if (confirm?.busy == true) return
        // Belum pasti terhapus: jangan kembali ke lembar ubah untuk data yang mungkin sudah tidak ada.
        val unverified = confirm?.unverified == true
        _uiState.update { it.copy(deleteDialog = null, form = if (unverified) null else it.form) }
        if (unverified) load(dialog.tab, silent = true)
    }

    fun confirmDelete() {
        val dialog = _uiState.value.deleteDialog as? KategoriSatuanDeleteDialog.Confirm ?: return
        if (dialog.busy) return
        if (dialog.unverified) {
            verifyDelete(dialog)
            return
        }
        _uiState.update { it.copy(deleteDialog = dialog.copy(busy = true, error = null)) }
        viewModelScope.launch {
            val result = when (dialog.tab) {
                KategoriSatuanTab.KATEGORI -> inventoryRepository.deleteCategory(dialog.item.id)
                KategoriSatuanTab.SATUAN -> inventoryRepository.deleteUnit(dialog.item.id)
            }
            if (result is RepositoryResult.Success) {
                removeAfterDelete(dialog, "${dialog.tab.cap} dihapus.", ProfileToastTone.SUCCESS)
                return@launch
            }
            if (kategoriSatuanOutcomeUnknown(result)) {
                verifyDelete(dialog)
                return@launch
            }
            when (val failure = KategoriSatuanErrorMapper.deleteFailure(result, dialog.tab)) {
                KategoriSatuanDeleteFailure.InUse -> {
                    // Mis. satuan tercatat di riwayat transaksi, atau produk baru memakainya: muat ulang angkanya.
                    _uiState.update {
                        it.copy(deleteDialog = KategoriSatuanDeleteDialog.InUse(dialog.tab, dialog.item))
                    }
                    load(dialog.tab, silent = true)
                }
                is KategoriSatuanDeleteFailure.NotFound -> {
                    removeAfterDelete(dialog, failure.toast, ProfileToastTone.INFO)
                    load(dialog.tab, silent = true)
                }
                is KategoriSatuanDeleteFailure.Message -> _uiState.update {
                    it.copy(deleteDialog = dialog.copy(busy = false, error = failure.text))
                }
            }
        }
    }

    /** Jawaban hapus hilang: sudah tidak ada di daftar terbaru berarti terhapus. */
    private fun verifyDelete(dialog: KategoriSatuanDeleteDialog.Confirm) {
        _uiState.update { it.copy(deleteDialog = dialog.copy(busy = true, error = null, unverified = true)) }
        viewModelScope.launch {
            val loaded = loadAll(dialog.tab)
            if (loaded !is RepositoryResult.Success) {
                _uiState.update {
                    it.copy(
                        deleteDialog = dialog.copy(
                            busy = false, error = KategoriSatuanErrorMapper.DELETE_UNKNOWN, unverified = true,
                        ),
                    )
                }
                return@launch
            }
            showLoaded(dialog.tab, loaded.data)
            if (loaded.data.first.none { it.id == dialog.item.id }) {
                removeAfterDelete(dialog, "${dialog.tab.cap} dihapus.", ProfileToastTone.SUCCESS)
            } else {
                _uiState.update {
                    it.copy(
                        deleteDialog = dialog.copy(
                            busy = false, error = KategoriSatuanErrorMapper.DELETE_STILL_IN_LIST, unverified = false,
                        ),
                    )
                }
            }
        }
    }

    private fun removeAfterDelete(dialog: KategoriSatuanDeleteDialog, message: String, tone: ProfileToastTone) {
        _uiState.update { state ->
            state.without(dialog.tab, dialog.item.id).copy(
                form = null,
                deleteDialog = null,
                toast = ProfileToastState(id = nextId(), message = message, tone = tone),
            )
        }
    }

    // ---------- lain-lain ----------

    fun consumeToast() {
        _uiState.update { it.copy(toast = null) }
    }

    fun consumeHighlight() {
        _uiState.update { it.copy(highlight = null) }
    }

    private inline fun updateForm(crossinline transform: (KategoriSatuanFormState) -> KategoriSatuanFormState) {
        _uiState.update { state -> state.form?.let { state.copy(form = transform(it)) } ?: state }
    }

    private inline fun updateTab(tab: KategoriSatuanTab, crossinline transform: (KategoriSatuanTabData) -> KategoriSatuanTabData) {
        _uiState.update { state -> state.withTab(tab, transform(state.data(tab))) }
    }

    private fun KategoriSatuanUiState.withTab(tab: KategoriSatuanTab, data: KategoriSatuanTabData) =
        if (tab == KategoriSatuanTab.KATEGORI) copy(categories = data) else copy(units = data)

    private fun KategoriSatuanUiState.without(tab: KategoriSatuanTab, id: String?): KategoriSatuanUiState {
        val data = data(tab)
        if (data.items.none { it.id == id }) return this
        return withTab(tab, data.copy(items = data.items.filterNot { it.id == id }, total = (data.total - 1).coerceAtLeast(0)))
    }

    private inline fun <T> RepositoryResult<T>.mapItem(transform: (T) -> KategoriSatuanItem): RepositoryResult<KategoriSatuanItem> =
        when (this) {
            is RepositoryResult.Success -> RepositoryResult.Success(transform(data))
            is RepositoryResult.Error -> this
            is RepositoryResult.Exception -> this
        }

    companion object {
        internal const val PAGE_LIMIT = 100
        internal const val MAX_PAGES = 50

        fun factory(
            inventoryRepository: InventoryRepository,
            tabPreference: KategoriSatuanTabPreference?,
            initialTab: KategoriSatuanTab?,
        ): ViewModelProvider.Factory = viewModelFactory {
            KategoriSatuanViewModel(inventoryRepository, tabPreference, initialTab)
        }
    }
}
