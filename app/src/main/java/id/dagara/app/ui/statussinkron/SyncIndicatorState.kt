package id.dagara.app.ui.statussinkron

import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.repository.SyncMonitoringSnapshot
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.max
import kotlin.math.roundToInt

/** Keadaan tombol bundar sinkron. */
enum class SyncButtonMode { HIDDEN, SYNCING, DONE, FAILED }

/**
 * Ringkasan antrean milik user aktif yang dibutuhkan tombol, diambil dari sumber yang sudah ada
 * (status koneksi, [SyncMonitoringSnapshot], sinyal pengiriman berjalan). Tidak ada data baru.
 */
data class SyncQueueSignal(
    val isOffline: Boolean = false,
    val isRunning: Boolean = false,
    /** PENDING (atau SYNCING sisa) yang belum pernah dicoba kirim: akan langsung dikirim. */
    val freshPending: Int = 0,
    /** PENDING yang menunggu jadwal coba ulang otomatis setelah gagal sementara. */
    val retryingPending: Int = 0,
    /** FAILED: tidak dicoba ulang otomatis, ikut terkirim lewat "Coba lagi". */
    val failed: Int = 0,
    /** CONFLICT: tidak dikirim ulang oleh "Coba lagi", diselesaikan di halaman Pengiriman data. */
    val conflict: Int = 0,
) {
    /** Perubahan yang belum terkirim. IN_REVIEW tidak dihitung: sudah diterima server, menunggu tinjauan. */
    val unsent: Int get() = freshPending + retryingPending + failed + conflict
}

fun SyncMonitoringSnapshot.toSyncQueueSignal(isOffline: Boolean, isRunning: Boolean): SyncQueueSignal {
    var fresh = 0
    var retrying = 0
    var failed = 0
    var conflict = 0
    queueItems.forEach { item ->
        when (item.syncStatus) {
            SyncStatus.PENDING, SyncStatus.SYNCING -> if (item.retryCount > 0) retrying++ else fresh++
            SyncStatus.FAILED -> failed++
            SyncStatus.CONFLICT -> conflict++
            SyncStatus.SYNCED, SyncStatus.IN_REVIEW, SyncStatus.DISMISSED -> Unit
        }
    }
    return SyncQueueSignal(
        isOffline = isOffline,
        isRunning = isRunning,
        freshPending = fresh,
        retryingPending = retrying,
        failed = failed,
        conflict = conflict,
    )
}

data class SyncIndicatorState(
    val mode: SyncButtonMode = SyncButtonMode.HIDDEN,
    /** Total perubahan dalam satu episode kirim (terbesar yang pernah terlihat). */
    val total: Int = 0,
    val unsent: Int = 0,
    /** 0..1, tidak pernah turun selama satu episode. */
    val progress: Float = 0f,
    /** Ada perubahan yang dicoba lagi otomatis (PENDING menunggu jadwal). */
    val autoRetrying: Boolean = false,
    /** Ada perubahan yang ikut terkirim lewat "Coba lagi" (PENDING atau FAILED). */
    val canRetry: Boolean = false,
    /** Jumlah CONFLICT: "Coba lagi" tidak menyelesaikannya, tampilkan tautan ke Pengiriman data. */
    val conflict: Int = 0,
) {
    val sent: Int get() = (total - unsent).coerceAtLeast(0)
    val percent: Int get() = (progress * 100f).roundToInt().coerceIn(0, 100)
}

/**
 * Menghitung keadaan tombol dari [SyncQueueSignal] tanpa mengubah logika kirim:
 * - Menyinkronkan: ada yang sedang dikirim, atau ada perubahan baru yang belum pernah dicoba.
 * - Gagal sinkron: masih ada yang belum terkirim, tidak ada yang sedang dikirim.
 * - Selesai: dari Menyinkronkan, semua terkirim (lalu disembunyikan lewat [acknowledgeDone]).
 * - Offline: disembunyikan tanpa mengatur ulang episode, persen dilanjutkan saat online lagi.
 *
 * Persen per episode: total = jumlah belum terkirim terbesar selama episode, terkirim = total − sisa,
 * dan nilai yang ditampilkan tidak pernah turun walau ada perubahan baru masuk.
 */
