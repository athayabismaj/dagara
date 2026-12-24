package id.dagara.app.ui.produk.label

import id.dagara.app.data.printer.PrinterErrorReason
import id.dagara.app.data.printer.label.LabelItem
import id.dagara.app.data.printer.label.LabelJob
import id.dagara.app.data.printer.label.LabelJobStatus
import id.dagara.app.data.printer.label.LabelOwner
import id.dagara.app.data.printer.label.LabelPaper
import id.dagara.app.data.printer.label.LabelPdfPrinter
import id.dagara.app.data.printer.label.LabelPrintJob
import id.dagara.app.data.printer.label.LabelPrinter
import id.dagara.app.data.printer.label.LabelQueue
import id.dagara.app.data.printer.label.LabelQueueStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

internal enum class LabelTarget { THERMAL, PDF }

/** Label yang diminta beserta umur datanya ([loadedAtMillis]). */
internal data class LabelRequest(
    val orders: List<Pair<LabelProduct, Int>>,
    val store: LabelStore,
    val loadedAtMillis: Long,
    val withPrice: Boolean,
)

/** Pertanyaan yang harus dijawab sebelum ada label yang dicetak. */
internal sealed interface LabelQuestion {
    /** Barcode tidak muat di kertasnya. [canSkip] = masih ada produk lain yang bisa dicetak. */
    data class Barcode(val issues: List<BarcodeIssue>, val canSkip: Boolean, val offersPdf: Boolean) : LabelQuestion

    /** [isResume] = melanjutkan cetakan; [labels] = jumlah label yang akan dicetak. */
    data class Changed(val changes: LabelChanges, val isResume: Boolean, val labels: Int) : LabelQuestion
    data class Discard(val labels: Int) : LabelQuestion
}

internal enum class LabelAnswer { CANCEL, CONFIRM, SKIP, WITHOUT_BARCODE, PDF }

internal data class LabelPrintState(
    val paper: LabelPaper = LabelPaper.THERMAL_58,
    val asImage: Boolean = true,
    val job: LabelJob? = null,
    /** Label pertama yang dicetak bila dilanjutkan. */
    val resumeFrom: Int = 1,
    val isPreparing: Boolean = false,
    val question: LabelQuestion? = null,
    val message: String? = null,
    /** Siap dibuka di dialog cetak Android. */
    val pdf: List<LabelItem>? = null,
) {
    val isRunning: Boolean get() = job?.status == LabelJobStatus.RUNNING
}

/**
 * Langkah mencetak yang sama untuk Cetak label dan Label massal: memastikan data terbaru, memeriksa barcode,
 * lalu mencetak atau membuka PDF. Tidak ada label yang keluar sebelum semua pertanyaan dijawab.
 */
