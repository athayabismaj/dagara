package id.dagara.app.ui.keuangan.shared

import androidx.compose.runtime.Immutable
import id.dagara.app.ui.components.notifications.Notif
import id.dagara.app.ui.components.notifications.NotifKind
import id.dagara.app.ui.keuangan.formatRupiahFull

/** Keterangan "Rp n · nama" untuk pop up pembayaran. */
internal fun paymentDetailLine(amount: Long?, partyName: String?): String =
    listOfNotNull(amount?.let(::formatRupiahFull), partyName?.takeIf(String::isNotBlank)).joinToString(" · ")

/** [detail] dibawa dari halaman bayar ke halaman yang ditinggali sesudahnya. */
internal fun paymentRecordedNotif(detail: String): Notif =
    Notif(NotifKind.BERHASIL, "Pembayaran dicatat", detail.ifBlank { null })

/** Hasil satu pembatalan pembayaran. */
@Immutable
internal data class CancelledPayment(
    val notif: Notif,
    /** Akibatnya pada kas. Kalimatnya terlalu panjang untuk pop up, jadi menetap di halaman. */
    val cashNote: String? = null,
)

internal fun cancelledPayment(amount: Long, partyName: String, cashNote: String? = null): CancelledPayment =
    CancelledPayment(Notif(NotifKind.BERHASIL, "Pembayaran dibatalkan", paymentDetailLine(amount, partyName)), cashNote)

internal val ALREADY_CANCELLED = CancelledPayment(Notif(NotifKind.INFO, "Pembayaran sudah dibatalkan"))

internal fun openingBatchNotif(paymentNumber: String): Notif =
    Notif(NotifKind.INFO, "Pembayaran gabungan", "Membuka ${paymentNumber.ifBlank { "pembayaran induknya" }}")

internal val CANNOT_OPEN_OFFLINE = Notif(NotifKind.TERTAHAN, "Belum bisa dibuka", "Butuh internet")
internal val CANNOT_OPEN_NOW = Notif(NotifKind.TERTAHAN, "Belum bisa dibuka", "Coba lagi sebentar lagi")

internal const val STALE_DATA_MESSAGE = "Sebagian data belum bisa diperbarui. Coba muat ulang."
