package id.dagara.app.ui.components.notifications

import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Notif yang sedang tampil. [revision] naik bila pesan yang sama datang lagi, supaya waktunya mulai ulang. */
data class ShownNotif(val id: Long, val notif: Notif, val revision: Int = 0)

/**
 * Antrean notif seluruh aplikasi: satu yang tampil, sisanya menunggu giliran tanpa ada yang dibuang. Hidup di luar layar, jadi
 * tetap tampil setelah pindah halaman. Dipanggil hanya dari utas utama.
 */
@Stable
class NotifCenter(private val scope: CoroutineScope) {
    private val _current = MutableStateFlow<ShownNotif?>(null)
    val current: StateFlow<ShownNotif?> = _current.asStateFlow()

    private val waiting = ArrayDeque<Notif>()
    private var timer: Job? = null
    private var nextId = 0L
    private var isBlocked = false

    fun show(notif: Notif) {
        if (isBlocked) return
        val shown = _current.value
        val last = waiting.lastOrNull() ?: shown?.notif
        when {
            shown == null -> present(notif)
            last != null && !last.isSameMessage(notif) -> waiting.addLast(notif)
            waiting.isNotEmpty() -> waiting[waiting.lastIndex] = notif
            else -> {
                val replaced = shown.copy(notif = notif, revision = shown.revision + 1)
                _current.value = replaced
                startTimer(replaced)
            }
        }
    }

    /** Menutup notif [id]; yang sudah diganti notif lain tidak ikut tertutup. */
    fun dismiss(id: Long) {
        if (_current.value?.id != id) return
        advance()
    }

    /** Menarik notif yang sudah tidak berlaku, mis. tombolnya milik halaman yang sudah ditutup. */
    fun retract(notif: Notif) {
        waiting.removeAll { it === notif }
        if (_current.value?.notif === notif) advance()
    }

    /**
     * Selama diblokir (halaman PIN atau layar terkunci) tidak ada notif sama sekali. Yang sedang tampil dan yang menunggu
     * dibuang, karena isinya bisa memuat nama pelanggan dan jumlah uang, dan tidak muncul lagi setelah PIN dimasukkan.
     */
    fun setBlocked(blocked: Boolean) {
        isBlocked = blocked
        if (!blocked) return
        waiting.clear()
        timer?.cancel()
        _current.value = null
    }

    private fun advance() {
        timer?.cancel()
        val next = waiting.removeFirstOrNull()
        if (next == null) _current.value = null else present(next)
    }

    private fun present(notif: Notif) {
        nextId += 1
        val shown = ShownNotif(nextId, notif)
        _current.value = shown
        startTimer(shown)
    }

    private fun startTimer(shown: ShownNotif) {
        timer?.cancel()
        timer = scope.launch {
            delay(shown.notif.durationMillis)
            dismiss(shown.id)
        }
    }
}

/** `null` di pratinjau dan test yang tidak memasang notif. */
val LocalNotifCenter = staticCompositionLocalOf<NotifCenter?> { null }