class SyncIndicatorReducer {
    private var episodeTotal = 0
    private var lastProgress = 0f
    private var mode = SyncButtonMode.HIDDEN

    fun reduce(signal: SyncQueueSignal): SyncIndicatorState {
        val unsent = signal.unsent
        if (signal.isOffline) {
            if (mode == SyncButtonMode.DONE || unsent == 0) resetEpisode()
            mode = SyncButtonMode.HIDDEN
            return state(signal, SyncButtonMode.HIDDEN)
        }
        if (unsent == 0) {
            mode = if (mode == SyncButtonMode.SYNCING) {
                lastProgress = 1f
                SyncButtonMode.DONE
            } else if (mode == SyncButtonMode.DONE) {
                SyncButtonMode.DONE
            } else {
                resetEpisode()
                SyncButtonMode.HIDDEN
            }
            return state(signal, mode)
        }
        if (mode == SyncButtonMode.DONE || episodeTotal == 0) resetEpisode()
        episodeTotal = max(episodeTotal, unsent)
        val computed = (episodeTotal - unsent).toFloat() / episodeTotal
        lastProgress = max(lastProgress, computed)
        mode = if (signal.isRunning || signal.freshPending > 0) SyncButtonMode.SYNCING else SyncButtonMode.FAILED
        return state(signal, mode)
    }

    /** Dipanggil setelah centang Selesai tampil 0,9 detik. */
    fun acknowledgeDone(signal: SyncQueueSignal): SyncIndicatorState {
        if (mode == SyncButtonMode.DONE) {
            mode = SyncButtonMode.HIDDEN
            resetEpisode()
        }
        return state(signal, mode)
    }

    private fun resetEpisode() {
        episodeTotal = 0
        lastProgress = 0f
    }

    private fun state(signal: SyncQueueSignal, mode: SyncButtonMode) = SyncIndicatorState(
        mode = mode,
        total = if (mode == SyncButtonMode.DONE) max(episodeTotal, 1) else episodeTotal,
        unsent = signal.unsent,
        progress = lastProgress,
        autoRetrying = signal.retryingPending > 0,
        canRetry = signal.freshPending + signal.retryingPending + signal.failed > 0,
        conflict = signal.conflict,
    )
}

internal const val DONE_HOLD_MILLIS = 900L

/** Aliran keadaan tombol; Selesai berganti tersembunyi setelah [doneHoldMillis]. */
fun syncIndicatorStates(
    signals: Flow<SyncQueueSignal>,
    doneHoldMillis: Long = DONE_HOLD_MILLIS,
): Flow<SyncIndicatorState> = channelFlow {
    val reducer = SyncIndicatorReducer()
    signals.distinctUntilChanged().collectLatest { signal ->
        val state = reducer.reduce(signal)
        send(state)
        if (state.mode == SyncButtonMode.DONE) {
            delay(doneHoldMillis)
            send(reducer.acknowledgeDone(signal))
        }
    }
}.distinctUntilChanged()

/** Teks yang dibacakan pembaca layar saat keadaan berubah (persen tidak dibacakan setiap naik). */
internal fun syncAnnouncement(previous: SyncButtonMode?, state: SyncIndicatorState): String? {
    if (previous == state.mode) return null
    return when (state.mode) {
        SyncButtonMode.SYNCING -> "Menyinkronkan ${state.unsent} perubahan"
        SyncButtonMode.DONE -> "Semua perubahan terkirim"
        SyncButtonMode.FAILED -> "Belum terkirim. ${state.unsent} perubahan akan dikirim lagi."
        SyncButtonMode.HIDDEN -> null
    }
}

/** Nama tombol bundar untuk pembaca layar. */
internal fun syncButtonLabel(state: SyncIndicatorState): String = when (state.mode) {
    SyncButtonMode.SYNCING -> "Menyinkronkan, ${state.percent} persen"
    SyncButtonMode.FAILED -> "Belum terkirim, ${state.unsent} perubahan akan dikirim lagi"
    SyncButtonMode.DONE -> "Semua perubahan terkirim"
    SyncButtonMode.HIDDEN -> ""
}
