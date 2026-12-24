package id.dagara.app.ui.produk.harga

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import id.dagara.app.data.local.database.PendingSubmissionRecord
import id.dagara.app.data.local.database.PendingSubmissionStatus
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.remote.v1.ProductPricingBody
import id.dagara.app.data.repository.ProductCatalogRepository
import id.dagara.app.data.repository.ProductPricingRepository
import id.dagara.app.data.repository.RepositoryResult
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
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/**
 * Edit harga satu produk. Satu kali simpan = satu permintaan dengan satu kunci idempotensi.
 *
 * Sebelum dikirim, isi dan kuncinya dicatat di perangkat pada [pendingScope] (per usaha, pengguna, dan produk). Bila
 * jawabannya hilang, isian terkunci dan hanya isi serta kunci yang sama yang boleh dikirim ulang lewat [checkAgain].
 */
internal class EditHargaViewModel(
    private val productId: String,
    private val pendingScope: String,
    private val catalogRepository: ProductCatalogRepository,
    private val pricingRepository: ProductPricingRepository,
    private val pendingStore: PendingSubmissionStore,
    private val savedState: SavedStateHandle = SavedStateHandle(),
    online: Flow<Boolean> = emptyFlow(),
    private val newKey: () -> String = { UUID.randomUUID().toString() },
    private val clockMillis: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    private class Attempt(val content: JsonObject, val key: String)

    private val _state = MutableStateFlow(EditHargaUiState())
    val state: StateFlow<EditHargaUiState> = _state.asStateFlow()

    /** Permintaan yang terakhir dikirim atau disiapkan. */
    private var attempt: Attempt? = savedState.get<List<String>>(KEY_ATTEMPT)
        ?.takeIf { it.size == 2 }
        ?.let { saved -> runCatching { Attempt(JSON.parseToJsonElement(saved[0]).jsonObject, saved[1]) }.getOrNull() }
    private var loadJob: Job? = null

    init {
        viewModelScope.launch { online.collect { value -> _state.update { it.copy(isOnline = value) } } }
        load()
    }

    /** Harga selalu dari server, bukan dari data tersimpan, supaya `updatedAt` dan aturannya terbaru. */
    fun load() {
        if (loadJob?.isActive == true) return
        loadJob = viewModelScope.launch {
            if (restorePending() || restoreDraft()) return@launch
            _state.update { it.copy(isLoading = true, loadError = null) }
            when (val result = catalogRepository.getDetail(productId)) {
                is RepositoryResult.Success -> result.data.toPriceBase().let { base -> show(base, base.form) }
                else -> _state.update { it.copy(isLoading = false, loadError = result.loadMessage()) }
            }
        }
    }

    private suspend fun restorePending(): Boolean {
        val record = pendingStore.load(pendingScope) ?: return false
        val restored = runCatching {
            JSON.decodeFromString<PendingPriceSave>(record.payloadJson.orEmpty()) to
                JSON.parseToJsonElement(record.intentJson).jsonObject
        }.getOrNull()
        if (restored == null) {
            pendingStore.clear(pendingScope)
            return false
        }
        val (saved, content) = restored
        remember(Attempt(content, record.idempotencyKey))
        _state.update { it.copy(base = saved.base, form = saved.form, isLoading = false, loadError = null) }
        lock()
        return true
    }

    private fun restoreDraft(): Boolean {
        val draft = savedState.get<String>(KEY_DRAFT) ?: return false
        val saved = runCatching { JSON.decodeFromString<PendingPriceSave>(draft) }.getOrNull() ?: return false
        // Belum ada yang diubah: lebih baik memuat harga terbaru.
        if (!hasUnsavedInput(saved.form, saved.base)) return false
        show(saved.base, saved.form)
        return true
    }

    private fun show(base: PriceBase, form: PriceForm) {
        _state.update { it.copy(base = base, form = form, isLoading = false, loadError = null) }
        keepDraft()
    }

    fun edit(change: (PriceForm) -> PriceForm) {
        val current = _state.value
        val form = current.form ?: return
        if (!current.isEditable) return
        val changed = change(form)
        if (changed == form) return
        _state.update {
            it.copy(
                form = changed,
                serverIssue = null,
                costNote = it.costNote.takeIf { changed.cost == form.cost },
            )
        }
        keepDraft()
    }

    fun save() {
        val current = _state.value
        val base = current.base ?: return
        val form = current.form ?: return
        if (!current.canSave) return
        // Diubah langsung di sini, bukan di dalam coroutine, supaya ketukan kedua tidak lolos.
        _state.update { it.copy(phase = SavePhase.SAVING, notice = null, serverIssue = null, costNote = null) }
        viewModelScope.launch { send(base, form, mayRetryWithNewVersion = true) }
    }

    /** Kirim ulang isi dan kunci yang sama; server menjawab hasil penyimpanan pertama bila memang sudah tersimpan. */
    fun checkAgain() {
        val pending = attempt ?: return
        if (_state.value.phase != SavePhase.UNCONFIRMED) return
        _state.update { it.copy(phase = SavePhase.CHECKING) }
        viewModelScope.launch {
            val result = pricingRepository.savePricing(productId, pending.content, pending.key)
            val isServerError = (result as? RepositoryResult.Error)?.httpStatus == 500
            when (val outcome = classifySave(result, isRecheck = true)) {
                // Server hidup tetapi terus gagal: baca datanya untuk memastikan.
                SaveOutcome.Unknown -> if (isServerError) verifyByReading() else lock()
                else -> settle(outcome, mayRetryWithNewVersion = false)
            }
        }
    }

    /** Memuat data terbaru setelah bentrok yang gagal dimuat sebelumnya. */
    fun reloadLatest() {
        val current = _state.value
        if (!current.needsReload || current.phase != SavePhase.IDLE) return
        _state.update { it.copy(phase = SavePhase.SAVING) }
        viewModelScope.launch { resolveConflict(costOnly = false, mayRetryWithNewVersion = false) }
    }

    private suspend fun send(base: PriceBase, form: PriceForm, mayRetryWithNewVersion: Boolean) {
        val content = ProductPricingBody.content(buildPricingUpdate(form, base))
        val next = attempt?.takeIf { it.content == content } ?: Attempt(content, newKey())
        remember(next)
        if (!persist(next, base, form)) {
            unlock(PriceNotice("Harga belum tersimpan", "Penyimpanan perangkat bermasalah. Coba lagi."))
            return
        }
        settle(classifySave(pricingRepository.savePricing(productId, content, next.key), isRecheck = false), mayRetryWithNewVersion)
    }

    private suspend fun settle(outcome: SaveOutcome, mayRetryWithNewVersion: Boolean) {
        when (outcome) {
            is SaveOutcome.Saved -> finish()
            SaveOutcome.Unknown -> lock()
            SaveOutcome.KeyReused -> verifyByReading()
            SaveOutcome.ProductChanged -> resolveConflict(costOnly = false, mayRetryWithNewVersion)
            SaveOutcome.CostChanged -> resolveConflict(costOnly = true, mayRetryWithNewVersion)
            SaveOutcome.NotSent -> {
                forgetPending()
                unlock(PriceNotice("Harga belum tersimpan", "Tidak tersambung ke internet. Isian tetap ada, coba lagi setelah tersambung."))
            }
            is SaveOutcome.RuleInvalid -> {
                forgetPending()
                val issue = outcome.issue
                val place = if (issue.field == ServerIssueField.DISCOUNT) "Diskon katalog" else "Tingkat ${issue.tierIndex + 1}"
                unlock(PriceNotice("Harga belum tersimpan", "$place: ${issue.message}"), issue)
            }
            is SaveOutcome.Rejected -> {
                forgetPending()
                unlock(PriceNotice("Harga belum tersimpan", outcome.message))
            }
        }
    }

    private suspend fun finish() {
        withContext(NonCancellable) { forgetPending() }
        savedState.remove<String>(KEY_DRAFT)
        remember(null)
        _state.update {
            it.copy(phase = SavePhase.IDLE, notice = null, savedMessage = "Harga ${it.base?.name.orEmpty()} tersimpan.")
        }
    }

    private suspend fun lock() {
        val record = pendingStore.load(pendingScope)
        if (record != null && record.status != PendingSubmissionStatus.AMBIGUOUS) {
            pendingStore.save(record.copy(status = PendingSubmissionStatus.AMBIGUOUS, updatedAt = clockMillis()))
        }
        _state.update {
            it.copy(
                phase = SavePhase.UNCONFIRMED,
                serverIssue = null,
                notice = PriceNotice(
                    title = "Belum dipastikan tersimpan",
                    message = "Koneksi terputus sebelum server menjawab. Isian dikunci supaya harga tidak tersimpan dua kali. " +
                        "Ketuk Periksa lagi untuk memastikannya.",
                ),
            )
        }
    }

    private fun unlock(notice: PriceNotice?, issue: ServerIssue? = null) =
        _state.update { it.copy(phase = SavePhase.IDLE, notice = notice, serverIssue = issue) }

    /** Membandingkan data server dengan isian yang dikirim. Hanya dipakai bila kirim ulang tidak memberi jawaban. */
    private suspend fun verifyByReading() {
        val current = _state.value
        val base = current.base ?: return
        val form = current.form ?: return
        val latest = (catalogRepository.getDetail(productId) as? RepositoryResult.Success)?.data?.toPriceBase()
        when {
            latest == null -> lock()
            latest.matches(form) -> finish()
            else -> {
                forgetPending()
                remember(null)
                if (latest.updatedAt == base.updatedAt && latest.cost == base.cost) {
                    unlock(PriceNotice("Harga belum tersimpan", "Sudah diperiksa: harga di server belum berubah. Simpan lagi."))
                } else {
                    showConflict(base, form, latest, costOnly = false)
                }
            }
        }
    }

    /**
     * Server menolak karena datanya sudah berubah, jadi permintaan ini pasti tidak tersimpan. Bila yang berubah bukan
     * harga (misalnya sakelar atau foto yang baru disimpan sendiri), langsung dikirim ulang dengan versi terbaru.
     */
    private suspend fun resolveConflict(costOnly: Boolean, mayRetryWithNewVersion: Boolean) {
        val current = _state.value
        val base = current.base ?: return
        val form = current.form ?: return
        forgetPending()
        remember(null)
        val latest = (catalogRepository.getDetail(productId) as? RepositoryResult.Success)?.data?.toPriceBase()
        if (latest == null) {
            _state.update {
                it.copy(
                    phase = SavePhase.IDLE,
                    needsReload = true,
                    notice = PriceNotice(
                        title = "Data produk sudah berubah",
                        message = "Harga belum tersimpan, dan data terbaru belum bisa dimuat. Isian tetap ada.",
                        offersReload = true,
                    ),
                )
            }
            return
        }
        if (mayRetryWithNewVersion && latest.hasSamePrices(base)) {
            _state.update { it.copy(base = latest) }
            keepDraft()
            send(latest, form, mayRetryWithNewVersion = false)
            return
        }
        showConflict(base, form, latest, costOnly)
    }

    private fun showConflict(base: PriceBase, form: PriceForm, latest: PriceBase, costOnly: Boolean) {
        val changes = describeServerChanges(base, latest)
        val costChanged = base.cost != latest.cost
        val rebased = rebaseForm(form, base, latest)
        val title = if (costOnly && costChanged) "Harga beli baru saja berubah" else "Produk ini baru saja diubah"
        val message = when {
            changes.isEmpty() -> "Data produk sudah diperbarui. Periksa lagi, lalu simpan."
            else -> "Yang berubah: ${changes.joinToString(", ")}. Isian Anda tetap ada. Periksa lagi, lalu simpan."
        }
        _state.update {
            it.copy(
                base = latest,
                form = rebased,
                phase = SavePhase.IDLE,
                needsReload = false,
                notice = PriceNotice(title, message),
                serverIssue = null,
                costNote = if (costChanged && isCostChanged(rebased, latest)) {
                    "Harga beli sekarang ${costText(latest.cost)}, sebelumnya ${costText(base.cost)}."
                } else {
                    null
                },
            )
        }
        keepDraft()
    }

    private suspend fun persist(next: Attempt, base: PriceBase, form: PriceForm): Boolean {
        val now = clockMillis()
        return pendingStore.save(
            PendingSubmissionRecord(
                scope = pendingScope,
                idempotencyKey = next.key,
                intentJson = next.content.toString(),
                payloadJson = JSON.encodeToString(PendingPriceSave(base, form)),
                status = PendingSubmissionStatus.IN_FLIGHT,
                createdAt = now,
                updatedAt = now,
            ),
        )
    }

    private suspend fun forgetPending() = pendingStore.clear(pendingScope)

    private fun remember(next: Attempt?) {
        attempt = next
        if (next == null) savedState.remove<List<String>>(KEY_ATTEMPT)
        else savedState[KEY_ATTEMPT] = arrayListOf(next.content.toString(), next.key)
    }

    private fun keepDraft() {
        val current = _state.value
        val base = current.base ?: return
        val form = current.form ?: return
        savedState[KEY_DRAFT] = JSON.encodeToString(PendingPriceSave(base, form))
    }

    companion object {
        private const val KEY_DRAFT = "isian"
        private const val KEY_ATTEMPT = "kiriman"
        private val JSON = Json { ignoreUnknownKeys = true }

        fun factory(
            productId: String,
            pendingScope: String,
            catalogRepository: ProductCatalogRepository,
            pricingRepository: ProductPricingRepository,
            pendingStore: PendingSubmissionStore,
            online: Flow<Boolean>,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                EditHargaViewModel(
                    productId, pendingScope, catalogRepository, pricingRepository, pendingStore, createSavedStateHandle(), online,
                )
            }
        }
    }
}

private fun RepositoryResult<*>.loadMessage(): String = when {
    ServerUnavailabilityClassifier.isServerUnavailable(this) ->
        "Edit harga butuh internet supaya harganya yang terbaru. Periksa koneksi, lalu coba lagi."
    this is RepositoryResult.Error -> message
    else -> "Harga gagal dimuat. Coba lagi."
}
