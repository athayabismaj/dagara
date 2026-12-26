package id.dagara.app.data.model

import id.dagara.app.data.local.cashexpense.CashMovementType
import kotlinx.serialization.Serializable

/** Satu catatan kas masuk atau kas keluar yang tersimpan di server. Waktunya milidetik, jadi zona waktunya ditentukan saat ditampilkan. */
@Serializable
data class CashEntry(
    val id: String,
    val type: CashMovementType,
    val amount: Long,
    val category: String,
    /** Kosong bila kasir tidak menulis catatan. */
    val note: String = "",
    val number: String? = null,
    val occurredAt: Long,
    val cancellation: Cancellation? = null,
) {
    @Serializable
    data class Cancellation(val reason: String, val at: Long)
}

val CashMovementType.label: String get() = if (this == CashMovementType.CASH_IN) "Kas masuk" else "Kas keluar"