internal class LabelPrintFlow(
    private val scope: CoroutineScope,
    private val source: LabelProductSource,
    private val job: LabelPrintJob,
    private val printer: LabelPrinter,
    private val store: LabelQueueStore,
    private val owner: LabelOwner?,
    private val nowMillis: () -> Long = System::currentTimeMillis,
) {
    private val _state = MutableStateFlow(LabelPrintState(asImage = store.printsAsImage))
    val state: StateFlow<LabelPrintState> = _state.asStateFlow()
    private var answer: CompletableDeferred<LabelAnswer>? = null

    init {
        owner?.let(job::restore)
        scope.launch {
            job.state.collect { current ->
                val mine = current?.takeIf { it.owner == owner }
                _state.update { it.copy(job = mine, resumeFrom = mine?.queue?.let { queue -> queue.sent + 1 } ?: 1) }
            }
        }
        refreshPrinter()
    }

    /** Ukuran kertas bisa baru saja diganti di Pengaturan. */
    fun refreshPrinter() {
        scope.launch {
            val profile = printer.profile()
            _state.update { it.copy(paper = profile.paper) }
        }
    }

    fun setAsImage(asImage: Boolean) {
        store.printsAsImage = asImage
        _state.update { it.copy(asImage = asImage) }
    }

    fun answer(answer: LabelAnswer) {
        this.answer?.complete(answer)
    }

    fun consumeMessage() = _state.update { it.copy(message = null) }

    fun onPdfOpened(isOpened: Boolean) =
        _state.update { it.copy(pdf = null, message = if (isOpened) it.message else "Cetak PDF tidak tersedia di perangkat ini.") }

    /** [onFresh] dipanggil bila datanya baru dimuat ulang, supaya layar menampilkan yang sama dengan label. */
    fun print(target: LabelTarget, request: LabelRequest, onFresh: (LabelFresh) -> Unit) = prepare {
        val requested = LabelQueue(
            id = UUID.randomUUID().toString(),
            createdAtMillis = nowMillis(),
            storeName = request.store.name,
            asImage = _state.value.asImage,
            items = request.orders.map { (product, copies) -> product.toQueueItem(request.store, request.withPrice, copies) },
        )
        val queue = if (nowMillis() - request.loadedAtMillis <= FRESH_MILLIS) requested
        else reload(requested, from = 1, isResume = false, onFresh) ?: return@prepare
        if (request.withPrice && queue.items.any { it.amount == null }) return@prepare tell("Harga terbaru belum bisa dimuat. Coba lagi.")
        if (queue.total == 0) return@prepare tell("Tidak ada label yang bisa dicetak.")
        send(queue, target)
    }

    /** Melanjutkan cetakan yang berhenti mulai label ke-[from]; sisanya selalu memakai data terbaru. */
    fun resume(from: Int = _state.value.resumeFrom) = prepare {
        val stopped = _state.value.job?.takeIf { it.status != LabelJobStatus.RUNNING }?.queue ?: return@prepare
        val queue = reload(stopped, from, isResume = true, onFresh = {}) ?: return@prepare
        if (stopped.isPriced && queue.items.any { it.amount == null }) return@prepare tell("Harga terbaru belum bisa dimuat. Coba lagi.")
        if (queue.sent >= queue.total) {
            job.discard()
            return@prepare tell("Tidak ada sisa label yang perlu dicetak.")
        }
        send(queue.copy(asImage = _state.value.asImage), LabelTarget.THERMAL)
    }

    fun restart() = resume(from = 1)

    /** Mengganti cara cetak tanpa kehilangan antrean, lalu mengulang dari label pertama. */
    fun restartAsText() {
        setAsImage(false)
        restart()
    }

    fun moveResumeFrom(number: Int) = _state.update { current ->
        val queue = current.job?.queue ?: return@update current
        current.copy(resumeFrom = number.coerceIn(1, queue.total))
    }

    fun stop() {
        if (_state.value.isRunning) job.stop()
    }

    /** Menutup cetakan yang berhenti atau selesai; sisa yang belum tercetak ditanyakan dulu. */
    fun close() = prepare {
        val current = _state.value.job?.takeIf { it.status != LabelJobStatus.RUNNING } ?: return@prepare
        val rest = current.queue.total - current.queue.sent
        val isUnstarted = current.queue.sent == 0 && current.error != null
        if (rest > 0 && !isUnstarted && ask(LabelQuestion.Discard(rest)) != LabelAnswer.CONFIRM) return@prepare
        job.discard()
    }

    /** Satu persiapan pada satu waktu, jadi ketuk dua kali tidak mencetak dua kali. */
    private fun prepare(block: suspend () -> Unit) {
        val before = _state.value
        if (before.isPreparing || !_state.compareAndSet(before, before.copy(isPreparing = true, message = null))) return
        scope.launch {
            try {
                block()
            } finally {
                answer = null
                _state.update { it.copy(isPreparing = false, question = null) }
            }
        }
    }

    private suspend fun ask(question: LabelQuestion): LabelAnswer {
        val waiting = CompletableDeferred<LabelAnswer>()
        answer = waiting
        _state.update { it.copy(question = question) }
        return waiting.await().also { _state.update { state -> state.copy(question = null) } }
    }

    private fun tell(message: String) = _state.update { it.copy(message = message) }

    /** `null` bila dibatalkan atau data terbarunya tidak bisa dimuat. */
    private suspend fun reload(queue: LabelQueue, from: Int, isResume: Boolean, onFresh: (LabelFresh) -> Unit): LabelQueue? {
        val fresh = when (val result = source.fresh(queue.items.map { it.productId }.toSet())) {
            is LabelLoad.Success -> result.data
            is LabelLoad.Failure -> {
                // Label tanpa harga tidak bisa salah harga, jadi boleh memakai data tersimpan.
                if (result.isOffline && !queue.isPriced) return queue.copy(sent = (from - 1).coerceAtLeast(0))
                tell(if (result.isOffline) "Label harga butuh internet supaya harganya terbaru. Belum ada label yang dicetak." else result.message)
                return null
            }
        }
        onFresh(fresh)
        val (updated, changes) = queue.refreshed(fresh, from)
        if (changes.isEmpty) return updated
        val question = LabelQuestion.Changed(changes, isResume, labels = updated.total - updated.sent)
        return updated.takeIf { ask(question) == LabelAnswer.CONFIRM }
    }

    private suspend fun send(queue: LabelQueue, target: LabelTarget) {
        if (target == LabelTarget.PDF) return openPdf(queue)
        val profile = printer.profile()
        if (profile.isSystemOnly) return tell(printerMessage(PrinterErrorReason.SYSTEM_ONLY))
        val issues = queue.barcodeIssues(profile.paper, queue.asImage)
        if (issues.isEmpty()) return start(queue)
        val fitsPdf = queue.sent == 0 && issues.all { barcodeProblem(it.sku, LabelPaper.A4_CELL, asImage = true) == null }
        when (askBarcode(queue, issues, fitsPdf)) {
            LabelAnswer.SKIP -> start(queue.without(issues))
            LabelAnswer.WITHOUT_BARCODE -> start(queue.withoutBarcode(issues))
            LabelAnswer.PDF -> openPdf(queue)
            else -> Unit
        }
    }

    private suspend fun openPdf(queue: LabelQueue) {
        val issues = queue.barcodeIssues(LabelPaper.A4_CELL, asImage = true)
        val printable = if (issues.isEmpty()) queue else when (askBarcode(queue, issues, offersPdf = false)) {
            LabelAnswer.SKIP -> queue.without(issues)
            LabelAnswer.WITHOUT_BARCODE -> queue.withoutBarcode(issues)
            else -> return
        }
        if (printable.total > LabelPdfPrinter.MAX_LABELS) {
            return tell("PDF paling banyak ${formatLabelCount(LabelPdfPrinter.MAX_LABELS)}. Kurangi jumlahnya atau cetak bertahap.")
        }
        _state.update { it.copy(pdf = printable.toSheetItems()) }
    }

    private suspend fun askBarcode(queue: LabelQueue, issues: List<BarcodeIssue>, offersPdf: Boolean): LabelAnswer {
        val distinct = issues.distinctBy(BarcodeIssue::productId)
        return ask(LabelQuestion.Barcode(distinct, canSkip = queue.without(issues).let { it.total > it.sent }, offersPdf))
    }

    private fun start(queue: LabelQueue) {
        when {
            owner == null -> tell("Sesi kamu perlu diperbarui. Keluar, lalu masuk lagi.")
            !job.start(owner, queue) -> tell("Masih ada label yang sedang dicetak. Tunggu sampai selesai.")
        }
    }

    private companion object {
        const val FRESH_MILLIS = 5L * 60 * 1000
    }
}

private fun LabelQueue.without(issues: List<BarcodeIssue>): LabelQueue {
    val ids = issues.mapTo(mutableSetOf(), BarcodeIssue::productId)
    return mapUnsent { item -> item.takeUnless { it.productId in ids } }
}

private fun LabelQueue.withoutBarcode(issues: List<BarcodeIssue>): LabelQueue {
    val ids = issues.mapTo(mutableSetOf(), BarcodeIssue::productId)
    return mapUnsent { item -> if (item.productId in ids) item.copy(withBarcode = false) else item }
}
