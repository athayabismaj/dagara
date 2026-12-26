package id.dagara.app.data.printer.label

import android.content.Context
import id.dagara.app.data.printer.PrinterConnection
import id.dagara.app.data.printer.PrinterErrorReason
import id.dagara.app.data.printer.PrinterOpenResult
import id.dagara.app.data.printer.PrinterRecovery
import id.dagara.app.data.printer.PrinterResult
import id.dagara.app.data.printer.ThermalPrinterManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Setelan printer yang memengaruhi label. */
data class LabelPrinterProfile(val paperSize: String, val cutsPaper: Boolean, val isSystemOnly: Boolean) {
    val paper: LabelPaper get() = LabelPaper.thermal(paperSize)
}

/** Printer thermal yang dipilih di Pengaturan. */
interface LabelPrinter {
    suspend fun profile(): LabelPrinterProfile
    suspend fun open(): PrinterOpenResult
    fun encoder(profile: LabelPrinterProfile, asImage: Boolean): LabelEncoder
}

class ThermalLabelPrinter(private val context: Context, private val manager: ThermalPrinterManager) : LabelPrinter {
    override suspend fun profile(): LabelPrinterProfile = manager.getPrinterPreferences().let { prefs ->
        LabelPrinterProfile(prefs.paperSize, prefs.autoCutPaper, isSystemOnly = prefs.printerConnectionType == "SYSTEM")
    }

    override suspend fun open(): PrinterOpenResult = manager.openConfiguredPrinter(context, isLabel = true)

    override fun encoder(profile: LabelPrinterProfile, asImage: Boolean): LabelEncoder =
        if (asImage) ImageLabelEncoder(LabelRenderer.create(context), profile.paperSize, profile.cutsPaper)
        else TextLabelEncoder(profile.paperSize, profile.cutsPaper)
}

enum class LabelJobStatus { RUNNING, STOPPED, FINISHED }

/** [queue].sent = label yang sudah diterima printer; printer tidak memberi tahu label yang benar-benar keluar. */
data class LabelJob(
    val owner: LabelOwner,
    val queue: LabelQueue,
    val status: LabelJobStatus,
    /** Sebab berhenti; kosong bila dihentikan pengguna atau dipulihkan setelah aplikasi tertutup. */
    val error: PrinterErrorReason? = null,
    val isStopping: Boolean = false,
)

/**
 * Mencetak antrean label satu per satu lewat satu sambungan. Hidup selama aplikasi, jadi tidak berhenti saat layar
 * diputar atau halaman ditinggalkan. Hanya satu label ada di memori, berapa pun panjang antreannya.
 */
class LabelPrintJob(
    private val printer: LabelPrinter,
    private val store: LabelQueueStore,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow<LabelJob?>(null)
    val state: StateFlow<LabelJob?> = _state.asStateFlow()

    /** Menampilkan lagi cetakan yang belum selesai milik [owner]. */
    fun restore(owner: LabelOwner) {
        _state.update { current ->
            if (current != null && (current.owner == owner || current.status == LabelJobStatus.RUNNING)) return@update current
            store.load(owner)?.let { LabelJob(owner, it, LabelJobStatus.STOPPED) }
        }
    }

    /** Mencetak [queue] mulai setelah `queue.sent`. `false` bila masih ada cetakan yang berjalan. */
    fun start(owner: LabelOwner, queue: LabelQueue): Boolean {
        val job = LabelJob(owner, queue, LabelJobStatus.RUNNING)
        while (true) {
            val current = _state.value
            if (current?.status == LabelJobStatus.RUNNING || queue.sent >= queue.total) return false
            if (_state.compareAndSet(current, job)) break
        }
        store.save(owner, queue)
        scope.launch { print(job) }
        return true
    }

    /** Berhenti setelah label yang sedang dikirim selesai, supaya tidak ada label yang terpotong. */
    fun stop() = _state.update { if (it?.status == LabelJobStatus.RUNNING) it.copy(isStopping = true) else it }

    /** Menutup cetakan yang sudah berhenti atau selesai. */
    fun discard() {
        val current = _state.value ?: return
        if (current.status == LabelJobStatus.RUNNING) return
        if (_state.compareAndSet(current, null)) store.clear(current.owner)
    }

    /** Pengguna keluar: cetakan berhenti dan antreannya dihapus. */
    fun onSignedOut() {
        _state.value = null
        store.clearAll()
    }

    /** Pindah usaha: cetakan usaha lama berhenti, antreannya tetap tersimpan untuk usaha itu. */
    fun onOwnerChanged(owner: LabelOwner?) {
        if (_state.value?.owner != owner) _state.value = null
    }

    private suspend fun print(job: LabelJob) {
        val error = try {
            when (val opened = printer.open()) {
                is PrinterOpenResult.Failed -> opened.error.reason
                is PrinterOpenResult.Opened -> try {
                    sendLabels(job, opened.connection)
                } finally {
                    withContext(NonCancellable) { opened.connection.close() }
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            PrinterErrorReason.OTHER
        }
        val ended = _state.updateAndGet { current ->
            if (!isRunning(current, job)) return@updateAndGet current
            val isFinished = current!!.queue.sent >= current.queue.total
            current.copy(
                status = if (isFinished) LabelJobStatus.FINISHED else LabelJobStatus.STOPPED,
                error = error.takeUnless { isFinished },
                isStopping = false,
            )
        }
        if (ended?.queue?.id == job.queue.id && ended.status == LabelJobStatus.FINISHED) store.clear(job.owner)
    }

    /** `null` bila semua terkirim atau dihentikan pengguna. */
    private suspend fun sendLabels(job: LabelJob, connection: PrinterConnection): PrinterErrorReason? {
        val encoder = printer.encoder(printer.profile(), job.queue.asImage)
        var number = 0
        for (item in job.queue.items) {
            val copies = number + 1..number + item.copies
            number += item.copies
            if (copies.last <= job.queue.sent) continue
            val bytes = encoder.encode(item.toContent(job.queue.storeName))
            for (label in copies) {
                if (label <= job.queue.sent) continue
                val current = _state.value
                if (!isRunning(current, job) || current!!.isStopping) return null
                val result = connection.write(bytes)
                if (result is PrinterResult.Error) {
                    PrinterRecovery.markInterrupted()
                    return result.reason
                }
                // Dicatat walau cetakannya baru saja ditutup, supaya label ini tidak tercetak dua kali saat dilanjutkan.
                store.saveProgress(job.owner, label)
                _state.update { if (isRunning(it, job)) it!!.copy(queue = it.queue.copy(sent = label)) else it }
            }
        }
        return null
    }

    /** Cetakan yang sudah ditutup karena keluar akun atau pindah usaha tidak boleh berjalan atau muncul lagi. */
    private fun isRunning(current: LabelJob?, job: LabelJob): Boolean =
        current != null && current.status == LabelJobStatus.RUNNING && current.queue.id == job.queue.id && current.owner == job.owner
}
