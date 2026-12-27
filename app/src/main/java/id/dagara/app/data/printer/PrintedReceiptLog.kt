package id.dagara.app.data.printer

import android.content.Context
import android.content.SharedPreferences
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.oldReceiptNumber
import id.dagara.app.data.model.receiptNumber

/**
 * Ingatan HP ini tentang cetakan, supaya bertahan saat aplikasi ditutup: penjualan yang sudah mendapat giliran cetak
 * otomatisnya, dan nomor struk yang mungkin sudah pernah keluar di kertas.
 */
class PrintedReceiptLog(private val preferences: SharedPreferences, private val tenantId: () -> String?) {
    constructor(context: Context, tenantId: () -> String?) :
        this(context.getSharedPreferences("printed_receipts", Context.MODE_PRIVATE), tenantId)

    /** `true` tepat sekali untuk setiap [orderId]. HP yang gagal mencatatnya mendapat `false`: lebih baik nol daripada dua. */
    @Synchronized
    fun claim(orderId: String): Boolean = orderId !in read(CLAIMS) && add(CLAIMS, orderId, MAX_CLAIMS)

    /** Dipanggil sebelum struknya dikirim, jadi aplikasi yang mati di tengah cetakan tetap tercatat. */
    @Synchronized
    fun markSent(receiptNumber: String) {
        val entry = entry(receiptNumber)
        if (entry !in read(SENT)) add(SENT, entry, MAX_SENT)
    }

    fun markSent(transaction: CashTransactionDetail) = markSent(transaction.receiptNumber())

    @Synchronized
    fun wasSent(transaction: CashTransactionDetail): Boolean =
        listOfNotNull(transaction.receiptNumber(), transaction.oldReceiptNumber()).any(::wasSent)

    @Synchronized
    fun wasSent(receiptNumber: String): Boolean = entry(receiptNumber) in read(SENT)

    private fun entry(receiptNumber: String) = "${tenantId().orEmpty()}|$receiptNumber"

    private fun read(key: String): List<String> = preferences.getString(key, null)?.split('\n').orEmpty()

    private fun add(key: String, entry: String, limit: Int): Boolean =
        preferences.edit().putString(key, (read(key) + entry).takeLast(limit).joinToString("\n")).commit()

    private companion object {
        const val CLAIMS = "claims"
        const val SENT = "sent"
        const val MAX_CLAIMS = 200

        /** Cukup untuk beberapa hari toko yang ramai; struk yang lebih lama dicetak tanpa tanda. */
        const val MAX_SENT = 1_000
    }
}
