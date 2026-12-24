package id.dagara.app.ui.produk.form

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.local.database.PendingSubmissionRecord
import id.dagara.app.data.local.database.PendingSubmissionStatus
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.repository.ProductCatalogRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.produk.harga.costText
import id.dagara.app.ui.produk.harga.isCostChanged
import java.util.UUID
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/**
 * Tambah dan Edit produk. Satu tombol Simpan mengerjakan beberapa langkah berurutan ([SaveStep]).
 *
 * Sebelum tiap langkah dikirim, isian, langkah tersisa, dan kuncinya dicatat di perangkat pada [pendingScope]. Bila
 * jawabannya hilang, isian terkunci dan hanya isi serta kunci yang sama yang dikirim ulang ([checkAgain]). Setelah
 * produk baru dipastikan tersimpan, ID-nya ikut dicatat, jadi melanjutkan tidak pernah membuat produk kedua.
 */
internal class ProdukFormViewModel(
    /** `null` = tambah produk. */
    private val productId: String?,
    private val pendingScope: String,
    private val catalogRepository: ProductCatalogRepository,
    private val steps: ProdukSaveSteps,
    private val photoFiles: ProductPhotoFiles,
    private val pendingStore: PendingSubmissionStore,
    private val savedState: SavedStateHandle = SavedStateHandle(),
    online: Flow<Boolean> = emptyFlow(),
    /** Tanggal hari ini menurut zona waktu toko, `YYYY-MM-DD`. */
    private val today: () -> String,
    private val newKey: () -> String = { UUID.randomUUID().toString() },
    private val clockMillis: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    @Serializable
    private data class Attempt(val content: JsonObject, val key: String)

    @Serializable
    private data class Draft(val base: ProdukBase?, val form: ProdukForm)

    private val _state = MutableStateFlow(ProdukFormUiState(isNew = productId == null, isLoading = true))
    val state: StateFlow<ProdukFormUiState> = _state.asStateFlow()

    /** Isi produk yang terakhir dikirim; isi yang sama memakai kunci yang sama. */
    private var attempt: Attempt? = savedState.get<String>(KEY_ATTEMPT)?.let(::decodeOrNull)

    /** Simpan yang belum selesai; sama dengan yang tercatat di perangkat. */
    private var pending: PendingProdukSave? = null
    private var loadJob: Job? = null

    init {
        viewModelScope.launch { online.collect { value -> _state.update { it.copy(isOnline = value) } } }
        load()
    }

    /** Edit selalu memakai data terbaru dari server, bukan data tersimpan. */
    fun load() {
        if (loadJob?.isActive == true) return
        loadJob = viewModelScope.launch {
            _state.update { it.copy(isLoading = true, loadError = null) }
            if (restorePending() || restoreDraft()) return@launch
            if (productId == null) return@launch show(null, ProdukForm())
            when (val result = catalogRepository.getDetail(productId)) {
                is RepositoryResult.Success -> result.data.toProdukBase().let { show(it, it.form) }
                else -> _state.update { it.copy(isLoading = false, loadError = result.loadMessage()) }
            }
        }
    }

    private suspend fun restorePending(): Boolean {
        val record = pendingStore.load(pendingScope) ?: return false
        val saved = decodeOrNull<PendingProdukSave>(record.payloadJson.orEmpty())
        if (saved == null) {
            pendingStore.clear(pendingScope)
            return false
        }
        pending = saved
        remember(Attempt(saved.plan.content, saved.plan.key))
        _state.update { it.copy(base = saved.base, form = saved.form, isLoading = false) }
        if (saved.plan.isStopped) showPartial(saved) else lock(saved)
        return true
    }

    private fun restoreDraft(): Boolean {
        val draft = savedState.get<String>(KEY_DRAFT)?.let { decodeOrNull<Draft>(it) } ?: return false
        // Belum ada yang diubah: lebih baik memuat data terbaru.
        if (draft.base == null != (productId == null) || !hasUnsavedInput(draft.form, draft.base)) return false
        show(draft.base, draft.form)
        return true
    }

    private fun show(base: ProdukBase?, form: ProdukForm) {
        _state.update { it.copy(base = base, form = form, isLoading = false, loadError = null) }
        keepDraft()
    }

    fun edit(change: (ProdukForm) -> ProdukForm) {
        val current = _state.value
        val form = current.form ?: return
        if (!current.isEditable) return
        val changed = change(form)
        if (changed == form) return
        _state.update {
            it.copy(
                form = changed,
                issues = ServerIssues(),
                costNote = it.costNote.takeIf { changed.price.cost == form.price.cost },
            )
        }
        keepDraft()
    }

    // ---------- foto ----------

    /** [source] = alamat foto dari galeri atau kamera; [temporaryPath] berkas kamera yang dihapus sesudahnya. */
    fun pickPhoto(source: String, temporaryPath: String?) {
        if (!_state.value.isEditable || _state.value.isPreparingPhoto) return
        _state.update { it.copy(isPreparingPhoto = true, photoError = null) }
        viewModelScope.launch {
            val path = photoFiles.prepare(source)
            temporaryPath?.let { photoFiles.delete(it) }
            // Aplikasi bisa ditutup sistem selama kamera terbuka; fotonya menunggu formulir selesai dimuat lagi.
            loadJob?.join()
            _state.update { it.copy(isPreparingPhoto = false, photoError = if (path == null) UNREADABLE_PHOTO else null) }
            if (path != null) replacePhoto(FormPhoto(newPath = path))
        }
    }

    fun removePhoto() {
        if (!_state.value.isEditable) return
        _state.update { it.copy(photoError = null) }
        replacePhoto(FormPhoto(removeOld = _state.value.base?.photoUrl != null))
    }

    fun showPhotoError(message: String) = _state.update { it.copy(photoError = message) }

    private fun replacePhoto(photo: FormPhoto) {
        val old = _state.value.form?.photo?.newPath
        edit { it.copy(photo = photo) }
        if (old != null && old != photo.newPath) viewModelScope.launch { photoFiles.delete(old) }
    }

    // ---------- simpan ----------

    fun save() {
        val current = _state.value
        if (!current.canSave) return
        // Harga beli kosong boleh disimpan, tetapi hanya setelah pemilik tahu akibatnya.
        if (current.isNew && current.form?.price?.costValue == 0L) {
            _state.update { it.copy(asksAboutCost = true) }
        } else {
            start(mayRetry = true)
        }
    }

    fun answerCostQuestion(saveAnyway: Boolean) {
        if (!_state.value.asksAboutCost) return
        _state.update { it.copy(asksAboutCost = false) }
        if (saveAnyway && _state.value.canSave) start(mayRetry = true)
    }

    private fun start(mayRetry: Boolean) {
        val current = _state.value
        val form = current.form ?: return
        // Diubah langsung di sini, bukan di dalam coroutine, supaya ketukan kedua tidak lolos.
        _state.update { it.copy(phase = FormPhase.SAVING, notice = null, issues = ServerIssues(), costNote = null) }
        viewModelScope.launch { begin(current.base, form, mayRetry) }
    }

    private suspend fun begin(base: ProdukBase?, form: ProdukForm, mayRetry: Boolean) {
        val content = form.toRequest(base)
        val key = attempt?.takeIf { it.content == content }?.key ?: newKey()
        remember(Attempt(content, key))
        val save = PendingProdukSave(
            base = base,
            form = form,
            plan = SavePlan(
                steps = plannedSteps(form, base),
                content = content,
                key = key,
                productId = productId,
                updatedAt = base?.updatedAt.orEmpty(),
                stockDate = today(),
            ),
        )
        if (!keep(save, PendingSubmissionStatus.IN_FLIGHT)) {
            unlock(FormNotice("Belum tersimpan", "Penyimpanan perangkat bermasalah. Coba lagi."))
            return
        }
        runSteps(save, isRecheck = false, mayRetry = mayRetry)
    }

    private fun plannedSteps(form: ProdukForm, base: ProdukBase?): List<SaveStep> {
        val changed = base?.let { changedParts(form, it) }
        return listOfNotNull(
            SaveStep.PRODUCT.takeIf { changed == null || changed.any(ProdukPart::isProduct) },
            SaveStep.TIERS.takeIf { base == null && form.price.tiers.isNotEmpty() },
            SaveStep.STOCK.takeIf { base == null && form.openingQuantity != null },
            SaveStep.ACTIVE.takeIf { changed != null && ProdukPart.ACTIVE in changed },
            SaveStep.PHOTO.takeIf { form.photo.isChanged },
        )
    }

    /** Kirim ulang isi dan kunci yang sama; server menjawab hasil penyimpanan pertama bila memang sudah tersimpan. */
    fun checkAgain() {
        val save = pending ?: return
        if (_state.value.phase != FormPhase.UNCONFIRMED) return
        _state.update { it.copy(phase = FormPhase.CHECKING) }
        viewModelScope.launch { runSteps(save, isRecheck = true, mayRetry = false) }
    }

    /** Mengerjakan langkah tersisa setelah produk baru tersimpan. */
    fun continueRemaining() {
        val save = pending ?: return
        if (_state.value.phase != FormPhase.PARTIAL) return
        if (save.plan.steps.isEmpty()) return finish(save)
        _state.update { it.copy(phase = FormPhase.SAVING, notice = null) }
        // Langkah ini pasti belum tersimpan, jadi tanggalnya boleh mengikuti hari ini.
        val resumed = save.copy(plan = save.plan.copy(isStopped = false, stockDate = today()), notice = null)
        viewModelScope.launch { runSteps(resumed, isRecheck = false, mayRetry = false) }
    }

    /** Tidak meneruskan langkah yang tersisa; produknya sendiri sudah tersimpan. */
    fun skipRemaining() {
        val save = pending ?: return
        val canSkip = _state.value.phase == FormPhase.PARTIAL || _state.value.phase == FormPhase.UNCONFIRMED
        if (canSkip && _state.value.isNew && save.plan.productId != null) finish(save)
    }

    private suspend fun runSteps(started: PendingProdukSave, isRecheck: Boolean, mayRetry: Boolean) {
        var save = started
        var recheck = isRecheck
        var retries = 0
        while (save.plan.steps.isNotEmpty()) {
            save = save.copy(plan = steps.prepare(save.plan, save.form, newKey))
            keep(save, PendingSubmissionStatus.IN_FLIGHT)
            val step = save.plan.steps.first()
            when (val outcome = steps.run(save.plan, save.form, recheck)) {
                is StepOutcome.Done -> save = save.after(step, outcome.plan)
                is StepOutcome.Retry -> {
                    if (retries++ > 0) return stop(save, step, Rejection("Produk baru saja diubah. Coba lagi."))
                    save = save.copy(plan = outcome.plan)
                }
                is StepOutcome.Skipped -> save = save.skipping(outcome)
                is StepOutcome.Stopped -> {
                    if (outcome.needsNewKey) remember(null)
                    return stop(save, step, outcome.rejection)
                }
                StepOutcome.Unknown -> return lock(save)
                StepOutcome.ProductChanged -> return resolveConflict(save, costOnly = false, mayRetry = mayRetry)
                StepOutcome.CostChanged -> return resolveConflict(save, costOnly = true, mayRetry = mayRetry)
            }
            recheck = false
            pending = save
            _state.update { it.copy(base = save.base, form = save.form, savedProductId = save.newProductId) }
        }
        when {
            save.plan.skipped.isEmpty() -> finish(save)
            productId == null -> stopWithSkipped(save)
            else -> {
                forgetPending()
                unlock(FormNotice("Perubahan produk sudah tersimpan", save.plan.skipped.joinToString(" "), isWarning = true))
                keepDraft()
            }
        }
    }

    private fun PendingProdukSave.after(step: SaveStep, plan: SavePlan): PendingProdukSave {
        val next = plan.copy(steps = plan.steps.drop(1), hasProgress = true)
        val newBase = when (step) {
            SaveStep.PRODUCT -> base?.afterSaved(form, plan.updatedAt)
            SaveStep.ACTIVE -> base?.let { it.copy(form = it.form.copy(isActive = form.isActive)) }
            else -> base
        }
        // Alasan mengubah harga beli sudah terkirim bersama perubahannya.
        val newForm = if (base != null && step == SaveStep.PRODUCT) form.copy(price = form.price.copy(costReason = "")) else form
        return copy(base = newBase, form = newForm, plan = next)
    }

    private fun PendingProdukSave.skipping(outcome: StepOutcome.Skipped) = copy(
        form = if (plan.steps.first() == SaveStep.PHOTO) form.copy(photo = FormPhoto()) else form,
        plan = plan.copy(
            steps = plan.steps.drop(1),
            skipped = plan.skipped + outcome.reason,
            offersAdjustStock = plan.offersAdjustStock || outcome.offersAdjustStock,
        ),
    )

    private fun finish(save: PendingProdukSave) {
        val id = save.plan.productId ?: return
        pending = null
        remember(null)
        savedState.remove<String>(KEY_DRAFT)
        val name = save.form.name.trim()
        val message = when {
            productId != null -> "Perubahan $name tersimpan."
            save.plan.sku.isEmpty() -> "Produk $name tersimpan."
            else -> "Produk $name tersimpan dengan SKU ${save.plan.sku}."
        }
        viewModelScope.launch {
            withContext(NonCancellable) {
                pendingStore.clear(pendingScope)
                save.form.photo.newPath?.let { photoFiles.delete(it) }
            }
            _state.update {
                it.copy(phase = FormPhase.EDITING, notice = null, remaining = emptyList(), finished = FinishedSave(id, message))
            }
        }
    }

    private suspend fun lock(save: PendingProdukSave) {
        keep(save, PendingSubmissionStatus.AMBIGUOUS)
        val step = save.plan.steps.first()
        val notice = when {
            step == SaveStep.PRODUCT -> FormNotice(
                title = "Belum dipastikan tersimpan",
                message = "Koneksi terputus sebelum server menjawab. Isian dikunci supaya tidak tersimpan dua kali. " +
                    "Ketuk Periksa lagi untuk memastikannya.",
                isWarning = true,
            )
            else -> FormNotice(
                title = if (save.savedSomething) "$SAVED_TITLE. ${step.label} belum dipastikan." else "${step.label} belum dipastikan",
                message = "Koneksi terputus sebelum server menjawab. Ketuk Periksa lagi untuk memastikannya.",
                isWarning = true,
            )
        }
        _state.update {
            it.copy(
                phase = FormPhase.UNCONFIRMED,
                notice = notice,
                issues = ServerIssues(),
                savedProductId = save.newProductId,
                remaining = save.plan.steps,
            )
        }
    }

    /** Langkah [step] pasti belum tersimpan. */
    private suspend fun stop(save: PendingProdukSave, step: SaveStep, rejection: Rejection) {
        val title = if (save.savedSomething) "$SAVED_TITLE. ${step.label} belum." else "Belum tersimpan"
        val notice = FormNotice(title, rejection.message, isWarning = save.savedSomething, action = rejection.action)
        if (productId == null && save.plan.productId != null) {
            val stopped = save.copy(plan = save.plan.copy(isStopped = true), notice = notice)
            keep(stopped, PendingSubmissionStatus.IN_FLIGHT)
            showPartial(stopped)
        } else {
            forgetPending()
            unlock(notice, rejection.issues)
            keepDraft()
        }
    }

    /** Semua langkah selesai, tetapi ada yang tidak bisa disimpan dan pemilik perlu tahu. */
    private suspend fun stopWithSkipped(save: PendingProdukSave) {
        val stopped = save.copy(
            plan = save.plan.copy(isStopped = true),
            notice = FormNotice(
                title = SAVED_TITLE,
                message = save.plan.skipped.joinToString(" "),
                isWarning = true,
                action = NoticeAction.ADJUST_STOCK.takeIf { save.plan.offersAdjustStock },
            ),
        )
        keep(stopped, PendingSubmissionStatus.IN_FLIGHT)
        showPartial(stopped)
    }

    private fun showPartial(save: PendingProdukSave) = _state.update {
        it.copy(
            phase = FormPhase.PARTIAL,
            notice = save.notice,
            issues = ServerIssues(),
            savedProductId = save.plan.productId,
            remaining = save.plan.steps,
        )
    }

    private val PendingProdukSave.savedSomething: Boolean get() = plan.hasProgress

    private val PendingProdukSave.newProductId: String? get() = if (productId == null) plan.productId else null

    private fun unlock(notice: FormNotice?, issues: ServerIssues = ServerIssues()) = _state.update {
        it.copy(phase = FormPhase.EDITING, notice = notice, issues = issues, remaining = emptyList(), needsReload = false)
    }

    // ---------- data berubah di server ----------

    /**
     * Server menolak karena datanya sudah berubah, jadi permintaan ini pasti tidak tersimpan. Bila yang berubah hanya
     * waktunya (misalnya foto diganti di HP lain), langsung dikirim ulang dengan versi terbaru.
     */
    private suspend fun resolveConflict(save: PendingProdukSave, costOnly: Boolean, mayRetry: Boolean) {
        val base = save.base ?: return
        forgetPending()
        remember(null)
        val latest = readBase()
        when {
            latest == null -> {
                unlock(
                    FormNotice(
                        title = "Data produk sudah berubah",
                        message = "Belum tersimpan, dan data terbaru belum bisa dimuat. Isian tetap ada.",
                        action = NoticeAction.RELOAD,
                    ),
                )
                _state.update { it.copy(needsReload = true) }
            }
            mayRetry && describeProdukChanges(base, latest).isEmpty() && base.isUnitLocked == latest.isUnitLocked -> {
                _state.update { it.copy(base = latest) }
                begin(latest, save.form, mayRetry = false)
            }
            else -> showConflict(base, save.form, latest, costOnly)
        }
    }

    private fun showConflict(base: ProdukBase, form: ProdukForm, latest: ProdukBase, costOnly: Boolean) {
        val changes = describeProdukChanges(base, latest)
        val rebased = rebaseProdukForm(form, base, latest)
        val costChanged = base.price.cost != latest.price.cost
        unlock(
            FormNotice(
                title = if (costOnly && costChanged) "Harga beli baru saja berubah" else "Produk ini baru saja diubah",
                message = when {
                    changes.isEmpty() -> "Data produk sudah diperbarui. Periksa lagi, lalu simpan."
                    else -> "Yang berubah: ${changes.joinToString(", ")}. Isian kamu tetap ada. Periksa lagi, lalu simpan."
                },
            ),
        )
        _state.update {
            it.copy(
                base = latest,
                form = rebased,
                costNote = if (costChanged && isCostChanged(rebased.price, latest.price)) {
                    "Harga beli sekarang ${costText(latest.price.cost)}, sebelumnya ${costText(base.price.cost)}."
                } else {
                    null
                },
            )
        }
        keepDraft()
    }

    /** Memuat data terbaru setelah bentrok yang gagal dimuat sebelumnya. */
    fun reloadLatest() {
        val current = _state.value
        val base = current.base ?: return
        val form = current.form ?: return
        if (!current.needsReload || !current.isEditable) return
        _state.update { it.copy(phase = FormPhase.SAVING) }
        viewModelScope.launch {
            val latest = readBase()
            if (latest == null) _state.update { it.copy(phase = FormPhase.EDITING) }
            else showConflict(base, form, latest, costOnly = false)
        }
    }

    /** Dipanggil sebelum membuka layar lain yang bisa mengubah produk ini, misalnya Edit harga. */
    fun expectChanges() {
        savedState[KEY_REFRESH] = true
    }

    /** Kembali dari layar itu: data terbaru dipakai sebagai dasar, isian yang belum disimpan tetap ada. */
    fun refreshIfExpected() {
        if (savedState.get<Boolean>(KEY_REFRESH) != true) return
        savedState.remove<Boolean>(KEY_REFRESH)
        if (_state.value.base == null || !_state.value.isEditable) return
        viewModelScope.launch {
            val latest = readBase() ?: return@launch
            val current = _state.value
            val base = current.base ?: return@launch
            val form = current.form ?: return@launch
            if (!current.isEditable || latest == base) return@launch
            _state.update { it.copy(base = latest, form = rebaseProdukForm(form, base, latest), notice = null, issues = ServerIssues()) }
            keepDraft()
        }
    }

    private suspend fun readBase(): ProdukBase? =
        productId?.let { (catalogRepository.getDetail(it) as? RepositoryResult.Success)?.data?.toProdukBase() }

    // ---------- catatan di perangkat ----------

    private suspend fun keep(save: PendingProdukSave, status: PendingSubmissionStatus): Boolean {
        pending = save
        val now = clockMillis()
        return pendingStore.save(
            PendingSubmissionRecord(
                scope = pendingScope,
                idempotencyKey = save.plan.key,
                intentJson = save.plan.content.toString(),
                payloadJson = JSON.encodeToString(save),
                status = status,
                createdAt = now,
                updatedAt = now,
            ),
        )
    }

    private suspend fun forgetPending() {
        pending = null
        pendingStore.clear(pendingScope)
    }

    private fun remember(next: Attempt?) {
        attempt = next
        if (next == null) savedState.remove<String>(KEY_ATTEMPT) else savedState[KEY_ATTEMPT] = JSON.encodeToString(next)
    }

    private fun keepDraft() {
        val current = _state.value
        val form = current.form ?: return
        savedState[KEY_DRAFT] = JSON.encodeToString(Draft(current.base, form))
    }

    private companion object {
        const val KEY_DRAFT = "isian"
        const val KEY_ATTEMPT = "kiriman"
        const val KEY_REFRESH = "muat_ulang"
        const val SAVED_TITLE = "Produk sudah tersimpan"
        const val UNREADABLE_PHOTO = "Foto tidak bisa dibaca. Coba foto lain."
    }
}

private val JSON = Json { ignoreUnknownKeys = true }

private inline fun <reified T> decodeOrNull(text: String): T? = runCatching { JSON.decodeFromString<T>(text) }.getOrNull()

private fun RepositoryResult<*>.loadMessage(): String = when {
    ServerUnavailabilityClassifier.isServerUnavailable(this) ->
        "Edit produk butuh internet supaya datanya yang terbaru. Periksa koneksi, lalu coba lagi."
    this is RepositoryResult.Error -> message
    else -> "Produk gagal dimuat. Coba lagi."
}
