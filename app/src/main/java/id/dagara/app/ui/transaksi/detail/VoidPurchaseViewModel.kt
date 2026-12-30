package id.dagara.app.ui.transaksi.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.local.database.PendingSubmissionRecord
import id.dagara.app.data.local.database.PendingSubmissionStatus
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.local.database.PurchaseVoidReminders
import id.dagara.app.data.model.PurchaseDetail
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.repository.ProductCatalogRepository
import id.dagara.app.data.repository.PurchasingRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.components.notifications.Notif
import id.dagara.app.ui.components.notifications.NotifKind
import id.dagara.app.ui.produk.shared.SendStatus
import id.dagara.app.ui.produk.shared.sendStatus
import id.dagara.app.ui.transaksi.purchaseWaitMessage
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.util.UUID

/**
 * Membatalkan satu nota pembelian. Alasan dan kuncinya dicatat di perangkat sebelum dikirim, sehingga jawaban yang
 * hilang bisa dipastikan lewat "Periksa lagi" tanpa membatalkan dua kali.
 */
internal class VoidPurchaseViewModel(
    private val purchaseId: String,
    private val pendingScope: String,
    private val purchasingRepository: PurchasingRepository,
    private val catalogRepository: ProductCatalogRepository,
    private val pendingStore: PendingSubmissionStore,
    private val reminders: PurchaseVoidReminders,
    private val savedState: SavedStateHandle,
    online: Flow<Boolean>,
    /** Kasir dan layar lain memuat ulang stok serta harga beli. */
    private val onVoided: () -> Unit,
    private val newKey: () -> String = { "purchase-void-${UUID.randomUUID()}" },
    private val clockMillis: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    private val _state = MutableStateFlow(
        VoidPurchaseUiState(
            reason = savedState.get<String>(KEY_REASON).orEmpty(),
            isJustVoided = savedState.get<Boolean>(KEY_JUST_VOIDED) == true,
        ),
    )
    val state: StateFlow<VoidPurchaseUiState> = _state.asStateFlow()

    /** Yang terakhir dikirim; alasan yang sama memakai kunci yang sama. */
    private var attempt: VoidAttempt? = null

    init {
        viewModelScope.launch { online.collect { value -> _state.update { it.copy(isOnline = value) } } }
        viewModelScope.launch { restorePending() }
        refreshReminder()
    }

    private suspend fun restorePending() {
        val record = pendingStore.load(pendingScope) ?: return
        val saved = runCatching { JSON.decodeFromString<VoidAttempt>(record.payloadJson.orEmpty()) }.getOrNull()
        if (saved == null) return pendingStore.clear(pendingScope)
        attempt = saved
        _state.update { it.copy(reason = saved.reason, phase = VoidPhase.UNCONFIRMED, error = null) }
    }

    fun refreshReminder() {
        viewModelScope.launch {
            val number = reminders.get(purchaseId)
            _state.update { it.copy(replacementNumber = number) }
        }
    }

    fun dismissReminder() {
        _state.update { it.copy(replacementNumber = null) }
        viewModelScope.launch { reminders.clear(purchaseId) }
    }

    /** Isi terbaru dari server: nota yang sudah batal tidak perlu diingatkan lagi. */
    fun onPurchaseLoaded(purchase: PurchaseDetail) {
        if (!purchase.isVoided) return
        if (_state.value.replacementNumber != null) dismissReminder()
        if (_state.value.isJustVoided) loadStockAfter(purchase)
    }

    fun open() = _state.update { it.copy(isOpen = true, error = it.error.takeIf { _ -> it.isUnconfirmed }) }

    fun close() = _state.update { if (it.isBusy) it else it.copy(isOpen = false) }

    /** Menutup lembar pembatalan dan memperlihatkan isi nota terbaru. */
    fun openNote() = _state.update { if (it.isBusy) it else it.copy(isOpen = false, error = null, reloadCount = it.reloadCount + 1) }

    fun editReason(value: String) {
        if (_state.value.phase != VoidPhase.EDITING) return
        val reason = value.take(MAX_VOID_REASON)
        savedState[KEY_REASON] = reason
        _state.update { it.copy(reason = reason) }
    }

    fun noticeShown() = _state.update { it.copy(notice = null) }

    fun submit() {
        val current = _state.value
        if (!current.canSubmit) return
        val reason = current.reason.trim()
        val next = attempt?.takeIf { it.reason == reason } ?: VoidAttempt(reason, newKey())
        // Diubah langsung di sini, bukan di dalam coroutine, supaya ketukan kedua tidak lolos.
        _state.update { it.copy(phase = VoidPhase.SENDING, error = null) }
        attempt = next
        viewModelScope.launch {
            if (keep(next, PendingSubmissionStatus.IN_FLIGHT)) {
                send(next, isRecheck = false)
            } else {
                unlock(VoidError.General("Nota belum dibatalkan karena HP ini gagal menyimpan. Coba lagi."))
            }
        }
    }

    /** Mengirim alasan dan kunci yang sama; server menjawab hasil pembatalan pertama bila memang sudah berhasil. */
    fun checkAgain() {
        val saved = attempt ?: return
        if (_state.value.phase != VoidPhase.UNCONFIRMED) return
        _state.update { it.copy(phase = VoidPhase.CHECKING, error = null) }
        viewModelScope.launch { send(saved, isRecheck = true) }
    }

    private suspend fun send(saved: VoidAttempt, isRecheck: Boolean) {
        val result = purchasingRepository.voidPurchase(purchaseId, saved.reason, saved.key)
        when (result.sendStatus(isRecheck)) {
            SendStatus.UNKNOWN -> {
                keep(saved, PendingSubmissionStatus.AMBIGUOUS)
                val wait = (result as? RepositoryResult.Error)?.takeIf { it.httpStatus == 429 }?.let(::purchaseWaitMessage)
                _state.update { it.copy(phase = VoidPhase.UNCONFIRMED, error = wait?.let(VoidError::General)) }
            }
            SendStatus.NOT_SENT -> {
                forgetPending()
                unlock(VoidError.General("Belum terkirim, nota ini belum dibatalkan. Periksa internet, lalu coba lagi."))
            }
            SendStatus.ANSWERED -> {
                forgetPending()
                if (result is RepositoryResult.Success) finish(result.data) else reject(result as RepositoryResult.Error)
            }
        }
    }

    private suspend fun finish(purchase: PurchaseDetail) {
        attempt = null
        savedState.remove<String>(KEY_REASON)
        savedState[KEY_JUST_VOIDED] = true
        withContext(NonCancellable) { reminders.clear(purchaseId) }
        val number = purchase.void?.voidNumber?.takeIf(String::isNotBlank)
        _state.update {
            it.copy(
                isOpen = false,
                reason = "",
                phase = VoidPhase.EDITING,
                error = null,
                isJustVoided = true,
                result = purchase,
                replacementNumber = null,
                notice = Notif(NotifKind.BERHASIL, "Nota dibatalkan", number),
            )
        }
        onVoided()
    }

    private fun reject(error: RepositoryResult.Error) {
        if (error.code == ApiErrorCodes.PURCHASE_ALREADY_VOIDED) return showAlreadyVoided(error)
        // Kunci ini tercatat untuk isi lain; percobaan berikutnya perlu kunci baru setelah status nota diperiksa.
        if (error.code == ApiErrorCodes.IDEMPOTENCY_KEY_REUSED) attempt = null
        val parsed = parseVoidError(error)
        unlock(parsed)
        if (error.code == ApiErrorCodes.IDEMPOTENCY_KEY_REUSED) _state.update { it.copy(reloadCount = it.reloadCount + 1) }
        if (parsed is VoidError.StockShort) loadBaseUnits(parsed.items.map(VoidShortage::productId))
    }

    private fun showAlreadyVoided(error: RepositoryResult.Error) {
        attempt = null
        savedState.remove<String>(KEY_REASON)
        val number = (error.details?.get("voidNumber") as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank)
        dismissReminder()
        _state.update {
            it.copy(
                isOpen = false,
                reason = "",
                phase = VoidPhase.EDITING,
                error = null,
                notice = Notif(NotifKind.INFO, "Nota sudah dibatalkan", number),
                reloadCount = it.reloadCount + 1,
            )
        }
        onVoided()
    }

    private fun unlock(error: VoidError) = _state.update { it.copy(phase = VoidPhase.EDITING, error = error) }

    private fun loadBaseUnits(productIds: List<String>) {
        viewModelScope.launch {
            productIds.distinct().take(MAX_LOOKUPS).forEach { id ->
                val product = (catalogRepository.getDetail(id) as? RepositoryResult.Success)?.data?.product ?: return@forEach
                _state.update { it.copy(baseUnits = it.baseUnits + (id to product.unitName)) }
            }
        }
    }

    /** Hanya pelengkap: gagal dimuat pun nota sudah dibatalkan. */
    private fun loadStockAfter(purchase: PurchaseDetail) {
        viewModelScope.launch {
            purchase.items.map { it.productId }.distinct().take(MAX_LOOKUPS).forEach { id ->
                val detail = (catalogRepository.getDetail(id) as? RepositoryResult.Success)?.data ?: return@forEach
                val stock = detail.stock?.takeIf { purchase.outletId == null || it.outletId == null || it.outletId == purchase.outletId }
                    ?: return@forEach
                val after = StockAfterVoid(stock.quantity, detail.product.unitName, stock.avgCost)
                _state.update { it.copy(stockAfter = it.stockAfter + (id to after)) }
            }
        }
    }

    private suspend fun keep(saved: VoidAttempt, status: PendingSubmissionStatus): Boolean {
        val now = clockMillis()
        val content = JSON.encodeToString(saved)
        return pendingStore.save(
            PendingSubmissionRecord(
                scope = pendingScope,
                idempotencyKey = saved.key,
                intentJson = content,
                payloadJson = content,
                status = status,
                createdAt = now,
                updatedAt = now,
            ),
        )
    }

    private suspend fun forgetPending() = pendingStore.clear(pendingScope)

    private companion object {
        const val KEY_REASON = "alasan"
        const val KEY_JUST_VOIDED = "baru_dibatalkan"

        /** Nota panjang tidak perlu puluhan permintaan hanya untuk keterangan. */
        const val MAX_LOOKUPS = 20
        val JSON = Json { ignoreUnknownKeys = true }
    }
}
