package id.dagara.app.ui.transaksi.detail

import id.dagara.app.data.model.RefundDisposition
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.transactions.ReturnedMoney
import id.dagara.app.data.transactions.ReversalType
import id.dagara.app.ui.cashier.transactions.transactionActionErrorMessage
import id.dagara.app.ui.common.toRupiahText
import id.dagara.app.ui.components.notifications.Notif
import id.dagara.app.ui.components.notifications.NotifKind
import id.dagara.app.ui.transaksi.formatPaymentMethodId
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** "Rp 60.000 tunai dan Rp 40.000 transfer". */
internal fun List<ReturnedMoney>.toSentence(): String {
    val parts = map { "${it.amount.toRupiahText()} ${it.methodInSentence}" }
    return if (parts.size < 2) parts.joinToString() else parts.dropLast(1).joinToString(", ") + " dan " + parts.last()
}

private val ReturnedMoney.methodInSentence: String
    get() = formatPaymentMethodId(method).let { if (it == "QRIS") it else it.lowercase() }

/** "Pembatalan sebelumnya ternyata berhasil. Kembalikan Rp 60.000 tunai ke pembeli." */
/** Pop up sesudah pembatalan; kalimat lengkapnya (uang yang dikembalikan) menetap di halaman. */
internal fun ReversalDone.notif(): Notif {
    val verb = if (type == ReversalType.VOID) "dibatalkan" else "direfund"
    return if (isByOther) Notif(NotifKind.INFO, "Transaksi sudah $verb") else Notif(NotifKind.BERHASIL, "Transaksi $verb")
}

internal fun ReversalDone.message(): String {
    val noun = if (type == ReversalType.VOID) "Pembatalan" else "Refund"
    val verb = if (type == ReversalType.VOID) "dibatalkan" else "direfund"
    if (isByOther) return "Transaksi ini sudah $verb sebelumnya."
    val headline = if (wasUncertain) "$noun sebelumnya ternyata berhasil." else "Transaksi $verb."
    val money = if (returned.isEmpty()) "Tidak ada uang yang perlu dikembalikan." else "Kembalikan ${returned.toSentence()} ke pembeli."
    return "$headline $money"
}

internal const val CHECK_NOTE_TITLE = "Periksa nota ini dulu"
internal const val CHECK_NOTE_MESSAGE = "Kiriman ini tidak bisa dipastikan. Lihat status notanya dulu sebelum mencoba lagi."

internal val ReversalType.title: String get() = if (this == ReversalType.VOID) "Batalkan transaksi" else "Refund"

/** Isi "Barangnya" pada refund. */
internal val RefundDisposition.goodsLabel: String
    get() = when (this) {
        RefundDisposition.RETURN_TO_STOCK -> "Kembali ke stok"
        RefundDisposition.DAMAGED -> "Rusak"
        RefundDisposition.NOT_RETURNED -> "Tidak kembali"
    }

/** Penolakan dibaca dari kode dan rinciannya, bukan dari teks pesannya. */
internal fun RepositoryResult.Error.reversalMessage(): String {
    if (code == "TRANSACTION_HAS_RECEIVABLE_PAYMENTS") {
        val paid = ((details as? JsonObject)?.get("paidAmount") as? JsonPrimitive)?.content?.toBigDecimalOrNull()?.takeIf { it.signum() > 0 }
        if (paid != null) return "Nota ini sudah dicicil ${paid.toRupiahText()}. Batalkan cicilannya lebih dulu di Piutang, bagian Pembayaran. Hanya pemilik yang bisa membatalkannya."
    }
    return transactionActionErrorMessage(code, message)
}
