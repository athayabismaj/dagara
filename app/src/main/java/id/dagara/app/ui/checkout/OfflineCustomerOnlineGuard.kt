package id.dagara.app.ui.checkout

import id.dagara.app.data.local.checkout.LocalCheckoutLookupService
import id.dagara.app.data.model.Customer
import id.dagara.app.data.remote.UserFacingErrorMapper
import id.dagara.app.data.sync.v1.NewCustomerResult

/** Hasil pemeriksaan pelanggan sebelum checkout/preview ONLINE. */
internal sealed interface OnlineCustomerCheck {
    /** Pakai [customer] (id sudah id server bila pelanggan offline sudah tersinkron). */
    data class Ready(val customer: Customer?) : OnlineCustomerCheck

    /** Pelanggan dibuat offline dan belum tersinkron: server belum mengenal id-nya. */
    data class PendingSync(val message: String) : OnlineCustomerCheck

    /** Pelanggannya belum terkirim karena server tidak terjangkau. */
    data object Unreachable : OnlineCustomerCheck
}

internal const val CUSTOMER_PENDING_SYNC_MESSAGE =
    "Pelanggan baru belum terkirim. Buka Sinkronisasi, ketuk Kirim sekarang, lalu coba lagi."

/**
 * Pelanggan yang dibuat offline memakai clientGeneratedId sebagai id sampai tersinkron. Checkout
 * online wajib memakai id server: tukar bila sudah ada, kirim lewat [send] bila belum.
 */
internal suspend fun checkOnlineCustomer(
    customer: Customer?,
    lookupService: LocalCheckoutLookupService?,
    send: (suspend (customerLocalId: Long) -> NewCustomerResult)? = null,
): OnlineCustomerCheck {
    if (customer == null || lookupService == null) return OnlineCustomerCheck.Ready(customer)
    if (lookupService.findCustomerByServerId(customer.id) != null) return OnlineCustomerCheck.Ready(customer)
    val local = lookupService.findCustomer(customer.id) ?: return OnlineCustomerCheck.Ready(customer)
    var serverId = local.serverId
    if (serverId.isNullOrBlank() && send != null) {
        when (val result = send(local.localId)) {
            NewCustomerResult.Sent -> serverId = lookupService.findCustomer(customer.id)?.serverId
            NewCustomerResult.Unreachable -> return OnlineCustomerCheck.Unreachable
            else -> return OnlineCustomerCheck.PendingSync(result.problemText())
        }
    }
    if (serverId.isNullOrBlank()) return OnlineCustomerCheck.PendingSync(CUSTOMER_PENDING_SYNC_MESSAGE)
    return OnlineCustomerCheck.Ready(customer.copy(id = serverId, isUnsent = false))
}

/** Sebab pelanggan baru belum bisa dipakai, dari kode server. */
internal fun NewCustomerResult.problemText(): String = when (this) {
    NewCustomerResult.Sent, NewCustomerResult.Unreachable -> CUSTOMER_PENDING_SYNC_MESSAGE
    NewCustomerResult.Busy -> "Pelanggan baru masih dikirim. Tunggu sebentar lalu coba lagi."
    NewCustomerResult.OwnedByOther ->
        "Pelanggan ini dibuat kasir lain di HP ini dan belum terkirim. Pilih pelanggan lain, atau minta kasir itu masuk dan mengirimnya."
    NewCustomerResult.SignInRequired -> "Pelanggan baru belum terkirim. Masuk lagi supaya bisa dikirim."
    is NewCustomerResult.Refused -> {
        val reason = UserFacingErrorMapper.message(httpStatus, code, message, retryAfterSeconds)
        if (isFinal) "Pelanggan baru ditolak server. $reason Pilih pelanggan lain." else "Pelanggan baru belum terkirim. $reason"
    }
}
