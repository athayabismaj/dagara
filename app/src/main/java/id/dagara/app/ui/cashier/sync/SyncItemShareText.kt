package id.dagara.app.ui.cashier.sync

import id.dagara.app.data.repository.CashierSyncItemKind
import id.dagara.app.data.repository.CashierSyncItemStatus
import id.dagara.app.data.repository.CashierSyncItemUi
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val SHARE_TIME: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.forLanguageTag("id-ID"))

/**
 * Ringkasan yang boleh keluar dari aplikasi: jenis, waktu, nominal, nomor, dan kode masalah.
 * [CashierSyncItemUi.summary] sengaja tidak dipakai karena bisa memuat nama pelanggan atau keterangan.
 */
internal fun syncItemShareText(item: CashierSyncItemUi, zoneId: ZoneId = ZoneId.systemDefault()): String =
    listOfNotNull(
        "Data belum terkirim: ${item.kind.shareLabel()}",
        "Waktu: ${Instant.ofEpochMilli(item.createdAtMillis).atZone(zoneId).format(SHARE_TIME)}",
        item.amountText?.let { "Nominal: $it" },
        item.documentNumber?.takeIf { item.kind != CashierSyncItemKind.CUSTOMER && it.isNotBlank() }?.let { "Nomor: $it" },
        "Status: ${item.status.shareLabel()}",
        item.errorCode?.takeIf(String::isNotBlank)?.let { "Kode masalah: $it" },
    ).joinToString("\n")

private fun CashierSyncItemKind.shareLabel(): String = when (this) {
    CashierSyncItemKind.TRANSACTION, CashierSyncItemKind.ONLINE_CHECKOUT -> "Penjualan"
    CashierSyncItemKind.OPEN_CASH_SESSION -> "Buka shift"
    CashierSyncItemKind.CLOSE_CASH_SESSION -> "Tutup shift"
    CashierSyncItemKind.CASH_EXPENSE -> "Pengeluaran kas"
    CashierSyncItemKind.CASH_IN -> "Kas masuk"
    CashierSyncItemKind.CUSTOMER -> "Pelanggan baru"
    CashierSyncItemKind.PAY_DEBT, CashierSyncItemKind.RECEIVABLE_PAYMENT -> "Pembayaran piutang"
    CashierSyncItemKind.VOID_TRANSACTION -> "Pembatalan transaksi"
    CashierSyncItemKind.REFUND_TRANSACTION -> "Pengembalian transaksi"
    CashierSyncItemKind.PURCHASE -> "Barang masuk"
    CashierSyncItemKind.STOCK_ADJUSTMENT -> "Sesuaikan stok"
    CashierSyncItemKind.SUPPLIER_PAYMENT -> "Pembayaran hutang supplier"
    CashierSyncItemKind.OTHER_SUBMISSION -> "Data lain"
}

private fun CashierSyncItemStatus.shareLabel(): String = when (this) {
    CashierSyncItemStatus.PENDING -> "Menunggu dikirim"
    CashierSyncItemStatus.SENDING -> "Sedang dikirim"
    CashierSyncItemStatus.FAILED -> "Gagal dikirim"
    CashierSyncItemStatus.NEEDS_CHECK -> "Perlu dicek"
    CashierSyncItemStatus.WAITING_OWNER -> "Menunggu pemilik"
    CashierSyncItemStatus.NOT_RECORDED -> "Tidak dicatat pemilik"
    CashierSyncItemStatus.SYNCED -> "Terkirim"
}
