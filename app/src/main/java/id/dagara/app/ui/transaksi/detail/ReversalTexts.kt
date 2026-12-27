package id.dagara.app.ui.transaksi.detail

import id.dagara.app.data.transactions.ReturnedMoney
import id.dagara.app.data.transactions.ReversalType
import id.dagara.app.ui.common.toRupiahText
import id.dagara.app.ui.transaksi.formatPaymentMethodId

/** "Rp 60.000 tunai dan Rp 40.000 transfer". */
internal fun List<ReturnedMoney>.toSentence(): String {
    val parts = map { "${it.amount.toRupiahText()} ${it.methodInSentence}" }
    return if (parts.size < 2) parts.joinToString() else parts.dropLast(1).joinToString(", ") + " dan " + parts.last()
}

private val ReturnedMoney.methodInSentence: String
    get() = formatPaymentMethodId(method).let { if (it == "QRIS") it else it.lowercase() }

/** "Pembatalan sebelumnya ternyata berhasil. Kembalikan Rp 60.000 tunai ke pembeli." */
internal fun ReversalDone.message(): String {
    val noun = if (type == ReversalType.VOID) "Pembatalan" else "Refund"
    val verb = if (type == ReversalType.VOID) "dibatalkan" else "direfund"
    if (isByOther) return "Transaksi ini sudah $verb sebelumnya."
    val headline = if (wasUncertain) "$noun sebelumnya ternyata berhasil." else "Transaksi $verb."
    val money = if (returned.isEmpty()) "Tidak ada uang yang perlu dikembalikan." else "Kembalikan ${returned.toSentence()} ke pembeli."
    return "$headline $money"
}

internal val ReversalType.title: String get() = if (this == ReversalType.VOID) "Batalkan transaksi" else "Refund"
