package id.dagara.app.ui.transaksi.barangmasuk

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.local.database.PendingSubmissionRecord
import id.dagara.app.data.local.database.PendingSubmissionStatus
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.local.database.PurchaseVoidReminders
import id.dagara.app.data.model.PurchaseReceipt
import id.dagara.app.data.model.Supplier
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.data.repository.ProductCatalogRepository
import id.dagara.app.data.repository.PurchasingRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.judgedByKeyAge
import id.dagara.app.ui.components.notifications.Notif
import id.dagara.app.ui.components.notifications.NotifKind
import id.dagara.app.ui.produk.shared.SendStatus
import id.dagara.app.ui.produk.shared.sendStatus
import id.dagara.app.ui.transaksi.purchaseWaitMessage
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.UUID

/** Yang membuka form: kosong, dari Detail produk, atau mengganti nota lama. */
internal data class BarangMasukEntry(
    val productId: String? = null,
    val sourcePurchaseId: String? = null,
    val mode: RecordMode = RecordMode.AGAIN,
)

internal class BarangMasukSources(
    val purchasing: PurchasingRepository,
    val catalog: ProductCatalogRepository,
    val inventory: InventoryRepository,
    val pendingSubmissions: PendingSubmissionStore,
    val voidReminders: PurchaseVoidReminders,
)

/**
 * Isian barang masuk. Isi permintaan dan kuncinya dibekukan di perangkat sebelum dikirim, sehingga ketukan kedua,
 * jawaban yang hilang, dan aplikasi yang tertutup tidak membuat nota tercatat dua kali.
 */
