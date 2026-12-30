package id.dagara.app.ui.checkout

import id.dagara.app.ui.components.notifications.Notif
import id.dagara.app.ui.components.notifications.NotifKind
import java.math.BigDecimal
import java.util.Locale

private val IndonesianLocale: Locale = Locale.forLanguageTag("id-ID")

/** Pop up notif alur kasir. Jenisnya ditentukan di sini; kegagalan yang harus tetap terbaca memakai [CheckoutUiState.failure]. */
internal object CheckoutNotices {
    const val REFRESH_STOCK = "Sambungkan internet untuk memperbarui stok"
    val EMPTY_CART = held("Keranjang masih kosong")
    val NOTHING_TO_PARK = held("Keranjang masih kosong", "Belum ada yang bisa diparkir")
    val UNCERTAIN_LOCKED = held("Pesanan belum pasti", "Periksa lagi dulu sebelum diubah")
    val SAVING = held("Sedang menyimpan", "Tunggu sebentar")
    val SENDING = held("Tunggu sebentar", "Pesanan ini sedang dikirim")
    val OTHER_SENDING = held("Tunggu sebentar", "Kiriman lain masih diproses")
    val CHECKING_PARKED = held("Tunggu sebentar", "Transaksi diparkir sedang diperiksa")
    val NO_SHIFT_TO_PAY = held("Shift belum dibuka", "Buka shift dulu untuk menerima uang")
    val QUOTATION_NOT_READY = held("Penawaran belum bisa disimpan", "Coba lagi sebentar")
    val QUOTATION_UNCERTAIN = held("Belum pasti tersimpan", "Periksa penawaran ini dulu")
    val NOTHING_TO_COPY = held("Tidak ada barang untuk disalin")

    /** Yang ditulis seluruh stoknya, juga bila sebagian sudah di keranjang. */
    fun stockLimited(product: Product, isOffline: Boolean): Notif {
        val stock = product.stockQty.coerceAtLeast(BigDecimal.ZERO)
        val unit = product.unitName.trim().lowercase(IndonesianLocale)
        return held(
            title = if (stock.signum() == 0) "Stok habis" else "Stok tinggal ${stock.toQuantityText()} $unit".trim(),
            detail = if (isOffline) REFRESH_STOCK else product.name,
        )
    }

    fun unitNotSellable(name: String) = held("Satuan ini belum bisa dipakai", name)

    fun quantityNotCountable(quantity: String, unit: String) = held("$quantity $unit tidak bisa dihitung", "Ubah dulu jumlahnya")

    fun discountRemoved(name: String) = held("Diskon dihapus", name)

    fun discountNotApplied(reason: String) = held("Diskon belum dipasang", reason)

    fun cannotPay(problem: String) = held("Belum bisa dibayar", problem)

    fun scanProblem(title: String, detail: String) = held(title, detail)

    fun parked(note: String) = done("Transaksi diparkir", note)

    fun swapped(note: String) = done("Keranjang tadi diparkir", "Diganti dengan $note")

    fun parkedOrderSaved(receiptOrNote: String) = done("Transaksi tersimpan", receiptOrNote)

    fun quotationSaved(number: String) = done("Penawaran disimpan", number)

    fun quotationLoaded(number: String) = info("Penawaran dimuat", number)

    fun quotationAlreadyInCart(number: String) = info("Penawaran sudah di keranjang", number)

    fun quotationReopened(number: String) = info("Penawaran dibuka lagi", number)

    fun quotationRefused(reason: String) = held("Penawaran tidak bisa dipakai", reason)

    fun pricesUpdated(count: Int) = info("Harga mengikuti hari ini", "$count barang disalin")

    private fun held(title: String, detail: String? = null) = Notif(NotifKind.TERTAHAN, title, detail)

    private fun done(title: String, detail: String) = Notif(NotifKind.BERHASIL, title, detail)

    private fun info(title: String, detail: String) = Notif(NotifKind.INFO, title, detail)
}

/** Isi notif sebagai satu baris, untuk ditulis di lembar pindai. */
internal val Notif.singleLine: String get() = listOfNotNull(title, detail).joinToString(" · ")
