package id.dagara.app.data.repository.v1

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Bagian kiriman yang tidak terbaca atau dipotong server, dalam bahasa pemilik. */
internal object SyncReviewProblems {
    private val rowIndex = Regex("""\[(\d+)]""")

    private val fieldLabels = mapOf(
        "receiptNumber" to "Nomor nota",
        "occurredAt" to "Waktu",
        "openedAt" to "Waktu buka shift",
        "closedAt" to "Waktu tutup shift",
        "sessionNumber" to "Nomor shift",
        "sessionRef" to "Shift",
        "sessionRef.serverId" to "Shift",
        "sessionRef.clientGeneratedId" to "Shift",
        "customerRef" to "Pelanggan",
        "customerRef.serverId" to "Pelanggan",
        "customerRef.clientGeneratedId" to "Pelanggan",
        "paymentType" to "Cara bayar",
        "dueDays" to "Lama tempo",
        "notes" to "Catatan",
        "note" to "Catatan",
        "transactionDiscount" to "Diskon nota",
        "transactionDiscount.type" to "Diskon nota",
        "transactionDiscount.value" to "Diskon nota",
        "items" to "Daftar barang",
        "items[]" to "Baris barang",
        "items[].productId" to "Barang",
        "items[].productName" to "Nama barang",
        "items[].unitId" to "Satuan barang",
        "items[].qty" to "Jumlah barang",
        "items[].discountSource" to "Diskon barang",
        "items[].discount" to "Diskon barang",
        "items[].discount.type" to "Diskon barang",
        "items[].discount.value" to "Diskon barang",
        "items[].grossAmount" to "Harga barang",
        "items[].discountAmount" to "Diskon barang",
        "items[].subtotal" to "Subtotal barang",
        "items[].note" to "Catatan barang",
        "payments" to "Daftar pembayaran",
        "payments[]" to "Baris pembayaran",
        "payments[].method" to "Cara bayar",
        "payments[].amount" to "Nominal pembayaran",
        "payments[].reference" to "Referensi pembayaran",
        "totals" to "Total nota",
        "totals.total" to "Total nota",
        "totals.paidAmount" to "Uang dibayar",
        "totals.changeAmount" to "Uang kembali",
        "totals.remainingAmount" to "Sisa tagihan",
        "totals.taxAmount" to "Pajak",
        "totals.taxableBase" to "Dasar pajak",
        "totals.roundingAmount" to "Pembulatan",
        "totals.grossSubtotal" to "Subtotal nota",
        "totals.itemDiscountTotal" to "Total diskon barang",
        "totals.transactionDiscountAmount" to "Diskon nota",
        "openingCash" to "Kas awal",
        "closingCash" to "Uang yang dihitung kasir",
        "clientExpectedCash" to "Kas seharusnya di HP kasir",
        "amount" to "Nominal",
        "category" to "Kategori",
        "description" to "Keterangan",
    )

    fun describe(details: JsonObject?): List<String> {
        if (details == null) return emptyList()
        val unreadable = (details["unreadableFields"] as? JsonObject)?.entries.orEmpty().map { (path, raw) ->
            val sent = (raw as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            "${label(path)} tidak terbaca" + if (sent.isEmpty()) "" else " (tertulis \"$sent\")"
        }
        val truncated = (details["truncatedFields"] as? JsonArray).orEmpty()
            .mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            .map { "${label(it)} terlalu panjang, sebagian terpotong" }
        return unreadable + truncated
    }

    private fun label(path: String): String {
        val name = fieldLabels[rowIndex.replace(path, "[]")] ?: return "Sebagian isi"
        val row = rowIndex.find(path)?.groupValues?.get(1)?.toIntOrNull() ?: return name
        return "$name ke-${row + 1}"
    }
}
