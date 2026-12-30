package id.dagara.app.ui.components.notifications

import androidx.compose.runtime.Immutable

/** Tiga jenis pop up notif. Jenisnya selalu ditulis pemanggil, tidak pernah ditebak dari teksnya. */
enum class NotifKind(val durationMillis: Long) {
    /** Transaksi, uang, atau stok yang baru dicatat; sandi atau PIN yang diganti. */
    BERHASIL(3_000L),
    /** Tindakan yang tertahan, mis. stok kurang atau shift belum dibuka. */
    TERTAHAN(5_000L),
    INFO(3_000L),
}

/** Tombol di dalam notif, mis. "Batalkan". Notif yang punya tombol tampil 5 detik. */
class NotifAction(val label: String, val run: () -> Unit)

/** Satu pop up notif: judul pendek dan satu keterangan, masing-masing satu baris. */
@Immutable
data class Notif(
    val kind: NotifKind,
    val title: String,
    val detail: String? = null,
    val action: NotifAction? = null,
) {
    val durationMillis: Long get() = if (action != null) ACTION_DURATION_MILLIS else kind.durationMillis

    /** Pesan yang sama persis menggantikan yang terakhir, tidak mengantre. */
    fun isSameMessage(other: Notif): Boolean = kind == other.kind && title == other.title && detail == other.detail

    private companion object {
        const val ACTION_DURATION_MILLIS = 5_000L
    }
}