internal class BarangMasukViewModel(
    private val entry: BarangMasukEntry,
    private val pendingScope: String,
    private val sources: BarangMasukSources,
    private val savedState: SavedStateHandle,
    online: Flow<Boolean>,
    private val zone: ZoneId,
    private val defaultOutletId: String?,
    /** Jam yang sudah dicocokkan dengan server bila tersedia. */
    private val now: suspend () -> Long,
    /** Kasir dan layar lain memuat ulang stok serta harga beli. */
    private val onSaved: () -> Unit,
    private val newKey: () -> String = { "purchase-${UUID.randomUUID()}" },
    private val clockMillis: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    private val quantityHistory = PurchaseQuantityHistory(sources.inventory, sources.purchasing)
    private val prefill = PurchasePrefill(sources.purchasing, sources.catalog, zone)

    private val _state = MutableStateFlow(BarangMasukUiState(today = dateOf(clockMillis())))
    val state: StateFlow<BarangMasukUiState> = _state.asStateFlow()

    /** Kiriman terakhir; isi yang sama memakai kunci yang sama. */
    private var attempt: Attempt? = savedState.get<String>(KEY_ATTEMPT)?.let { decodeOrNull(it) }
    private var pending: PendingPurchase? = null

    /** Saat [pending] pertama kali dikirim. */
    private var pendingSince = 0L
    private var loadJob: Job? = null

    init {
        viewModelScope.launch { online.collect { value -> _state.update { it.copy(isOnline = value) } } }
        load()
        loadOutlets()
    }

    // ---------- muat ----------

    fun load() {
        if (loadJob?.isActive == true) return
        loadJob = viewModelScope.launch {
            _state.update { it.copy(isLoading = true, loadError = null, today = dateOf(now())) }
            if (restorePending() || restoreDraft()) return@launch
            when {
                entry.sourcePurchaseId != null -> loadSource(entry.sourcePurchaseId)
                entry.productId != null -> loadFirstProduct(entry.productId)
                else -> show(emptyForm(), null)
            }
        }
    }

    private fun emptyForm() = BarangMasukForm(date = _state.value.today.toString(), outletId = defaultOutlet())

    private suspend fun loadSource(purchaseId: String) {
        when (val result = prefill.load(purchaseId, entry.mode)) {
            is PrefillResult.Ready -> show(result.source.original, result.source)
            is PrefillResult.Failed -> failLoading(result.error, "Nota lama")
        }
    }

    private suspend fun loadFirstProduct(productId: String) {
        when (val result = sources.catalog.getDetail(productId)) {
            is RepositoryResult.Success -> {
                val initial = emptyForm()
                show(initial.withProduct(result.data.toFormProduct()) ?: initial, null)
            }
            else -> failLoading(result as? RepositoryResult.Error, "Produk")
        }
    }

    private fun failLoading(error: RepositoryResult.Error?, what: String) = _state.update {
        val isConnection = error == null || ServerUnavailabilityClassifier.isServerUnavailable(error)
        it.copy(
            isLoading = false,
            loadError = if (isConnection) "$what belum bisa dimuat. Periksa internet, lalu coba lagi." else error!!.message,
        )
    }

    private suspend fun restorePending(): Boolean {
        val record = sources.pendingSubmissions.load(pendingScope) ?: return false
        val saved = record.payloadJson?.let { decodeOrNull<PendingPurchase>(it) }
        if (saved == null) {
            // Isinya rusak, jadi tidak bisa diperiksa lagi; hanya riwayat yang bisa menjawabnya.
            sources.pendingSubmissions.clear(pendingScope)
            _state.update { it.copy(notice = UNREADABLE_PENDING) }
            return false
        }
        pending = saved
        pendingSince = record.createdAt
        remember(Attempt(saved.content, saved.key))
        show(saved.form, saved.source)
        lock(saved, null)
        return true
    }

    private fun restoreDraft(): Boolean {
        val draft = savedState.get<String>(KEY_DRAFT)?.let { decodeOrNull<Draft>(it) } ?: return false
        show(draft.form, draft.source, draft.initial)
        return true
    }

    private fun show(form: BarangMasukForm, source: FormSource?, initial: BarangMasukForm = form) {
        _state.update { it.copy(form = form.withKnownOutlet(it), initial = initial, source = source, isLoading = false, loadError = null) }
        keepDraft()
        form.items.map { it.product.id }.distinct().forEach(::loadHistory)
    }

    fun loadOutlets() {
        viewModelScope.launch {
            when (val result = sources.inventory.getOutlets()) {
                is RepositoryResult.Success -> {
                    _state.update { it.copy(outlets = result.data.filter { outlet -> outlet.isActive }, isOutletFailed = false) }
                    _state.update { it.copy(form = it.form?.withKnownOutlet(it), initial = it.initial?.withKnownOutlet(it)) }
                    keepDraft()
                }
                // Tanpa daftar outlet, server memakai outlet pengguna ini.
                else -> _state.update { it.copy(isOutletFailed = true) }
            }
        }
    }

    private fun defaultOutlet(): String? = defaultOutletId?.takeIf(String::isNotBlank)

    /** Outlet yang belum dipilih diisi bila hanya ada satu kemungkinan. */
    private fun BarangMasukForm.withKnownOutlet(state: BarangMasukUiState): BarangMasukForm = when {
        state.outlets.isEmpty() || state.phase != SavePhase.EDITING -> this
        outletId != null && state.outlets.any { it.id == outletId } -> this
        state.outlets.size == 1 -> copy(outletId = state.outlets.single().id)
        else -> copy(outletId = null)
    }

    private fun loadHistory(productId: String) {
        if (productId in _state.value.history) return
        viewModelScope.launch {
            val quantities = quantityHistory.load(productId, _state.value.source?.purchaseNumber) ?: return@launch
            _state.update { it.copy(history = it.history + (productId to quantities)) }
        }
    }

    // ---------- isian ----------

    fun edit(change: (BarangMasukForm) -> BarangMasukForm) {
        val current = _state.value
        val form = current.form ?: return
        if (!current.isEditable) return
        val changed = change(form)
        if (changed == form) return
        _state.update { it.copy(form = changed, notice = null) }
        keepDraft()
    }

    fun editItem(id: Int, change: (ItemInput) -> ItemInput) =
        edit { form -> form.copy(items = form.items.map { if (it.id == id) change(it) else it }) }

    fun removeItem(id: Int) = edit { form -> form.copy(items = form.items.filterNot { it.id == id }) }

    /** Dari hasil pencarian atau pemindai; data lengkapnya menyusul supaya perkiraan stok memakai angka terbaru. */
    fun addProduct(product: FormProduct) {
        val form = _state.value.form ?: return
        if (!_state.value.isEditable) return
        if (form.items.size >= MAX_PURCHASE_ITEMS) return notify(Notif(NotifKind.TERTAHAN, "Satu nota paling banyak $MAX_PURCHASE_ITEMS barang"))
        val added = form.withProduct(product) ?: return notify(Notif(NotifKind.TERTAHAN, "Sudah ada di nota", product.name))
        edit { added }
        loadHistory(product.id)
        viewModelScope.launch { refreshProducts(listOf(product.id)) }
    }

    /** Memindai barang yang sama dua kali tidak menambah baris dengan satuan lain. */
    fun addScanned(product: FormProduct) {
        val isAdded = _state.value.form?.items.orEmpty().any { it.product.id == product.id }
        if (isAdded) notify(Notif(NotifKind.TERTAHAN, "Sudah ada di nota", "Ubah jumlah ${product.name} di kartunya")) else addProduct(product)
    }

    /** Produk yang baru dibuat dari form ini. */
    fun addNewProduct(productId: String) {
        viewModelScope.launch {
            loadJob?.join()
            when (val result = sources.catalog.getDetail(productId)) {
                is RepositoryResult.Success -> addProduct(result.data.toFormProduct())
                else -> notify(Notif(NotifKind.INFO, "Produk baru tersimpan", "Cari namanya untuk menambahkannya"))
            }
        }
    }

    fun selectSupplier(supplier: FormSupplier) = edit { it.copy(supplier = supplier) }

    fun addNewSupplier(supplier: Supplier) {
        viewModelScope.launch {
            loadJob?.join()
            selectSupplier(supplier.toFormSupplier())
        }
    }

    private fun notify(notif: Notif) = _state.update { it.copy(popup = notif) }

    fun popupShown() = _state.update { it.copy(popup = null) }

    private suspend fun refreshProducts(ids: List<String>) {
        ids.distinct().forEach { id ->
            val result = sources.catalog.getDetail(id)
            val isGone = result is RepositoryResult.Error && result.httpStatus == 404
            if (result !is RepositoryResult.Success && !isGone) return@forEach
            _state.update { state ->
                val form = state.form ?: return@update state
                val fresh = if (result is RepositoryResult.Success) result.data.toFormProduct()
                else form.items.firstOrNull { it.product.id == id }?.product?.copy(isMissing = true) ?: return@update state
                state.copy(form = form.withFreshProduct(fresh))
            }
        }
        keepDraft()
    }

    // ---------- simpan ----------

    fun save() {
        val current = _state.value
        val form = current.form ?: return
        if (!current.canSave) return
        if (current.source?.let { form.isSameAs(it.original) } == true) {
            _state.update { it.copy(asksUnchanged = true) }
        } else {
            start()
        }
    }

    fun answerUnchanged(saveAnyway: Boolean) {
        if (!_state.value.asksUnchanged) return
        _state.update { it.copy(asksUnchanged = false) }
        if (saveAnyway && _state.value.canSave) start()
    }

    private fun start() {
        val current = _state.value
        val form = current.form ?: return
        // Diubah langsung di sini, bukan di dalam coroutine, supaya ketukan kedua tidak lolos.
        _state.update { it.copy(phase = SavePhase.SAVING, notice = null) }
        viewModelScope.launch { begin(form, current.source) }
    }

    private suspend fun begin(form: BarangMasukForm, source: FormSource?) {
        val nowMillis = now()
        val today = dateOf(nowMillis)
        _state.update { it.copy(today = today) }
        // Form bisa terbuka melewati tengah malam atau jam HP baru dibetulkan.
        if (!_state.value.check.isValid) return unlock(null)
        val content = form.toContent(occurredAt(form, source, nowMillis))
        val same = attempt?.takeIf { it.content.hasSameContent(content) }
        val save = PendingPurchase(form, source, same?.content ?: content, same?.key ?: newKey())
        remember(Attempt(save.content, save.key))
        if (!keep(save, PendingSubmissionStatus.IN_FLIGHT)) {
            return unlock(SaveNotice("Belum tersimpan", "Penyimpanan perangkat bermasalah. Coba lagi."))
        }
        send(save, isRecheck = false)
    }

    /** Server menolak waktu di depan jamnya sendiri, jadi nota hari ini dimundurkan sedikit. */
    private fun occurredAt(form: BarangMasukForm, source: FormSource?, nowMillis: Long): String {
        if (source != null && source.original.date == form.date) return source.occurredAt
        val date = requireNotNull(form.receivedOn)
        val instant = if (date == dateOf(nowMillis)) {
            maxOf(Instant.ofEpochMilli(nowMillis).minusSeconds(CLOCK_MARGIN_SECONDS), date.atStartOfDay(zone).toInstant())
        } else {
            date.atTime(NOON, 0).atZone(zone).toInstant()
        }
        return instant.truncatedTo(ChronoUnit.SECONDS).toString()
    }

    /** Mengirim isi dan kunci yang sama; server menjawab nota yang pertama bila memang sudah tersimpan. */
    fun checkAgain() {
        val save = pending ?: return
        if (_state.value.phase != SavePhase.UNCONFIRMED) return
        _state.update { it.copy(phase = SavePhase.CHECKING) }
        viewModelScope.launch { send(save, isRecheck = true) }
    }

    private suspend fun send(save: PendingPurchase, isRecheck: Boolean) {
        val answer = sources.purchasing.createPurchase(save.content.toCommand(save.key))
        val result = if (isRecheck) answer.judgedByKeyAge(pendingSince, clockMillis()) else answer
        when (result.sendStatus(isRecheck)) {
            SendStatus.UNKNOWN -> {
                keep(save, PendingSubmissionStatus.AMBIGUOUS)
                lock(save, (result as? RepositoryResult.Error)?.takeIf { it.httpStatus == 429 }?.let(::purchaseWaitMessage))
            }
            SendStatus.NOT_SENT -> {
                forgetPending()
                unlock(SaveNotice("Belum tersimpan", "Tidak ada internet, jadi nota belum terkirim. Isian tetap ada. Coba lagi saat ada internet."))
            }
            SendStatus.ANSWERED ->
                if (result is RepositoryResult.Success) finish(save, result.data) else reject(save, result as RepositoryResult.Error)
        }
    }

    private suspend fun finish(save: PendingPurchase, receipt: PurchaseReceipt) {
        withContext(NonCancellable) {
            // Pengingat dicatat sebelum kiriman dihapus, supaya tidak hilang bila aplikasi tertutup di antaranya.
            save.source?.takeIf { it.mode == RecordMode.CORRECT }
                ?.let { sources.voidReminders.set(it.purchaseId, receipt.purchaseNumber) }
            forgetPending()
        }
        remember(null)
        savedState.remove<String>(KEY_DRAFT)
        onSaved()
        _state.update {
            it.copy(
                phase = SavePhase.EDITING,
                notice = null,
                saved = SavedPurchase(receipt.id, receipt.purchaseNumber, save.source, save.form.savedDetail()),
            )
        }
    }

    private suspend fun reject(save: PendingPurchase, error: RepositoryResult.Error) {
        forgetPending()
        val rejection = saveRejection(error)
        when (rejection.fix) {
            RejectionFix.NONE -> Unit
            // Isian tetap terkunci sampai barang yang bermasalah ditandai.
            RejectionFix.RELOAD_PRODUCTS -> refreshProducts(save.form.items.map { it.product.id })
            RejectionFix.MARK_SUPPLIER ->
                _state.update { it.copy(form = it.form?.copy(supplier = it.form.supplier?.copy(isActive = false))) }
            RejectionFix.CLEAR_OUTLET -> {
                _state.update { it.copy(form = it.form?.copy(outletId = null), outlets = emptyList()) }
                loadOutlets()
            }
            RejectionFix.CHECK_HISTORY -> remember(null)
        }
        unlock(rejection.notice)
        keepDraft()
    }

    private fun lock(save: PendingPurchase, waitMessage: String?) = _state.update {
        it.copy(
            form = save.form,
            phase = SavePhase.UNCONFIRMED,
            notice = SaveNotice(
                title = "Belum dipastikan tersimpan",
                message = waitMessage ?: "Internet terputus sebelum ada jawaban. Isian dikunci supaya nota tidak tercatat dua kali. " +
                    "Ketuk Periksa lagi untuk memastikannya.",
                isWarning = true,
            ),
        )
    }

    private fun unlock(notice: SaveNotice?) = _state.update { it.copy(phase = SavePhase.EDITING, notice = notice) }

    // ---------- catatan di perangkat ----------

    private suspend fun keep(save: PendingPurchase, status: PendingSubmissionStatus): Boolean {
        val millis = clockMillis()
        if (pending?.key != save.key) pendingSince = millis
        pending = save
        return sources.pendingSubmissions.save(
            PendingSubmissionRecord(
                scope = pendingScope,
                idempotencyKey = save.key,
                intentJson = JSON.encodeToString(save.content),
                payloadJson = JSON.encodeToString(save),
                status = status,
                createdAt = pendingSince,
                updatedAt = millis,
            ),
        )
    }

    private suspend fun forgetPending() {
        pending = null
        sources.pendingSubmissions.clear(pendingScope)
    }

    private fun remember(next: Attempt?) {
        attempt = next
        if (next == null) savedState.remove<String>(KEY_ATTEMPT) else savedState[KEY_ATTEMPT] = JSON.encodeToString(next)
    }

    private fun keepDraft() {
        val current = _state.value
        val form = current.form ?: return
        savedState[KEY_DRAFT] = JSON.encodeToString(Draft(form, current.initial ?: form, current.source))
    }

    private fun dateOf(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

    @Serializable
    private data class Attempt(val content: PurchaseContent, val key: String)

    @Serializable
    private data class Draft(val form: BarangMasukForm, val initial: BarangMasukForm, val source: FormSource?)

    private companion object {
        const val KEY_DRAFT = "isian"
        const val KEY_ATTEMPT = "kiriman"
        const val CLOCK_MARGIN_SECONDS = 60L
        const val NOON = 12
        val UNREADABLE_PENDING = SaveNotice(
            title = "Periksa riwayat dulu",
            message = "Ada nota barang masuk yang belum pasti tersimpan dan isinya tidak bisa dibaca lagi. Cek riwayat pembelian sebelum mencatatnya lagi.",
            opensHistory = true,
        )
    }
}

/** Kiriman yang belum selesai, lengkap dengan isian dan nota lamanya. */
@Serializable
internal data class PendingPurchase(
    val form: BarangMasukForm,
    val source: FormSource?,
    val content: PurchaseContent,
    val key: String,
)

/** "12 lembar Asbes" untuk satu barang, "3 barang" untuk lebih. */
private fun BarangMasukForm.savedDetail(): String {
    val item = items.singleOrNull() ?: return "${items.size} barang"
    val unit = if (item.unit == BuyUnit.BASE) item.product.baseUnit else item.product.secondUnit.orEmpty()
    return listOf(item.quantity, unit, item.product.name).filter(String::isNotBlank).joinToString(" ")
}

private val JSON = Json { ignoreUnknownKeys = true }

private inline fun <reified T> decodeOrNull(text: String): T? = runCatching { JSON.decodeFromString<T>(text) }.getOrNull()
