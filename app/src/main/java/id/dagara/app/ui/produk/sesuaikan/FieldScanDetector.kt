package id.dagara.app.ui.produk.sesuaikan

/** Kode yang dipindai selagi sebuah kolom aktif, dengan isian sebelum hurufnya masuk ke kolom itu. */
internal data class FieldScan(val code: String, val formBefore: AdjustForm)

/**
 * Membedakan alat pemindai dari ketikan tangan selagi sebuah kolom sedang diisi: pemindai mengirim huruf jauh lebih
 * rapat daripada jari, lalu Enter. Tanpa ini, barcode barang berikutnya menjadi "jumlah" barang yang sedang dihitung.
 */
internal class FieldScanDetector {
    private val typed = StringBuilder()
    private var before: AdjustForm? = null
    private var lastAt = 0L

    fun onCharacter(codePoint: Int, atMillis: Long, form: AdjustForm) {
        if (typed.isEmpty() || atMillis - lastAt > MAX_GAP_MILLIS) {
            typed.clear()
            before = form
        }
        typed.appendCodePoint(codePoint)
        lastAt = atMillis
    }

    /** `null` = diketik tangan. */
    fun onEnter(atMillis: Long): FieldScan? {
        val code = typed.toString()
        val form = before
        val isScan = code.length >= MIN_LENGTH && atMillis - lastAt <= MAX_ENTER_GAP_MILLIS
        reset()
        return if (isScan && form != null) FieldScan(code, form) else null
    }

    fun reset() {
        typed.clear()
        before = null
    }

    private companion object {
        const val MIN_LENGTH = 3
        const val MAX_GAP_MILLIS = 50L

        /** Beberapa pemindai memberi jeda sebelum Enter. */
        const val MAX_ENTER_GAP_MILLIS = 100L
    }
}
