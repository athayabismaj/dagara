package id.dagara.app.ui.produk.shared

import java.math.BigDecimal
import java.math.RoundingMode

/** Tulisan margin yang sama di Daftar, Detail, dan Edit harga: "Margin 23%", "Rugi 5%", atau "Rugi". */
internal data class MarginText(val text: String, val isLoss: Boolean)

/**
 * [percent] `null` berarti tanpa harga beli (hasil `null`), kecuali [soldForNothing]: harga beli terisi tetapi harga
 * netonya 0, jadi persentasenya tidak terdefinisi dan pasti rugi.
 */
internal fun marginText(percent: BigDecimal?, soldForNothing: Boolean, signed: Boolean = false): MarginText? {
    if (percent == null) return if (soldForNothing) MarginText("Rugi", isLoss = true) else null
    val rounded = percent.setScale(0, RoundingMode.HALF_UP).toInt()
    return when {
        percent.signum() >= 0 -> MarginText("Margin ${if (signed && rounded > 0) "+" else ""}$rounded%", isLoss = false)
        rounded == 0 -> MarginText("Rugi", isLoss = true)
        else -> MarginText("Rugi ${-rounded}%", isLoss = true)
    }
}

/** Aturan kasir yang mudah disalahpahami, ditulis di Detail dan Edit harga. */
internal fun priceNotes(hasDiscount: Boolean, hasContractor: Boolean, hasTiers: Boolean): List<String> = buildList {
    if (hasDiscount && (hasContractor || hasTiers)) {
        val others = listOfNotNull("kontraktor".takeIf { hasContractor }, "grosir".takeIf { hasTiers })
        add("Diskon juga berlaku untuk harga ${others.joinToString(" dan ")}.")
    }
    if (hasContractor && hasTiers) add("Pelanggan kontraktor memakai harga kontraktor, bukan harga grosir.")
}
