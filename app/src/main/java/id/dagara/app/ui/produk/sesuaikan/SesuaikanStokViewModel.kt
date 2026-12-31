package id.dagara.app.ui.produk.sesuaikan

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.model.OutletSummary
import id.dagara.app.data.model.StockAdjustmentCommand
import id.dagara.app.data.model.StockListQuery
import id.dagara.app.data.model.StockPosition
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.repository.ProductCatalogRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.StockAdjustmentRepository
import id.dagara.app.data.repository.StockCatalogRepository
import id.dagara.app.data.repository.UnsentSales
import id.dagara.app.data.repository.UnsentSalesRepository
import id.dagara.app.data.sync.SyncResult
import id.dagara.app.data.validation.limitChars
import id.dagara.app.ui.components.notifications.Notif
import id.dagara.app.ui.components.notifications.NotifKind
import id.dagara.app.ui.produk.shared.SendStatus
import id.dagara.app.ui.produk.shared.formatProdukQtyUnit
import id.dagara.app.ui.produk.shared.sendStatus
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.UUID

internal class SesuaikanStokSources(
    val adjustments: StockAdjustmentRepository,
    val stock: StockCatalogRepository,
    val products: ProductCatalogRepository,
    val unsentSales: UnsentSalesRepository,
    val pending: PendingAdjustments,
    val outlets: suspend () -> RepositoryResult<List<OutletSummary>>,
    /** Mengirim antrean milik akun yang sedang masuk. */
    val sync: suspend () -> SyncResult,
)

/**
 * Form Sesuaikan stok.
 *
 * Dua hal dijaga di sini:
 * - Setiap kiriman dikenali dari id-nya. Hasil yang datang setelah pengguna pindah barang masuk ke [others][
 *   SesuaikanStokUiState.others], tidak pernah ke barang yang sedang tampil.
 * - Stok yang berubah selagi mengisi tidak pernah ditimpa dan tidak pernah dikirim ulang sendiri.
 */
