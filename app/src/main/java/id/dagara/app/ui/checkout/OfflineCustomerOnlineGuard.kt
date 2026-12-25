package id.dagara.app.ui.checkout

import id.dagara.app.data.local.checkout.LocalCheckoutLookupService
import id.dagara.app.data.model.Customer

/** Hasil pemeriksaan pelanggan sebelum checkout/preview ONLINE. */
internal sealed interface OnlineCustomerCheck {
    /** Pakai [customer] (id sudah id server bila pelanggan offline sudah tersinkron). */
    data class Ready(val customer: Customer?) : OnlineCustomerCheck

    /** Pelanggan dibuat offline dan belum tersinkron: server belum mengenal id-nya. */
    data class PendingSync(val message: String) : OnlineCustomerCheck
}

internal const val CUSTOMER_PENDING_SYNC_MESSAGE =
    "Pelanggan baru belum terkirim. Buka Sinkronisasi, ketuk Kirim sekarang, lalu coba lagi."

/**
 * Pelanggan yang dibuat offline memakai clientGeneratedId sebagai id sampai tersinkron. Checkout
 * online wajib memakai id server: tukar bila sudah ada, tahan bila belum.
 */
internal suspend fun checkOnlineCustomer(
    customer: Customer?,
    lookupService: LocalCheckoutLookupService?,
): OnlineCustomerCheck {
    if (customer == null || lookupService == null) return OnlineCustomerCheck.Ready(customer)
    if (lookupService.findCustomerByServerId(customer.id) != null) return OnlineCustomerCheck.Ready(customer)
    val local = lookupService.findCustomer(customer.id) ?: return OnlineCustomerCheck.Ready(customer)
    val serverId = local.serverId?.takeIf(String::isNotBlank)
        ?: return OnlineCustomerCheck.PendingSync(CUSTOMER_PENDING_SYNC_MESSAGE)
    return OnlineCustomerCheck.Ready(customer.copy(id = serverId))
}
