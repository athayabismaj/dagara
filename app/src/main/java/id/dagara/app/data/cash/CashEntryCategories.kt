package id.dagara.app.data.cash

/**
 * Kategori kas masuk dan kas keluar. Teksnya disimpan apa adanya di server yang tidak punya daftar sendiri, jadi jangan diubah:
 * HP dengan versi berbeda akan menulis kategori yang berbeda. Catatan dengan kategori lain tetap ditampilkan apa adanya.
 */
object CashEntryCategories {
    const val OTHER = "Lainnya"
    val CASH_OUT: List<String> = listOf("Bensin armada", "Air / galon", "Konsumsi toko", "ATK & lakban", OTHER)
    val CASH_IN: List<String> = listOf("Tambah uang kembalian", "Setoran brankas", "Titipan kasir", "Ongkos kirim", OTHER)
}