internal class SesuaikanStokViewModel(
    entry: AdjustTarget?,
    entryOutletId: String?,
    private val sources: SesuaikanStokSources,
    private val savedState: SavedStateHandle,
    online: Flow<Boolean>,
    private val zone: ZoneId,
    userId: String?,
    canSeeCost: Boolean,
    private val now: suspend () -> Long,
    /** Kasir dan layar lain memuat ulang stok. */
    private val onStockChanged: () -> Unit,
    private val newId: () -> String = { UUID.randomUUID().toString() },
    private val clockMillis: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    private val settler = AdjustmentSettler(sources.adjustments, userId)
    private val _state = MutableStateFlow(
        SesuaikanStokUiState(
            today = timeOf(clockMillis()).toLocalDate(),
            canSeeCost = canSeeCost,
            outletId = entryOutletId ?: entry?.outletId,
        ),
    )
    val state: StateFlow<SesuaikanStokUiState> = _state.asStateFlow()

    /** Naik setiap barang lain dibuka; jawaban muat milik barang sebelumnya diabaikan. */
    private var session = 0
    private var loadJob: Job? = null
    private var refreshJob: Job? = null
    private var findJob: Job? = null
    private var othersJob: Job? = null

    /** Kiriman barang yang sedang tampil. */
    private var shown: PendingAdjustment? = null

    /** Status kiriman lain selama layar ini hidup; yang tidak ada di sini = belum dipastikan. */
    private val statuses = mutableMapOf<String, OtherStatus>()
    private val settled = mutableListOf<OtherAdjustment>()

    /** Outlet barang terakhir, supaya barang berikutnya dihitung di outlet yang sama. */
    private var outletId: String? = entryOutletId ?: entry?.outletId

    init {
        viewModelScope.launch { online.collect { value -> _state.update { it.copy(isOnline = value) } } }
        loadOutlets()
        val draft = savedState.get<String>(KEY_DRAFT)?.let { decodeOrNull<Draft>(it) }
        val target = draft?.target ?: entry
        if (target != null) open(target, draft = draft) else refreshOthers()
    }

    // ---------- buka barang ----------

    /** Pilihan pengguna atau hasil pindai. Isian yang belum disimpan ditanyakan dulu. */
    fun requestOpen(target: AdjustTarget) {
        val current = _state.value
        when {
            current.asksUnsent || current.saved != null -> Unit
            current.target?.productId == target.productId && target.outletId.isSameOutletAs(current) ->
                if (current.stock != null) notify(Notif(NotifKind.TERTAHAN, "Sudah terbuka", current.stock.name)) else retryLoad()
            current.hasUnsavedInput -> _state.update { it.copy(pendingTarget = target) }
            else -> open(target)
        }
    }

    private fun String?.isSameOutletAs(state: SesuaikanStokUiState) =
        this == null || this == (state.stock?.outletId ?: state.target?.outletId)

    fun answerSwitch(discard: Boolean) {
        val target = _state.value.pendingTarget ?: return
        _state.update { it.copy(pendingTarget = null) }
        if (discard) open(target)
    }

    fun selectOutlet(id: String) {
        val target = _state.value.target
        if (target != null) return requestOpen(target.copy(outletId = id))
        outletId = id
        _state.update { it.copy(outletId = id) }
    }

    private fun open(target: AdjustTarget, draft: Draft? = null, checksPending: Boolean = false) {
        session++
        shown = null
        outletId = target.outletId ?: outletId
        savedState.remove<String>(KEY_DRAFT)
        blank {
            it.copy(
                target = target,
                outletId = outletId,
                form = AdjustForm(type = draft?.form?.type ?: it.form.type),
                isLoading = true,
                openCount = it.openCount + 1,
            )
        }
        load(target, draft, checksPending)
    }

    /** Saldo awal hampir tidak pernah berlaku untuk barang berikutnya. */
    private fun AdjustType.forNextProduct() = if (this == AdjustType.OPENING) AdjustType.OPNAME else this

    /** Mengosongkan semua yang milik barang sebelumnya, termasuk pesannya. */
    private fun blank(change: (SesuaikanStokUiState) -> SesuaikanStokUiState) {
        loadJob?.cancel()
        refreshJob?.cancel()
        findJob?.cancel()
        _state.update {
            change(
                SesuaikanStokUiState(
                    today = it.today,
                    canSeeCost = it.canSeeCost,
                    others = it.others,
                    outlets = it.outlets,
                    outletId = it.outletId,
                    isOnline = it.isOnline,
                    form = AdjustForm(type = it.form.type.forNextProduct()),
                    openCount = it.openCount,
                ),
            )
        }
    }

    fun retryLoad() {
        val target = _state.value.target ?: return
        if (_state.value.isLoading) return
        load(target, draft = null, checksPending = false)
    }

    private fun load(target: AdjustTarget, draft: Draft?, checksPending: Boolean) {
        val id = session
        loadJob = viewModelScope.launch {
            val today = timeOf(now()).toLocalDate()
            updateIn(id) { it.copy(isLoading = true, loadError = null, today = today) }
            val pending = sources.pending.find(target.productId, target.outletId)
            if (id != session) return@launch
            if (pending != null) {
                restore(pending)
                if (checksPending) checkAgain()
            } else {
                loadStock(id, target, draft)
            }
            refreshOthers()
        }
    }

    private suspend fun loadStock(id: Int, target: AdjustTarget, draft: Draft?) {
        val (result, detail, sales) = coroutineScope {
            val position = async { sources.adjustments.getPosition(target.productId, target.outletId) }
            val product = async { sources.products.getDetail(target.productId, target.outletId) }
            val unsent = async { sources.unsentSales.getUnsentSales(target.productId) }
            Triple(position.await(), (product.await() as? RepositoryResult.Success)?.data, unsent.await())
        }
        if (id != session) return
        if (result !is RepositoryResult.Success) {
            _state.update { it.copy(isLoading = false, loadError = loadErrorText(result)) }
            return
        }
        val basis = basisOf(result.data).let {
            when {
                detail != null -> it.withProduct(detail.product)
                draft?.stock != null -> it.withProductOf(draft.stock)
                else -> it
            }
        }
        outletId = basis.outletId
        val form = (draft?.form ?: _state.value.form).let { form ->
            // Isi satu dus berubah sejak diketik: angkanya tidak lagi berarti jumlah yang sama.
            val isStale = form.inSecondUnit && draft?.stock?.secondFactor != basis.secondFactor
            if (isStale) form.copy(quantity = "", inSecondUnit = false) else form
        }
        _state.update {
            it.copy(
                target = AdjustTarget(basis.productId, basis.outletId),
                outletId = basis.outletId,
                stock = draft?.stock?.withProductOf(basis) ?: basis,
                form = if (form.date.isEmpty()) form.copy(date = it.today.toString()) else form,
                unsent = sales,
                isLoading = false,
            )
        }
        // Isian dari sebelum aplikasi ditutup: yang berubah sejak itu tetap ditunjukkan.
        if (draft?.stock != null) applyPosition(result.data)
        keepDraft()
        loadLastCount(id, basis)
    }

    private fun loadLastCount(id: Int, stock: StockBasis) {
        viewModelScope.launch {
            val page = sources.adjustments.getAdjustments(stock.productId, stock.outletId, page = 1)
            if (page !is RepositoryResult.Success) return@launch
            val date = page.data.records
                .filter { it.type == AdjustType.OPNAME.apiValue || it.type == StockAdjustmentCommand.OPENING_BALANCE }
                .mapNotNull { it.occurredOn }.maxOrNull()
            val last = date?.let(LastCount::On) ?: if (page.data.hasMore) LastCount.Unknown else LastCount.Never
            updateIn(id) { it.copy(lastCount = last) }
        }
    }

    /** Kiriman yang belum pasti dibuka lagi: isiannya kembali, tetapi terkunci. */
    private fun restore(pending: PendingAdjustment) {
        shown = pending
        val phase = when (statuses[pending.id]) {
            OtherStatus.SENDING -> AdjustPhase.SAVING
            OtherStatus.CHECKING -> AdjustPhase.CHECKING
            else -> AdjustPhase.UNCONFIRMED
        }
        _state.update {
            it.copy(
                target = AdjustTarget(pending.stock.productId, pending.stock.outletId),
                outletId = pending.stock.outletId,
                stock = pending.stock,
                form = pending.form,
                isLoading = false,
                phase = phase,
                notice = unconfirmedNotice(null).takeIf { phase == AdjustPhase.UNCONFIRMED },
            )
        }
    }

    private fun loadOutlets() {
        viewModelScope.launch {
            val result = sources.outlets()
            if (result is RepositoryResult.Success) _state.update { it.copy(outlets = result.data.filter { outlet -> outlet.isActive }) }
        }
    }

    /** Layar tampil lagi atau sinkron selesai. Angka tidak diganti diam-diam bila sudah ada isian. */
    fun refresh() {
        refreshOthers()
        val stock = _state.value.stock
        if (stock == null) {
            if (_state.value.loadError != null) retryLoad()
            return
        }
        if (_state.value.phase != AdjustPhase.EDITING || refreshJob?.isActive == true) return
        val id = session
        refreshJob = viewModelScope.launch { reload(id, stock) }
    }

    private suspend fun reload(id: Int, stock: StockBasis) {
        val sales = sources.unsentSales.getUnsentSales(stock.productId)
        updateIn(id) { it.copy(unsent = sales) }
        val result = sources.adjustments.getPosition(stock.productId, stock.outletId)
        if (id == session && _state.value.phase == AdjustPhase.EDITING && result is RepositoryResult.Success) applyPosition(result.data)
    }

    /** Memakai stok terbaru sebagai dasar. Isian tidak disentuh, dan perubahannya ditunjukkan. */
    private fun applyPosition(position: StockPosition) {
        _state.update { current ->
            val stock = current.stock ?: return@update current
            if (position.productId != stock.productId || position.outletId != stock.outletId) return@update current
            // Jawaban yang lebih lama dari yang sudah tampil.
            if (position.version < stock.version) return@update current
            val fresh = basisOf(position).withProductOf(stock)
            if (position.version == stock.version) return@update current.copy(stock = fresh)
            val unanswered = current.change?.takeIf { !it.isAnswered }
            val change = stockChange(unanswered?.previous ?: stock, position, zone, current.today)
            current.copy(stock = fresh, change = change.takeIf { current.form.quantity.isNotEmpty() })
        }
        keepDraft()
    }

    private fun basisOf(position: StockPosition): StockBasis {
        val last = position.mutations.maxByOrNull { it.seq }
        val taken = timeOf(clockMillis())
        return position.toBasis(
            takenAt = clock(taken),
            lastMutation = last?.let { mutationLine(it, position.unitName, zone, taken.toLocalDate()) },
        )
    }

    // ---------- isian ----------

    fun edit(change: (AdjustForm) -> AdjustForm) {
        val current = _state.value
        if (!current.isEditable) return
        val changed = change(current.form).let { it.copy(notes = it.notes.limitChars(MAX_NOTES_LENGTH)) }
        if (changed == current.form) return
        _state.update { it.copy(form = changed, notice = null) }
        keepDraft()
    }

    /** "Hitungan saya sudah termasuk ini" atau "Hitung ulang". */
    fun answerChange(includesChange: Boolean) {
        if (!_state.value.mustAnswerChange) return
        _state.update {
            it.copy(
                form = if (includesChange) it.form else it.form.copy(quantity = ""),
                change = if (includesChange) it.change?.copy(isAnswered = true) else null,
                openCount = if (includesChange) it.openCount else it.openCount + 1,
            )
        }
        keepDraft()
    }

    private fun notify(notif: Notif) = _state.update { it.copy(popup = notif) }

    fun popupShown() = _state.update { it.copy(popup = null) }

    // ---------- pemindai ----------

    /** Kode dari alat pemindai. [formBefore] = isian sebelum huruf-hurufnya sempat masuk ke kolom yang sedang aktif. */
    fun scan(code: String, formBefore: AdjustForm? = null) {
        val sku = code.trim()
        if (formBefore != null) edit { formBefore }
        if (sku.isEmpty() || _state.value.asksUnsent || _state.value.pendingTarget != null) return
        findJob?.cancel()
        _state.update { it.copy(isFinding = true) }
        val outlet = _state.value.outletId
        findJob = viewModelScope.launch {
            val result = sources.stock.getPage(StockListQuery(outletId = outlet, search = sku), page = 1, limit = FIND_LIMIT)
            _state.update { it.copy(isFinding = false) }
            when (result) {
                is RepositoryResult.Success -> {
                    val found = result.data.items.singleOrNull { it.sku.equals(sku, ignoreCase = true) }
                    if (found != null) requestOpen(AdjustTarget(found.productId, found.outletId))
                    else notify(Notif(NotifKind.TERTAHAN, "Kode tidak ditemukan", sku))
                }
                else -> notify(Notif(NotifKind.TERTAHAN, "Belum bisa dicari", "Periksa internet, lalu pindai lagi"))
            }
        }
    }

    // ---------- penjualan offline ----------

    fun syncFirst() {
        val stock = _state.value.stock ?: return
        if (_state.value.isSyncing || !_state.value.isEditable) return
        val id = session
        _state.update { it.copy(isSyncing = true, notice = null) }
        viewModelScope.launch {
            val result = sources.sync()
            reload(id, stock)
            updateIn(id) { it.copy(isSyncing = false, notice = syncNotice(it.unsent, result)) }
        }
    }

    private fun syncNotice(unsent: UnsentSales, result: SyncResult): AdjustNotice? {
        if (unsent.isEmpty) return null
        val message = unsentGuide(unsent) ?: when (result) {
            is SyncResult.Success -> "Ada penjualan yang ditolak. Buka Pengiriman data untuk melihat sebabnya."
            else -> "Belum terkirim. Coba lagi sebentar lagi."
        }
        return AdjustNotice("Penjualannya belum terkirim", message, isWarning = true)
    }

    fun answerUnsent(saveAnyway: Boolean) {
        if (!_state.value.asksUnsent) return
        _state.update { it.copy(asksUnsent = false) }
        if (saveAnyway) start(continuesNext = asksNext)
    }

    private var asksNext = false

    // ---------- simpan ----------

    /** [continuesNext] = tetap di sini untuk menghitung barang berikutnya. */
    fun save(continuesNext: Boolean) {
        if (!_state.value.canSave) return
        if (_state.value.mustSyncFirst) {
            asksNext = continuesNext
            _state.update { it.copy(asksUnsent = true) }
        } else {
            start(continuesNext)
        }
    }

    private fun start(continuesNext: Boolean) {
        val current = _state.value
        val stock = current.stock ?: return
        if (!current.canSave) return
        // Diubah langsung di sini, bukan di dalam coroutine, supaya ketukan kedua tidak lolos.
        refreshJob?.cancel()
        _state.update { it.copy(phase = AdjustPhase.SAVING, notice = null) }
        val pending = PendingAdjustment(newId(), current.form, stock, current.form.toContent(stock))
        shown = pending
        statuses[pending.id] = OtherStatus.SENDING
        viewModelScope.launch {
            if (!sources.pending.keep(pending, isSending = true)) {
                statuses.remove(pending.id)
                unlock(pending, AdjustNotice("Belum tersimpan", "HP ini gagal menyimpan penyesuaian ${stock.name}. Coba lagi."))
                return@launch
            }
            send(pending, continuesNext, isResend = false)
        }
    }

    /** Setelah server memastikan belum tercatat: isi dan versinya sama persis, jadi paling banyak satu yang diterima. */
    fun resend() {
        val pending = shown ?: return
        if (_state.value.phase != AdjustPhase.NOT_RECORDED) return
        _state.update { it.copy(phase = AdjustPhase.SAVING, notice = null) }
        viewModelScope.launch { send(pending, continuesNext = false, isResend = true) }
    }

    /** Membatalkan kiriman yang belum tercatat supaya isiannya bisa diubah. */
    fun editAgain() {
        val pending = shown ?: return
        if (_state.value.phase != AdjustPhase.NOT_RECORDED) return
        viewModelScope.launch {
            sources.pending.forget(pending)
            unlock(pending, null)
            refresh()
        }
    }

    private suspend fun send(pending: PendingAdjustment, continuesNext: Boolean, isResend: Boolean) {
        statuses[pending.id] = OtherStatus.SENDING
        refreshOthers()
        val result = sources.adjustments.submit(pending.content.toCommand())
        when (result.sendStatus(isRecheck = isResend)) {
            SendStatus.UNKNOWN -> holdUnconfirmed(pending, unconfirmedNotice(waitText(result as? RepositoryResult.Error)))
            SendStatus.NOT_SENT -> release(
                pending,
                AdjustNotice("Belum terkirim", "Tidak ada internet. Isian tetap ada. Sambungkan internet, lalu simpan lagi."),
            )
            SendStatus.ANSWERED -> when {
                result is RepositoryResult.Success -> finish(pending, result.data.number, continuesNext)
                result is RepositoryResult.Error && !isResend && result.code !in MOVED_CODES -> {
                    release(pending, rejectionNotice(result))
                    if (result.code == ApiErrorCodes.STOCK_INSUFFICIENT) refresh()
                }
                // Penolakan karena versi bisa berarti kiriman ini sendiri yang sudah masuk, jadi dicocokkan dulu.
                else -> settle(pending, continuesNext, isKnownChange = !isResend)
            }
        }
    }

    // ---------- periksa lagi ----------

    fun checkAgain() {
        val pending = shown ?: return
        if (_state.value.phase != AdjustPhase.UNCONFIRMED) return
        _state.update { it.copy(phase = AdjustPhase.CHECKING) }
        check(pending)
    }

    /** Memeriksa kiriman barang lain tanpa meninggalkan barang yang sedang dihitung. */
    fun checkOther(id: String) {
        val other = _state.value.others.firstOrNull { it.id == id && it.status == OtherStatus.UNCONFIRMED } ?: return
        viewModelScope.launch {
            val pending = sources.pending.find(other.target.productId, other.target.outletId)?.takeIf { it.id == id }
            if (pending == null) refreshOthers() else if (statuses[id] !in BUSY) check(pending)
        }
    }

    private fun check(pending: PendingAdjustment) {
        statuses[pending.id] = OtherStatus.CHECKING
        refreshOthers()
        viewModelScope.launch { settle(pending, continuesNext = false, isKnownChange = false) }
    }

    /** Membuka barang yang belum tersimpan; isiannya kembali dan langsung diperiksa. */
    fun openOther(id: String) {
        val other = _state.value.others.firstOrNull { it.id == id } ?: return
        if (_state.value.hasUnsavedInput) requestOpen(other.target) else open(other.target, checksPending = true)
    }

    fun dismissOther(id: String) {
        settled.removeAll { it.id == id }
        refreshOthers()
    }

    /** [isKnownChange] = server baru saja menolak karena stok berubah, hanya angkanya yang belum diketahui. */
    private suspend fun settle(pending: PendingAdjustment, continuesNext: Boolean, isKnownChange: Boolean) {
        val settlement = settler.settle(pending.content)
        val isShown = pending.id == shown?.id
        when (settlement) {
            is Settlement.Saved -> finish(pending, settlement.number, continuesNext)
            is Settlement.Unknown -> {
                val wait = waitText(settlement.error)
                holdUnconfirmed(pending, if (isKnownChange && wait == null) CHANGED_NOTICE else unconfirmedNotice(wait))
            }
            // Barang lain sedang tampil: isiannya disimpan sampai dibuka lagi.
            else -> if (!isShown) {
                statuses[pending.id] = OtherStatus.NOT_SAVED
                sources.pending.keep(pending, isSending = false)
                refreshOthers()
            } else when (settlement) {
                Settlement.NotRecorded -> {
                    sources.pending.keep(pending, isSending = false)
                    statuses[pending.id] = OtherStatus.NOT_SAVED
                    updateShown(pending) { it.copy(phase = AdjustPhase.NOT_RECORDED, notice = NOT_RECORDED_NOTICE) }
                }
                is Settlement.StockChanged -> {
                    release(pending, null)
                    applyPosition(settlement.position)
                }
                is Settlement.OpeningClosed -> {
                    release(pending, openingNotice(settlement.isTaken))
                    applyPosition(settlement.position)
                }
                else -> Unit
            }
        }
    }

    // ---------- hasil ----------

    private suspend fun finish(pending: PendingAdjustment, number: String, continuesNext: Boolean) {
        withContext(NonCancellable) { sources.pending.forget(pending) }
        statuses.remove(pending.id)
        onStockChanged()
        if (pending.id == shown?.id) {
            shown = null
            savedState.remove<String>(KEY_DRAFT)
            if (continuesNext) {
                outletId = pending.content.outletId
                session++
                blank { it.copy(popup = adjustedNotif(pending)) }
            } else {
                _state.update { it.copy(phase = AdjustPhase.EDITING, notice = null, change = null, saved = adjustedNotif(pending)) }
            }
        } else {
            settled += pending.toOther(OtherStatus.SAVED, number)
        }
        refreshOthers()
    }

    /** Hasilnya belum pasti: catatannya disimpan, dan isian terkunci hanya bila barangnya sedang tampil. */
    private suspend fun holdUnconfirmed(pending: PendingAdjustment, notice: AdjustNotice) {
        sources.pending.keep(pending, isSending = false)
        statuses.remove(pending.id)
        updateShown(pending) { it.copy(phase = AdjustPhase.UNCONFIRMED, notice = notice) }
        refreshOthers()
    }

    /** Pasti tidak tersimpan. Catatannya hanya boleh hilang bila isiannya masih tampil di layar. */
    private suspend fun release(pending: PendingAdjustment, notice: AdjustNotice?) {
        if (pending.id == shown?.id) sources.pending.forget(pending)
        // Diperiksa lagi: pengguna bisa pindah barang selagi catatannya dihapus.
        if (pending.id == shown?.id) {
            unlock(pending, notice)
        } else {
            statuses[pending.id] = OtherStatus.NOT_SAVED
            sources.pending.keep(pending, isSending = false)
        }
        refreshOthers()
    }

    private fun unlock(pending: PendingAdjustment, notice: AdjustNotice?) {
        updateShown(pending) { it.copy(phase = AdjustPhase.EDITING, notice = notice) }
        if (pending.id == shown?.id) {
            shown = null
            statuses.remove(pending.id)
            keepDraft()
        }
    }

    private fun updateShown(pending: PendingAdjustment, change: (SesuaikanStokUiState) -> SesuaikanStokUiState) {
        if (pending.id == shown?.id) _state.update(change)
    }

    private fun updateIn(id: Int, change: (SesuaikanStokUiState) -> SesuaikanStokUiState) {
        if (id == session) _state.update(change)
    }

    /** Meninggalkan barang yang belum pasti untuk menghitung barang lain; kirimannya pindah ke daftar di atas form. */
    fun countAnother() {
        if (_state.value.phase != AdjustPhase.UNCONFIRMED && _state.value.phase != AdjustPhase.NOT_RECORDED) return
        shown = null
        session++
        savedState.remove<String>(KEY_DRAFT)
        blank { it }
        refreshOthers()
    }

    private fun refreshOthers() {
        othersJob?.cancel()
        othersJob = viewModelScope.launch {
            val waiting = sources.pending.all().filter { it.id != shown?.id }
                .map { it.toOther(statuses[it.id] ?: OtherStatus.UNCONFIRMED) }
            _state.update { it.copy(others = waiting.filter { row -> row.id != shown?.id } + settled) }
        }
    }

    // ---------- catatan di perangkat ----------

    /** Selama perubahan stok belum dijawab, yang disimpan stok lama supaya perubahannya tetap ditunjukkan nanti. */
    private fun keepDraft() {
        val current = _state.value
        val target = current.target ?: return
        val stock = current.change?.takeIf { !it.isAnswered }?.previous ?: current.stock
        savedState[KEY_DRAFT] = PENDING_JSON.encodeToString(Draft(target, current.form, stock.takeIf { current.form.hasInput }))
    }

    private fun timeOf(millis: Long): LocalDateTime = Instant.ofEpochMilli(millis).atZone(zone).toLocalDateTime()

    @Serializable
    private data class Draft(val target: AdjustTarget, val form: AdjustForm, val stock: StockBasis?)

    private companion object {
        const val KEY_DRAFT = "isian"
        const val FIND_LIMIT = 50
        val BUSY = setOf(OtherStatus.SENDING, OtherStatus.CHECKING)
        val MOVED_CODES = setOf(
            ApiErrorCodes.STOCK_VERSION_CONFLICT,
            ApiErrorCodes.OPENING_BALANCE_EXISTS,
            ApiErrorCodes.OPENING_BALANCE_NOT_ALLOWED,
        )
        val CHANGED_NOTICE = AdjustNotice(
            title = "Stok berubah selagi kamu mengisi",
            message = "Penyesuaian ini tidak menimpa stok. Stok terbarunya belum bisa dimuat. Isian tetap ada, ketuk Periksa lagi.",
            isWarning = true,
        )
        val NOT_RECORDED_NOTICE = AdjustNotice(
            title = "Belum tersimpan",
            message = "Penyesuaian ini belum tercatat. Kirim lagi aman, tidak akan tercatat dua kali.",
            isWarning = true,
        )
    }
}

internal fun unconfirmedNotice(waitMessage: String?) = AdjustNotice(
    title = "Belum pasti tersimpan",
    message = waitMessage ?: "Internet terputus sebelum ada jawaban. Isian dikunci supaya stok tidak disesuaikan dua kali. " +
        "Ketuk Periksa lagi, atau hitung barang lain dulu.",
    isWarning = true,
)

private fun openingNotice(isTaken: Boolean) = AdjustNotice(
    title = "Belum tersimpan",
    message = if (isTaken) "Saldo awal sudah pernah diisi. Pakai Opname." else "Barang ini sudah punya mutasi. Pakai Opname.",
    offersOpname = true,
)

private fun adjustedNotif(pending: PendingAdjustment): Notif {
    val quantity = formatProdukQtyUnit(pending.content.quantity.toBigDecimal(), pending.stock.unit)
    return Notif(NotifKind.BERHASIL, "Stok disesuaikan", "${pending.stock.name}, sekarang $quantity")
}
