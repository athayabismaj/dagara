package id.dagara.app.ui.checkout

import id.dagara.app.data.local.receipt.AllocatedReceiptNumber
import id.dagara.app.data.model.CheckoutSubmitCommand
import id.dagara.app.data.sync.runSuspendCatching

internal const val MAX_RECEIPT_CONFLICT_RETRIES = 2

/**
 * `RECEIPT_NUMBER_CONFLICT`: pulihkan counter nota (max lokal, server, dan nomor bentrok),
 * terbitkan nomor baru, lalu kirim ulang dengan idempotencyKey YANG SAMA. Server melepas kunci
 * idempotensi saat aksi gagal, jadi kunci lama sah dipakai dengan nomor nota baru.
 * Mengembalikan null bila pemulihan/alokasi gagal (pemanggil menampilkan pesan error).
 */
internal suspend fun reissueReceiptAfterConflict(
    command: CheckoutSubmitCommand,
    recover: suspend (conflictingReceiptNumber: String?) -> Unit,
    allocate: suspend () -> AllocatedReceiptNumber?,
): CheckoutSubmitCommand? {
    runSuspendCatching { recover(command.receiptNumber) }
    val allocation = runSuspendCatching { allocate() }.getOrNull() ?: return null
    if (allocation.receiptNumber == command.receiptNumber) return null
    return command.copy(
        receiptNumber = allocation.receiptNumber,
        receiptIssuedAt = allocation.issuedAtIso,
    )
}
