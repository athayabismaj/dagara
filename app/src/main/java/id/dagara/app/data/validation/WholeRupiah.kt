package id.dagara.app.data.validation

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Satu-satunya jalan nominal uang menjadi angka yang dikirim ke server atau masuk antrean. Pecahan ditolak, tidak pernah
 * dibulatkan diam-diam: yang tercatat harus sama dengan yang diketik. Tanda minus dibiarkan; pemanggil yang menilainya.
 */
internal fun BigDecimal.wholeRupiahOrNull(): Long? = runCatching { setScale(0, RoundingMode.UNNECESSARY).longValueExact() }.getOrNull()

internal fun BigDecimal.isWholeRupiah(): Boolean = wholeRupiahOrNull() != null

/** [label] menyebut isiannya, mis. "Modal awal"; pesannya boleh ditampilkan ke pengguna. */
internal fun BigDecimal.requireWholeRupiah(label: String = "Nominal"): Long =
    wholeRupiahOrNull() ?: throw IllegalArgumentException("$label harus rupiah bulat.")
